package app.pwhs.universalinstaller.state

import android.annotation.SuppressLint
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Exposes only the granted installed version, with no caller-supplied filesystem path. */
class InstalledApkProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? = resolve(uri)?.let { packageMimeType(it.format) }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor? {
        val apk = resolve(uri) ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> apk.fileName
                    OpenableColumns.SIZE -> apk.file.length()
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = (if (mode == "r") resolve(uri)?.file else null) ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    private fun resolve(uri: Uri): ShareFile? {
        val owner = context ?: return null
        val parts = uri.pathSegments
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != authority(owner) || parts.size != 2) return null
        val updatedAt = parts[1].toLongOrNull() ?: return null
        val installed = installedPackage(owner, parts[0])?.takeIf { it.updatedAt == updatedAt } ?: return null
        val file = if (installed.apks.size == 1) installed.apks.single() else bundleFile(owner, installed)
        return file.takeIf { it.isFile && it.canRead() }?.let { ShareFile(it, installed.filename, installed.format) }
    }

    private data class ShareFile(val file: File, val fileName: String, val format: String)

    private data class InstalledPackage(val packageName: String, val apks: List<File>, val updatedAt: Long) {
        val format get() = if (apks.size == 1) "APK" else "APKS"
        val filename get() = "$packageName.${if (apks.size == 1) "apk" else "apks"}"
        fun shareUri(context: Context): Uri =
            Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(authority(context))
                .appendPath(packageName).appendPath(updatedAt.toString()).build()
    }

    internal data class PreparedShare(val uri: Uri, val filename: String, val format: String)

    companion object {
        private val bundlePreparation = Mutex()

        internal fun shareUri(context: Context, packageName: String): Uri? =
            installedPackage(context, packageName)?.shareUri(context)

        internal suspend fun prepareShare(context: Context, packageName: String): PreparedShare? =
            withContext(Dispatchers.IO) {
                val installed = installedPackage(context, packageName) ?: return@withContext null
                if (installed.apks.size > 1 && !prepareBundle(context, installed)) return@withContext null
                PreparedShare(installed.shareUri(context), installed.filename, installed.format)
            }

        @SuppressLint("UsableSpace")
        private suspend fun prepareBundle(context: Context, installed: InstalledPackage): Boolean =
            bundlePreparation.withLock {
                val target = bundleFile(context, installed)
                val directory = checkNotNull(target.parentFile)
                if (!directory.isDirectory && !directory.mkdirs()) return@withLock false
                val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
                directory.listFiles().orEmpty().filter { it.lastModified() < cutoff }.forEach { it.delete() }
                if (target.isFile) {
                    target.setLastModified(System.currentTimeMillis())
                    return@withLock true
                }
                if (installed.apks.sumOf(File::length) > directory.usableSpace - 8L * 1024 * 1024) {
                    return@withLock false
                }

                try {
                    val temporary = File.createTempFile("sharing-", ".tmp", directory)
                    try {
                        val checkActive = currentCoroutineContext()::ensureActive
                        ZipOutputStream(temporary.outputStream().buffered()).use { output ->
                            // APKs are already compressed. Write a ZIP wrapper without recompression.
                            output.setLevel(Deflater.NO_COMPRESSION)
                            val buffer = ByteArray(256 * 1024)
                            installed.apks.forEachIndexed { index, apk ->
                                checkActive()
                                val name = if (index == 0) "base.apk" else "split-$index.apk"
                                output.putNextEntry(ZipEntry(name))
                                apk.inputStream().use { input ->
                                    while (true) {
                                        checkActive()
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        output.write(buffer, 0, count)
                                    }
                                }
                                output.closeEntry()
                            }
                        }
                        installedPackage(context, installed.packageName) == installed && temporary.renameTo(target)
                    } finally {
                        temporary.delete()
                    }
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }

        private fun bundleFile(context: Context, installed: InstalledPackage): File =
            File(File(context.cacheDir, "shared-installed-archives"), "${installed.packageName}-${installed.updatedAt}.apks")

        private fun authority(context: Context) = "${context.packageName}.installed-apks"

        @Suppress("DEPRECATION")
        private fun installedPackage(context: Context, packageName: String): InstalledPackage? {
            return try {
                val info = context.packageManager.getPackageInfo(packageName, 0)
                val appInfo = info.applicationInfo ?: return null
                val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
                if (appInfo.flags and systemFlags != 0) return null
                val base = appInfo.sourceDir ?: return null
                val apks = (listOf(base) + appInfo.splitSourceDirs.orEmpty()).map(::File)
                if (apks.any { !it.isFile || !it.canRead() }) return null
                InstalledPackage(info.packageName, apks, info.lastUpdateTime)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
    }
}

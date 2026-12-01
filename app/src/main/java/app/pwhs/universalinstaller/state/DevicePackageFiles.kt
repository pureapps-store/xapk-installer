package app.pwhs.universalinstaller.state

import android.Manifest
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import app.pwhs.universalinstaller.BuildConfig
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

internal object DevicePackageFiles {
    val enabled = BuildConfig.DEVICE_PACKAGE_ACCESS

    fun hasAccess(context: Context): Boolean = enabled && if (Build.VERSION.SDK_INT >= 30) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    fun roots(context: Context): List<File> {
        val storage = context.getSystemService(StorageManager::class.java)
        val volumes = if (Build.VERSION.SDK_INT >= 30) {
            storage.storageVolumes.mapNotNull { it.directory }
        } else {
            // App-specific directories are under Android/data/<package>/files on each shared volume.
            context.getExternalFilesDirs(null).mapNotNull { directory ->
                directory?.parentFile?.parentFile?.parentFile?.takeIf { it.name == "Android" }?.parentFile
            }
        }
        return (listOf(Environment.getExternalStorageDirectory()) + volumes)
            .mapNotNull { runCatching { it.canonicalFile }.getOrNull() }.distinct()
    }

    fun uri(context: Context, file: File): Uri = Uri.Builder().scheme("content")
        .authority(authority(context)).appendPath(file.path).build()

    fun owns(context: Context, uri: Uri): Boolean = uri.authority == authority(context)

    fun indexedAddedDates(context: Context, files: List<File>, checkCancelled: () -> Unit): Map<String, Long> =
        buildMap {
            val path = MediaStore.MediaColumns.DATA
            val added = MediaStore.MediaColumns.DATE_ADDED
            for (batch in files.chunked(200)) {
                checkCancelled()
                val placeholders = batch.joinToString(",") { "?" }
                try {
                    context.contentResolver.query(
                        MediaStore.Files.getContentUri("external"), arrayOf(path, added),
                        "$path IN ($placeholders)", batch.map { it.path }.toTypedArray(), null,
                    )?.use { cursor ->
                        while (cursor.moveToNext()) {
                            val indexedPath = cursor.getString(0) ?: continue
                            mediaDateMillis(cursor.getLong(1))?.let { put(indexedPath, it) }
                        }
                    }
                } catch (_: SecurityException) {
                    break
                } catch (_: IllegalArgumentException) {
                    break
                } catch (_: SQLiteException) {
                    break
                }
            }
        }

    fun creationDate(file: File): Long? = if (Build.VERSION.SDK_INT >= 26) {
        runCatching {
            val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
            // Android can substitute the modification time when creation time is unavailable.
            attributes.creationTime().toMillis().takeIf {
                it > 0 && it != attributes.lastModifiedTime().toMillis()
            }
        }.getOrNull()
    } else null

    fun resolve(context: Context, uri: Uri): File? {
        if (!owns(context, uri) || !hasAccess(context)) return null
        val path = uri.pathSegments.singleOrNull() ?: return null
        val file = File(path)
        return file.takeIf {
            it.isAbsolute && packageExtension(it) != null && roots(context).any { root -> allowedRelativePath(root, it) } &&
                canonical(it) == it && it.isFile && it.canRead()
        }
    }

    private fun authority(context: Context) = "${context.packageName}.device-packages"
}

internal fun mediaDateMillis(seconds: Long): Long? =
    seconds.takeIf { it in 1..Long.MAX_VALUE / 1_000 }?.times(1_000)

internal fun readDocumentDates(resolver: ContentResolver, uri: Uri): Pair<Long?, Long?> {
    val media = uri.authority == "media"
    val columns = if (media) arrayOf(MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DATE_MODIFIED)
        else arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
    return runCatching {
        resolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val modifiedColumn = cursor.getColumnIndex(columns.last())
            val modified = if (modifiedColumn >= 0) cursor.getLong(modifiedColumn) else 0L
            val addedColumn = if (media) cursor.getColumnIndex(columns.first()) else -1
            val added = if (addedColumn >= 0) mediaDateMillis(cursor.getLong(addedColumn)) else null
            added to if (media) mediaDateMillis(modified) else modified.takeIf { it > 0 }
        }
    }.getOrNull() ?: (null to null)
}

internal fun packageExtension(file: File): String? = when (file.extension.lowercase()) {
    "apk" -> "APK"
    "xapk" -> "XAPK"
    else -> null
}

internal fun scanDevicePackages(roots: List<File>, checkCancelled: () -> Unit = {}): Sequence<File> = sequence {
    for (root in roots.mapNotNull(::canonical).distinct()) {
        val directories = ArrayDeque(listOf(root))
        while (directories.isNotEmpty()) {
            checkCancelled()
            val directory = directories.removeLast()
            for (file in directory.listFiles().orEmpty()) {
                checkCancelled()
                if (!allowedRelativePath(root, file)) continue
                if (file.isDirectory) {
                    if (canonical(file) == file) directories.addLast(file)
                } else if (packageExtension(file) != null && file.isFile && file.canRead() && canonical(file) == file) {
                    yield(file)
                }
            }
        }
    }
}

private fun canonical(file: File): File? = runCatching { file.canonicalFile }.getOrNull()

private fun allowedRelativePath(root: File, file: File): Boolean {
    val prefix = root.path + File.separator
    if (!file.path.startsWith(prefix)) return false
    val parts = file.path.removePrefix(prefix).split(File.separatorChar, limit = 3)
    return !parts.first().equals("Android", ignoreCase = true) ||
        parts.getOrNull(1)?.lowercase() !in setOf("data", "obb")
}

/** Serves only readable APK/XAPK files on allowed shared volumes. No write operations. */
class DevicePackageProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? = when (resolve(uri)?.let(::packageExtension)) {
        "APK" -> "application/vnd.android.package-archive"
        "XAPK" -> "application/xapk-package-archive"
        else -> null
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = resolve(uri) ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.DISPLAY_NAME -> file.name
                    OpenableColumns.SIZE -> file.length()
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = if (mode == "r") resolve(uri) else null
        return ParcelFileDescriptor.open(file ?: throw FileNotFoundException(), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    private fun resolve(uri: Uri) = context?.let { DevicePackageFiles.resolve(it, uri) }
}

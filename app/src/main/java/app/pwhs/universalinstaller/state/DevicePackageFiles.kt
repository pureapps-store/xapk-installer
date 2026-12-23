package app.pwhs.universalinstaller.state

import android.Manifest
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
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
import androidx.annotation.RequiresApi
import app.pwhs.core.install.packageFileFormat
import app.pwhs.core.install.packageFileFormats
import app.pwhs.core.install.safeDisplayFileName
import app.pwhs.universalinstaller.BuildConfig
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.presentation.product.PickerDirectory
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import app.pwhs.universalinstaller.presentation.product.PickerFolderSummary
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

internal const val EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY = "com.android.externalstorage.documents"
internal const val DOWNLOAD_DIRECTORY_NAME = "Download"

internal data class PackageFileMetadata(
    val sizeBytes: Long,
    val modifiedAtMillis: Long?,
    val createdAtMillis: Long?,
)

internal object DevicePackageFiles {
    val enabled = BuildConfig.DEVICE_PACKAGE_ACCESS

    @Suppress("DEPRECATION")
    val primaryStorage: File
        get() = Environment.getExternalStorageDirectory().let { canonical(it) ?: it }

    @Suppress("DEPRECATION")
    val primaryDownloads: File
        get() = Environment.getExternalStoragePublicDirectory(DOWNLOAD_DIRECTORY_NAME)

    fun hasAccess(context: Context): Boolean = enabled && if (Build.VERSION.SDK_INT >= 30) {
        Environment.isExternalStorageManager()
    } else {
        androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    fun roots(context: Context): List<File> {
        val storage = (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager)
        val volumes = if (Build.VERSION.SDK_INT >= 30) {
            storage.storageVolumes.mapNotNull { it.directory }
        } else {
            // App-specific directories are under Android/data/<package>/files on each shared volume.
            context.getExternalFilesDirs(null).mapNotNull { directory ->
                directory?.parentFile?.parentFile?.parentFile?.takeIf { it.name == "Android" }?.parentFile
            }
        }
        return (listOf(primaryStorage) + volumes)
            .mapNotNull { runCatching { it.canonicalFile }.getOrNull() }.distinct()
    }

    fun uri(context: Context, file: File): Uri = Uri.Builder().scheme("content")
        .authority(authority(context)).appendPath(file.path).build()

    fun owns(context: Context, uri: Uri): Boolean = uri.authority == authority(context)

    fun browse(context: Context, path: String?, checkCancelled: () -> Unit): PickerFolderState {
        if (!hasAccess(context)) return PickerFolderState(needsDeviceAccess = true)
        val roots = roots(context)
        if (path == null) return PickerFolderState(
            label = context.getString(R.string.picker_storage_locations),
            directories = roots.filter { it.isDirectory && it.canRead() }.map { root ->
                PickerDirectory(root.path, storageLabel(context, root), folderSummary(root, root, checkCancelled))
            },
        )
        val directory = File(path)
        val root = browseRoot(roots, directory) ?: return PickerFolderState(failed = true)
        val name = if (directory == root) storageLabel(context, root) else safeDisplayFileName(directory.name)
        val children = directory.listFiles() ?: return PickerFolderState(label = name, failed = true)
        val directories = mutableListOf<PickerDirectory>()
        val files = linkedMapOf<File, PickerFolderFile>()
        for (child in children) {
            checkCancelled()
            if (!allowedRelativePath(root, child) || !child.canRead()) continue
            val childName = safeDisplayFileName(child.name) ?: continue
            val format = packageExtension(child)
            if (child.isDirectory) {
                if (canonical(child) == child) {
                    directories.add(PickerDirectory(child.path, childName, folderSummary(root, child, checkCancelled)))
                }
            } else if (format != null && child.isFile && canonical(child) == child) {
                files[child] = PickerFolderFile(uri(context, child).toString(), childName, format, child.length())
            }
        }
        val addedDates = indexedAddedDates(context, files.keys.toList(), checkCancelled)
        val datedFiles = files.map { (file, row) ->
            checkCancelled()
            row.copy(dateMillis = addedDates[file.path] ?: creationDate(file) ?: file.lastModified().takeIf { it > 0 })
        }
        return PickerFolderState(label = name, directories = directories, files = datedFiles)
    }

    private fun folderSummary(root: File, directory: File, checkCancelled: () -> Unit): PickerFolderSummary {
        checkCancelled()
        val children = try {
            directory.listFiles().orEmpty()
        } catch (_: SecurityException) {
            return PickerFolderSummary()
        }
        val formats = mutableSetOf<String>()
        var packageCount = 0
        for (child in children) {
            checkCancelled()
            val format = packageExtension(child) ?: continue
            if (allowedRelativePath(root, child) && child.isFile && child.canRead() && canonical(child) == child) {
                packageCount++
                formats.add(format)
            }
        }
        return PickerFolderSummary(packageCount, packageFileFormats.filter { it in formats })
    }

    private fun browseRoot(roots: List<File>, directory: File): File? {
        if (canonical(directory) != directory || !directory.isDirectory) return null
        return roots.filter { directory == it || allowedRelativePath(it, directory) }.maxByOrNull { it.path.length }
    }

    fun directoryBreadcrumbs(context: Context, path: String): List<PickerDirectory>? {
        if (!hasAccess(context)) return null
        val directory = File(path)
        val root = browseRoot(roots(context), directory) ?: return null
        if (!directory.canRead()) return null
        val breadcrumbs = ArrayDeque<PickerDirectory>()
        var folder = directory
        while (folder != root) {
            val name = safeDisplayFileName(folder.name) ?: return null
            breadcrumbs.addFirst(PickerDirectory(folder.path, name))
            folder = folder.parentFile ?: return null
        }
        breadcrumbs.addFirst(PickerDirectory(root.path, storageLabel(context, root)))
        return breadcrumbs.toList()
    }

    private fun storageLabel(context: Context, root: File): String {
        if (root == primaryStorage) return context.getString(R.string.picker_internal_storage)
        if (Build.VERSION.SDK_INT < 24) return root.name
        return (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager).getStorageVolume(root)
            ?.getDescription(context) ?: root.name
    }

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

    @RequiresApi(26)
    private fun readNioFileMetadata(file: File): PackageFileMetadata? = runCatching {
        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        val modified = attributes.lastModifiedTime().toMillis().takeIf { it > 0 }
        // Android can substitute the modification time when creation time is unavailable.
        val created = attributes.creationTime().toMillis().takeIf { it > 0 && it != modified }
        PackageFileMetadata(attributes.size(), modified, created)
    }.getOrNull()

    fun creationDate(file: File): Long? =
        if (Build.VERSION.SDK_INT >= 26) readNioFileMetadata(file)?.createdAtMillis else null

    fun readFileMetadata(file: File): PackageFileMetadata {
        if (Build.VERSION.SDK_INT >= 26) readNioFileMetadata(file)?.let { return it }
        return PackageFileMetadata(file.length(), file.lastModified().takeIf { it > 0 }, null)
    }

    fun readDates(context: Context, uri: Uri, checkCancelled: () -> Unit): Pair<Long?, Long?> {
        val file = resolve(context, uri) ?: return null to null
        val metadata = readFileMetadata(file)
        val added = indexedAddedDates(context, listOf(file), checkCancelled)[file.path] ?: metadata.createdAtMillis
        return added to metadata.modifiedAtMillis
    }

    fun resolve(context: Context, uri: Uri): File? {
        if (!owns(context, uri) || !hasAccess(context)) return null
        val path = uri.pathSegments.singleOrNull() ?: return null
        val file = File(path)
        return file.takeIf {
            it.isAbsolute && packageExtension(it) != null && roots(context).any { root -> allowedRelativePath(root, it) } &&
                canonical(it) == it && it.isFile && it.canRead()
        }
    }

    fun folderDocumentUri(context: Context, uri: Uri): Uri? {
        val file = resolve(context, uri) ?: return null
        return folderDocumentUri(context, file, roots(context))
    }

    fun folderDocumentUri(context: Context, file: File, roots: List<File>): Uri? {
        val parent = file.parentFile ?: return null
        return storageDocumentUri(context, file, parent, roots)
    }

    fun fileDocumentUri(context: Context, file: File): Uri? = storageDocumentUri(context, file, file, roots(context))

    fun resolveDocument(context: Context, document: Uri): File? {
        if (document.authority != EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY || !hasAccess(context) ||
            !DocumentsContract.isDocumentUri(context, document)
        ) return null
        val id = DocumentsContract.getDocumentId(document)
        val volume = id.substringBefore(':')
        val path = id.substringAfter(':', "").takeIf(String::isNotEmpty) ?: return null
        val storage = (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager)
        val root = roots(context).firstOrNull { directory ->
            if (Build.VERSION.SDK_INT < 24) volume == "primary" && directory == primaryStorage
            else storage.getStorageVolume(directory)?.let { if (it.isPrimary) "primary" else it.uuid } == volume
        } ?: return null
        return resolve(context, uri(context, File(root, path)))
    }

    fun resolveDownloadDocument(context: Context, document: Uri): File? {
        if (document.authority != "com.android.providers.downloads.documents" || !hasAccess(context) ||
            !DocumentsContract.isDocumentUri(context, document)
        ) return null
        val id = DocumentsContract.getDocumentId(document)
        val path = when {
            id.startsWith("raw:") -> id.removePrefix("raw:")
            Build.VERSION.SDK_INT >= 29 && id.startsWith("msf:") -> {
                val rowId = id.removePrefix("msf:").toLongOrNull() ?: return null
                val download = ContentUris.withAppendedId(MediaStore.Downloads.getContentUri("external"), rowId)
                try {
                    context.contentResolver.query(download, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                } catch (_: SQLiteException) {
                    null
                }
            }
            else -> null
        } ?: return null
        val file = canonical(File(path).takeIf(File::isAbsolute) ?: return null) ?: return null
        return resolve(context, uri(context, file))
    }

    fun mediaDirectory(context: Context, source: Uri): String? = mediaPackageFile(context, source)?.parent

    fun resolveDirectoryFile(context: Context, source: Uri): File? =
        resolve(context, source) ?: resolveDocument(context, source) ?: resolveDownloadDocument(context, source)
            ?: mediaPackageFile(context, source)?.let { resolve(context, uri(context, it)) }

    /** Read only the location of the selected system MediaStore item, never search by filename. */
    private fun mediaPackageFile(context: Context, source: Uri): File? {
        if (source.scheme != ContentResolver.SCHEME_CONTENT) return null
        val media = when {
            source.authority == MediaStore.AUTHORITY -> source
            source.authority == "downloads" || source.authority == "com.android.providers.downloads.documents" -> source
            Build.VERSION.SDK_INT >= 29 && source.authority == "com.android.providers.media.documents" ->
                runCatching { MediaStore.getMediaUri(context, source) }.getOrNull()
            else -> null
        } ?: return null
        val item = media.pathSegments
        val supportedItem = when (media.authority) {
            MediaStore.AUTHORITY -> item.size >= 3 && item.first() !in setOf("internal", "picker") &&
                item.last().toLongOrNull() != null
            "downloads" -> item.size == 2 && item.first() in setOf("my_downloads", "all_downloads", "public_downloads") &&
                item.last().toLongOrNull() != null
            "com.android.providers.downloads.documents" -> DocumentsContract.isDocumentUri(context, media)
            else -> false
        }
        if (!supportedItem) return null

        val roots = roots(context)
        val resolver = context.contentResolver
        fun read(vararg columns: String): List<String?>? = runCatching {
            resolver.query(media, columns, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val values = columns.map { column ->
                    cursor.getColumnIndex(column).takeIf { it >= 0 }?.let(cursor::getString)
                }
                values.takeUnless { cursor.moveToNext() }
            }
        }.getOrNull()
        // The provider may withhold absolute paths; use its volume and relative directory instead.
        read(MediaStore.MediaColumns.DATA)?.firstOrNull()?.let { path ->
            sharedPackageFile(path, roots)?.let { return it }
        }
        if (Build.VERSION.SDK_INT < 29) return null
        val values = read(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DISPLAY_NAME) ?: return null
        val (volume, directory, name) = values
        val storage = (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager)
        val root = roots.firstOrNull { root ->
            val mounted = storage.getStorageVolume(root)
            volume != null && (if (mounted?.isPrimary == true || root == primaryStorage)
                volume == MediaStore.VOLUME_EXTERNAL_PRIMARY
            else mounted?.uuid?.equals(volume, ignoreCase = true) == true)
        } ?: return null
        return sharedPackageFileFromMetadata(root, directory, name)
    }

    private fun storageDocumentUri(context: Context, file: File, target: File, roots: List<File>): Uri? {
        if (Build.VERSION.SDK_INT < 24) {
            if (!allowedRelativePath(primaryStorage, file)) return null
            val path = target.relativeTo(primaryStorage).invariantSeparatorsPath
            return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY, "primary:$path")
        }
        val storage = (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager)
        val volume = storage.getStorageVolume(file) ?: return null
        val volumeId = if (volume.isPrimary) "primary" else volume.uuid ?: return null
        val root = roots.filter { allowedRelativePath(it, file) }.maxByOrNull { it.path.length } ?: return null
        val relativePath = target.relativeTo(root).invariantSeparatorsPath
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY, "$volumeId:$relativePath")
    }

    private fun authority(context: Context) = "${context.packageName}.device-packages"
}

internal fun isMediaLocationSource(uri: Uri): Boolean = uri.authority in setOf(
    MediaStore.AUTHORITY, "com.android.providers.media.documents", "com.android.providers.downloads.documents", "downloads",
)

internal fun sharedPackageFile(path: String, roots: List<File>): File? {
    val file = File(path)
    if (!file.isAbsolute || path.any(Char::isISOControl) || path.split('/').any { it == "." || it == ".." } || packageExtension(file) == null) return null
    val normalized = canonical(file) ?: return null
    // Only public shared storage; use the same exclusions as the internal directory browser.
    return normalized.takeIf { roots.any { root -> allowedRelativePath(root, normalized) } }
}

internal fun sharedPackageFileFromMetadata(root: File, relativePath: String?, name: String?): File? {
    if (relativePath == null || name.isNullOrBlank() || '/' in name || name == "." || name == ".." ||
        relativePath.startsWith('/') || relativePath.split('/').any { it == "." || it == ".." }) return null
    return sharedPackageFile(File(File(root, relativePath), name).path, listOf(root))
}

/**
 * Android reports one change time as whole seconds through NIO and MediaStore and with
 * milliseconds through File and document providers. Compare what every source can represent.
 */
internal fun sameModifiedTime(first: Long?, second: Long?): Boolean = first?.div(1_000) == second?.div(1_000)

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

internal fun packageExtension(file: File): String? = packageFileFormat(file.name)

internal fun packageMimeType(format: String): String = when (format) {
    "APK" -> "application/vnd.android.package-archive"
    "XAPK" -> "application/xapk-package-archive"
    "APKS" -> "application/apks"
    "APKM" -> "application/vnd.apkm"
    "APK+" -> "application/zip"
    else -> "application/octet-stream"
}

internal fun packageFormatFromMimeType(mimeType: String?): String? = when (mimeType) {
    packageMimeType("APK") -> "APK"
    packageMimeType("XAPK"), "application/x-xapk" -> "XAPK"
    packageMimeType("APKS") -> "APKS"
    packageMimeType("APKM") -> "APKM"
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
                    if (canonical(file) != file) continue
                    if (directory == root && !file.name.equals(DOWNLOAD_DIRECTORY_NAME, ignoreCase = true)) {
                        directories.addFirst(file)
                    } else {
                        directories.addLast(file)
                    }
                } else if (packageExtension(file) != null && file.isFile && file.canRead() && canonical(file) == file) {
                    yield(file)
                }
            }
        }
    }
}

internal fun firstDeviceScanBatches(packages: Sequence<File>): Sequence<List<File>> = sequence {
    val files = packages.iterator()
    // Publish the first result without waiting for the rest of the directory walk.
    if (files.hasNext()) yield(listOf(files.next()))
    yieldAll(files.asSequence().chunked(32))
}

private fun canonical(file: File): File? = runCatching { file.canonicalFile }.getOrNull()

private fun allowedRelativePath(root: File, file: File): Boolean {
    val prefix = root.path + File.separator
    if (!file.path.startsWith(prefix)) return false
    val parts = file.path.removePrefix(prefix).split(File.separatorChar, limit = 3)
    return !parts.first().equals("Android", ignoreCase = true) ||
        parts.getOrNull(1)?.lowercase() !in setOf("data", "obb")
}

/** Serves readable package files on allowed shared volumes. No write operations. */
class DevicePackageProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? = resolve(uri)?.let(::packageExtension)?.let(::packageMimeType)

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

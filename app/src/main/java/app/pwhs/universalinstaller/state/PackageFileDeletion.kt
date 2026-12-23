package app.pwhs.universalinstaller.state

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.pwhs.core.install.safeDisplayFileName
import app.pwhs.universalinstaller.presentation.product.ProductFile
import java.io.IOException

internal sealed interface PackageFileDeletion {
    data class Deleted(val sources: Set<Uri>) : PackageFileDeletion
    data class NeedsGrant(val document: Uri) : PackageFileDeletion
    data object Failed : PackageFileDeletion
}

internal fun deletePackageFile(
    context: Context, source: Uri, row: ProductFile, grantedDocument: Uri?,
): PackageFileDeletion = try {
    deleteFromStorage(context, source, row, grantedDocument)
} catch (_: IOException) {
    PackageFileDeletion.Failed
} catch (_: IllegalArgumentException) {
    PackageFileDeletion.Failed
} catch (_: SecurityException) {
    PackageFileDeletion.Failed
} catch (_: UnsupportedOperationException) {
    PackageFileDeletion.Failed
}

private fun deleteFromStorage(
    context: Context, source: Uri, row: ProductFile, grantedDocument: Uri?,
): PackageFileDeletion {
    val local = DevicePackageFiles.resolve(context, source) ?: DevicePackageFiles.resolveDocument(context, source)
    val localDocument = local?.let { DevicePackageFiles.fileDocumentUri(context, it) }
    val deleted = PackageFileDeletion.Deleted(
        setOfNotNull(source, local?.let { DevicePackageFiles.uri(context, it) }, localDocument, grantedDocument),
    )
    if (local != null) {
        if (!row.matchesFile(local.name, local.length(), local.lastModified())) return PackageFileDeletion.Failed
        if (grantedDocument == null) {
            if (local.isFile && local.delete()) return deleted
            if (localDocument != null) return PackageFileDeletion.NeedsGrant(localDocument)
        }
    }

    val document = grantedDocument ?: source
    if (!DocumentsContract.isDocumentUri(context, document)) return PackageFileDeletion.Failed
    val resolver = context.contentResolver
    val columns = arrayOf(
        Document.COLUMN_FLAGS, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE,
    )
    val canDelete = resolver.query(document, columns, null, null, null)?.use { cursor ->
        cursor.moveToFirst() && cursor.getInt(0) and Document.FLAG_SUPPORTS_DELETE != 0 &&
            !cursor.isNull(4) && cursor.getString(4) != Document.MIME_TYPE_DIR &&
            row.matchesFile(
                cursor.getString(1),
                cursor.getLong(2).takeUnless { cursor.isNull(2) },
                cursor.getLong(3).takeIf { it > 0L },
            )
    } == true
    if (!canDelete) return PackageFileDeletion.Failed
    val canWrite = context.checkUriPermission(
        document, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    ) == PackageManager.PERMISSION_GRANTED
    if (!canWrite) return PackageFileDeletion.NeedsGrant(document)
    return if (DocumentsContract.deleteDocument(resolver, document)) deleted else PackageFileDeletion.Failed
}

private fun ProductFile.matchesFile(filename: String?, bytes: Long?, modified: Long?): Boolean =
    safeDisplayFileName(filename) == name &&
        (sizeBytes == null || bytes == null || sizeBytes == bytes) &&
        (modifiedAtMillis == null || modified == null || sameModifiedTime(modifiedAtMillis, modified))

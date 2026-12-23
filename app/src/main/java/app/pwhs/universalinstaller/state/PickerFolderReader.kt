package app.pwhs.universalinstaller.state

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import app.pwhs.core.install.packageFileFormat
import app.pwhs.core.install.safeDisplayFileName
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.PickerDirectory
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Semaphore
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** Reads one SAF directory's metadata. Child bytes are opened by the existing review flow after a tap. */
internal object PickerFolderReader {
    private const val MAX_ROWS = 512
    private const val MAX_FILES = 100
    private const val MAX_DOCUMENT_ID = 2048
    private const val TIMEOUT_MS = 4000L
    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    private val querySlots = Semaphore(2)

    suspend fun read(resolver: ContentResolver, tree: Uri, directory: String? = null): PickerFolderState {
        val root = treeId(tree) ?: return failed()
        val parent = if (directory == null) root else childDocumentId(tree, root, directory) ?: return failed()
        return withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { result ->
                // A remote provider can ignore cancellation. Bound concurrent blocked calls and let the UI return.
                if (!querySlots.tryAcquire()) {
                    result.resume(failed())
                    return@suspendCancellableCoroutine
                }
                val signal = CancellationSignal()
                result.invokeOnCancellation { Dispatchers.IO.dispatch(EmptyCoroutineContext) { signal.cancel() } }
                Dispatchers.IO.dispatch(EmptyCoroutineContext) {
                    try {
                        if (result.isActive) {
                            val folder = try {
                                queryFolder(resolver, tree, parent, signal)
                            } catch (_: RuntimeException) {
                                failed()
                            }
                            result.resume(folder)
                        }
                    } finally {
                        querySlots.release()
                    }
                }
            }
        } ?: failed()
    }

    fun selectedUri(tree: Uri, folder: PickerFolderState, id: String): Uri? {
        val root = treeId(tree) ?: return null
        if (folder.loading || folder.failed || folder.files.none { it.id == id }) return null
        return childDocumentId(tree, root, id)?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
    }

    private fun childDocumentId(tree: Uri, root: String, id: String): String? {
        // IDs in the UI are opaque canonical child URIs. Bind the match to this exact tree and authority.
        val child = id.toUri()
        val path = child.pathSegments
        if (path.size != 4 || path[2] != "document") return null
        val documentId = path[3]
        if (!validId(documentId) || documentId == root) return null
        return documentId.takeIf { DocumentsContract.buildDocumentUriUsingTree(tree, it) == child }
    }

    private fun treeId(tree: Uri): String? {
        val authority = tree.authority
        if (tree.scheme != ContentResolver.SCHEME_CONTENT || authority.isNullOrBlank() ||
            authority.length > MAX_DOCUMENT_ID || tree.query != null || tree.fragment != null) return null
        val path = tree.pathSegments
        return path.getOrNull(1)?.takeIf { path.size == 2 && path[0] == "tree" && validId(it) }
    }

    private fun validId(id: String) = id.isNotEmpty() && id.length <= MAX_DOCUMENT_ID

    private fun queryFolder(resolver: ContentResolver, tree: Uri, root: String, signal: CancellationSignal): PickerFolderState {
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, root)
        val label = try {
            resolver.query(rootUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null, signal)?.use {
                if (it.moveToFirst()) safeDisplayFileName(it.string(it.getColumnIndex(Document.COLUMN_DISPLAY_NAME))) else null
            }
        } catch (_: RuntimeException) {
            // The label is optional; some providers only support listing children.
            null
        }
        signal.throwIfCanceled()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val args = Bundle().apply { putInt(ContentResolver.QUERY_ARG_LIMIT, MAX_ROWS + 1) }
            resolver.query(children, columns, args, signal)
        } else resolver.query(children, columns, null, null, null, signal)
        return cursor?.use { readRows(it, tree, root, label, signal) } ?: failed(label)
    }

    private fun readRows(cursor: Cursor, tree: Uri, root: String, label: String?, signal: CancellationSignal): PickerFolderState {
        val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
        val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
        val typeColumn = cursor.getColumnIndex(Document.COLUMN_MIME_TYPE)
        val sizeColumn = cursor.getColumnIndex(Document.COLUMN_SIZE)
        val modifiedColumn = cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED)
        if (idColumn < 0 || nameColumn < 0 || typeColumn < 0) return failed(label)

        val files = linkedMapOf<String, PickerFolderFile>()
        val directories = linkedMapOf<String, PickerDirectory>()
        var incomplete = cursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true
        var rows = 0
        while (cursor.moveToNext()) {
            signal.throwIfCanceled()
            if (rows++ >= MAX_ROWS) {
                incomplete = true
                break
            }
            val mime = cursor.string(typeColumn)
            val raw = cursor.string(nameColumn)
            if (raw.isNullOrBlank()) {
                incomplete = true
                continue
            }
            val format = packageFileFormat(raw)
            if (mime != Document.MIME_TYPE_DIR && format == null) continue
            val id = cursor.string(idColumn)
            if (mime.isNullOrBlank() || id == null || !validId(id) || id == root) {
                incomplete = true
                continue
            }
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
            val name = safeDisplayFileName(raw) ?: continue
            if (mime == Document.MIME_TYPE_DIR) {
                if (uri !in directories) directories[uri] = PickerDirectory(uri, name)
                continue
            }
            if (uri in files) continue
            if (files.size == MAX_FILES) {
                incomplete = true
                break
            }
            val size = if (sizeColumn >= 0 && cursor.getType(sizeColumn) == Cursor.FIELD_TYPE_INTEGER) {
                cursor.getLong(sizeColumn).takeIf { it >= 0 }
            } else null
            val modified = if (modifiedColumn >= 0 && cursor.getType(modifiedColumn) == Cursor.FIELD_TYPE_INTEGER) {
                cursor.getLong(modifiedColumn).takeIf { it > 0 }
            } else null
            files[uri] = PickerFolderFile(id = uri, name = name, format = requireNotNull(format), sizeBytes = size, dateMillis = modified)
        }
        val providerError = cursor.extras?.containsKey(DocumentsContract.EXTRA_ERROR) == true
        return PickerFolderState(label = label, files = files.values.toList(), loading = false,
            failed = providerError && files.isEmpty() && directories.isEmpty(), incomplete = incomplete || providerError,
            directories = directories.values.toList())
    }

    private fun Cursor.string(column: Int): String? =
        if (column >= 0 && getType(column) == Cursor.FIELD_TYPE_STRING) getString(column) else null

    private fun failed(label: String? = null) = PickerFolderState(label = label, failed = true)
}

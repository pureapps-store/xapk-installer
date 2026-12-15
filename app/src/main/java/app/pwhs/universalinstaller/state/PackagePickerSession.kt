package app.pwhs.universalinstaller.state

import android.content.Context
import android.net.Uri
import app.pwhs.core.install.packageFileFormats
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import app.pwhs.universalinstaller.presentation.product.PickerFolderSummary
import app.pwhs.universalinstaller.presentation.product.PickerDirectory
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.ProductPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private const val FOLDER_SUMMARIES_TIMEOUT_MS = 4_000L

/** The folder and its temporary grant live only for this activity's ViewModel lifetime. */
internal class PackagePickerSession(private val context: Context, private val scope: CoroutineScope) {
    private var tree: Uri? = null
    private var grantedRootLabel: String? = null
    private var listing: Job? = null
    private var retained: ProductPage.Picker? = null
    private var reviewReturnDepth: Int? = null
    private val directories = ArrayDeque<PickerDirectory>()
    private val current = MutableStateFlow<ProductPage.Picker?>(null)
    val page = current.asStateFlow()
    val hasTree get() = tree != null
    val isSharedStorage get() = retained?.sharedStorage == true

    fun enter(uri: Uri?) {
        tree = uri
        grantedRootLabel = null
        openGrantedFolder()
    }

    fun openGrantedFolder() {
        reviewReturnDepth = null
        directories.clear()
        loadLocation(sharedStorage = false)
    }

    fun openSharedStorage() {
        val root = PickerDirectory(
            DevicePackageFiles.primaryStorage.path, context.getString(R.string.picker_internal_storage),
        )
        val cachedRoot = retained?.takeIf { it.sharedStorage && directories.singleOrNull()?.id == root.id }
        tree = null
        reviewReturnDepth = null
        directories.clear()
        directories.addLast(root)
        if (cachedRoot == null) {
            loadLocation(sharedStorage = true)
        } else {
            retained = cachedRoot.copy(sessionKey = UUID.randomUUID().toString(), locatedFileId = null)
            val folder = cachedRoot.folder
            val showLoading = folder.loading || folder.failed || folder.needsDeviceAccess || !DevicePackageFiles.hasAccess(context)
            refresh(showLoading)
        }
    }

    fun showStorageLocations() {
        directories.clear()
        loadLocation(sharedStorage = true)
    }

    fun canReopenContainingFolder(source: Uri): Boolean = tree != null &&
        retained?.folder?.files?.any { it.id == source.toString() } == true

    fun reopenContainingFolder(source: Uri): Boolean {
        if (!canReopenContainingFolder(source)) return false
        reviewReturnDepth = directories.size
        loadLocation(sharedStorage = false, locatedFileId = source.toString())
        return true
    }

    fun openFileLocation(path: List<PickerDirectory>, locatedFileId: String?) {
        tree = null
        directories.clear()
        directories.addAll(path)
        reviewReturnDepth = directories.size
        loadLocation(sharedStorage = true, locatedFileId = locatedFileId)
    }

    fun enterDirectory(id: String) {
        val folder = current.value?.folder ?: return
        if (folder.loading || folder.failed || directories.size >= 64 || directories.any { it.id == id }) return
        val directory = folder.directories.firstOrNull { it.id == id } ?: return
        directories.addLast(directory)
        loadLocation(isSharedStorage)
    }

    fun back() {
        // Shared storage starts at a volume root. Storage locations is accessible through navigation,
        // but Android Back from the root returns to the screen that opened Directory.
        val returnDepth = reviewReturnDepth ?: if (isSharedStorage) 1 else 0
        if (directories.size <= returnDepth) {
            close()
        } else {
            directories.removeLast()
            loadLocation(isSharedStorage)
        }
    }

    fun openBreadcrumb(index: Int) {
        val folder = current.value?.folder ?: return
        if (index !in 0..directories.size) return
        if (index == directories.size) {
            if (!folder.loading) refresh()
            return
        }
        while (directories.size > index) directories.removeLast()
        loadLocation(isSharedStorage)
    }

    private fun breadcrumbs(sharedStorage: Boolean): List<String> {
        val root = if (sharedStorage) context.getString(R.string.picker_storage_locations)
            else grantedRootLabel ?: context.getString(R.string.picker_folder_fallback)
        return listOf(root) + directories.map(PickerDirectory::name)
    }

    private fun loadLocation(sharedStorage: Boolean, locatedFileId: String? = null) {
        listing?.cancel()
        retained = ProductPage.Picker(
            PickerFolderState(
                label = directories.lastOrNull()?.name,
                loading = sharedStorage || tree != null,
                failed = !sharedStorage && tree == null,
            ),
            UUID.randomUUID().toString(), sharedStorage, breadcrumbs(sharedStorage), locatedFileId,
        )
        open()
        refresh()
    }

    fun open() {
        current.value = retained
    }

    fun refresh() = refresh(showLoading = true)

    private fun refresh(showLoading: Boolean) {
        val uri = tree
        val previous = retained ?: return
        if (uri == null && !previous.sharedStorage) return
        val path = directories.lastOrNull()?.id
        listing?.cancel()
        current.value = if (showLoading) previous.copy(folder = previous.folder.copy(loading = true)) else previous
        listing = scope.launch {
            val result = if (previous.sharedStorage) withContext(Dispatchers.IO) {
                val checkCancelled = currentCoroutineContext()::ensureActive
                try {
                    DevicePackageFiles.browse(context, path, checkCancelled)
                } catch (_: SecurityException) {
                    PickerFolderState(failed = true)
                }
            } else {
                val resolver = context.contentResolver
                val grantedTree = checkNotNull(uri)
                val folder = PickerFolderReader.read(resolver, grantedTree, path)
                val summaries = mutableMapOf<String, PickerFolderSummary>()
                // A slow document provider should only delay the directory once, even with many child folders.
                withTimeoutOrNull(FOLDER_SUMMARIES_TIMEOUT_MS) {
                    for (directory in folder.directories) {
                        val child = PickerFolderReader.read(resolver, grantedTree, directory.id)
                        if (child.failed) continue
                        val formats = child.files.mapTo(mutableSetOf(), PickerFolderFile::format)
                        summaries[directory.id] = PickerFolderSummary(child.files.size, packageFileFormats.filter { it in formats })
                    }
                }
                folder.copy(directories = folder.directories.map { it.copy(summary = summaries[it.id]) })
            }
            ensureActive()
            if (!previous.sharedStorage && path == null) grantedRootLabel = result.label ?: grantedRootLabel
            retained = previous.copy(
                folder = result,
                breadcrumbs = breadcrumbs(previous.sharedStorage),
                locatedFileId = retained?.locatedFileId,
            )
            if (current.value != null) current.value = retained
        }
    }

    fun selectedUri(id: String): Uri? {
        val folder = current.value?.folder ?: return null
        if (isSharedStorage) {
            if (!DevicePackageFiles.hasAccess(context) || folder.loading || folder.failed) return null
            return folder.files.firstOrNull { it.id == id }?.id?.let(Uri::parse)
        }
        val uri = tree ?: return null
        return PickerFolderReader.selectedUri(uri, folder, id)
    }

    fun close() {
        reviewReturnDepth = null
        if (retained?.locatedFileId != null) retained = retained?.copy(locatedFileId = null)
        current.value = null
    }
}

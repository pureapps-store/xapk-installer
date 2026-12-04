package app.pwhs.universalinstaller.state

import android.content.Context
import android.net.Uri
import app.pwhs.core.install.packageFileFormats
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID

/** The folder and its temporary grant live only for this activity's ViewModel lifetime. */
internal class PackagePickerSession(private val context: Context, private val scope: CoroutineScope) {
    private var tree: Uri? = null
    private var grantedRootLabel: String? = null
    private var listing: Job? = null
    private var retained: ProductPage.Picker? = null
    private var reviewReturnDepth: Int? = null
    private val directories = ArrayDeque<PickerDirectory>()
    private val previewSlot = Semaphore(1)
    private val current = MutableStateFlow<ProductPage.Picker?>(null)
    val page = current.asStateFlow()
    val hasTree get() = tree != null
    val isSharedStorage get() = retained?.sharedStorage == true

    fun enter(uri: Uri?) {
        tree = uri
        grantedRootLabel = null
        directories.clear()
        loadLocation(sharedStorage = false)
    }

    fun openSharedStorage() {
        if (isSharedStorage && directories.isNotEmpty()) {
            open()
            refresh()
        } else {
            tree = null
            directories.clear()
            addPrimaryStorageBreadcrumb()
            loadLocation(sharedStorage = true)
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
        open()
        refresh()
        return true
    }

    fun openFileLocation(path: List<PickerDirectory>) {
        tree = null
        directories.clear()
        directories.addAll(path)
        reviewReturnDepth = directories.size
        loadLocation(sharedStorage = true)
    }

    private fun addPrimaryStorageBreadcrumb() {
        directories.addLast(PickerDirectory(
            DevicePackageFiles.primaryStorage.path, context.getString(R.string.picker_internal_storage),
        ))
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

    private fun loadLocation(sharedStorage: Boolean) {
        listing?.cancel()
        retained = ProductPage.Picker(
            PickerFolderState(label = directories.lastOrNull()?.name, failed = !sharedStorage && tree == null),
            UUID.randomUUID().toString(), sharedStorage, breadcrumbs(sharedStorage),
        )
        open()
        refresh()
    }

    fun open() {
        current.value = retained
    }

    fun refresh() {
        val uri = tree
        val previous = retained ?: return
        if (uri == null && !previous.sharedStorage) return
        val path = directories.lastOrNull()?.id
        listing?.cancel()
        current.value = previous.copy(folder = previous.folder.copy(loading = true))
        listing = scope.launch {
            val result = if (previous.sharedStorage) withContext(Dispatchers.IO) {
                val checkCancelled = currentCoroutineContext()::ensureActive
                try {
                    DevicePackageFiles.browse(context, path, checkCancelled)
                } catch (_: SecurityException) {
                    PickerFolderState(failed = true)
                }
            } else PickerFolderReader.read(context.contentResolver, checkNotNull(uri), path)
            ensureActive()
            if (!previous.sharedStorage && path == null) grantedRootLabel = result.label ?: grantedRootLabel
            retained = previous.copy(folder = result, breadcrumbs = breadcrumbs(previous.sharedStorage))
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

    suspend fun folderFormats(id: String): List<String> = previewSlot.withPermit {
        val page = current.value ?: return@withPermit emptyList()
        if (page.folder.loading || page.folder.failed || page.folder.directories.none { it.id == id }) {
            return@withPermit emptyList()
        }
        val formats = if (page.sharedStorage) withContext(Dispatchers.IO) {
            val checkCancelled = currentCoroutineContext()::ensureActive
            try {
                DevicePackageFiles.folderFormats(context, id, checkCancelled)
            } catch (_: SecurityException) {
                emptySet()
            }
        } else {
            val grantedTree = tree ?: return@withPermit emptyList()
            PickerFolderReader.read(context.contentResolver, grantedTree, id).files.mapTo(mutableSetOf(), PickerFolderFile::format)
        }
        packageFileFormats.filter { it in formats }
    }

    fun close() {
        reviewReturnDepth = null
        current.value = null
    }
}

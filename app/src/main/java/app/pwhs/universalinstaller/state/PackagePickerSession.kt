package app.pwhs.universalinstaller.state

import android.content.ContentResolver
import android.net.Uri
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import app.pwhs.universalinstaller.presentation.product.ProductPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** The folder and its temporary grant live only for this activity's ViewModel lifetime. */
internal class PackagePickerSession(private val resolver: ContentResolver, private val scope: CoroutineScope) {
    private var tree: Uri? = null
    private var listing: Job? = null
    private var retained: ProductPage.Picker? = null
    private val current = MutableStateFlow<ProductPage.Picker?>(null)
    val page = current.asStateFlow()
    val hasTree get() = tree != null

    fun enter(uri: Uri?) {
        listing?.cancel()
        tree = uri
        retained = ProductPage.Picker(PickerFolderState(failed = uri == null), UUID.randomUUID().toString())
        open()
        if (uri != null) refresh()
    }

    fun open() {
        current.value = retained
    }

    fun refresh() {
        val uri = tree ?: return
        val previous = retained ?: return
        listing?.cancel()
        current.value = previous.copy(folder = previous.folder.copy(loading = true))
        listing = scope.launch {
            val result = PickerFolderReader.read(resolver, uri)
            ensureActive()
            retained = previous.copy(folder = result)
            if (current.value != null) current.value = retained
        }
    }

    fun selectedUri(id: String): Uri? {
        val uri = tree ?: return null
        val folder = current.value?.folder ?: return null
        return PickerFolderReader.selectedUri(uri, folder, id)
    }

    fun close() {
        current.value = null
    }
}

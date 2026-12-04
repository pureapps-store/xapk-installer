package app.pwhs.universalinstaller.state

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PickerFolderReaderTest {
    private val tree = DocumentsContract.buildTreeDocumentUri("fixture.local", "opaque/root")

    @Test
    fun selectionRequiresCurrentMembershipAndSameTreeEvenForOpaqueIds() {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val opaque = "content://not-an-authority-for-this-read/a?#/c"
        val child = DocumentsContract.buildDocumentUriUsingTree(tree, opaque)
        val folder = PickerFolderState(files = listOf(PickerFolderFile(child.toString(), "notes.apk", "APK", null)))
        assertEquals(child, PickerFolderReader.selectedUri(tree, folder, child.toString()))
        assertNull(PickerFolderReader.selectedUri(tree, folder, "unlisted"))
        assertNull(PickerFolderReader.selectedUri(tree, folder.copy(loading = true), child.toString()))
        assertNull(PickerFolderReader.selectedUri(DocumentsContract.buildTreeDocumentUri("other", rootId), folder, child.toString()))
        assertNull(PickerFolderReader.selectedUri(DocumentsContract.buildTreeDocumentUri(tree.authority, "other"), folder, child.toString()))
        val self = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        val wrong = DocumentsContract.buildDocumentUri("other", opaque)
        for (bad in listOf(self, wrong, tree, Uri.parse("file:///tmp/file.apk"))) {
            val forged = folder.copy(files = listOf(folder.files.single().copy(id = bad.toString())))
            assertNull(PickerFolderReader.selectedUri(tree, forged, bad.toString()))
        }
    }

    @Test
    fun listsDirectNamedFilesWithoutOpeningThemAndReadsOnlyTheChosenChild() = runBlocking {
        val opaque = "volume:notes/1?section#folder"
        val provider = FolderFixture {
            rows().apply {
                addRow(arrayOf<Any?>(opaque, "Pocket.Apk", "application/octet-stream", null))
                addRow(arrayOf<Any?>(opaque, "Duplicate.apk", "application/octet-stream", 91))
                addRow(arrayOf<Any?>("two", "Pocket.xApK", "application/zip", -1))
                addRow(arrayOf<Any?>("three", "Splits.apks", "application/zip", 72))
                addRow(arrayOf<Any?>("four", "More.apkm", "application/zip", 19))
                addRow(arrayOf<Any?>("directory", "Unopened.apk", Document.MIME_TYPE_DIR, null))
                addRow(arrayOf<Any?>("doc", "receipt.txt", "text/plain", 2))
                addRow(arrayOf<Any?>("unknown", null, "application/octet-stream", null))
                addRow(arrayOf<Any?>("uncertain", "Maybe.apk", null, 0))
                addRow(arrayOf<Any?>(null, "Missing ID.apk", "application/zip", 5))
                addRow(arrayOf<Any?>(DocumentsContract.getTreeDocumentId(tree), "Root.apk", "application/zip", 5))
            }
        }
        val resolver = resolverFor(provider)
        val state = PickerFolderReader.read(resolver, tree)
        assertFalse(state.failed)
        assertTrue(state.incomplete)
        assertEquals("Fixture folder", state.label)
        assertEquals(listOf("Pocket.Apk", "Pocket.xApK", "Splits.apks", "More.apkm"), state.files.map { it.name })
        assertEquals(listOf("APK", "XAPK", "APKS", "APKM"), state.files.map { it.format })
        assertEquals(listOf(null, null, 72L, 19L), state.files.map { it.sizeBytes })
        assertEquals(listOf("Unopened.apk"), state.directories.map { it.name })
        assertEquals(2, provider.queries.size)
        assertTrue(provider.opens.isEmpty())
        val selected = requireNotNull(PickerFolderReader.selectedUri(tree, state, state.files.first().id))
        assertEquals(opaque, DocumentsContract.getDocumentId(selected))
        assertArrayEquals(FIXTURE_BYTES, resolver.openInputStream(selected)!!.use { it.readBytes() })
        assertEquals(listOf(selected), provider.opens)
    }

    @Test
    fun readsChildDirectoryWithinTheGrantedTreeAndRejectsAnUnrelatedTree() = runBlocking {
        val child = DocumentsContract.buildDocumentUriUsingTree(tree, "nested/folder")
        val provider = FolderFixture {
            rows().apply { addRow(arrayOf<Any?>("package", "Reader.apk", "application/zip", 8)) }
        }
        val resolver = resolverFor(provider)
        assertEquals(listOf("Reader.apk"), PickerFolderReader.read(resolver, tree, child.toString()).files.map { it.name })
        assertTrue(DocumentsContract.buildChildDocumentsUriUsingTree(tree, "nested/folder") in provider.queries)
        val forged = DocumentsContract.buildDocumentUriUsingTree(
            DocumentsContract.buildTreeDocumentUri("fixture.local", "different-root"), "nested/folder",
        )
        assertTrue(PickerFolderReader.read(resolver, tree, forged.toString()).failed)
        assertEquals(2, provider.queries.size)
    }

    @Test
    fun limitsRowsExaminedAndEligibleFilesEvenWhenProviderIgnoresRequestedLimit() = runBlocking {
        val manyEntries = FolderFixture {
            rows().apply {
                repeat(512) { addRow(arrayOf<Any?>(it.toString(), "unrelated.txt", "text/plain", 1)) }
                addRow(arrayOf<Any?>("late", "Outside the window.apk", "application/zip", 12))
            }
        }
        val skipped = PickerFolderReader.read(resolverFor(manyEntries), tree)
        assertTrue(skipped.incomplete)
        assertTrue(skipped.files.isEmpty())

        val manyPackages = FolderFixture {
            rows().apply { repeat(125) { addRow(arrayOf<Any?>(it.toString(), "file$it.apk", "application/zip", 9)) } }
        }
        val bounded = PickerFolderReader.read(resolverFor(manyPackages), tree)
        assertTrue(bounded.incomplete)
        assertEquals(100, bounded.files.size)
        assertEquals("file99.apk", bounded.files.last().name)
        assertTrue(manyPackages.opens.isEmpty())
    }

    @Test
    fun missingOptionalSizeAndLoadingProviderReturnUsablePartialList() = runBlocking {
        val provider = FolderFixture {
            MatrixCursor(arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_DOCUMENT_ID)).apply {
                addRow(arrayOf<Any?>("available.apk", "application/zip", "available"))
                extras = Bundle().apply { putBoolean(DocumentsContract.EXTRA_LOADING, true) }
            }
        }
        val folder = PickerFolderReader.read(resolverFor(provider), tree)
        assertTrue(folder.incomplete)
        assertFalse(folder.failed)
        assertNull(folder.files.single().sizeBytes)
        assertTrue(PickerFolderReader.read(resolverFor(provider), Uri.parse("file:///folder")).failed)
    }

    @Test
    fun cancelingTheCallerSignalsTheProvider() = runBlocking {
        val started = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val provider = FolderFixture { signal ->
            signal!!.setOnCancelListener { cancelled.countDown() }
            started.countDown()
            cancelled.await(8, TimeUnit.SECONDS)
            signal.throwIfCanceled()
            rows()
        }
        val reader = async(Dispatchers.Default) { PickerFolderReader.read(resolverFor(provider), tree) }
        try {
            assertTrue(withContext(Dispatchers.IO) { started.await(3, TimeUnit.SECONDS) })
            withTimeout(2_000) { reader.cancelAndJoin() }
            assertTrue(withContext(Dispatchers.IO) { cancelled.await(2, TimeUnit.SECONDS) })
        } finally {
            reader.cancel()
            cancelled.countDown()
        }
    }

    @Test
    fun providerThatIgnoresCancellationCannotHoldThePickerOpen() = runBlocking {
        val release = CountDownLatch(1)
        val provider = FolderFixture {
            release.await(12, TimeUnit.SECONDS)
            rows()
        }
        try {
            val result = withTimeout(8_000) { PickerFolderReader.read(resolverFor(provider), tree) }
            assertTrue(result.failed)
            assertTrue(result.files.isEmpty())
        } finally {
            release.countDown()
        }
    }

    private fun resolverFor(provider: FolderFixture): ContentResolver {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return ContentResolver.wrap(provider)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        provider.attachInfo(context, ProviderInfo().apply {
            authority = tree.authority
            applicationInfo = context.applicationInfo
            exported = false
        })
        // Public legacy test API, supplied by the platform on Android 7/8 and as a test library on Android 9.
        val legacy = Class.forName("android.test.mock.MockContentResolver")
        val resolver = legacy.getConstructor(Context::class.java).newInstance(context) as ContentResolver
        legacy.getMethod("addProvider", String::class.java, ContentProvider::class.java)
            .invoke(resolver, tree.authority, provider)
        return resolver
    }

    /** In-process provider, scoped to this test. No exported test components or storage permissions. */
    private inner class FolderFixture(private val children: (CancellationSignal?) -> Cursor) : ContentProvider() {
        val queries = mutableListOf<Uri>()
        val opens = mutableListOf<Uri>()
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, queryArgs: Bundle?, cancellationSignal: CancellationSignal?): Cursor {
            queries.add(uri)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            return when (uri) {
                DocumentsContract.buildDocumentUriUsingTree(tree, rootId),
                DocumentsContract.buildDocumentUriUsingTree(tree, "nested/folder") ->
                    MatrixCursor(arrayOf(Document.COLUMN_DISPLAY_NAME)).apply { addRow(arrayOf<Any?>("Fixture folder")) }
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId),
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, "nested/folder") -> children(cancellationSignal)
                else -> error("Unexpected nested query")
            }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) =
            query(uri, projection, null, null)
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
            sortOrder: String?, cancellationSignal: CancellationSignal?) = query(uri, projection, null, cancellationSignal)
        override fun getType(uri: Uri) = "application/octet-stream"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (uri != DocumentsContract.buildDocumentUriUsingTree(tree, "volume:notes/1?section#folder") || mode != "r") {
                throw FileNotFoundException()
            }
            opens.add(uri)
            val pipe = ParcelFileDescriptor.createPipe()
            ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { it.write(FIXTURE_BYTES) }
            return pipe[0]
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
            throw UnsupportedOperationException()
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    }

    private fun rows() = MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE))

    companion object {
        private val FIXTURE_BYTES = byteArrayOf(1, 7, 12)
    }
}

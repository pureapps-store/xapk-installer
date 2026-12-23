package app.pwhs.universalinstaller

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.transfer.Offer
import app.pwhs.universalinstaller.transfer.receivedUris
import app.pwhs.universalinstaller.transfer.saveReceived
import java.io.File
import java.io.IOException
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class ReceivedFilesTest {
    @Test fun consecutiveReceiptsSurviveInterruptedRetry() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        // A private, disposable subtree inside the configured provider root.
        val sandbox = File(app.filesDir, "received/$id")
        val context = object : ContextWrapper(app) {
            override fun getFilesDir() = sandbox
            override fun getSharedPreferences(name: String, mode: Int) =
                app.getSharedPreferences("qa-$id", Context.MODE_PRIVATE)
        }
        val offer = Offer("QA", "audit-$id.apk", 3)
        val files = mutableListOf<android.net.Uri>()
        try {
            repeat(2) { index ->
                files += saveReceived(context, offer) { it.write(byteArrayOf(1,2,index.toByte())) }
            }
            assertThrows(IOException::class.java) {
                saveReceived(context, offer) { it.write(1); throw IOException("Connection interrupted") }
            }
            assertNotEquals(files.first(), files.last())
            files.forEachIndexed { index, uri ->
                assertArrayEquals(byteArrayOf(1,2,index.toByte()),
                    app.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
            }
            assertEquals(files.map { it.toString() }.toSet(), receivedUris(context))
            assertFalse(sandbox.walk().any { it.extension == "part" })
        } finally {
            if (Build.VERSION.SDK_INT >= 29) files.forEach { app.contentResolver.delete(it, null, null) }
            sandbox.deleteRecursively()
            context.getSharedPreferences("tv-downloads", 0).edit().clear().commit()
        }
    }
}

package app.pwhs.universalinstaller

import android.net.Uri
import android.webkit.WebView
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.presentation.product.LegalDocumentClient
import org.junit.Assert.*
import org.junit.Test

class LegacyNavigationTest {
    @Suppress("DEPRECATION")
    @Test fun oldWebViewsKeepOnlyDocumentAnchorsAndReportFailure() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val uri = Uri.parse("https://pureapps.com/privacy/")
            val opened = mutableListOf<Uri>()
            var failed = false
            val client = LegalDocumentClient(uri, { opened.add(it) }, {}, { failed = true })
            val view = WebView(instrumentation.targetContext)
            try {
                assertFalse(client.shouldOverrideUrlLoading(view, "$uri#section"))
                assertTrue(client.shouldOverrideUrlLoading(view, "https://other.example/"))
                assertTrue(client.shouldOverrideUrlLoading(view, "file:///android_asset/private"))
                assertTrue(opened.isEmpty())
                client.onReceivedError(view, -2, "Offline", uri.toString())
                assertTrue(failed)
            } finally {
                view.destroy()
            }
        }
    }
}

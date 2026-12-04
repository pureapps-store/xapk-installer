package app.pwhs.universalinstaller

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenWithTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val download = Uri.parse("content://downloads/public_downloads/42")

    @Test
    fun acceptsPackageTypesAndGenericDownloadTypesWithOpaqueUris() {
        for (mime in listOf(
            "application/vnd.android.package-archive",
            "application/xapk-package-archive",
            "application/x-xapk",
            "application/apks",
            "application/vnd.apkm",
            "application/octet-stream",
            "application/zip",
            "application/x-zip-compressed",
        )) {
            assertTrue(mime, offersOpenWith(download, mime))
        }
    }

    @Test
    fun excludesUnrelatedTypesAndNonContentUrls() {
        assertFalse(offersOpenWith(download, "application/pdf"))
        assertFalse(offersOpenWith(download, "text/plain"))
        assertFalse(offersOpenWith(Uri.parse("https://example.com/example.xapk"), "application/octet-stream"))
        assertFalse(offersOpenWith(Uri.parse("file:///sdcard/Download/example.xapk"), "application/zip"))
    }

    private fun offersOpenWith(uri: Uri, mime: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .any { it.activityInfo.name == MainActivity::class.java.name }
    }
}

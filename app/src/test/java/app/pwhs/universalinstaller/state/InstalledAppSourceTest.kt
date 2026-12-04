package app.pwhs.universalinstaller.state

import android.content.pm.PackageInstaller
import app.pwhs.core.install.PackageFormat
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstalledAppSourceTest {
    @Test
    fun reportsStoreAndFileInstallsWithoutGuessingTheirFormat() {
        val pureApps = "com.example.installer"
        fun source(installer: String?, type: Int? = null, systemApp: Boolean = false, initiatingApp: String? = null) =
            classifyInstallSource(installer, type, pureApps, systemApp, initiatingApp)

        assertEquals(AppInstallSource.GooglePlay, source("com.android.vending"))
        assertEquals(AppInstallSource.PureApps, source(pureApps))
        assertEquals(AppInstallSource.PureApps, source("com.android.packageinstaller", initiatingApp = pureApps))
        assertEquals(AppInstallSource.GooglePlay, source("com.android.vending", initiatingApp = pureApps))
        assertEquals(AppInstallSource.PackageFile, source("com.android.packageinstaller"))
        assertEquals(AppInstallSource.PackageFile, source(null, PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE))
        assertEquals(AppInstallSource.PackageFile, source("browser", PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE))
        assertEquals(AppInstallSource.OtherStore, source("another.store", PackageInstaller.PACKAGE_SOURCE_STORE))
        assertEquals(AppInstallSource.System, source(null, systemApp = true))
        assertEquals(AppInstallSource.Unknown, source("unrecognized"))
        assertEquals(AppInstallSource.Unknown, source(null))
    }

    @Test
    fun inspectedFormatSurvivesJournalReloadAndAppliesOnlyToThatInstall() {
        val packageName = "com.example.reader"
        val operation = Operation(
            id = "install", fileId = null, label = "Reader", packageName = packageName,
            selectedSplits = listOf("base.apk"), expansionRequired = false, startedAt = 100,
            fileName = "renamed.apk", fileInstallSource = PackageFormat.APKM.toFileInstallSource("renamed.apk"),
        )
        val failed = HistoryRecord(operation.copy(id = "retry", startedAt = 110), 122, Outcome.Failed)
        val installed = HistoryRecord(operation, 120, Outcome.Installed)
        val oldInstall = HistoryRecord(
            operation.copy(id = "older", startedAt = 80, fileName = "Reader.XaPk", fileInstallSource = null),
            95, Outcome.Partial,
        )
        val state = JournalState(history = listOf(failed, installed, oldInstall))
        val restored = Json.decodeFromString(JournalState.serializer(), Json.encodeToString(JournalState.serializer(), state))
        assertEquals(AppInstallSource.Apkm, restored.recordedFileInstallSource(packageName, 115))
        assertEquals(AppInstallSource.Xapk, restored.recordedFileInstallSource(packageName, 92))
        assertNull(restored.recordedFileInstallSource(packageName, 121))
        assertNull(restored.recordedFileInstallSource("com.example.other", 115))
        assertEquals(AppInstallSource.Apks, PackageFormat.APKS.toFileInstallSource("reader.apks"))
        assertEquals(AppInstallSource.ApkPlus, PackageFormat.APKS.toFileInstallSource("reader.apk+"))
        assertEquals(AppInstallSource.PackageFile, Json.decodeFromString(AppInstallSource.serializer(), "\"Apk\""))
    }
}

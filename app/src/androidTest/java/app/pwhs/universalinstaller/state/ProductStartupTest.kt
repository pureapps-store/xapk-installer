package app.pwhs.universalinstaller.state

import app.pwhs.universalinstaller.hasInstallAccessForTest
import android.app.Application
import android.app.UiModeManager
import android.content.ComponentName
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.provider.Settings
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.view.ContextThemeWrapper
import android.widget.ProgressBar
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.core.content.res.use
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.core.install.InstalledRelation
import app.pwhs.core.install.MAX_SELECTED_APKS
import app.pwhs.core.install.PackageInspectionException
import app.pwhs.core.install.PackageFormat
import app.pwhs.core.install.PackageInspector
import app.pwhs.core.install.PackageProblem
import app.pwhs.core.install.readDevicePackagePreview
import app.pwhs.universalinstaller.BuildConfig
import app.pwhs.universalinstaller.MainActivity
import app.pwhs.universalinstaller.launchFileAccessSettings
import app.pwhs.universalinstaller.launchTvPackagePicker
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
import app.pwhs.universalinstaller.presentation.product.DeviceAccess
import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductAssets
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.matchesInstalledArchive
import app.pwhs.universalinstaller.presentation.product.ProductLink
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.presentation.product.ProductTheme
import app.pwhs.universalinstaller.presentation.product.newestPackageFirst
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class ProductStartupTest {
    private val setupJournal by lazy {
        InstallerJournal(ApplicationProvider.getApplicationContext<Application>())
    }
    private var previousSetupComplete = false

    @Before
    fun completeAppsPermissionSetupForLibraryTests() {
        runBlocking {
            previousSetupComplete = setupJournal.read().appsPermissionSetupComplete
            setupJournal.edit { it.copy(appsPermissionSetupComplete = true) }
        }
    }

    @After
    fun restoreAppsPermissionSetup() {
        runBlocking {
            InstallerJournal(ApplicationProvider.getApplicationContext<Application>()).edit {
                it.copy(appsPermissionSetupComplete = previousSetupComplete)
            }
        }
    }

    @Test
    fun folderPreviewCountsOnlyDirectPackageFilesIncludingRepeatedFormats() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsFolderFormats-${UUID.randomUUID()}")
        check(folder.mkdirs())
        try {
            File(folder, "first.APK").createNewFile()
            File(folder, "second.apk").createNewFile()
            File(folder, "bundle.xapk").createNewFile()
            val subfolder = File(folder, "subfolder.apkm")
            check(subfolder.mkdir())
            File(subfolder, "nested.apks").createNewFile()
            val parent = DevicePackageFiles.browse(application, folder.parentFile!!.canonicalPath) {}
            val summary = checkNotNull(parent.directories.single { it.id == folder.canonicalPath }.summary)
            assertEquals(3, summary.packageCount)
            assertEquals(listOf("APK", "XAPK"), summary.formats)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun reopeningDirectoryStartsAtInternalStorageAndBackReturnsHome(): Unit = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val child = File(DevicePackageFiles.primaryStorage, "PureAppsBack-${UUID.randomUUID()}")
        check(child.mkdir())
        File(child, "test-package.apk").createNewFile()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }

        suspend fun awaitFolder(label: String) = withTimeout(5_000) {
            model.pickerPage.first { it?.folder?.label == label && !it.folder.loading }
        }

        try {
            val root = application.getString(R.string.picker_internal_storage)
            assertTrue(model.page.value is ProductPage.Home)
            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            val opened = awaitFolder(root)
            val openedChild = checkNotNull(opened?.folder?.directories?.firstOrNull { it.name == child.name })
            assertEquals(1, checkNotNull(openedChild.summary).packageCount)
            val childId = openedChild.id
            instrumentation.runOnMainSync { model.action(ProductAction.EnterDirectory(childId)) }
            awaitFolder(child.name)
            instrumentation.runOnMainSync { model.action(ProductAction.Back) }
            awaitFolder(root)
            instrumentation.runOnMainSync { model.action(ProductAction.EnterDirectory(childId)) }
            val nested = checkNotNull(awaitFolder(child.name))
            instrumentation.runOnMainSync { model.action(ProductAction.CloseDirectory) }
            assertNull(model.pickerPage.value)

            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            val reopened = checkNotNull(awaitFolder(root))
            assertEquals(listOf(root), reopened.breadcrumbs.drop(1))
            assertTrue(nested.sessionKey != reopened.sessionKey)
            assertEquals(openedChild, reopened.folder.directories.single { it.id == childId })
            instrumentation.runOnMainSync { model.action(ProductAction.Back) }
            assertNull(model.pickerPage.value)
            assertTrue(model.page.value is ProductPage.Home)
        } finally {
            model.viewModelScope.coroutineContext.job.cancelAndJoin()
            child.deleteRecursively()
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun transferDirectoryReturnsOnlySelectedPackageWithoutOpeningReview(): Unit = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resources = application.resources
        val original = Configuration(resources.configuration)
        val phone = Configuration(original).apply {
            uiMode = (uiMode and Configuration.UI_MODE_TYPE_MASK.inv()) or Configuration.UI_MODE_TYPE_NORMAL
        }
        val folder = File(DevicePackageFiles.primaryStorage, "PureAppsTransfer-${UUID.randomUUID()}")
        check(folder.mkdir())
        val apk = File(folder, "sample.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        File(folder, "bundle.xapk").writeBytes(byteArrayOf(4, 5))
        File(folder, "notes.txt").writeText("Not an installer")
        var model: ProductViewModel? = null
        try {
            instrumentation.runOnMainSync {
                resources.updateConfiguration(phone, resources.displayMetrics)
                model = ProductViewModel(application, SavedStateHandle())
            }
            val active = checkNotNull(model)
            withTimeout(10_000) { active.initialized.first { it } }
            instrumentation.runOnMainSync { active.action(ProductAction.SelectTab(ProductTab.Transfer)) }
            withTimeout(5_000) { active.page.first { it is ProductPage.Transfer } }
            instrumentation.runOnMainSync { active.action(ProductAction.ChooseTransferFile) }
            val root = withTimeout(5_000) { active.pickerPage.first { it != null && !it.folder.loading } }
            val directory = checkNotNull(root?.folder?.directories?.firstOrNull { it.name == folder.name })
            instrumentation.runOnMainSync { active.action(ProductAction.EnterDirectory(directory.id)) }
            val listing = withTimeout(5_000) {
                active.pickerPage.first { it?.folder?.label == folder.name && !it.folder.loading }
            }
            val files = checkNotNull(listing).folder.files
            assertEquals(setOf("sample.apk", "bundle.xapk"), files.map { it.name }.toSet())
            instrumentation.runOnMainSync {
                active.action(ProductAction.ChooseFolderFile(files.single { it.name == apk.name }.id))
            }
            val selected = withTimeout(5_000) {
                active.page.first { it is ProductPage.Transfer && !it.reading && it.file?.name == apk.name }
            } as ProductPage.Transfer
            assertEquals(apk.length(), selected.file?.sizeBytes)
            assertNull(active.pickerPage.value)
            instrumentation.runOnMainSync { active.action(ProductAction.ChooseTransferFile) }
            withTimeout(5_000) { active.pickerPage.first { it != null && !it.folder.loading } }
            instrumentation.runOnMainSync { active.action(ProductAction.Back) }
            assertNull(active.pickerPage.value)
            assertEquals(selected.file, (active.page.value as ProductPage.Transfer).file)
            instrumentation.runOnMainSync { active.action(ProductAction.ResetTransfer) }
            assertEquals(selected.file, (active.page.value as ProductPage.Transfer).file)
            instrumentation.runOnMainSync { active.action(ProductAction.SendAnotherFile) }
            assertNull((active.page.value as ProductPage.Transfer).file)
            instrumentation.runOnMainSync {
                active.action(ProductAction.SelectTab(ProductTab.Home))
                active.action(ProductAction.SelectTab(ProductTab.Transfer))
            }
            assertNull((active.page.value as ProductPage.Transfer).file)
        } finally {
            instrumentation.runOnMainSync { model?.transfer?.stop() }
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            instrumentation.runOnMainSync { resources.updateConfiguration(original, resources.displayMetrics) }
            folder.deleteRecursively()
        }
    }

    @Test
    fun mediaStoreDownloadUsesActualContainingFolder() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val application = ApplicationProvider.getApplicationContext<Application>()
        val resolver = application.contentResolver
        val relative = "Download/PureAppsLocation-${UUID.randomUUID()}/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Fixture.apk")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values))
        try {
            resolver.openOutputStream(uri)?.use { it.write(byteArrayOf(1, 2, 3)) }
            val expected = File(DevicePackageFiles.primaryStorage, relative).canonicalPath
            assertEquals(expected, DevicePackageFiles.mediaDirectory(application, uri))
            if (DevicePackageFiles.hasAccess(application)) {
                assertEquals(File(expected, "Fixture.apk"), DevicePackageFiles.resolveDirectoryFile(application, uri))
                val breadcrumbs = checkNotNull(DevicePackageFiles.directoryBreadcrumbs(application, expected))
                assertEquals(listOf("Internal storage", "Download", File(expected).name), breadcrumbs.map { it.name })
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    @Test
    fun fileLocationStartsAtTheContainingFolderAndBackClosesTheDirectory() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsLocation-${UUID.randomUUID()}")
        check(folder.mkdirs())
        val packageFile = File(folder, "Fixture.apk").apply { createNewFile() }
        val child = File(folder, "Nested").apply { mkdir() }
        val picker = PackagePickerSession(application, this)
        try {
            val path = checkNotNull(DevicePackageFiles.directoryBreadcrumbs(application, folder.canonicalPath))
            val targetId = DevicePackageFiles.uri(application, packageFile).toString()
            instrumentation.runOnMainSync { picker.openFileLocation(path, targetId) }
            val opened = withTimeout(5_000) { picker.page.first { it?.folder?.label == folder.name && !it.folder.loading } }
            assertEquals(listOf("Internal storage", "Download", folder.name), opened?.breadcrumbs?.drop(1))
            assertEquals(listOf(packageFile.name), opened?.folder?.files?.map { it.name })
            assertEquals(targetId, opened?.locatedFileId)
            instrumentation.runOnMainSync { picker.enterDirectory(child.canonicalPath) }
            withTimeout(5_000) { picker.page.first { it?.folder?.label == child.name && !it.folder.loading } }
            instrumentation.runOnMainSync { picker.back() }
            withTimeout(5_000) { picker.page.first { it?.folder?.label == folder.name && !it.folder.loading } }
            instrumentation.runOnMainSync { picker.back() }
            assertNull(picker.page.value)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun homeHasInstalledStorageBeforeForegroundScanWithoutAnIndex() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val index = File.createTempFile("home-cold-start-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index))
        }
        try {
            runBlocking { withTimeout(5_000) { model.initialized.first { it } } }
            val home = model.page.value as ProductPage.Home
            assertTrue("Home needs an installed-app summary before the foreground scan", home.storage.installed != null)
            assertNull(home.storage.installers)
        } finally {
            runBlocking { model.viewModelScope.coroutineContext.job.cancelAndJoin() }
            index.delete()
        }
    }

    @Test
    fun cachedLargestAppHasItsIconBeforeHomeIsRevealed() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidate = application.packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .firstOrNull { it.packageName != application.packageName &&
                it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 }
        assumeTrue("Requires a non-system launcher app to use as the cached largest app", candidate != null)
        val packageName = checkNotNull(candidate).packageName
        val cachedApp = ProductFile(
            "installed:$packageName", candidate.loadLabel(application.packageManager).toString(), "", 100L, 1L,
            packageName = packageName, installed = true, installedOnly = true,
        )
        val file = File.createTempFile("home-largest-icon-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(file)
        var model: ProductViewModel? = null
        try {
            index.save(DeviceAppsSnapshot(emptyList(), listOf(cachedApp),
                mapOf(packageName to InstalledAppPreview(cachedApp.name, canOpenApp = true))))
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                model = ProductViewModel(application, SavedStateHandle(), index)
            }
            val startupModel = checkNotNull(model)
            withTimeout(5_000) { startupModel.launchContentReady.first { it } }
            val largest = checkNotNull((startupModel.page.value as ProductPage.Home).storage.largestApp)
            assertEquals(packageName, largest.packageName)
            assertTrue("The largest app should have its real logo before Home appears", largest.installedIcon != null)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            file.delete()
        }
    }

    @Test
    fun archiveIconCacheReusesTheSameRevisionAcrossInstances() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val folder = File(application.cacheDir, "archive-icon-test-${UUID.randomUUID()}")
        val row = ProductFile("fixture", "fixture.apk", "APK", 100L, 1L, modifiedAtMillis = 100L)
        var reads = 0
        val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.GREEN)
        try {
            val first = PackageIconCache(folder).load(row) { reads++; bitmap.asImageBitmap() }
            assertTrue(first != null)
            val cached = PackageIconCache(folder).load(row) { reads++; null }
            assertTrue(cached != null)
            assertEquals(1, reads)
            val changed = row.copy(modifiedAtMillis = 200L)
            assertNull(PackageIconCache(folder).load(changed) { reads++; null })
            assertNull(PackageIconCache(folder).load(changed) { reads++; bitmap.asImageBitmap() })
            assertEquals(2, reads)
        } finally {
            bitmap.recycle()
            folder.deleteRecursively()
        }
    }

    @Test
    fun apkRefreshPublishesFilesBeforeReadingOnlyNewAndChangedMetadata() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryDownloads, "RefreshPreview-${UUID.randomUUID()}").apply { mkdirs() }
        val indexFile = File.createTempFile("refresh-preview-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val unchanged = File(folder, "unchanged.xapk").apply { writeText("fixture") }
        val modified = File(folder, "modified.xapk").apply { writeText("old") }
        val deleted = File(folder, "deleted.xapk").apply { writeText("delete") }
        val added = File(folder, "added.xapk").apply { writeText("new") }
        fun cached(file: File): ProductFile {
            val metadata = DevicePackageFiles.readFileMetadata(file)
            return ProductFile(DevicePackageFiles.uri(application, file).toString(), file.name, "XAPK",
                metadata.sizeBytes, 1L, discovered = true, modifiedAtMillis = metadata.modifiedAtMillis,
                packageName = "com.example.cached", version = "cached", requiresAdditionalApks = false,
                archiveDetails = ArchiveDetails(folder.path, null, emptyList()))
        }
        index.save(DeviceAppsSnapshot(listOf(cached(unchanged), cached(modified), cached(deleted)),
            emptyList(), emptyMap(), archiveSplitRequirementsIndexed = true))
        modified.writeText("modified fixture")
        check(deleted.delete())
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val inspected = java.util.Collections.synchronizedList(mutableListOf<String>())
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle(), index) { file, scratch, checkActive ->
                if (file.parentFile?.name == folder.name) {
                    inspected += file.name
                    started.countDown()
                    while (!release.await(50, TimeUnit.MILLISECONDS)) checkActive()
                    app.pwhs.core.install.DevicePackagePreview("com.example.updated", "updated", 22)
                } else readDevicePackagePreview(file, scratch, checkActive)
            }
        }
        try {
            withTimeout(10_000) { model.initialized.first { it } }
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            val initial = model.page.value as ProductPage.Files
            instrumentation.runOnMainSync {
                model.action(ProductAction.RefreshDeviceFiles)
                assertTrue((model.page.value as ProductPage.Files).manualRefreshInProgress)
            }
            val visible = withTimeout(15_000) {
                model.page.first { it is ProductPage.Files && !it.loading &&
                    it.completedDeviceRefreshes == initial.completedDeviceRefreshes + 1 } as ProductPage.Files
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val rows = visible.files.associateBy { it.name }
            assertEquals("cached", rows.getValue(unchanged.name).version)
            assertNull(rows.getValue(modified.name).version)
            assertNull(rows.getValue(added.name).version)
            assertTrue(rows.getValue(added.name).newSinceRefresh)
            assertFalse(rows.containsKey(deleted.name))
            instrumentation.runOnMainSync {
                model.action(ProductAction.OpenFile(rows.getValue(added.name).id))
                val review = model.page.value as ProductPage.Review
                assertEquals(added.name, review.packageReview.fileName)
                assertTrue(review.awaitingArchiveInstall)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Files && !(model.page.value as ProductPage.Files).loading)
            }
            release.countDown()
            val updated = withTimeout(15_000) {
                model.page.first { page -> page is ProductPage.Files &&
                    listOf(added, modified).all { expected ->
                        page.files.any { it.name == expected.name && it.version == "updated" }
                    } } as ProductPage.Files
            }
            assertEquals(setOf(added.name, modified.name), inspected.toSet())
            assertEquals(2, inspected.size)
            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
            withTimeout(15_000) {
                model.page.first { it is ProductPage.Files && !it.loading &&
                    it.completedDeviceRefreshes == updated.completedDeviceRefreshes + 1 }
            }
            assertEquals(2, inspected.size)
        } finally {
            release.countDown()
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            folder.deleteRecursively()
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun installedAppsPublishBeforeDetailsAndReuseUnchangedRevisions() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previousSettings = setupJournal.read()
        setupJournal.edit { it.copy(hideInstalledApps = false) }
        val indexFile = File.createTempFile("fast-installed-", ".json", application.cacheDir)
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val inspections = java.util.concurrent.atomic.AtomicInteger()
        val changed = java.util.concurrent.atomic.AtomicBoolean()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(indexFile),
                queryInstalledPackage = { name, flags ->
                    if (name == application.packageName &&
                        flags and android.content.pm.PackageManager.GET_PERMISSIONS != 0) {
                        inspections.incrementAndGet()
                        started.countDown()
                        check(release.await(20, TimeUnit.SECONDS))
                    }
                    application.packageManager.getPackageInfo(name, flags).apply {
                        if (name == application.packageName && changed.get()) lastUpdateTime += 60_000L
                    }
                })
        }
        try {
            withTimeout(10_000) { model.initialized.first { it } }
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Files)) }
            val visible = withTimeout(15_000) {
                model.page.first { page -> page is ProductPage.Files && !page.loading &&
                    page.files.any { it.packageName == application.packageName } } as ProductPage.Files
            }
            val self = visible.files.single { it.packageName == application.packageName }
            assertTrue(self.installedOnly)
            assertEquals(application.applicationInfo.loadLabel(application.packageManager).toString(), self.appsDisplayName)
            assertTrue(started.await(5, TimeUnit.SECONDS))
            release.countDown()
            val enriched = withTimeout(15_000) {
                model.page.first { page -> page is ProductPage.Files &&
                    page.files.any { it.packageName == application.packageName && it.installedIcon != null && it.sizeBytes != null }
                } as ProductPage.Files
            }
            assertEquals(1, inspections.get())
            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
            val refreshed = withTimeout(15_000) {
                model.page.first { page -> page is ProductPage.Files && !page.loading &&
                    page.completedDeviceRefreshes == enriched.completedDeviceRefreshes + 1 } as ProductPage.Files
            }
            assertTrue(refreshed.files.single { it.packageName == application.packageName }.installedIcon != null)
            assertEquals(1, inspections.get())
            changed.set(true)
            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
            val changedVersion = withTimeout(15_000) {
                model.page.first { page -> page is ProductPage.Files && !page.loading &&
                    page.completedDeviceRefreshes == refreshed.completedDeviceRefreshes + 1 &&
                    page.files.any { it.packageName == application.packageName &&
                        it.modifiedAtMillis == (self.modifiedAtMillis ?: 0L) + 60_000L &&
                        it.installedIcon != null && it.sizeBytes != null }
                } as ProductPage.Files
            }
            assertEquals(2, inspections.get())
            assertTrue(changedVersion.files.single { it.packageName == application.packageName }.installedOnly)
        } finally {
            release.countDown()
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            setupJournal.edit { it.copy(hideInstalledApps = previousSettings.hideInstalledApps) }
            indexFile.delete()
        }
    }

    @Test
    fun installedIconCacheReusesUnchangedPackageRevisionAcrossInstances() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val directory = File(application.cacheDir, "installed-icon-test-${UUID.randomUUID()}")
        val row = ProductFile("installed:com.example.fixture", "Fixture", "", null, 1L,
            addedAtMillis = 1L, modifiedAtMillis = 2L, versionCode = 3L)
        val icon = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        icon.eraseColor(android.graphics.Color.GREEN)
        var reads = 0
        try {
            assertTrue(PackageIconCache(directory, maxPixels = 96).loadInstalled(row, "/fixture/base.apk", "en") {
                reads++; icon.asImageBitmap()
            } != null)
            assertTrue(PackageIconCache(directory, maxPixels = 96).loadInstalled(row, "/fixture/base.apk", "en") {
                reads++; null
            } != null)
            assertEquals(1, reads)
            assertNull(PackageIconCache(directory, maxPixels = 96).loadInstalled(
                row.copy(versionCode = 4L), "/fixture/base.apk", "en") { reads++; null })
            assertEquals(2, reads)
            assertTrue(PackageIconCache(directory, maxPixels = 96).loadInstalled(
                row.copy(versionCode = 4L), "/fixture/base.apk", "en") { reads++; icon.asImageBitmap() } != null)
            assertEquals(3, reads)
        } finally {
            icon.recycle()
            directory.deleteRecursively()
        }
    }

    @Test
    fun installedIndexDoesNotRestoreArchivePathsWithoutFileAccess() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(!DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val indexFile = File.createTempFile("installed-only-index-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val launcher = ProductFile("installed:${application.packageName}", "Cached installer", "", 100L, 1L,
            packageName = application.packageName, installed = true, installedOnly = true)
        val archive = ProductFile("private-archive", "Private.apk", "APK", 100L, 1L,
            packageName = "com.example.archived", discovered = true)
        index.save(DeviceAppsSnapshot(listOf(archive), listOf(launcher), mapOf(
            application.packageName to InstalledAppPreview(launcher.name, canOpenApp = true),
            "com.example.archived" to InstalledAppPreview("Archived", canOpenApp = false),
        ), true))
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
        try {
            withTimeout(10_000) { model.initialized.first { it } }
            val restored = checkNotNull(index.read())
            assertTrue(restored.archives.isEmpty())
            assertEquals(setOf(application.packageName), restored.installed.keys)
            assertEquals(launcher.id, restored.launchers.single().id)
            assertFalse(restored.archiveSplitRequirementsIndexed)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            indexFile.delete()
        }
    }

    @Test
    fun repeatedInstalledAppsRefreshPublishesLoadingAndCompletes() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val index = File.createTempFile("installed-refresh-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)) }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Files)) }
            var ready = runBlocking {
                withTimeout(15_000) {
                    model.page.first { it is ProductPage.Files && it.tab == ProductTab.Files && !it.loading } as ProductPage.Files
                }
            }
            repeat(3) {
                val before = ready
                instrumentation.runOnMainSync {
                    model.action(ProductAction.RefreshDeviceFiles)
                    val loading = model.page.value as ProductPage.Files
                    assertTrue(loading.showsLoadingIndicator)
                    assertTrue(loading.manualRefreshInProgress)
                    assertEquals(before.files, loading.files)
                    model.action(ProductAction.RefreshDeviceFiles)
                    assertEquals(loading, model.page.value)
                }
                ready = runBlocking {
                    withTimeout(15_000) {
                        model.page.first {
                            it is ProductPage.Files && !it.loading &&
                                it.completedDeviceRefreshes == before.completedDeviceRefreshes + 1
                        } as ProductPage.Files
                    }
                }
                assertFalse(ready.manualRefreshInProgress)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            index.delete()
        }
    }

    @Test
    fun appsListsPureAppsEvenWithoutFilesAccess() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(!DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val index = File.createTempFile("installed-self-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)) }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Files)) }
            val page = runBlocking {
                withTimeout(15_000) {
                    model.page.first { it is ProductPage.Files && it.tab == ProductTab.Files && !it.loading } as ProductPage.Files
                }
            }
            val self = page.files.single { it.packageName == application.packageName }
            assertTrue(self.installedOnly)
            assertEquals(application.applicationInfo.loadLabel(application.packageManager).toString(), self.appsDisplayName)
            instrumentation.runOnMainSync { model.action(ProductAction.OpenFile(self.id)) }
            val review = (model.page.value as ProductPage.Review).packageReview
            assertEquals(application.packageName, review.packageName)
            assertTrue(review.installedOnly)
            assertNull(review.problem)
            assertEquals(application.applicationInfo.sourceDir, review.installedBaseApkPath)
            assertTrue("PureApps must be shareable from Apps even without access to Downloads", review.canShare)
            instrumentation.runOnMainSync { model.action(ProductAction.ShareReviewedFile) }
            val share = runBlocking { withTimeout(5_000) { model.effects.first() } } as ProductEffect.Share
            assertEquals("${application.packageName}.apk", share.fileName)
            assertEquals("APK", share.format)
            application.contentResolver.openInputStream(share.uri).use { input ->
                File(application.applicationInfo.sourceDir).inputStream().use { source ->
                    // Verify every byte without retaining two APKs on low-heap devices.
                    val actual = java.io.DataInputStream(checkNotNull(input))
                    val expected = ByteArray(32 * 1024)
                    val buffer = ByteArray(expected.size)
                    while (true) {
                        val length = source.read(expected)
                        if (length < 0) break
                        actual.readFully(buffer, 0, length)
                        assertTrue((0 until length).all { expected[it] == buffer[it] })
                    }
                    assertEquals(-1, actual.read())
                }
            }
            assertThrows(java.io.FileNotFoundException::class.java) {
                application.contentResolver.openFileDescriptor(share.uri, "rw")?.close()
            }
            val stale = share.uri.buildUpon().path("/${application.packageName}/0").build()
            assertThrows(java.io.FileNotFoundException::class.java) {
                application.contentResolver.openInputStream(stale)?.close()
            }
        } finally {
            runBlocking { model.viewModelScope.coroutineContext.job.cancelAndJoin() }
            index.delete()
        }
    }

    @Test
    fun downloadsAppearOnHomeBeforeTheInitialScanFinishesAndAlsoInApks() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val index = File.createTempFile("home-downloads-", ".json", application.cacheDir)
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsRecent-${UUID.randomUUID()}")
        check(folder.mkdirs())
        val download = File(folder, "New download.apk").apply { writeText("Discovery fixture") }
        val id = DevicePackageFiles.uri(application, download.canonicalFile).toString()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)) }
        try {
            runBlocking {
                withTimeout(15_000) { model.initialized.first { it } }
                val homeResult = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeout(15_000) {
                        model.page.first { it is ProductPage.Home && it.recent.any { file -> file.id == id } } as ProductPage.Home
                    }
                }
                instrumentation.runOnMainSync { model.onForeground() }
                assertNull("Home should publish downloads while totals are still scanning", homeResult.await().storage.installers)
                instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
                withTimeout(15_000) {
                    model.page.first { it is ProductPage.Files && it.tab == ProductTab.Apks && it.files.any { file -> file.id == id } }
                }
            }
        } finally {
            runBlocking { model.viewModelScope.coroutineContext.job.cancelAndJoin() }
            index.delete()
            folder.deleteRecursively()
        }
    }

    @Test
    fun downloadedPackagesRemainVisibleAfterRestartAndCachedFailure() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsRestart-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val indexFile = File.createTempFile("restart-downloads-", ".json", application.cacheDir)
        val previousFilter = setupJournal.read().appsFormatFilter
        val apk = File(folder, "Downloaded.apk").apply { File(application.applicationInfo.sourceDir).copyTo(this) }
        val xapk = File(folder, "Downloaded.xapk").also { writeApksFixture(application, it) }
        val newFile = File(folder, "New package.xapk").also { writeApksFixture(application, it) }
        fun row(file: File, format: String) = ProductFile(
            DevicePackageFiles.uri(application, file.canonicalFile).toString(), file.name, format, file.length(),
            file.lastModified(), discovered = true, modifiedAtMillis = file.lastModified(),
            archiveDetails = ArchiveDetails(folder.path, null, emptyList()), requiresAdditionalApks = false,
        )
        val apkRow = row(apk, "APK").copy(requiresAdditionalApks = true)
        val locales = androidx.core.app.LocaleManagerCompat.getSystemLocales(application).toLanguageTags()
        val xapkRow = row(xapk, "XAPK").copy(splitFailureConfiguration =
            "${Build.VERSION.SDK_INT}:${application.resources.configuration.densityDpi}:$locales")
        val newId = row(newFile, "XAPK").id
        val expected = setOf(apkRow.id, xapkRow.id, newId)
        val index = DeviceAppsIndex(indexFile)
        var model: ProductViewModel? = null
        try {
            setupJournal.edit { it.copy(appsFormatFilter = null) }
            index.save(DeviceAppsSnapshot(listOf(apkRow, xapkRow), emptyList(), emptyMap(), archiveSplitRequirementsIndexed = true))
            repeat(2) {
                val restoredIndex = DeviceAppsIndex(indexFile)
                instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), restoredIndex) }
                val current = checkNotNull(model)
                withTimeout(10_000) { current.initialized.first { it } }
                instrumentation.runOnMainSync {
                    current.action(ProductAction.SelectTab(ProductTab.Apks))
                    val files = (current.page.value as ProductPage.Files).files
                    assertTrue("Previously downloaded files should remain visible", files.map(ProductFile::id).containsAll(setOf(apkRow.id, xapkRow.id)))
                    current.onForeground()
                }
                withTimeout(15_000) {
                    current.page.first { page -> page is ProductPage.Files && page.files.map(ProductFile::id).containsAll(expected) }
                    while (restoredIndex.read()?.archives?.map(ProductFile::id)?.containsAll(expected) != true) delay(50)
                }
                current.viewModelScope.coroutineContext.job.cancelAndJoin()
                model = null
            }
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            setupJournal.edit { it.copy(appsFormatFilter = previousFilter) }
            indexFile.delete()
            folder.deleteRecursively()
        }
    }

    @Test
    fun recentDownloadsShowsTheSameNewestPackagesAsApksIncludingBundles() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File.createTempFile("matching-recent-packages-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(file)
        val previousFilter = setupJournal.read().appsFormatFilter
        val now = System.currentTimeMillis()
        fun archive(name: String, format: String, order: Int, folder: String = "Download") = ProductFile(
            id = DevicePackageFiles.uri(application, DevicePackageFiles.primaryStorage.resolve("$folder/$name")).toString(),
            name = name, format = format, sizeBytes = 100L, selectedAtMillis = now,
            discovered = true, addedAtMillis = now + order * 1_000L,
        )
        val apk = archive("Newest.apk", "APK", 4)
        val xapk = archive("Travel.xapk", "XAPK", 3, folder = "Documents")
        val apkm = archive("Reader.apkm", "APKM", 2)
        val older = archive("Older.apks", "APKS", 1)
        val installed = archive("Installed.apk", "APK", 6).copy(packageName = "fixture.installed", versionCode = 2L)
        val incomplete = archive("Incomplete.apk", "APK", 5).copy(requiresAdditionalApks = true)
        val installedApp = InstalledAppPreview("Installed", canOpenApp = true,
            details = InstalledAppDetails("2", 24, 1L, emptyList(), versionCode = 2L))
        lateinit var model: ProductViewModel
        setupJournal.edit { it.copy(appsFormatFilter = null) }
        index.save(DeviceAppsSnapshot(listOf(older, apkm, installed, xapk, incomplete, apk), emptyList(),
            mapOf("fixture.installed" to installedApp)))
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
        try {
            withTimeout(10_000) { model.initialized.first { it } }
            instrumentation.runOnMainSync {
                val recent = (model.page.value as ProductPage.Home).recent.map(ProductFile::name)
                assertEquals(listOf(installed.name, incomplete.name, apk.name), recent)
                model.action(ProductAction.SelectTab(ProductTab.Apks))
                val files = (model.page.value as ProductPage.Files).files.sortedWith(newestPackageFirst)
                assertEquals(recent, files.take(3).map(ProductFile::name))
            }
        } finally {
            model.viewModelScope.coroutineContext.job.cancelAndJoin()
            setupJournal.edit { it.copy(appsFormatFilter = previousFilter) }
            file.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun deletingAnArchiveChecksItHasNotChangedAndRemovesOnlyThatFile() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("Deleting indexed files requires shared storage access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, "PureAppsDelete-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val target = File(folder, "${folder.name}.apk").apply { writeText("Original package") }
        val other = File(folder, "${folder.name}.xapk").apply { writeText("Separate package") }
        val targetId = DevicePackageFiles.uri(application, target.canonicalFile).toString()
        val saved = SelectedFile(
            UUID.randomUUID().toString(), checkNotNull(DevicePackageFiles.fileDocumentUri(application, target.canonicalFile)).toString(),
            target.name, "APK", target.length(), 1L, needsReselection = true, sourceLabel = folder.name,
        )
        val journal = InstallerJournal(application)
        val indexFile = File.createTempFile("apps-delete-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        runBlocking { journal.edit { it.copy(files = listOf(saved) + it.files) } }
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(indexFile)) }
        try {
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            fun awaitApps(stage: String, predicate: (ProductPage.Files) -> Boolean) = runBlocking {
                checkNotNull(withTimeoutOrNull(15_000) {
                    model.page.first { it is ProductPage.Files && predicate(it) } as ProductPage.Files
                }) { "Timed out at $stage: ${model.page.value}" }
            }
            val row = awaitApps("initial listing") { !it.loading && it.files.any { file -> file.id == targetId } }
                .files.single { it.id == targetId }
            target.writeText("A replacement package of a different size")
            instrumentation.runOnMainSync { model.action(ProductAction.DeleteFile(row.id, row.sizeBytes, row.modifiedAtMillis)) }
            awaitApps("stale-file error") { it.feedback?.startsWith("Couldn’t delete the file") == true }
            assertTrue(target.isFile)

            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
            val refreshed = awaitApps("refreshed listing") { !it.loading && it.files.any { file -> file.id == row.id && file.sizeBytes == target.length() } }
                .files.single { it.id == row.id }
            instrumentation.runOnMainSync {
                model.action(ProductAction.DeleteFile(refreshed.id, refreshed.sizeBytes, refreshed.modifiedAtMillis))
            }
            val finished = awaitApps("successful deletion") { !it.loading && it.files.none { file -> file.id in setOf(row.id, saved.id) } }
            assertNull("Successful deletion should not leave a banner", finished.feedback)
            assertFalse("Deletion must remove the file itself", target.exists())
            assertTrue("Deletion must preserve the sibling package", other.isFile)
            assertFalse(finished.files.any { it.id in setOf(row.id, saved.id) })
            assertFalse(runBlocking { InstallerJournal(application).read().files.any { it.id == saved.id } })
        } finally {
            runBlocking {
                model.viewModelScope.coroutineContext.job.cancelAndJoin()
                InstallerJournal(application).edit { it.copy(files = it.files.filterNot { file -> file.id == saved.id }) }
            }
            folder.deleteRecursively()
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun startupThemeLeavesTheLogoToTheAppStartupScreen() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val activity = application.packageManager.getActivityInfo(ComponentName(application, MainActivity::class.java), 0)
        assertEquals(R.style.Theme_PureAppsInstaller_Starting, activity.themeResource)
        val theme = application.resources.newTheme().apply { applyStyle(activity.themeResource, true) }
        if (Build.VERSION.SDK_INT >= 31) {
            theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowSplashScreenAnimatedIcon)).use {
                assertEquals(android.R.color.transparent, it.getResourceId(0, 0))
            }
        } else {
            theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground)).use {
                assertEquals(R.drawable.product_starting_window, it.getResourceId(0, 0))
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowSplashScreenBehavior)).use {
                assertEquals(1, it.getInt(0, 0)) // Android's icon_preferred setting.
            }
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun installerConfirmationDoesNotDrawASeparateSpinner() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val activity = ComponentName(application,
            "ru.solrudev.ackpine.impl.installer.activity.SessionBasedInstallConfirmationActivity")
        val theme = application.packageManager.getActivityInfo(activity, 0).themeResource
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val spinner = ProgressBar(ContextThemeWrapper(application, theme))
            assertEquals(0f, spinner.alpha, 0f)
        }
    }

    @Test
    fun tvBrowseDirectoryWithoutAllFilesAccessShowsPermissionPrompt() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue(DevicePackageFiles.enabled && !DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            runBlocking { withTimeout(5_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            runBlocking { withTimeout(5_000) { model.pickerPage.first { it?.folder?.needsDeviceAccess == true } } }
            val effect = runBlocking { withTimeoutOrNull(1_000) { model.effects.first() } }
            assertNull("Opening Directory should wait for the user to request access", effect)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun tvInstallPermissionSetupSurvivesAColdLaunch() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue(DevicePackageFiles.hasAccess(application) && !application.hasInstallAccessForTest())
        val remote = InstrumentationRegistry.getInstrumentation()
        val previous = setupJournal.read()
        var model: ProductViewModel? = null
        try {
            setupJournal.edit { it.copy(appsPermissionSetupComplete = true) }
            remote.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val first = checkNotNull(model)
            withTimeout(10_000) { first.initialized.first { it } }
            remote.runOnMainSync {
                first.action(ProductAction.SelectTab(ProductTab.Apks))
                first.action(ProductAction.RequestInstallAccess)
            }
            assertEquals("Settings should be opened after saving the recovery marker", ProductEffect.InstallSettings, withTimeoutOrNull(5_000) { first.effects.first() })
            assertFalse("Regranting access must return to setup", InstallerJournal(application).read().appsPermissionSetupComplete)
            first.viewModelScope.coroutineContext.job.cancelAndJoin()
            // OEM Settings may discard the activity/task; no saved instance state returns.
            remote.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val restored = checkNotNull(model)
            withTimeout(10_000) { restored.initialized.first { it } }
            val page = restored.page.value as? ProductPage.Files
            assertEquals("The permission page should reopen after process loss", ProductTab.Apks, page?.tab)
            assertTrue(page?.showPermissionSetup == true)
            remote.runOnMainSync { restored.onForeground(activityResumed = true) }
            delay(1_500)
            restored.viewModelScope.coroutineContext.job.cancelAndJoin()
            assertTrue("Setup must survive another task loss", InstallerJournal(application).read().resumeTvInstallPermissionSetup)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            setupJournal.edit { it.copy(appsPermissionSetupComplete = previous.appsPermissionSetupComplete,
                resumeTvInstallPermissionSetup = previous.resumeTvInstallPermissionSetup) }
        }
    }

    @Test
    fun tvGrantedInstallPermissionKeepsRecoveryUntilSetupIsCompleted() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val remote = InstrumentationRegistry.getInstrumentation()
        val previous = setupJournal.read()
        var model: ProductViewModel? = null
        try {
            setupJournal.edit { it.copy(appsPermissionSetupComplete = false, resumeTvInstallPermissionSetup = true) }
            remote.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val restored = checkNotNull(model)
            withTimeout(10_000) { restored.initialized.first { it } }
            assertTrue((restored.page.value as? ProductPage.Files)?.showPermissionSetup == true)
            remote.runOnMainSync { restored.onForeground(activityResumed = true) }
            // Allow the system-return refresh to finish before simulating a second task loss.
            delay(1_500)
            restored.viewModelScope.coroutineContext.job.cancelAndJoin()
            assertTrue("Recovery must remain armed until Show APKs is pressed", InstallerJournal(application).read().resumeTvInstallPermissionSetup)
            remote.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val reopened = checkNotNull(model)
            withTimeout(10_000) { reopened.initialized.first { it } }
            assertTrue((reopened.page.value as? ProductPage.Files)?.showPermissionSetup == true)
            remote.runOnMainSync { reopened.action(ProductAction.ShowAppsAfterPermissions) }
            withTimeout(10_000) { reopened.page.first { it is ProductPage.Files && !it.showPermissionSetup } }
            assertFalse(InstallerJournal(application).read().resumeTvInstallPermissionSetup)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            setupJournal.edit { it.copy(appsPermissionSetupComplete = previous.appsPermissionSetupComplete,
                resumeTvInstallPermissionSetup = previous.resumeTvInstallPermissionSetup) }
        }
    }

    @Test
    fun tvPackagePickerUsesDownloadsAndFallsBackToFileManager() {
        val attempts = mutableListOf<Intent>()
        assertTrue(launchTvPackagePicker { intent ->
            attempts.add(intent)
            if (intent.action == Intent.ACTION_OPEN_DOCUMENT) throw ActivityNotFoundException()
        })
        assertEquals(listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT), attempts.map { it.action })
        for (intent in attempts) {
            if (Build.VERSION.SDK_INT >= 26) {
                assertEquals(DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"),
                    intent.getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI))
            } else {
                assertFalse(intent.hasExtra("android.provider.extra.INITIAL_URI"))
            }
            assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        assertEquals(0, attempts.last().flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        assertFalse(launchTvPackagePicker { throw ActivityNotFoundException() })
    }

    @Test
    fun fileAccessSettingsFallBackWhenTvPermissionActivitiesAreMissing() {
        val attempted = mutableListOf<Intent>()
        var manualInstructions = false
        launchFileAccessSettings("com.example.installer", { intent ->
            attempted.add(intent)
            if (intent.action == Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION) throw ActivityNotFoundException()
        }) { manualInstructions = true }
        assertEquals(listOf(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), attempted.map { it.action })
        assertEquals(Uri.parse("package:com.example.installer"), attempted.first().data)
        assertFalse(manualInstructions)

        attempted.clear()
        launchFileAccessSettings("com.example.installer", { intent ->
            attempted.add(intent)
            if (intent.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS) throw SecurityException()
        }) { manualInstructions = true }
        assertTrue(manualInstructions)
        assertEquals(listOf(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, Settings.ACTION_APPLICATION_DETAILS_SETTINGS), attempted.map { it.action })
        assertEquals(Uri.parse("package:com.example.installer"), attempted.last().data)
    }

    @Test
    fun coldLaunchAppliesSavedAppearanceToAndroid() {
        if (Build.VERSION.SDK_INT < 31) return
        val application = ApplicationProvider.getApplicationContext<Application>()
        val journal = InstallerJournal(application)
        val previousTheme = runBlocking { journal.read().theme }
        val nightMode = application.getSystemService(UiModeManager::class.java)
        try {
            val cases = buildList {
                add(Triple(ProductTheme.Dark, UiModeManager.MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES))
                add(Triple(ProductTheme.Light, UiModeManager.MODE_NIGHT_YES, Configuration.UI_MODE_NIGHT_NO))
                if (application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION) {
                    add(Triple(ProductTheme.System, UiModeManager.MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES))
                }
            }
            for ((theme, opposite, expected) in cases) {
                nightMode.setApplicationNightMode(opposite)
                runBlocking { journal.edit { it.copy(theme = theme.name) } }
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    runBlocking {
                        withTimeout(5_000) {
                            while (application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != expected) {
                                delay(50)
                            }
                        }
                    }
                    scenario.onActivity { activity ->
                        assertEquals(expected, activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                    }
                }
            }
        } finally {
            runBlocking { journal.edit { it.copy(theme = previousTheme) } }
            nightMode.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
        }
    }

    @Test
    fun startupWaitsForTheSavedAppearance() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val journal = InstallerJournal(application)
        val previousTheme = runBlocking { journal.read().theme }
        lateinit var model: ProductViewModel
        try {
            runBlocking { journal.edit { it.copy(theme = ProductTheme.Dark.name) } }
            var initialTheme: ProductTheme? = null
            instrumentation.runOnMainSync {
                model = ProductViewModel(application, SavedStateHandle())
                initialTheme = model.theme.value
            }
            // A cached journal may return before the constructor finishes. No other
            // appearance may be published while the saved theme is loading.
            initialTheme?.let { assertEquals(ProductTheme.Dark, it) }
            val appearance = runBlocking {
                withTimeout(5_000) { model.theme.first { it == ProductTheme.Dark } }
            }
            assertEquals(ProductTheme.Dark, appearance)
        } finally {
            runBlocking {
                model.viewModelScope.coroutineContext.job.cancelAndJoin()
                journal.edit { it.copy(theme = previousTheme) }
            }
        }
    }

    @Test
    fun deviceApkPreviewReadsTheManifestWithoutOpeningUnrelatedAssets() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val manifest = ZipFile(application.applicationInfo.sourceDir).use { apk ->
            apk.getInputStream(apk.getEntry("AndroidManifest.xml")).use { it.readBytes() }
        }
        val fixture = File.createTempFile("PureAppsManifestPreview-", ".apk", application.cacheDir)
        try {
            val assetOffset = ZipOutputStream(fixture.outputStream()).use { archive ->
                archive.putNextEntry(ZipEntry("AndroidManifest.xml"))
                archive.write(manifest)
                archive.closeEntry()
                val offset = fixture.length()
                archive.putNextEntry(ZipEntry("assets/unrelated.txt"))
                archive.write(byteArrayOf(1))
                archive.closeEntry()
                offset
            }
            RandomAccessFile(fixture, "rw").use { archive ->
                archive.seek(assetOffset)
                archive.writeByte(0)
            }

            val preview = checkNotNull(readDevicePackagePreview(fixture) {})
            assertEquals(application.packageName, preview.packageName)
            assertEquals(BuildConfig.VERSION_NAME, preview.version)
            assertEquals(BuildConfig.VERSION_CODE.toLong(), preview.versionCode)
            assertEquals(application.applicationInfo.minSdkVersion, preview.minSdk)
        } finally {
            fixture.delete()
        }
    }

    @Test
    fun installedAppsKeepTheirOriginalArchiveAvailableInApks() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps index requires shared file access", DevicePackageFiles.hasAccess(application))
        val indexFile = File.createTempFile("apps-archive-versions-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val journal = InstallerJournal(application)
        val packageName = "com.example.pureapps.archiveversions"
        val packageWithOnlyOlderArchive = "$packageName.other"
        val sameNameUninstalledPackage = "$packageName.uninstalled"
        val playStorePackage = "$packageName.play"
        val externalPackage = "$packageName.chrome"
        val systemPackage = "$packageName.system"
        fun archive(id: String, name: String, code: Long) = ProductFile(
            id, "Same name.apk", "APK", 100L, 1L, discovered = true,
            packageName = name, version = "1.0", versionCode = code,
        )
        val current = archive("current", packageName, 12L)
        val installedCopy = current.copy(id = "duplicate-current", name = "Installed copy.apk", addedAtMillis = 5L)
        val priorInstall = HistoryRecord(
            Operation("archive-test-install", installedCopy.id, "Fixture", packageName, listOf("base.apk"), false, 1L),
            3L, Outcome.Installed,
        )
        val older = archive("older", packageName, 11L)
        val newer = archive("newer", packageName, 13L)
        val bundle = current.copy(id = "bundle", name = "Same name.xapk", format = "XAPK")
        val onlyOlder = archive("only-older", packageWithOnlyOlderArchive, 11L)
        val uninstalled = archive("uninstalled", sameNameUninstalledPackage, 12L)
        val incompleteUninstalled = archive("incomplete-uninstalled", sameNameUninstalledPackage, 13L)
            .copy(format = "APKM", requiresAdditionalApks = true)
        val incompleteLocal = archive("incomplete-local", packageWithOnlyOlderArchive, 12L)
            .copy(requiresAdditionalApks = true)
        val oldPlayArchive = archive("old-play", playStorePackage, 10L)
        val matchingPlayArchive = archive("matching-play", playStorePackage, 12L)
        val incompletePlayArchive = archive("incomplete-play", playStorePackage, 11L).copy(requiresAdditionalApks = true)
        val whatsappCopy = archive("a-whatsapp-copy", externalPackage, 12L).copy(
            archiveDetails = ArchiveDetails("/storage/emulated/0/Android/media/com.whatsapp", null, emptyList()),
        )
        val chromeDownload = archive("b-chrome-download", externalPackage, 12L).copy(
            name = "Chrome download.apk",
            archiveDetails = ArchiveDetails("/storage/emulated/0/Download", null, emptyList()),
        )
        val launchers = listOf(packageName, packageWithOnlyOlderArchive, playStorePackage, systemPackage, externalPackage).map { name ->
            ProductFile("installed:$name", name, "", null, 1L, packageName = name, installed = true, installedOnly = true,
                modifiedAtMillis = 2L, systemApp = name == systemPackage)
        }
        val installed = launchers.associate { launcher ->
            checkNotNull(launcher.packageName) to InstalledAppPreview(
                launcher.name, canOpenApp = true, systemApp = launcher.systemApp,
                details = InstalledAppDetails("1.0", 24, 1L, emptyList(), versionCode = 12L),
                installSource = when (launcher.packageName) {
                    playStorePackage -> AppInstallSource.GooglePlay
                    externalPackage -> AppInstallSource.PackageFile
                    else -> null
                },
            )
        }
        val unavailable = SelectedFile(
            UUID.randomUUID().toString(), "content://invalid.pureapps/$packageName", current.name, current.format,
            bytes = 100L, selectedAt = 1L, needsReselection = true, packageName = packageName, version = "1.0",
        )
        val previous = runBlocking { journal.read() }
        var model: ProductViewModel? = null
        try {
            runBlocking {
                journal.edit { it.copy(files = listOf(unavailable) + it.files, hideInstalledApps = false, showSystemApps = true,
                    history = listOf(priorInstall) + it.history) }
                index.save(DeviceAppsSnapshot(
                    listOf(current, installedCopy, older, older.copy(id = "duplicate-older"),
                        newer, bundle, onlyOlder, uninstalled, oldPlayArchive, matchingPlayArchive, incompletePlayArchive,
                        incompleteLocal, incompleteUninstalled, whatsappCopy, chromeDownload),
                    launchers, installed,
                ))
            }
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
            val loadedModel = checkNotNull(model)
            runBlocking { withTimeout(10_000) { loadedModel.initialized.first { it } } }
            lateinit var rows: List<ProductFile>
            lateinit var apps: List<ProductFile>
            instrumentation.runOnMainSync {
                loadedModel.action(ProductAction.ShowFiles)
                apps = (loadedModel.page.value as ProductPage.Files).files.filter { it.packageName?.startsWith(packageName) == true }
                loadedModel.action(ProductAction.SelectTab(ProductTab.Apks))
                rows = (loadedModel.page.value as ProductPage.Files).files.filter {
                    it.packageName?.startsWith(packageName) == true
                }
            }
            assertEquals(setOf(current.id, installedCopy.id, older.id, "duplicate-older", newer.id, bundle.id,
                onlyOlder.id, uninstalled.id, oldPlayArchive.id, matchingPlayArchive.id, whatsappCopy.id, chromeDownload.id,
                incompleteUninstalled.id, incompleteLocal.id, incompletePlayArchive.id),
                rows.mapTo(mutableSetOf(), ProductFile::id))
            assertEquals(setOf(older.id, "duplicate-older", onlyOlder.id, oldPlayArchive.id, incompletePlayArchive.id),
                rows.filter(ProductFile::isOlderVersion).mapTo(mutableSetOf(), ProductFile::id))
            assertEquals(listOf(installedCopy.id), rows.filter(ProductFile::isInstalledVersion).map(ProductFile::id))
            assertEquals(installedCopy.addedAtMillis, rows.single { it.id == installedCopy.id }.storageDateMillis)
            assertEquals(setOf(installedCopy.id, launchers[1].id, launchers[2].id, launchers[3].id, launchers[4].id),
                apps.mapTo(mutableSetOf(), ProductFile::id))
            assertTrue(apps.single { it.packageName == externalPackage }.installedOnly)
            assertEquals(chromeDownload.archiveDetails, rows.single { it.id == chromeDownload.id }.archiveDetails)
            assertTrue(apps.all(ProductFile::isInstalledVersion))
            assertTrue(apps.single { it.packageName == systemPackage }.systemApp)
            assertEquals(current.name, rows.single { it.id == current.id }.appsDisplayName)
            assertEquals(oldPlayArchive.name, rows.single { it.id == oldPlayArchive.id }.appsDisplayName)
        } finally {
            runBlocking {
                model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
                journal.edit {
                    it.copy(files = it.files.filterNot { file -> file.id == unavailable.id },
                        history = it.history.filterNot { record -> record.operation.id == priorInstall.operation.id },
                        hideInstalledApps = previous.hideInstalledApps, showSystemApps = previous.showSystemApps)
                }
            }
            indexFile.delete()
        }
    }

    @Test
    fun installedPermissionsRefreshFromAndroidWhenCachedListIsEmpty() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val indexFile = File.createTempFile("installed-permissions-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val previous = setupJournal.read()
        val installed = ProductFile("installed:${application.packageName}", "Permission fixture", "", null, 1L,
            packageName = application.packageName, installed = true, installedOnly = true)
        var model: ProductViewModel? = null
        try {
            setupJournal.edit { it.copy(hideInstalledApps = false) }
            index.save(DeviceAppsSnapshot(emptyList(), listOf(installed), mapOf(application.packageName to
                InstalledAppPreview(installed.name, canOpenApp = true, details = InstalledAppDetails("1.0", 26, 1L, emptyList())))))
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
            val active = checkNotNull(model)
            withTimeout(10_000) { active.initialized.first { it } }
            instrumentation.runOnMainSync {
                active.action(ProductAction.ShowFiles)
                active.action(ProductAction.OpenFile(installed.id))
                assertEquals(emptyList<InstalledPermission>(), (active.page.value as ProductPage.Review).packageReview.installedPermissions)
            }
            val reviewed = withTimeout(5_000) { active.page.first { page ->
                page is ProductPage.Review && page.packageReview.installedPermissions?.any { it.name == "android.permission.INTERNET" && it.granted == true } == true
            } } as ProductPage.Review
            assertTrue(reviewed.packageReview.installedPermissions.orEmpty().all { it.granted == true })
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            setupJournal.edit { it.copy(hideInstalledApps = previous.hideInstalledApps) }
            indexFile.delete()
        }
    }

    @Test
    fun cachedPlayStoreInstallCanShareItsListingAsSoonAsDetailsOpens() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The installed-app cache requires shared file access", DevicePackageFiles.hasAccess(application))
        val indexFile = File.createTempFile("play-store-apps-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val installed = ProductFile(
            id = "installed:${application.packageName}", name = "Play Store fixture", format = "", sizeBytes = null,
            selectedAtMillis = 1L, packageName = application.packageName, installed = true,
            installedOnly = true, installedFromPlayStore = true,
        )
        val details = InstalledAppDetails("1.0", 24, 1L, listOf(InstalledPermission("android.permission.INTERNET", "Internet", true)))
        val installedApps = mapOf(application.packageName to InstalledAppPreview(installed.name, canOpenApp = true, details = details))
        runBlocking { index.save(DeviceAppsSnapshot(emptyList(), listOf(installed), installedApps)) }
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowFiles)
                model.action(ProductAction.OpenFile(installed.id))
                val review = (model.page.value as ProductPage.Review).packageReview
                assertFalse(review.canShare)
                assertTrue(review.canSharePlayStoreLink)
                assertEquals(AppInstallSource.GooglePlay, review.installSource)
                assertEquals(details.permissions, review.installedPermissions)
                assertEquals(details.version, review.version)
                assertEquals(application.applicationInfo.sourceDir, review.installedBaseApkPath)
                model.action(ProductAction.ShareReviewedFile)
            }
            val effect = runBlocking { withTimeout(5_000) { model.effects.first() } }
            assertEquals(ProductEffect.SharePlayStoreLink(application.packageName, installed.name), effect)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun unverifiedPlayStoreArchiveDoesNotBorrowInstalledDetails() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsPlayStore-", ".apk", downloads).apply { writeText("Archive preview") }
        val indexFile = File.createTempFile("play-store-archive-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        val name = application.packageName
        val archive = ProductFile(
            DevicePackageFiles.uri(application, fixture.canonicalFile).toString(), fixture.name, "APK", fixture.length(),
            1L, discovered = true, packageName = name, versionCode = 1L,
        )
        val launcher = ProductFile(
            "installed:$name", "Play Store fixture", "", null, 1L, packageName = name,
            installed = true, installedOnly = true, installedFromPlayStore = true,
        )
        val installed = mapOf(name to InstalledAppPreview(launcher.name, canOpenApp = false,
            details = InstalledAppDetails("1.0", 24, null, emptyList(), versionCode = 1L),
            installSource = AppInstallSource.GooglePlay))
        runBlocking { index.save(DeviceAppsSnapshot(listOf(archive), emptyList(), installed)) }
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowFiles)
                val app = (model.page.value as ProductPage.Files).files.single { it.packageName == name }
                assertTrue(app.installedOnly)
                assertEquals("installed:$name", app.id)
                model.action(ProductAction.SelectTab(ProductTab.Apks))
                val apks = model.page.value as ProductPage.Files
                assertTrue(apks.files.any { it.id == archive.id })
                model.action(ProductAction.OpenFile(archive.id))
                val pending = model.page.value as ProductPage.Review
                assertTrue(pending.inspecting)
                assertFalse(pending.packageReview.installedOnDevice)
                assertNull(pending.packageReview.installedBaseApkPath)
            }
        } finally {
            runBlocking { model.viewModelScope.coroutineContext.job.cancelAndJoin() }
            fixture.delete()
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun sharingDiscoveredArchivesFromTheListsPreservesTheFileAndName() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val apk = File.createTempFile("PureAppsShare-", ".apk", downloads)
        val xapk = File.createTempFile("PureAppsShare-", ".xapk", downloads)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }

        fun nextEffect() = runBlocking { withTimeout(5_000) { model.effects.first() } }
        try {
            File(application.applicationInfo.sourceDir).copyTo(apk, overwrite = true)
            xapk.writeText("Original synthetic archive data")
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            val files = runBlocking {
                withTimeout(15_000) {
                    (model.page.first { page ->
                        page is ProductPage.Files && page.files.any { it.name == apk.name && it.packageName == application.packageName } &&
                            page.files.any { it.name == xapk.name }
                    } as ProductPage.Files).files
                }
            }
            val installed = files.single { it.name == apk.name }
            fun shareArchive(row: ProductFile, fixture: File) {
                instrumentation.runOnMainSync { model.action(ProductAction.ShareFile(row.id)) }
                val effect = nextEffect() as ProductEffect.Share
                assertEquals(row.format, effect.format)
                assertEquals(fixture.name, effect.fileName)
                assertEquals(row.appsDisplayName, effect.appLabel)
                assertEquals(fixture.canonicalFile, DevicePackageFiles.resolve(application, effect.uri))
                val content = application.contentResolver.openInputStream(effect.uri)?.use { it.read() }
                assertEquals(fixture.inputStream().use { it.read() }, content)
            }
            shareArchive(installed, apk)
            val uninstalled = files.single { it.name == xapk.name }
            shareArchive(uninstalled, xapk)

            assertTrue(xapk.delete())
            instrumentation.runOnMainSync { model.action(ProductAction.ShareFile(uninstalled.id)) }
            assertEquals(ProductEffect.ShareFileUnavailable, nextEffect())

        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            apk.delete()
            xapk.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun foregroundScansDevicePackagesBeforeTheAppsTabOpens() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The discovery test requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsLaunch-", ".xapk", downloads).apply { writeText("Discovery fixture") }
        val fileOpened = CountDownLatch(1)
        val observer = object : FileObserver(fixture.path, FileObserver.OPEN) {
            override fun onEvent(event: Int, path: String?) { fileOpened.countDown() }
        }
        lateinit var model: ProductViewModel
        observer.startWatching()
        try {
            instrumentation.runOnMainSync {
                model = ProductViewModel(application, SavedStateHandle())
                model.onForeground()
            }
            assertTrue("Launch should read the fixture before Apps opens", fileOpened.await(10, TimeUnit.SECONDS))
            assertTrue(model.page.value is ProductPage.Home)
        } finally {
            observer.stopWatching()
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            fixture.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun freshLaunchShowsThePreviousAppsAsSoonAsTheTabOpens() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps scan requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val original = File.createTempFile("PureAppsCached-", ".apk", downloads).apply { writeText("Existing fixture") }
        val added = File(downloads, "PureAppsNew-${UUID.randomUUID()}.xapk")
        val index = File.createTempFile("device-apps-", ".json", application.cacheDir)
        lateinit var first: ProductViewModel
        var reopened: ProductViewModel? = null
        try {
            instrumentation.runOnMainSync {
                first = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index))
                first.action(ProductAction.SelectTab(ProductTab.Apks))
            }
            runBlocking {
                withTimeout(15_000) {
                    first.page.first { it is ProductPage.Files && !it.loading && it.files.any { row -> row.name == original.name } }
                }
            }
            instrumentation.runOnMainSync { first.viewModelScope.cancel() }
            assertTrue(original.delete())
            added.writeText("New fixture")
            instrumentation.runOnMainSync { reopened = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)) }
            val model = checkNotNull(reopened)
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }

            val firstApps = runBlocking {
                val opened = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeout(10_000) { model.page.first { it is ProductPage.Files } } as ProductPage.Files
                }
                instrumentation.runOnMainSync {
                    assertTrue(model.page.value is ProductPage.Home)
                    model.onForeground(activityResumed = true)
                    model.action(ProductAction.SelectTab(ProductTab.Apks))
                }
                opened.await()
            }
            assertFalse("A fresh launch should show the cached list without a spinner", firstApps.loading)
            assertTrue(firstApps.files.any { it.name == original.name })
            runBlocking {
                withTimeout(15_000) {
                    model.page.first { page ->
                        page is ProductPage.Files && !page.loading && page.files.any { it.name == added.name } &&
                            page.files.none { it.name == original.name }
                    }
                }
            }
        } finally {
            instrumentation.runOnMainSync {
                first.viewModelScope.cancel()
                reopened?.viewModelScope?.cancel()
            }
            original.delete()
            added.delete()
            index.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun initialAppsScanIndexesFilesWhilePermissionSetupIsStillVisible() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps scan requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, "PureAppsInitialScan-${UUID.randomUUID()}").apply { check(mkdir()) }
        val index = File.createTempFile("first-apps-", ".json", application.cacheDir)
        val appsIndex = DeviceAppsIndex(index)
        val names = (1..96).map { "${folder.name}-$it.apk" }.toSet()
        lateinit var model: ProductViewModel
        val state = SavedStateHandle(mapOf("pending_install_settings_screen" to "REVIEW"))
        runBlocking { setupJournal.edit { it.copy(appsPermissionSetupComplete = false) } }
        instrumentation.runOnMainSync { model = ProductViewModel(application, state, appsIndex) }

        try {
            names.forEach { File(folder, it).writeText("Synthetic scan fixture") }
            instrumentation.runOnMainSync {
                model.action(ProductAction.SelectTab(ProductTab.Apks))
                model.onBackground()
            }
            runBlocking {
                withTimeout(15_000) {
                    while (appsIndex.read()?.archives?.count { it.name in names } != names.size) delay(50)
                }
            }
            val page = model.page.value as ProductPage.Files
            assertTrue(page.showPermissionSetup)
            assertTrue(page.files.isEmpty())
            assertFalse(page.showsLoadingIndicator)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            folder.deleteRecursively()
            index.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun tvReturningFromApkDetailsReusesCompletedLibraryScan(): Unit = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue(DevicePackageFiles.hasAccess(application))
        assumeTrue(application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val original = File.createTempFile("ReturnArchive-", ".xapk", downloads)
        val added = File(downloads, "ReturnNew-${UUID.randomUUID()}.apk")
        val indexFile = File.createTempFile("return-archive-index-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        lateinit var model: ProductViewModel
        writeApksFixture(application, original, stored = true)
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle(), index)
            model.action(ProductAction.SelectTab(ProductTab.Apks))
        }
        try {
            val initial = withTimeout(15_000) {
                model.page.first { it is ProductPage.Files && !it.loading &&
                    it.files.any { row -> row.name == original.name && row.packageName != null } }
            } as ProductPage.Files
            withTimeout(10_000) {
                while (index.read()?.archives?.none { it.name == original.name } != false) delay(50)
            }
            val id = initial.files.single { it.name == original.name }.id
            instrumentation.runOnMainSync { model.action(ProductAction.OpenFile(id)) }
            withTimeout(5_000) { model.page.first { it is ProductPage.Review } }
            added.writeText("New file only discovered on refresh")
            instrumentation.runOnMainSync { model.action(ProductAction.Back) }
            val returned = model.page.value as ProductPage.Files
            assertEquals(initial.files, returned.files)
            assertFalse(returned.loading)
            assertNull("Returning from details must not start another storage scan", withTimeoutOrNull(2_000) {
                model.page.first { it is ProductPage.Files && it.files.any { row -> row.name == added.name } }
            })
            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
            withTimeout(15_000) {
                model.page.first { it is ProductPage.Files && !it.loading && it.files.any { row -> row.name == added.name } }
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            original.delete()
            added.delete()
            indexFile.delete()
        }
    }

    @Test
    fun initialAppsScanPublishesPackageFilesBeforeArchiveDetailsFinish() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps scan requires granted file access", DevicePackageFiles.hasAccess(application))
        assumeTrue("The Apps list requires install access",
            application.hasInstallAccessForTest())
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("EarlyArchive-", ".apkm", downloads)
        val index = File.createTempFile("early-archive-index-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)) }
        try {
            writeApksFixture(application, fixture)
            withTimeout(10_000) { model.initialized.first { it } }
            coroutineScope {
                val pending = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeout(15_000) {
                        model.page.first {
                            it is ProductPage.Files && it.initialScanInProgress &&
                                it.files.any { file -> file.name == fixture.name && file.packageName == null }
                        } as ProductPage.Files
                    }
                }
                instrumentation.runOnMainSync {
                    model.action(ProductAction.SelectTab(ProductTab.Apks))
                    assertTrue((model.page.value as ProductPage.Files).initialScanInProgress)
                    model.action(ProductAction.SelectTab(ProductTab.Home))
                    assertNull((model.page.value as ProductPage.Home).storage.installers)
                    model.action(ProductAction.SelectTab(ProductTab.Files))
                    assertEquals(ProductTab.Files, (model.page.value as ProductPage.Files).tab)
                    model.action(ProductAction.SelectTab(ProductTab.Apks))
                }
                assertTrue(pending.await().showsLoadingIndicator)
            }
            val finished = withTimeout(15_000) {
                model.page.first { it is ProductPage.Files && it.tab == ProductTab.Apks && !it.loading &&
                    it.files.any { file -> file.name == fixture.name && file.packageName == application.packageName } }
            } as ProductPage.Files
            val archive = finished.files.single { it.name == fixture.name }
            assertEquals(application.packageName, archive.packageName)
            assertFalse(archive.installed)
            assertTrue(archive.archiveDetails?.signerFingerprints?.isNotEmpty() == true)
            assertFalse(finished.showsLoadingIndicator)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            fixture.delete()
            index.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun matchingInstalledArchiveShowsActionsInFirstReview() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val packageName = "com.example.pureapps.tvfixture.planner"
        val installed = runCatching { application.packageManager.getApplicationInfo(packageName, 0) }.getOrNull()
        assumeTrue("Requires the installed TV planner QA fixture", installed != null)
        val appInfo = checkNotNull(installed)
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsMatchingInstalled-", ".apk", downloads)
        val original = File.createTempFile("PureAppsOriginalInstalled-", ".apk", downloads)
        val journal = InstallerJournal(application)
        val recordedId = UUID.randomUUID().toString()
        val indexFile = File.createTempFile("matching-installed-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        var model: ProductViewModel? = null
        try {
            File(appInfo.sourceDir).copyTo(fixture, overwrite = true)
            File(appInfo.sourceDir).copyTo(original, overwrite = true)
            val metadata = checkNotNull(readDevicePackagePreview(fixture, application.cacheDir) {})
            val id = DevicePackageFiles.uri(application, fixture.canonicalFile).toString()
            val name = appInfo.loadLabel(application.packageManager).toString()
            val archive = ProductFile(id, fixture.name, "APK", fixture.length(), 1L,
                discovered = true, packageName = packageName, version = metadata.version,
                versionCode = metadata.versionCode, minSdk = metadata.minSdk,
                archiveDetails = ArchiveDetails(downloads.canonicalPath, null, metadata.signerFingerprints),
                requiresAdditionalApks = false, modifiedAtMillis = fixture.lastModified())
            val originalId = DevicePackageFiles.uri(application, original.canonicalFile).toString()
            val originalArchive = archive.copy(id = originalId, name = original.name, modifiedAtMillis = original.lastModified())
            val updatedAt = application.packageManager.getPackageInfo(packageName, 0).lastUpdateTime
            val record = HistoryRecord(Operation(recordedId, originalId, name, packageName,
                listOf("base.apk"), false, updatedAt), updatedAt, Outcome.Installed)
            val preview = InstalledAppPreview(name, canOpenApp = true,
                details = InstalledAppDetails(checkNotNull(metadata.version), metadata.minSdk, 1L, emptyList(),
                    versionCode = metadata.versionCode, lastUpdatedAtMillis = updatedAt,
                    signerFingerprints = metadata.signerFingerprints), installSource = AppInstallSource.GooglePlay)
            runBlocking {
                journal.edit { it.copy(history = listOf(record) + it.history) }
                index.save(DeviceAppsSnapshot(listOf(archive, originalArchive), emptyList(), mapOf(packageName to preview), true))
            }
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
            val activeModel = checkNotNull(model)
            runBlocking { withTimeout(10_000) { activeModel.initialized.first { it } } }
            instrumentation.runOnMainSync {
                activeModel.action(ProductAction.SelectTab(ProductTab.Apks))
                val rows = (activeModel.page.value as ProductPage.Files).files
                assertTrue(rows.single { it.id == originalId }.isInstalledVersion)
                assertFalse(rows.single { it.id == id }.isInstalledVersion)
                assertTrue(rows.single { it.id == id }.matchesInstalledArchive)
                activeModel.action(ProductAction.OpenFile(id))
                val pending = activeModel.page.value as ProductPage.Review
                assertTrue(pending.inspecting)
                assertTrue("Matching installed APK should show installed actions immediately", pending.packageReview.installedOnDevice)
                assertTrue(pending.packageReview.canOpenApp)
                assertEquals(name, pending.packageReview.appLabel)
            }
            val complete = runBlocking { withTimeout(15_000) { activeModel.page.first { it is ProductPage.Review && !it.inspecting } } } as ProductPage.Review
            assertTrue(complete.packageReview.hasMatchingInstall)
        } finally {
            model?.let { active -> runBlocking { active.viewModelScope.coroutineContext.job.cancelAndJoin() } }
            runBlocking { journal.edit { it.copy(history = it.history.filterNot { entry -> entry.operation.id == recordedId }) } }
            fixture.delete()
            original.delete()
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun verifiedOwnArchiveOffersReinstallFromApksAndDirectory() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsInstalled-", ".apk", downloads)
        val fixtureUri = DevicePackageFiles.uri(application, fixture.canonicalFile).toString()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            File(application.applicationInfo.sourceDir).copyTo(fixture, overwrite = true)
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.SelectTab(ProductTab.Apks))
                model.action(ProductAction.RefreshDeviceFiles)
            }
            val apkFile = runBlocking {
                withTimeout(15_000) {
                    val files = model.page.first { page ->
                        page is ProductPage.Files && !page.manualRefreshInProgress && page.files.any {
                            it.name == fixture.name && it.packageName == application.packageName
                        }
                    } as ProductPage.Files
                    files.files.single { it.name == fixture.name }
                }
            }
            fun verifiedReview() = runBlocking {
                withTimeout(15_000) {
                    model.page.first { it is ProductPage.Review && !it.inspecting } as ProductPage.Review
                }.packageReview
            }
            val installedName = application.applicationInfo.loadLabel(application.packageManager).toString()
            fun checkFirstReview(entry: String, open: () -> Unit) = instrumentation.runOnMainSync {
                open()
                assertTrue("Expected Review from $entry, got ${model.page.value::class.simpleName}", model.page.value is ProductPage.Review)
                val pending = model.page.value as ProductPage.Review
                assertTrue(pending.inspecting)
                assertEquals(installedName, pending.packageReview.appLabel)
                assertEquals(fixture.name, pending.packageReview.fileName)
                assertTrue(pending.packageReview.installedOnDevice)
                assertTrue(pending.packageReview.canOpenApp)
                assertTrue(pending.packageReview.icon != null)
                assertEquals(application.applicationInfo.minSdkVersion, pending.packageReview.installedMinSdk)
            }
            checkFirstReview("APKs") { model.action(ProductAction.OpenFile(apkFile.id)) }
            val review = verifiedReview()
            assertEquals(fixture.name, apkFile.appsDisplayName)
            assertEquals(installedName, review.appLabel)
            assertEquals(installedName, review.installedAppLabel)
            assertTrue(review.hasMatchingInstall)
            assertFalse(review.installedOnly)
            assertNull(review.problem)
            assertTrue(review.canOpenApp)
            assertEquals(application.packageName, review.packageName)
            assertEquals(fixture.name, review.fileName)
            assertEquals(downloads.canonicalPath, review.fileLocation)
            assertEquals(fixture.length(), review.sizeBytes)
            assertEquals(BuildConfig.VERSION_NAME, review.version)
            assertEquals(application.applicationInfo.minSdkVersion, review.minSdk)
            assertTrue(review.signerFingerprints.isNotEmpty())
            assertTrue("App details should open with granted permissions", review.installedPermissions?.any { it.granted == true } == true)
            instrumentation.runOnMainSync { model.action(ProductAction.OpenReviewedApp) }
            assertEquals(ProductEffect.OpenApp(application.packageName, activityName = null),
                runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync { model.action(ProductAction.Back) }

            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            val downloadsFolder = runBlocking {
                withTimeout(5_000) {
                    model.pickerPage.first { it?.folder?.loading == false && it.folder.directories.any { folder -> folder.name == downloads.name } }
                        ?.folder?.directories?.single { it.name == downloads.name }
                }
            }
            instrumentation.runOnMainSync {
                model.action(ProductAction.EnterDirectory(checkNotNull(downloadsFolder).id))
            }
            val archive = runBlocking {
                withTimeout(5_000) {
                    model.pickerPage.first { it?.folder?.loading == false && it.folder.files.any { file -> file.name == fixture.name } }
                        ?.folder?.files?.single { it.name == fixture.name }
                }
            }
            instrumentation.runOnMainSync { model.action(ProductAction.ChooseFolderFile(checkNotNull(archive).id)) }
            // A previously verified source can be reused after its cached plan is checked.
            val archiveReview = verifiedReview()
            assertNull(archiveReview.problem)
            assertTrue(archiveReview.hasMatchingInstall)
            assertTrue(archiveReview.canOpenApp)
            instrumentation.runOnMainSync { model.action(ProductAction.Back) }
        } finally {
            runBlocking {
                model.viewModelScope.coroutineContext.job.cancelAndJoin()
                setupJournal.edit { state -> state.copy(files = state.files.filterNot { it.uri == fixtureUri }) }
            }
            fixture.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun uninstallFromAppDetailsRequestsAndroidConfirmation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The uninstall test requires granted file access", DevicePackageFiles.hasAccess(application))
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            instrumentation.runOnMainSync { model.action(ProductAction.ShowFiles) }
            val apps = runBlocking {
                withTimeout(15_000) {
                    model.page.first { page ->
                        page is ProductPage.Files && page.files.any { it.packageName == application.packageName && it.installedOnly }
                    } as ProductPage.Files
                }
            }
            val file = apps.files.single { it.packageName == application.packageName }
            instrumentation.runOnMainSync {
                model.action(ProductAction.OpenFile(file.id))
                assertTrue(model.page.value is ProductPage.Review)
                model.action(ProductAction.UninstallReviewedApp)
            }
            val effect = runBlocking { withTimeout(15_000) { model.effects.first() } }
            assertEquals(ProductEffect.UninstallApp(application.packageName), effect)
            assertTrue(model.page.value is ProductPage.Review)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun localApksUninstallVerifiesThePayloadWithoutCopyingTheOuterBundle() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val fixture = File.createTempFile("PureAppsUninstall-", ".apks", application.cacheDir)
        try {
            writeApksFixture(application, fixture, stored = true)
            val details = checkNotNull(readDevicePackagePreview(fixture, application.cacheDir) {})
            assertTrue(details.signerFingerprints.isNotEmpty())
            // The resolved file is already available. Reading through the provider would fail.
            val source = Uri.parse("content://${application.packageName}.missing-provider/${fixture.name}")
            val relation = runBlocking {
                PackageInspector(application).uninstallRelation(source, application.packageName, fixture)
            }
            assertEquals(InstalledRelation.REINSTALL, relation)
        } finally {
            fixture.delete()
        }
    }

    @Test
    fun firstArchiveScanLoadsAnApkIconButKeepsBundleAndInvalidApkFallbacks(): Unit = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsIcons-${UUID.randomUUID()}")
        check(folder.mkdirs())
        val apk = File(folder, "Embedded icon.apk")
        val bundle = File(folder, "Default icon.xapk")
        val invalid = File(folder, "Unreadable icon.apk")
        val index = File.createTempFile("archive-icons-", ".json", application.cacheDir)
        var model: ProductViewModel? = null
        try {
            File(application.applicationInfo.sourceDir).copyTo(apk)
            writeApksFixture(application, bundle, stored = true)
            invalid.writeText("Invalid APK")
            instrumentation.runOnMainSync {
                model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(index)).also {
                    it.action(ProductAction.SelectTab(ProductTab.Apks))
                }
            }
            val current = checkNotNull(model)
            val expected = listOf(apk, bundle, invalid).map { DevicePackageFiles.uri(application, it).toString() }
            val files = withTimeout(15_000) {
                current.page.first { page ->
                    page is ProductPage.Files && !page.loading && expected.all { id -> page.files.any { it.id == id } }
                } as ProductPage.Files
            }
            val rows = expected.map { id -> files.files.single { it.id == id } }
            assertTrue(rows[0].archiveIconChecked)
            val icon = checkNotNull(rows[0].archiveIcon)
            assertEquals(64, icon.width)
            assertEquals(64, icon.height)
            assertNull(rows[1].archiveIcon)
            assertTrue(rows[2].archiveIconChecked)
            assertNull(rows[2].archiveIcon)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            folder.deleteRecursively()
            index.delete()
        }
    }

    @Test
    fun openingDownloadedXapkReusesDetailsUntilTheSourceChanges(): Unit = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val application = ApplicationProvider.getApplicationContext<Application>()
        val resolver = application.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val fixtureId = UUID.randomUUID()
        val relative = "Download/PureAppsHandoff-$fixtureId/"
        val fileName = "Fixture-$fixtureId.xapk"
        val separateFolder = File(DevicePackageFiles.primaryDownloads, "PureAppsSeparate-$fixtureId")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values))
        val fixture = File.createTempFile("PureAppsHandoff-", ".xapk", application.cacheDir)
        val stagingRoot = checkNotNull(PackageInspector(application).stagingDir(UUID.randomUUID()).parentFile)
        val previousOperations = stagingRoot.listFiles().orEmpty().toSet()
        var model: ProductViewModel? = null
        fun clearTestStaging() {
            stagingRoot.listFiles().orEmpty().filterNot { it in previousOperations }.forEach { it.deleteRecursively() }
        }
        suspend fun reopen(): ProductPage {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            clearTestStaging()
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                model = ProductViewModel(application, SavedStateHandle()).also {
                    it.document(uri, flags, mimeType = "application/octet-stream")
                }
            }
            return withTimeout(15_000) {
                checkNotNull(model).page.first {
                    it is ProductPage.Result || it is ProductPage.Review && !it.inspecting
                }
            }
        }

        try {
            writeApksFixture(application, fixture, stored = true)
            checkNotNull(resolver.openOutputStream(uri)).use { output ->
                fixture.inputStream().use { it.copyTo(output) }
            }
            application.grantUriPermission(application.packageName, uri, flags)
            val page = reopen()
            assertTrue("Expected completed XAPK review, got $page", page is ProductPage.Review)
            val review = page as ProductPage.Review
            assertFalse(review.awaitingArchiveInstall)
            assertNull(review.requestedAction)
            assertEquals(fileName, review.packageReview.fileName)
            assertEquals("XAPK", review.packageReview.format)
            assertEquals(application.packageName, review.packageReview.packageName)
            assertTrue(!review.packageReview.version.isNullOrBlank())
            assertTrue((review.packageReview.minSdk ?: 0) > 0)
            assertTrue(review.packageReview.signerFingerprints.isNotEmpty())

            val stored = InstallerJournal(application).read().files.single { it.uri == uri.toString() }
            val revision = checkNotNull(stored.xapkReview) { "First inspection did not save a source revision" }.sourceRevision
            assertEquals("The untouched download should retain its source revision",
                revision, PackageInspector(application).sourceRevision(uri, null))
            val secondPage = reopen() as ProductPage.Review
            assertTrue("Expected saved details on reopen, got $secondPage", secondPage.awaitingArchiveInstall)
            assertNull(secondPage.requestedAction)
            assertEquals(review.packageReview.appLabel, secondPage.packageReview.appLabel)
            assertEquals(review.packageReview.version, secondPage.packageReview.version)
            assertEquals(review.packageReview.minSdk, secondPage.packageReview.minSdk)
            assertEquals(review.packageReview.signerFingerprints, secondPage.packageReview.signerFingerprints)
            val reopenedModel = checkNotNull(model)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                reopenedModel.action(ProductAction.ShareReviewedFile)
            }
            val share = withTimeout(5_000) { reopenedModel.effects.first() } as ProductEffect.Share
            assertEquals(uri, share.uri)
            assertEquals("XAPK", share.format)
            assertEquals(fileName, share.fileName)
            assertTrue(stagingRoot.listFiles().orEmpty().all { it in previousOperations })

            if (DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest()) {
                val downloaded = checkNotNull(DevicePackageFiles.resolveDirectoryFile(application, uri))
                check(separateFolder.mkdir())
                val separateCopy = fixture.copyTo(File(separateFolder, fileName))
                val downloadedId = DevicePackageFiles.uri(application, downloaded).toString()
                val expectedIds = setOf(downloadedId, DevicePackageFiles.uri(application, separateCopy.canonicalFile).toString())
                assertEquals(downloadedId, stored.sharedFileUri)

                // An app update can leave a remembered browser URI without its new shared-file alias.
                reopenedModel.viewModelScope.coroutineContext.job.cancelAndJoin()
                InstallerJournal(application).edit { state ->
                    state.copy(files = state.files.map {
                        if (it.uri == uri.toString()) it.copy(sharedFileUri = null) else it
                    })
                }
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    model = ProductViewModel(application, SavedStateHandle()).also {
                        it.onForeground()
                        it.action(ProductAction.SelectTab(ProductTab.Apks))
                    }
                }
                val listed = withTimeout(15_000) {
                    checkNotNull(model).page.first { current ->
                        current is ProductPage.Files && current.tab == ProductTab.Apks &&
                            current.files.map { it.id }.containsAll(expectedIds)
                    } as ProductPage.Files
                }
                val journal = InstallerJournal(application).read()
                assertEquals(downloadedId, journal.files.single { it.uri == uri.toString() }.sharedFileUri)
                assertEquals(expectedIds, listed.files.filter { it.name == fileName }.map { it.id }.toSet())
                assertEquals(2, listed.files.count { it.name == fileName })
            }

            // Replace the contents at the same URI with an invalid archive of the same size.
            checkNotNull(resolver.openOutputStream(uri, "wt")).use { output ->
                fixture.inputStream().use { input ->
                    check(input.read() >= 0)
                    output.write(0)
                    input.copyTo(output)
                }
            }
            assertTrue(reopen() is ProductPage.Result)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            setupJournal.edit { state -> state.copy(files = state.files.filterNot { it.uri == uri.toString() }) }
            clearTestStaging()
            application.revokeUriPermission(uri, flags)
            resolver.delete(uri, null, null)
            separateFolder.deleteRecursively()
            fixture.delete()
        }
    }

    @Test
    fun choosingAnXapkFromDirectoryCreatesNoStagingUntilInstallIsPressed(): Unit = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryStorage, "PureAppsDeferred-${UUID.randomUUID()}")
        check(folder.mkdir())
        val archive = File(folder, "Fixture.xapk")
        val source = DevicePackageFiles.uri(application, archive.canonicalFile).toString()
        val stagingRoot = checkNotNull(PackageInspector(application).stagingDir(UUID.randomUUID()).parentFile)
        val previousOperations = stagingRoot.listFiles().orEmpty().toSet()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }

        try {
            // An expansion file requires a separate consent step, so this test never starts a session.
            writeApksFixture(application, archive, stored = true, withExpansion = true)
            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            val root = withTimeout(5_000) { model.pickerPage.first { it != null && !it.folder.loading } }
            val id = checkNotNull(root?.folder?.directories?.firstOrNull { it.name == folder.name }).id
            instrumentation.runOnMainSync { model.action(ProductAction.EnterDirectory(id)) }
            val selection = withTimeout(5_000) {
                model.pickerPage.first { it?.folder?.label == folder.name && !it.folder.loading }
            }
            val fileId = checkNotNull(selection?.folder?.files?.singleOrNull()).id
            instrumentation.runOnMainSync {
                model.action(ProductAction.ChooseFolderFile(fileId))
                val preview = model.page.value as ProductPage.Review
                assertTrue(preview.awaitingArchiveInstall)
                assertFalse(preview.inspecting)
                assertFalse(preview.unpackingBundle)
                assertEquals("XAPK", preview.packageReview.format)
            }
            assertEquals(previousOperations, stagingRoot.listFiles().orEmpty().toSet())

            instrumentation.runOnMainSync {
                model.action(ProductAction.Install)
                val preparing = model.page.value as ProductPage.Review
                assertTrue(preparing.inspecting)
                assertTrue(preparing.unpackingBundle)
                assertEquals(ProductAction.Install, preparing.requestedAction)
            }
            withTimeout(10_000) {
                model.page.first { it is ProductPage.Review && it.packageReview.assets == ProductAssets.Unsupported }
            }
            val staged = stagingRoot.listFiles().orEmpty().single { it !in previousOperations }
            assertTrue(File(staged, "part-0.apk").isFile)
            assertFalse(File(staged, "input-0.apk").exists())
            if (Build.VERSION.SDK_INT >= 27) {
                suspend fun reopen() {
                    instrumentation.runOnMainSync { model.action(ProductAction.Back) }
                    val reopenedFolder = withTimeout(5_000) {
                        model.pickerPage.first { it?.folder?.label == folder.name && !it.folder.loading }
                    }
                    instrumentation.runOnMainSync {
                        model.action(ProductAction.ChooseFolderFile(checkNotNull(reopenedFolder?.folder?.files?.singleOrNull()).id))
                        model.action(ProductAction.Install)
                    }
                }
                reopen()
                withTimeout(10_000) {
                    model.page.first { it is ProductPage.Review && !it.inspecting && it.packageReview.assets == ProductAssets.Unsupported }
                }
                assertEquals("The same verified snapshot should be reused on another Install press", staged,
                    stagingRoot.listFiles().orEmpty().single { it !in previousOperations })

                archive.writeText("Changed invalid package")
                reopen()
                val rejected = withTimeout(10_000) { model.page.first { it is ProductPage.Result } } as ProductPage.Result
                assertTrue("A changed source must be inspected again", rejected.result.problem != null)
                assertFalse("The stale snapshot must be discarded", staged.exists())
            }
        } finally {
            model.viewModelScope.coroutineContext.job.cancelAndJoin()
            stagingRoot.listFiles().orEmpty().filterNot { it in previousOperations }.forEach { it.deleteRecursively() }
            setupJournal.edit { state -> state.copy(files = state.files.filterNot { it.uri == source }) }
            folder.deleteRecursively()
        }
    }

    @Test
    fun tvXapkKeepsAvailableLanguageSplitAndStillRejectsMissingSplits() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue((0 until application.resources.configuration.locales.size()).none {
            application.resources.configuration.locales[it].language == "ar"
        })
        // Generated with the benign fixture tooling and supplied in the debug app's cache for this device test.
        val fixture = File(application.cacheDir, "tv-ar-only.xapk")
        assumeTrue(fixture.isFile)
        val inspector = PackageInspector(application)
        val source = Uri.parse("content://${application.packageName}.missing-provider/${fixture.name}")
        val plan = inspector.inspectLocalBundle(source, fixture)
        try {
            assertEquals(PackageFormat.XAPK, plan.format)
            assertEquals(2, plan.apkFiles.size)
            inspector.verify(plan)
        } finally {
            inspector.discard(plan.operationId)
        }
        val incomplete = File.createTempFile("tv-base-only-", ".xapk", application.cacheDir)
        try {
            java.util.zip.ZipFile(fixture).use { archive ->
                ZipOutputStream(incomplete.outputStream()).use { output ->
                    output.putNextEntry(ZipEntry("base.apk"))
                    archive.getInputStream(archive.getEntry("base.apk")).use { it.copyTo(output) }
                    output.closeEntry()
                }
            }
            val failure = runCatching {
                val unexpected = inspector.inspectLocalBundle(source, incomplete)
                inspector.discard(unexpected.operationId)
            }.exceptionOrNull() as? PackageInspectionException
            assertEquals(PackageProblem.MISSING_SPLITS, failure?.problem)
        } finally { incomplete.delete() }
    }

    @Test
    fun seekableXapkUnpacksWithoutStagingTheOuterArchive() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application))
        val fixture = File.createTempFile("PureAppsSeekable-", ".xapk", DevicePackageFiles.primaryDownloads)
        val inspector = PackageInspector(application)
        val stagingRoot = checkNotNull(inspector.stagingDir(UUID.randomUUID()).parentFile)
        val previousOperations = stagingRoot.listFiles().orEmpty().toSet()
        val unpacking = mutableListOf<Boolean>()
        var showedDetailsBeforeExtraction = false
        try {
            writeApksFixture(application, fixture, stored = true)
            val source = DevicePackageFiles.uri(application, fixture.canonicalFile)
            val plan = inspector.inspect(listOf(source), onBundleUnpacking = { active ->
                unpacking.add(active)
                val operation = stagingRoot.listFiles().orEmpty().single { it !in previousOperations }
                assertFalse(File(operation, "input-0.apk").exists())
            }, onPreview = { preview ->
                if (!showedDetailsBeforeExtraction && preview.packageName == application.packageName) {
                    val operation = stagingRoot.listFiles().orEmpty().single { it !in previousOperations }
                    assertFalse(File(operation, "part-0.apk").exists())
                    assertEquals(BuildConfig.VERSION_NAME, preview.version)
                    assertEquals(application.applicationInfo.minSdkVersion, preview.minSdk)
                    assertEquals(fixture.length(), preview.sizeBytes)
                    showedDetailsBeforeExtraction = true
                }
            })
            try {
                assertTrue(showedDetailsBeforeExtraction)
                assertEquals(listOf(true, false), unpacking)
                assertEquals(PackageFormat.XAPK, plan.format)
                assertEquals(fixture.length(), plan.sourceBytes)
                inspector.verify(plan)
            } finally {
                inspector.discard(plan.operationId)
            }
        } finally {
            fixture.delete()
        }
    }

    @Test
    fun seekableApkShowsManifestDetailsBeforeCopyingAndStillVerifies() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val source = checkNotNull(InstalledApkProvider.shareUri(application, application.packageName))
        val inspector = PackageInspector(application)
        val stagingRoot = checkNotNull(inspector.stagingDir(UUID.randomUUID()).parentFile)
        val previousOperations = stagingRoot.listFiles().orEmpty().toSet()
        var sawEarlyPreview = false
        val plan = inspector.inspect(listOf(source), onPreview = { preview ->
            if (preview.packageName == application.packageName && !sawEarlyPreview) {
                val operation = stagingRoot.listFiles().orEmpty().single { it !in previousOperations }
                assertFalse(File(operation, "input-0.apk").exists())
                assertEquals(PackageFormat.APK, preview.format)
                assertEquals(BuildConfig.VERSION_NAME, preview.version)
                assertEquals(application.applicationInfo.minSdkVersion, preview.minSdk)
                assertEquals(File(application.applicationInfo.sourceDir).length(), preview.sizeBytes)
                sawEarlyPreview = true
            }
        })
        try {
            assertTrue(sawEarlyPreview)
            assertEquals(application.packageName, plan.packageName)
            assertTrue(plan.signerFingerprints.isNotEmpty())
            inspector.verify(plan)
            if (Build.VERSION.SDK_INT >= 27) assertTrue(inspector.canReuse(plan))
        } finally {
            inspector.discard(plan.operationId)
        }
    }

    @Test
    fun apkmInstallRejectsChangesToTheVerifiedStagingFile() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val fixture = File.createTempFile("PureAppsInstall-", ".apkm", application.cacheDir)
        val inspector = PackageInspector(application)
        try {
            writeApksFixture(application, fixture)
            val source = Uri.parse("content://${application.packageName}.missing-provider/${fixture.name}")
            val unpacking = mutableListOf<Boolean>()
            val plan = inspector.inspectLocalBundle(source, fixture, onBundleUnpacking = { unpacking.add(it) })
            try {
                assertEquals(listOf(true, false), unpacking)
                val preview = checkNotNull(readDevicePackagePreview(fixture, application.cacheDir) {})
                assertTrue(plan.signerFingerprints.isNotEmpty())
                if (Build.VERSION.SDK_INT >= 24 || plan.apkFiles.single().length() <= 16L * 1024 * 1024) {
                    assertEquals(plan.signerFingerprints, preview.signerFingerprints)
                } else {
                    assertTrue("Large v1 APK previews defer signature verification", preview.signerFingerprints.isEmpty())
                }
                assertEquals(PackageFormat.APKM, plan.format)
                inspector.verify(plan)
                val apk = plan.apkFiles.single()
                val modifiedAt = apk.lastModified()
                assertTrue(apk.setWritable(true))
                RandomAccessFile(apk, "rw").use { file ->
                    val firstByte = file.readUnsignedByte()
                    file.seek(0)
                    file.writeByte(firstByte xor 1)
                }
                assertTrue(apk.setLastModified(modifiedAt))
                assertTrue(apk.setReadOnly())
                val failure = assertThrows(PackageInspectionException::class.java) {
                    runBlocking { inspector.verify(plan) }
                }
                assertEquals(PackageProblem.CHANGED, failure.problem)
            } finally {
                inspector.discard(plan.operationId)
            }
        } finally {
            fixture.delete()
        }
    }

    private fun writeApksFixture(
        application: Application, fixture: File, stored: Boolean = false, withExpansion: Boolean = false,
    ) {
        val apk = File(application.applicationInfo.sourceDir)
        val entry = ZipEntry("base.apk")
        if (stored) {
            val bytes = apk.readBytes()
            entry.method = ZipEntry.STORED
            entry.size = bytes.size.toLong()
            entry.crc = CRC32().apply { update(bytes) }.value
        }
        ZipOutputStream(fixture.outputStream().buffered()).use { archive ->
            archive.putNextEntry(entry)
            apk.inputStream().use { it.copyTo(archive) }
            archive.closeEntry()
            if (withExpansion) {
                val packageName = application.packageName
                archive.putNextEntry(ZipEntry("Android/obb/$packageName/main.1.$packageName.obb"))
                archive.write(byteArrayOf(1))
                archive.closeEntry()
            }
        }
    }

    @Test
    fun apkWithCachedFolderLabelCanLocateOriginalFileBeforeAndAfterInspectionFailure() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(DevicePackageFiles.primaryDownloads, "PureAppsLocate-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val fixture = File(folder, "Fixture.apk").apply { writeText("Invalid package fixture") }
        val uri = DevicePackageFiles.uri(application, fixture.canonicalFile).toString()
        val indexFile = File.createTempFile("apk-location-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        var model: ProductViewModel? = null
        try {
            val archive = ProductFile(uri, fixture.name, "APK", fixture.length(), 1L, discovered = true,
                sourceLabel = folder.name, archiveDetails = ArchiveDetails(folder.name, null, emptyList()))
            index.save(DeviceAppsSnapshot(listOf(archive), emptyList(), emptyMap(), true))
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
            val active = checkNotNull(model)
            withTimeout(10_000) { active.initialized.first { it } }
            instrumentation.runOnMainSync {
                active.action(ProductAction.SelectTab(ProductTab.Apks))
                active.action(ProductAction.OpenFile(uri))
                val review = active.page.value as ProductPage.Review
                assertTrue("A verified local source should have a folder action immediately", review.packageReview.canBrowseFileLocation)
                assertEquals(folder.canonicalPath, review.packageReview.fileLocation)
                active.action(ProductAction.OpenFileLocation)
            }
            suspend fun checkLocated() {
                val opened = withTimeout(5_000) { active.pickerPage.first { it?.locatedFileId == uri && !it.folder.loading } }
                assertTrue(opened?.folder?.files?.any { it.id == uri } == true)
            }
            checkLocated()
            instrumentation.runOnMainSync {
                active.action(ProductAction.Back)
                active.action(ProductAction.Install)
            }
            withTimeout(10_000) { active.page.first { it is ProductPage.Result } }
            instrumentation.runOnMainSync { active.action(ProductAction.OpenFileLocation) }
            checkLocated()
            if (application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION) {
                instrumentation.runOnMainSync {
                    active.action(ProductAction.CloseDirectory)
                    active.action(ProductAction.SelectTab(ProductTab.Home))
                }
                withTimeout(5_000) { active.page.first { it is ProductPage.Home } }
            }
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            folder.deleteRecursively()
            indexFile.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun uninstalledApkWaitsForInstallAndAcceptsOnlyOneTap() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps scan requires granted file access", DevicePackageFiles.hasAccess(application))
        val folder = File(DevicePackageFiles.primaryStorage, "PureAppsDeferredApk-${UUID.randomUUID()}")
        check(folder.mkdir())
        val fixture = File(folder, "Invalid fixture.apk").apply { writeText("Invalid package") }
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            instrumentation.runOnMainSync { model.action(ProductAction.BrowseDirectory) }
            val fileId = runBlocking {
                withTimeout(10_000) {
                    val root = model.pickerPage.first { it != null && !it.folder.loading }
                    val folderId = checkNotNull(root?.folder?.directories?.firstOrNull { it.name == folder.name }).id
                    instrumentation.runOnMainSync { model.action(ProductAction.EnterDirectory(folderId)) }
                    val selected = model.pickerPage.first { it?.folder?.label == folder.name && !it.folder.loading }
                    checkNotNull(selected?.folder?.files?.firstOrNull { it.name == fixture.name }).id
                }
            }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ChooseFolderFile(fileId))
                val details = model.page.value as ProductPage.Review
                assertTrue(details.awaitingArchiveInstall)
                assertFalse(details.inspecting)
                assertFalse(details.packageReview.installedOnDevice)
                assertEquals(fixture.length(), details.packageReview.sizeBytes)
                model.action(ProductAction.Install)
                val queued = model.page.value as ProductPage.Review
                assertTrue(queued.inspecting)
                assertEquals(ProductAction.Install, queued.requestedAction)
                model.action(ProductAction.Install)
                assertTrue(queued === model.page.value)
            }
            val failed = runBlocking { withTimeout(5_000) { model.page.first { it is ProductPage.Result } } }
            assertTrue((failed as ProductPage.Result).result.problem != null)
            assertEquals(null, runBlocking { withTimeoutOrNull(250) { model.effects.first() } })
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            folder.deleteRecursively()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun reviewAgainQueuesInstallWhileCheckingTheSavedFile() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The saved file requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsHistoryReview-", ".apk", downloads).apply { writeText("Invalid package") }
        val file = SelectedFile(
            UUID.randomUUID().toString(), DevicePackageFiles.uri(application, fixture.canonicalFile).toString(),
            fixture.name, "APK", fixture.length(), 1L,
        )
        val operation = Operation(
            UUID.randomUUID().toString(), file.id, fixture.name, "com.example.pureapps.historyretry",
            emptyList(), false, 1L,
        )
        val journal = InstallerJournal(application)
        journal.edit {
            it.copy(files = listOf(file) + it.files).appendHistory(HistoryRecord(operation, 2L, Outcome.Canceled))
        }
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            withTimeout(5_000) { model.initialized.first { it } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.SelectTab(ProductTab.History))
                assertTrue((model.page.value as ProductPage.History).entries.any { it.id == operation.id && it.canRetry })
                model.action(ProductAction.Retry(operation.id))
                val review = model.page.value as ProductPage.Review
                assertTrue(review.inspecting)
                assertTrue(review.canQueueInstall)
                assertEquals(fixture.name, review.packageReview.fileName)
                model.action(ProductAction.Install)
                assertEquals(ProductAction.Install, (model.page.value as ProductPage.Review).requestedAction)
            }
            val rejected = withTimeout(5_000) { model.page.first { it is ProductPage.Result } } as ProductPage.Result
            assertTrue(rejected.result.problem != null)
            assertNull(withTimeoutOrNull(250) { model.effects.first() })
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            journal.edit { state ->
                state.copy(files = state.files.filterNot { it.id == file.id },
                    history = state.history.filterNot { it.operation.id == operation.id })
            }
            fixture.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun installFromAppsShowsInstallingWhileInspectingThePackage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps scan requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val fixture = File.createTempFile("PureAppsDirectInstall-", ".apk", downloads).apply { writeText("Test package") }
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            val apps = runBlocking {
                withTimeout(15_000) {
                    model.page.first { it is ProductPage.Files && it.files.any { file -> file.name == fixture.name } }
                } as ProductPage.Files
            }
            val file = apps.files.single { it.name == fixture.name }
            instrumentation.runOnMainSync {
                model.action(ProductAction.InstallFile(file.id))
                val details = model.page.value as ProductPage.Review
                assertTrue(details.inspecting)
                assertEquals(ProductAction.Install, details.requestedAction)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            fixture.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun returningToAppsRefreshesInTheBackground() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue("The Apps refresh test requires granted file access", DevicePackageFiles.hasAccess(application))
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val existing = File.createTempFile("PureAppsExisting-", ".apk", downloads).apply { writeText("Invalid APK fixture") }
        var added: File? = null
        val indexFile = File.createTempFile("return-to-apps-", ".json", application.cacheDir)
        val index = DeviceAppsIndex(indexFile)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle(), index)
        }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            fun awaitFile(name: String) = runBlocking {
                withTimeout(15_000) {
                    model.page.first { page ->
                        page is ProductPage.Files && page.deviceAccess == DeviceAccess.Ready && page.files.any { it.name == name }
                    } as ProductPage.Files
                }
            }

            val apk = awaitFile(existing.name).files.single { it.name == existing.name }
            val id = apk.id
            // Wait for the first scan to finish persisting before adding a new file.
            runBlocking {
                withTimeout(10_000) {
                    while (index.read()?.archives?.none { it.id == id } != false) delay(20)
                }
            }
            instrumentation.runOnMainSync {
                model.action(ProductAction.OpenFile(id))
                val opened = model.page.value
                assertTrue("An uninstalled APK should open App details immediately, was $opened", opened is ProductPage.Review)
                val details = opened as ProductPage.Review
                assertFalse(details.inspecting)
                assertTrue(details.awaitingArchiveInstall)
                assertEquals(existing.name, details.packageReview.appLabel)
                assertEquals(apk.sizeBytes, details.packageReview.sizeBytes)
            }
            val newFile = File.createTempFile("PureAppsReady-", ".xapk", downloads).apply { writeText("New discovery fixture") }
            added = newFile
            lateinit var returned: ProductPage.Files
            instrumentation.runOnMainSync {
                model.action(ProductAction.Back)
                returned = model.page.value as ProductPage.Files
            }
            assertEquals(DeviceAccess.Ready, returned.deviceAccess)
            assertTrue(returned.files.any { it.id == id })
            awaitFile(newFile.name)

            lateinit var manualRefresh: ProductPage.Files
            instrumentation.runOnMainSync {
                model.action(ProductAction.RefreshDeviceFiles)
                manualRefresh = model.page.value as ProductPage.Files
            }
            assertEquals(DeviceAccess.Loading, manualRefresh.deviceAccess)
            val refreshed = awaitFile(newFile.name)
            val xapk = refreshed.files.single { it.name == newFile.name }
            instrumentation.runOnMainSync {
                model.action(ProductAction.OpenFile(xapk.id))
                val opened = model.page.value
                assertTrue("An uninstalled XAPK should open App details immediately, was $opened", opened is ProductPage.Review)
                val details = opened as ProductPage.Review
                assertFalse(details.inspecting)
                assertTrue(details.awaitingArchiveInstall)
                assertEquals(newFile.name, details.packageReview.fileName)
                assertEquals("XAPK", details.packageReview.format)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Files)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            existing.delete()
            added?.delete()
            indexFile.delete()
        }
    }

    @Test
    fun tvConfirmedRemovalResetsOnlyTheOriginatingLibraryTab() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(application.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION)
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val removedPackage = "com.example.pureapps.removedfixture"
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
            for ((tab, otherTab) in listOf(ProductTab.Apks to ProductTab.Files, ProductTab.Files to ProductTab.Apks)) {
                instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(tab)) }
                runBlocking { withTimeout(10_000) { model.page.first { it is ProductPage.Files && it.tab == tab && !it.loading } } }
                val initial = (model.page.value as ProductPage.Files).completedUninstalls
                instrumentation.runOnMainSync {
                    assertTrue(model.beginUninstallConfirmation(removedPackage))
                    model.uninstallConfirmationFinished(false)
                    assertEquals(initial, (model.page.value as ProductPage.Files).completedUninstalls)
                    assertTrue(model.beginUninstallConfirmation(removedPackage))
                    model.uninstallConfirmationFinished(true)
                }
                runBlocking { withTimeout(10_000) { model.finishingUninstall.first { !it } } }
                assertEquals(initial + 1, (model.page.value as ProductPage.Files).completedUninstalls)
                instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(otherTab)) }
                runBlocking { withTimeout(10_000) { model.page.first { it is ProductPage.Files && it.tab == otherTab && !it.loading } } }
                val expectedOther = if (tab == ProductTab.Apks) 0 else 1
                assertEquals(expectedOther, (model.page.value as ProductPage.Files).completedUninstalls)
            }
        } finally {
            runBlocking {
                model.viewModelScope.coroutineContext.job.cancelAndJoin()
                setupJournal.edit { state -> state.copy(history = state.history.filterNot { it.operation.packageName == removedPackage }) }
            }
        }
    }

    @Test
    fun uninstallProgressStartsAfterSuccessAndSkipsCancellation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            instrumentation.runOnMainSync {
                assertTrue(model.beginUninstallConfirmation(application.packageName))
                assertFalse(model.finishingUninstall.value)
                assertFalse(model.beginUninstallConfirmation(application.packageName))
                model.uninstallConfirmationFinished(false)
                assertFalse(model.finishingUninstall.value)

                assertTrue(model.beginUninstallConfirmation(application.packageName))
                model.uninstallConfirmationFinished(true)
                assertTrue(model.finishingUninstall.value)
                assertFalse(model.beginUninstallConfirmation(application.packageName))
            }
            runBlocking { withTimeout(5_000) { model.finishingUninstall.first { !it } } }
            instrumentation.runOnMainSync {
                assertTrue(model.beginUninstallConfirmation(application.packageName))
                model.uninstallConfirmationFinished(false)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun oversizedPickerSelectionStopsBeforeReadingAnyMember() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.documents((0..MAX_SELECTED_APKS).map { Uri.parse("content://fixture.local/$it") }, 0, true)
        }
        try {
            val page = runBlocking { withTimeout(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.PackageTooLarge, result.problem)
            assertEquals("inspect_too_many_apks", result.diagnostic)
            assertTrue(result.reviewFailure)
            assertFalse(result.canRetry)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun aPickerResponseWithoutAReadGrantCannotStartInspection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.documents(listOf(Uri.parse("content://fixture.local/base"), Uri.parse("content://fixture.local/en")), 0, true)
        }
        try {
            val page = runBlocking { withTimeout(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.Unreadable, result.problem)
            assertEquals("picker_read_grant_unavailable", result.diagnostic)
            assertTrue(result.reviewFailure)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }
    @Test
    fun topLevelTabsReturnHomeAndContextualLinksReturnToTheirSource() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync {
                model.action(ProductAction.SelectTab(ProductTab.Files))
                assertTrue(model.page.value is ProductPage.Files)
                model.action(ProductAction.SelectTab(ProductTab.History))
                assertTrue(model.page.value is ProductPage.History)
                model.action(ProductAction.SelectTab(ProductTab.Files))
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Home)
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.ShowHistory)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun tvPrivacyPolicyOpensInsideTheAppAndReturnsToSettings() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (application.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK != Configuration.UI_MODE_TYPE_TELEVISION) return
        if (application.getString(R.string.product_privacy_url).isBlank()) return
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            runBlocking { withTimeout(5_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.OpenLink(ProductLink.Privacy))
                assertEquals(ProductPage.Privacy(Uri.parse(application.getString(R.string.product_privacy_url))), model.page.value)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun termsToolbarBackOpensTheHomepageBeforeReturningToSettings() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
        try {
            runBlocking { withTimeout(5_000) { model.initialized.first { it } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.ShowTerms)
                assertEquals(ProductPage.Terms(Uri.parse("https://pureapps.com/terms/")), model.page.value)

                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)

                model.action(ProductAction.ShowTerms)
                model.action(ProductAction.LeaveTermsForWebsite)
                assertTrue(model.page.value is ProductPage.Terms)
            }
            val effect = runBlocking { withTimeout(5_000) { model.effects.first() } }
            assertEquals(ProductEffect.OpenLink(Uri.parse("https://pureapps.com/"), closeTermsOnReturn = true), effect)
            instrumentation.runOnMainSync {
                model.onTermsBrowserOpened()
                model.onBackground()
                model.onForeground()
                assertTrue(model.page.value is ProductPage.Terms)
                model.onForeground(activityResumed = true)
                assertTrue(model.page.value is ProductPage.Settings)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun primaryChoiceDuringStartupOpensOnlyTheSingleDocumentPicker() {
        lateinit var model: ProductViewModel
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            val effect = runBlocking { withTimeoutOrNull(5_000) { model.effects.first() } }
            assertEquals(ProductEffect.ChooseDocument, effect)
            assertEquals(null, model.pickerPage.value)
            instrumentation.runOnMainSync { model.action(ProductAction.ChooseFolder) }
            assertEquals(ProductEffect.ChooseFolder, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync { model.folderSelected(null, 0) }
            assertEquals(null, model.pickerPage.value)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun settingsBackReturnsToEntryAndMissingShareOffersPicker() {
        lateinit var model: ProductViewModel
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.ShowFiles)
            }
            runBlocking { withTimeout(15_000) { model.page.first { it is ProductPage.Files && !it.showsLoadingIndicator } } }
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowHistory)
                assertTrue(model.page.value is ProductPage.History)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Files)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)
                model.inaccessibleHandoff()
            }
            val page = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.SharedFileUnavailable, result.problem)
            assertFalse(result.canRetry)
            assertTrue(result.reviewFailure)
            instrumentation.runOnMainSync { model.action(ProductAction.ChooseFile) }
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeoutOrNull(5_000) { model.effects.first() } })
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun unresolvedNativeSessionRechecksWithoutStartingAnotherInstall() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val installer = application.packageManager.packageInstaller
        assumeTrue("The fixture requires an idle package installer", installer.mySessions.isEmpty())
        // An empty app-owned platform session without an Ackpine handle exercises reconciliation.
        // No APK is written or committed. Only this test's session is ever abandoned.
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        lateinit var model: ProductViewModel
        try {
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val initial = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Progress } } }
            assertEquals(ProductPhase.StatusUnavailable, (initial as ProductPage.Progress).phase)
            instrumentation.runOnMainSync { model.action(ProductAction.ResumeConfirmation) }
            val checked = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Progress && it.recheckComplete } } }
            assertTrue(checked is ProductPage.Progress)
            assertEquals(listOf(id), installer.mySessions.map { it.sessionId })
            installer.abandonSession(id)
            runBlocking { withTimeout(5_000) { while (installer.mySessions.any { it.sessionId == id }) delay(50) } }
            instrumentation.runOnMainSync { model.action(ProductAction.ResumeConfirmation) }
            val home = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Home && it.feedback != null } } }
            assertTrue(home is ProductPage.Home)
            assertTrue(installer.mySessions.isEmpty())
        } finally {
            if (installer.mySessions.any { it.sessionId == id }) installer.abandonSession(id)
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun reviewOpenedFromAnotherAppReturnsAfterTheProcessIsRecreated(): Unit = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val resolver = application.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val fileName = "PureAppsRestore-${UUID.randomUUID()}.xapk"
        val uri = checkNotNull(resolver.insert(
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            },
        ))
        val fixture = File.createTempFile("PureAppsRestore-", ".xapk", application.cacheDir)
        var model: ProductViewModel? = null
        suspend fun awaitReview() = withTimeoutOrNull(15_000) {
            checkNotNull(model).page.first { it is ProductPage.Result || it is ProductPage.Review && !it.inspecting }
        }
        try {
            writeApksFixture(application, fixture, stored = true)
            checkNotNull(resolver.openOutputStream(uri)).use { output -> fixture.inputStream().use { it.copyTo(output) } }
            // The sending app's grant is not persistable. It lasts while the task does.
            application.grantUriPermission(application.packageName, uri, flags)
            val saved = SavedStateHandle()
            instrumentation.runOnMainSync {
                model = ProductViewModel(application, saved).also { it.document(uri, flags, mimeType = "application/octet-stream") }
            }
            val opened = awaitReview()
            assertTrue("Expected a review of the opened file, got $opened", opened is ProductPage.Review)

            // Android 11 stops the process when "Install unknown apps" changes. The saved values
            // return, the in-memory record of the grant does not.
            checkNotNull(model).viewModelScope.coroutineContext.job.cancelAndJoin()
            val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
            instrumentation.runOnMainSync { model = ProductViewModel(application, restored) }
            val returned = awaitReview()
            assertTrue("The review was dropped after the restart, got ${checkNotNull(model).page.value}", returned is ProductPage.Review)
            assertEquals(fileName, (returned as ProductPage.Review).packageReview.fileName)
        } finally {
            model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            application.revokeUriPermission(uri, flags)
            InstallerJournal(application).edit { state -> state.copy(files = state.files.filterNot { it.uri == uri.toString() }) }
            resolver.delete(uri, null, null)
            fixture.delete()
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun backDuringAPackageCheckAcceptsTheNextSelectionAtOnce() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        assumeTrue(DevicePackageFiles.hasAccess(application) && application.hasInstallAccessForTest())
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, "PureAppsBusy-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val first = File(folder, "first.apk").apply { writeText("First package") }
        val second = File(folder, "second.apk").apply { writeText("Second package") }
        val ids = listOf(first, second).map { DevicePackageFiles.uri(application, it.canonicalFile).toString() }
        val indexFile = File.createTempFile("apps-busy-", ".json", application.cacheDir)
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(indexFile)) }
        try {
            instrumentation.runOnMainSync { model.action(ProductAction.SelectTab(ProductTab.Apks)) }
            runBlocking {
                checkNotNull(withTimeoutOrNull(15_000) {
                    model.page.first { it is ProductPage.Files && !it.loading && it.files.map(ProductFile::id).containsAll(ids) }
                }) { "Timed out at listing: ${model.page.value}" }
            }
            instrumentation.runOnMainSync {
                model.action(ProductAction.InstallFile(ids[0]))
                assertTrue((model.page.value as ProductPage.Review).inspecting)
                model.action(ProductAction.Back)
                assertTrue("Back should leave the check, was ${model.page.value}", model.page.value is ProductPage.Files)
                // The cancelled check cannot finish while this thread is held, as with a long
                // signature check on a slow device.
                model.action(ProductAction.InstallFile(ids[1]))
                val next = model.page.value
                assertTrue("The next selection was ignored after Back: $next",
                    next is ProductPage.Review && next.packageReview.fileName == second.name)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
            folder.deleteRecursively()
            indexFile.delete()
        }
    }
}

package app.pwhs.universalinstaller

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.DeviceAccess
import app.pwhs.universalinstaller.presentation.product.FileTypeFilter
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.PickerDirectory
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import app.pwhs.universalinstaller.presentation.product.PickerFolderSummary
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.ProductFileRow
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductReview
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import app.pwhs.universalinstaller.presentation.product.productColorScheme
import app.pwhs.universalinstaller.state.DevicePackageFiles
import app.pwhs.universalinstaller.state.InstallerJournal
import app.pwhs.universalinstaller.state.ProductViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class ProductLibraryTest {
    private val motionScale = object : MotionDurationScale {
        override var scaleFactor = 1f
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>(effectContext = motionScale)

    private val app = PickerFolderFile("a", "Notes.apk", "APK", 100)
    private val bundle = PickerFolderFile("b", "Notes.xapk", "XAPK", 200)
    private val actions = mutableListOf<ProductAction>()

    @Test
    fun directoryHeaderTogglesSearchAfterRefreshAndKeepsFiltersSeparate() {
        val directory = ProductPage.Picker(PickerFolderState(
            "Download", listOf(bundle.copy(dateMillis = 1L), app.copy(dateMillis = 2L)),
            directories = listOf(PickerDirectory("nested", "Nested")),
        ))
        var page by mutableStateOf<ProductPage>(directory)
        compose.runOnUiThread {
            compose.activity.setContent { PureAppsTheme { ProductScreen(page, {}) } }
        }
        fun rowTop(name: String) = compose.onNodeWithText(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertTrue(rowTop(app.name) < rowTop(bundle.name))
        val search = compose.onNodeWithContentDescription("Search by name or format")
        val filter = compose.onNodeWithContentDescription("Filter files").assertIsDisplayed()
        val refresh = compose.onNodeWithContentDescription("Refresh folder").assertIsDisplayed()
        val openSearch = compose.onNodeWithContentDescription("Search directory").assertIsDisplayed()
        val filterBounds = filter.fetchSemanticsNode().boundsInRoot
        val refreshBounds = refresh.fetchSemanticsNode().boundsInRoot
        val searchButtonBounds = openSearch.fetchSemanticsNode().boundsInRoot
        assertTrue(searchButtonBounds.left >= refreshBounds.right)
        assertTrue(filterBounds.left >= searchButtonBounds.right)
        assertEquals(refreshBounds.center.y, searchButtonBounds.center.y, 1f)
        search.assertDoesNotExist()
        openSearch.performClick()
        search.assertIsDisplayed().assertIsFocused()
        assertEquals(refreshBounds.center.y, search.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        refresh.assertDoesNotExist()
        filter.assertDoesNotExist()
        compose.onNodeWithText("Directory").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close search").performClick()
        filter.performClick()
        compose.onNodeWithText("Sort").assertIsDisplayed()
        compose.onNodeWithText("File type").performClick()
        compose.onNodeWithText("APKM").assertDoesNotExist()
        compose.onNodeWithText("XAPK").performClick()
        filter.assertIsSelected()
        compose.onNodeWithText(bundle.name).assertIsDisplayed()
        compose.onNodeWithText(app.name).assertDoesNotExist()
        compose.onNodeWithText("Nested").assertIsDisplayed()
        filter.performClick()
        compose.onNodeWithText("File type").performClick()
        compose.onNodeWithText("All files").performClick()
        compose.onNodeWithText(app.name).assertIsDisplayed()
        filter.performClick()
        compose.onNodeWithText("Sort").performClick()
        compose.onNodeWithText("Most recent").assertIsSelected()
        compose.onNodeWithText("Largest first").performClick()
        val larger = compose.onNodeWithText(bundle.name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val smaller = compose.onNodeWithText(app.name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertTrue(larger < smaller)
        openSearch.performClick()
        search.performTextReplacement("xapk")
        compose.onNodeWithText(app.name).assertDoesNotExist()
        compose.onNodeWithContentDescription("Close search").performClick()
        search.assertDoesNotExist()
        compose.onNodeWithText(app.name).assertIsDisplayed()

        compose.runOnIdle { page = ProductPage.Home() }
        compose.onNodeWithText("Directory").assertDoesNotExist()
        compose.runOnIdle { page = directory }
        assertTrue(rowTop(app.name) < rowTop(bundle.name))
    }

    @Test
    fun directoryControlsStayInPlaceWhileTheFolderLoads() {
        var page by mutableStateOf(ProductPage.Picker(PickerFolderState("Download", loading = true), sharedStorage = true,
            breadcrumbs = listOf("Storage locations", "Internal storage", "Download")))
        compose.runOnUiThread {
            compose.activity.setContent { PureAppsTheme { ProductScreen(page, {}) } }
        }
        val search = compose.onNodeWithContentDescription("Search directory")
        compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
        val path = compose.onNodeWithText("Internal storage")
        val searchBounds = search.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val pathBounds = path.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertDoesNotExist()
        compose.runOnIdle { page = page.copy(folder = page.folder.copy(loading = false, files = listOf(app))) }
        compose.onNodeWithText(app.name).assertIsDisplayed()
        assertEquals(searchBounds, search.fetchSemanticsNode().boundsInRoot)
        assertEquals(pathBounds, path.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun directoryScrollsToAndHighlightsTheFileFromAppDetails() {
        val target = PickerFolderFile("target", "Zulu Target.apk", "APK", 200)
        val files = List(30) { index -> PickerFolderFile("file-$index", "Archive $index.apk", "APK", 100) }
        val subfolders = List(5) { index -> PickerDirectory("folder-$index", "Folder $index") }
        display(ProductPage.Picker(
            PickerFolderState("Download", files + target, incomplete = true, directories = subfolders),
            sharedStorage = true,
            breadcrumbs = listOf("Storage locations", "Internal storage", "Download"),
            locatedFileId = target.id,
        ))
        val targetRow = compose.onNodeWithText(target.name)
        compose.waitUntil(timeoutMillis = 5_000) { targetRow.isDisplayed() }
        val highlight = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Located file")
        compose.onNode(highlight, useUnmergedTree = true).assertIsDisplayed()
        targetRow.performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFolderFile(target.id)), actions) }
    }

    @Test
    fun directoryKeepsSearchInTheHeaderWhileKeyboardIsOpen() {
        display(ProductPage.Picker(PickerFolderState("Downloads", listOf(app, bundle)), sharedStorage = true))
        val header = compose.onNodeWithText("Directory").assertIsDisplayed()
        val search = compose.onNodeWithContentDescription("Search by name or format")
        val originalHeader = compose.onNodeWithContentDescription("Refresh folder").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("Search directory").performClick()
        search.assertIsFocused()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.runOnIdle {
                ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
        }
        header.assertDoesNotExist()
        assertEquals(originalHeader.center.y, search.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        compose.onNodeWithContentDescription("Refresh folder").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filter files").assertDoesNotExist()
        search.performTextReplacement("xapk")
        compose.onNodeWithText(bundle.name).assertIsDisplayed()
        compose.onNodeWithContentDescription("Close search").performClick()
        header.assertIsDisplayed()
        compose.onNodeWithContentDescription("Refresh folder").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter files").assertIsDisplayed()
    }

    @Test
    fun directoryShowsClickableBreadcrumbsBelowSearch() {
        display(ProductPage.Picker(PickerFolderState("Packages", listOf(app)), sharedStorage = true,
            breadcrumbs = listOf("Storage locations", "Internal storage", "Download", "Packages")))
        compose.onNodeWithText("Directory").assertIsDisplayed()
        compose.onNodeWithText("Storage locations").assertDoesNotExist()
        compose.onNodeWithContentDescription("Choose a file").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search directory").performClick()
        val search = compose.onNodeWithContentDescription("Search by name or format").assertIsDisplayed()
        val root = compose.onNodeWithText("Internal storage").assertIsDisplayed()
        val parent = compose.onNodeWithText("Download").assertIsDisplayed()
        val current = compose.onNodeWithText("Packages").assertIsDisplayed()
        assertTrue(root.fetchSemanticsNode().boundsInRoot.top >= search.fetchSemanticsNode().boundsInRoot.bottom)
        assertTrue(parent.fetchSemanticsNode().boundsInRoot.left > root.fetchSemanticsNode().boundsInRoot.left)
        assertTrue(current.fetchSemanticsNode().boundsInRoot.left > parent.fetchSemanticsNode().boundsInRoot.left)
        root.performClick()
        parent.performClick()
        current.performClick()
        compose.runOnIdle { assertEquals((1..3).map { ProductAction.OpenDirectoryBreadcrumb(it) }, actions) }
    }

    @Test
    fun directorySortsFoldersByPackageCountThenAlphabetically() {
        val folders = listOf("Alpha Empty", "Beta Packages", "Gamma Packages", "Omega Packages", "Zulu Empty")
        val counts = listOf(0, 2, 2, 5, 0)
        val directories = folders.zip(counts).map { (name, count) ->
            PickerDirectory(name, name, PickerFolderSummary(count, if (count == 0) emptyList() else listOf("APK")))
        }
        display(ProductPage.Picker(PickerFolderState("Downloads", directories = directories)))
        val order = listOf("Omega Packages", "Beta Packages", "Gamma Packages", "Alpha Empty", "Zulu Empty")
        val positions = order.map { compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top }
        assertTrue("Visible folder order: $positions", positions.zipWithNext().all { (above, below) -> above < below })
    }

    @Test
    fun folderRowsShowFormatIconsAndMuteFoldersWithoutPackages() {
        val folders = listOf(
            PickerDirectory("apps", "App packages", PickerFolderSummary(2, listOf("APK", "XAPK"))),
            PickerDirectory("empty", "Empty folder", PickerFolderSummary()),
        )
        display(ProductPage.Picker(PickerFolderState("Downloads", directories = folders)))
        val folder = compose.onNodeWithText("App packages", useUnmergedTree = true).assertIsDisplayed()
        for (format in listOf("APK", "XAPK")) {
            val icon = compose.onNodeWithContentDescription(format, useUnmergedTree = true).assertIsDisplayed()
            assertTrue(icon.fetchSemanticsNode().boundsInRoot.left > folder.fetchSemanticsNode().boundsInRoot.left)
        }
        fun labelColor(node: SemanticsNodeInteraction): Color {
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.color
        }
        val empty = compose.onNodeWithText("Empty folder", useUnmergedTree = true).assertIsDisplayed()
        val uiMode = compose.activity.resources.configuration.uiMode
        val colors = productColorScheme(uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
        assertEquals(colors.onSurface, labelColor(folder))
        assertEquals(colors.outline, labelColor(empty))
        compose.onNodeWithText("Empty folder").performClick()
        compose.onNodeWithText("App packages").performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.EnterDirectory("empty"), ProductAction.EnterDirectory("apps")), actions) }
    }

    @Test
    fun emptyPackageSectionsAreCenteredInTheirContentArea() {
        val pages = listOf(
            ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks) to
                "No app package files found",
            ProductPage.Picker(PickerFolderState("Downloads")) to "No package files found",
        )
        for ((page, title) in pages) {
            display(page)
            compose.onNodeWithText("Choose a file").assertDoesNotExist()
            val content = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .fetchSemanticsNode().boundsInRoot
            val heading = compose.onNodeWithText(title).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(content.center.x, heading.center.x, 1f)
            assertEquals(content.center.y, heading.center.y, with(compose.density) { 44.dp.toPx() })
        }
    }

    @Test
    fun scopedApkLibraryOffersIndividualFileSelection() {
        display(ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.Unavailable,
            tab = ProductTab.Apks, manualFileSelection = true))
        compose.onNodeWithText("Choose a file").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun playPermissionSetupOffersBothPermissionsWithoutChooseFile() {
        display(ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.NeedsPermission,
            installAccessGranted = false, manualFileSelection = true, tab = ProductTab.Apks))
        compose.onNodeWithText("Allow file access").assertIsDisplayed()
        compose.onNodeWithText("Allow installations").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Show APKs").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Choose a file").assertDoesNotExist()
    }

    @Test
    fun scopedEmptySearchKeepsSingleDocumentFallback() {
        display(ProductPage.Picker(PickerFolderState("Packages", listOf(app, bundle), incomplete = true)))
        compose.onNodeWithContentDescription("Search directory").performClick()
        compose.onNodeWithContentDescription("Search by name or format").performTextReplacement("missing")
        compose.onNodeWithText("No match in the files shown.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Choose a file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun exactFormatSearchMatchesTheSameSingleFileInFolderAndLibrary() {
        display(ProductPage.Picker(PickerFolderState("Packages", listOf(app, bundle))))
        compose.onNodeWithContentDescription("Search directory").performClick()
        compose.onNodeWithContentDescription("Search by name or format").performTextReplacement(".apk")
        compose.onNodeWithText("1 matching file").assertDoesNotExist()
        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
        compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
        display(ProductPage.Files(listOf(app, bundle).map { ProductFile(it.id, it.name, it.format, it.sizeBytes, 1L) },
            tab = ProductTab.Apks))
        compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search files").performClick()
        compose.onNodeWithContentDescription("Search by name or format").assertIsFocused().performTextReplacement("APK")
        compose.onNodeWithText("1 matching file").assertDoesNotExist()
        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
        compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close search").performClick()
        compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
        compose.onNodeWithText("Notes.xapk").assertIsDisplayed()
    }

    @Test
    fun longPressOffersDeletionOnlyForPackageFiles() {
        val files = listOf(
            ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L),
            ProductFile(bundle.id, bundle.name, bundle.format, bundle.sizeBytes, 2L,
                installed = true, installedAppLabel = "Pocket Notes"),
        )
        val installedOnly = ProductFile("installed", "Calendar", "", null, 3L, installed = true, installedOnly = true)
        display(ProductPage.Files(files + installedOnly, deviceAccess = DeviceAccess.Ready))

        for (file in files) {
            val row = compose.onNodeWithText(file.installedAppLabel ?: file.name).assertIsDisplayed()
            row.performTouchInput { longClick() }
            compose.onNodeWithTag("destructive_menu_icon", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("Delete file").assertIsDisplayed().performClick()
            val title = compose.onNodeWithText("Delete file?").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val icon = compose.onNodeWithTag("package_delete_dialog_icon", useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(icon.right <= title.left)
            assertEquals(title.center.y, icon.center.y, 1f)
            compose.onNodeWithText("Permanently delete “${file.name}” from storage?").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.runOnIdle { assertTrue(actions.isEmpty()) }
        }

        val installedRow = compose.onNodeWithText(installedOnly.name).assertIsDisplayed()
        installedRow.performTouchInput { longClick() }
        compose.onNodeWithText("Delete file").assertDoesNotExist()
        installedRow.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        compose.onNodeWithText(app.name).performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFile(app.id)), actions) }
    }

    @Test
    fun deleteFilePressHighlightsTheWholeMenuCard() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val file = ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L)
        display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks))
        compose.onNodeWithText(file.name).performTouchInput { longClick() }
        val card = compose.onNode(isPopup()).assertIsDisplayed()
        val edgeInset = with(compose.density) { 4.dp.roundToPx() }
        fun edgeColors(): Pair<Color, Color> {
            val pixels = card.captureOnDevice(popup = true).toPixelMap()
            val centerX = pixels.width / 2
            return pixels[centerX, edgeInset] to pixels[centerX, pixels.height - 1 - edgeInset]
        }

        val (top, bottom) = edgeColors()
        card.performTouchInput { down(center) }
        try {
            compose.waitUntil(timeoutMillis = 2_000) {
                val (pressedTop, pressedBottom) = edgeColors()
                pressedTop != top && pressedBottom != bottom
            }
        } finally {
            card.performTouchInput { up() }
        }
        compose.onNodeWithText("Delete file?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
    }

    @Test
    fun appsDisplayInstalledNamesAndSearchByNameOrFilename() {
        display(ProductPage.Files(listOf(
            ProductFile(app.id, "download-987.apk", app.format, app.sizeBytes, 1L,
                installed = true, installedAppLabel = "Pocket Notes"),
            ProductFile(bundle.id, bundle.name, bundle.format, bundle.sizeBytes, 1L),
        )))
        compose.onNodeWithText("Pocket Notes").assertIsDisplayed()
        compose.onNodeWithText("download-987.apk").assertDoesNotExist()
        compose.onNodeWithText(bundle.name).assertIsDisplayed()

        compose.onNodeWithContentDescription("Search files").performClick()
        val search = compose.onNodeWithContentDescription("Search by name")
        compose.onNodeWithText("Search by name", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
        for (query in listOf("Pocket", "download-987.apk")) {
            search.performTextReplacement(query)
            compose.onNodeWithText("Pocket Notes").assertIsDisplayed()
            compose.onNodeWithText(bundle.name).assertDoesNotExist()
        }
    }

    @Test
    fun appsHideTheInstallSourceForInstalledPackages() {
        val play = ProductFile("play", "Play Notes", "", 100L, 1L,
            installed = true, installedOnly = true, installSource = AppInstallSource.GooglePlay)
        val apk = ProductFile("apk", "Reader.apk", "APK", 100L, 1L,
            installed = true, installSource = AppInstallSource.Apk)
        val unknown = ProductFile("unknown", "Clock", "", 100L, 1L,
            installed = true, installedOnly = true, installSource = AppInstallSource.Unknown)
        val download = ProductFile("download", "Camera.apk", "APK", 100L, 1L)
        display(ProductPage.Files(listOf(play, apk, unknown, download), deviceAccess = DeviceAccess.Ready))
        for (file in listOf(play, apk, unknown, download)) compose.onNodeWithText(file.name).assertIsDisplayed()
        for (source in listOf("Google Play", "PureApps", "Unknown source")) {
            compose.onNodeWithText(source, substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun newlyInstalledAppAppearsAtTheTopAndCanBeFilteredOutWithArchives() {
        var files by mutableStateOf((1..20).map {
            ProductFile("file-$it", "Package $it.apk", "APK", 100L, 1L, addedAtMillis = 1L)
        })
        val installed = ProductFile(
            "installed:com.example.notes", "Installed Notes", "", 100L, 2L, addedAtMillis = 2L,
            packageName = "com.example.notes", installed = true, installedOnly = true,
        )
        var filter by mutableStateOf(FileTypeFilter.All)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(ProductPage.Files(files, deviceAccess = DeviceAccess.Ready, typeFilter = filter, tab = ProductTab.Apks), { action ->
                        if (action is ProductAction.SetFileTypeFilter) filter = action.filter
                    })
                }
            }
        }
        compose.onNodeWithText("Package 1.apk").assertIsDisplayed()
        compose.runOnIdle { files = files + installed }

        compose.onNodeWithText(installed.name).assertIsDisplayed()
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        assertEquals(0f, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
        compose.onNodeWithContentDescription("Filter and sort files, All files, Most recent").performClick()
        compose.onNodeWithText("File type").performClick()
        compose.onNodeWithText("APK").performClick()
        compose.onNodeWithText(installed.name).assertDoesNotExist()
        compose.onNodeWithText("Package 1.apk").assertIsDisplayed()
    }

    @Test
    fun backgroundScanKeepsTheFirstArchiveVisibleAtTheTop() {
        val cachedFiles = (1..40).map { index ->
            ProductFile("cached-$index", "Package $index.apk", "APK", 100L, 1L, modifiedAtMillis = 1L)
        }
        val newArchive = ProductFile("new", "Latest.apk", "APK", 100L, 2L, discovered = true, modifiedAtMillis = 2L)
        var page by mutableStateOf(ProductPage.Files(cachedFiles, deviceAccess = DeviceAccess.Ready))
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(page, onAction = {}) }
            }
        }

        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithText(cachedFiles.first().name).assertIsDisplayed()
        assertEquals(0f, scrollPosition(), 0f)
        compose.runOnIdle { page = page.copy(files = cachedFiles + newArchive) }
        assertEquals(0f, scrollPosition(), 0f)
        compose.onNodeWithText(newArchive.name).assertIsDisplayed()

        list.performScrollToIndex(25)
        val anchoredFile = cachedFiles[24]
        compose.onNodeWithText(anchoredFile.name).assertIsDisplayed()
        compose.runOnIdle {
            val newerArchive = newArchive.copy(id = "newer", name = "Newer.apk", modifiedAtMillis = 3L)
            page = page.copy(files = page.files + newerArchive)
        }
        assertTrue(scrollPosition() > 0f)
        compose.onNodeWithText(anchoredFile.name).assertIsDisplayed()
    }

    @Test
    fun openingAppsFromHomeStartsAtTheTopAndDetailsBackKeepsThePosition() {
        val entries = (1..40).map { index ->
            ProductFile("file-$index", "Package $index.apk", "APK", 100L, 1L)
        }
        val selected = entries[25]
        val home = ProductPage.Home()
        val files = ProductPage.Files(entries, deviceAccess = DeviceAccess.Ready)
        val details = ProductPage.Review(ProductReview("Selected package", selected.name, "com.example.selected", "APK", 100L))
        var page by mutableStateOf<ProductPage>(home)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(page, onAction = { action ->
                        when (action) {
                            ProductAction.SelectTab(ProductTab.Home) -> page = home
                            ProductAction.SelectTab(ProductTab.Files), ProductAction.Back -> page = files
                            ProductAction.OpenFile(selected.id) -> page = details
                            else -> Unit
                        }
                    })
                }
            }
        }

        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithText("Browse apps").performScrollTo().performClick()
        list.performScrollToIndex(25)
        val scrolledPosition = scrollPosition()
        assertTrue(scrolledPosition > 0f)
        compose.onNodeWithText(selected.name).performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(scrolledPosition, scrollPosition(), 0f)

        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Browse apps").performScrollTo().performClick()
        assertEquals(0f, scrollPosition(), 0f)
        compose.onNodeWithText(entries.first().name).assertIsDisplayed()
    }

    @Test
    fun appsKeepPackageSharingInTheDetailsHeader() {
        display(ProductPage.Files(listOf(
            ProductFile("new", "New Notes.apk", "APK", 100, 4, discovered = true),
            ProductFile("backed", "archive.apk", "APK", 100, 3, installed = true, installedAppLabel = "Backed Notes"),
            ProductFile("standalone", "Installed Only", "", 100, 2, installed = true, installedOnly = true),
            ProductFile("missing", "Missing.apk", "APK", 100, 1, available = false),
        )), Modifier.width(320.dp))

        for (name in listOf("New Notes.apk", "Backed Notes", "Installed Only", "Missing.apk")) {
            compose.onNodeWithContentDescription("Share $name").assertDoesNotExist()
        }
        val share = compose.onNodeWithContentDescription("Share original")
        share.assertDoesNotExist()
        compose.onNodeWithText("New Notes.apk").performClick()
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.OpenFile("new")), actions)
        }

        val details = ProductReview("Notes", "Notes.apk", "com.example.notes", "APK", 100)
        for (installed in listOf(false, true)) {
            display(ProductPage.Review(details.copy(installedOnDevice = installed, canShare = true)))
            val heading = compose.onNodeWithText("App details").fetchSemanticsNode().boundsInRoot
            val button = share.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
            assertTrue(button.left > heading.right && button.top < heading.bottom && button.bottom > heading.top)
            assertTrue(screen.right - button.right <= with(compose.density) { 20.dp.toPx() })
            share.performClick()
        }
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.OpenFile("new"), ProductAction.ShareReviewedFile, ProductAction.ShareReviewedFile), actions)
        }
        display(ProductPage.Review(details.copy(installedOnDevice = true, installedOnly = true)))
        share.assertDoesNotExist()
    }

    @Suppress("DEPRECATION")
    @Test
    fun systemLauncherAppsFollowTheSettingAndHaveAVisibleBadge() {
        val application = compose.activity.application
        assumeTrue("The Apps list requires shared file access", DevicePackageFiles.hasAccess(application))
        assumeTrue(application.hasInstallAccessForTest())
        val systemPackage = application.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
        ).firstOrNull {
            val activity = it.activityInfo
            activity?.exported == true && activity.packageName == "com.android.settings" &&
                activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
        }?.activityInfo?.packageName
        assumeTrue("The test requires a visible Android Settings launcher", systemPackage != null)
        val model = ViewModelProvider(compose.activity)[ProductViewModel::class.java]
        compose.waitUntil { model.initialized.value }

        val systemSwitch = compose.onNodeWithText("Show system apps")
        val installedSwitch = compose.onNodeWithText("Show installed apps")
        fun showSettings() {
            compose.runOnIdle { model.action(ProductAction.ShowSettings) }
            systemSwitch.performScrollTo().assertIsDisplayed()
        }
        fun showApps() {
            compose.runOnIdle {
                model.action(ProductAction.Back)
                model.action(ProductAction.ShowFiles)
            }
        }
        fun setSwitch(node: SemanticsNodeInteraction, value: ToggleableState) {
            node.performScrollTo()
            if (node.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] != value) node.performClick()
            compose.waitUntil { node.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == value }
        }
        fun systemRow() = (model.page.value as? ProductPage.Files)?.files?.firstOrNull {
            it.installedOnly && it.packageName == systemPackage
        }

        showSettings()
        val originalSystem = systemSwitch.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        val originalInstalled = installedSwitch.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        try {
            setSwitch(installedSwitch, ToggleableState.On)
            setSwitch(systemSwitch, ToggleableState.On)
            assertTrue(runBlocking { InstallerJournal(application).read().showSystemApps })
            showApps()
            compose.waitUntil(timeoutMillis = 15_000) { systemRow() != null }
            val row = hasText(checkNotNull(systemRow()).appsDisplayName) and hasText("System")
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(row)
            compose.onNode(row).assertIsDisplayed().performClick()
            compose.onNodeWithText("App details").assertIsDisplayed()
            compose.onNodeWithText("Open").assertIsDisplayed()
            compose.onNodeWithText("Uninstall").assertDoesNotExist()
            compose.onNodeWithContentDescription("Share original").assertDoesNotExist()
            compose.onNodeWithContentDescription("Share Google Play link").assertDoesNotExist()
            compose.onNodeWithContentDescription("View on Play Store").assertDoesNotExist()
            compose.runOnIdle {
                val beganUninstall = model.beginUninstallConfirmation(checkNotNull(systemPackage))
                if (beganUninstall) model.uninstallConfirmationFinished(false)
                assertTrue("System apps should not open Android's uninstall dialog", !beganUninstall)
                model.action(ProductAction.Back)
            }

            showSettings()
            setSwitch(installedSwitch, ToggleableState.Off)
            assertTrue(runBlocking { InstallerJournal(application).read().hideInstalledApps })
            showApps()
            compose.waitUntil { model.page.value is ProductPage.Files && systemRow() == null }

            showSettings()
            setSwitch(installedSwitch, ToggleableState.On)
            assertTrue(runBlocking { !InstallerJournal(application).read().hideInstalledApps })
            showApps()
            compose.waitUntil { systemRow() != null }

            showSettings()
            setSwitch(systemSwitch, ToggleableState.Off)
            showApps()
            compose.waitUntil { model.page.value is ProductPage.Files && systemRow() == null }
        } finally {
            showSettings()
            setSwitch(systemSwitch, originalSystem)
            setSwitch(installedSwitch, originalInstalled)
        }
    }

    @Test
    fun systemAppBadgeSitsAtTheRightEdgeOnNarrowScreens() {
        for (name in listOf("Android", "Android System Management and Device Services")) {
            val file = ProductFile(
                "system", name, "", 100L, 1L,
                installed = true, installedOnly = true, systemApp = true,
            )
            display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready), Modifier.width(320.dp))
            val title = compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val badge = compose.onNodeWithText("System", useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val row = compose.onNode(hasText(name) and hasText("System")).fetchSemanticsNode().boundsInRoot
            assertTrue(badge.left > title.right)
            assertEquals(row.center.y, badge.center.y, 1f)
            assertTrue(row.right - badge.right in 0f..with(compose.density) { 8.dp.toPx() })
            compose.onNodeWithText("Uninstall").assertDoesNotExist()
        }
    }

    @Test
    fun alternateFilesShowVersionBadgesAndInstallActions() {
        val installed = ProductFile("current", "Reader.apk", "APK", 100L, 1L,
            installed = true, versionCode = 2L, installedVersionCode = 2L)
        val older = installed.copy(id = "older", name = "Reader 1.apk", installed = false, versionCode = 1L)
        val newer = older.copy(id = "newer", name = "Reader 3.apk", versionCode = 3L)
        val same = older.copy(id = "copy", name = "Reader copy.apk", versionCode = 2L)
        display(ProductPage.Files(listOf(installed, older, newer, same), deviceAccess = DeviceAccess.Ready))
        compose.onNode(hasText(older.name) and hasText("Old version")).assertIsDisplayed()
        compose.onNode(hasText(newer.name) and hasText("Newer")).assertIsDisplayed()
        compose.onNodeWithText(same.name).assertIsDisplayed()
        compose.onNodeWithText("Uninstall").assertDoesNotExist()
        compose.onAllNodesWithText("Install").assertCountEquals(3)
    }

    @Test
    fun systemArchiveShowsInstalledBadgeInsteadOfSystemBadge() {
        val archive = ProductFile("system", "System Component.apk", "APK", 100L, 1L,
            systemApp = true, versionCode = 2, installedVersionCode = 2)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductFileRow(archive, {}, showDate = true, actionLabelWidth = 92.dp, archivesTab = true) }
            }
        }
        compose.onNode(hasText(archive.name) and hasText("Installed")).assertIsDisplayed()
        compose.onNodeWithText("System").assertDoesNotExist()
    }

    @Test
    fun installedBadgeMarksMatchingArchivesAtTheRightEdge() {
        val page = ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks)
        val badge = compose.onNodeWithText("Installed", useUnmergedTree = true)
        for (format in listOf("APK", "XAPK", "APKM")) {
            val name = "Pocket Notes International Edition for Android Devices.${format.lowercase()}"
            val archive = ProductFile(
                "match", name, format, 100L, 1L,
                installed = format == "APK", versionCode = 2, installedVersionCode = 2,
            )
            display(page.copy(files = listOf(archive)), Modifier.width(320.dp))
            val title = compose.onNodeWithText(name, useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val row = compose.onNode(hasText(name) and hasText("Installed")).fetchSemanticsNode().boundsInRoot
            val label = badge.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(title.right < label.left)
            assertEquals(row.center.y, label.center.y, 1f)
            assertTrue(row.right - label.right in 0f..with(compose.density) { 8.dp.toPx() })
        }

        val archive = ProductFile("file", "Notes.xapk", "XAPK", 100L, 1L, versionCode = 2)
        display(page.copy(files = listOf(archive)))
        badge.assertDoesNotExist()
        val mismatchedApk = archive.copy(name = "Notes.apk", format = "APK", installedVersionCode = 2,
            installedArchiveCertificateMatches = false)
        display(page.copy(files = listOf(mismatchedApk)))
        badge.assertDoesNotExist()
        display(page.copy(files = listOf(mismatchedApk.copy(installedArchiveCertificateMatches = true))))
        badge.assertIsDisplayed()
        display(page.copy(files = listOf(archive.copy(installedVersionCode = 3))))
        badge.assertDoesNotExist()
        compose.onNodeWithText("Old version").assertIsDisplayed()
        display(page.copy(files = listOf(archive.copy(installedVersionCode = 1))))
        badge.assertDoesNotExist()
        compose.onNodeWithText("Newer").assertIsDisplayed()
        display(page.copy(files = listOf(archive.copy(installed = true, installedVersionCode = 2)), tab = ProductTab.Files))
        badge.assertDoesNotExist()
    }

    @Test
    fun xapkRowShowsTheInstalledAppIconWhenVersionsMatch() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val appIconColor = Color.Magenta.toArgb()
        val appIcon = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(appIconColor) }.asImageBitmap()
        var archive by mutableStateOf(ProductFile(
            "bundle", "Pocket Notes.xapk", "XAPK", 100L, 1L,
            versionCode = 2, installedVersionCode = 1, installedIcon = appIcon,
        ))
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(
                        ProductPage.Files(listOf(archive), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks),
                        onAction = {}, modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val row = compose.onNodeWithText(archive.name)
        fun iconCenterColor(): Int {
            val pixels = row.assertIsDisplayed().captureOnDevice().toPixelMap()
            val centerX = with(compose.density) { 21.dp.roundToPx() }
            return pixels[centerX, pixels.height / 2].toArgb()
        }

        assertFalse(iconCenterColor() == appIconColor)
        compose.runOnIdle { archive = archive.copy(installed = true, installedVersionCode = 2) }
        assertEquals(appIconColor, iconCenterColor())
        compose.runOnIdle { archive = archive.copy(installed = false, installedVersionCode = null, installedIcon = null) }
        assertFalse(iconCenterColor() == appIconColor)
    }

    @Test
    fun oldVersionBadgeStaysAtTheRightEdgeOfApkRows() {
        val archive = ProductFile(
            "older", "pocket-notes.apk", "APK", 100L, 1L,
            versionCode = 1, installedVersionCode = 2,
        )
        val page = ProductPage.Files(listOf(archive), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks)
        val badge = compose.onNodeWithText("Old version", useUnmergedTree = true)
        for (name in listOf(archive.name, "Pocket Notes International Edition for Android Devices.apk")) {
            display(page.copy(files = listOf(archive.copy(name = name))), Modifier.width(320.dp))
            val title = compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val row = compose.onNode(hasText(name) and hasText("Old version")).fetchSemanticsNode().boundsInRoot
            val label = badge.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(title.right < label.left)
            assertEquals(row.center.y, label.center.y, 1f)
            assertTrue(row.right - label.right in 0f..with(compose.density) { 8.dp.toPx() })
        }

        display(page.copy(files = listOf(archive.copy(versionCode = 2))), Modifier.width(320.dp))
        badge.assertDoesNotExist()

        val filename = "Pocket Notes International Edition for Android Devices.apk"
        val plainFile = archive.copy(name = filename, installedVersionCode = null)
        val title = compose.onNodeWithText(filename, useUnmergedTree = true)
        display(page.copy(files = listOf(plainFile), tab = ProductTab.Files), Modifier.width(320.dp))
        compose.onNodeWithText("Install").assertIsDisplayed()
        val originalBounds = title.fetchSemanticsNode().boundsInRoot

        display(page.copy(files = listOf(plainFile)), Modifier.width(320.dp))
        compose.onNodeWithText("Install").assertDoesNotExist()
        assertEquals(originalBounds.right, title.fetchSemanticsNode().boundsInRoot.right, 1f)

        display(page.copy(files = listOf(archive.copy(name = filename))), Modifier.width(320.dp))
        badge.assertIsDisplayed()
        // Three rounded widths meet here, so allow the same one pixel as the comparisons above.
        val usedForBadge = originalBounds.right - title.fetchSemanticsNode().boundsInRoot.right
        assertTrue("The badge took $usedForBadge px from the title", usedForBadge in 0f..with(compose.density) { 4.dp.toPx() } + 1f)
    }

    @Test
    fun oldVersionBadgeFitsOnOneLineWhenItsReservedSpaceIsNarrow() {
        val name = "Pocket Notes International Edition for Android Devices.apk"
        val archive = ProductFile("older", name, "APK", 100L, 1L, versionCode = 1, installedVersionCode = 2)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    Box(Modifier.width(280.dp)) {
                        ProductFileRow(archive, {}, showDate = true, actionLabelWidth = 32.dp, archivesTab = true)
                    }
                }
            }
        }
        val badge = compose.onNodeWithText("Old version", useUnmergedTree = true).assertIsDisplayed()
        val title = compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        badge.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertEquals("Old version".length, layout.getLineEnd(0, visibleEnd = true))
        assertTrue("Badge layout ${layout.size} for ${layout.layoutInput.constraints} should fit",
            !layout.isLineEllipsized(0))
        assertTrue(title.fetchSemanticsNode().boundsInRoot.right < badge.fetchSemanticsNode().boundsInRoot.left)
    }

    @Test
    fun appsHeaderOpensFiltersSeparatelyFromSearch() {
        display(ProductPage.Files(listOf(app, bundle).map { ProductFile(it.id, it.name, it.format, it.sizeBytes, 1L) },
            deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks,
        ))
        val searchButton = compose.onNodeWithContentDescription("Search files").assertIsDisplayed()
        val filterButton = compose.onNodeWithContentDescription("Filter and sort files, All files, Most recent").assertIsDisplayed()
        val refreshButton = compose.onNodeWithContentDescription("Refresh device files").assertIsDisplayed()
        val searchCenter = searchButton.fetchSemanticsNode().boundsInRoot.center
        val filterCenter = filterButton.fetchSemanticsNode().boundsInRoot.center
        val refreshCenter = refreshButton.fetchSemanticsNode().boundsInRoot.center
        assertTrue(searchCenter.x < refreshCenter.x && refreshCenter.x < filterCenter.x)
        assertEquals(searchCenter.y, filterCenter.y, 1f)
        assertEquals(refreshCenter.y, filterCenter.y, 1f)

        val searchField = compose.onNodeWithContentDescription("Search by name or format")
        searchField.assertDoesNotExist()
        filterButton.performClick()
        searchField.assertDoesNotExist()
        compose.onNodeWithText("XAPK").assertDoesNotExist()
        val type = compose.onNodeWithText("File type").assertIsDisplayed()
        val sort = compose.onNodeWithText("Sort").assertIsDisplayed()
        assertTrue(type.fetchSemanticsNode().boundsInRoot.top < sort.fetchSemanticsNode().boundsInRoot.top)
        type.performClick()
        compose.onNodeWithText("All files").assertIsSelected()
        compose.onNodeWithText("XAPK").performClick()
        compose.onNodeWithText("Notes.xapk").assertIsDisplayed()
        compose.onNodeWithText("Notes.apk").assertDoesNotExist()
        compose.onNodeWithText("1 matching file").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filter and sort files, XAPK, Most recent").performClick()
        type.performClick()
        compose.onNodeWithText("XAPK").assertIsSelected()
        compose.onNodeWithText("All files").performClick()
        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
        filterButton.performClick()
        sort.performClick()
        compose.onNodeWithText("Most recent").assertIsSelected()
        compose.onNodeWithText("Largest first").performClick()
        val first = compose.onNodeWithText("Notes.xapk").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("Notes.apk").fetchSemanticsNode().boundsInRoot
        assertTrue(first.top < second.top)
        val sortedFilterButton = compose.onNodeWithContentDescription("Filter and sort files, All files, Largest first")
        searchField.assertDoesNotExist()
        compose.onNodeWithText("All files").assertDoesNotExist()

        searchButton.performClick()
        searchField.assertIsDisplayed().assertIsFocused()
        assertEquals(searchCenter.y, searchField.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        sortedFilterButton.assertDoesNotExist()
        refreshButton.assertDoesNotExist()
        searchField.performTextReplacement("Notes.apk")
        compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close search").performClick()
        searchField.assertDoesNotExist()
        assertEquals(filterCenter, sortedFilterButton.fetchSemanticsNode().boundsInRoot.center)
        compose.onNodeWithText("Notes.xapk").assertIsDisplayed()
    }

    @Test
    fun openingSearchInOneLibraryTabClosesTheOtherWithoutLeakingItsQuery() {
        val apks = listOf(
            ProductFile("apk-a", "Notes.apk", "APK", 100, 1L),
            ProductFile("apk-b", "Maps.apk", "APK", 200, 2L),
        )
        val apps = listOf(
            ProductFile("app-a", "Clock", "APK", 100, 1L, installed = true, installedOnly = true),
            ProductFile("app-b", "Reader", "APK", 200, 2L, installed = true, installedOnly = true),
        )
        var page by mutableStateOf(ProductPage.Files(apks, deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(page, { action ->
                        if (action is ProductAction.SelectTab) {
                            page = page.copy(tab = action.tab, files = if (action.tab == ProductTab.Apks) apks else apps)
                        }
                    })
                }
            }
        }
        val apkSearch = compose.onNodeWithContentDescription("Search by name or format")
        val appSearch = compose.onNodeWithContentDescription("Search by name")
        val openSearch = compose.onNodeWithContentDescription("Search files")
        openSearch.performClick()
        apkSearch.assertIsDisplayed()
        compose.onNodeWithText("Apps").performClick()
        compose.onNodeWithText("APKs").performClick()
        apkSearch.assertDoesNotExist()

        compose.onNodeWithText("Apps").performClick()
        openSearch.performClick()
        appSearch.performTextReplacement("   ")
        compose.onNodeWithText("APKs").performClick()
        compose.onNodeWithText("Apps").performClick()
        appSearch.assertDoesNotExist()

        compose.onNodeWithText("APKs").performClick()
        openSearch.performClick()
        apkSearch.performTextReplacement("Notes")
        compose.onNodeWithText("Maps.apk").assertDoesNotExist()

        compose.onNodeWithText("Apps").performClick()
        appSearch.assertDoesNotExist()
        compose.onNode(hasText("Clock") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Reader") and hasClickAction()).assertIsDisplayed()
        // Switching tabs without opening another search preserves the previous search.
        compose.onNodeWithText("APKs").performClick()
        apkSearch.assertIsDisplayed().assertTextContains("Notes")
        compose.onNodeWithText("Maps.apk").assertDoesNotExist()

        compose.onNodeWithText("Apps").performClick()
        openSearch.performClick()
        appSearch.assertIsDisplayed()
        appSearch.performTextReplacement("Clock")
        compose.onNodeWithText("Reader").assertDoesNotExist()
        compose.onNodeWithContentDescription("Sort apps, Most recent").assertDoesNotExist()
        appSearch.assertIsDisplayed().assertTextContains("Clock")
        compose.onNodeWithText("Reader").assertDoesNotExist()

        compose.onNodeWithText("APKs").performClick()
        apkSearch.assertDoesNotExist()
        compose.onNode(hasText("Notes.apk") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Maps.apk") and hasClickAction()).assertIsDisplayed()
        openSearch.performClick()
        apkSearch.assertIsDisplayed()
        apkSearch.performTextReplacement("Maps")
        compose.onNodeWithText("Notes.apk").assertDoesNotExist()

        compose.onNodeWithText("Apps").performClick()
        appSearch.assertDoesNotExist()
        compose.onNode(hasText("Clock") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Reader") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun appsFilterStaysAppliedWhenTheSelectedFormatDisappears() {
        val apk = ProductFile("apk", "Notes.apk", "APK", 100, 1L)
        val apkm = ProductFile("apkm", "Reader.apkm", "APKM", 200, 1L)
        val xapk = ProductFile("xapk", "Maps.xapk", "XAPK", 300, 1L)
        val apks = ProductFile("apks", "Weather.apks", "APKS", 400, 1L)
        val apkPlus = ProductFile("apk+", "Camera.apk+", "APK+", 500, 1L)
        val installed = ProductFile("installed", "Clock", "", null, 1L, installed = true, installedOnly = true)
        var page by mutableStateOf(ProductPage.Files(listOf(apk, apkm, xapk, installed),
            deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(page, { action ->
                        if (action is ProductAction.SetFileTypeFilter) page = page.copy(typeFilter = action.filter)
                    })
                }
            }
        }

        val allFormats = "Filter and sort files, All files, Most recent"
        compose.onNodeWithContentDescription(allFormats).performClick()
        compose.onNodeWithText("File type").performClick()
        listOf("All files", "APK", "XAPK", "APKM").forEach { compose.onNodeWithText(it).assertExists() }
        listOf("APK+", "APKS").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("APKM").performClick()
        compose.onNodeWithText("Reader.apkm").assertIsDisplayed()
        compose.onNodeWithText("Notes.apk").assertDoesNotExist()
        compose.onNodeWithText("Clock").assertDoesNotExist()

        compose.runOnIdle { page = page.copy(files = listOf(apk, apks, apkPlus, installed)) }
        assertNoMatchesCenteredInApps()
        fun openTypes(selected: String) {
            compose.onNodeWithContentDescription("Filter and sort files, $selected, Most recent").performClick()
            compose.onNodeWithText("File type").performClick()
        }
        openTypes("APKM")
        compose.onNodeWithText("All files").assertIsNotSelected()
        listOf("XAPK", "APKM").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.runOnIdle { page = page.copy(files = page.files + apkm) }
        compose.onNodeWithText("APKM").assertIsSelected()
        compose.onNodeWithText("Reader.apkm").assertIsDisplayed()
        compose.onNodeWithText("All files").performClick()
        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
        openTypes("All files")
        compose.onNodeWithText("APKS").performClick()
        compose.onNodeWithText("Weather.apks").assertIsDisplayed()
        openTypes("APKS")
        compose.onNodeWithText("APK+").performClick()
        compose.onNodeWithText("Camera.apk+").assertIsDisplayed()
        compose.onNodeWithText("Weather.apks").assertDoesNotExist()

        compose.runOnIdle { page = page.copy(files = emptyList()) }
        assertNoMatchesCenteredInApps()
        openTypes("APK+")
        compose.onNodeWithText("All files").performClick()
    }

    @Test
    fun returningFromAppDetailsPreservesAppsSearchAndReturnsToTheTop() {
        val results = (1..32).map { ProductFile("notes-$it", "Notes $it.apk", "APK", 100L, 1L) }
        val notes = results[14]
        val weather = ProductFile("weather", "Weather.apk", "APK", 200L, 2L)
        val files = ProductPage.Files(listOf(weather) + results, deviceAccess = DeviceAccess.Ready)
        val details = ProductPage.Review(ProductReview("Notes", notes.name, "com.example.notes", "APK", notes.sizeBytes))
        var page by mutableStateOf<ProductPage>(files)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(page, onAction = { action ->
                        when (action) {
                            ProductAction.OpenFile(notes.id) -> page = details
                            ProductAction.Back -> page = files
                            else -> Unit
                        }
                    })
                }
            }
        }

        val search = compose.onNodeWithContentDescription("Search by name")
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithContentDescription("Search files").performClick()
        search.performTextReplacement("Notes")
        compose.onNodeWithText(weather.name).assertDoesNotExist()
        list.performScrollToIndex(14)
        assertTrue(scrollPosition() > 0f)
        compose.onNodeWithText(notes.name).performClick()
        compose.onNodeWithText("App details").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()

        search.assertIsDisplayed().assertTextContains("Notes").assertIsNotFocused()
        compose.onNodeWithContentDescription("Close search").assertIsDisplayed()
        assertEquals(0f, scrollPosition(), 0f)
        compose.onNodeWithText(results.first().name).assertIsDisplayed()
        search.performTextReplacement("Weather")
        compose.onNodeWithText(weather.name).assertIsDisplayed()
        compose.onNodeWithText(notes.name).assertDoesNotExist()
    }

    @Test
    fun openingAndEditingAppsSearchReturnToTheFirstResult() {
        val files = (1..48).map { index ->
            val format = if (index % 2 == 1) "APK" else "XAPK"
            ProductFile("search-$index", "Package $index.${format.lowercase()}", format, 100L, 1L)
        }
        display(ProductPage.Files(files, deviceAccess = DeviceAccess.Ready))
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val first = compose.onNodeWithText(files.first().name)
        val search = compose.onNodeWithContentDescription("Search by name")
        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

        list.performScrollToIndex(30)
        assertTrue(scrollPosition() > 0f)
        compose.onNodeWithContentDescription("Search files").performClick()
        search.assertIsFocused()
        assertEquals(0f, scrollPosition(), 0f)
        first.assertIsDisplayed()

        search.performTextReplacement("Package")
        list.performScrollToIndex(31)
        assertTrue(scrollPosition() > 0f)
        compose.onNodeWithText(files[31].name).assertIsDisplayed()
        search.performTextReplacement("APK")
        assertEquals(0f, scrollPosition(), 0f)
        compose.onNodeWithText("24 matching files").assertDoesNotExist()
        first.assertIsDisplayed()

        search.performTextReplacement("missing package")
        assertNoMatchesCenteredInApps()
    }

    @Test
    fun appsSearchReplacesTheToolbarWithoutPushingTheFirstRowDown() {
        val file = ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L)
        display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready))
        val row = compose.onNodeWithText(file.name)
        val originalTop = row.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithContentDescription("Search files").performClick()
        val search = compose.onNodeWithContentDescription("Search by name").assertIsDisplayed().assertIsFocused()
        val compactHeight = with(compose.density) { 50.dp.toPx() }
        val fieldBounds = search.fetchSemanticsNode().boundsInRoot
        assertEquals(compactHeight, fieldBounds.height, 1f)
        val closeSearch = compose.onNodeWithContentDescription("Close search").assertIsDisplayed()
        val arrowBounds = closeSearch.fetchSemanticsNode().boundsInRoot
        assertTrue(arrowBounds.left >= fieldBounds.left && arrowBounds.right < fieldBounds.center.x)
        assertEquals(fieldBounds.center.y, arrowBounds.center.y, 1f)
        compose.onNodeWithContentDescription("Refresh device files").assertDoesNotExist()
        compose.onNodeWithContentDescription("Sort apps, Most recent").assertDoesNotExist()
        assertEquals(originalTop, row.fetchSemanticsNode().boundsInRoot.top, 1f)
        closeSearch.performClick()
        compose.onNodeWithContentDescription("Refresh device files").assertIsDisplayed()
    }

    @Test
    fun apksHeaderMarksTheOpenControlsAsSelected() {
        val files = listOf(ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L))
        display(ProductPage.Files(files, deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks))
        val search = compose.onNodeWithContentDescription("Search files")
        val closeSearch = compose.onNodeWithContentDescription("Close search")
        val filter = compose.onNodeWithContentDescription("Filter and sort files, All files, Most recent")

        filter.performClick().assertIsSelected()
        search.assertIsNotSelected()
        compose.onNodeWithText("File type").performClick()
        compose.onNodeWithText("All files").performClick()
        filter.assertIsNotSelected()
        search.performClick()
        closeSearch.assertIsDisplayed().performClick()
        search.assertIsNotSelected()
    }

    @Test
    fun apksSetupKeepsFilesHiddenUntilBothPermissionsAndShowApks() {
        val file = ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L)
        val page = ProductPage.Files(
            listOf(file), deviceAccess = DeviceAccess.NeedsPermission, installAccessGranted = false,
            permissionSetupComplete = false, tab = ProductTab.Apks,
        )
        val screen = Modifier.width(320.dp)
        fun descriptionHeight(id: Int) =
            compose.onNodeWithText(compose.activity.getString(id)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.height
        fun assertEqualDescriptionSpace() {
            assertEquals(descriptionHeight(R.string.device_access_explanation),
                descriptionHeight(R.string.install_access_explanation), 1f)
            for (id in listOf(R.string.device_access_explanation, R.string.install_access_explanation)) {
                val result = mutableListOf<TextLayoutResult>()
                compose.onNodeWithText(compose.activity.getString(id))
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
                val layout = result.single()
                assertEquals("Permission description must stay on one line", 1, layout.lineCount)
                assertFalse("Permission description must not be clipped", layout.hasVisualOverflow)
            }
        }
        display(page, screen)
        compose.onNodeWithText("Files access").assertIsDisplayed()
        compose.onNodeWithText("Unknown sources").assertIsDisplayed()
        compose.onNodeWithText("Allow installations").assertIsDisplayed()
        assertEqualDescriptionSpace()
        compose.onNodeWithText(app.name).assertDoesNotExist()
        compose.onNodeWithText("0 of 2 complete").assertExists()
        compose.onNodeWithText("Show APKs").assertIsNotEnabled()
        compose.onNodeWithText("Allow file access").performClick()
        display(page.copy(deviceAccess = DeviceAccess.Loading), screen)
        compose.onNodeWithContentDescription("Refreshing files").assertDoesNotExist()
        compose.onNodeWithContentDescription("Granted").assertIsDisplayed()
        compose.onNodeWithText("Allowed").assertIsDisplayed().assertIsNotEnabled()
        assertEqualDescriptionSpace()
        compose.onNodeWithText("Allow installations").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.RequestDeviceAccess, ProductAction.RequestInstallAccess), actions) }
        compose.onNodeWithText("1 of 2 complete").assertExists()
        compose.onNodeWithText("Show APKs").assertIsNotEnabled()
        compose.onNodeWithText(app.name).assertDoesNotExist()
        val granted = page.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true)
        display(granted, screen)
        assertEqualDescriptionSpace()
        val allowedButtons = compose.onAllNodesWithText("Allowed").assertCountEquals(2)
        allowedButtons[0].assertIsNotEnabled()
        allowedButtons[1].assertIsNotEnabled()
        compose.onNodeWithText("2 of 2 complete").assertExists()
        compose.onNodeWithText(app.name).assertDoesNotExist()
        compose.onNodeWithText("Show APKs").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(ProductAction.ShowAppsAfterPermissions, actions.last()) }
        display(granted.copy(permissionSetupComplete = true))
        compose.onNodeWithText(app.name).assertIsDisplayed()
        compose.onNodeWithText("Permissions").assertDoesNotExist()
    }

    @Test
    fun apksWithoutDeviceScanningOffersOnlyInstallAccess() {
        display(ProductPage.Files(emptyList(), installAccessGranted = false, tab = ProductTab.Apks))
        compose.onNodeWithText("Allow file access").assertDoesNotExist()
        compose.onNodeWithText("Allow installations").assertIsDisplayed()
    }

    @Test
    fun directoryRowsShowSizeDateAndTimeBelowTheFilename() {
        val date = 1_700_000_000_000L
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        display(ProductPage.Picker(PickerFolderState("Downloads", listOf(app.copy(dateMillis = date), bundle.copy(dateMillis = yesterday)))))
        val context = compose.activity
        val day = DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0]).format(Date(date))
        val timeFormat = android.text.format.DateFormat.getTimeFormat(context)
        val files = listOf(Triple(app, date, day), Triple(bundle, yesterday, context.getString(R.string.home_download_yesterday)))
        for ((file, time, dayLabel) in files) {
            val formattedDate = context.getString(R.string.library_file_timestamp, dayLabel, timeFormat.format(Date(time)))
            val subtitle = context.getString(R.string.product_file_meta, Formatter.formatFileSize(context, checkNotNull(file.sizeBytes)), formattedDate)
            compose.onNode(hasText(file.name) and hasText(subtitle)).assertIsDisplayed()
        }
        compose.onNodeWithText("APK ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Added", substring = true).assertDoesNotExist()
    }

    @Test
    fun appsKeepNewestInstallFirstEvenWhenAnOlderFileWasJustDiscovered() {
        val older = ProductFile("older", "Older app", "", 100L, 1L, addedAtMillis = 1L,
            newSinceRefresh = true, installed = true, installedOnly = true)
        val newer = older.copy(id = "newer", name = "Newer app", addedAtMillis = 2L, newSinceRefresh = false)
        display(ProductPage.Files(listOf(older, newer)))
        val newerTop = compose.onNodeWithText(newer.name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val olderTop = compose.onNodeWithText(older.name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertTrue(newerTop < olderTop)
    }

    @Test
    fun installedAppsCanSortByNameSizeAndDate() {
        val alpha = ProductFile("alpha", "Alpha", "", 200L, 1L, addedAtMillis = 2L,
            installed = true, installedOnly = true)
        val beta = alpha.copy(id = "beta", name = "Beta", sizeBytes = 300L, addedAtMillis = 1L)
        val zulu = alpha.copy(id = "zulu", name = "Zulu", sizeBytes = 100L, addedAtMillis = 3L)
        display(ProductPage.Files(listOf(alpha, beta, zulu), tab = ProductTab.Files))

        fun assertOrder(vararg names: String) {
            val positions = names.map { compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top }
            assertTrue(positions.zipWithNext().all { (first, next) -> first < next })
        }

        assertOrder("Zulu", "Alpha", "Beta")
        val refresh = compose.onNodeWithContentDescription("Refresh device files").fetchSemanticsNode().boundsInRoot
        val sort = compose.onNodeWithContentDescription("Sort apps, Most recent").assertIsDisplayed()
        assertTrue(refresh.center.x < sort.fetchSemanticsNode().boundsInRoot.center.x)
        sort.performClick()
        compose.onNodeWithText("Most recent").assertIsSelected()
        compose.onNodeWithText("File type").assertDoesNotExist()
        compose.onNodeWithText("Name").performClick()
        assertOrder("Alpha", "Beta", "Zulu")
        compose.onNodeWithContentDescription("Sort apps, Name").assertIsSelected().performClick()
        compose.onNodeWithText("Name").assertIsSelected()
        compose.onNodeWithText("Largest first").performClick()
        assertOrder("Beta", "Alpha", "Zulu")
        compose.onNodeWithContentDescription("Sort apps, Largest first").performClick()
        compose.onNodeWithText("Most recent").performClick()
        assertOrder("Zulu", "Alpha", "Beta")
    }

    @Test
    fun appsAndApksShowTheSameDateTimeAndSizeAsRecentDownloads() {
        val added = System.currentTimeMillis()
        val modified = 1_710_000_000_000L
        val files = listOf(
            ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L,
                addedAtMillis = added, modifiedAtMillis = modified),
            ProductFile(bundle.id, bundle.name, bundle.format, bundle.sizeBytes, 1L,
                modifiedAtMillis = modified),
        )

        val context = compose.activity
        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
        val timeFormat = android.text.format.DateFormat.getTimeFormat(context)
        fun metadata(bytes: Long, day: String, date: Long) = context.getString(
            R.string.product_file_meta,
            context.getString(R.string.library_file_timestamp, day, timeFormat.format(Date(date))),
            Formatter.formatFileSize(context, bytes),
        )
        fun textColor(text: String): Color {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.color
        }
        val addedMetadata = metadata(100, context.getString(R.string.home_download_today), added)
        val modifiedMetadata = metadata(200, dateFormat.format(Date(modified)), modified)
        display(ProductPage.Home(recent = files))
        for (subtitle in listOf(addedMetadata, modifiedMetadata)) {
            compose.onNodeWithText(subtitle, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }

        display(ProductPage.Review(ProductReview("Notes", app.name, "com.example.notes", app.format, 100)))
        val detailColor = textColor(Formatter.formatFileSize(context, 100))
        for (tab in listOf(ProductTab.Files, ProductTab.Apks)) {
            display(ProductPage.Files(files, tab = tab))
            assertEquals(detailColor, textColor(addedMetadata))
            assertEquals(detailColor, textColor(modifiedMetadata))
        }
    }

    @Test
    fun appsShortenLongUninstalledApkAndXapkFilenamesInTheMiddle() {
        val longApk = "com.example.notes.production.release.arm64-v8a.version-2026.12.02.apk"
        val longXapk = "com.example.timer.international.release.universal.version-2026.12.02.xapk"
        display(ProductPage.Files(listOf(
            ProductFile("apk", longApk, "APK", 100, 1L),
            ProductFile("xapk", longXapk, "XAPK", 200, 1L),
        )), Modifier.width(320.dp))

        for (filename in listOf(longApk, longXapk)) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(filename).assertIsDisplayed()
            compose.onNode(hasText(filename) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true,
            ).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertEquals(TextOverflow.MiddleEllipsis, layout.layoutInput.overflow)
            assertTrue(layout.isLineEllipsized(0) ||
                (android.os.Build.VERSION.SDK_INT < 35 && layout.multiParagraph.intrinsics.maxIntrinsicWidth > layout.size.width))
        }
    }

    @Test
    fun firstLibraryRowHasNoExtraTopGapInEitherTab() {
        val archive = ProductFile("apk", "First.apk", "APK", 100L, 1L)
        val installed = ProductFile("app", "First app", "", 100L, 1L, installed = true, installedOnly = true)
        for ((tab, file) in listOf(ProductTab.Apks to archive, ProductTab.Files to installed)) {
            display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready, tab = tab), Modifier.width(320.dp))
            val row = compose.onNodeWithText(file.name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .fetchSemanticsNode().boundsInRoot
            assertEquals("Extra space above the first row in $tab", list.top, row.top, 1f)
        }
    }

    @Test
    fun apkRowsOpenDetailsWithoutAnInstallButton() {
        display(ProductPage.Files(listOf(
            ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L, installed = true, installedAppLabel = "Installed app"),
        ), tab = ProductTab.Apks), Modifier.width(320.dp))

        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().boundsInRoot
        val maximumEdgeInset = with(compose.density) { 14.dp.toPx() }
        val row = compose.onNodeWithText(app.name).assertIsDisplayed()
        val bounds = row.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Installed app").assertDoesNotExist()
        compose.onNodeWithText("Install").assertDoesNotExist()
        assertTrue(bounds.left - list.left <= maximumEdgeInset)
        assertTrue(list.right - bounds.right <= maximumEdgeInset)
        row.performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFile(app.id)), actions) }
    }

    @Test
    fun installedRowsHaveFullWidthDividersAndOpenDetailsWithoutUninstallActions() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val files = listOf(
            ProductFile(app.id, app.name, app.format, app.sizeBytes, 2L, installed = true),
            ProductFile(bundle.id, "Installed app", "", bundle.sizeBytes, 1L, installed = true, installedOnly = true),
        )
        var dividerColor = Color.Unspecified
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    val color = MaterialTheme.colorScheme.outlineVariant
                    SideEffect { dividerColor = color }
                    ProductScreen(ProductPage.Files(files), { actions.add(it) }, Modifier.width(320.dp))
                }
            }
        }
        compose.onNodeWithText("Uninstall").assertDoesNotExist()
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().boundsInRoot
        val dividerEnd = list.right - with(compose.density) { 12.dp.toPx() }
        val pixels = compose.onRoot().captureOnDevice().toPixelMap()
        val lineColor = dividerColor.toArgb()
        for (file in files) {
            val nameStart = compose.onNodeWithText(file.name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
            val rowBottom = compose.onNodeWithText(file.name).fetchSemanticsNode().boundsInRoot.bottom.roundToInt()
            val dividerPixels = (rowBottom..rowBottom + 4).map { y ->
                (0 until pixels.width).filter { x -> pixels[x, y].toArgb() == lineColor }
            }.maxBy { it.size }
            assertTrue("The divider should be visible below ${file.name}", dividerPixels.isNotEmpty())
            assertEquals("Divider start for ${file.name}", nameStart, dividerPixels.first().toFloat(), 2f)
            assertEquals("Divider end for ${file.name}", dividerEnd, dividerPixels.last() + 1f, 2f)
        }
        compose.onNodeWithText(files.last().name).performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFile(files.last().id)), actions) }
    }

    @Test
    @Suppress("DEPRECATION")
    fun manualRefreshReturnsToTopAndMarksOnlyItsNewFiles() {
        val application = compose.activity.applicationContext as Application
        assumeTrue("The refresh test requires shared file access", DevicePackageFiles.hasAccess(application))
        assumeTrue("The refresh test requires install access", application.hasInstallAccessForTest())
        val journal = InstallerJournal(application)
        val saved = runBlocking { journal.read() }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, "PureAppsRefresh-${UUID.randomUUID()}")
        check(folder.mkdir())
        val oldNames = (1..20).map { "Existing refresh test $it.apk" }
        val newName = "New refresh test.xapk"
        val oldDate = 1_700_000_000_000L
        var scanModel: ProductViewModel? = null
        try {
            runBlocking { journal.edit { it.copy(appsPermissionSetupComplete = true, appsFormatFilter = null) } }
            oldNames.forEachIndexed { index, name ->
                File(folder, name).apply { writeText("Synthetic APK"); setLastModified(oldDate - 1_000L * index) }
            }
            compose.runOnUiThread {
                val model = ProductViewModel(application, SavedStateHandle())
                scanModel = model
                compose.activity.setContent {
                    val page by model.page.collectAsState()
                    LaunchedEffect(Unit) {
                        model.onForeground()
                        model.action(ProductAction.SelectTab(ProductTab.Apks))
                    }
                    PureAppsTheme { ProductScreen(page, model::action) }
                }
            }
            val model = checkNotNull(scanModel)
            fun waitForFiles(names: List<String>, access: DeviceAccess = DeviceAccess.Ready) {
                compose.waitUntil(timeoutMillis = 15_000) {
                    val page = model.page.value as? ProductPage.Files
                    page?.deviceAccess == access && page.manualRefreshInProgress == (access == DeviceAccess.Loading) &&
                        page.files.map { it.name }.containsAll(names)
                }
            }
            val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            val refresh = compose.onNodeWithContentDescription("Refresh device files")
            val newBadge = compose.onNode(hasText(newName) and hasText("New"))
            waitForFiles(oldNames)
            list.performScrollToNode(hasText(oldNames.last()))
            compose.onNodeWithText(oldNames.last()).assertIsDisplayed()
            File(folder, newName).apply { writeText("Synthetic XAPK"); setLastModified(oldDate - 60_000L) }

            refresh.performClick()
            waitForFiles(oldNames + newName)
            newBadge.assertIsDisplayed()
            compose.onAllNodesWithText("New").assertCountEquals(1)
            assertEquals(0f, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)

            refresh.performClick()
            waitForFiles(oldNames + newName, DeviceAccess.Loading)
            waitForFiles(oldNames + newName)
            newBadge.assertDoesNotExist()
        } finally {
            scanModel?.let { model -> compose.runOnUiThread { model.viewModelScope.cancel() } }
            folder.deleteRecursively()
            runBlocking { journal.edit {
                it.copy(appsPermissionSetupComplete = saved.appsPermissionSetupComplete, appsFormatFilter = saved.appsFormatFilter)
            } }
        }
    }

    @Test
    fun appsReloadBlocksPageTapsUntilTheSpinnerClears() {
        val file = ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L)
        var page by mutableStateOf(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready, tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(page, { action ->
                        actions.add(action)
                        if (action == ProductAction.RefreshDeviceFiles) {
                            page = page.copy(deviceAccess = DeviceAccess.Loading, manualRefreshInProgress = true)
                        }
                    })
                }
            }
        }
        val reload = compose.onNodeWithContentDescription("Refresh device files")
        val row = compose.onNodeWithText(file.name)
        val targets = listOf(
            row,
            compose.onNodeWithContentDescription("Search files"),
            compose.onNodeWithContentDescription("Filter and sort files, All files, Most recent"),
            compose.onNodeWithText("History"),
            reload,
        ).map { it.fetchSemanticsNode().boundsInRoot.center }
        val indicator = compose.onNodeWithContentDescription(compose.activity.getString(R.string.device_access_loading))
        reload.performTouchInput { click() }
        indicator.assertIsDisplayed()
        row.assertDoesNotExist()

        for (position in targets) compose.onRoot().performTouchInput { click(position) }
        compose.runOnIdle { assertEquals(listOf(ProductAction.RefreshDeviceFiles), actions) }

        compose.runOnIdle { page = page.copy(deviceAccess = DeviceAccess.Ready, manualRefreshInProgress = false) }
        indicator.assertDoesNotExist()
        compose.onNodeWithContentDescription("Search files").assertIsDisplayed()
        compose.onNodeWithText("All files").assertDoesNotExist()
        row.performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(ProductAction.RefreshDeviceFiles, ProductAction.OpenFile(file.id)), actions) }
    }

    @Test
    fun appsLoadingBlocksScrollingAndNavigationUntilTheSpinnerClears() {
        val files = List(30) { index ->
            ProductFile("loading-$index", "Loading test $index.apk", app.format, app.sizeBytes, 1L)
        }
        val ready = ProductPage.Files(files, deviceAccess = DeviceAccess.Ready)
        var page by mutableStateOf(ready)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(page, actions::add) }
            }
        }
        val history = compose.onNodeWithText("History")
        val target = history.fetchSemanticsNode().boundsInRoot.center
        val loading = compose.onNodeWithContentDescription(compose.activity.getString(R.string.device_access_loading))
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        for (pending in listOf(
            ready.copy(deviceAccess = DeviceAccess.Loading),
            ready.copy(deviceAccess = DeviceAccess.Unavailable, checkingInstalledApps = true),
        )) {
            compose.runOnIdle { page = pending }
            loading.assertIsDisplayed()
            history.assertDoesNotExist()
            list.assertDoesNotExist()
            compose.onRoot().performTouchInput { swipeUp() }
            compose.onRoot().performTouchInput { click(target) }
            compose.runOnIdle { assertTrue(actions.isEmpty()) }
            compose.runOnIdle { page = ready }
            loading.assertDoesNotExist()
            assertEquals(0f, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
        }
        list.performTouchInput { swipeUp() }
        assertTrue(list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
        history.performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(ProductAction.SelectTab(ProductTab.History)), actions) }
    }

    @Test
    fun firstAppsScanShowsProgressAndKeepsTabsAvailable() {
        val file = ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L)
        var page by mutableStateOf(
            ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Loading, initialScanInProgress = true, tab = ProductTab.Apks),
        )
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(page, actions::add) }
            }
        }
        compose.onNodeWithContentDescription("Scanning for package files…").assertIsDisplayed()
        compose.onNodeWithText("Scanning for package files…", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(file.name).assertDoesNotExist()
        compose.onNodeWithContentDescription("Search files").assertIsNotEnabled()
        compose.onNodeWithText("Home").performTouchInput { click() }
        compose.onNodeWithText("History").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.SelectTab(ProductTab.Home), ProductAction.SelectTab(ProductTab.History)), actions)
        }
        compose.runOnIdle { page = page.copy(deviceAccess = DeviceAccess.Ready, initialScanInProgress = false) }
        compose.onNodeWithContentDescription("Scanning for package files…").assertDoesNotExist()
        compose.onNodeWithText(file.name).assertIsDisplayed()
    }

    @Test
    fun appsRefreshIndicatorRotatesWhenSystemAnimationsAreOff() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        compose.mainClock.autoAdvance = false
        var primary = Color.Unspecified
        var page by mutableStateOf(ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.Ready))
        compose.runOnUiThread {
            motionScale.scaleFactor = 0f
            compose.activity.setContent {
                PureAppsTheme {
                    val indicatorColor = MaterialTheme.colorScheme.primary
                    SideEffect { primary = indicatorColor }
                    ProductScreen(page, { action ->
                        if (action == ProductAction.RefreshDeviceFiles) page = page.copy(deviceAccess = DeviceAccess.Loading)
                    })
                }
            }
        }
        val indicator = compose.onNodeWithContentDescription(compose.activity.getString(R.string.device_access_loading))
        compose.mainClock.advanceTimeBy(32)
        indicator.assertDoesNotExist()
        compose.onNodeWithContentDescription("Refresh device files").performClick()

        fun arcAngle(): Double {
            val label = compose.activity.getString(R.string.device_access_loading)
            val pixels = compose.onAllNodesWithContentDescription(label, useUnmergedTree = true)
                .assertCountEquals(2)[1].captureOnDevice().toPixelMap()
            var horizontal = 0.0
            var vertical = 0.0
            for (y in 0 until pixels.height) {
                for (x in 0 until pixels.width) {
                    val color = pixels[x, y]
                    if (abs(color.red - primary.red) < .03f && abs(color.green - primary.green) < .03f &&
                        abs(color.blue - primary.blue) < .03f
                    ) {
                        horizontal += x + .5 - pixels.width / 2.0
                        vertical += y + .5 - pixels.height / 2.0
                    }
                }
            }
            assertTrue("The progress arc should be visible", horizontal != 0.0 || vertical != 0.0)
            return Math.toDegrees(atan2(vertical, horizontal))
        }

        compose.mainClock.advanceTimeBy(32)
        var previousAngle = arcAngle()
        repeat(3) {
            compose.mainClock.advanceTimeBy(176)
            val nextAngle = arcAngle()
            assertEquals(90.0, (nextAngle - previousAngle + 360.0) % 360.0, 15.0)
            previousAngle = nextAngle
        }
        compose.runOnIdle { page = page.copy(deviceAccess = DeviceAccess.Ready) }
        compose.mainClock.advanceTimeBy(32)
        indicator.assertDoesNotExist()
    }

    private fun assertNoMatchesCenteredInApps() {
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().boundsInRoot
        val message = compose.onNodeWithText("No matching files").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(list.center.x, message.center.x, 1f)
        assertEquals(list.center.y, message.center.y, 1f)
    }

    private fun display(page: ProductPage, modifier: Modifier = Modifier) {
        var current by mutableStateOf(page)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(current, { action ->
                        actions.add(action)
                        val files = current as? ProductPage.Files
                        if (files != null && action is ProductAction.SetFileTypeFilter) {
                            current = files.copy(typeFilter = action.filter)
                        }
                    }, modifier = modifier)
                }
            }
        }
    }
}

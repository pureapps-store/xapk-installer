package app.pwhs.universalinstaller

import android.content.res.Configuration
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import org.junit.Assert.assertTrue
import app.pwhs.universalinstaller.presentation.product.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.roundToInt

class ProductTvTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tvMainPagesAskBeforeExiting() {
        val pages = listOf(ProductPage.Home(), ProductPage.Files(emptyList(), tab = ProductTab.Apks),
            ProductPage.Files(emptyList(), tab = ProductTab.Files), ProductPage.History(emptyList()),
            ProductPage.Settings(ProductTheme.Light, "1.3.5"))
        val state = mutableStateOf<ProductPage>(pages.first())
        val actions = mutableListOf<ProductAction>()
        var parentBacks = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        BackHandler { parentBacks++ }
                        ProductScreen(state.value, onAction = { actions.add(it) })
                    }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        for (page in pages) {
            compose.runOnIdle { state.value = page }
            compose.waitForIdle()
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitForIdle()
            assertTrue("Exit confirmation for ${page::class.simpleName}; parent Back calls=$parentBacks",
                compose.onNodeWithText("Exit app?").isDisplayed())
            compose.onNodeWithText("Cancel").assertIsFocused().performClick()
            compose.onNodeWithText("Exit app?").assertDoesNotExist()
            compose.runOnIdle { assertEquals(0, parentBacks) }
        }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Exit app?").assertIsDisplayed()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Exit app?").assertDoesNotExist()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Exit").performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ExitApp), actions) }
        compose.runOnIdle { state.value = ProductPage.Help }
        compose.waitForIdle()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Exit app?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, parentBacks) }
    }

    @Test
    fun tvHomeTextAndDownloadsPermission() {
        val state = mutableStateOf<ProductPage>(ProductPage.Home(storage = HomeStorage(needsDeviceAccess = true)))
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { actions.add(it) })
                    }
                }
            }
        }
        fun layout(label: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }
        for (label in listOf("Install XAPK files", "Storage overview", "Recent downloads")) {
            assertTrue("$label must use a light text color", layout(label).layoutInput.style.color.luminance() > .5f)
        }
        val browse = layout("Browse directory")
        assertEquals(1, browse.lineCount)
        assertTrue("Browse directory must fit without ellipsis (${browse.size}, ${browse.layoutInput.constraints})", !browse.isLineEllipsized(0))
        compose.onNodeWithText("Installer files").assertIsDisplayed().assertHasNoClickAction()
        compose.onAllNodesWithText("Grant access")[0].assertIsDisplayed().assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SelectTab(ProductTab.Apks), actions.last()) }
        compose.onNodeWithText("Allow access to see downloads.").assertIsDisplayed()
        compose.onAllNodesWithText("Grant access")[1].assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SelectTab(ProductTab.Apks), actions.last()) }
        compose.runOnIdle { state.value = ProductPage.Home(storage = HomeStorage(installers = StorageSummary(0, 0))) }
        compose.onNodeWithText("No recent package files").assertIsDisplayed()
    }

    @Test
    fun tvDirectoryPermissionIsCenteredAndHidesTheFileCount() {
        val picker = ProductPage.Picker(PickerFolderState(needsDeviceAccess = true), sharedStorage = true)
        val state = mutableStateOf<ProductPage>(ProductPage.Home())
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            actions.add(action)
                            if (action == ProductAction.BrowseDirectory) state.value = picker
                        })
                    }
                }
            }
        }
        compose.onNodeWithText("Browse directory").performSemanticsAction(SemanticsActions.RequestFocus)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("0 files shown").assertDoesNotExist()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val heading = compose.onNodeWithText("Files access").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithText("Allow Files access").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Choose a file").assertDoesNotExist()
        compose.onNodeWithText("To browse your files, scroll down to Permissions in app settings and allow files access.").assertIsDisplayed()
        val buttonBounds = button.fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, heading.center.x, 3f)
        assertEquals(root.center.x, buttonBounds.center.x, 3f)
        val promptCenter = (heading.top + buttonBounds.bottom) / 2
        assertTrue("Permission prompt should sit near the center", kotlin.math.abs(promptCenter - root.center.y) < root.height * .15f)
        val remote = InstrumentationRegistry.getInstrumentation()
        for (key in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            remote.sendKeyDownUpSync(key)
            button.assertIsFocused()
        }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        compose.onNodeWithContentDescription("Back").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        button.assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        button.assertIsFocused()
        button.performClick()
        compose.runOnIdle { assertEquals(ProductAction.RequestDeviceAccess, actions.last()) }
        compose.runOnIdle { state.value = ProductPage.Picker(PickerFolderState("Download"), sharedStorage = true) }
        compose.onNodeWithText("Files access").assertDoesNotExist()
        compose.onNodeWithText("0 files shown").assertDoesNotExist()
        val empty = compose.onNodeWithText("No package files found").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, empty.center.x, 3f)
        compose.runOnIdle {
            state.value = ProductPage.Picker(PickerFolderState("Download",
                listOf(PickerFolderFile("notes", "Notes.apk", "APK", 1000L))), sharedStorage = true)
        }
        compose.onNodeWithText("1 file shown").assertDoesNotExist()
        val row = compose.onNodeWithText("Notes.apk").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("TV directory rows should use the available screen width", row.width >= root.width * .9f)
    }

    @Test
    fun tvSettingsFitsEntireHelpCardWithoutScrolling() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Settings(ProductTheme.Light, "1.3.5", links = setOf(ProductLink.Privacy)), {}, onCheckForUpdates = {})
                    }
                }
            }
        }
        compose.onNodeWithText("Help").assertIsDisplayed()
        compose.onNodeWithText("Terms of Service").assertIsDisplayed()
        val scroll = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals("All Settings cards should fit vertically on TV", 0f, scroll.maxValue(), 1f)
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        fun dividerBelow(label: String): Boolean {
            val row = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            val x = row.center.x.roundToInt()
            val dividerY = (row.bottom + with(compose.density) { 6.5.dp.toPx() }).toInt()
            val backgroundY = (row.bottom + with(compose.density) { 3.dp.toPx() }).toInt()
            return pixels[x, dividerY] != pixels[x, backgroundY]
        }
        assertTrue("Keep the divider between Rate and Help", dividerBelow("Rate"))
        assertTrue("Keep the divider before Terms of Service", dividerBelow("Privacy policy"))
        assertTrue("Remove the trailing divider after Help", !dividerBelow("Help"))
        assertTrue("Remove the trailing divider after Terms of Service", !dividerBelow("Terms of Service"))
    }

    @Test
    fun tvLightThemeFilledButtonFocusOutlineDoesNotCoverGreenFill() {
        val state = mutableStateOf<ProductPage>(ProductPage.Home())
        var outlineColor = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        outlineColor = MaterialTheme.colorScheme.primary.toArgb()
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        fun check(label: String) {
            val button = compose.onNodeWithText(label).assertIsDisplayed()
            button.performSemanticsAction(SemanticsActions.RequestFocus)
            button.assertIsFocused()
            val bounds = button.fetchSemanticsNode().boundsInRoot
            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            val x = (bounds.center.x - root.left).roundToInt()
            val y = (bounds.top - root.top).roundToInt()
            val inside = with(compose.density) { 1.dp.roundToPx() }
            val ringOffset = with(compose.density) { 3.dp.roundToPx() }
            val edge = pixels[x, y + inside]
            assertTrue("$label retains green fill at its top edge", edge.green > edge.red + .1f)
            assertEquals("$label has a visible external focus outline", outlineColor, pixels[x, y - ringOffset].toArgb())
        }
        check("Select XAPK file")
        compose.runOnIdle {
            state.value = ProductPage.Review(ProductReview("Notes", "", "com.example.notes", "APK", 1000L,
                relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canOpenApp = true))
        }
        check("Open")
    }

    @Test
    fun tvLibraryActiveTabKeepsBackgroundWhileListHasFocus() {
        val state = mutableStateOf<ProductPage>(ProductPage.Files(listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L)), tab = ProductTab.Apks))
        var activeFill = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        activeFill = MaterialTheme.colorScheme.primaryContainer.toArgb()
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        fun check(active: String, inactive: String, rowName: String) {
            compose.onAllNodesWithText(rowName)[0].performSemanticsAction(SemanticsActions.RequestFocus)
            val activeTab = compose.onNodeWithText(active).assertIsSelected().assertIsNotFocused()
            val inactiveTab = compose.onNodeWithText(inactive).assertIsNotSelected().assertIsNotFocused()
            val inset = with(compose.density) { 4.dp.roundToPx() }
            val selectedPixels = activeTab.captureToImage().toPixelMap()
            val inactivePixels = inactiveTab.captureToImage().toPixelMap()
            assertEquals("$active remains highlighted", activeFill, selectedPixels[selectedPixels.width / 2, inset].toArgb())
            assertTrue("$inactive has no active background", activeFill != inactivePixels[inactivePixels.width / 2, inset].toArgb())
        }
        check("APKs", "Apps", "Notes.apk")
        compose.runOnIdle {
            state.value = ProductPage.Files(listOf(ProductFile("notes-app", "Notes", "", 1000L, 1L,
                installed = true, installedOnly = true, installedAppLabel = "Notes")), tab = ProductTab.Files)
        }
        check("Apps", "APKs", "Notes")
    }

    @Test
    fun tvRatingDialogInitiallyFocusesFifthStar() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Settings(ProductTheme.Dark, "1.3.5"), {})
                    }
                }
            }
        }
        compose.onNodeWithText("Rate").performClick()
        val fifth = compose.onNodeWithContentDescription("5 stars")
        fifth.assertIsDisplayed().assertIsFocused().assertIsNotSelected()
        compose.onNodeWithContentDescription("Close rating").assertIsNotFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithContentDescription("4 stars").assertIsFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        fifth.assertIsFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        fifth.assertIsSelected()
    }

    @Test
    fun tvHiddenInstalledAppsExplainsHowToShowThem() {
        val state = mutableStateOf<ProductPage>(ProductPage.Files(emptyList(), installedAppsHidden = true, tab = ProductTab.Files))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(state.value, {}) }
                }
            }
        }
        compose.onNodeWithText("Installed apps are hidden").assertIsDisplayed()
        compose.onNodeWithText("Turn on Show installed apps in Settings.").assertIsDisplayed()
        compose.onNodeWithText("No installed apps found").assertDoesNotExist()
        compose.runOnIdle { state.value = ProductPage.Files(emptyList(), tab = ProductTab.Files) }
        compose.onNodeWithText("No installed apps found").assertIsDisplayed()
        compose.onNodeWithText("Installed apps are hidden").assertDoesNotExist()
    }

    @Test
    fun tvSortingAppsReturnsToFirstAppInNewOrder() {
        val apps = (0..23).map { index ->
            val label = "App ${index.toString().padStart(2, '0')}"
            ProductFile("app-$index", label, "", 1000L + index, index.toLong(),
                packageName = "com.example.app$index", installed = true, installedOnly = true,
                installedAppLabel = label, modifiedAtMillis = index.toLong())
        }
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Files(apps, tab = ProductTab.Files), {})
                    }
                }
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        val initialApp = compose.onAllNodesWithText("App 23")[0].assertIsDisplayed()
        initialApp.performSemanticsAction(SemanticsActions.RequestFocus)
        val firstY = initialApp.fetchSemanticsNode().boundsInRoot.top
        fun scrollDown() {
            repeat(12) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN) }
            compose.waitForIdle()
        }
        fun sortAndCheck(option: String, expected: String, packageId: String) {
            compose.onNodeWithContentDescription("Sort").performSemanticsAction(SemanticsActions.RequestFocus)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.onNodeWithText(option).performClick()
            compose.waitForIdle()
            val first = compose.onAllNodesWithText(expected)[0].assertIsDisplayed().assertIsFocused()
            assertEquals(firstY, first.fetchSemanticsNode().boundsInRoot.top, 2f)
            compose.onNodeWithText(packageId).assertIsDisplayed()
        }
        scrollDown()
        sortAndCheck("Name", "App 00", "com.example.app0")
        scrollDown()
        sortAndCheck("Largest first", "App 23", "com.example.app23")
        scrollDown()
        sortAndCheck("Largest first", "App 23", "com.example.app23")
    }

    @Test
    fun tvEmptySearchBackClosesSearchAndRestoresIconFocus() {
        val files = listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L))
        var activeFill = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        activeFill = MaterialTheme.colorScheme.primaryContainer.toArgb()
                        ProductScreen(ProductPage.Files(files, tab = ProductTab.Apks), {})
                    }
                }
            }
        }
        val icon = compose.onNodeWithContentDescription("Search files")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        icon.performSemanticsAction(SemanticsActions.RequestFocus)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("Search by name").assertIsDisplayed().assertIsFocused()
        icon.assertIsSelected().assertIsNotFocused()
        val pixels = icon.captureToImage().toPixelMap()
        val inset = with(compose.density) { 4.dp.roundToPx() }
        assertEquals("Open search keeps the icon highlighted", activeFill, pixels[pixels.width / 2, inset].toArgb())
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Search by name").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Search by name").assertDoesNotExist()
        icon.assertIsNotSelected().assertIsFocused()
    }

    @Test
    fun tvSelectXapkDownFocusesBrowseApps() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Home(storage = HomeStorage(needsDeviceAccess = true)), {})
                    }
                }
            }
        }
        compose.onNodeWithText("Select XAPK file").performSemanticsAction(SemanticsActions.RequestFocus)
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithText("Browse apps").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onNodeWithText("Browse directory").assertIsFocused()
    }

    @Test
    fun tvSelectXapkFocusesTheFirstPendingPermission() {
        val home = ProductPage.Home(storage = HomeStorage(needsDeviceAccess = true))
        val initial = ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.NeedsPermission,
            installAccessGranted = false, permissionSetupComplete = false, tab = ProductTab.Apks)
        val state = mutableStateOf<ProductPage>(home)
        var destination = initial
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            if (action == ProductAction.SelectInstallerFromHome) state.value = destination
                        })
                    }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        for ((page, label) in listOf(
            initial to "Allow file access",
            initial.copy(deviceAccess = DeviceAccess.Ready) to "Allow installations",
            initial.copy(installAccessGranted = true) to "Allow file access",
            initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true) to "Show APKs",
        )) {
            compose.runOnIdle { destination = page; state.value = home }
            val select = compose.onNodeWithText("Select XAPK file")
            select.performSemanticsAction(SemanticsActions.RequestFocus)
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.waitForIdle()
            compose.onNodeWithText(label).assertIsFocused()
            compose.onNodeWithContentDescription("Library").assertIsNotFocused()
        }
    }

    @Test
    fun tvSearchSelectsPendingApkPermissionBeforeOpeningSearch() {
        val initial = ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.NeedsPermission,
            installAccessGranted = false, permissionSetupComplete = false, tab = ProductTab.Apks)
        val state = mutableStateOf<ProductPage>(initial)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun pressSearch() {
            compose.onNodeWithContentDescription("Search files").performSemanticsAction(SemanticsActions.RequestFocus)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.waitForIdle()
        }
        for ((page, label) in listOf(
            initial to "Allow file access",
            initial.copy(deviceAccess = DeviceAccess.Ready) to "Allow installations",
            initial.copy(installAccessGranted = true) to "Allow file access",
            initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true) to "Show APKs",
        )) {
            compose.runOnIdle { state.value = page }
            pressSearch()
            compose.onNodeWithText("Search by name").assertDoesNotExist()
            compose.onNodeWithText(label).assertIsFocused()
        }
        val ready = initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true,
            permissionSetupComplete = true, files = listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L)))
        compose.runOnIdle { state.value = ready }
        pressSearch()
        compose.onNodeWithText("Search by name").assertIsDisplayed().assertIsFocused()
        compose.runOnIdle { state.value = ready.copy(deviceAccess = DeviceAccess.NeedsPermission) }
        compose.onNodeWithText("Search by name").assertDoesNotExist()
    }

    @Test
    fun tvLibraryRightFocusesFilePermission() {
        val state = mutableStateOf<ProductPage>(ProductPage.Home(storage = HomeStorage(needsDeviceAccess = true)))
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            actions.add(action)
                            if (action == ProductAction.SelectTab(ProductTab.Apks)) {
                                state.value = ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.NeedsPermission,
                                    installAccessGranted = false, permissionSetupComplete = false, tab = ProductTab.Apks)
                            }
                        })
                    }
                }
            }
        }
        fun focusedColors(label: String): Pair<Int, Int> {
            val pixels = compose.onNodeWithText(label).assertIsFocused().captureToImage().toPixelMap()
            return pixels[pixels.width / 8, pixels.height / 2].toArgb() to pixels[pixels.width / 2, 1].toArgb()
        }
        val primaryColors = focusedColors("Select XAPK file")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        assertEquals("File access should match Select XAPK colors", primaryColors, focusedColors("Allow file access"))
        val fileButton = compose.onNodeWithText("Allow file access").fetchSemanticsNode().boundsInRoot
        val installButton = compose.onNodeWithText("Allow installations").fetchSemanticsNode().boundsInRoot
        assertEquals("Permission cards should share a row", fileButton.center.y, installButton.center.y, 2f)
        assertEquals("Permission cards should have the same width", fileButton.width, installButton.width, 2f)
        assertTrue("Installation access should sit to the right of file access", installButton.left > fileButton.right)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Allow installations").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onNodeWithText("Allow file access").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Allow file access").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        compose.waitForIdle()
        compose.onNodeWithText("APKs").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        compose.onNodeWithText("Allow file access").assertIsFocused()
        compose.runOnIdle { assertEquals(ProductAction.SelectTab(ProductTab.Apks), actions.last()) }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle { assertEquals(ProductAction.RequestDeviceAccess, actions.last()) }
        compose.runOnIdle { state.value = (state.value as ProductPage.Files).copy(deviceAccess = DeviceAccess.Ready) }
        compose.onNodeWithContentDescription("Library").performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        assertEquals("Installation access should match Select XAPK colors", primaryColors, focusedColors("Allow installations"))
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Library").assertIsFocused()
    }

    @Test
    fun tvSidebarChangesPagesWithArrowKeysOnly() {
        val home = ProductPage.Home(storage = HomeStorage(needsDeviceAccess = true))
        val library = ProductPage.Files(listOf(ProductFile("notes", "Trail-Notes.apk", "APK", 12689L, 1L)),
            tab = ProductTab.Apks)
        val history = ProductPage.History(listOf(ProductHistoryEntry("entry", "Preview App", 1L,
            ProductOutcome.Canceled, canRetry = true)))
        val settings = ProductPage.Settings(ProductTheme.Dark, "1.3.5")
        val state = mutableStateOf<ProductPage>(home)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            state.value = when (action) {
                                ProductAction.SelectTab(ProductTab.Home) -> home
                                ProductAction.SelectTab(ProductTab.Apks) -> library
                                ProductAction.SelectTab(ProductTab.History) -> history
                                ProductAction.ShowSettings -> settings
                                else -> state.value
                            }
                        })
                    }
                }
            }
        }
        compose.onNodeWithText("Select XAPK file").assertIsFocused()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun move(key: Int, label: String, page: ProductPage) {
            instrumentation.sendKeyDownUpSync(key)
            compose.waitForIdle()
            compose.onNodeWithContentDescription(label).assertIsFocused()
            compose.runOnIdle { assertEquals(page, state.value) }
        }
        fun returnFrom(control: String, label: String, page: ProductPage) {
            val target = compose.onNodeWithText(control)
            target.performSemanticsAction(SemanticsActions.RequestFocus)
            target.assertIsFocused()
            move(KeyEvent.KEYCODE_DPAD_LEFT, label, page)
        }
        fun moveLeftTo(control: String) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
            compose.waitForIdle()
            compose.onNodeWithText(control).assertIsFocused()
        }
        compose.onAllNodesWithText("Grant access")[0].performSemanticsAction(SemanticsActions.RequestFocus)
        moveLeftTo("Select XAPK file")
        returnFrom("Select XAPK file", "Home", home)
        compose.onNodeWithText("Browse directory").performSemanticsAction(SemanticsActions.RequestFocus)
        moveLeftTo("Browse apps")
        returnFrom("Browse apps", "Home", home)
        compose.onAllNodesWithText("Grant access")[1].performSemanticsAction(SemanticsActions.RequestFocus)
        move(KeyEvent.KEYCODE_DPAD_LEFT, "Home", home)
        move(KeyEvent.KEYCODE_DPAD_DOWN, "Library", library)
        for (label in listOf("APKs", "Apps")) {
            val tabBounds = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val textBounds = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$label should have a compact navigation width", tabBounds.width <= with(compose.density) { 110.dp.toPx() })
            assertEquals("$label text should be centered", textBounds.left - tabBounds.left,
                tabBounds.right - textBounds.right, with(compose.density) { 2.dp.toPx() })
        }
        fun navigationColor(label: String) = mutableListOf<TextLayoutResult>().let { layouts ->
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            layouts.single().layoutInput.style.color.luminance()
        }
        assertTrue("Active APKs should be brighter than Apps", navigationColor("APKs") > navigationColor("Apps"))
        compose.onNodeWithText("Apps").performSemanticsAction(SemanticsActions.RequestFocus)
        moveLeftTo("APKs")
        returnFrom("APKs", "Library", library)
        move(KeyEvent.KEYCODE_DPAD_DOWN, "History", history)
        compose.onNodeWithText("Review again").performSemanticsAction(SemanticsActions.RequestFocus)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onAllNodesWithText("Preview App")[0].assertIsFocused()
        move(KeyEvent.KEYCODE_DPAD_LEFT, "History", history)
        move(KeyEvent.KEYCODE_DPAD_DOWN, "Settings", settings)
        compose.onNodeWithText("Share").assertDoesNotExist()
        compose.onNodeWithText("Feedback").assertDoesNotExist()
        val installedSwitch = compose.onNodeWithText("Show installed apps").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val systemSwitch = compose.onNodeWithText("Show system apps").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("The two app visibility rows should sit close together",
            systemSwitch.center.y - installedSwitch.center.y <= with(compose.density) { 60.dp.toPx() })
        for (control in listOf("Show installed apps", "Show system apps", "Rate", "Help")) {
            returnFrom(control, "Settings", settings)
        }
        compose.onNodeWithText("Dark").performSemanticsAction(SemanticsActions.RequestFocus)
        moveLeftTo("Light")
        moveLeftTo("System")
        returnFrom("System", "Settings", settings)
        move(KeyEvent.KEYCODE_DPAD_UP, "History", history)
        move(KeyEvent.KEYCODE_DPAD_UP, "Library", library)
        move(KeyEvent.KEYCODE_DPAD_UP, "Home", home)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Select XAPK file").assertIsFocused()
    }

    @Test
    fun tvSidebarAnimatesWithoutWrappingLabels() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Home(storage = HomeStorage(installers = StorageSummary(0, 0))), {})
                    }
                }
            }
        }
        val home = compose.onNodeWithContentDescription("Home")
        val collapsedWidth = home.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        try {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
            compose.mainClock.advanceTimeBy(64)
            val expandingWidth = home.fetchSemanticsNode().boundsInRoot.width
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("Home", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("Menu labels must keep one line during expansion", 1, layouts.single().lineCount)
            compose.mainClock.advanceTimeBy(500)
            val expandedWidth = home.fetchSemanticsNode().boundsInRoot.width
            assertTrue(expandingWidth > collapsedWidth && expandingWidth < expandedWidth)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            compose.mainClock.advanceTimeBy(64)
            val collapsingWidth = home.fetchSemanticsNode().boundsInRoot.width
            assertTrue(collapsingWidth < expandedWidth && collapsingWidth > collapsedWidth)
            compose.mainClock.advanceTimeBy(500)
            assertEquals(collapsedWidth, home.fetchSemanticsNode().boundsInRoot.width, 2f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun tvLicensePagesScrollWithRemote() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(ProductPage.Licenses, {}) }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        fun assertWideReadingArea() {
            val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
            val scrollWidth = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.width
            assertTrue("License reading area should use most of the TV viewport", scrollWidth >= rootWidth * .9f)
        }
        fun scrollIndicatorVisible(): Boolean {
            val pixels = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
                useUnmergedTree = true).captureToImage().toPixelMap()
            val thumbInset = with(compose.density) { 5.5.dp.roundToPx() }
            val backgroundInset = with(compose.density) { 12.dp.roundToPx() }
            return (0 until pixels.height).count { y ->
                pixels[pixels.width - thumbInset, y] != pixels[pixels.width - backgroundInset, y]
            } >= with(compose.density) { 20.dp.roundToPx() }
        }
        fun pressDownAndCheckIndicator(): Boolean {
            compose.mainClock.autoAdvance = false
            return try {
                remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                compose.mainClock.advanceTimeBy(96)
                scrollIndicatorVisible()
            } finally {
                compose.mainClock.autoAdvance = true
                compose.waitForIdle()
            }
        }
        assertWideReadingArea()
        val apache = compose.onNodeWithText("Apache License 2.0")
        apache.performSemanticsAction(SemanticsActions.RequestFocus)
        var overviewIndicatorVisible = false
        repeat(3) { if (pressDownAndCheckIndicator()) overviewIndicatorVisible = true }
        assertTrue("The overview shows a scroll indicator while moving", overviewIndicatorVisible)
        compose.onNodeWithText("Kotlin · Coroutines · Serialization · Guava").assertIsDisplayed()
        for ((title, firstParagraph) in listOf(
            "GNU General Public License v3" to "Version 3, 29 June 2007",
            "Apache License 2.0" to "Version 2.0, January 2004",
        )) {
            compose.onNodeWithText(title).performSemanticsAction(SemanticsActions.RequestFocus)
            compose.onNodeWithText(title).performClick()
            compose.waitUntil(timeoutMillis = 5000) {
                compose.onAllNodesWithText(firstParagraph, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertWideReadingArea()
            val initialTop = compose.onNodeWithText(firstParagraph, substring = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot.top
            assertTrue("$title shows a scroll indicator while moving", pressDownAndCheckIndicator())
            val after = compose.onAllNodesWithText(firstParagraph, substring = true).fetchSemanticsNodes()
            assertTrue("$title should scroll downward", after.isEmpty() || after.first().boundsInRoot.top < initialTop - 10f)
            repeat(2) { remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP); compose.waitForIdle() }
            compose.onNodeWithText(firstParagraph, substring = true).assertIsDisplayed()
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitForIdle()
        }
    }

    @Test
    fun tvLicenseRowsKeepTextAwayFromFocusBorder() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(ProductPage.Licenses, {}) }
                }
            }
        }
        val minimumInset = with(compose.density) { 10.dp.toPx() }
        compose.onNodeWithText("GNU General Public License v3").assertIsFocused()
        for (label in listOf("GNU General Public License v3", "Apache License 2.0")) {
            val row = compose.onNodeWithText(label).assertIsDisplayed()
            row.performSemanticsAction(SemanticsActions.RequestFocus)
            row.assertIsFocused()
            val bounds = row.fetchSemanticsNode().boundsInRoot
            val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$label needs inner left padding", text.left - bounds.left >= minimumInset)
        }
    }

    @Test
    fun tvHelpQuestionFocusOutlineFitsInsideCard() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(ProductPage.Help, {}) }
                }
            }
        }
        compose.onNodeWithText("installer@pureapps.com").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Which files can I install?").assertIsFocused()
        val cardBounds = compose.onNodeWithText("Package files").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Help questions should use more than half the TV width", cardBounds.width >= compose.onRoot().fetchSemanticsNode().boundsInRoot.width * .57f)
        val inset = with(compose.density) { 4.dp.toPx() }
        for (label in listOf("Which files can I install?", "How do I browse a folder?")) {
            val question = compose.onNodeWithText(label).assertIsDisplayed()
            question.performSemanticsAction(SemanticsActions.RequestFocus)
            question.assertIsFocused()
            val bounds = question.fetchSemanticsNode().boundsInRoot
            assertTrue("Question focus outline needs room on the left", bounds.left >= cardBounds.left + inset)
            assertTrue("Question focus outline needs room on the right", bounds.right <= cardBounds.right - inset)
            val pixels = question.captureToImage().toPixelMap()
            val border = pixels[pixels.width / 2, 1].toArgb()
            assertEquals("Left focus border should be fully visible", border, pixels[1, pixels.height / 2].toArgb())
            assertEquals("Right focus border should be fully visible", border, pixels[pixels.width - 2, pixels.height / 2].toArgb())
        }
    }

    @Test
    fun tvHeaderIconsFillTheEntireFocusedButton() {
        val library = ProductPage.Files(listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L)), tab = ProductTab.Apks)
        val state = mutableStateOf<ProductPage>(library)
        var fill = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        fill = MaterialTheme.colorScheme.primaryContainer.toArgb()
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        fun checkIcons(vararg labels: String) {
            for (label in labels) {
                val button = compose.onNodeWithContentDescription(label).assertIsDisplayed()
                button.performSemanticsAction(SemanticsActions.RequestFocus)
                button.assertIsFocused()
                val pixels = button.captureToImage().toPixelMap()
                val inset = with(compose.density) { 4.dp.roundToPx() }
                assertEquals("$label top", fill, pixels[pixels.width / 2, inset].toArgb())
                assertEquals("$label bottom", fill, pixels[pixels.width / 2, pixels.height - inset - 1].toArgb())
                assertEquals("$label left", fill, pixels[inset, pixels.height / 2].toArgb())
                assertEquals("$label right", fill, pixels[pixels.width - inset - 1, pixels.height / 2].toArgb())
            }
        }
        checkIcons("Search files", "Refresh device files", "Sort")
        compose.runOnIdle {
            state.value = ProductPage.Review(ProductReview("Notes", "Notes.apk", "com.example.notes", "APK", 1000L,
                fileLocation = "/storage/emulated/0/Download", canBrowseFileLocation = true))
        }
        checkIcons("Back", "View on Play Store", "Open containing folder")
        val backBounds = compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        val headingBounds = compose.onNodeWithText("App details").fetchSemanticsNode().boundsInRoot
        assertTrue("App details heading needs space after the Back focus border",
            headingBounds.left - backBounds.right >= with(compose.density) { 8.dp.toPx() })
        compose.runOnIdle { state.value = ProductPage.History(listOf(ProductHistoryEntry("entry", "Notes", 1L, ProductOutcome.Installed))) }
        checkIcons("History options")
        compose.runOnIdle { state.value = ProductPage.Picker(PickerFolderState("Download", listOf(PickerFolderFile("notes", "Notes.apk", "APK", 1000L))), sharedStorage = true) }
        checkIcons("Back", "Refresh folder", "Search directory", "Filter files")
    }

    @Test
    fun tvLibraryPreviewShowsEntireCertificate() {
        val hash = "9fcf2cd640688e813010ed19bcfe868f3f869b56bf403fd5ef2250d2132922de"
        val file = ProductFile("media", "Media-Player-3.1.0.apk", "APK", 734_000L, 1L,
            packageName = "com.example.pureapps.tvfixture.media", version = "3.1.0", minSdk = 26,
            addedAtMillis = System.currentTimeMillis(), archiveDetails = ArchiveDetails(
                "/storage/emulated/0/Download/PureApps-TV-Samples", null, listOf(hash)))
        val state = mutableStateOf(ProductPage.Files(listOf(file), tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        val pathLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("/storage/emulated/0/Download/PureApps-TV-Samples").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(pathLayouts) }
        assertEquals("The file path should use the available width", 1, pathLayouts.single().lineCount)
        assertTrue("The complete file path should fit", !pathLayouts.single().hasVisualOverflow)
        val certificate = compose.onNodeWithText(hash).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        certificate.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val visible = certificate.fetchSemanticsNode().boundsInRoot
        assertEquals("The entire certificate must fit vertically", layouts.single().size.height.toFloat(), visible.height, 2f)
        assertTrue("The certificate must not be truncated", !layouts.single().hasVisualOverflow)
        compose.runOnIdle {
            state.value = ProductPage.Files(listOf(file.copy(archiveDetails = file.archiveDetails!!.copy(
                signerFingerprints = List(6) { hash }
            ))), tab = ProductTab.Apks)
        }
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val scroll = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            useUnmergedTree = true).fetchSemanticsNodes()
            .first { it.boundsInRoot.left > rootWidth / 2 }
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("Long certificate lists should be scrollable", scroll.maxValue() > 0)
        compose.onAllNodesWithText(file.name)[0].performSemanticsAction(SemanticsActions.RequestFocus)
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        assertTrue("Down should scroll the preview using the remote", scroll.value() > 0)
    }

    @Test
    fun tvTechnicalDetailsKeepNameSourceAndLocationInline() {
        val name = "PureApps APK Installer"
        val path = "/data/app/~~sample/com.example.preview/base.apk"
        val review = ProductReview(name, "", "com.example.preview", "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true,
            installSource = AppInstallSource.Unknown, installedBaseApkPath = path)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Review(review), {})
                    }
                }
            }
        }
        val appName = compose.onAllNodesWithText(name)[1].assertIsDisplayed()
        val source = compose.onNodeWithText("Unknown source").assertIsDisplayed()
        val location = compose.onNodeWithText("/data/app/.../base.apk").assertIsDisplayed()
        for ((label, value) in listOf("App name" to appName, "Installed from" to source, "Installed APK location" to location)) {
            val labelBounds = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val valueBounds = value.fetchSemanticsNode().boundsInRoot
            assertTrue("$label should have its value on the right", labelBounds.right <= valueBounds.left)
            assertEquals("$label should be vertically aligned", labelBounds.center.y, valueBounds.center.y, 2f)
            val layouts = mutableListOf<TextLayoutResult>()
            value.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("$label should use a single-line value", 1, layouts.single().lineCount)
            assertTrue("$label should fit without further ellipsis", !layouts.single().isLineEllipsized(0))
        }
        location.performClick()
        compose.onNodeWithText(path).assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
    }

    @Test
    fun tvArchiveDetailsShowFileDateAfterRequires() {
        val review = ProductReview("Media Player", "Media-Player-3.1.0.apk", "com.example.media", "APK", 734_000L,
            version = "3.1.0", minSdk = 26, addedAtMillis = System.currentTimeMillis())
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(ProductPage.Review(review), {}) }
                }
            }
        }
        val headings = listOf("Version", "App size", "Requires", "File date").map { label ->
            compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        for (index in 1 until headings.size) {
            assertEquals("All four metrics belong in one row", headings.first().top, headings[index].top, 2f)
            assertTrue("Metrics should be ordered left to right", headings[index].left > headings[index - 1].left)
        }
        val date = compose.onNodeWithText("Today").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(headings.last().center.x, date.center.x, 2f)
        val technical = compose.onNodeWithText("Technical details").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("There should be clear spacing between the metric row and the technical card",
            technical.left - headings.last().right >= with(compose.density) { 68.dp.toPx() })
    }

    @Test
    fun tvAppDetailsHasWiderTitleAndSpacedStatistics() {
        val name = "PureApps APK Installer"
        val review = ProductReview(name, "", "com.example.preview", "APK", 1000L,
            version = "1.3.5", minSdk = 26, relation = ProductRelation.Update,
            installedOnDevice = true, installedOnly = true, installedMinSdk = 26, canOpenApp = true)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Review(review), {})
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onAllNodesWithText(name)[0].assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("App name should fit on one line", 1, layouts.single().lineCount)
        assertTrue("App name should fit without ellipsis", !layouts.single().isLineEllipsized(0))
        val version = compose.onNodeWithText("Version").fetchSemanticsNode().boundsInRoot
        val size = compose.onNodeWithText("App size").fetchSemanticsNode().boundsInRoot
        val title = compose.onAllNodesWithText(name)[0].fetchSemanticsNode().boundsInRoot
        assertEquals("Title follows the 72 dp icon with an 8 dp gap", with(compose.density) { 80.dp.toPx() }, title.left - version.left, 2f)
        assertTrue("Statistics should have more horizontal room", size.center.x - version.center.x >= with(compose.density) { 140.dp.toPx() })
        val value = compose.onNodeWithText("1.3.5").fetchSemanticsNode().boundsInRoot
        val sdk = compose.onNodeWithText("Min SDK").fetchSemanticsNode().boundsInRoot
        assertTrue("Statistics rows should have more vertical spacing", sdk.top - value.bottom >= with(compose.density) { 24.dp.toPx() })
    }

    @Test
    fun tvWrappedVersionStaysCenteredUnderItsHeading() {
        val version = "3.0.2 (44-17ea75d-beta-release)"
        val review = ProductReview("Preview App", "", "com.example.preview", "APK", 12890000L,
            version = version, minSdk = 29, relation = ProductRelation.Update,
            installedOnDevice = true, installedOnly = true)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Review(review), {})
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val value = compose.onNodeWithText(version).assertIsDisplayed()
        value.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue("The test version must wrap", layout.lineCount > 1)
        val heading = compose.onNodeWithText("Version").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bounds = value.fetchSemanticsNode().boundsInRoot
        for (line in 0 until layout.lineCount) {
            val lineCenter = bounds.left + (layout.getLineLeft(line) + layout.getLineRight(line)) / 2f
            assertEquals("Version line $line must be centered under the heading", heading.center.x, lineCenter, 2f)
        }
    }

    @Test
    fun tvExpandedPermissionsScrollBeforeLeavingTechnicalDetails() {
        val permissions = (1..10).map { index -> InstalledPermission("com.example.notes.PERMISSION_$index", "Permission $index", true) }
        val review = ProductReview("Notes", "", "com.example.notes", "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canShare = true,
            installSource = AppInstallSource.Unknown, installedBaseApkPath = "/data/app/com.example.notes/base.apk",
            installedPermissions = permissions)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Review(review), {})
                    }
                }
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val location = compose.onNodeWithText("base.apk", substring = true)
        val heading = compose.onNodeWithText("Technical details")
        val permissionHeading = compose.onNodeWithText("Permissions")
        compose.onNodeWithContentDescription("Share original").assertDoesNotExist()
        compose.onNodeWithContentDescription("View on Play Store").assertIsDisplayed()
        location.performSemanticsAction(SemanticsActions.RequestFocus)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        permissionHeading.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitForIdle()
        compose.onNodeWithText(permissions.first().name).assertIsDisplayed()
        repeat(6) {
            if (!heading.isDisplayed()) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
                compose.waitForIdle()
                compose.onNodeWithContentDescription("View on Play Store").assertIsNotFocused()
            }
        }
        heading.assertIsDisplayed()

        permissionHeading.performSemanticsAction(SemanticsActions.RequestFocus)
        val lastPermission = compose.onNodeWithText(permissions.last().name)
        repeat(10) {
            if (!lastPermission.isDisplayed()) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                compose.waitForIdle()
            }
        }
        lastPermission.assertIsDisplayed()
    }

    @Test
    fun tvMovesDirectlyFromInstalledApkLocationToPermissions() {
        for (packageId in listOf("com.pureapps.xapkinstaller", "com.example.preview.international.packagewithaverylongidentifier")) {
            val review = ProductReview("Notes", "", packageId, "APK", 1000L,
                relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true,
                installedBaseApkPath = "/data/app/$packageId/base.apk",
                installedPermissions = listOf(InstalledPermission("android.permission.INTERNET", "Internet access", true)))
            compose.runOnUiThread {
                compose.activity.setContent {
                    val tv = Configuration(LocalConfiguration.current).apply {
                        uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                    }
                    CompositionLocalProvider(LocalConfiguration provides tv) {
                        PureAppsTheme(darkTheme = true) {
                            ProductScreen(ProductPage.Review(review), {})
                        }
                    }
                }
            }
            val location = compose.onNodeWithText("base.apk", substring = true)
            location.performSemanticsAction(SemanticsActions.RequestFocus)
            location.assertIsFocused()
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.waitForIdle()
            val permissions = compose.onNodeWithText("Permissions").assertIsFocused()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
            compose.waitForIdle()
            location.assertIsFocused()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.waitForIdle()
            permissions.assertIsFocused()
        }
    }

    @Test
    fun tvLocalAppDataDialogFitsAndDoneHasFullFocusFill() {
        var focusFill = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        focusFill = MaterialTheme.colorScheme.primaryContainer.toArgb()
                        LocalAppDataDialog {}
                    }
                }
            }
        }
        val details = compose.onNodeWithText("PureApps APK Installer saves package file names", substring = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("TV dialog needs a wide reading area", details.width >= with(compose.density) { 580.dp.toPx() })
        compose.onNodeWithText("How to clear app data").assertIsDisplayed()
        compose.onNodeWithText("Your downloaded packages and installed apps stay on the device.", substring = true).assertIsDisplayed()
        val done = compose.onNodeWithText("Done").assertIsDisplayed()
        done.performSemanticsAction(SemanticsActions.RequestFocus)
        done.assertIsFocused()
        val pixels = done.captureToImage().toPixelMap()
        val inset = with(compose.density) { 4.dp.roundToPx() }
        assertEquals(focusFill, pixels[pixels.width / 2, inset].toArgb())
        assertEquals(focusFill, pixels[pixels.width / 2, pixels.height - inset - 1].toArgb())
        assertEquals(focusFill, pixels[inset, pixels.height / 2].toArgb())
        assertEquals(focusFill, pixels[pixels.width - inset - 1, pixels.height / 2].toArgb())
    }

    @Test
    fun tvLocationDialogFocusFillsBothButtons() {
        val review = ProductReview("Notes", "", "com.example.notes", "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true,
            installedBaseApkPath = "/data/app/com.example.notes/base.apk")
        var focusFill = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        focusFill = MaterialTheme.colorScheme.primaryContainer.toArgb()
                        ProductScreen(ProductPage.Review(review), {})
                    }
                }
            }
        }
        compose.onNodeWithText("base.apk", substring = true).performClick()
        for (label in listOf("Done", "Copy path")) {
            val button = compose.onNodeWithText(label).assertIsDisplayed()
            button.performSemanticsAction(SemanticsActions.RequestFocus)
            button.assertIsFocused()
            val pixels = button.captureToImage().toPixelMap()
            val inset = with(compose.density) { 4.dp.roundToPx() }
            assertEquals("$label focus fill reaches the top", focusFill, pixels[pixels.width / 2, inset].toArgb())
            assertEquals("$label focus fill reaches the bottom", focusFill, pixels[pixels.width / 2, pixels.height - inset - 1].toArgb())
            assertEquals("$label focus fill reaches the left", focusFill, pixels[inset, pixels.height / 2].toArgb())
            assertEquals("$label focus fill reaches the right", focusFill, pixels[pixels.width - inset - 1, pixels.height / 2].toArgb())
        }
    }

    @Test
    fun tvOpeningInstalledAppKeepsSidebarCollapsed() {
        val file = ProductFile("notes", "Notes", "", 1000L, 1L, packageName = "com.example.notes",
            installed = true, installedOnly = true, installedAppLabel = "Notes")
        val review = ProductReview("Notes", "", file.packageName, "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canOpenApp = true)
        val state = mutableStateOf<ProductPage>(ProductPage.Files(listOf(file), tab = ProductTab.Files))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            if (action == ProductAction.OpenFile(file.id)) state.value = ProductPage.Review(review)
                        })
                    }
                }
            }
        }
        val sidebar = compose.onNodeWithContentDescription("Library")
        val collapsedWidth = sidebar.fetchSemanticsNode().boundsInRoot.width
        compose.onAllNodesWithText("Notes")[0].assertIsFocused()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitForIdle()
        compose.onNodeWithText("App details").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").assertIsFocused()
        assertEquals("The sidebar stays collapsed when opening details", collapsedWidth, sidebar.fetchSemanticsNode().boundsInRoot.width, 2f)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        sidebar.assertIsFocused()
        assertTrue(sidebar.fetchSemanticsNode().boundsInRoot.width > collapsedWidth)
    }

    @Test
    fun tvFirstInstalledDateUsesTodayYesterdayAndOlderDate() {
        val review = ProductReview("Preview App", "", "com.example.preview", "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true)
        val state = mutableStateOf(review)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Review(state.value), {})
                    }
                }
            }
        }
        val yesterday = GregorianCalendar().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        val older = GregorianCalendar(2023, Calendar.NOVEMBER, 14).timeInMillis
        for ((date, expected) in listOf(System.currentTimeMillis() to "Today", yesterday to "Yesterday", older to "Nov 14, 2023")) {
            compose.runOnIdle { state.value = review.copy(firstInstalledAtMillis = date) }
            val label = compose.onNodeWithText("First installed").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val value = compose.onNodeWithText(expected).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("First installed should display $expected beneath its heading", value.top >= label.bottom && label.left < value.right && value.left < label.right)
        }
    }

    @Test
    fun tvPackageIdUsesAvailableRowWidthBeforeStacking() {
        val shortId = "com.pureapps.xapkinstaller"
        val longId = "com.example.preview.international.packagewithaverylongidentifier"
        val files = listOf(shortId, longId).mapIndexed { index, id ->
            ProductFile("package-$index", "Preview App $index", "", 1000L, 2L - index,
                packageName = id, installed = true, installedOnly = true,
                installedAppLabel = "Preview App $index", modifiedAtMillis = 2L - index)
        }
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Files(files, tab = ProductTab.Files), {})
                    }
                }
            }
        }
        val label = compose.onNodeWithText("Package ID")
        val shortValue = compose.onNodeWithText(shortId)
        val layouts = mutableListOf<TextLayoutResult>()
        shortValue.assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("The shorter ID should use the available space on one line", 1, layouts.single().lineCount)
        val shortBounds = shortValue.fetchSemanticsNode().boundsInRoot
        val labelBounds = label.fetchSemanticsNode().boundsInRoot
        assertTrue(labelBounds.right <= shortBounds.left && labelBounds.top < shortBounds.bottom && shortBounds.top < labelBounds.bottom)

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        val longBounds = compose.onNodeWithText(longId).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val longLabel = label.fetchSemanticsNode().boundsInRoot
        assertTrue("Long IDs should begin below the label", longLabel.bottom <= longBounds.top)
        assertEquals(longLabel.left, longBounds.left, 2f)
    }

    @Test
    fun tvAppSelectionHidesBothAdjacentDividers() {
        val files = (1..4).map { index ->
            ProductFile("preview-$index", "Preview App $index", "", 1000L, 5L - index,
                packageName = "com.example.preview.app$index", installed = true, installedOnly = true,
                installedAppLabel = "Preview App $index", modifiedAtMillis = 5L - index)
        }
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Files(files, tab = ProductTab.Files), {})
                    }
                }
            }
        }
        compose.onAllNodesWithText("Preview App 1")[0].assertIsFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        compose.onAllNodesWithText("Preview App 2")[0].assertIsFocused()
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        fun dividerIsVisible(index: Int): Boolean {
            val row = compose.onAllNodesWithText("Preview App $index")[0].fetchSemanticsNode().boundsInRoot
            val x = (row.right - with(compose.density) { 20.dp.toPx() }).toInt()
            val y = row.bottom.toInt()
            val gap = with(compose.density) { 3.dp.toPx() }.toInt()
            return pixels[x, y].toArgb() != pixels[x, y + gap].toArgb()
        }
        assertTrue("Divider above selected app must be hidden", !dividerIsVisible(1))
        assertTrue("Divider below selected app must be hidden", !dividerIsVisible(2))
        assertTrue("Other app dividers should stay visible", dividerIsVisible(3))
    }

    @Test
    fun tvReturnFromDetailsRestoresSelectedApp() {
        val files = listOf("Alpha", "Beta", "Gamma").mapIndexed { index, name ->
            ProductFile(name, name, "APK", 1000L, (3 - index).toLong(),
                packageName = "com.example.${name.lowercase()}", installed = true,
                installedOnly = true, installedAppLabel = name)
        }
        val library = ProductPage.Files(files, tab = ProductTab.Files)
        val state = mutableStateOf<ProductPage>(library)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            when (action) {
                                is ProductAction.OpenFile -> state.value = ProductPage.Review(
                                    ProductReview(action.id, "", "com.example.beta", "APK", 1000L))
                                ProductAction.Back -> state.value = library
                                else -> Unit
                            }
                        })
                    }
                }
            }
        }
        compose.onAllNodesWithText("Beta")[0].performSemanticsAction(SemanticsActions.RequestFocus)
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("App details").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onAllNodesWithText("Beta")[0].assertIsFocused()
    }

    @Test
    fun tvReturnFromLicenseRestoresSettingsAndSelectedLicense() {
        val settings = ProductPage.Settings(ProductTheme.System, "1.3.5")
        val state = mutableStateOf<ProductPage>(settings)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            when (action) {
                                ProductAction.ShowLicenses -> state.value = ProductPage.Licenses
                                ProductAction.Back -> state.value = settings
                                else -> Unit
                            }
                        })
                    }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        val licenses = compose.onNodeWithText("Open-source licenses")
        licenses.performSemanticsAction(SemanticsActions.RequestFocus)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        val apache = compose.onNodeWithText("Apache License 2.0")
        apache.performSemanticsAction(SemanticsActions.RequestFocus)
        apache.performClick()
        compose.waitUntil(timeoutMillis = 5000) {
            compose.onAllNodesWithText("Version 2.0, January 2004", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        apache.assertIsFocused()
        compose.onNodeWithContentDescription("Back").performClick()
        licenses.assertIsFocused()
    }

    @Test
    fun tvHomeLibraryAndReviewUseExistingActions() {
        val file = ProductFile("notes", "Trail-Notes.apk", "APK", 12689L, 1L,
            packageName = "com.example.trailnotes", version = "1.0", minSdk = 24)
        val state = mutableStateOf<ProductPage>(ProductPage.Home(
            recent = listOf(file), storage = HomeStorage(StorageSummary(3, 840000), StorageSummary(1, 12689)),
        ))
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { actions.add(it) })
                    }
                }
            }
        }
        compose.onNodeWithText("Select XAPK file").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onNodeWithText("Home").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Select XAPK file").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SelectInstallerFromHome, actions.last()) }
        compose.onNodeWithText("Browse apps").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SelectTab(ProductTab.Files), actions.last()) }
        compose.runOnIdle {
            state.value = ProductPage.Files(listOf(file.copy(modifiedAtMillis=2L), file.copy(id="second", name="Second.apk", packageName="com.example.second", modifiedAtMillis=1L)), tab = ProductTab.Apks)
        }
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        compose.onNodeWithText("com.example.second").assertIsDisplayed()
        compose.onAllNodesWithText("Trail-Notes.apk")[0].assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ProductAction.OpenFile("notes"), actions.last()) }
        compose.runOnIdle {
            state.value = ProductPage.Review(ProductReview("Trail Notes", "Trail-Notes.apk", "com.example.trailnotes", "APK", 12689L, version="1.0", minSdk=24))
        }
        compose.onNodeWithText("Install").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(ProductAction.Install, actions.last()) }
    }
}

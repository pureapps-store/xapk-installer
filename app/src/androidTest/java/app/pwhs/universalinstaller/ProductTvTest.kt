package app.pwhs.universalinstaller

import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import app.pwhs.universalinstaller.presentation.product.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import app.pwhs.universalinstaller.transfer.TransferState
import app.pwhs.universalinstaller.transfer.TransferPhase
import app.pwhs.universalinstaller.transfer.TvPeer
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.roundToInt

class ProductTvTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun confirmTvFileAccess() {
        val label = if (Build.VERSION.SDK_INT >= 30) "Open app settings" else "Continue"
        compose.onNodeWithText(label).assertIsDisplayed().assertIsFocused().performClick()
    }

    @Test
    fun tvRecentDownloadCardsShareAvailableWidthAndSmallGaps() {
        val files = (1..3).map { ProductFile("recent-$it", "Download $it.apk", "APK", 1000L, it.toLong()) }
        val state = mutableStateOf<ProductPage>(ProductPage.Home(recent = files))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(state.value, {}) }
                }
            }
        }
        fun card(index: Int) = compose.onNodeWithText(files[index].name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val first = card(0)
        val second = card(1)
        val third = card(2)
        val gap = with(compose.density) { 12.dp.toPx() }
        assertEquals(gap, second.left - first.right, 2f)
        assertEquals(gap, third.left - second.right, 2f)
        assertEquals(first.width, second.width, 2f)
        assertEquals(second.width, third.width, 2f)
        compose.runOnIdle { state.value = ProductPage.Home(recent = files.take(2)) }
        assertEquals("Two downloads should retain the same card width", first.width, card(0).width, 2f)
        assertEquals(gap, card(1).left - card(0).right, 2f)
    }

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
    fun mobileSendPageRequiresFileSelectionAndUserAction() {
        val state = mutableStateOf<ProductPage>(ProductPage.Transfer())
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val phone = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides phone) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(state.value, { actions.add(it) }) }
                }
            }
        }
        compose.onNodeWithText("Send file").assertIsNotEnabled()
        compose.onNodeWithContentDescription("How to send").performClick()
        compose.onNodeWithText("How to send").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Choose a file").performClick()
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.ChooseTransferFile), actions)
            state.value = ProductPage.Transfer(app.pwhs.universalinstaller.presentation.product.TransferFile("Notes.apk", "APK", 1024))
        }
        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
        compose.onNodeWithText("Select a TV to send your file.").assertDoesNotExist()
        compose.onNodeWithText("Send file").assertIsNotEnabled()
        val tv = TvPeer("Test TV", java.net.InetAddress.getByName("192.168.1.23"), "a".repeat(64))
        val secondTv = TvPeer("Second TV", java.net.InetAddress.getByName("192.168.1.24"), "b".repeat(64))
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(wifi = TransferState(TransferPhase.Ready, listOf(tv)))
        }
        compose.onNodeWithText("Test TV").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Send file").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Select a TV to send your file.").assertDoesNotExist()
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(wifi = TransferState(TransferPhase.Ready, listOf(tv, secondTv)))
        }
        compose.onNodeWithText("Test TV").assertIsNotSelected()
        compose.onNodeWithText("Second TV").assertIsNotSelected()
        compose.onNodeWithText("Send file").assertIsNotEnabled()
        compose.onNodeWithText("Select a TV to send your file.").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Ready, listOf(tv, secondTv), tv))
        }
        compose.onNodeWithText("Select a TV to send your file.").assertDoesNotExist()
        val firstChoice = compose.onNodeWithText("Test TV").performScrollTo().assertIsSelected()
        val secondChoice = compose.onNodeWithText("Second TV").assertIsNotSelected()
        val firstBounds = firstChoice.fetchSemanticsNode().boundsInRoot
        val secondBounds = secondChoice.fetchSemanticsNode().boundsInRoot
        assertTrue("TV choices should be in the same row", firstBounds.top == secondBounds.top)
        assertTrue("TV choices should not overlap", firstBounds.right <= secondBounds.left)
        compose.onNodeWithText("Send file").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseTransferFile, ProductAction.SendTransferFile), actions) }
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Pending, listOf(tv, secondTv), tv, name = "Notes.apk"))
        }
        compose.onNodeWithText("Notes.apk").assertExists()
        compose.onNodeWithText("Test TV").performScrollTo().assertIsSelected().assertIsNotEnabled()
        compose.onNodeWithText("Change").assertIsNotEnabled()
        compose.onNodeWithText("Send file").assertDoesNotExist()
        val cancel = compose.onNodeWithText("Cancel").performScrollTo().assertIsEnabled()
        val waiting = compose.onNodeWithText("Waiting for TV approval…").performScrollTo().assertIsDisplayed()
        assertTrue(waiting.fetchSemanticsNode().boundsInRoot.top >= cancel.fetchSemanticsNode().boundsInRoot.bottom)
        cancel.performClick()
        compose.runOnIdle {
            assertEquals(ProductAction.ResetTransfer, actions.last())
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Ready, listOf(tv, secondTv), tv))
        }
        compose.onNodeWithText("Send file").performScrollTo().assertIsEnabled()
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Complete, listOf(tv, secondTv), tv, name = "Notes.apk"))
        }
        compose.onNodeWithText("File sent").performScrollTo().assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 6_000) {
            compose.onAllNodesWithText("File sent").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Send another").performScrollTo().assertIsEnabled()
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Declined, listOf(tv, secondTv), tv, name = "Notes.apk"))
        }
        compose.onNodeWithText("Notes.apk").assertExists()
        compose.onNodeWithText("Test TV").performScrollTo().assertIsSelected()
        val retry = compose.onNodeWithText("Try again").performScrollTo().assertIsEnabled()
        val declined = compose.onNodeWithText("Transfer declined or timed out").performScrollTo().assertIsDisplayed()
        assertTrue(declined.fetchSemanticsNode().boundsInRoot.top >= retry.fetchSemanticsNode().boundsInRoot.bottom)
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Ready, listOf(tv, secondTv), tv))
        }
        compose.onNodeWithText("Connect manually").performScrollTo().performClick()
        compose.onNodeWithText("42836").assertIsDisplayed()
        compose.onNodeWithText("TV code").assertDoesNotExist()
        compose.onNodeWithText("Connect").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("TV address").performTextReplacement("192.168.1.23")
        compose.onNodeWithText("Connect").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Verify TV").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(ProductAction.SelectTv(tv), actions.last())
            assertEquals(4, actions.size)
        }
        compose.onNodeWithText("Connect manually").performScrollTo().performClick()
        compose.onNodeWithText("TV address").performTextReplacement("192.168.1.25")
        compose.onNodeWithText("No TV found at this address.", substring = true).assertExists()
        compose.onNodeWithText("Connect").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(4, actions.size) }
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Transfer).copy(
                wifi = TransferState(TransferPhase.Complete, listOf(tv, secondTv), tv, name = "Notes.apk"))
        }
        compose.onNodeWithText("Send another").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SendAnotherFile, actions.last()) }
    }

    @Test
    fun tvReceivePageUsesUserSelectedReceivedFiles() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val state = mutableStateOf<ProductPage>(ProductPage.Home())
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, { action ->
                            actions.add(action)
                            if (action == ProductAction.SelectTab(ProductTab.Transfer)) state.value = ProductPage.Transfer()
                        })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Receive").performClick()
        val port = compose.onNodeWithText("Port  42836").assertIsDisplayed()
        val initialPortY = port.fetchSemanticsNode().boundsInRoot.center.y
        compose.runOnIdle { state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Ready,
            address = "192.168.1.23")) }
        assertEquals(initialPortY, port.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        compose.onNodeWithText("TV code", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Connection details").assertDoesNotExist()
        val readyHeading = compose.onNodeWithText("Ready to receive").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val header = compose.onAllNodesWithText("Receive").fetchSemanticsNodes().maxBy { it.boundsInRoot.width }.boundsInRoot
        assertTrue("Ready to receive should start close to the page header",
            readyHeading.top - header.bottom <= with(compose.density) { 110.dp.toPx() })
        compose.onNodeWithText("On your phone, open PureApps and choose Send to TV.").assertIsDisplayed()
        compose.onNodeWithText("Available").assertIsDisplayed()
        compose.onNodeWithText("Waiting for your file…").assertIsDisplayed()
        compose.onNodeWithText("Refresh receiver").assertDoesNotExist()
        compose.runOnIdle { state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Pending,
            name = "Notes.apk", sender = "Test phone", bytes = 1024)) }
        compose.onNodeWithText("Review and install").assertDoesNotExist()
        compose.onNodeWithText("Decline").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle {
            assertEquals(ProductAction.AnswerTransfer(false), actions.last())
            state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Starting))
        }
        compose.waitForIdle()
        compose.runOnIdle { state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Ready)) }
        compose.onNodeWithContentDescription("Receiver status").assertIsFocused()
        compose.onNodeWithContentDescription("Receive").assertIsNotFocused()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.runOnIdle { state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Pending,
            name = "Notes.apk", sender = "Test phone", bytes = 1024)) }
        compose.onNodeWithText("Accept file").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(ProductAction.AnswerTransfer(true), actions.last())
            state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Complete, name = "Notes.apk"))
        }
        compose.onNodeWithText("Review and install").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithText("Receive another").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle {
            assertEquals(ProductAction.ResetTransfer, actions.last())
            state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Starting))
        }
        compose.onNodeWithContentDescription("Receiver status").assertIsFocused()
        compose.runOnIdle { state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Ready)) }
        compose.onNodeWithText("Ready to receive").assertIsDisplayed()
        compose.onNodeWithContentDescription("Receiver status").assertIsFocused()
        compose.onNodeWithContentDescription("Receive").assertIsNotFocused()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.runOnIdle {
            state.value = ProductPage.Transfer(wifi = TransferState(TransferPhase.Complete, name = "Notes.apk"))
        }
        compose.onNodeWithText("Review and install").performClick()
        compose.runOnIdle { assertEquals(ProductAction.ReviewReceived, actions.last()) }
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
        val home = compose.onNodeWithText("Home").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val install = compose.onNodeWithText("Install APK files").fetchSemanticsNode().boundsInRoot
        assertTrue("Home header should appear above the content", home.bottom < install.top)
        for (label in listOf("Home", "Install APK files", "Storage overview", "Recent downloads")) {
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
    fun tvDirectoryBackDismissesKeyboardThenSearchThenDirectory() {
        val directory = ProductPage.Picker(PickerFolderState("Internal storage", directories = listOf(
            PickerDirectory("downloads", "Download"), PickerDirectory("documents", "Documents"))), sharedStorage = true)
        val state = mutableStateOf<ProductPage>(directory)
        var parentBacks = 0
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        BackHandler { parentBacks++; state.value = ProductPage.Home() }
                        ProductScreen(state.value, {})
                    }
                }
            }
        }
        val search = compose.onNodeWithContentDescription("Search by name or format")
        val searchIcon = compose.onNodeWithContentDescription("Search directory")
        val remote = InstrumentationRegistry.getInstrumentation()
        fun keyboardVisible() = compose.runOnIdle {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        searchIcon.performClick()
        search.assertIsFocused()
        compose.waitUntil(5000) { keyboardVisible() }
        search.performTextReplacement("Download")
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5000) { !keyboardVisible() }
        search.assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, parentBacks) }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        search.assertDoesNotExist()
        searchIcon.assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Documents").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, parentBacks) }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.runOnIdle { assertEquals(1, parentBacks) }
        compose.onNodeWithText("Browse directory").assertIsDisplayed()
    }

    @Test
    fun tvBrowseDirectoryFocusesFirstSortedFolderAfterLoading() {
        val loading = ProductPage.Picker(PickerFolderState("Internal storage", loading = true), sharedStorage = true)
        val ready = loading.copy(folder = loading.folder.copy(loading = false, directories = listOf(
            PickerDirectory("documents", "Documents"),
            PickerDirectory("downloads", "Download", PickerFolderSummary(2)),
        )))
        val state = mutableStateOf<ProductPage>(ProductPage.Home())
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, onAction = { action ->
                            if (action == ProductAction.BrowseDirectory) state.value = loading
                        })
                    }
                }
            }
        }
        compose.onNodeWithText("Browse directory").performSemanticsAction(SemanticsActions.RequestFocus)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle { state.value = ready }
        compose.onNodeWithText("Download").assertIsFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithText("Documents").assertIsFocused()
        compose.runOnIdle { state.value = ready.copy(folder = ready.folder.copy(files = listOf(
            PickerFolderFile("apk", "Test.apk", "APK", 1000L)))) }
        compose.onNodeWithText("Documents").assertIsFocused()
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
        val previousActions = actions.toList()
        button.performClick()
        compose.runOnIdle { assertEquals(previousActions, actions) }
        if (Build.VERSION.SDK_INT >= 30) {
            compose.onNodeWithText("Scroll down and open Permissions").assertIsDisplayed()
            compose.onNodeWithText("Select Files and media").assertIsDisplayed()
            compose.onNodeWithText("Choose Allow all the time").assertIsDisplayed()
        }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(previousActions, actions) }
        button.assertIsFocused().performClick()
        confirmTvFileAccess()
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
        val version = compose.onNodeWithText("Version 1.3.5").fetchSemanticsNode().boundsInRoot
        val update = compose.onNodeWithText("Check for updates").fetchSemanticsNode().boundsInRoot
        assertTrue("About needs more space above Check for updates", update.top - version.bottom >= with(compose.density) { 14.dp.toPx() })
        val scrolls = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            useUnmergedTree = true).fetchSemanticsNodes().map { it.config[SemanticsProperties.VerticalScrollAxisRange] }
        assertEquals("Settings columns should scroll independently when needed", 2, scrolls.size)
        scrolls.forEach { assertEquals("All Settings cards should fit vertically on TV", 0f, it.maxValue(), 1f) }
        val pixels = compose.onRoot().captureOnDevice().toPixelMap()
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
        val appearance = compose.onNodeWithText("Appearance").fetchSemanticsNode().boundsInRoot
        val about = compose.onNodeWithText("About").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Check for updates").performSemanticsAction(SemanticsActions.RequestFocus)
        val remote = InstrumentationRegistry.getInstrumentation()
        for (label in listOf("Open-source licenses", "App data on this device", "Privacy policy", "Terms of Service")) {
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.onNodeWithText(label).assertIsFocused()
            assertEquals(appearance, compose.onNodeWithText("Appearance").fetchSemanticsNode().boundsInRoot)
            assertEquals(about, compose.onNodeWithText("About").fetchSemanticsNode().boundsInRoot)
        }
    }

    @Test
    fun tvSettingsHorizontalNavigationConnectsAboutAndSystem() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Settings(ProductTheme.Light, "1.3.5",
                            links = setOf(ProductLink.Privacy, ProductLink.Source)), {}, onCheckForUpdates = {})
                    }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        val checkForUpdates = compose.onNodeWithText("Check for updates")
        for (label in listOf("Help", "Rate", "Show system apps")) {
            compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.RequestFocus)
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            checkForUpdates.assertIsFocused()
        }
        for (label in listOf("Check for updates", "Open-source licenses", "App data on this device",
            "Privacy policy", "Terms of Service", "Corresponding source")) {
            compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.RequestFocus)
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
            compose.onNodeWithText("System").assertIsFocused()
        }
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
            val pixels = compose.onRoot().captureOnDevice().toPixelMap()
            val x = (bounds.center.x - root.left).roundToInt()
            val y = (bounds.top - root.top).roundToInt()
            val inside = with(compose.density) { 1.dp.roundToPx() }
            val ringOffset = with(compose.density) { 3.dp.roundToPx() }
            val edge = pixels[x, y + inside]
            assertTrue("$label retains green fill at its top edge", edge.green > edge.red + .1f)
            assertEquals("$label has a visible external focus outline", outlineColor, pixels[x, y - ringOffset].toArgb())
        }
        check("Select APK file")
        compose.runOnIdle {
            state.value = ProductPage.Review(ProductReview("Notes", "", "com.example.notes", "APK", 1000L,
                relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canOpenApp = true))
        }
        check("Open")
    }

    @Test
    fun tvInstalledAppsRefreshShowsCenteredProgressAndRestoresTheList() {
        val file = ProductFile("notes-app", "Notes", "", 1000L, 1L, installed = true, installedOnly = true)
        val ready = ProductPage.Files(listOf(file), tab = ProductTab.Files)
        val state = mutableStateOf(ready)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme {
                        ProductScreen(state.value, { action ->
                            if (action == ProductAction.RefreshDeviceFiles) {
                                state.value = ready.copy(checkingInstalledApps = true, manualRefreshInProgress = true)
                            }
                        })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Refresh device files").performClick()
        val indicator = compose.onAllNodesWithContentDescription("Refreshing files", useUnmergedTree = true)
        // The screen input lock also describes loading. The second node is the visible spinner.
        indicator.assertCountEquals(2)
        val spinner = indicator[1].assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(spinner.center.y - root.center.y) < root.height * .15f)
        compose.runOnIdle { state.value = ready.copy(completedDeviceRefreshes = 1) }
        compose.onNodeWithContentDescription("Refresh device files").assertIsEnabled()
        compose.onAllNodesWithText("Notes")[0].assertIsDisplayed().assertIsFocused()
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
            val selectedPixels = activeTab.captureOnDevice().toPixelMap()
            val inactivePixels = inactiveTab.captureOnDevice().toPixelMap()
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
        val submit = compose.onNodeWithText("Submit feedback").assertIsEnabled().assertIsFocused()
        val fourth = compose.onNodeWithContentDescription("4 stars")
        fourth.performSemanticsAction(SemanticsActions.RequestFocus)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        fourth.assertIsSelected()
        submit.assertIsFocused()
        fourth.performSemanticsAction(SemanticsActions.RequestFocus)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        submit.assertIsFocused()
    }

    @Test
    fun tvSystemBadgeOnlyAppearsInAppsAndMatchingArchivesShowInstalled() {
        val system = ProductFile("sys", "System Component.apk", "APK", 1000L, 4L,
            packageName = "com.example.system", systemApp = true, versionCode = 2, installedVersionCode = 2)
        val matching = system.copy(id = "other", name = "Notes.xapk", format = "XAPK", systemApp = false, selectedAtMillis = 3L)
        val old = system.copy(id = "old", name = "Old Component.apk", versionCode = 1, selectedAtMillis = 2L)
        val fresh = system.copy(id = "fresh", name = "Fresh.apk", systemApp = false, installedVersionCode = null, selectedAtMillis = 1L)
        val completeFiles = listOf(system, matching, old, fresh).map { it.copy(addedAtMillis = it.selectedAtMillis) }
        val partialFiles = completeFiles.map { it.copy(packageName = null, versionCode = null, installedVersionCode = null, systemApp = false) }
        val state = mutableStateOf<ProductPage>(ProductPage.Files(emptyList(),
            deviceAccess = DeviceAccess.Loading, initialScanInProgress = true, tab = ProductTab.Apks))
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
        compose.onNodeWithContentDescription("Scanning for package files…").assertIsDisplayed()
        compose.runOnIdle { state.value = (state.value as ProductPage.Files).copy(files = partialFiles) }
        compose.onNodeWithContentDescription("Scanning for package files…").assertDoesNotExist()
        compose.onNode(hasText(system.name) and androidx.compose.ui.test.hasClickAction()).assertIsDisplayed().assertIsFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(hasText(matching.name) and androidx.compose.ui.test.hasClickAction()).assertIsFocused()
        compose.onNodeWithText("Installed").assertDoesNotExist()
        compose.onNodeWithText("Old version").assertDoesNotExist()
        compose.runOnIdle {
            state.value = (state.value as ProductPage.Files).copy(files = completeFiles,
                deviceAccess = DeviceAccess.Ready, initialScanInProgress = false)
        }
        compose.onNodeWithContentDescription("Scanning for package files…").assertDoesNotExist()
        compose.onNodeWithText("System").assertDoesNotExist()
        compose.onNode(hasText(system.name) and hasText("Installed")).assertIsDisplayed()
        compose.onNode(hasText(matching.name) and hasText("Installed")).assertIsDisplayed().assertIsFocused()
        compose.onNode(hasText(old.name) and hasText("Old version")).assertIsDisplayed()
        compose.onNode(hasText(fresh.name) and hasText("Installed")).assertDoesNotExist()
        compose.runOnIdle {
            state.value = ProductPage.Files(listOf(system.copy(name = "System Component", format = "", installed = true,
                installedOnly = true)), tab = ProductTab.Files)
        }
        compose.onNode(hasText("System Component") and hasText("System")).assertIsDisplayed()
        compose.onNodeWithText("Installed").assertDoesNotExist()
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
    fun tvSuccessfulUninstallResetsBothLibraryTabsToFirstRow() {
        val tabState = mutableStateOf(ProductTab.Apks)
        fun entries(tab: ProductTab) = (0..23).map { index ->
            val label = "App ${index.toString().padStart(2, '0')}"
            ProductFile("app-$index", if (tab == ProductTab.Apks) "$label.apk" else label,
                if (tab == ProductTab.Apks) "APK" else "", 1000L, index.toLong(), packageName = "com.example.app$index",
                installed = true, installedOnly = tab == ProductTab.Files, installedAppLabel = label,
                modifiedAtMillis = index.toLong())
        }
        val state = mutableStateOf<ProductPage>(ProductPage.Files(entries(ProductTab.Apks), tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, onAction = { action ->
                            if (action is ProductAction.OpenFile) {
                                val file = entries(tabState.value).single { it.id == action.id }
                                state.value = ProductPage.Review(ProductReview(file.appsDisplayName, file.name, file.packageName,
                                    file.format, file.sizeBytes, relation = ProductRelation.Update, installedOnDevice = true,
                                    installedOnly = file.installedOnly, canOpenApp = true))
                            } else if (action == ProductAction.UninstallReviewedApp) {
                                val review = (state.value as ProductPage.Review).packageReview
                                val files = entries(tabState.value).mapNotNull { file ->
                                    if (file.packageName != review.packageName) file
                                    else if (tabState.value == ProductTab.Apks) file.copy(installed = false) else null
                                }
                                state.value = ProductPage.Files(files, tab = tabState.value, completedUninstalls = 1)
                            }
                        })
                    }
                }
            }
        }
        for (tab in listOf(ProductTab.Apks, ProductTab.Files)) {
            compose.runOnIdle { tabState.value = tab; state.value = ProductPage.Files(entries(tab), tab = tab) }
            val suffix = if (tab == ProductTab.Apks) ".apk" else ""
            val first = compose.onAllNodesWithText("App 23$suffix")[0]
            first.performSemanticsAction(SemanticsActions.RequestFocus)
            val top = first.fetchSemanticsNode().boundsInRoot.top
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(12)
            val lower = compose.onAllNodesWithText("App 11$suffix")[0].assertIsDisplayed()
            lower.performSemanticsAction(SemanticsActions.RequestFocus)
            lower.assertIsFocused().performClick()
            compose.onNodeWithText("Uninstall").performClick()
            first.assertIsFocused().assertIsDisplayed()
            assertEquals(top, first.fetchSemanticsNode().boundsInRoot.top, 2f)
            compose.onNodeWithText("com.example.app23").assertIsDisplayed()
        }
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
    fun tvLibraryPreviewRetainsItsHeightWhenSearchKeyboardOpens() {
        val file = ProductFile("notes", "Notes.apk", "APK", 1000L, 1L,
            packageName = "com.example.notes", version = "1.2.3", minSdk = 26,
            archiveDetails = ArchiveDetails("/storage/emulated/0/Download", null, List(8) { "ab".repeat(32) }))
        val viewportHeight = mutableStateOf(500.dp)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(ProductPage.Files(listOf(file), tab = ProductTab.Apks), {}, Modifier.height(viewportHeight.value)) }
                }
            }
        }
        val preview = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
            and hasAnyDescendant(hasText("Certificate SHA-256")), useUnmergedTree = true)
        val original = preview.fetchSemanticsNode().size.height
        compose.onNodeWithContentDescription("Search files").performClick()
        compose.waitUntil(5000) {
            compose.runOnIdle {
                ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
        }
        // The emulator IME can float. Constrain the viewport as a docked TV keyboard would.
        compose.runOnIdle { viewportHeight.value = 275.dp }
        val withKeyboard = preview.fetchSemanticsNode()
        assertEquals("The details card should keep its original measured height behind the keyboard",
            original, withKeyboard.size.height)
        assertTrue("The keyboard should clip the lower part of the card instead of moving its border (original=$original, visible=${withKeyboard.boundsInRoot.height})",
            withKeyboard.boundsInRoot.height < original)
        val search = compose.onNodeWithContentDescription("Search by name or format")
        search.performTextReplacement("No matching package")
        preview.assertDoesNotExist()
        search.performTextReplacement("Notes")
        assertEquals(original, preview.fetchSemanticsNode().size.height)
        compose.runOnIdle { viewportHeight.value = 500.dp }
        compose.onNodeWithContentDescription("Close search").performClick()
        assertEquals(original, preview.fetchSemanticsNode().size.height)
    }

    @Test
    fun tvLibrarySearchReplacesHeaderOnBothTabsAndRestoresItOnClose() {
        val files = listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L),
            ProductFile("calendar", "Calendar.apk", "APK", 1000L, 2L))
        val state = mutableStateOf<ProductPage>(ProductPage.Files(files, tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(state.value, {}) }
                }
            }
        }
        for ((tab, hint) in listOf(ProductTab.Apks to "Search by name or format", ProductTab.Files to "Search by name")) {
            compose.runOnIdle { state.value = ProductPage.Files(files, tab = tab) }
            val icon = compose.onNodeWithContentDescription("Search files")
            val headerY = icon.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.y
            icon.performSemanticsAction(SemanticsActions.RequestFocus)
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            val search = compose.onNodeWithContentDescription(hint).assertIsDisplayed().assertIsFocused()
            val tolerance = with(compose.density) { 4.dp.toPx() }
            assertEquals(headerY, search.fetchSemanticsNode().boundsInRoot.center.y, tolerance)
            icon.assertDoesNotExist()
            compose.onNodeWithContentDescription("Refresh device files").assertDoesNotExist()
            compose.onNodeWithContentDescription("Sort").assertDoesNotExist()
            compose.onNodeWithText("APKs").assertDoesNotExist()
            compose.onNodeWithText("Apps").assertDoesNotExist()
            search.performTextReplacement("Notes")
            compose.onNodeWithText("Calendar.apk").assertDoesNotExist()
            compose.onNodeWithContentDescription("Close search").performClick()
            search.assertDoesNotExist()
            icon.assertIsDisplayed().assertIsFocused()
            assertTrue(compose.onAllNodesWithText("Calendar.apk").fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun tvEmptySearchBackClosesSearchAndRestoresIconFocus() {
        val files = listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(ProductPage.Files(files, tab = ProductTab.Apks), {})
                    }
                }
            }
        }
        val icon = compose.onNodeWithContentDescription("Search files")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        icon.performSemanticsAction(SemanticsActions.RequestFocus)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        val search = compose.onNodeWithContentDescription("Search by name or format")
        search.assertIsDisplayed().assertIsFocused()
        icon.assertDoesNotExist()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Search by name or format").fetchSemanticsNodes().isEmpty() }
        search.assertDoesNotExist()
        icon.assertIsDisplayed().assertIsFocused()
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
        compose.onNodeWithText("Select APK file").performSemanticsAction(SemanticsActions.RequestFocus)
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithText("Browse apps").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onNodeWithText("Browse directory").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onAllNodesWithText("Grant access")[0].assertIsFocused()
        compose.onAllNodesWithText("Grant access")[1].assertIsNotFocused()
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
            val select = compose.onNodeWithText("Select APK file")
            select.performSemanticsAction(SemanticsActions.RequestFocus)
            remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.waitForIdle()
            compose.onNodeWithText(label).assertIsFocused()
            compose.onNodeWithText("Choose a file").assertDoesNotExist()
            compose.onNodeWithContentDescription("Library").assertIsNotFocused()
        }
    }

    @Test
    fun tvPermissionReturnFocusesNextPendingPermissionOrShowApks() {
        val initial = ProductPage.Files(emptyList(), deviceAccess = DeviceAccess.NeedsPermission,
            installAccessGranted = false, permissionSetupComplete = false, tab = ProductTab.Apks)
        val state = mutableStateOf<ProductPage>(initial)
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(state.value, { actions.add(it) }) }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        val fileAccess = compose.onNodeWithText("Allow file access")
        fileAccess.performSemanticsAction(SemanticsActions.RequestFocus)
        fileAccess.assertIsFocused().performClick()
        confirmTvFileAccess()
        compose.runOnIdle {
            assertEquals(ProductAction.RequestDeviceAccess, actions.last())
            state.value = initial.copy(deviceAccess = DeviceAccess.Ready)
        }
        compose.onNodeWithText("Allow installations").assertIsFocused().performClick()
        compose.runOnIdle {
            assertEquals(ProductAction.RequestInstallAccess, actions.last())
            state.value = initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true)
        }
        compose.onNodeWithText("Show APKs").assertIsFocused()
        // File access can also be the last pending permission.
        compose.runOnIdle { state.value = initial.copy(installAccessGranted = true) }
        fileAccess.performSemanticsAction(SemanticsActions.RequestFocus)
        fileAccess.performClick()
        confirmTvFileAccess()
        compose.runOnIdle { state.value = initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true) }
        compose.onNodeWithText("Show APKs").assertIsFocused()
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
            compose.onNodeWithText("Search by name or format").assertDoesNotExist()
            compose.onNodeWithText(label).assertIsFocused()
        }
        val ready = initial.copy(deviceAccess = DeviceAccess.Ready, installAccessGranted = true,
            permissionSetupComplete = true, files = listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L)))
        compose.runOnIdle { state.value = ready }
        pressSearch()
        compose.onNodeWithText("Search by name or format").assertIsDisplayed().assertIsFocused()
        compose.runOnIdle { state.value = ready.copy(deviceAccess = DeviceAccess.NeedsPermission) }
        compose.onNodeWithText("Search by name or format").assertDoesNotExist()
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
            val pixels = compose.onNodeWithText(label).assertIsFocused().captureOnDevice().toPixelMap()
            return pixels[pixels.width / 8, pixels.height / 2].toArgb() to pixels[pixels.width / 2, 1].toArgb()
        }
        val primaryColors = focusedColors("Select APK file")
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
        confirmTvFileAccess()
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
    fun tvRightFromLibrarySidebarAfterHomeSelectsFirstApk() {
        val home = ProductPage.Home()
        val apks = (1..8).map { index ->
            ProductFile("apk-$index", "APK $index.apk", "APK", 1000L, index.toLong(), modifiedAtMillis = index.toLong())
        }
        val library = ProductPage.Files(apks, tab = ProductTab.Apks, completedUninstalls = 1)
        val state = mutableStateOf<ProductPage>(home)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, onAction = { action ->
                            state.value = when (action) {
                                ProductAction.SelectTab(ProductTab.Home) -> home
                                ProductAction.SelectTab(ProductTab.Apks) -> library
                                else -> state.value
                            }
                        })
                    }
                }
            }
        }
        val collapsedWidth = compose.onNodeWithContentDescription("Library").fetchSemanticsNode().boundsInRoot.width
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Home").performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithContentDescription("Home").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.waitForIdle()
        val libraryMenu = compose.onNodeWithContentDescription("Library").assertIsFocused()
        assertTrue("Library's sidebar must stay expanded until Right", libraryMenu.fetchSemanticsNode().boundsInRoot.width > collapsedWidth)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        compose.onNodeWithContentDescription("Home").assertIsFocused()
        compose.onNodeWithText("Select APK file").assertIsDisplayed()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onAllNodesWithText("APK 8.apk")[0].assertIsFocused().assertIsDisplayed()
        compose.onAllNodesWithText("APK 7.apk")[0].assertIsNotFocused()
    }

    @Test
    fun tvRightFromHistorySidebarSelectsFirstEntry() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val history = ProductPage.History(listOf(
            ProductHistoryEntry("latest", "Latest App", 3L, ProductOutcome.Canceled, canRetry = true),
            ProductHistoryEntry("earlier", "Earlier App", 2L, ProductOutcome.Installed),
            ProductHistoryEntry("oldest", "Oldest App", 1L, ProductOutcome.Installed),
        ))
        val state = mutableStateOf<ProductPage>(ProductPage.Home())
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, {
                            if (it == ProductAction.SelectTab(ProductTab.History)) state.value = history
                            if (it == ProductAction.SelectTab(ProductTab.Transfer)) state.value = ProductPage.Transfer()
                        })
                    }
                }
            }
        }
        val menu = compose.onNodeWithContentDescription("History")
        compose.onNodeWithText("Select APK file").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithContentDescription("Home").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithContentDescription("Receive").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        menu.assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onAllNodesWithText("Latest App")[0].assertIsFocused()
        compose.onNodeWithText("Earlier App").assertIsNotFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        menu.assertIsFocused()
        compose.runOnIdle { state.value = ProductPage.History(emptyList()) }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        menu.assertIsFocused()
    }

    @Test
    fun tvSidebarEnterMovesIntoAllFivePages() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val home = ProductPage.Home()
        val library = ProductPage.Files(listOf(ProductFile("notes", "Notes.apk", "APK", 1000L, 1L)), tab = ProductTab.Apks)
        val history = ProductPage.History(listOf(ProductHistoryEntry("entry", "Latest App", 1L, ProductOutcome.Installed)))
        val settings = ProductPage.Settings(ProductTheme.Light, "1.3.5")
        val state = mutableStateOf<ProductPage>(home)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, { action ->
                            state.value = when (action) {
                                ProductAction.SelectTab(ProductTab.Home) -> home
                                ProductAction.SelectTab(ProductTab.Apks) -> library
                                ProductAction.SelectTab(ProductTab.Transfer) -> ProductPage.Transfer()
                                ProductAction.SelectTab(ProductTab.History) -> history
                                ProductAction.ShowSettings -> settings
                                else -> state.value
                            }
                        })
                    }
                }
            }
        }
        val labels = listOf("Home", "Library", "Receive", "History", "Settings")
        val collapsedWidth = compose.onNodeWithContentDescription("Home").fetchSemanticsNode().boundsInRoot.width
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        labels.forEachIndexed { index, label ->
            val menu = compose.onNodeWithContentDescription(label).assertIsFocused()
            remote.sendKeyDownUpSync(if (index % 2 == 0) KeyEvent.KEYCODE_DPAD_CENTER else KeyEvent.KEYCODE_ENTER)
            compose.waitForIdle()
            menu.assertIsNotFocused()
            assertEquals("$label should collapse the sidebar on Enter", collapsedWidth,
                menu.fetchSemanticsNode().boundsInRoot.width, 2f)
            when (index) {
                0 -> compose.onNodeWithText("Select APK file").assertIsFocused()
                1 -> compose.onAllNodesWithText("Notes.apk")[0].assertIsFocused()
                2 -> compose.onNodeWithContentDescription("Receiver status").assertIsFocused()
                3 -> compose.onAllNodesWithText("Latest App")[0].assertIsFocused()
            }
            if (index < labels.lastIndex) {
                remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
                menu.assertIsFocused()
                remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            }
        }
    }

    @Test
    fun tvSidebarChangesPagesWithArrowKeysOnly() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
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
                                ProductAction.SelectTab(ProductTab.Transfer) -> ProductPage.Transfer()
                                ProductAction.SelectTab(ProductTab.History) -> history
                                ProductAction.ShowSettings -> settings
                                else -> state.value
                            }
                        })
                    }
                }
            }
        }
        compose.onNodeWithText("Select APK file").assertIsFocused()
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
        moveLeftTo("Select APK file")
        returnFrom("Select APK file", "Home", home)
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
        move(KeyEvent.KEYCODE_DPAD_DOWN, "Receive", ProductPage.Transfer())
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
        move(KeyEvent.KEYCODE_DPAD_UP, "Receive", ProductPage.Transfer())
        move(KeyEvent.KEYCODE_DPAD_UP, "Library", library)
        move(KeyEvent.KEYCODE_DPAD_UP, "Home", home)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Select APK file").assertIsFocused()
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
            compose.onAllNodesWithText("Home", useUnmergedTree = true)[0]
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
    fun tvPrivacyScrollsByLargeStepsAndReturnsToBack() = assertLegalDocumentScroll(
        page = { ProductPage.Privacy(it) }, backDescription = "Back", backAction = ProductAction.Back,
    )

    @Test
    fun tvTermsScrollByLargeStepsAndReturnToBack() = assertLegalDocumentScroll(
        page = { ProductPage.Terms(it) }, backDescription = "Back, opens pureapps.com in your browser",
        backAction = ProductAction.LeaveTermsForWebsite,
    )

    private fun assertLegalDocumentScroll(page: (Uri) -> ProductPage, backDescription: String, backAction: ProductAction) {
        val actions = mutableListOf<ProductAction>()
        val html = """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body><a href="#top">PureApps</a><div style="height:6000px">Legal document test</div></body></html>"""
        val uri = Uri.parse("data:text/html;charset=utf-8," + Uri.encode(html))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(page(uri), { actions.add(it) })
                    }
                }
            }
        }
        fun findWebView(view: View): WebView? {
            if (view is WebView) return view
            if (view is ViewGroup) for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
            return null
        }
        lateinit var document: WebView
        compose.runOnIdle { document = requireNotNull(findWebView(compose.activity.window.decorView)) }
        val remote = InstrumentationRegistry.getInstrumentation()
        compose.waitUntil(10_000) {
            var ready = false
            remote.runOnMainSync { ready = document.canScrollVertically(1) }
            ready
        }
        val back = compose.onNodeWithContentDescription(backDescription)
        back.performSemanticsAction(SemanticsActions.RequestFocus)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.runOnIdle { assertTrue("Down from Back should focus the document", document.hasFocus()) }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.runOnIdle {
            assertTrue("A remote press should scroll a substantial portion of the page: y=${document.scrollY}, height=${document.height}, focus=${document.hasFocus()}", document.scrollY >= document.height * .3f)
        }
        repeat(3) { remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP) }
        compose.runOnIdle { assertEquals(0, document.scrollY) }
        back.assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle { assertEquals(backAction, actions.last()) }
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
                useUnmergedTree = true).captureOnDevice().toPixelMap()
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
            val pixels = question.captureOnDevice().toPixelMap()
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
                val pixels = button.captureOnDevice().toPixelMap()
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
        val shortPath = "/storage/emulated/0/Download"
        val shortFile = file.copy(archiveDetails = file.archiveDetails!!.copy(location = shortPath))
        val state = mutableStateOf(ProductPage.Files(listOf(shortFile), tab = ProductTab.Apks))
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
        val pathHeading = compose.onNodeWithText("File location").fetchSemanticsNode().boundsInRoot
        val pathValue = compose.onNodeWithText(shortPath).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals("The location should be next to its heading", pathHeading.center.y, pathValue.center.y, 2f)
        assertTrue("The location should be to the right of its heading", pathValue.left >= pathHeading.right)
        compose.runOnIdle { state.value = ProductPage.Files(listOf(file), tab = ProductTab.Apks) }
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
    fun tvAppDetailsWrapsLongPackageAndAppNamesOnTwoLines() {
        val filename = "shazam-find-music-concerts-android-20261218-1712.xapk"
        val appName = "A Very Long Music and Concert Discovery Application"
        val archive = ProductReview("Shazam", filename, "com.example.music", "XAPK", 46_070_000L)
        val installed = ProductReview(appName, "", "com.example.music", "APK", 46_070_000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canOpenApp = true)
        val state = mutableStateOf<ProductPage>(ProductPage.Review(archive))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(state.value, {}) }
                }
            }
        }
        for ((review, name) in listOf(archive to filename, installed to appName)) {
            compose.runOnIdle { state.value = ProductPage.Review(review) }
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onAllNodesWithText(name)[0].assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val title = layouts.single()
            assertEquals("Long title should use two lines", 2, title.lineCount)
            assertTrue("Both title lines should display their full text", !title.isLineEllipsized(1))
        }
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
    fun tvEmptyInstalledPermissionsCanBeExpandedWithRemote() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val review = ProductReview("Notes", "", "com.example.notes", "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true, canOpenApp = true,
            installedBaseApkPath = "/data/app/com.example.notes/base.apk", installedPermissions = emptyList())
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
        val location = compose.onNodeWithText("base.apk", substring = true)
        location.performSemanticsAction(SemanticsActions.RequestFocus)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        val permissions = compose.onNodeWithText("Permissions").assertIsFocused().assertHasClickAction()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("No permissions granted").assertIsDisplayed()
        permissions.assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("No permissions granted").assertDoesNotExist()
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
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val scroll = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            useUnmergedTree = true).fetchSemanticsNodes()
            .first { it.boundsInRoot.left > rootWidth / 2 }
            .config[SemanticsProperties.VerticalScrollAxisRange]
        repeat(10) {
            if (scroll.value() < scroll.maxValue() - 1f) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                compose.waitForIdle()
            }
        }
        val bottom = scroll.value()
        assertEquals("Permissions must reach the bottom", scroll.maxValue(), bottom, 1f)
        repeat(3) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.waitForIdle()
            permissionHeading.assertIsFocused()
            compose.onNodeWithContentDescription("View on Play Store").assertIsNotFocused()
            lastPermission.assertIsDisplayed()
            assertEquals("Extra Down should stay at the bottom", bottom, scroll.value(), 1f)
        }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        compose.waitForIdle()
        assertTrue("Up should continue scrolling within permissions", scroll.value() < bottom)
        permissionHeading.assertIsFocused()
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
        val pixels = done.captureOnDevice().toPixelMap()
        val inset = with(compose.density) { 4.dp.roundToPx() }
        assertEquals(focusFill, pixels[pixels.width / 2, inset].toArgb())
        assertEquals(focusFill, pixels[pixels.width / 2, pixels.height - inset - 1].toArgb())
        assertEquals(focusFill, pixels[inset, pixels.height / 2].toArgb())
        assertEquals(focusFill, pixels[pixels.width - inset - 1, pixels.height / 2].toArgb())
    }

    @Test
    fun tvLocationDialogInitiallyFocusesDoneWithoutCopyPath() {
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
        compose.onNodeWithText("Copy path").assertDoesNotExist()
        val done = compose.onNodeWithText("Done").assertIsDisplayed().assertIsFocused()
        val pixels = done.captureOnDevice().toPixelMap()
        val inset = with(compose.density) { 4.dp.roundToPx() }
        assertEquals("Done focus fill reaches the top", focusFill, pixels[pixels.width / 2, inset].toArgb())
        assertEquals("Done focus fill reaches the bottom", focusFill, pixels[pixels.width / 2, pixels.height - inset - 1].toArgb())
        assertEquals("Done focus fill reaches the left", focusFill, pixels[inset, pixels.height / 2].toArgb())
        assertEquals("Done focus fill reaches the right", focusFill, pixels[pixels.width - inset - 1, pixels.height / 2].toArgb())
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        done.assertDoesNotExist()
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
        compose.onNodeWithText("Open").assertIsFocused()
        assertEquals("The sidebar stays collapsed when opening details", collapsedWidth, sidebar.fetchSemanticsNode().boundsInRoot.width, 2f)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithText("Uninstall").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        sidebar.assertIsFocused()
        assertTrue(sidebar.fetchSemanticsNode().boundsInRoot.width > collapsedWidth)
    }

    @Test
    fun tvInstallKeepsFocusOnLockedProgressAndHeaderVisible() {
        val review = ProductReview("Notes", "Notes.apk", "com.example.notes", "APK", 1000L,
            fileLocation = "Internal storage/Download", canBrowseFileLocation = true)
        val state = mutableStateOf<ProductPage>(ProductPage.Review(review, inspecting = true, canQueueInstall = true))
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, onAction = { action ->
                            actions.add(action)
                            if (action == ProductAction.Install) state.value = ProductPage.Review(review,
                                inspecting = true, requestedAction = ProductAction.Install)
                        })
                    }
                }
            }
        }
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNodeWithContentDescription("Open containing folder").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Install").assertIsEnabled().performSemanticsAction(SemanticsActions.RequestFocus)
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("Reading…").assertIsNotEnabled().assertIsFocused()
        compose.onNodeWithContentDescription("Open containing folder").assertIsDisplayed().assertIsNotEnabled()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
        compose.runOnIdle { state.value = ProductPage.Progress(review.appLabel, ProductPhase.Preparing, review = review) }
        compose.onNodeWithText("Installing").assertIsNotEnabled().assertIsFocused()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription("View on Play Store").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Open containing folder").assertIsDisplayed().assertIsNotEnabled()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    // Capture the displayed frame. Software View.draw misses RenderThread animation
    // on API 24 and 25, where window PixelCopy is also unavailable.
    private fun spinnerSampler(): () -> IntArray {
        val bounds = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInWindow
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val decor = compose.activity.window.decorView
        val origin = IntArray(2)
        compose.runOnIdle { decor.getLocationOnScreen(origin) }
        return {
            val frame = checkNotNull(automation.takeScreenshot())
            val width = bounds.width.roundToInt()
            val height = bounds.height.roundToInt()
            IntArray(width * height).also {
                frame.getPixels(it, 0, width, origin[0] + bounds.left.roundToInt(),
                    origin[1] + bounds.top.roundToInt(), width, height)
                frame.recycle()
            }
        }
    }

    @Test
    fun tvInstallingSpinnerMovesWhileMainThreadIsBusy() {
        val review = ProductReview("Notes", "Notes.apkm", "com.example.notes", "APKM", 1000L)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Progress(review.appLabel, ProductPhase.Installing, review = review), {})
                    }
                }
            }
        }
        val pixels = spinnerSampler()
        val decor = compose.activity.window.decorView
        val blocked = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        android.os.SystemClock.sleep(350)
        decor.post {
            blocked.countDown()
            if (!release.await(3, java.util.concurrent.TimeUnit.SECONDS)) release.countDown()
        }
        try {
            assertTrue(blocked.await(1, java.util.concurrent.TimeUnit.SECONDS))
            android.os.SystemClock.sleep(100)
            val before = pixels()
            android.os.SystemClock.sleep(220)
            assertTrue("Installing spinner froze during main-thread work", !before.contentEquals(pixels()))
            assertTrue("Test must sample while the main thread is busy", release.count == 1L)
        } finally {
            release.countDown()
        }
    }

    @Test
    fun tvApkmConfirmationSpinnerMovesWhileComposeClockIsPaused() {
        val review = ProductReview("Notes", "Notes.apkm", "com.example.notes", "APKM", 1000L)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Progress(review.appLabel, ProductPhase.AwaitingConfirmation,
                            review = review), {})
                    }
                }
            }
        }
        compose.onNodeWithText("Installing").assertIsNotEnabled()
        compose.mainClock.autoAdvance = false
        try {
            compose.mainClock.advanceTimeBy(64)
            val pixels = spinnerSampler()
            android.os.SystemClock.sleep(350)
            val before = pixels()
            compose.waitUntil(timeoutMillis = 2_000) {
                !before.contentEquals(pixels())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun tvPackageReviewFocusesInstallWhenAvailable() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val review = ProductReview("Notes", "Notes.apk", "com.example.notes", "APK", 1000L)
        val state = mutableStateOf<ProductPage>(ProductPage.Review(review, inspecting = true))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) { ProductScreen(state.value, {}) }
                }
            }
        }
        compose.onNodeWithContentDescription("Back").assertIsFocused()
        compose.runOnIdle { state.value = ProductPage.Review(review) }
        compose.onNodeWithText("Install").assertIsFocused()
    }

    @Test
    fun tvInstalledArchiveReviewFocusesOpenFromBothLibraryTabs() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val file = ProductFile("notes", "Notes.apk", "APK", 1000L, 1L,
            packageName = "com.example.notes", installed = true, installedAppLabel = "Notes")
        val review = ProductReview("Notes", "Notes.apk", file.packageName, "APK", 1000L,
            relation = ProductRelation.Update, installedOnDevice = true, canOpenApp = true, installSource = AppInstallSource.GooglePlay)
        val state = mutableStateOf<ProductPage>(ProductPage.Files(listOf(file), tab = ProductTab.Apks))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, { if (it == ProductAction.OpenFile(file.id)) state.value = ProductPage.Review(review, inspecting = true) })
                    }
                }
            }
        }
        for ((tab, label) in listOf(ProductTab.Apks to "Notes.apk", ProductTab.Files to "Notes")) {
            compose.runOnIdle { state.value = ProductPage.Files(listOf(file), tab = tab) }
            compose.onAllNodesWithText(label)[0].performClick()
            compose.onNodeWithText("Open").assertIsFocused()
            compose.runOnIdle { state.value = ProductPage.Review(review) }
            compose.onNodeWithText("Open").assertIsFocused()
            compose.onNodeWithText("Reinstall").assertIsNotFocused()
        }
    }

    @Test
    fun tvIncompatibleAndroidVersionStaysUnderInstallButtonInAppDetails() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val review = ProductReview("Notes", "Notes.xapk", "com.example.notes", "XAPK", 1000L, minSdk = 32,
            fileLocation = "/storage/emulated/0/Download", canBrowseFileLocation = true)
        val actions = mutableListOf<ProductAction>()
        val result = ProductResult(ProductOutcome.Failed, problem = ProductProblem.AndroidVersion,
            canRetry = true, diagnostic = "inspect_incompatible_sdk", reviewFailure = true,
            sdkIssue = app.pwhs.core.install.SdkCompatibilityIssue.MinimumVersion(30, 32))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(ProductPage.Result(result, review), { actions.add(it) }) }
                }
            }
        }
        val message = compose.onNodeWithText("This app requires Android 12L or later. Your device runs Android 11.")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val install = compose.onNodeWithText("Install").assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot
        assertTrue("The compatibility message should be below Install", message.top >= install.bottom)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Choose another file").assertDoesNotExist()
        compose.onNodeWithText("Done").assertDoesNotExist()
        compose.onNodeWithText("Technical details").assertIsDisplayed()
        compose.onAllNodesWithText("Notes.xapk")[0].assertIsDisplayed()
        compose.onNodeWithContentDescription("Open containing folder").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFileLocation), actions) }
    }

    @Test
    fun tvIncompatibleProcessorStaysUnderInstallButtonInAppDetails() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val review = ProductReview("Notes", "Notes.xapk", "com.example.notes", "XAPK", 1000L, minSdk = 32,
            fileLocation = "/storage/emulated/0/Download", canBrowseFileLocation = true)
        val actions = mutableListOf<ProductAction>()
        val result = ProductResult(ProductOutcome.Failed, problem = ProductProblem.Incompatible,
            canRetry = true, diagnostic = "inspect_incompatible_abi", reviewFailure = true,
            abiIssue = app.pwhs.core.install.AbiCompatibilityIssue(listOf("arm64-v8a"), listOf("armeabi-v7a")))
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) { ProductScreen(ProductPage.Result(result, review), { actions.add(it) }) }
                }
            }
        }
        val message = compose.onNodeWithText("This app requires arm64-v8a (64-bit ARM). Your TV supports armeabi-v7a (32-bit ARM).")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val install = compose.onNodeWithText("Install").assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot
        assertTrue("The compatibility message should be below Install", message.top >= install.bottom)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Choose another file").assertDoesNotExist()
        compose.onNodeWithText("Done").assertDoesNotExist()
        compose.onNodeWithText("Technical details").assertIsDisplayed()
        compose.onAllNodesWithText("Notes.xapk")[0].assertIsDisplayed()
        compose.onNodeWithContentDescription("Open containing folder").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFileLocation), actions) }
    }

    @Test
    fun tvCompatibilityFailureAllowsLeftToLibrarySidebarAndNavigationToHome() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val review = ProductReview("Notes", "Notes.xapk", "com.example.notes", "XAPK", 1000L)
        val home = ProductPage.Home()
        val failed = ProductPage.Result(ProductResult(ProductOutcome.Failed, problem = ProductProblem.Incompatible,
            reviewFailure = true), review)
        val state = mutableStateOf<ProductPage>(failed)
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(state.value, { action ->
                            actions.add(action)
                            if (action == ProductAction.SelectTab(ProductTab.Home)) state.value = home
                        })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Back").assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNodeWithContentDescription("Library").assertIsFocused()
        compose.runOnIdle { assertEquals(failed, state.value) }
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        compose.onNodeWithContentDescription("Home").assertIsFocused()
        compose.runOnIdle {
            assertEquals(home, state.value)
            assertEquals(listOf(ProductAction.SelectTab(ProductTab.Home)), actions)
        }
    }

    @Test
    fun tvInstallationFailureExplainsKnownAndroidRejectionReasons() {
        val review = ProductReview("Notes", "Notes.apk", "com.example.notes", "APK", 1000L)
        val state = mutableStateOf(ProductProblem.Downgrade)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = false) {
                        ProductScreen(ProductPage.Result(ProductResult(ProductOutcome.Failed, problem = state.value), review), {})
                    }
                }
            }
        }
        compose.onNodeWithText("Android refused to install this older version").assertIsDisplayed()
        compose.runOnIdle { state.value = ProductProblem.Storage }
        compose.onNodeWithText("Not enough free space").assertIsDisplayed()
        compose.runOnIdle { state.value = ProductProblem.InstallTimeout }
        compose.onNodeWithText("Installation timed out").assertIsDisplayed()
        compose.runOnIdle { state.value = ProductProblem.AndroidRejected }
        compose.onNodeWithText("Android rejected this package").assertIsDisplayed()
    }

    @Test
    fun tvChooseAnotherFileOpensDirectoryAfterPackageError() {
        val review = ProductReview("Notes", "Notes.xapk", "com.example.notes", "XAPK", 1000L)
        val result = ProductResult(ProductOutcome.Failed, problem = ProductProblem.MissingSplits, reviewFailure = true)
        val failedPages = listOf(ProductPage.Result(result, review), ProductPage.Result(result),
            ProductPage.Review(review.copy(problem = ProductProblem.MissingSplits)),
            ProductPage.Result(ProductResult(ProductOutcome.Partial), review))
        val state = mutableStateOf<ProductPage>(failedPages.first())
        val actions = mutableListOf<ProductAction>()
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, { action ->
                            actions.add(action)
                            if (action == ProductAction.BrowseDirectory) state.value = ProductPage.Picker(
                                PickerFolderState("Internal storage"), sharedStorage = true)
                        })
                    }
                }
            }
        }
        for (page in failedPages) {
            compose.runOnIdle { state.value = page }
            compose.onNodeWithText("Choose another file").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(ProductAction.BrowseDirectory, actions.last()) }
            compose.onNodeWithText("Directory").assertIsDisplayed()
        }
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
        val pixels = compose.onRoot().captureOnDevice().toPixelMap()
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
    fun tvReturnFromApkDetailsRestoresSelectionWhileScanRestarts() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val first = ProductFile("first", "First.apk", "APK", 1000L, 2L, addedAtMillis = 2L)
        val second = ProductFile("second", "Second.apkm", "APKM", 1000L, 1L, addedAtMillis = 1L)
        val library = ProductPage.Files(listOf(first, second), deviceAccess = DeviceAccess.Loading,
            initialScanInProgress = true, tab = ProductTab.Apks)
        val review = ProductReview("Second", second.name, "com.example.second", "APKM", 1000L)
        val state = mutableStateOf<ProductPage>(library)
        compose.runOnUiThread {
            compose.activity.setContent {
                val tv = Configuration(LocalConfiguration.current).apply {
                    uiMode = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
                }
                CompositionLocalProvider(LocalConfiguration provides tv) {
                    PureAppsTheme(darkTheme = true) {
                        ProductScreen(state.value, onAction = { action ->
                            when (action) {
                                ProductAction.OpenFile(second.id) -> state.value = ProductPage.Review(review,
                                    inspecting = true, unpackingBundle = true)
                                ProductAction.Back -> state.value = library.copy(files = emptyList())
                                else -> Unit
                            }
                        })
                    }
                }
            }
        }
        val sidebar = compose.onNodeWithContentDescription("Library")
        val width = sidebar.fetchSemanticsNode().boundsInRoot.width
        val selectedApk = compose.onNode(hasText(second.name) and androidx.compose.ui.test.hasClickAction())
        selectedApk.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
        selectedApk.assertIsFocused()
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("App details").assertIsDisplayed()
        assertEquals(width, sidebar.fetchSemanticsNode().boundsInRoot.width, 2f)
        compose.runOnIdle { state.value = ProductPage.Review(review) }
        compose.onNodeWithText("Install").assertIsFocused()
        compose.onNodeWithContentDescription("Back").performClick()
        sidebar.assertIsNotFocused()
        compose.runOnIdle { state.value = library.copy(files = listOf(first)) }
        sidebar.assertIsNotFocused()
        compose.runOnIdle { state.value = library }
        compose.onNode(hasText(second.name) and androidx.compose.ui.test.hasClickAction()).assertIsFocused()
        compose.runOnIdle { state.value = library.copy(deviceAccess = DeviceAccess.Ready, initialScanInProgress = false) }
        compose.onNode(hasText(second.name) and androidx.compose.ui.test.hasClickAction()).assertIsFocused()
        assertEquals(width, sidebar.fetchSemanticsNode().boundsInRoot.width, 2f)

        // The clicked row must be remembered even if focus was on a different row.
        compose.onNode(hasText(first.name) and androidx.compose.ui.test.hasClickAction())
            .performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNode(hasText(second.name) and androidx.compose.ui.test.hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { state.value = library }
        compose.onNode(hasText(second.name) and androidx.compose.ui.test.hasClickAction()).assertIsFocused()
    }

    @Test
    fun tvReturnFromDetailsRestoresSelectedApp() {
        val remote = InstrumentationRegistry.getInstrumentation()
        remote.setInTouchMode(false)
        val files = (0 until 20).map { index ->
            val name = "App ${index.toString().padStart(2, '0')}"
            ProductFile("app-$index", name, "APK", 1000L, (20 - index).toLong(),
                packageName = "com.example.app$index", installed = true,
                installedOnly = true, installedAppLabel = name, modifiedAtMillis = (20 - index).toLong())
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
        compose.onNodeWithContentDescription("Sort").performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(8)
        compose.waitForIdle()
        val selected = compose.onAllNodesWithText("App 10")[0].assertIsDisplayed()
        selected.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
        // Keep the selected row visible while changing its relative position in the viewport.
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(9)
        compose.waitForIdle()
        selected.assertIsFocused()
        val originalTop = selected.fetchSemanticsNode().boundsInRoot.top
        val previousTop = compose.onAllNodesWithText("App 09")[0].assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        remote.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithText("App details").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        val restored = compose.onAllNodesWithText("App 10")[0].assertIsFocused()
        assertEquals("The selected app should stay at the same vertical position", originalTop, restored.fetchSemanticsNode().boundsInRoot.top, 2f)
        assertEquals("The preceding app should remain in the same position", previousTop,
            compose.onAllNodesWithText("App 09")[0].assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 2f)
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
        compose.onNodeWithText("Select APK file").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Home").assertIsDisplayed().assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitForIdle()
        compose.onNodeWithText("Select APK file").assertIsDisplayed().performClick()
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

package app.pwhs.universalinstaller

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.intent.IntentCallback
import androidx.test.runner.intent.IntentMonitorRegistry
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.HomeStorage
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.StorageSummary
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.ProductTheme
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import app.pwhs.universalinstaller.presentation.product.productColorScheme
import app.pwhs.universalinstaller.state.DevicePackageFiles
import app.pwhs.universalinstaller.state.InstallerJournal
import app.pwhs.universalinstaller.state.ProductViewModel
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue

class ProductHomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstLaunchAndReturningUsersSeeTheSameHome() {
        val preferences = compose.activity.getPreferences(Context.MODE_PRIVATE)
        val key = "welcome_seen"
        val previouslySet = preferences.contains(key)
        val previousValue = preferences.getBoolean(key, false)
        try {
            for (firstLaunch in listOf(true, false)) {
                val edit = preferences.edit()
                if (firstLaunch) edit.remove(key) else edit.putBoolean(key, true)
                check(edit.commit())
                compose.activityRule.scenario.recreate()
                homeTitle().assertIsDisplayed()
                for (heading in listOf(R.string.home_storage, R.string.product_recents)) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    text(heading).performScrollTo().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    val style = layouts.single().layoutInput.style
                    assertEquals(FontWeight.SemiBold, style.fontWeight)
                    assertEquals(20.sp, style.fontSize)
                }
                text(R.string.product_choose_file).assertDoesNotExist()
                text(R.string.home_browse_directory).performScrollTo().assertIsDisplayed().assertHasClickAction()
                text(R.string.home_browse_apps).performScrollTo().assertIsDisplayed().assertHasClickAction()
                val rate = compose.onNodeWithContentDescription("Rate us").assertIsDisplayed().assertHasClickAction()
                val settings = compose.onNodeWithContentDescription("Settings").assertIsDisplayed().assertHasClickAction()
                assertEquals(settings.fetchSemanticsNode().boundsInRoot.center.y,
                    rate.fetchSemanticsNode().boundsInRoot.center.y, 1f)
                val root = compose.onRoot()
                val bounds = root.fetchSemanticsNode().boundsInRoot
                val pixels = root.captureToImage().toPixelMap()
                with(compose.density) {
                    for (button in listOf(rate, settings)) {
                        val center = button.fetchSemanticsNode().boundsInRoot.center - bounds.topLeft
                        val x = center.x.roundToInt()
                        val header = pixels[x, (center.y - 22.dp.toPx()).roundToInt()]
                        val besideIcon = pixels[x, (center.y - 14.dp.toPx()).roundToInt()]
                        assertEquals(header, besideIcon)
                    }
                    val starCenter = rate.fetchSemanticsNode().boundsInRoot.center - bounds.topLeft
                    val starX = starCenter.x.roundToInt()
                    val starY = starCenter.y.roundToInt()
                    assertEquals(pixels[starX, (starCenter.y - 14.dp.toPx()).roundToInt()], pixels[starX, starY])
                }
                compose.onNodeWithContentDescription("Share").assertDoesNotExist()
                text(R.string.product_help).assertDoesNotExist()
            }
        } finally {
            val edit = preferences.edit()
            if (previouslySet) edit.putBoolean(key, previousValue) else edit.remove(key)
            check(edit.commit())
        }
    }

    @Test
    fun browseAppsShortcutOpensAppsTab() {
        text(R.string.home_browse_apps).performScrollTo().performClick()
        compose.onNode(hasText("Apps") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()
    }

    @Test
    fun browseDirectoryHeaderBackReturnsToHome() {
        assumeTrue(DevicePackageFiles.enabled)
        compose.waitUntil(timeoutMillis = 5_000) { homeTitle().isDisplayed() }
        text(R.string.home_browse_directory).performScrollTo().performClick()
        val directory = text(R.string.picker_directory_title)
        compose.waitUntil(timeoutMillis = 5_000) { directory.isDisplayed() }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.product_back)).performClick()

        homeTitle().assertIsDisplayed()
        directory.assertDoesNotExist()
    }

    @Test
    fun recentDownloadsViewAllSelectsApksTab() {
        var action: ProductAction? = null
        val file = ProductFile("download", "Example.apk", "APK", 100L, 0L)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(ProductPage.Home(recent = listOf(file)), onAction = { action = it }) }
            }
        }
        text(R.string.product_see_all_files).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(ProductAction.SelectTab(ProductTab.Apks), action) }
    }

    @Test
    fun installerFilesGrantAccessOpensApksPermissions() {
        assumeTrue(DevicePackageFiles.enabled && !DevicePackageFiles.hasAccess(compose.activity))
        compose.onNodeWithText("No access").assertDoesNotExist()
        compose.onAllNodesWithText(compose.activity.getString(R.string.home_grant_access))[0].performScrollTo().performClick()
        compose.onNode(hasText("APKs") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()
        text(R.string.apps_permissions_title).performScrollTo().assertIsDisplayed()
        text(R.string.device_access_title).performScrollTo().assertIsDisplayed()
        text(R.string.install_access_title).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun recentDownloadsCentersItsAccessPromptAndOpensApksPermissions() {
        assumeTrue(DevicePackageFiles.enabled && !DevicePackageFiles.hasAccess(compose.activity))
        val message = text(R.string.home_downloads_allow_access).performScrollTo().assertIsDisplayed()
        val section = text(R.string.product_recents).fetchSemanticsNode().boundsInRoot
        val grant = compose.onAllNodesWithText(compose.activity.getString(R.string.home_grant_access))[1]
            .performScrollTo().assertIsDisplayed()
        assertEquals(section.center.x, message.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        assertEquals(section.center.x, grant.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        grant.performClick()
        compose.onNode(hasText("APKs") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()
        text(R.string.device_access_title).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun browseAppsSkipsPermissionsWhenBothAreOff() {
        val context = compose.activity
        assumeTrue(DevicePackageFiles.enabled && !DevicePackageFiles.hasAccess(context) &&
            !context.packageManager.canRequestPackageInstalls())
        text(R.string.home_browse_apps).performScrollTo().performClick()
        compose.onNode(hasText("Apps") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertExists()
        text(R.string.apps_permissions_title).assertDoesNotExist()
        text(R.string.install_access_title).assertDoesNotExist()
    }

    @Test
    fun homeShowsScanningWhileInstallerTotalsArePending() {
        val summary = mutableStateOf<StorageSummary?>(null)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(ProductPage.Home(storage = HomeStorage(
                        installed = StorageSummary(2, 1_000_000L), installers = summary.value,
                    )), onAction = {})
                }
            }
        }
        text(R.string.home_storage_scanning).assertIsDisplayed()
        text(R.string.home_storage_loading).assertDoesNotExist()
        compose.runOnIdle { summary.value = StorageSummary(4, 2_000_000L) }
        text(R.string.home_storage_scanning).assertDoesNotExist()
        compose.onNodeWithText("4").assertIsDisplayed()
    }

    @Test
    fun homeShowsStorageForVisibleAppsAndInstallers() {
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(ProductPage.Home(storage = HomeStorage(
                        installed = StorageSummary(2, 1_000_000L),
                        installers = StorageSummary(4, 2_000_000L),
                        largestApp = ProductFile("large", "Pocket Reader", "", 800_000L, 0L),
                    )), onAction = {})
                }
            }
        }
        text(R.string.home_storage).performScrollTo().assertIsDisplayed()
        text(R.string.home_installed_files).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Pocket Reader", substring = true).performScrollTo().assertIsDisplayed()
        text(R.string.home_installer_downloads).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("4").performScrollTo().assertIsDisplayed()
        text(R.string.home_grant_access).assertDoesNotExist()
    }

    @Test
    fun largestAppCardKeepsItsSpaceWhenAppDataArrives() {
        val largest = mutableStateOf<ProductFile?>(null)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    ProductScreen(ProductPage.Home(storage = HomeStorage(
                        installed = StorageSummary(1, 800_000L),
                        installers = StorageSummary(4, 2_000_000L),
                        largestApp = largest.value,
                    )), onAction = {})
                }
            }
        }
        text(R.string.home_largest_app).assertIsDisplayed()
        val browse = text(R.string.home_browse_apps).assertIsDisplayed()
        val before = browse.fetchSemanticsNode().boundsInRoot.top
        val name = "Pocket Reader International Edition with a particularly long app name"
        compose.runOnIdle { largest.value = ProductFile("large", name, "", 800_000L, 0L) }
        compose.onNodeWithText(name).assertIsDisplayed()
        assertEquals(before, browse.fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test
    fun homeShowsBottomTabsAndCanOpenHistoryDirectly() {
        compose.waitUntil(timeoutMillis = 5_000) {
            val title = compose.activity.getString(R.string.family_tab_home)
            compose.onAllNodes(hasText(title) and !hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        val heading = homeTitle().assertIsDisplayed()
        val home = homeTab().assertIsDisplayed().assertIsSelected()
        val apks = text(R.string.product_apks).assertIsDisplayed().assertIsNotSelected()
        val apps = text(R.string.product_apps).assertIsDisplayed().assertIsNotSelected()
        val history = text(R.string.family_tab_history).assertIsDisplayed().assertIsNotSelected()
        compose.onAllNodesWithText(compose.activity.getString(R.string.product_apps)).assertCountEquals(1)
        homeTitle().assertIsDisplayed()
        val headingBottom = heading.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(listOf(home, apks, apps, history).all { it.fetchSemanticsNode().boundsInRoot.top > headingBottom })
        assertTrue(apks.fetchSemanticsNode().boundsInRoot.center.x < apps.fetchSemanticsNode().boundsInRoot.center.x)

        apks.performClick()
        compose.onNode(hasText("APKs") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()

        home.performClick()
        heading.assertIsDisplayed()
        history.performClick()
        compose.onNode(hasText("History") and !hasClickAction()).assertIsDisplayed()
        home.performClick()
        text(R.string.product_recents).assertIsDisplayed()
    }

    @Test
    fun tabHeadersHaveMatchingVisibleIconHeights() {
        compose.waitUntil(timeoutMillis = 5_000) { homeTitle().isDisplayed() }
        val pages = listOf(
            ProductTab.Home to ProductPage.Home(),
            ProductTab.Apks to ProductPage.Files(emptyList(), tab = ProductTab.Apks),
            ProductTab.Files to ProductPage.Files(emptyList(), tab = ProductTab.Files),
            ProductTab.History to ProductPage.History(emptyList()),
        )
        val ink = productColorScheme(darkTheme = false).onPrimaryContainer
        val heights = pages.associate { (tab, page) ->
            compose.runOnUiThread {
                compose.activity.setContent { PureAppsTheme(darkTheme = false) { ProductScreen(page, {}) } }
            }
            val heading = compose.onNode(hasText(compose.activity.getString(tab.title)) and !hasClickAction())
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val root = compose.onRoot()
            val relativeHeading = heading.translate(-root.fetchSemanticsNode().boundsInRoot.topLeft)
            val pixels = root.captureToImage().toPixelMap()
            val iconLeft = with(compose.density) { (relativeHeading.left - 28.dp.toPx()).roundToInt() }
            val rows = (relativeHeading.top.roundToInt() until relativeHeading.bottom.roundToInt()).filter { y ->
                (iconLeft until relativeHeading.left.roundToInt()).any { x -> pixels[x, y] == ink }
            }
            assertTrue("The ${tab.name} header icon is visible", rows.isNotEmpty())
            tab to rows.last() - rows.first() + 1
        }
        val tolerance = with(compose.density) { 1.dp.toPx() }
        assertTrue("Header icon heights: $heights", heights.values.max() - heights.values.min() <= tolerance)
    }

    @Test
    fun openingTheLibraryKeepsHomeAvailableAfterRecreation() {
        text(R.string.product_apps).performClick()
        compose.onNodeWithText("History").performClick()
        compose.onNode(hasText("History") and !hasClickAction()).assertIsDisplayed()
        homeTab().performClick()
        homeTitle().assertIsDisplayed()
        text(R.string.product_recents).performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithContentDescription("Rate us").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
        text(R.string.product_recents).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeAndSettingsOnlyOpenGooglePlayAfterRatingConfirmation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intents = IntentMonitorRegistry.getInstance()
        val opening = AtomicReference<Intent>()
        val callback = IntentCallback { intent ->
            if (intent?.data?.host == "play.google.com") opening.compareAndSet(null, Intent(intent))
        }
        val filter = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addDataAuthority("play.google.com", null)
        }
        val monitor = instrumentation.addMonitor(filter, null, true)
        intents.addIntentCallback(callback)
        try {
            val dialog = hasAnyAncestor(isDialog())
            val title = compose.onNode(hasText("Rate PureApps Installer") and dialog)
            val confirm = compose.onNode(hasText("Rate us") and dialog)
            fun assertRating(openRating: () -> Unit) {
                openRating()
                title.assertIsDisplayed()
                compose.onNode(hasText("Not now") and dialog).performClick()
                compose.onNode(isDialog()).assertDoesNotExist()
                assertEquals(null, opening.get())

                openRating()
                title.assertIsDisplayed()
                confirm.performClick()
                compose.waitUntil { opening.get() != null }
                val intent = checkNotNull(opening.getAndSet(null))
                assertEquals(Intent.ACTION_VIEW, intent.action)
                assertEquals("com.android.vending", intent.`package`)
                assertEquals("/store/apps/details", intent.data?.path)
                assertEquals(BuildConfig.APPLICATION_ID.removeSuffix(".debug"), intent.data?.getQueryParameter("id"))
                compose.onNode(isDialog()).assertDoesNotExist()
            }

            val rate = compose.onNodeWithContentDescription("Rate us")
            compose.waitUntil(timeoutMillis = 5_000) { rate.isDisplayed() }
            assertRating { rate.performClick() }
            compose.onNodeWithContentDescription("Settings").performClick()
            assertRating { compose.onNode(hasText("Rate") and !dialog).performScrollTo().performClick() }
        } finally {
            intents.removeIntentCallback(callback)
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun ratingTitleFitsOnOneLineWithLargeText() {
        compose.runOnUiThread {
            compose.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
                    PureAppsTheme {
                        ProductScreen(ProductPage.Settings(ProductTheme.System, "1.6.1-dev"), onAction = {})
                    }
                }
            }
        }
        text(R.string.product_settings_rate).performScrollTo().performClick()
        val layouts = mutableListOf<TextLayoutResult>()
        text(R.string.product_rate_title).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertTrue(layout.layoutInput.style.fontSize.value <= 20f)
        assertFalse(layout.hasVisualOverflow)
        assertFalse(layout.isLineEllipsized(0))
    }

    @Test
    fun settingsSharesThePlayStoreListingThroughAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intents = IntentMonitorRegistry.getInstance()
        val chooser = AtomicReference<Intent>()
        val callback = IntentCallback { intent ->
            if (intent?.action == Intent.ACTION_CHOOSER) chooser.compareAndSet(null, Intent(intent))
        }
        val monitor = instrumentation.addMonitor(IntentFilter(Intent.ACTION_CHOOSER), null, true)
        intents.addIntentCallback(callback)
        try {
            compose.onNodeWithContentDescription("Settings").performClick()
            text(R.string.product_settings_share).performScrollTo().performClick()
            compose.waitUntil { chooser.get() != null }
            val share = checkNotNull(IntentCompat.getParcelableExtra(
                checkNotNull(chooser.get()), Intent.EXTRA_INTENT, Intent::class.java,
            ))
            val appName = compose.activity.getString(R.string.product_name)
            val listingId = BuildConfig.APPLICATION_ID.removeSuffix(".debug")
            assertEquals(Intent.ACTION_SEND, share.action)
            assertEquals("text/plain", share.type)
            assertEquals(appName, share.getStringExtra(Intent.EXTRA_TITLE))
            assertEquals(
                "Try $appName to install APK and XAPK files.\n\nhttps://play.google.com/store/apps/details?id=$listingId\n\nShared via $appName",
                share.getStringExtra(Intent.EXTRA_TEXT),
            )
        } finally {
            intents.removeIntentCallback(callback)
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun appDetailsSharesTheOriginalApkWithAnAttributedCaption() {
        val activity = compose.activity
        assumeTrue(DevicePackageFiles.hasAccess(activity))
        val folder = File(DevicePackageFiles.primaryStorage, "00Share-${UUID.randomUUID()}")
        check(folder.mkdir())
        val fileName = "Share sample.apk"
        val fixture = File(activity.applicationInfo.sourceDir).copyTo(File(folder, fileName))
        val uri = DevicePackageFiles.uri(activity, fixture.canonicalFile)
        val appLabel = activity.applicationInfo.loadLabel(activity.packageManager)
        val appName = activity.getString(R.string.product_name)
        lateinit var model: ProductViewModel
        compose.runOnUiThread { model = ViewModelProvider(activity)[ProductViewModel::class.java] }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intents = IntentMonitorRegistry.getInstance()
        val chooser = AtomicReference<Intent>()
        val callback = IntentCallback { intent ->
            if (intent?.action == Intent.ACTION_CHOOSER) chooser.compareAndSet(null, Intent(intent))
        }
        val monitor = instrumentation.addMonitor(IntentFilter(Intent.ACTION_CHOOSER), null, true)
        intents.addIntentCallback(callback)
        try {
            text(R.string.home_browse_directory).performScrollTo().performClick()
            compose.onNodeWithText(folder.name).performClick()
            compose.onNodeWithText(fileName).performClick()
            compose.waitUntil(timeoutMillis = 15_000) {
                val review = model.page.value as? ProductPage.Review
                review?.inspecting == false && review.packageReview.canShare
            }
            compose.onNodeWithContentDescription("Share original").performClick()
            compose.waitUntil { chooser.get() != null }
            val share = checkNotNull(IntentCompat.getParcelableExtra(
                checkNotNull(chooser.get()), Intent.EXTRA_INTENT, Intent::class.java,
            ))
            assertEquals(Intent.ACTION_SEND, share.action)
            assertEquals("application/vnd.android.package-archive", share.type)
            assertEquals(uri, IntentCompat.getParcelableExtra(share, Intent.EXTRA_STREAM, Uri::class.java))
            assertEquals(uri, share.clipData?.getItemAt(0)?.uri)
            assertTrue(share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals("$appLabel\n\nAttached APK: $fileName\n\nShared via $appName", share.getStringExtra(Intent.EXTRA_TEXT))
        } finally {
            intents.removeIntentCallback(callback)
            instrumentation.removeMonitor(monitor)
            folder.deleteRecursively()
            runBlocking {
                InstallerJournal(activity.application).edit { state -> state.copy(files = state.files.filterNot { it.uri == uri.toString() }) }
            }
        }
    }

    @Test
    fun feedbackOpensEmailChooserWithInstallerAddress() {
        compose.onNodeWithContentDescription("Settings").performClick()

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intents = IntentMonitorRegistry.getInstance()
        val chooser = AtomicReference<Intent>()
        val callback = IntentCallback { intent ->
            if (intent?.action == Intent.ACTION_CHOOSER) chooser.compareAndSet(null, Intent(intent))
        }
        val monitor = instrumentation.addMonitor(IntentFilter(Intent.ACTION_CHOOSER), null, true)
        intents.addIntentCallback(callback)
        try {
            text(R.string.product_settings_feedback).performScrollTo().performClick()
            compose.waitUntil { chooser.get() != null }
            val email = checkNotNull(IntentCompat.getParcelableExtra(
                checkNotNull(chooser.get()), Intent.EXTRA_INTENT, Intent::class.java,
            ))
            assertEquals(Intent.ACTION_SENDTO, email.action)
            assertEquals("mailto", email.data?.scheme)
            assertEquals("installer@pureapps.com", email.data?.schemeSpecificPart)
            text(R.string.product_settings_appearance).performScrollTo().assertIsDisplayed()
        } finally {
            intents.removeIntentCallback(callback)
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun settingsHelpDisclosesOneAnswerAndReturnsToSettings() {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.product_settings)).performClick()
        text(R.string.product_help).performScrollTo().performClick()
        text(R.string.help_quick_title).assertIsDisplayed()
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val groups = listOf(
            R.string.help_section_packages to R.string.product_help_formats_title,
            R.string.help_section_installation to R.string.library_help_permission_title,
            R.string.help_section_library to R.string.library_help_access_title,
        )
        for ((title, firstQuestion) in groups) {
            val header = text(title).performScrollTo().assert(heading).captureToImage().toPixelMap()
            val row = text(firstQuestion).performScrollTo().captureToImage().toPixelMap()
            assertEquals(row.width, header.width)
            assertTrue(header[header.width - 6, header.height / 2] != row[row.width - 6, row.height / 2])
        }
        val expanded = disclosureState(R.string.flow_expanded)
        val collapsed = disclosureState(R.string.flow_collapsed)
        compose.onAllNodes(expanded).assertCountEquals(0)
        val formats = text(R.string.product_help_formats_title)
        val splits = text(R.string.help_splits_title)
        formats.performScrollTo().assert(collapsed).performTouchInput { click() }
        text(R.string.product_help_formats).performScrollTo().assertIsDisplayed()
        splits.performScrollTo().performClick()
        formats.assert(collapsed)
        text(R.string.product_help_formats).assertDoesNotExist()
        splits.assert(expanded)
        text(R.string.help_splits).performScrollTo().assertIsDisplayed()

        compose.activityRule.scenario.recreate()
        splits.performScrollTo().assert(expanded)
        text(R.string.help_splits).performScrollTo().assertIsDisplayed()
        splits.performScrollTo().performClick()
        splits.assert(collapsed)
        text(R.string.help_splits).assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        text(R.string.product_settings_appearance).assertIsDisplayed()
    }

    @Test
    fun homeOmitsHelpAndSettingsOffersIt() {
        text(R.string.product_recents).assertIsDisplayed()
        text(R.string.product_help).assertDoesNotExist()

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.product_settings)).performClick()
        text(R.string.product_apps).assertDoesNotExist()
        text(R.string.family_tab_history).assertDoesNotExist()
        compose.onNodeWithText("pureapps.com").assertDoesNotExist()
        val showInstalled = text(R.string.product_show_installed_apps).assertIsDisplayed().assertHasClickAction()
        val appearance = text(R.string.product_settings_appearance).fetchSemanticsNode().boundsInRoot
        val installedBounds = showInstalled.fetchSemanticsNode().boundsInRoot
        val help = text(R.string.product_help).performScrollTo().assertHasClickAction()
        val helpBounds = help.fetchSemanticsNode().boundsInRoot
        assertEquals(appearance.left, installedBounds.left, 1f)
        assertEquals(installedBounds.left, helpBounds.left, 1f)
        assertEquals(installedBounds.right, helpBounds.right, 1f)
        compose.onNodeWithText("Feedback").performScrollTo()
        val actionRows = listOf("Rate", "Share", "Help", "Feedback").map { label ->
            compose.onNodeWithText(label).assertHasClickAction().fetchSemanticsNode().boundsInRoot
        }
        actionRows.zipWithNext().forEach { (above, below) ->
            assertEquals(above.bottom, below.top, 1f)
            assertEquals(above.left, below.left, 1f)
            assertEquals(above.right, below.right, 1f)
        }
        text(R.string.product_terms).performScrollTo().assertIsDisplayed()
        help.performScrollTo().performClick()
        text(R.string.help_quick_title).assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        text(R.string.product_settings_appearance).performScrollTo().assertIsDisplayed()
    }

    private fun text(@StringRes label: Int) = compose.onNodeWithText(compose.activity.getString(label))

    private fun homeTab() = compose.onNode(
        hasText(compose.activity.getString(R.string.family_tab_home)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
    )

    private fun homeTitle() = compose.onNode(
        hasText(compose.activity.getString(R.string.family_tab_home)) and !hasClickAction(),
    )

    private fun disclosureState(@StringRes label: Int) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, compose.activity.getString(label))
}

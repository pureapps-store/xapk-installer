package app.pwhs.universalinstaller

import android.content.ClipboardManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductAssets
import app.pwhs.universalinstaller.presentation.product.ProductHistoryEntry
import app.pwhs.universalinstaller.presentation.product.ProductOutcome
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.presentation.product.ProductRelation
import app.pwhs.universalinstaller.presentation.product.ProductResult
import app.pwhs.universalinstaller.presentation.product.ProductReview
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.transfer.TransferState
import app.pwhs.universalinstaller.transfer.TransferPhase
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import app.pwhs.universalinstaller.presentation.product.encodeHistoryIcon
import app.pwhs.universalinstaller.presentation.product.productColorScheme
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class ProductFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val actions = mutableListOf<ProductAction>()
    private val review = ProductReview(
        appLabel = "Pocket Notes",
        fileName = "Pocket Notes.xapk",
        packageName = "com.example.installer.fixture",
        format = "XAPK",
        sizeBytes = 128_000,
    )

    @Test
    fun appDetailsShowAPlayStoreIconBesideShareForKnownPackages() {
        val store = compose.onNodeWithContentDescription("View on Play Store")
        val share = compose.onNodeWithContentDescription("Share original")
        display(ProductPage.Review(review.copy(canShare = true)), Modifier.width(320.dp))
        val storeBounds = store.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val shareBounds = share.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(storeBounds.right <= shareBounds.left)
        assertEquals(shareBounds.center.y, storeBounds.center.y, 1f)
        compose.onNodeWithText("View on Play Store").assertDoesNotExist()
        store.performClick()
        share.performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ViewOnPlayStore, ProductAction.ShareReviewedFile), actions) }

        display(ProductPage.Review(review.copy(installedOnDevice = true, installedOnly = true)))
        store.assertIsDisplayed()
        share.assertDoesNotExist()

        display(ProductPage.Review(review.copy(installedOnDevice = true, installedOnly = true, installSource = AppInstallSource.GooglePlay)))
        val shareLink = compose.onNodeWithContentDescription("Share Google Play link")
        assertTrue(store.fetchSemanticsNode().boundsInRoot.right <= shareLink.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left)
        shareLink.performClick()
        compose.runOnIdle { assertEquals(ProductAction.ShareReviewedFile, actions.last()) }

        val playArchive = review.copy(
            installedOnDevice = true, canShare = true, installSource = AppInstallSource.GooglePlay,
        )
        for (inspecting in listOf(true, false)) {
            display(ProductPage.Review(playArchive, inspecting = inspecting))
            shareLink.assertIsDisplayed().assertIsEnabled()
            share.assertDoesNotExist()
        }

        display(ProductPage.Review(review.copy(packageName = null, canShare = true)))
        store.assertDoesNotExist()
        share.assertIsDisplayed()
        display(ProductPage.Review(review.copy(canShare = true), inspecting = true))
        store.assertIsDisplayed().assertIsEnabled()
        share.assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun emptyHistoryShowsItsMessageInTheCenter() {
        display(ProductPage.History(emptyList()), Modifier.width(320.dp))

        val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val heading = compose.onNode(hasText("History") and !tabRole).fetchSemanticsNode().boundsInRoot
        val tab = compose.onNode(hasText("History") and tabRole).fetchSemanticsNode().boundsInRoot
        val message = compose.onNodeWithText("No history yet")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val home = compose.onNode(hasText("Home") and tabRole).fetchSemanticsNode().boundsInRoot
        with(compose.density) {
            assertEquals((home.center.x + tab.center.x) / 2f, message.center.x, 2.dp.toPx())
            assertEquals("The empty message should sit near the center between the heading and tabs",
                (heading.bottom + tab.top) / 2f, message.center.y, 32.dp.toPx())
        }
    }

    @Test
    fun historyShowsUninstallsAlongsideInstallsWithoutFilenames() {
        display(ProductPage.History(listOf(
            ProductHistoryEntry("removed", "Weather", 1_700_000_000_000L, ProductOutcome.Uninstalled),
            ProductHistoryEntry("apk", "Pocket Notes", 1_700_000_000_000L, ProductOutcome.Installed,
                fileName = "pocket-notes.apk"),
            ProductHistoryEntry("xapk", "Trail Maps", 1_700_000_000_000L, ProductOutcome.Canceled,
                fileName = "trail-maps.xapk", version = "2.0"),
        )))

        compose.onNodeWithText("Weather").assertIsDisplayed()
        compose.onNodeWithText("App uninstalled").assertIsDisplayed()
        compose.onNodeWithText("Pocket Notes").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Trail Maps 2.0").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        compose.onNodeWithText("App installed").assertIsDisplayed()
        compose.onNodeWithText("Installation canceled").assertIsDisplayed()
        compose.onNodeWithText("pocket-notes.apk").assertDoesNotExist()
        compose.onNodeWithText("trail-maps.xapk").assertDoesNotExist()
        compose.onNodeWithText("Version 2.0").assertDoesNotExist()
    }

    @Test
    fun historyWrapsLongAppNamesBeforeTheVersion() {
        val name = "Pocket Notes International"
        val version = "12.7.3"
        val label = "$name $version"
        val longerName = "$name Edition for Android"
        val longerLabel = "$longerName $version"
        display(ProductPage.History(listOf(
            ProductHistoryEntry("long-name", name, 1_700_000_000_000L, ProductOutcome.Installed, version = version),
            ProductHistoryEntry("longer-name", longerName, 1_700_000_000_000L, ProductOutcome.Installed, version = version),
        )), Modifier.width(320.dp))

        fun titleLayout(title: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(title).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }
        val layout = titleLayout(label)
        assertEquals(2, layout.lineCount)
        assertTrue(!layout.hasVisualOverflow)
        assertEquals(1, layout.getLineForOffset(name.lastIndex))
        assertEquals(1, layout.getLineForOffset(label.lastIndex))
        assertEquals(label.length, layout.getLineEnd(1, visibleEnd = true))
        val longerLayout = titleLayout(longerLabel)
        assertTrue(longerLayout.lineCount > 2)
        assertTrue(!longerLayout.hasVisualOverflow)
        assertEquals(longerLabel.length, longerLayout.getLineEnd(longerLayout.lineCount - 1, visibleEnd = true))
    }

    @Test
    fun historyDividerRunsFromTheAppNameToTheEndOfTheTime() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val timestamp = GregorianCalendar(2026, Calendar.DECEMBER, 2, 13, 12).timeInMillis
        val page = ProductPage.History(listOf(
            ProductHistoryEntry("first", "Pocket Notes", timestamp, ProductOutcome.Canceled, canRetry = true),
            ProductHistoryEntry("second", "Trail Maps", timestamp - 60_000, ProductOutcome.Uninstalled),
        ))
        val timeText = android.text.format.DateFormat.getTimeFormat(compose.activity).format(Date(timestamp))
        var lineColor = Color.Unspecified
        for ((dark, fontScale) in listOf(false to 1f, true to 1.6f)) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                        PureAppsTheme(darkTheme = dark) {
                            val color = MaterialTheme.colorScheme.outlineVariant
                            SideEffect { lineColor = color }
                            ProductScreen(page, {}, Modifier.width(320.dp))
                        }
                    }
                }
            }
            val title = compose.onNodeWithText("Pocket Notes").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val retry = compose.onNodeWithText("Review again").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val time = compose.onNodeWithText(timeText).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val nextTitle = compose.onNodeWithText("Trail Maps").fetchSemanticsNode().boundsInRoot
            val root = compose.onRoot()
            val bounds = root.fetchSemanticsNode().boundsInRoot
            val pixels = root.captureOnDevice().toPixelMap()
            val from = (maxOf(retry.bottom, time.bottom) - bounds.top).roundToInt()
            val until = (nextTitle.top - bounds.top).roundToInt()
            val (dividerY, divider) = (from until until).map { y ->
                y to (0 until pixels.width).filter { x -> pixels[x, y].toArgb() == lineColor.toArgb() }
            }.maxBy { it.second.size }

            assertTrue("The divider should be visible between history entries", divider.isNotEmpty())
            assertEquals("Divider start", title.left - bounds.left, divider.first().toFloat(), 2f)
            assertEquals("Divider end", time.right - bounds.left, divider.last() + 1f, 2f)
            // The button contributes 4 dp below its visible bounds and the row adds 8 dp.
            assertEquals("Gap below Review again", with(compose.density) { 12.dp.toPx() }, (dividerY - from).toFloat(), 2f)
        }
    }

    @Test
    fun historyShowsTheSavedAppLogoAfterUninstall() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val icon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.MAGENTA) }
        val savedIcon = checkNotNull(encodeHistoryIcon(icon.asImageBitmap()))
        display(ProductPage.History(listOf(
            ProductHistoryEntry("removed", "Weather", 1_700_000_000_000L, ProductOutcome.Uninstalled,
                version = "7.1.1", iconPng = savedIcon),
        )), Modifier.width(320.dp))

        val name = compose.onNodeWithText("Weather 7.1.1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val status = compose.onNodeWithText("App uninstalled").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot()
        val bounds = root.fetchSemanticsNode().boundsInRoot
        val x = with(compose.density) { (name.left - bounds.left - 29.dp.toPx()).roundToInt() }
        val y = ((name.top + status.bottom) / 2f - bounds.top).roundToInt()
        compose.waitUntil(timeoutMillis = 5_000) {
            root.captureOnDevice().toPixelMap()[x, y].toArgb() == android.graphics.Color.MAGENTA
        }
    }

    @Test
    fun installationHistoryCentersTheStatusIconBesideTheWholeEntry() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        display(ProductPage.History(listOf(
            ProductHistoryEntry("xapk", "Trail Maps", 1_700_000_000_000L, ProductOutcome.Canceled,
                canRetry = true, fileName = "trail-maps.xapk"),
        )))

        val title = compose.onNodeWithText("Trail Maps").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val retry = compose.onNodeWithText("Review again").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot()
        val bounds = root.fetchSemanticsNode().boundsInRoot
        val pixels = root.captureOnDevice().toPixelMap()
        with(compose.density) {
            val iconX = (title.left - bounds.left - 29.dp.toPx()).roundToInt()
            val backgroundX = iconX - 21.dp.roundToPx()
            val top = (title.top - bounds.top).roundToInt()
            val bottom = (retry.bottom - bounds.top).roundToInt()
            val iconRows = (top until bottom).filter { y -> pixels[iconX, y] != pixels[backgroundX, y] }
            assertTrue("The entry should show a status icon", iconRows.isNotEmpty())
            assertEquals("The icon should center beside the full entry",
                (top + bottom - 1) / 2f, (iconRows.first() + iconRows.last()) / 2f, 4.dp.toPx())
        }
    }

    @Test
    fun uninstalledReviewShortensItsFilenameAndOpensTheFullNameOnTap() {
        for (format in listOf("APK", "XAPK")) {
            val filename = "com.example.notes.international.release-arm64-v8a.version-2026.12.02.${format.lowercase()}"
            display(ProductPage.Review(review.copy(fileName = filename, format = format)), Modifier.width(320.dp))
            val title = reviewHeading(filename).assertIsDisplayed().assertHasClickAction()
            val layouts = mutableListOf<TextLayoutResult>()
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertEquals(TextOverflow.MiddleEllipsis, layout.layoutInput.overflow)
            assertTrue(layout.isLineEllipsized(0) ||
                (android.os.Build.VERSION.SDK_INT < 35 && layout.multiParagraph.intrinsics.maxIntrinsicWidth > layout.size.width))

            title.performClick()
            compose.onNode(hasText(filename) and hasAnyAncestor(isDialog())).assertIsDisplayed()
            compose.onNodeWithText("Done").performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
        }
        display(ProductPage.Review(review.copy(installedOnDevice = true), inspecting = true))
        reviewHeading(review.appLabel).assertIsDisplayed().assertHasNoClickAction()
        display(ProductPage.Review(review.copy(relation = ProductRelation.Update)))
        reviewHeading(review.appLabel).assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun reviewShowsApkXapkAndApkmIconsWithoutABackground() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        for (format in listOf("APK", "XAPK", "APKM")) {
            display(ProductPage.Review(review.copy(format = format)))
            val root = compose.onRoot()
            val rootBounds = root.fetchSemanticsNode().boundsInRoot
            val title = reviewHeading(review.fileName).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val pixels = root.captureOnDevice().toPixelMap()
            with(compose.density) {
                val left = (title.left - rootBounds.left - 68.dp.toPx()).roundToInt()
                val centerY = (title.center.y - rootBounds.top).roundToInt()
                val margin = 4.dp.roundToPx()
                val background = pixels[left - margin, centerY]
                assertEquals("The $format icon should have no background", background, pixels[left + margin, centerY])
                val centerX = left + 26.dp.roundToPx()
                val artwork = 12.dp.roundToPx()
                assertTrue("The $format artwork should remain visible", (centerX - artwork..centerX + artwork).any { x ->
                    (centerY - artwork..centerY + artwork).any { y -> pixels[x, y] != background }
                })
            }
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun reviewShowsTheFilenameInAlwaysVisibleTechnicalDetails() {
        val location = "${Environment.getExternalStorageDirectory().path}/Download/Archive"
        val packageName = "com.example.pureapps.preview.unitconverter"
        val fingerprint = "0123456789abcdef".repeat(4)
        display(ProductPage.Review(review.copy(
            fileName = "abc.apk", packageName = packageName, format = "APK", fileLocation = location,
            signerFingerprints = listOf(fingerprint),
        )))
        reviewHeading("abc.apk").assertIsDisplayed()
        val heading = compose.onNodeWithText("Technical details").performScrollTo().assertHasNoClickAction()
            .fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("File name").performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(label.left, heading.left)
        val value = filenameDetail("abc.apk").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("File name and its value should share a row", label.top < value.bottom && value.top < label.bottom)
        assertTrue("The value should be to the right of its label", label.right <= value.left)
        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Internal storage › Download").performScrollTo().assertIsDisplayed()
        val packageId = compose.onNodeWithText(packageName).performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val packageLabel = compose.onNodeWithText("Package ID").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(packageLabel.left, packageId.left)
        assertTrue(packageLabel.bottom <= packageId.top)
        compose.onNodeWithText(fingerprint).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Open containing folder").assertDoesNotExist()
        compose.onNodeWithText("Archive").performScrollTo().performClick()
        compose.onNodeWithText(location).assertIsDisplayed()
        compose.onNodeWithText("Copy path").performClick()
        compose.onNodeWithText(location).assertDoesNotExist()
        compose.runOnIdle {
            val clip = compose.activity.getSystemService(ClipboardManager::class.java)?.primaryClip
            assertTrue("Copy path should copy the original location", clip?.getItemAt(0)?.text?.toString() == location)
        }
    }

    @Test
    fun technicalIdentifierValuesUseThePackageIdColorInBothThemes() {
        val fingerprint = "0123456789abcdef".repeat(4)
        for (dark in listOf(false, true)) {
            for ((filename, packageId) in listOf(
                "notes.xapk" to "com.notes",
                "Pocket Notes International Edition for Android.xapk" to "com.example.pureapps.preview.international.pocketnotes",
            )) {
                val page = ProductPage.Review(review.copy(
                    fileName = filename, packageName = packageId, signerFingerprints = listOf(fingerprint),
                ))
                compose.runOnUiThread {
                    compose.activity.setContent {
                        PureAppsTheme(darkTheme = dark) { ProductScreen(page, actions::add) }
                    }
                }
                val fields = listOf(filenameDetail(filename), compose.onNodeWithText(packageId), compose.onNodeWithText(fingerprint))
                for (field in fields) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    field.performScrollTo().assertIsDisplayed()
                        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    assertEquals(productColorScheme(dark).onSurface, layouts.single().layoutInput.style.color)
                }
            }
        }
    }

    @Test
    fun reviewShowsTheInstalledAppNameInTechnicalDetails() {
        display(ProductPage.Review(review.copy(
            appLabel = "Pocket Notes Beta",
            installedAppLabel = "Pocket Notes",
            fileName = "pocket-notes-beta.xapk",
            relation = ProductRelation.Update,
            fileLocation = "Downloads",
        )))

        compose.onNodeWithText("App name").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Pocket Notes").assertIsDisplayed()
        compose.onNodeWithText("File name").assertDoesNotExist()
        compose.onNodeWithText("pocket-notes-beta.xapk").assertDoesNotExist()
        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reviewKeepsLongAppNamesOnOneLine() {
        val appName = "International Pocket Notes Simulator"
        display(ProductPage.Review(review.copy(
            appLabel = appName, installedAppLabel = appName, relation = ProductRelation.Update,
        )), Modifier.width(360.dp))

        fun lineLayout(node: SemanticsNodeInteraction): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            node.assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }

        val title = reviewHeading(appName)
        val titleLayout = lineLayout(title)
        assertEquals(1, titleLayout.lineCount)
        assertTrue(titleLayout.isLineEllipsized(0) ||
                (android.os.Build.VERSION.SDK_INT < 35 && titleLayout.multiParagraph.intrinsics.maxIntrinsicWidth > titleLayout.size.width))
        title.performClick()
        compose.onNode(hasText(appName) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()

        val name = filenameDetail(appName).performScrollTo()
        val nameLayout = lineLayout(name)
        assertEquals(1, nameLayout.lineCount)
        assertTrue(!nameLayout.isLineEllipsized(0))
        val nameBounds = name.fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("App name").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(label.left, nameBounds.left)
        assertTrue(label.bottom <= nameBounds.top)
    }

    @Test
    fun reviewPlacesLongFilenamesBelowTheirLabel() {
        val filename = "com.example.notes.international.release.arm64-v8a.version-2026.12.02.xapk"
        display(ProductPage.Review(review.copy(fileName = filename)))

        val value = filenameDetail(filename).performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("File name").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(label.left, value.left)
        assertTrue("The filename should be on its own line below its label", label.bottom <= value.top)
    }

    @Test
    fun reviewPlacesPackageIdInlineOnlyWhenItFits() {
        val page = ProductPage.Review(review)
        display(page)

        val packageId = compose.onNodeWithText(checkNotNull(review.packageName)).performScrollTo().assertIsDisplayed()
        val packageLabel = compose.onNodeWithText("Package ID")
        val wideId = packageId.fetchSemanticsNode().boundsInRoot
        val wideLabel = packageLabel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(wideLabel.right <= wideId.left)
        assertTrue(wideLabel.top < wideId.bottom && wideId.top < wideLabel.bottom)

        display(page, Modifier.width(320.dp))

        packageId.performScrollTo().assertIsDisplayed()
        val narrowId = packageId.fetchSemanticsNode().boundsInRoot
        val narrowLabel = packageLabel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(narrowLabel.left, narrowId.left)
        assertTrue(narrowLabel.bottom <= narrowId.top)
    }

    @Test
    @Suppress("DEPRECATION")
    fun reviewLimitsTheFileLocationToTwoLines() {
        val root = Environment.getExternalStorageDirectory().path
        val parentFolders = listOf("Download", "Archived releases and backups", "Synthetic app packages")
        val parentPath = parentFolders.joinToString("/")
        val breadcrumb = (listOf("Internal storage") + parentFolders).joinToString(" › ")
        fun showLocation(name: String): String {
            val path = "$root/$parentPath/$name"
            display(ProductPage.Review(review.copy(fileLocation = path, canBrowseFileLocation = true)), Modifier.width(320.dp))
            return path
        }

        fun textLayout(text: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }

        showLocation("Documents")
        val parentLayout = textLayout(breadcrumb)
        assertEquals(1, parentLayout.lineCount)
        assertTrue(parentLayout.isLineEllipsized(0))
        assertEquals(1, textLayout("Documents").lineCount)

        val longFolder = "Archived Android app packages and documents from the previous device backup"
        val fullPath = showLocation(longFolder)
        assertEquals(2, textLayout(longFolder).lineCount)
        compose.onNodeWithText(breadcrumb).assertDoesNotExist()
        compose.onNodeWithText(longFolder).performClick()
        compose.onNode(hasText(fullPath) and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }

    @Test
    fun reviewOpensTheContainingFolderWhenItsLocationIsBrowsable() {
        display(ProductPage.Review(review.copy(fileLocation = "/storage/emulated/0/Download", canBrowseFileLocation = true)))
        compose.onNodeWithContentDescription("Open containing folder").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFileLocation), actions) }
    }

    @Test
    fun fileLocationIconStaysVisibleDuringInstallation() {
        val file = review.copy(fileLocation = "/storage/emulated/0/Download", canBrowseFileLocation = true)
        val folder = compose.onNodeWithContentDescription("Open containing folder")
        display(ProductPage.Review(file))
        folder.performScrollTo().assertIsDisplayed().assertIsEnabled()

        for (phase in listOf(ProductPhase.Preparing, ProductPhase.AwaitingConfirmation, ProductPhase.Installing)) {
            display(ProductPage.Progress(file.appLabel, phase, review = file))
            folder.performScrollTo().assertIsDisplayed().assertIsNotEnabled().performTouchInput { click() }
        }
        display(ProductPage.Result(ProductResult(ProductOutcome.Installed), review = file))
        folder.performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }

        display(ProductPage.Review(file.copy(relation = ProductRelation.Update)))
        folder.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFileLocation), actions) }
    }

    @Test
    fun reviewShowsVersionSizeAndroidRequirementAndFileDate() {
        display(ProductPage.Review(review.copy(version = "1.2.3", minSdk = 26)))
        val formattedSize = android.text.format.Formatter.formatFileSize(compose.activity, review.sizeBytes!!)
        listOf("Version", "1.2.3", "App size", formattedSize, "Requires", "Android 8.0+").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        val appName = reviewHeading(review.fileName).fetchSemanticsNode().boundsInRoot
        val logoCenter = appName.left - with(compose.density) { 42.dp.toPx() }
        for (text in listOf("Version", "1.2.3")) {
            val bounds = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(logoCenter, bounds.center.x, 1f)
        }
        compose.onNodeWithText("Minimum Android API").assertDoesNotExist()
        compose.onNodeWithText("Installed app minimum SDK").assertDoesNotExist()
        compose.onNodeWithText("Min SDK").assertDoesNotExist()
        compose.onNodeWithText("First installed").assertDoesNotExist()
        compose.onNodeWithText("Permissions").assertDoesNotExist()
        val fileDate = compose.onNodeWithText("File date")
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode()
        assertEquals(fileDate.size.width.toFloat(), fileDate.boundsInRoot.width)
    }

    @Test
    fun longVersionKeepsTheFactsInPlaceAndShowsItsFullValueOnTap() {
        val installed = review.copy(installedOnDevice = true, installedOnly = true, version = "2.0.4")
        val appSize = compose.onNodeWithText("App size", useUnmergedTree = true)
        display(ProductPage.Review(installed), Modifier.width(320.dp))
        val sizeBounds = appSize.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("2.0.4", useUnmergedTree = true).assertHasNoClickAction()

        val longVersion = "2.0.4-ForGoogleAndroidDevices"
        display(ProductPage.Review(installed.copy(version = longVersion)), Modifier.width(320.dp))
        assertEquals(sizeBounds, appSize.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        val version = compose.onNodeWithText(longVersion, useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        version.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertTrue(layouts.single().isLineEllipsized(0))
        compose.onNode(hasText("Version") and hasText(longVersion)).assertHasClickAction().performClick()
        compose.onNode(hasText(longVersion) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun reviewPlacesInstalledMinimumSdkAfterTheFileRequirement() {
        val modified = GregorianCalendar(2026, Calendar.DECEMBER, 2).timeInMillis
        display(ProductPage.Review(review.copy(
            minSdk = 28, installedMinSdk = 24, modifiedAtMillis = modified, relation = ProductRelation.Update,
        )))

        val requirement = compose.onNode(hasText("Requires") and hasText("Android 9+")).assertIsDisplayed()
        val sdkField = compose.onNode(hasText("Min SDK") and hasText("24")).performScrollTo()
        val date = compose.onNode(hasText("Last updated") and hasText("Dec 2, 2026"))
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val sdk = sdkField.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val requires = requirement.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val technicalDetails = compose.onNodeWithText("Technical details").fetchSemanticsNode().boundsInRoot
        assertEquals(date.top, sdk.top)
        assertTrue(requires.right <= sdk.left)
        assertTrue(sdk.right <= date.left)
        assertTrue(sdk.bottom <= technicalDetails.top)
        compose.onNodeWithText("Installed app minimum SDK").assertDoesNotExist()
    }

    @Test
    fun reviewScrollsHorizontallyToShowAdditionalFactsInTheSameRow() {
        val installed = GregorianCalendar(2026, Calendar.NOVEMBER, 30).timeInMillis
        val added = GregorianCalendar(2026, Calendar.DECEMBER, 1).timeInMillis
        display(ProductPage.Review(review.copy(
            addedAtMillis = added, installedMinSdk = 24, firstInstalledAtMillis = installed,
            relation = ProductRelation.Update,
        )))

        val summary = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val viewport = summary.fetchSemanticsNode().boundsInRoot
        assertEquals(screen.left, viewport.left, 1f)
        assertEquals(screen.right, viewport.right, 1f)
        val version = compose.onNodeWithText("Version").assertIsDisplayed()
        val sdk = compose.onNode(hasText("Min SDK") and hasText("24")).assertIsDisplayed()
        val rowTop = version.fetchSemanticsNode().boundsInRoot.top
        val sdkAtStart = sdk.fetchSemanticsNode()
        assertEquals(rowTop, sdkAtStart.boundsInRoot.top)
        val visibleFraction = sdkAtStart.boundsInRoot.width / sdkAtStart.size.width
        assertTrue("The trailing field should be partly visible", visibleFraction in 0.25f..0.75f)
        val firstInstalled = compose.onNode(hasText("First installed") and hasText("Nov 30, 2026"))
            .assertIsNotDisplayed()

        summary.performTouchInput { swipeLeft() }
        val sdkBounds = sdk.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val dateBounds = compose.onNode(hasText("Added") and hasText("Dec 1, 2026"))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val firstInstalledBounds = firstInstalled.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(rowTop, sdkBounds.top)
        assertEquals(rowTop, firstInstalledBounds.top)
        assertTrue(sdkBounds.right <= dateBounds.left)
        assertTrue(dateBounds.right <= firstInstalledBounds.left)
        val endScroll = summary.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange]
        assertEquals(endScroll.maxValue(), endScroll.value(), 1f)
        val fieldPadding = with(compose.density) { 6.dp.toPx() }
        assertEquals(screen.right - fieldPadding, firstInstalledBounds.right, 1f)

        summary.performTouchInput { swipeRight() }
        version.assertIsDisplayed()
        firstInstalled.assertIsNotDisplayed()
    }

    @Test
    fun aShortFlickGlidesWithoutSkippingMostReviewFacts() {
        val installed = GregorianCalendar(2026, Calendar.NOVEMBER, 30).timeInMillis
        display(ProductPage.Review(review.copy(
            minSdk = 26, installedMinSdk = 24, firstInstalledAtMillis = installed,
        )), Modifier.width(320.dp))

        val summary = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        val swipeDistance = with(compose.density) { 48.dp.toPx() }
        summary.performTouchInput { swipe(center, center - Offset(swipeDistance, 0f), durationMillis = 64) }
        val axis = summary.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange]
        val position = axis.value()
        assertTrue("The row should keep gliding after a flick, scrolled $position px", position > swipeDistance)
        assertTrue("A $swipeDistance px flick scrolled $position px", position < swipeDistance * 2.5f)
    }

    @Test
    fun reviewListsOnlyGrantedPermissionsWithShortLabelsAndMutedIds() {
        val coarse = "android.permission.ACCESS_COARSE_LOCATION"
        val custom = "com.example.permission.SYNCHRONIZE_NOTES"
        val schedule = "com.example.permission.SCHEDULE"
        val dataSync = "android.permission.FOREGROUND_SERVICE_DATA_SYNC"
        val selectedMedia = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
        val receivers = "${review.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        val longLabel = "Control connected configurations and receive API notifications for scheduled events and updates"
        val permissions = listOf(
            InstalledPermission(coarse, "Access approximate location only in the foreground", true),
            InstalledPermission(schedule, longLabel.replaceFirstChar(Char::lowercaseChar), true),
            InstalledPermission(dataSync, "Run a foreground service of type data synchronization", true),
            InstalledPermission(selectedMedia, "Read photos and videos that the user has selected", true),
            InstalledPermission(custom, null, true),
            InstalledPermission(receivers, null, true),
            InstalledPermission("android.permission.CAMERA", "Camera", false),
            InstalledPermission("com.example.permission.CUSTOM", null, null),
        )
        display(ProductPage.Review(review.copy(minSdk = 24, installedPermissions = permissions)), Modifier.width(320.dp))

        fun layout(text: String): TextLayoutResult {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }

        val requirementColor = layout("Android 7.0+").layoutInput.style.color
        val disclosure = compose.onNodeWithText("Permissions").performScrollTo().assertHasClickAction()
        val collapsed = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")
        val expanded = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded")
        disclosure.assert(collapsed)
        val count = compose.onNodeWithText("6", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(disclosure.fetchSemanticsNode().boundsInRoot.right, count.fetchSemanticsNode().boundsInRoot.right, 1f)
        compose.onNodeWithText(coarse).assertDoesNotExist()
        disclosure.performTouchInput { click() }.assert(expanded)
        for (name in listOf(coarse, schedule)) {
            val row = compose.onNode(hasText(name) and hasContentDescription("Granted"))
                .assertIsDisplayed().fetchSemanticsNode()
            assertEquals("Expanding Permissions reveals the whole row for $name",
                row.size.height.toFloat(), row.boundsInRoot.height, 1f)
        }
        count.assertExists()
        for (heading in listOf("Schedule", "Foreground data sync", "Selected photos and videos", "Approximate location")) {
            val headingLayout = layout(heading)
            assertEquals(1, headingLayout.lineCount)
            assertTrue("$heading should fit without truncation", !headingLayout.isLineEllipsized(0))
        }
        compose.onNodeWithText(longLabel).assertDoesNotExist()
        compose.onNode(hasText(custom) and hasText("Synchronize notes")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(receivers) and hasText("Private broadcast receivers")).performScrollTo().assertIsDisplayed()
        assertEquals(requirementColor, layout(coarse).layoutInput.style.color)
        assertEquals(requirementColor, layout(custom).layoutInput.style.color)
        for (name in listOf(coarse, schedule, dataSync, selectedMedia, custom, receivers)) {
            compose.onNode(hasText(name) and hasContentDescription("Granted")).performScrollTo().assertIsDisplayed()
            val text = compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val check = compose.onNode(
                hasContentDescription("Granted") and hasParent(hasAnyDescendant(hasText(name))),
                useUnmergedTree = true,
            )
            assertTrue("The granted checkmark should be to the left of $name", check.fetchSemanticsNode().boundsInRoot.right <= text.left)
            if (Build.VERSION.SDK_INT >= 26) {
                val pixels = check.captureOnDevice().toPixelMap()
                assertTrue("The granted checkmark for $name should have a circular background",
                    pixels[pixels.width / 2, pixels.height / 6] != pixels[0, 0])
            }
        }
        compose.onNodeWithText("Granted").assertDoesNotExist()
        compose.onNodeWithText("android.permission.CAMERA").assertDoesNotExist()
        compose.onNodeWithText("com.example.permission.CUSTOM").assertDoesNotExist()
        disclosure.performScrollTo().performTouchInput { click() }.assert(collapsed)
        compose.onNodeWithText(coarse).assertDoesNotExist()
    }

    @Test
    fun reviewPermissionIdsUseCompactSingleLineText() {
        val ids = listOf(
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "com.example.permission.SYNCHRONIZE_NOTES",
            "${review.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        display(ProductPage.Review(review.copy(installedPermissions =
            ids.map { InstalledPermission(it, null, true) })), Modifier.width(320.dp))
        compose.onNodeWithText("Permissions").performScrollTo().performClick()
        for (name in ids) {
            compose.onNodeWithText(name).performScrollTo().assertIsDisplayed()
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(name, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val idLayout = results.single()
            assertEquals("Permission ID should occupy one line: $name", 1, idLayout.lineCount)
            assertTrue("Permission ID should use compact text: $name", idLayout.layoutInput.style.fontSize.value <= 12f)
        }
    }

    @Test
    fun reviewShowsWhenTheInstalledAppHasNoGrantedPermissions() {
        val denied = InstalledPermission("android.permission.CAMERA", "Camera", false)
        display(ProductPage.Review(review.copy(installedPermissions = listOf(denied))))
        compose.onNodeWithText("No permissions granted").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Camera").assertDoesNotExist()
    }

    @Test
    fun reviewShowsWhenTheInstalledAppRequestedNoPermissions() {
        display(ProductPage.Review(review.copy(installedPermissions = emptyList())))
        val empty = compose.onNodeWithText("No permissions requested").performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val heading = compose.onNodeWithText("Permissions").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val count = compose.onNodeWithText("0", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(heading.right <= empty.left)
        assertTrue(heading.top < empty.bottom && empty.top < heading.bottom)
        assertTrue(empty.right <= count.left)
    }

    @Test
    fun reviewPrefersTheDateAddedWhenBothDatesExist() {
        val added = GregorianCalendar(2023, Calendar.DECEMBER, 1).timeInMillis
        val modified = GregorianCalendar(2023, Calendar.DECEMBER, 2).timeInMillis
        display(ProductPage.Review(review.copy(addedAtMillis = added, modifiedAtMillis = modified)))
        compose.onNodeWithText("Added").assertIsDisplayed()
        compose.onNodeWithText("Dec 1, 2023").assertIsDisplayed()
        compose.onNodeWithText("Last updated").assertDoesNotExist()
    }

    @Test
    fun reviewPlacesLastUpdatedAfterFirstInstalledWhenTheDateAddedIsMissing() {
        val installed = GregorianCalendar().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        val modified = System.currentTimeMillis()
        display(ProductPage.Review(review.copy(modifiedAtMillis = modified, firstInstalledAtMillis = installed)))
        val updated = compose.onNode(hasText("Last updated") and hasText("Today"))
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val first = compose.onNode(hasText("First installed") and hasText("Yesterday"))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, updated.top)
        assertTrue(first.right <= updated.left)
    }

    @Test
    fun historyUsesTodayYesterdayAndCalendarDates() {
        val today = System.currentTimeMillis()
        val yesterday = GregorianCalendar().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        val older = GregorianCalendar(2023, Calendar.NOVEMBER, 14).timeInMillis
        display(ProductPage.History(listOf(today, yesterday, older).mapIndexed { index, time ->
            ProductHistoryEntry("entry-$index", "Package $index", time, ProductOutcome.Installed)
        }))
        for (label in listOf("Today", "Yesterday", "November 14, 2023")) {
            compose.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun appOnlyInstallRequiresExplicitConsent() {
        display(ProductPage.Review(review.copy(assets = ProductAssets.Unsupported)))
        compose.onNodeWithText("Install app only").assertIsNotEnabled()
        compose.onNodeWithText("I want to install without the extra app data").performScrollTo().performClick()
        compose.onNodeWithText("Install app only").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.InstallWithoutData), actions) }
    }

    @Test
    fun loadingDetailsShowAnAnimatedStatusAndLeavePendingValuesBlank() {
        val pending = review.copy(sizeBytes = null, version = null, minSdk = null)
        val progress = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        display(ProductPage.Review(pending, inspecting = true))
        compose.onNodeWithText("Reading…").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Unknown").assertDoesNotExist()
        progress.assertIsDisplayed()

        display(ProductPage.Review(pending, inspecting = true, unpackingBundle = true))
        compose.onNodeWithText("Unpacking…").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Unknown").assertDoesNotExist()
        progress.assertIsDisplayed()

        display(ProductPage.Review(pending.copy(version = "1.2.3", sizeBytes = 128_000, minSdk = 24)))
        compose.onNodeWithText("1.2.3").assertIsDisplayed()
        compose.onNodeWithText("Android 7.0+").assertIsDisplayed()
        progress.assertDoesNotExist()
    }

    @Test
    fun xapkOffersInstallThenShowsUnpackingReadingAndInstalling() {
        val ready = ProductPage.Review(review.copy(format = "XAPK"), awaitingArchiveInstall = true)
        display(ready)
        val install = compose.onNodeWithText("Install").assertIsDisplayed().assertIsEnabled()
        val bounds = install.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Unpacking…").assertDoesNotExist()
        install.performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }

        val preparing = ready.copy(
            awaitingArchiveInstall = false, inspecting = true, requestedAction = ProductAction.Install,
        )
        for ((page, label) in listOf(
            preparing.copy(unpackingBundle = true) to "Unpacking…",
            preparing to "Reading…",
            ProductPage.Progress(review.appLabel, ProductPhase.Preparing, review = review) to "Installing",
        )) {
            display(page)
            val button = compose.onNodeWithText(label).assertIsDisplayed().assertIsNotEnabled()
            assertEquals(bounds, button.fetchSemanticsNode().boundsInRoot)
            installingSpinner(label).assertIsDisplayed()
        }
    }

    @Test
    fun appDetailsKeepsTheNormalInstallAction() {
        display(ProductPage.Review(review))
        compose.onNodeWithText("Allow installation requests").assertDoesNotExist()
        compose.onNodeWithText("Allow from this source", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Install").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    @Test
    fun partialInstallDoesNotOfferToOpenTheApp() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Partial, "Pocket Notes", canOpenApp = true)))
        compose.onNodeWithText("App installed without extra data").assertIsDisplayed()
        compose.onNodeWithText("Open app").assertDoesNotExist()
        compose.onNodeWithText("Done").assertHasClickAction()
    }

    @Test
    fun unresolvedSessionOnlyOffersStatusRecheck() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.StatusUnavailable, canResume = true))
        compose.onNodeWithText("Installation status unavailable").assertIsDisplayed()
        compose.onNodeWithText("Confirm installation in Android").assertDoesNotExist()
        compose.onNodeWithText("Check status").performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ResumeConfirmation), actions) }
    }

    @Test
    fun unknownRelationLeavesTheInstallOrUpdateDecisionToAndroid() {
        display(ProductPage.Review(review))
        compose.onNodeWithText("Continue in Android").assertDoesNotExist()
        compose.onNodeWithText("Reinstall").assertDoesNotExist()
        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("Uninstall").assertDoesNotExist()
        compose.onNodeWithText("Install").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    @Test
    fun systemAppArchiveKeepsOpenAndReinstallAndHidesExternalActions() {
        val system = review.copy(
            systemApp = true, installedOnDevice = true, canOpenApp = true, canShare = true,
            relation = ProductRelation.Update,
        )
        for (inspecting in listOf(true, false)) {
            display(ProductPage.Review(system, inspecting = inspecting), Modifier.width(320.dp))
            compose.onNodeWithText("Open").assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithText("Reinstall").assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithText("Uninstall").assertDoesNotExist()
            compose.onNodeWithContentDescription("View on Play Store").assertDoesNotExist()
            compose.onNodeWithContentDescription("Share original").assertDoesNotExist()
        }
    }

    @Test
    fun installedAppWithoutAnArchiveShowsItsOwnDetailsAndActions() {
        display(ProductPage.Review(review.copy(
            fileName = "", format = "", relation = ProductRelation.Update,
            installedOnDevice = true, installedOnly = true, canOpenApp = true,
            installSource = AppInstallSource.Apk,
        )))
        reviewHeading(review.appLabel).assertIsDisplayed()
        compose.onNodeWithText("Installed from").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PureApps").assertIsDisplayed()
        compose.onNodeWithText("File name").assertDoesNotExist()
        compose.onNodeWithText("File location").assertDoesNotExist()
        compose.onNodeWithText("Reinstall").assertDoesNotExist()
        compose.onNodeWithText("Open").assertIsEnabled().performClick()
        compose.onNodeWithText("Uninstall").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenReviewedApp, ProductAction.UninstallReviewedApp), actions) }
    }

    @Test
    fun installedAppDetailsShowPureAppsForRecordedInstalls() {
        for (source in listOf(
            AppInstallSource.PureApps, AppInstallSource.Apkm, AppInstallSource.Xapk,
            AppInstallSource.Apks, AppInstallSource.ApkPlus, AppInstallSource.ApkSet,
        )) {
            display(ProductPage.Review(review.copy(
                installedOnDevice = true, installedOnly = true, relation = ProductRelation.Update,
                installSource = source, fileName = "", format = "",
            )))
            compose.onNodeWithText("Installed from").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("PureApps").assertIsDisplayed()
        }
    }

    @Test
    fun playStoreAppShowsAndCopiesItsInstalledBaseApkLocation() {
        val baseApk = "/data/app/~~example/com.example.installer.fixture-123/base.apk"
        val installed = review.copy(
            installedOnDevice = true, installedOnly = true,
            relation = ProductRelation.Update, installedBaseApkPath = baseApk, installSource = AppInstallSource.GooglePlay,
        )
        display(ProductPage.Review(installed))
        compose.onNodeWithText("Installed from").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Google Play").assertIsDisplayed()
        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Open containing folder").assertDoesNotExist()
        compose.onNodeWithText("/data/app").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Show full location").assertDoesNotExist()
        compose.onNodeWithText("base.apk").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(baseApk).assertIsDisplayed()
        compose.onNodeWithText("Copy path").performClick()
        compose.runOnIdle {
            val clip = compose.activity.getSystemService(ClipboardManager::class.java)?.primaryClip
            assertEquals(baseApk, clip?.getItemAt(0)?.text?.toString())
        }

        display(ProductPage.Review(installed.copy(installedOnly = false, fileLocation = "/storage/Download")))
        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Installed APK location").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("/data/app").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("base.apk").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun playStoreAppShowsReinstallOnlyAfterItsLocalArchiveIsVerified() {
        val installed = review.copy(
            installedOnDevice = true, installSource = AppInstallSource.GooglePlay, canOpenApp = true,
            signerFingerprints = listOf("0123456789abcdef".repeat(4)),
        )
        display(ProductPage.Review(installed, inspecting = true))
        compose.onNodeWithText("Reinstall").assertDoesNotExist()
        compose.onNodeWithText("Install").assertDoesNotExist()
        compose.onNodeWithText("Open").assertIsEnabled()
        compose.onNodeWithText("Uninstall").assertIsEnabled()
        compose.onNodeWithText("Certificate SHA-256").assertDoesNotExist()

        display(ProductPage.Review(installed.copy(relation = ProductRelation.Update)))
        compose.onNodeWithText("Reinstall").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun installedActionsRespondDuringInspectionAndStayInPlace() {
        val installed = review.copy(installedOnDevice = true, canOpenApp = true)
        val labels = listOf("Reinstall", "Uninstall", "Open")
        display(ProductPage.Review(installed, inspecting = true))
        val initialBounds = labels.map { label ->
            val button = compose.onNodeWithText(label).assertIsDisplayed().assertIsEnabled()
            button.performTouchInput { click() }
            button.fetchSemanticsNode().boundsInRoot
        }
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.Install, ProductAction.UninstallReviewedApp, ProductAction.OpenReviewedApp), actions)
        }

        display(ProductPage.Review(installed.copy(relation = ProductRelation.Update)))
        labels.forEachIndexed { index, label ->
            val button = compose.onNodeWithText(label).assertIsDisplayed().assertIsEnabled()
            assertEquals(initialBounds[index], button.fetchSemanticsNode().boundsInRoot)
        }

        display(ProductPage.Review(installed, inspecting = true, requestedAction = ProductAction.Install))
        val installing = compose.onNodeWithText("Reading…").assertIsNotEnabled()
        installingSpinner("Reading…").assertIsDisplayed()
        assertEquals(initialBounds.first(), installing.fetchSemanticsNode().boundsInRoot)
        display(ProductPage.Review(installed, inspecting = true, requestedAction = ProductAction.UninstallReviewedApp))
        val uninstalling = compose.onNodeWithText("Uninstalling").assertIsNotEnabled()
        assertEquals(initialBounds[1], uninstalling.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun reinstallKeepsItsButtonAndShowsProgressThroughTheAndroidSession() {
        waitForHomeToAppear()
        for ((width, assets) in listOf(390.dp to ProductAssets.None, 320.dp to ProductAssets.Unsupported)) {
            val shareFile = assets == ProductAssets.None
            val installed = review.copy(
                relation = ProductRelation.Update, canOpenApp = true, assets = assets,
                canShare = shareFile, installSource = AppInstallSource.GooglePlay.takeUnless { shareFile },
            )
            val label = if (assets == ProductAssets.Unsupported) "Reinstall without extra data" else "Reinstall"
            val screen = Modifier.width(width)
            display(ProductPage.Review(installed), screen)
            val bounds = compose.onNodeWithText(label).performScrollTo().fetchSemanticsNode().boundsInRoot
            val store = compose.onNodeWithContentDescription("View on Play Store")
            val share = compose.onNodeWithContentDescription(if (shareFile) "Share original" else "Share Google Play link")
            val storeBounds = store.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
            val shareBounds = share.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot

            for (phase in listOf(ProductPhase.Preparing, ProductPhase.AwaitingConfirmation, ProductPhase.Installing)) {
                display(ProductPage.Progress("Pocket Notes", phase, review = installed), screen)
                assertEquals(storeBounds, store.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
                assertEquals(shareBounds, share.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
                val button = compose.onNodeWithText("Installing").performScrollTo().assertIsNotEnabled()
                installingSpinner().assertIsDisplayed()
                assertLockedInstallingBackground()
                assertEquals("The $label button should stay in place during $phase", bounds, button.fetchSemanticsNode().boundsInRoot)
                button.performTouchInput { click() }
                compose.runOnIdle { assertTrue(actions.isEmpty()) }
            }

            display(ProductPage.Progress("Pocket Notes", ProductPhase.AwaitingConfirmation, review = installed,
                confirmationDismissed = true), screen)
            val dismissed = compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsNotEnabled()
            assertEquals(bounds, dismissed.fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithText("Installing").assertDoesNotExist()
            installingSpinner().assertDoesNotExist()

            display(ProductPage.Review(installed), screen)
            compose.onNodeWithText(label).assertIsDisplayed()
            compose.onNodeWithText("Installing").assertDoesNotExist()
            store.assertIsDisplayed().assertIsEnabled()
            share.assertIsDisplayed().assertIsEnabled()
        }
    }

    @Test
    fun apkmInstallButtonShowsUnpackingThenInstallingAtTheSameSize() {
        val bundle = review.copy(
            format = "APKM", fileName = "Pocket Notes.apkm", relation = ProductRelation.Update,
            canOpenApp = true, installedOnDevice = true, installSource = AppInstallSource.GooglePlay,
        )
        val screen = Modifier.width(390.dp)
        val ready = ProductPage.Review(bundle)
        display(ready, screen)
        val bounds = compose.onNodeWithText("Reinstall").assertIsEnabled().fetchSemanticsNode().boundsInRoot

        val queued = ready.copy(inspecting = true, requestedAction = ProductAction.Install, unpackingBundle = true)
        for ((page, label) in listOf(queued to "Unpacking…", queued.copy(unpackingBundle = false) to "Installing",
            ProductPage.Progress(bundle.appLabel, ProductPhase.Preparing, review = bundle) to "Installing")) {
            display(page, screen)
            val button = compose.onNodeWithText(label).assertIsDisplayed().assertIsNotEnabled()
            assertEquals(bounds, button.fetchSemanticsNode().boundsInRoot)
            installingSpinner(label).assertIsDisplayed()
            button.performTouchInput { click() }
            compose.runOnIdle { assertTrue(actions.isEmpty()) }
        }
        display(ready, screen)
        compose.onNodeWithText("Reinstall").assertIsEnabled()
    }

    @Test
    fun uninstalledPackagesShowLoadingInTheInstallButtonAtTheSameSize() {
        waitForHomeToAppear()
        val install = compose.onNodeWithText("Install")
        for (format in listOf("APK", "XAPK")) {
            val file = review.copy(fileName = "Pocket Notes.${format.lowercase()}", format = format)
            val pending = ProductPage.Review(file, inspecting = true, canQueueInstall = true)
            val states = if (format == "XAPK") {
                listOf(pending.copy(unpackingBundle = true) to "Unpacking…", pending to "Reading…")
            } else listOf(pending to "Reading…", pending.copy(requestedAction = ProductAction.Install) to "Reading…")

            display(ProductPage.Review(file))
            val readyBounds = install.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
            for ((page, text) in states) {
                display(page)
                val button = compose.onNodeWithText(text).assertIsDisplayed().assertIsNotEnabled()
                assertEquals(readyBounds, button.fetchSemanticsNode().boundsInRoot)
                installingSpinner(text).assertIsDisplayed()
                install.assertDoesNotExist()
                button.performTouchInput { click() }
                compose.runOnIdle { assertTrue(actions.isEmpty()) }
            }
            display(ProductPage.Review(file))
            install.assertIsEnabled().performClick()
            compose.runOnIdle {
                assertEquals(listOf(ProductAction.Install), actions)
                actions.clear()
            }
        }
    }

    @Test
    fun matchingInstalledAppCanBeOpenedAndUninstalledFromReview() {
        val installed = review.copy(relation = ProductRelation.Update)
        display(ProductPage.Review(installed))
        compose.onNodeWithText("Open").assertDoesNotExist()

        display(ProductPage.Review(installed.copy(canOpenApp = true)))
        val reinstall = compose.onNodeWithText("Reinstall").assertIsEnabled().performScrollTo()
        val uninstall = compose.onNodeWithText("Uninstall").performScrollTo()
        val open = compose.onNodeWithText("Open").assertIsEnabled()
        val reinstallBounds = reinstall.fetchSemanticsNode().boundsInRoot
        val uninstallBounds = uninstall.fetchSemanticsNode().boundsInRoot
        val openBounds = open.fetchSemanticsNode().boundsInRoot
        assertEquals(openBounds.height, reinstallBounds.height, 1f)
        assertEquals(openBounds.height, uninstallBounds.height, 1f)
        assertTrue("Reinstall and Uninstall should be in the same row",
            reinstallBounds.top < uninstallBounds.bottom && uninstallBounds.top < reinstallBounds.bottom)
        assertTrue(reinstallBounds.right <= uninstallBounds.left)
        val available = maxOf(openBounds.right, uninstallBounds.right) - reinstallBounds.left
        if (available >= with(compose.density) { 326.dp.toPx() * fontScale }) {
            assertTrue("Open belongs to the right of Uninstall", uninstallBounds.right <= openBounds.left)
            assertEquals(openBounds.center.y, uninstallBounds.center.y, 1f)
        } else {
            assertTrue("Compact screens place Open above the other two actions", openBounds.bottom <= reinstallBounds.top)
            assertEquals(reinstallBounds.left, openBounds.left, 1f)
            assertEquals(uninstallBounds.right, openBounds.right, 1f)
        }
        reinstall.performClick()
        open.performClick()
        uninstall.performClick()
        compose.runOnIdle {
            assertEquals(listOf(ProductAction.Install, ProductAction.OpenReviewedApp, ProductAction.UninstallReviewedApp), actions)
        }
    }

    @Test
    fun narrowReviewPutsOpenAboveReinstallAndUninstall() {
        display(
            ProductPage.Review(review.copy(relation = ProductRelation.Update, canOpenApp = true)),
            Modifier.width(320.dp),
        )

        val open = compose.onNodeWithText("Open").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val reinstall = compose.onNodeWithText("Reinstall").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val uninstall = compose.onNodeWithText("Uninstall").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(open.height, reinstall.height, 1f)
        assertEquals(open.height, uninstall.height, 1f)
        assertTrue(open.bottom <= minOf(reinstall.top, uninstall.top))
        assertTrue(reinstall.top < uninstall.bottom && uninstall.top < reinstall.bottom)
        assertTrue(reinstall.right <= uninstall.left)
        assertEquals(reinstall.left, open.left)
        assertEquals(uninstall.right, open.right)
    }

    @Test
    fun reviewWithSignatureConflictDoesNotOfferUninstall() {
        display(ProductPage.Review(review.copy(problem = ProductProblem.SignatureConflict)))
        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("Uninstall").assertDoesNotExist()
    }

    @Test
    fun terminalUnknownOffersDoneAndDoesNotRecheckAClosedSession() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Unknown, "Pocket Notes")))
        compose.onNodeWithText("Check status").assertDoesNotExist()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Done), actions) }
    }

    @Test
    fun unreadableFileGoesDirectlyToThePicker() {
        display(ProductPage.Result(ProductResult(
            ProductOutcome.Failed, problem = ProductProblem.Unreadable, fileName = "Pocket Notes.xapk",
        )))
        compose.onNodeWithText("Pocket Notes.xapk").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText("Find file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun androidDowngradeRejectionOnAppDetailsOffersAReplacementFile() {
        display(ProductPage.Result(ProductResult(
            ProductOutcome.Failed, problem = ProductProblem.Downgrade, diagnostic = "INSTALL_FAILED_VERSION_DOWNGRADE",
        ), review.copy(relation = ProductRelation.Update)))
        compose.onNodeWithText("Android refused to install this older version").assertIsDisplayed()
        compose.onNodeWithText("This version is older").assertDoesNotExist()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun androidRejectionOffersAReplacementAndKeepsTheDiagnosticCopyable() {
        val diagnostic = "INSTALL_FAILED_INVALID_APK"
        display(ProductPage.Result(ProductResult(
            ProductOutcome.Failed, appLabel = "Pocket Notes", problem = ProductProblem.AndroidRejected,
            diagnostic = diagnostic, fileName = "Pocket Notes.xapk",
        )))
        compose.onNodeWithText("Android rejected this package").assertIsDisplayed()
        compose.onNodeWithText("Package check failed").assertDoesNotExist()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText(diagnostic).assertDoesNotExist()
        compose.onNodeWithText("Technical details").performScrollTo().performClick()
        compose.onNodeWithText(diagnostic).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Copy technical details").performScrollTo().performClick()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.CopyDiagnostic, ProductAction.ChooseFile), actions) }
    }

    @Test
    fun looseSetReviewShowsFileCountAndRequiresAnExplicitInstallAction() {
        display(ProductPage.Review(review.copy(fileName = "3 APK files selected", format = "APK SET")))
        compose.onNodeWithText("3 APK files selected").assertIsDisplayed()
        compose.onNodeWithText("APK set", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Technical details").performScrollTo().assertHasNoClickAction()
        compose.onNodeWithText("Files selected for installation").assertDoesNotExist()
        compose.onNodeWithText("2 APKs").assertDoesNotExist()
        compose.onNodeWithText("File name").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
        compose.onNodeWithText("Install").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    @Test
    fun handoffOnlyOffersAConfirmationActionWhenTheSessionCanResume() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.Installing))
        compose.onNodeWithText("Waiting for Android").assertIsDisplayed()
        compose.onNodeWithText("Open Android confirmation").assertDoesNotExist()
        display(ProductPage.Progress("Pocket Notes", ProductPhase.AwaitingConfirmation, canResume = true))
        compose.onNodeWithText("Open Android confirmation").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ResumeConfirmation), actions) }
    }

    @Test
    fun firstInstallKeepsThePlayStoreAndShareIconsInPlace() {
        val file = review.copy(canShare = true)
        val store = compose.onNodeWithContentDescription("View on Play Store")
        val share = compose.onNodeWithContentDescription("Share original")
        display(ProductPage.Review(file))
        val storeBounds = store.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
        val shareBounds = share.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot

        for (phase in listOf(ProductPhase.Preparing, ProductPhase.AwaitingConfirmation, ProductPhase.Installing)) {
            display(ProductPage.Progress(file.appLabel, phase, review = file))
            assertEquals(storeBounds, store.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
            assertEquals(shareBounds, share.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
        }

        display(ProductPage.Result(ProductResult(ProductOutcome.Installed), review = file))
        store.assertIsDisplayed()
        share.assertIsDisplayed()

        display(ProductPage.Review(file.copy(relation = ProductRelation.Update)))
        assertEquals(storeBounds, store.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot)
        assertEquals(shareBounds, share.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun installStatusAndOutcomeStayOnAppDetails() {
        waitForHomeToAppear()
        display(ProductPage.Review(review))
        val installBounds = compose.onNodeWithText("Install").assertIsEnabled().fetchSemanticsNode().boundsInRoot

        compose.mainClock.autoAdvance = false
        try {
            display(ProductPage.Progress("Pocket Notes", ProductPhase.Installing, canResume = true, review = review))
            compose.mainClock.advanceTimeBy(64)
            assertLockedInstallingBackground()
            val spinner = installingSpinner().assertIsDisplayed()
            val label = compose.onNodeWithText("Installing", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(spinner.fetchSemanticsNode().boundsInRoot.right <= label.left)
            val before = spinner.captureOnDevice().toPixelMap()
            compose.mainClock.advanceTimeBy(176)
            val after = spinner.captureOnDevice().toPixelMap()
            assertTrue((0 until before.width).any { x -> (0 until before.height).any { y -> before[x, y] != after[x, y] } })
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("App details").assertIsDisplayed()
        val installing = compose.onNodeWithText("Installing").assertIsNotEnabled()
        val installingBounds = installing.fetchSemanticsNode().boundsInRoot
        assertEquals(installBounds, installingBounds)
        installing.performTouchInput { click() }
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        compose.onNodeWithText("Waiting for Android").assertDoesNotExist()
        compose.onNodeWithText("Cancel installation").assertDoesNotExist()
        compose.onNodeWithText("Install").assertDoesNotExist()
        compose.onNodeWithText("Technical details").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Installation").assertDoesNotExist()

        display(ProductPage.Review(review))
        compose.onNodeWithText("Install").assertIsEnabled()
        compose.onNodeWithText("Installing").assertDoesNotExist()

        display(ProductPage.Result(ProductResult(ProductOutcome.Installed, canOpenApp = true), review = review))
        compose.onNodeWithText("App details").assertIsDisplayed()
        compose.onNodeWithText("App installed").assertIsDisplayed()
        compose.onNodeWithText("Technical details").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Installation").assertDoesNotExist()
        compose.onNodeWithText("Open app").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenInstalledApp), actions) }
    }

    @Test
    fun canceledResultOffersDoneAndReviewWithoutInstalling() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Canceled, canRetry = true)))
        compose.onNodeWithText("Done").assertHasClickAction()
        compose.onNodeWithText("Review again").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Retry()), actions) }
    }

    @Test
    fun reinstallWithMissingDataOffersBothAReplacementAndExplicitConsent() {
        display(ProductPage.Review(review.copy(assets = ProductAssets.Unsupported, relation = ProductRelation.Update)))
        compose.onNodeWithText("Reinstall without extra data").assertIsNotEnabled()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun backWhilePreparingShowsTheSameCancelDecision() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.Preparing, canCancel = true))
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Keep installing").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
        compose.onNodeWithText("Cancel installation").performScrollTo().performClick()
        compose.onNodeWithText("Cancel this installation?").assertIsDisplayed()
        compose.onNodeWithText("Keep installing").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
    }

    private fun reviewHeading(name: String) =
        compose.onNode(hasText(name) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun installingSpinner(label: String = "Installing") = compose.onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate) and
            hasAnyAncestor(hasText(label)),
    )

    private fun assertLockedInstallingBackground() {
        val mode = compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val gray = if (mode == Configuration.UI_MODE_NIGHT_YES) Color(0xFF30333B) else Color(0xFFE4E4E7)
        val installing = compose.onNodeWithText("Installing").performScrollTo()
        val tolerance = 3.01f / 255f
        compose.waitUntil(timeoutMillis = 3_000) {
            val button = installing.captureOnDevice().toPixelMap()
            val pixel = button[button.width / 8, button.height / 2]
            kotlin.math.abs(gray.red - pixel.red) <= tolerance &&
                kotlin.math.abs(gray.green - pixel.green) <= tolerance &&
                kotlin.math.abs(gray.blue - pixel.blue) <= tolerance && gray.alpha == pixel.alpha
        }
    }

    private fun filenameDetail(name: String) =
        compose.onNode(hasText(name) and !SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun waitForHomeToAppear() {
        val storageHeading = compose.activity.getString(R.string.home_storage)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(storageHeading)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun screenStaysOnOnlyWhileATransferIsUnderWay() {
        fun held(view: android.view.View): Boolean = view.keepScreenOn ||
            (view is android.view.ViewGroup && (0 until view.childCount).any { held(view.getChildAt(it)) })
        val active = setOf(TransferPhase.Connecting, TransferPhase.Pending, TransferPhase.Moving)
        // Complete follows Moving, so the last active phase must also release the screen.
        for (phase in TransferPhase.entries) {
            display(ProductPage.Transfer(wifi = TransferState(phase)))
            compose.waitForIdle()
            val keepsScreenOn = compose.runOnUiThread<Boolean> { held(compose.activity.window.decorView) }
            assertEquals(phase.name, phase in active, keepsScreenOn)
        }
    }

    private fun display(page: ProductPage, modifier: Modifier = Modifier) {
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(page = page, onAction = { actions.add(it) }, modifier = modifier) }
            }
        }
    }
}

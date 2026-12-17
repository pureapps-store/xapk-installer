# PureApps Installer patches 29–49

This reference contains the complete source and test diffs for the 21 changes introduced after the phone-confirmed build `PureApps-Installer-1.6.0-test-2026-12-03.apk`. Its source includes patches 01–28. The original filenames below use the numbers from the 49-patch archive. Subtract 28 to find the corresponding item in the earlier 21-change list.

The working APK’s SHA-256 is `6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba`. [Build history and phone test results](IMPLEMENTATION_STATUS.md)

## Apply a patch

Use a copy of the working source through patch 28 as the starting point. To recreate the original sequence, apply patches 29–49 in order. Later diffs can refer to code from earlier patches. For individual phone testing, apply one patch, build the APK, and record the result before adding another. To reverse a patch in that test checkout, use `git apply -R` with the same patch file.

Run this from the repository root to extract the code blocks into individual patch files. The command prints their directory when it finishes.

~~~sh
patch_dir=$(mktemp -d)
python3 - "$patch_dir" <<'PYTHON'
from pathlib import Path
import re
import sys

document = Path("docs/FEATURE_PATCHES_29_49.md").read_bytes()
destination = Path(sys.argv[1])
pattern = rb"^<!-- patch-file: ([a-z0-9-]+[.]patch) -->\n```diff\n(.*?)^```\n"
patches = re.findall(pattern, document, re.MULTILINE | re.DOTALL)
if len(patches) != 25:
    raise SystemExit("Expected 21 original patches and four variants.")
for filename, patch in patches:
    with (destination / filename.decode("ascii")).open("xb") as output:
        output.write(patch)
print(destination)
PYTHON
~~~

Check the selected diff against your current source, then apply it. For example, run `git apply --check "$patch_dir/29.patch"` followed by `git apply "$patch_dir/29.patch"`. The Debug APK build command is `./gradlew :app:assembleDebug`. The app and core unit tests and lint run with `./gradlew :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`.

### UI-only sequence

Use 30, 31, 34, 37, 40, 43, and then the **simple-first variants** of 45, 46, and 49. Patch 40 follows patch 31 because it retains the centered empty state while removing the result count. The rating-dialog-only variant of patch 30 can be tested by itself from the working baseline. Prior phone outcomes are recorded in the implementation status.

## Patch index

| Patch | Change | Group |
| --- | --- | --- |
| [29](#patch-29) | Start APK scanning during permission setup, after file access is granted and while Unknown sources is pending | Larger behavior change |
| [30](#patch-30) | Fit the rating popup title on one line | Simple UI |
| [31](#patch-31) | Center the Apps empty search result message | Simple UI |
| [32](#patch-32) | Apply the saved light or dark appearance before the first screen | Larger behavior change |
| [33](#patch-33) | Preload App details in the background, including signing fingerprints, file locations, and installed-app permissions | Larger behavior change |
| [34](#patch-34) | Scroll to show permission entries when Permissions is expanded | Simple UI |
| [35](#patch-35) | Show Reinstall for Play Store apps after verifying a matching local package | Larger behavior change |
| [36](#patch-36) | Show the base APK location for Play Store apps | Larger behavior change |
| [37](#patch-37) | Keep the Play Store and Share icons visible during reinstall | Simple UI |
| [38](#patch-38) | Show the Reinstall complete message | Larger behavior change |
| [39](#patch-39) | Return to App details with Install or Reinstall available after Android rejects a package | Larger behavior change |
| [40](#patch-40) | Remove the Apps search result count | Simple UI |
| [41](#patch-41) | Restore the Apps search and scroll position after viewing App details | Larger behavior change |
| [42](#patch-42) | Show the install source in Apps and App details | Larger behavior change |
| [43](#patch-43) | Add the APKM file icon | Simple UI |
| [44](#patch-44) | Group duplicate APKs of each version and label older versions | Larger behavior change |
| [45](#patch-45) | Show Install in green and Uninstall in muted red | Simple UI |
| [46](#patch-46) | Shorten the System app badge to System | Simple UI |
| [47](#patch-47) | Add permanent APK deletion from the Apps long-press menu | Larger behavior change |
| [48](#patch-48) | Open Android’s email chooser from Settings → Feedback with `installer@pureapps.com` as the recipient | Larger behavior change |
| [49](#patch-49) | Add History dividers from app name to timestamp and correct the Apps divider placement | Simple UI |

## Original patch code

### Patch 29

Start APK discovery after Files access is granted while the Unknown sources permission screen is pending.

<!-- patch-file: 29.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -1618,9 +1618,8 @@
             appsIndex.clear()
             return
         }
-        if (!canInstall()) return
         val cached = appsIndex.read() ?: return
-        if (initialAppsScanComplete || deviceFiles.isNotEmpty() || !DevicePackageFiles.hasAccess(app) || !canInstall()) return
+        if (initialAppsScanComplete || deviceFiles.isNotEmpty() || !DevicePackageFiles.hasAccess(app)) return
         deviceFiles = cached.archives.associateBy(ProductFile::id)
         launcherApps = cached.launchers
         installedPackages = cached.installed
@@ -1636,7 +1635,8 @@
             initialAppsScanComplete = false
             newDeviceFileIds = emptySet()
         }
-        if (!canInstall() || (DevicePackageFiles.enabled && !hasDeviceAccess)) {
+        // A granted file permission allows preloading while Unknown sources is still pending.
+        if (!hasDeviceAccess && (DevicePackageFiles.enabled || !canInstall())) {
             cancelDeviceScan()
             return
         }
@@ -1704,7 +1704,7 @@
                     }
                     discovered to installed
                 }
-                if (hasDeviceAccess && DevicePackageFiles.hasAccess(app) && canInstall()) {
+                if (hasDeviceAccess && DevicePackageFiles.hasAccess(app)) {
                     appsIndex.save(DeviceAppsSnapshot(files.values.toList(), launcherApps, installed))
                 }
                 // Leave time to see the spinner move when a manual scan finishes quickly.
@@ -1840,7 +1840,7 @@
     private fun showDestination() {
         mutablePage.value = when (destination) {
             Destination.Home -> ProductPage.Home(libraryFiles(snapshot.files.take(3)), savedState[FEEDBACK])
-            Destination.Files -> appsPage(libraryFiles(snapshot.files, useDeviceIndex = initialAppsScanComplete))
+            Destination.Files -> appsPage()
             Destination.History -> ProductPage.History(snapshot.history.map {
                 ProductHistoryEntry(
                     it.operation.id, it.operation.label, it.endedAt, it.outcome.toProduct(), canRetry(it),
@@ -1860,7 +1860,7 @@
         }
     }
 
-    private fun appsPage(files: List<ProductFile>): ProductPage.Files {
+    private fun appsPage(): ProductPage.Files {
         val installAccessGranted = canInstall()
         val filter = FileTypeFilter.entries.firstOrNull { it.format == snapshot.appsFormatFilter } ?: FileTypeFilter.All
         val access = when {
@@ -1871,6 +1871,7 @@
         if (!installAccessGranted || access == DeviceAccess.NeedsPermission) {
             return ProductPage.Files(emptyList(), deviceAccess = access, installAccessGranted = installAccessGranted, typeFilter = filter)
         }
+        val files = libraryFiles(snapshot.files, useDeviceIndex = initialAppsScanComplete)
         val installedByName = installedPackages
         val hideInstalled = snapshot.hideInstalledApps
         if (hideInstalled && installedByName == null &&
```

### Patch 30

Let the rating dialog opt into a single-line, auto-sized title through the shared heading and dialog functions.

<!-- patch-file: 30.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
@@ -3,9 +3,13 @@
 import android.content.Context
 import android.content.Intent
 import android.content.IntentFilter
+import androidx.activity.compose.setContent
 import androidx.annotation.StringRes
+import androidx.compose.runtime.CompositionLocalProvider
 import androidx.compose.ui.graphics.toPixelMap
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.semantics.Role
+import androidx.compose.ui.semantics.SemanticsActions
 import androidx.compose.ui.semantics.SemanticsProperties
 import androidx.compose.ui.test.SemanticsMatcher
 import androidx.compose.ui.test.assert
@@ -29,18 +33,25 @@
 import androidx.compose.ui.test.onRoot
 import androidx.compose.ui.test.performClick
 import androidx.compose.ui.test.performScrollTo
+import androidx.compose.ui.test.performSemanticsAction
 import androidx.compose.ui.test.performTextInput
 import androidx.compose.ui.test.performTouchInput
+import androidx.compose.ui.text.TextLayoutResult
+import androidx.compose.ui.unit.Density
 import androidx.compose.ui.unit.dp
 import androidx.core.content.IntentCompat
 import androidx.test.platform.app.InstrumentationRegistry
 import androidx.test.runner.intent.IntentCallback
 import androidx.test.runner.intent.IntentMonitorRegistry
+import app.pwhs.universalinstaller.presentation.product.ProductPage
+import app.pwhs.universalinstaller.presentation.product.ProductScreen
+import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
 import java.util.concurrent.atomic.AtomicReference
 import kotlin.math.roundToInt
 import org.junit.Rule
 import org.junit.Test
 import org.junit.Assert.assertEquals
+import org.junit.Assert.assertFalse
 import org.junit.Assert.assertTrue
 
 class ProductHomeTest {
@@ -152,6 +163,26 @@
     }
 
     @Test
+    fun ratingTitleFitsOnOneLineWithLargeText() {
+        compose.runOnUiThread {
+            compose.activity.setContent {
+                val density = LocalDensity.current
+                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
+                    PureAppsTheme { ProductScreen(ProductPage.Home(), onAction = {}) }
+                }
+            }
+        }
+        compose.onNodeWithContentDescription("Rate us").performClick()
+        val layouts = mutableListOf<TextLayoutResult>()
+        text(R.string.product_rate_title).assertIsDisplayed()
+            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
+        val layout = layouts.single()
+        assertEquals(1, layout.lineCount)
+        assertFalse(layout.hasVisualOverflow)
+        assertFalse(layout.isLineEllipsized(0))
+    }
+
+    @Test
     fun sharingFromSettingsUsesAndroidSharesheetWithThePlayStoreListing() {
         resetWelcome()
         text(R.string.product_apps).performClick()
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
@@ -44,6 +44,7 @@
 import androidx.compose.foundation.selection.selectableGroup
 import androidx.compose.foundation.shape.CircleShape
 import androidx.compose.foundation.shape.RoundedCornerShape
+import androidx.compose.foundation.text.TextAutoSize
 import androidx.compose.foundation.verticalScroll
 import androidx.compose.material.icons.Icons
 import androidx.compose.material.icons.automirrored.outlined.ArrowBack
@@ -93,8 +94,11 @@
 import androidx.compose.ui.semantics.liveRegion
 import androidx.compose.ui.semantics.progressBarRangeInfo
 import androidx.compose.ui.semantics.semantics
+import androidx.compose.ui.text.style.TextOverflow
 import androidx.compose.ui.unit.Dp
+import androidx.compose.ui.unit.TextUnit
 import androidx.compose.ui.unit.dp
+import androidx.compose.ui.unit.sp
 import androidx.compose.ui.window.Dialog
 import androidx.compose.ui.window.DialogProperties
 import app.pwhs.core.presentation.adaptive.FoldablePosture
@@ -326,6 +330,7 @@
             message = R.string.product_rate_message,
             confirm = R.string.product_rate_us,
             dismiss = R.string.product_not_now,
+            singleLineTitle = true,
             onDismiss = { showRating = false },
             onConfirm = {
                 showRating = false
@@ -434,11 +439,19 @@
 internal val productColumnHorizontalPadding = 20.dp
 
 @Composable
-internal fun ProductHeading(text: String, announce: Boolean = false) {
-    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics {
-        heading()
-        if (announce) liveRegion = LiveRegionMode.Polite
-    })
+internal fun ProductHeading(text: String, announce: Boolean = false, singleLine: Boolean = false) {
+    val style = MaterialTheme.typography.headlineMedium
+    Text(
+        text,
+        style = if (singleLine) style.copy(lineHeight = TextUnit.Unspecified) else style,
+        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
+        overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
+        autoSize = if (singleLine) TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize) else null,
+        modifier = Modifier.semantics {
+            heading()
+            if (announce) liveRegion = LiveRegionMode.Polite
+        },
+    )
 }
 
 @Composable
@@ -501,6 +514,7 @@
     onConfirm: () -> Unit,
     @StringRes dismiss: Int = R.string.product_cancel,
     destructive: Boolean = false,
+    singleLineTitle: Boolean = false,
 ) {
     Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
         BoxWithConstraints(
@@ -516,7 +530,7 @@
                     Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                     verticalArrangement = Arrangement.spacedBy(16.dp),
                 ) {
-                    ProductHeading(stringResource(title))
+                    ProductHeading(stringResource(title), singleLine = singleLineTitle)
                     Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
                     ProductButton(confirm, destructive = destructive, onClick = onConfirm)
                     TextButton(
```

### Patch 31

Center the no-results message when the Apps search or file-format filter returns nothing.

<!-- patch-file: 31.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -489,7 +489,7 @@
         compose.runOnIdle { page = page.copy(files = listOf(apk, apks, apkPlus, installed)) }
         compose.onNodeWithContentDescription("Filter and sort files, APKM, Most recent").assertExists()
         compose.onNodeWithText("All files").assertIsNotSelected()
-        compose.onNodeWithText("No matching files").assertIsDisplayed()
+        assertNoMatchesCenteredInApps()
         listOf("XAPK", "APKM").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
         compose.runOnIdle { page = page.copy(files = page.files + apkm) }
         compose.onNodeWithText("APKM").assertIsSelected()
@@ -503,7 +503,7 @@
         compose.onNodeWithText("Weather.apks").assertDoesNotExist()
 
         compose.runOnIdle { page = page.copy(files = emptyList()) }
-        compose.onNodeWithText("No matching files").assertIsDisplayed()
+        assertNoMatchesCenteredInApps()
         compose.onNodeWithText("All files").performClick().assertIsSelected()
     }
 
@@ -569,6 +569,9 @@
         assertEquals(0f, scrollPosition(), 0f)
         compose.onNodeWithText("24 matching files").assertIsDisplayed()
         first.assertIsDisplayed()
+
+        search.performTextReplacement("missing package")
+        assertNoMatchesCenteredInApps()
     }
 
     @Test
@@ -961,6 +964,14 @@
         indicator.assertDoesNotExist()
     }
 
+    private fun assertNoMatchesCenteredInApps() {
+        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
+            .fetchSemanticsNode().boundsInRoot
+        val message = compose.onNodeWithText("No matching files").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
+        assertEquals(list.center.x, message.center.x, 1f)
+        assertEquals(list.center.y, message.center.y, 1f)
+    }
+
     private fun display(page: ProductPage, modifier: Modifier = Modifier) {
         var current by mutableStateOf(page)
         compose.runOnUiThread {
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -31,7 +31,6 @@
 import androidx.compose.foundation.layout.Column
 import androidx.compose.foundation.layout.PaddingValues
 import androidx.compose.foundation.layout.Row
-import androidx.compose.foundation.layout.Spacer
 import androidx.compose.foundation.layout.calculateEndPadding
 import androidx.compose.foundation.layout.fillMaxSize
 import androidx.compose.foundation.layout.fillMaxWidth
@@ -354,6 +353,9 @@
             FileSort.Size -> matching.sortedByDescending { it.sizeBytes ?: -1L }
         }
     }
+    val showEmptyLibrary = files.isEmpty() && !page.loading && filter == FileTypeFilter.All
+    val showMatchCount = query.isNotBlank() || filter != FileTypeFilter.All
+    val showNoMatches = showMatchCount && visible.isEmpty() && !page.loading && !showEmptyLibrary
     val firstFileId = visible.firstOrNull()?.id
     var previousFirstId by rememberSaveable { mutableStateOf<String?>(null) }
     if (previousFirstId != firstFileId) {
@@ -375,10 +377,11 @@
     BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
         val wide = maxWidth >= 840.dp && files.isNotEmpty()
         val selected = visible.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()
+        val controlsWidth = if (wide && selected == null) 0.5f else 1f
         Row(Modifier.widthIn(max = if (wide) 1080.dp else 600.dp).fillMaxSize()) {
             Column(Modifier.weight(1f)) {
                 toolTransition.AnimatedContent(
-                    modifier = Modifier.fillMaxWidth(),
+                    modifier = Modifier.fillMaxWidth(controlsWidth),
                     transitionSpec = {
                         (fadeIn(tween(appsToolPanelDurationMillis)) togetherWith fadeOut(tween(appsToolPanelDurationMillis)))
                             .using(SizeTransform { _, _ -> tween(appsToolPanelDurationMillis) })
@@ -398,7 +401,7 @@
                     }
                 }
                 page.feedback?.let { feedback ->
-                    Box(Modifier.padding(start = 20.dp, top = listInset, end = 20.dp)) {
+                    Box(Modifier.fillMaxWidth(controlsWidth).padding(start = 20.dp, top = listInset, end = 20.dp)) {
                         LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                     }
                 }
@@ -406,10 +409,13 @@
                     state = listState,
                     modifier = Modifier.fillMaxWidth().weight(1f).appsScrollbar(listState),
                     contentPadding = PaddingValues(
-                        start = 12.dp, end = 12.dp, top = listTopInset, bottom = listInset,
+                        start = 12.dp, end = 12.dp, top = listTopInset,
+                        bottom = if (showNoMatches) listTopInset else listInset,
                     ),
+                    verticalArrangement = if (showNoMatches) Arrangement.Center else Arrangement.Top,
+                    horizontalAlignment = if (showNoMatches) Alignment.CenterHorizontally else Alignment.Start,
                 ) {
-                    if (files.isEmpty() && !page.loading && filter == FileTypeFilter.All) {
+                    if (showEmptyLibrary) {
                         item(key = "empty", contentType = AppsListContent.Empty) {
                             LibraryEmptyState(
                                 R.drawable.library_empty_folder,
@@ -421,8 +427,8 @@
                                 if (page.installedAppsHidden) R.string.library_show_installed_apps_hint else R.string.library_empty_files,
                             )
                         }
-                    } else if (files.isNotEmpty() || !page.loading) {
-                        if (query.isNotBlank() || filter != FileTypeFilter.All) {
+                    } else {
+                        if (showMatchCount && (visible.isNotEmpty() || showNoMatches)) {
                             item(key = "search-count", contentType = AppsListContent.MatchCount) { SearchCount(visible.size) }
                         }
                         items(visible, key = ProductFile::id, contentType = { AppsListContent.Package }) { file ->
@@ -483,9 +489,6 @@
                         }
                     }
                 }
-            } else if (wide) {
-                // Keep the search field in place when the current filter has no matches.
-                Spacer(Modifier.weight(1f))
             }
         }
         if (page.loading) {
```

### Patch 32

Apply the saved light or dark appearance before the first app frame.

<!-- patch-file: 32.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -23,11 +23,14 @@
 import app.pwhs.universalinstaller.presentation.product.ProductTab
 import app.pwhs.universalinstaller.presentation.product.ProductPhase
 import app.pwhs.universalinstaller.presentation.product.ProductProblem
+import app.pwhs.universalinstaller.presentation.product.ProductTheme
 import kotlinx.coroutines.CoroutineStart
 import kotlinx.coroutines.async
 import kotlinx.coroutines.cancel
+import kotlinx.coroutines.cancelAndJoin
 import kotlinx.coroutines.delay
 import kotlinx.coroutines.flow.first
+import kotlinx.coroutines.job
 import kotlinx.coroutines.runBlocking
 import kotlinx.coroutines.withTimeout
 import kotlinx.coroutines.withTimeoutOrNull
@@ -41,12 +44,40 @@
 import java.util.zip.ZipOutputStream
 import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
+import org.junit.Assert.assertNull
 import org.junit.Assert.assertThrows
 import org.junit.Assert.assertTrue
 import org.junit.Assume.assumeTrue
 import org.junit.Test
 
 class ProductStartupTest {
+    @Test
+    fun startupWaitsForTheSavedAppearance() {
+        val instrumentation = InstrumentationRegistry.getInstrumentation()
+        val application = ApplicationProvider.getApplicationContext<Application>()
+        val journal = InstallerJournal(application)
+        val previousTheme = runBlocking { journal.read().theme }
+        lateinit var model: ProductViewModel
+        try {
+            runBlocking { journal.edit { it.copy(theme = ProductTheme.Dark.name) } }
+            var initialTheme: ProductTheme? = null
+            instrumentation.runOnMainSync {
+                model = ProductViewModel(application, SavedStateHandle())
+                initialTheme = model.theme.value
+            }
+            assertNull(initialTheme)
+            val appearance = runBlocking {
+                withTimeout(5_000) { model.theme.first { it == ProductTheme.Dark } }
+            }
+            assertEquals(ProductTheme.Dark, appearance)
+        } finally {
+            runBlocking {
+                model.viewModelScope.coroutineContext.job.cancelAndJoin()
+                journal.edit { it.copy(theme = previousTheme) }
+            }
+        }
+    }
+
     @Test
     fun deviceApkPreviewReadsTheManifestWithoutOpeningUnrelatedAssets() {
         val application = ApplicationProvider.getApplicationContext<Application>()
--- a/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
@@ -8,11 +8,14 @@
 import android.content.Intent
 import android.content.IntentSender
 import android.content.pm.PackageManager
+import android.content.res.Configuration
+import android.graphics.drawable.ColorDrawable
 import android.net.Uri
 import android.os.Build
 import android.os.Bundle
 import android.provider.DocumentsContract
 import android.provider.Settings
+import android.view.ViewTreeObserver
 import android.widget.Toast
 import androidx.activity.ComponentActivity
 import androidx.activity.compose.BackHandler
@@ -20,12 +23,11 @@
 import androidx.activity.enableEdgeToEdge
 import androidx.activity.result.contract.ActivityResultContracts
 import androidx.activity.viewModels
-import androidx.compose.foundation.isSystemInDarkTheme
 import androidx.compose.runtime.LaunchedEffect
-import androidx.compose.runtime.SideEffect
 import androidx.compose.runtime.getValue
 import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.setValue
+import androidx.compose.ui.graphics.toArgb
 import androidx.core.content.IntentCompat
 import androidx.core.content.edit
 import androidx.core.net.toUri
@@ -45,9 +47,11 @@
 import app.pwhs.universalinstaller.presentation.product.ProductScreen
 import app.pwhs.universalinstaller.presentation.product.ProductTheme
 import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
+import app.pwhs.universalinstaller.presentation.product.productColorScheme
 import app.pwhs.universalinstaller.state.ProductEffect
 import app.pwhs.universalinstaller.state.ProductViewModel
 import app.pwhs.universalinstaller.state.packageMimeType
+import kotlinx.coroutines.flow.filterNotNull
 import kotlinx.coroutines.launch
 
 class MainActivity : ComponentActivity() {
@@ -103,7 +107,34 @@
             savedInstanceState?.getBoolean(SYSTEM_RETURN_FIRST_VISIT) == true)
         welcomeSeen = getPreferences(MODE_PRIVATE).getBoolean(WELCOME_SEEN, false)
         enableEdgeToEdge()
+        val decorView = window.decorView
+        var appliedDarkAppearance by mutableStateOf<Boolean?>(null)
+        // Keep the launch window visible until the saved appearance is applied.
+        decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
+            override fun onPreDraw(): Boolean {
+                if (appliedDarkAppearance == null) return false
+                decorView.viewTreeObserver.removeOnPreDrawListener(this)
+                return true
+            }
+        })
+        lifecycleScope.launch {
+            model.theme.filterNotNull().collect { theme ->
+                val dark = when (theme) {
+                    ProductTheme.Dark -> true
+                    ProductTheme.Light -> false
+                    ProductTheme.System ->
+                        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
+                }
+                WindowCompat.getInsetsController(window, decorView).apply {
+                    isAppearanceLightStatusBars = !dark
+                    isAppearanceLightNavigationBars = !dark
+                }
+                window.setBackgroundDrawable(ColorDrawable(productColorScheme(dark).background.toArgb()))
+                appliedDarkAppearance = dark
+            }
+        }
         setContent {
+            val dark = appliedDarkAppearance ?: return@setContent
             val currentPage by model.page.collectAsStateWithLifecycle()
             val pickerPage by model.pickerPage.collectAsStateWithLifecycle()
             val page = pickerPage ?: currentPage
@@ -114,19 +145,7 @@
             LaunchedEffect(screen, analyticsEnabled, started, lifecycleState) {
                 if ((started || page is ProductPage.Result) && lifecycleState == Lifecycle.State.RESUMED) model.visibleScreen(screen, analyticsEnabled)
             }
-            val theme by model.theme.collectAsStateWithLifecycle()
             val finishingUninstall by model.finishingUninstall.collectAsStateWithLifecycle()
-            val dark = when (theme) {
-                ProductTheme.Dark -> true
-                ProductTheme.Light -> false
-                ProductTheme.System -> isSystemInDarkTheme()
-            }
-            SideEffect {
-                WindowCompat.getInsetsController(window, window.decorView).apply {
-                    isAppearanceLightStatusBars = !dark
-                    isAppearanceLightNavigationBars = !dark
-                }
-            }
             PureAppsTheme(darkTheme = dark) {
                 ProvideAdaptiveLayoutInfo(this) {
                     BackHandler(enabled = page !is ProductPage.Home) { model.action(ProductAction.Back) }
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductTheme.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductTheme.kt
@@ -120,10 +120,12 @@
     labelLarge = NativeTypography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, textDirection = TextDirection.Content),
 )
 
+internal fun productColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) Dark else Light
+
 @Composable
 fun PureAppsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
     MaterialTheme(
-        colorScheme = if (darkTheme) Dark else Light,
+        colorScheme = productColorScheme(darkTheme),
         shapes = ProductShapes,
         typography = ProductTypography,
         content = content,
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -126,7 +126,7 @@
     val finishingUninstall = mutableFinishingUninstall.asStateFlow()
     private val picker = PackagePickerSession(resolver, viewModelScope)
     val pickerPage = picker.page
-    private val mutableTheme = MutableStateFlow(ProductTheme.System)
+    private val mutableTheme = MutableStateFlow<ProductTheme?>(null)
     val theme = mutableTheme.asStateFlow()
     private val pendingEffects = Channel<ProductEffect>(Channel.BUFFERED)
     val effects = pendingEffects.receiveAsFlow()
@@ -189,8 +189,8 @@
     private val startup = viewModelScope.launch {
         attempt {
             snapshot = journal.read()
+            mutableTheme.value = runCatching { ProductTheme.valueOf(snapshot.theme) }.getOrDefault(ProductTheme.System)
             restoreDeviceAppsIndex()
-            mutableTheme.value = runCatching { ProductTheme.valueOf(snapshot.theme) }.getOrDefault(ProductTheme.System)
             refreshGrants()
             snapshot = journal.edit { state ->
                 val merged = state.consolidateFiles(::documentKey, persistedReadGrants)
@@ -205,6 +205,7 @@
             val keep = listOfNotNull(activeId, plan?.operationId).toSet()
             if (!unknownSession) viewModelScope.launch { attempt { inspector.prune(keep) } }
         }
+        if (mutableTheme.value == null) mutableTheme.value = ProductTheme.System
     }
 
     fun analyticsEntry(source: AnalyticsSource) = visit.entry(source)
@@ -1850,7 +1851,8 @@
                 )
             })
             Destination.Settings -> ProductPage.Settings(
-                mutableTheme.value, BuildConfig.VERSION_NAME, links.keys, showInstalledApps = !snapshot.hideInstalledApps,
+                mutableTheme.value ?: ProductTheme.System, BuildConfig.VERSION_NAME, links.keys,
+                showInstalledApps = !snapshot.hideInstalledApps,
                 showSystemApps = snapshot.showSystemApps,
             )
             Destination.Feedback -> ProductPage.Feedback
```

### Patch 33

Cache file locations, signing fingerprints, and installed-app permissions as part of preparing app details.

<!-- patch-file: 33.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -17,6 +17,7 @@
 import app.pwhs.core.install.readDevicePackagePreview
 import app.pwhs.universalinstaller.BuildConfig
 import app.pwhs.universalinstaller.presentation.product.DeviceAccess
+import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductAction
 import app.pwhs.universalinstaller.presentation.product.ProductFile
 import app.pwhs.universalinstaller.presentation.product.ProductPage
@@ -39,6 +40,7 @@
 import java.util.UUID
 import java.util.concurrent.CountDownLatch
 import java.util.concurrent.TimeUnit
+import java.util.zip.CRC32
 import java.util.zip.ZipEntry
 import java.util.zip.ZipFile
 import java.util.zip.ZipOutputStream
@@ -122,7 +124,9 @@
             selectedAtMillis = 1L, packageName = application.packageName, installed = true,
             installedOnly = true, installedFromPlayStore = true,
         )
-        runBlocking { index.save(DeviceAppsSnapshot(emptyList(), listOf(installed), emptyMap())) }
+        val details = InstalledAppDetails("1.0", 24, 1L, listOf(InstalledPermission("android.permission.INTERNET", "Internet", true)))
+        val installedApps = mapOf(application.packageName to InstalledAppPreview(installed.name, canOpenApp = true, details = details))
+        runBlocking { index.save(DeviceAppsSnapshot(emptyList(), listOf(installed), installedApps)) }
         lateinit var model: ProductViewModel
         instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
         try {
@@ -133,6 +137,8 @@
                 val review = (model.page.value as ProductPage.Review).packageReview
                 assertFalse(review.canShare)
                 assertTrue(review.canSharePlayStoreLink)
+                assertEquals(details.permissions, review.installedPermissions)
+                assertEquals(details.version, review.version)
                 model.action(ProductAction.ShareReviewedFile)
             }
             val effect = runBlocking { withTimeout(5_000) { model.effects.first() } }
@@ -390,6 +396,10 @@
             assertEquals(fixture.length(), review.sizeBytes)
             assertEquals(BuildConfig.VERSION_NAME, review.version)
             assertEquals(application.applicationInfo.minSdkVersion, review.minSdk)
+            assertEquals(fixture.parentFile?.canonicalPath, review.fileLocation)
+            assertTrue("App details should open with a folder shortcut", review.fileBrowserUri != null)
+            assertTrue("App details should open with a certificate fingerprint", review.signerFingerprints.isNotEmpty())
+            assertTrue("App details should open with granted permissions", review.installedPermissions?.any { it.granted == true } == true)
             assertTrue(model.page.value is ProductPage.Files)
             val effect = runBlocking { withTimeout(5_000) { model.effects.first() } }
             assertEquals(ProductEffect.OpenApp(application.packageName, activityName = null), effect)
@@ -439,7 +449,9 @@
         val application = ApplicationProvider.getApplicationContext<Application>()
         val fixture = File.createTempFile("PureAppsUninstall-", ".apks", application.cacheDir)
         try {
-            writeApksFixture(application, fixture)
+            writeApksFixture(application, fixture, stored = true)
+            val details = checkNotNull(readDevicePackagePreview(fixture, application.cacheDir) {})
+            assertTrue(details.signerFingerprints.isNotEmpty())
             // The resolved file is already available. Reading through the provider would fail.
             val source = Uri.parse("content://${application.packageName}.missing-provider/${fixture.name}")
             val relation = runBlocking {
@@ -461,6 +473,8 @@
             val source = Uri.parse("content://${application.packageName}.missing-provider/${fixture.name}")
             val plan = inspector.inspectLocalBundle(source, fixture)
             try {
+                val preview = checkNotNull(readDevicePackagePreview(fixture, application.cacheDir) {})
+                assertEquals(plan.signerFingerprints, preview.signerFingerprints)
                 inspector.verify(plan, freshlyInspected = true)
                 val apk = plan.apkFiles.single()
                 val modifiedAt = apk.lastModified()
@@ -484,10 +498,18 @@
         }
     }
 
-    private fun writeApksFixture(application: Application, fixture: File) {
+    private fun writeApksFixture(application: Application, fixture: File, stored: Boolean = false) {
+        val apk = File(application.applicationInfo.sourceDir)
+        val entry = ZipEntry("base.apk")
+        if (stored) {
+            val bytes = apk.readBytes()
+            entry.method = ZipEntry.STORED
+            entry.size = bytes.size.toLong()
+            entry.crc = CRC32().apply { update(bytes) }.value
+        }
         ZipOutputStream(fixture.outputStream().buffered()).use { archive ->
-            archive.putNextEntry(ZipEntry("base.apk"))
-            File(application.applicationInfo.sourceDir).inputStream().use { it.copyTo(archive) }
+            archive.putNextEntry(entry)
+            apk.inputStream().use { it.copyTo(archive) }
             archive.closeEntry()
         }
     }
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -125,7 +125,8 @@
                 else -> ReviewActions(page, onAction, progress)
             }
             val onOpenFolder = { onAction(ProductAction.OpenFileLocation) }.takeIf { result == null }
-            PackageDetails(page.packageReview, onOpenFolder, showCertificate = !page.inspecting && result?.reviewFailure != true)
+            PackageDetails(page.packageReview, onOpenFolder, showCertificate = result?.reviewFailure != true &&
+                (!page.inspecting || page.packageReview.signerFingerprints.isNotEmpty()))
         }
     }
 }
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -161,6 +161,7 @@
     val installedFromPlayStore: Boolean? = null,
     val version: String? = null,
     val minSdk: Int? = null,
+    val archiveDetails: ArchiveDetails? = null,
 ) {
     val storageDateMillis get() = addedAtMillis ?: modifiedAtMillis
     val appsDisplayName get() = installedAppLabel?.takeIf { installed } ?: name
@@ -198,6 +199,14 @@
     val hasMatchingInstall get() = problem == null && relation == ProductRelation.Update
 }
 
+@Serializable
+data class ArchiveDetails(
+    val location: String?,
+    val browserUri: String?,
+    val signerFingerprints: List<String>,
+)
+
+@Serializable
 data class InstalledPermission(val name: String, val label: String?, val granted: Boolean?)
 
 data class ProductResult(
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
@@ -2,6 +2,7 @@
 
 import android.util.AtomicFile
 import androidx.compose.ui.graphics.ImageBitmap
+import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductFile
 import java.io.File
 import java.io.IOException
@@ -19,6 +20,15 @@
     @Transient val icon: ImageBitmap? = null,
     val canOpenApp: Boolean,
     val systemApp: Boolean = false,
+    val details: InstalledAppDetails? = null,
+)
+
+@Serializable
+internal data class InstalledAppDetails(
+    val version: String,
+    val minSdk: Int?,
+    val firstInstalledAtMillis: Long?,
+    val permissions: List<InstalledPermission>,
 )
 
 @Serializable
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DevicePackageFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DevicePackageFiles.kt
@@ -111,11 +111,15 @@
 
     fun folderDocumentUri(context: Context, uri: Uri): Uri? {
         val file = resolve(context, uri) ?: return null
+        return folderDocumentUri(context, file, roots(context))
+    }
+
+    fun folderDocumentUri(context: Context, file: File, roots: List<File>): Uri? {
         val parent = file.parentFile ?: return null
         val storage = context.getSystemService(StorageManager::class.java)
         val volume = storage.getStorageVolume(file) ?: return null
         val volumeId = if (volume.isPrimary) "primary" else volume.uuid ?: return null
-        val root = roots(context).filter { allowedRelativePath(it, file) }.maxByOrNull { it.path.length } ?: return null
+        val root = roots.filter { allowedRelativePath(it, file) }.maxByOrNull { it.path.length } ?: return null
         val relativePath = parent.relativeTo(root).invariantSeparatorsPath
         return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY, "$volumeId:$relativePath")
     }
--- a/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
@@ -2,6 +2,7 @@
 
 import android.content.Context
 import android.util.AtomicFile
+import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
 import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.sync.Mutex
 import kotlinx.coroutines.sync.withLock
@@ -27,6 +28,7 @@
     val packageName: String? = null,
     val version: String? = null,
     val minSdk: Int? = null,
+    val archiveDetails: ArchiveDetails? = null,
 )
 
 @Serializable
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -48,6 +48,7 @@
 import app.pwhs.universalinstaller.BuildConfig
 import app.pwhs.universalinstaller.R
 import android.provider.DocumentsContract
+import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
 import app.pwhs.universalinstaller.presentation.product.DeviceAccess
 import app.pwhs.universalinstaller.presentation.product.FileTypeFilter
 import app.pwhs.universalinstaller.presentation.product.ProductAction
@@ -673,9 +674,9 @@
         val systemApp = preview.systemApp || preview.packageName?.let(::isInstalledSystemApp) == true
         val canShare = !systemApp && uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT &&
             (preview.canShare || hasReadGrant(uri))
-        val directory = uri?.takeIf { DevicePackageFiles.owns(app, it) }?.let(::reviewFileDirectory)
+        val directory = preview.fileLocation ?: uri?.let(::reviewFileDirectory)
         val pendingReview = ProductPage.Review(
-            preview.copy(canShare = canShare, systemApp = systemApp, fileLocation = directory ?: preview.fileLocation),
+            preview.copy(canShare = canShare, systemApp = systemApp, fileLocation = directory),
             inspecting = true,
             requestedAction = ProductAction.Install.takeIf { request == FileRequest.Install },
             canQueueInstall = initialReview != null && request == FileRequest.Review,
@@ -732,6 +733,14 @@
                         DevicePackageFiles.readDates(app, uri, currentCoroutineContext()::ensureActive)
                     } else readDocumentDates(resolver, uri)
                 }
+                val archiveDetails = onDevice?.archiveDetails?.copy(signerFingerprints = inspected.signerFingerprints)
+                    ?: withContext(Dispatchers.IO) {
+                        ArchiveDetails(
+                            reviewFileDirectory(uri),
+                            reviewBrowserUri(uri)?.toString(),
+                            inspected.signerFingerprints,
+                        )
+                    }
                 val item = SelectedFile(
                     previous?.id ?: UUID.randomUUID().toString(),
                     if (previous != null && previous.uri in persistedReadGrants && uri.toString() !in persistedReadGrants)
@@ -743,6 +752,7 @@
                     packageName = inspected.packageName,
                     version = inspected.versionName ?: inspected.versionCode.toString(),
                     minSdk = inspected.minSdk,
+                    archiveDetails = archiveDetails,
                 )
                 val old = snapshot.files
                 snapshot = journal.edit { state ->
@@ -825,6 +835,8 @@
             InstalledRelation.UNKNOWN, InstalledRelation.SIGNATURE_CONFLICT -> false
         }
         val installedPreview = if (matchesInstalledApp) installedPackages?.get(inspected.packageName) else null
+        val installedDetails = installedPreview?.details
+        val archiveDetails = selected?.archiveDetails ?: source?.let { deviceFiles[it.toString()]?.archiveDetails }
         val previousReview = (mutablePage.value as? ProductPage.Review)?.packageReview
             ?.takeIf { it.packageName == inspected.packageName }
         val systemApp = previousReview?.systemApp == true || isInstalledSystemApp(inspected.packageName)
@@ -837,12 +849,16 @@
                 signerFingerprints = inspected.signerFingerprints,
                 addedAtMillis = selected?.addedAtMillis,
                 modifiedAtMillis = selected?.modifiedAtMillis,
-                fileLocation = source?.let(::reviewFileDirectory) ?: selected?.sourceLabel,
+                fileLocation = archiveDetails?.location ?: source?.let(::reviewFileDirectory) ?: selected?.sourceLabel,
+                fileBrowserUri = archiveDetails?.browserUri?.toUri(),
                 relation = if (matchesInstalledApp) ProductRelation.Update else ProductRelation.Unknown,
                 problem = problem,
                 assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
                 icon = icon,
                 installedAppLabel = installedPreview?.label,
+                installedMinSdk = installedDetails?.minSdk,
+                firstInstalledAtMillis = installedDetails?.firstInstalledAtMillis,
+                installedPermissions = installedDetails?.permissions,
                 canOpenApp = problem == null && matchesInstalledApp &&
                     (installedPreview?.canOpenApp == true || previousReview?.canOpenApp == true),
                 canShare = !systemApp && source != null && hasReadGrant(source),
@@ -850,21 +866,22 @@
             ),
         )
         mutablePage.value = review
-        val canBrowse = Build.VERSION.SDK_INT >= 26 && source != null
-        if (matchesInstalledApp || canBrowse) {
+        val needsFolder = Build.VERSION.SDK_INT >= 26 && source != null && archiveDetails == null
+        val needsInstalledDetails = matchesInstalledApp && (installedDetails == null || icon == null)
+        if (needsInstalledDetails || needsFolder) {
             viewModelScope.launch {
                 val updatedReview = withContext(Dispatchers.IO) {
-                    val installed = if (matchesInstalledApp) installedPackageInfo(inspected.packageName) else null
+                    val installed = if (needsInstalledDetails) installedPackageInfo(inspected.packageName) else null
                     val application = installed?.applicationInfo
                     review.packageReview.copy(
                         icon = icon ?: application?.let(::loadInstalledIcon),
                         installedAppLabel = application?.let(::loadInstalledLabel) ?: installedPreview?.label,
-                        installedMinSdk = application?.minSdkVersion?.takeIf { it > 0 },
-                        firstInstalledAtMillis = installed?.firstInstallTime?.takeIf { it > 0 },
-                        installedPermissions = installed?.let(::readInstalledPermissions),
-                        fileBrowserUri = if (canBrowse) source?.let(::reviewBrowserUri) else null,
-                        canOpenApp = review.packageReview.hasMatchingInstall && installed != null &&
-                            app.packageManager.getLaunchIntentForPackage(inspected.packageName) != null,
+                        installedMinSdk = installedDetails?.minSdk ?: application?.minSdkVersion?.takeIf { it > 0 },
+                        firstInstalledAtMillis = installedDetails?.firstInstalledAtMillis ?: installed?.firstInstallTime?.takeIf { it > 0 },
+                        installedPermissions = installedDetails?.permissions ?: installed?.let { readInstalledPermissions(it) },
+                        fileBrowserUri = if (needsFolder) reviewBrowserUri(source) else review.packageReview.fileBrowserUri,
+                        canOpenApp = review.packageReview.canOpenApp || (installed != null && review.packageReview.hasMatchingInstall &&
+                            app.packageManager.getLaunchIntentForPackage(inspected.packageName) != null),
                     )
                 }
                 if (mutablePage.value === review) {
@@ -1411,21 +1428,28 @@
     }
 
     private fun showInstalledAppDetails(packageName: String, launcher: ProductFile?, archive: ProductReview? = null) {
-        val label = launcher?.appsDisplayName ?: archive?.installedAppLabel
-        val systemApp = launcher?.systemApp ?: isInstalledSystemApp(packageName)
+        val indexed = installedPackages?.get(packageName)
+        val details = indexed?.details
+        val label = launcher?.appsDisplayName ?: indexed?.label ?: archive?.installedAppLabel
+        val systemApp = launcher?.systemApp ?: indexed?.systemApp ?: isInstalledSystemApp(packageName)
         val preview = ProductReview(
             appLabel = label ?: packageName, fileName = "", packageName = packageName, format = "", sizeBytes = launcher?.sizeBytes,
-            icon = launcher?.installedIcon ?: archive?.icon, installedAppLabel = label,
-            canOpenApp = launcher != null || archive?.canOpenApp == true,
+            icon = launcher?.installedIcon ?: indexed?.icon ?: archive?.icon, installedAppLabel = label,
+            canOpenApp = launcher != null || indexed?.canOpenApp == true || archive?.canOpenApp == true,
             relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true,
-            modifiedAtMillis = launcher?.modifiedAtMillis, firstInstalledAtMillis = launcher?.addedAtMillis,
+            version = details?.version ?: launcher?.version, minSdk = details?.minSdk ?: launcher?.minSdk,
+            modifiedAtMillis = launcher?.modifiedAtMillis,
+            firstInstalledAtMillis = details?.firstInstalledAtMillis ?: launcher?.addedAtMillis,
+            installedMinSdk = details?.minSdk,
+            installedPermissions = details?.permissions,
             canSharePlayStoreLink = !systemApp && (launcher?.installedFromPlayStore ?: isPlayStoreInstall(packageName)),
             systemApp = systemApp,
         )
         val page = ProductPage.Review(preview)
         mutablePage.value = page
+        if (details != null && launcher != null && preview.icon != null) return
         viewModelScope.launch {
-            val details = withContext(Dispatchers.IO) {
+            val updated = withContext(Dispatchers.IO) {
                 val info = installedPackageInfo(packageName) ?: return@withContext null
                 val application = info.applicationInfo
                 val installedLabel = label ?: application?.let(::loadInstalledLabel)
@@ -1440,11 +1464,11 @@
                     minSdk = minSdk, installedMinSdk = minSdk,
                     modifiedAtMillis = info.lastUpdateTime.takeIf { it > 0 },
                     firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
-                    installedPermissions = readInstalledPermissions(info),
+                    installedPermissions = details?.permissions ?: readInstalledPermissions(info),
                 )
             }
             if (mutablePage.value === page) {
-                if (details != null) mutablePage.value = page.copy(packageReview = details) else refreshDeviceFiles()
+                if (updated != null) mutablePage.value = page.copy(packageReview = updated) else refreshDeviceFiles()
             }
         }
     }
@@ -1456,6 +1480,9 @@
             else -> return null
         }
         val file = files.firstOrNull { it.id == id && it.available } ?: return null
+        val installed = installedPackages?.get(file.packageName)?.takeIf { file.installed }
+        val details = installed?.details
+        val archive = file.archiveDetails
         return ProductReview(
             appLabel = file.appsDisplayName,
             fileName = file.name,
@@ -1465,12 +1492,17 @@
             version = file.version,
             minSdk = file.minSdk,
             icon = file.installedIcon,
+            signerFingerprints = archive?.signerFingerprints.orEmpty(),
             installedAppLabel = file.installedAppLabel,
             installedOnDevice = file.installed,
-            canOpenApp = file.installed && installedPackages?.get(file.packageName)?.canOpenApp == true,
+            canOpenApp = installed?.canOpenApp == true,
             addedAtMillis = file.addedAtMillis,
             modifiedAtMillis = file.modifiedAtMillis,
-            fileLocation = file.sourceLabel,
+            fileLocation = archive?.location ?: file.sourceLabel,
+            fileBrowserUri = archive?.browserUri?.toUri(),
+            installedMinSdk = details?.minSdk,
+            firstInstalledAtMillis = details?.firstInstalledAtMillis,
+            installedPermissions = details?.permissions,
             canShare = file.canShare,
             systemApp = file.systemApp,
         )
@@ -1650,31 +1682,30 @@
         if (deviceScan?.isActive != true) {
             val publishPartialResults = hasDeviceAccess && !initialAppsScanComplete && deviceFiles.isEmpty()
             val previousLauncherApps = launcherApps.associateBy(ProductFile::packageName)
+            val previousFiles = deviceFiles
             val showSystemApps = snapshot.showSystemApps
             deviceScan = viewModelScope.launch {
                 val (files, installed) = withContext(Dispatchers.IO) {
                     val scope = currentCoroutineContext()
                     val discovered = linkedMapOf<String, ProductFile>()
-                    val visibleApps = scanLauncherApps(previousLauncherApps, showSystemApps, scope::ensureActive)
-                    val installed = visibleApps.associateTo(mutableMapOf()) { file ->
-                        checkNotNull(file.packageName) to InstalledAppPreview(
-                            file.installedAppLabel, file.installedIcon, canOpenApp = true, systemApp = file.systemApp,
-                        )
-                    }
+                    val installed = mutableMapOf<String, InstalledAppPreview>()
+                    val permissionLabels = mutableMapOf<String, String?>()
+                    val visibleApps = scanLauncherApps(previousLauncherApps, showSystemApps, installed, permissionLabels, scope::ensureActive)
                     val checkedPackages = installed.keys.toMutableSet()
                     withContext(Dispatchers.Main) {
                         launcherApps = visibleApps
+                        installedPackages = installedPackages.orEmpty() + installed
                         refreshAppsAfterScan()
                     }
                     fun checkInstalled(name: String) {
                         scope.ensureActive()
                         if (!checkedPackages.add(name)) return
-                        installedAppPreview(name)?.let { installed[name] = it }
+                        installedAppPreview(name, permissionLabels)?.let { installed[name] = it }
                     }
                     savedPackages.forEach(::checkInstalled)
-                    val packages = if (hasDeviceAccess) {
-                        scanDevicePackages(DevicePackageFiles.roots(app), scope::ensureActive)
-                    } else emptySequence()
+                    val roots = if (hasDeviceAccess) DevicePackageFiles.roots(app) else emptyList()
+                    val folders = mutableMapOf<File?, Uri?>()
+                    val packages = scanDevicePackages(roots, scope::ensureActive)
                     val batches = if (publishPartialResults) firstDeviceScanBatches(packages) else packages.chunked(200)
                     for (batch in batches) {
                         val addedDates = DevicePackageFiles.indexedAddedDates(app, batch, scope::ensureActive)
@@ -1683,13 +1714,29 @@
                             val name = safeDisplayFileName(file.name) ?: continue
                             val modifiedAt = file.lastModified().takeIf { it > 0 }
                             val addedAt = addedDates[file.path] ?: DevicePackageFiles.creationDate(file)
-                            val id = DevicePackageFiles.uri(app, file).toString()
-                            val preview = readDevicePackagePreview(file, scope::ensureActive)
-                            preview?.packageName?.let(::checkInstalled)
-                            discovered[id] = ProductFile(id, name, packageExtension(file)!!, file.length(),
-                                modifiedAt ?: 0L, sourceLabel = safeDisplayFileName(file.parentFile?.name),
-                                discovered = true, addedAtMillis = addedAt, modifiedAtMillis = modifiedAt,
-                                packageName = preview?.packageName, version = preview?.version, minSdk = preview?.minSdk)
+                            val uri = DevicePackageFiles.uri(app, file)
+                            val id = uri.toString()
+                            val bytes = file.length()
+                            val cached = previousFiles[id]?.takeIf {
+                                it.archiveDetails != null && it.sizeBytes == bytes && it.modifiedAtMillis == modifiedAt
+                            }
+                            val row = if (cached != null) cached.copy(addedAtMillis = addedAt) else {
+                                val preview = readDevicePackagePreview(file, app.cacheDir, scope::ensureActive)
+                                val folder = folders.getOrPut(file.parentFile) {
+                                    if (Build.VERSION.SDK_INT >= 26) {
+                                        runCatching { DevicePackageFiles.folderDocumentUri(app, file, roots) }.getOrNull()
+                                    } else null
+                                }
+                                ProductFile(id, name, packageExtension(file)!!, bytes,
+                                    modifiedAt ?: 0L, sourceLabel = safeDisplayFileName(file.parentFile?.name),
+                                    discovered = true, addedAtMillis = addedAt, modifiedAtMillis = modifiedAt,
+                                    packageName = preview?.packageName, version = preview?.version, minSdk = preview?.minSdk,
+                                    archiveDetails = ArchiveDetails(safeDisplayFileName(file.parent), folder?.toString(),
+                                        preview?.signerFingerprints.orEmpty()),
+                                )
+                            }
+                            row.packageName?.let(::checkInstalled)
+                            discovered[id] = row
                         }
                         if (publishPartialResults && discovered.isNotEmpty()) {
                             val checkedFiles = discovered.toMap()
@@ -1739,7 +1786,7 @@
         val format = packageFileFormat(file.filename) ?: file.format
         ProductFile(file.id, file.filename, format, file.bytes, file.selectedAt, available, file.sourceLabel,
             addedAtMillis = file.addedAtMillis, modifiedAtMillis = file.modifiedAtMillis, packageName = savedPackageName(file),
-            version = file.version, minSdk = file.minSdk)
+            version = file.version, minSdk = file.minSdk, archiveDetails = file.archiveDetails)
     }
 
     private fun savedPackageName(file: SelectedFile): String? = file.packageName
@@ -1747,7 +1794,9 @@
 
     @Suppress("DEPRECATION")
     private fun scanLauncherApps(
-        previousApps: Map<String?, ProductFile>, showSystemApps: Boolean, checkActive: () -> Unit,
+        previousApps: Map<String?, ProductFile>, showSystemApps: Boolean,
+        installed: MutableMap<String, InstalledAppPreview>, permissionLabels: MutableMap<String, String?>,
+        checkActive: () -> Unit,
     ): List<ProductFile> {
         val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
         return app.packageManager.queryIntentActivities(launcher, 0).asSequence()
@@ -1758,18 +1807,21 @@
                 checkActive()
                 val systemApp = application.isSystemApp()
                 if (systemApp && !showSystemApps) return@mapNotNull null
-                val info = installedPackageInfo(application.packageName, flags = 0) ?: return@mapNotNull null
-                val firstInstalled = info.firstInstallTime.takeIf { it > 0 }
+                val info = installedPackageInfo(application.packageName) ?: return@mapNotNull null
+                val details = installedAppDetails(info, permissionLabels)
+                val firstInstalled = details.firstInstalledAtMillis
                 val lastUpdated = info.lastUpdateTime.takeIf { it > 0 }
                 val label = loadInstalledLabel(application) ?: application.packageName
                 val icon = previousApps[application.packageName]?.takeIf { it.modifiedAtMillis == lastUpdated }?.installedIcon
                     ?: loadInstalledIcon(application)
+                installed[application.packageName] = InstalledAppPreview(label, icon, canOpenApp = true, systemApp, details)
                 ProductFile(
                     id = "installed:${application.packageName}", name = label, format = "", sizeBytes = installedAppSize(application),
                     selectedAtMillis = firstInstalled ?: 0L, addedAtMillis = firstInstalled,
                     modifiedAtMillis = lastUpdated, packageName = application.packageName,
                     installed = true, installedIcon = icon, installedAppLabel = label, installedOnly = true,
                     systemApp = systemApp, installedFromPlayStore = isPlayStoreInstall(application.packageName),
+                    version = details.version, minSdk = details.minSdk,
                 )
             }.toList()
     }
@@ -1801,12 +1853,16 @@
         null
     }
 
-    private fun installedAppPreview(packageName: String): InstalledAppPreview? {
-        val application = installedApplication(packageName) ?: return null
+    private fun installedAppPreview(
+        packageName: String, permissionLabels: MutableMap<String, String?> = mutableMapOf(),
+    ): InstalledAppPreview? {
+        val info = installedPackageInfo(packageName) ?: return null
+        val application = info.applicationInfo ?: return null
         return InstalledAppPreview(
             loadInstalledLabel(application), loadInstalledIcon(application),
             canOpenApp = runCatching { app.packageManager.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false),
             systemApp = application.isSystemApp(),
+            details = installedAppDetails(info, permissionLabels),
         )
     }
 
@@ -1819,14 +1875,26 @@
         null
     }
 
-    private fun readInstalledPermissions(installed: PackageInfo): List<InstalledPermission> {
+    private fun installedAppDetails(info: PackageInfo, permissionLabels: MutableMap<String, String?>) = InstalledAppDetails(
+        version = safeDisplayFileName(info.versionName) ?: PackageInfoCompat.getLongVersionCode(info).toString(),
+        minSdk = info.applicationInfo?.minSdkVersion?.takeIf { it > 0 },
+        firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
+        permissions = readInstalledPermissions(info, permissionLabels),
+    )
+
+    private fun readInstalledPermissions(
+        installed: PackageInfo, labels: MutableMap<String, String?> = mutableMapOf(),
+    ): List<InstalledPermission> {
         val manager = app.packageManager
         val flags = installed.requestedPermissionsFlags
         return installed.requestedPermissions.orEmpty().mapIndexedNotNull { index, name ->
+            val granted = flags?.getOrNull(index)?.let { it and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 }
+            if (granted != true) return@mapIndexedNotNull null
             val displayName = safeDisplayFileName(name) ?: return@mapIndexedNotNull null
-            val label = runCatching { manager.getPermissionInfo(name, 0).loadLabel(manager).toString() }
-                .getOrNull()?.let(::safeDisplayFileName)?.takeUnless { it == displayName }
-            val granted = flags?.getOrNull(index)?.let { (it and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0 }
+            val label = labels.getOrPut(name) {
+                runCatching { manager.getPermissionInfo(name, 0).loadLabel(manager).toString() }
+                    .getOrNull()?.let(::safeDisplayFileName)?.takeUnless { it == displayName }
+            }
             InstalledPermission(name = displayName, label = label, granted = granted)
         }.distinctBy(InstalledPermission::name).sortedBy(InstalledPermission::name)
     }
@@ -1891,7 +1959,8 @@
                     modifiedAtMillis = deviceFile.modifiedAtMillis,
                     packageName = deviceFile.packageName ?: file.packageName,
                     version = deviceFile.version ?: file.version.takeIf { sameSnapshot },
-                    minSdk = deviceFile.minSdk ?: file.minSdk.takeIf { sameSnapshot })
+                    minSdk = deviceFile.minSdk ?: file.minSdk.takeIf { sameSnapshot },
+                    archiveDetails = file.archiveDetails.takeIf { sameSnapshot } ?: deviceFile.archiveDetails)
             } ?: file
         }
         val knownSources = savedUris.values.toHashSet()
@@ -2023,6 +2092,7 @@
     }.getOrNull()
 
     private fun reviewBrowserUri(uri: Uri): Uri? = runCatching {
+        if (Build.VERSION.SDK_INT < 26) return@runCatching null
         if (DevicePackageFiles.owns(app, uri)) DevicePackageFiles.folderDocumentUri(app, uri)
         else uri.takeIf { DocumentsContract.isDocumentUri(app, it) }
     }.getOrNull()
--- a/core/src/main/java/app/pwhs/core/install/DevicePackageIdentity.kt
+++ b/core/src/main/java/app/pwhs/core/install/DevicePackageIdentity.kt
@@ -1,26 +1,49 @@
 package app.pwhs.core.install
 
+import android.os.Build
+import com.android.apksig.ApkVerifier
+import com.android.apksig.apk.ApkUtils
+import com.android.apksig.apk.ApkSigningBlockNotFoundException
+import com.android.apksig.internal.zip.LocalFileRecord
+import com.android.apksig.internal.zip.ZipUtils
+import com.android.apksig.util.DataSource
+import com.android.apksig.util.DataSources
 import kotlinx.coroutines.CancellationException
-import java.io.ByteArrayOutputStream
 import java.io.File
-import java.util.zip.ZipInputStream
+import java.io.RandomAccessFile
+import java.nio.ByteBuffer
+import java.nio.ByteOrder
+import java.util.zip.CRC32
+import java.util.zip.ZipEntry
 
 private const val MAX_IDENTITY_SCAN_BYTES = 16 * MIB
 private const val MAX_IDENTITY_APK_ENTRIES = 32_768
 private const val MAX_IDENTITY_BUNDLE_ENTRIES = 512
 
-data class DevicePackagePreview(val packageName: String, val version: String?, val minSdk: Int?)
+data class DevicePackagePreview(
+    val packageName: String,
+    val version: String?,
+    val minSdk: Int?,
+    val signerFingerprints: List<String> = emptyList(),
+)
 
 /** Bounded display hints. Installation and removal re-inspect the selected file. */
-fun readDevicePackagePreview(file: File, checkActive: () -> Unit): DevicePackagePreview? = try {
+fun readDevicePackagePreview(file: File, checkActive: () -> Unit): DevicePackagePreview? =
+    readDevicePackagePreview(file, null, checkActive)
+
+fun readDevicePackagePreview(file: File, scratchDirectory: File?, checkActive: () -> Unit): DevicePackagePreview? = try {
     val format = packageFileFormat(file.name)
     if (format != null && format != "APK") {
         PackageArchive.open(file, MAX_IDENTITY_BUNDLE_ENTRIES, checkActive).use { archive ->
-            readBundlePackagePreview(archive, checkActive)
+            readBundlePackagePreview(file, archive, scratchDirectory, checkActive)
         }
     } else {
         PackageArchive.readApkPreviewManifest(file, MAX_IDENTITY_APK_ENTRIES, checkActive)
-            ?.let { readBaseApkPreview(it, checkActive) }
+            ?.let { readBaseApkPreview(it, checkActive) }?.let { preview ->
+                if (scratchDirectory == null) preview else preview.withSignerFingerprints {
+                    RandomAccessFile(file, "r").use { readSignerFingerprints(DataSources.asDataSource(it), checkActive) }
+                }
+            }
     }
 } catch (cancelled: CancellationException) {
     throw cancelled
@@ -28,7 +51,9 @@
     null
 }
 
-private fun readBundlePackagePreview(archive: PackageArchive, checkActive: () -> Unit): DevicePackagePreview? {
+private fun readBundlePackagePreview(
+    file: File, archive: PackageArchive, scratchDirectory: File?, checkActive: () -> Unit,
+): DevicePackagePreview? {
     val candidates = archive.entries.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
     if (candidates.size !in 1..MAX_SELECTED_APKS) return null
     val ordered = candidates.sortedBy { entry ->
@@ -39,32 +64,122 @@
             else -> 1
         }
     }
-    var bytesLeft = MAX_IDENTITY_SCAN_BYTES
-    val buffer = ByteArray(16 * 1024)
     for (candidate in ordered) {
         checkActive()
-        ZipInputStream(archive.openEntry(candidate)).use { apk ->
-            repeat(MAX_IDENTITY_APK_ENTRIES) {
-                checkActive()
-                val entry = apk.nextEntry ?: return@use
-                val manifest = if (entry.name == APK_MANIFEST && !entry.isDirectory) ByteArrayOutputStream() else null
-                while (true) {
-                    checkActive()
-                    if (bytesLeft <= 0) return null
-                    val count = apk.read(buffer, 0, minOf(buffer.size.toLong(), bytesLeft).toInt())
-                    if (count < 0) break
-                    bytesLeft -= count
-                    if (manifest != null) {
-                        if (manifest.size() + count > MANIFEST_BYTES) reject(PackageProblem.TOO_LARGE)
-                        manifest.write(buffer, 0, count)
+        val includeSigners = scratchDirectory != null
+        val preview = try {
+            when {
+                candidate.method == ZipEntry.STORED -> RandomAccessFile(file, "r").use {
+                    val data = DataSources.asDataSource(it).slice(candidate.dataOffset, candidate.size)
+                    readNestedApkPreview(data, includeSigners, checkActive)
+                }
+                candidate.size <= MAX_IDENTITY_SCAN_BYTES -> {
+                    val bytes = archive.read(candidate, MAX_IDENTITY_SCAN_BYTES.toInt(), checkActive)
+                    val data = DataSources.asDataSource(ByteBuffer.wrap(bytes))
+                    readNestedApkPreview(data, includeSigners, checkActive)
+                }
+                scratchDirectory != null && candidate.size < minOf(MAX_SOURCE_BYTES, scratchDirectory.usableSpace / 2) -> {
+                    val temporary = File.createTempFile("package-details-", ".apk", scratchDirectory)
+                    try {
+                        archive.copy(candidate, temporary, checkActive)
+                        RandomAccessFile(temporary, "r").use {
+                            readNestedApkPreview(DataSources.asDataSource(it), includeSigners, checkActive)
+                        }
+                    } finally {
+                        temporary.delete()
                     }
                 }
-                if (manifest != null) {
-                    readBaseApkPreview(manifest.toByteArray(), checkActive)?.let { return it }
-                    return@use
-                }
+                else -> null
             }
+        } catch (cancelled: CancellationException) {
+            throw cancelled
+        } catch (_: Exception) {
+            null
         }
+        if (preview != null) return preview
     }
     return null
 }
+
+private fun readNestedApkPreview(apk: DataSource, includeSigners: Boolean, checkActive: () -> Unit): DevicePackagePreview? {
+    val zip = ApkUtils.findZipSections(apk)
+    if (zip.zipCentralDirectorySizeBytes > MAX_DIRECTORY_BYTES || zip.zipCentralDirectoryRecordCount > MAX_IDENTITY_APK_ENTRIES) {
+        return null
+    }
+    val manifest = ZipUtils.parseZipCentralDirectory(apk, zip).singleOrNull { it.name.equals(APK_MANIFEST, ignoreCase = true) }
+        ?.takeIf { it.name == APK_MANIFEST && it.uncompressedSize in 1..MANIFEST_BYTES.toLong() } ?: return null
+    checkActive()
+    val bytes = LocalFileRecord.getUncompressedData(apk, manifest, zip.zipCentralDirectoryOffset)
+    if (CRC32().apply { update(bytes) }.value != manifest.crc32) return null
+    val preview = readBaseApkPreview(bytes, checkActive) ?: return null
+    return if (includeSigners) preview.withSignerFingerprints { readSignerFingerprints(apk, checkActive) } else preview
+}
+
+private inline fun DevicePackagePreview.withSignerFingerprints(read: () -> List<String>): DevicePackagePreview = try {
+    copy(signerFingerprints = read())
+} catch (cancelled: CancellationException) {
+    throw cancelled
+} catch (_: Exception) {
+    this
+}
+
+/** Reads declared certificates for display. Actions use the full signature verification in PackageInspector. */
+private fun readSignerFingerprints(apk: DataSource, checkActive: () -> Unit): List<String> {
+    checkActive()
+    val sdk = Build.VERSION.SDK_INT
+    val block = try {
+        ApkUtils.findApkSigningBlock(apk).contents
+    } catch (_: ApkSigningBlockNotFoundException) {
+        if (apk.size() > MAX_IDENTITY_SCAN_BYTES) return emptyList()
+        return ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(sdk).setMaxCheckedPlatformVersion(sdk)
+            .build().verify().signerCertificates.map { sha256(it.encoded).hex() }.distinct().sorted()
+    }
+    if (block.size() !in 32..MAX_SIGNATURE_BYTES) return emptyList()
+    val data = block.getByteBuffer(8, (block.size() - 32).toInt()).order(ByteOrder.LITTLE_ENDIAN)
+    val schemes = mutableMapOf<Int, ByteBuffer>()
+    while (data.hasRemaining()) {
+        checkActive()
+        val length = data.long
+        require(length in 4..data.remaining().toLong())
+        val end = data.position() + length.toInt()
+        val id = data.int
+        if (id == APK_SIGNATURE_V2 || id == APK_SIGNATURE_V3 || id == APK_SIGNATURE_V31) {
+            val value = data.slice().order(ByteOrder.LITTLE_ENDIAN)
+            value.limit(end - data.position())
+            require(schemes.put(id, value) == null)
+        }
+        data.position(end)
+    }
+    for (id in listOf(APK_SIGNATURE_V31, APK_SIGNATURE_V3, APK_SIGNATURE_V2)) {
+        if ((id == APK_SIGNATURE_V31 && sdk < 33) || (id == APK_SIGNATURE_V3 && sdk < 28) || sdk < 24) continue
+        val signers = schemes[id]?.readLengthPrefixed() ?: continue
+        val fingerprints = buildList {
+            while (signers.hasRemaining()) {
+                checkActive()
+                val signer = signers.readLengthPrefixed()
+                val signedData = signer.readLengthPrefixed()
+                if (id != APK_SIGNATURE_V2 && sdk !in signer.int..signer.int) continue
+                signedData.readLengthPrefixed() // APK content digests
+                val certificate = signedData.readLengthPrefixed().readLengthPrefixed()
+                require(certificate.hasRemaining())
+                val bytes = ByteArray(certificate.remaining()).also(certificate::get)
+                add(sha256(bytes).hex())
+            }
+        }
+        if (fingerprints.isNotEmpty()) return fingerprints.distinct().sorted()
+    }
+    return emptyList()
+}
+
+private fun ByteBuffer.readLengthPrefixed(): ByteBuffer {
+    val length = int
+    require(length in 0..remaining())
+    val child = slice().order(ByteOrder.LITTLE_ENDIAN)
+    child.limit(length)
+    position(position() + length)
+    return child
+}
+
+private const val APK_SIGNATURE_V2 = 0x7109871a
+private const val APK_SIGNATURE_V3 = 0xf05368c0.toInt()
+private const val APK_SIGNATURE_V31 = 0x1b93ad61
--- a/core/src/main/java/app/pwhs/core/install/PackageArchive.kt
+++ b/core/src/main/java/app/pwhs/core/install/PackageArchive.kt
@@ -21,8 +21,8 @@
 internal const val MIB = 1024L * 1024
 internal const val MAX_SOURCE_BYTES = 4 * 1024 * MIB - 1
 internal const val MAX_EXPANDED_BYTES = 8 * 1024 * MIB
-private const val MAX_DIRECTORY_BYTES = 16 * MIB
-private const val MAX_SIGNATURE_BYTES = 8 * MIB
+internal const val MAX_DIRECTORY_BYTES = 16 * MIB
+internal const val MAX_SIGNATURE_BYTES = 8 * MIB
 private const val MAX_COMPRESSION_RATIO = 500
 private const val CENTRAL_FILE_HEADER_BYTES = 46
 private const val CENTRAL_FILE_HEADER_SIGNATURE = 0x02014b50
@@ -39,10 +39,10 @@
     val entries: List<ZipArchiveEntry>,
 ) : Closeable {
 
-    fun read(entry: ZipArchiveEntry, maxBytes: Int): ByteArray {
+    fun read(entry: ZipArchiveEntry, maxBytes: Int, checkActive: () -> Unit = {}): ByteArray {
         if (entry.size > maxBytes) reject(PackageProblem.TOO_LARGE)
         val output = ByteArrayOutputStream(entry.size.toInt())
-        stream(entry, output)
+        stream(entry, output, checkActive = checkActive)
         return output.toByteArray()
     }
 
@@ -52,6 +52,10 @@
         val digest = MessageDigest.getInstance("SHA-256")
         destination.outputStream().use { output -> stream(entry, output, digest, checkActive) }
         return digest.digest()
+    }
+
+    fun copy(entry: ZipArchiveEntry, destination: File, checkActive: () -> Unit) {
+        destination.outputStream().use { output -> stream(entry, output, checkActive = checkActive) }
     }
 
     private fun stream(
@@ -62,8 +66,7 @@
     ) {
         val crc = CRC32()
         var size = 0L
-        val stream = archive.getInputStream(entry) ?: reject(PackageProblem.INVALID)
-        stream.use { input ->
+        openEntry(entry).use { input ->
             val buffer = ByteArray(64 * 1024)
             while (true) {
                 checkActive()
--- a/core/src/main/java/app/pwhs/core/install/PackageInspector.kt
+++ b/core/src/main/java/app/pwhs/core/install/PackageInspector.kt
@@ -551,9 +551,9 @@
     return digest.digest()
 }
 
-private fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)
-
-private fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }
+internal fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)
+
+internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }
 
 /** Keep the extension and distinguishable suffix even when a document provider supplies an oversized name. */
 fun safeDisplayFileName(name: String?): String? {
```

### Patch 34

Bring the first permission entries into view when the Permissions section expands.

<!-- patch-file: 34.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -546,6 +546,12 @@
         assertEquals(disclosure.fetchSemanticsNode().boundsInRoot.right, count.fetchSemanticsNode().boundsInRoot.right, 1f)
         compose.onNodeWithText(coarse).assertDoesNotExist()
         disclosure.performTouchInput { click() }.assert(expanded)
+        for (name in listOf(coarse, schedule)) {
+            val row = compose.onNode(hasText(name) and hasContentDescription("Granted"))
+                .assertIsDisplayed().fetchSemanticsNode()
+            assertEquals("Expanding Permissions reveals the whole row for $name",
+                row.size.height.toFloat(), row.boundsInRoot.height, 1f)
+        }
         count.assertExists()
         for (heading in listOf("Schedule", "Foreground data sync", "Selected photos and videos", "Approximate location")) {
             val headingLayout = layout(heading)
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -59,7 +59,6 @@
 import androidx.compose.material3.TextButton
 import androidx.compose.material3.VerticalDivider
 import androidx.compose.runtime.Composable
-import androidx.compose.runtime.LaunchedEffect
 import androidx.compose.runtime.getValue
 import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.remember
@@ -734,7 +733,6 @@
 @Composable
 private fun InstalledPermissions(packageName: String, permissions: List<InstalledPermission>) {
     val colors = MaterialTheme.colorScheme
-    val idColor = colors.packageMetadataColor
     val locale = LocalConfiguration.current.locales[0]
     val granted = permissions.filter { it.granted == true }
     val count = remember(locale, granted.size) { NumberFormat.getIntegerInstance(locale).format(granted.size) }
@@ -767,9 +765,15 @@
 
     var expanded by rememberSaveable(packageName) { mutableStateOf(false) }
     var revealOnOpen by remember(packageName) { mutableStateOf(false) }
-    val firstPermission = remember(packageName) { BringIntoViewRequester() }
-    val grantedLabel = stringResource(R.string.flow_review_permission_granted)
-    Column(Modifier.animateContentSize(tween(160))) {
+    val firstPermissions = remember(packageName) { BringIntoViewRequester() }
+    val scope = rememberCoroutineScope()
+    val expansion = Modifier.animateContentSize(tween(160)) { _, _ ->
+        if (revealOnOpen) {
+            revealOnOpen = false
+            scope.launch { firstPermissions.bringIntoView() }
+        }
+    }
+    Column(expansion) {
         DisclosureButton(
             R.string.flow_review_installed_permissions,
             expanded,
@@ -784,32 +788,41 @@
             trailing = permissionCount,
         )
         if (!expanded) return@Column
-        for ((index, permission) in granted.withIndex()) {
-            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
-            val modifier = if (index == 0) Modifier.bringIntoViewRequester(firstPermission) else Modifier
-            Row(
-                modifier = modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
-                horizontalArrangement = Arrangement.spacedBy(12.dp),
-                verticalAlignment = Alignment.CenterVertically,
-            ) {
-                ResultIcon(
-                    ProductOutcome.Installed,
-                    modifier = Modifier.semantics { contentDescription = grantedLabel },
-                    size = compactResultIconSize,
-                )
-                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
-                    PermissionHeading(packageName, permission, locale)
-                    Text(permission.name, color = idColor, style = MaterialTheme.typography.bodySmall)
-                }
-            }
-        }
-        LaunchedEffect(firstPermission) {
-            if (revealOnOpen) {
-                firstPermission.bringIntoView()
-                revealOnOpen = false
-            }
-        }
-    }
+        Column(Modifier.bringIntoViewRequester(firstPermissions)) {
+            for ((index, permission) in granted.take(2).withIndex()) {
+                if (index > 0) HorizontalDivider(color = colors.outlineVariant)
+                InstalledPermissionRow(packageName, permission, locale)
+            }
+        }
+        for (permission in granted.drop(2)) {
+            HorizontalDivider(color = colors.outlineVariant)
+            InstalledPermissionRow(packageName, permission, locale)
+        }
+    }
+}
+
+@Composable
+private fun InstalledPermissionRow(packageName: String, permission: InstalledPermission, locale: Locale) {
+    val grantedLabel = stringResource(R.string.flow_review_permission_granted)
+    Row(
+        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
+        horizontalArrangement = Arrangement.spacedBy(12.dp),
+        verticalAlignment = Alignment.CenterVertically,
+    ) {
+        ResultIcon(
+            ProductOutcome.Installed,
+            modifier = Modifier.semantics { contentDescription = grantedLabel },
+            size = compactResultIconSize,
+        )
+        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
+            PermissionHeading(packageName, permission, locale)
+            Text(
+                permission.name,
+                color = MaterialTheme.colorScheme.packageMetadataColor,
+                style = MaterialTheme.typography.bodySmall,
+            )
+    }
+}
 }
 
 @Composable
```

### Patch 35

Offer Reinstall for a Play Store app after a matching local installer is verified.

<!-- patch-file: 35.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -706,6 +706,19 @@
     }
 
     @Test
+    fun playStoreAppShowsReinstallOnlyAfterItsLocalArchiveIsVerified() {
+        val installed = review.copy(installedOnDevice = true, installedFromPlayStore = true, canOpenApp = true)
+        display(ProductPage.Review(installed, inspecting = true))
+        compose.onNodeWithText("Reinstall").assertDoesNotExist()
+        compose.onNodeWithText("Install").assertDoesNotExist()
+        compose.onNodeWithText("Open").assertIsEnabled()
+        compose.onNodeWithText("Uninstall").assertIsEnabled()
+
+        display(ProductPage.Review(installed.copy(relation = ProductRelation.Update)))
+        compose.onNodeWithText("Reinstall").assertIsDisplayed().assertIsEnabled()
+    }
+
+    @Test
     fun installedActionsRespondDuringInspectionAndStayInPlace() {
         val installed = review.copy(installedOnDevice = true, canOpenApp = true)
         val labels = listOf("Reinstall", "Uninstall", "Open")
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -151,6 +151,48 @@
 
     @Suppress("DEPRECATION")
     @Test
+    fun playStoreArchivePreviewDoesNotQueueReinstallBeforeVerification() {
+        val instrumentation = InstrumentationRegistry.getInstrumentation()
+        val application = ApplicationProvider.getApplicationContext<Application>()
+        assumeTrue("The cached archive requires shared file access", DevicePackageFiles.hasAccess(application))
+        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
+        val fixture = File.createTempFile("PureAppsPlayStore-", ".apk", downloads).apply { writeText("Archive preview") }
+        val indexFile = File.createTempFile("play-store-archive-", ".json", application.cacheDir)
+        val index = DeviceAppsIndex(indexFile)
+        val name = application.packageName
+        val archive = ProductFile(
+            DevicePackageFiles.uri(application, fixture.canonicalFile).toString(), fixture.name, "APK", fixture.length(),
+            1L, discovered = true, packageName = name,
+        )
+        val launcher = ProductFile(
+            "installed:$name", "Play Store fixture", "", null, 1L, packageName = name,
+            installed = true, installedOnly = true, installedFromPlayStore = true,
+        )
+        val installed = mapOf(name to InstalledAppPreview(launcher.name, canOpenApp = true))
+        runBlocking { index.save(DeviceAppsSnapshot(listOf(archive), listOf(launcher), installed)) }
+        lateinit var model: ProductViewModel
+        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
+        try {
+            runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
+            instrumentation.runOnMainSync {
+                model.action(ProductAction.ShowFiles)
+                model.action(ProductAction.OpenFile(archive.id))
+                val pending = model.page.value as ProductPage.Review
+                assertTrue(pending.inspecting)
+                assertTrue(pending.packageReview.installedFromPlayStore)
+                assertFalse(pending.canQueueInstall)
+                model.action(ProductAction.Install)
+                assertEquals(pending, model.page.value)
+            }
+        } finally {
+            runBlocking { model.viewModelScope.coroutineContext.job.cancelAndJoin() }
+            fixture.delete()
+            indexFile.delete()
+        }
+    }
+
+    @Suppress("DEPRECATION")
+    @Test
     fun sharingDiscoveredArchivesUsesTheOriginalFilesFromAppsAndDetails() {
         val instrumentation = InstrumentationRegistry.getInstrumentation()
         val application = ApplicationProvider.getApplicationContext<Application>()
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -133,23 +133,29 @@
 @Composable
 private fun ReviewActions(page: ProductPage.Review, onAction: (ProductAction) -> Unit, progress: ProductPage.Progress?) {
     val file = page.packageReview
-    if (file.installedOnly) {
+    val idle = progress == null && page.requestedAction == null
+    val uninstallLabel = if (page.requestedAction == ProductAction.UninstallReviewedApp) {
+        R.string.product_checking_package
+    } else R.string.library_uninstall
+    val checkingPlayStoreArchive = page.inspecting && file.installedOnDevice && file.installedFromPlayStore
+    if (file.installedOnly || checkingPlayStoreArchive) {
         if (file.systemApp && !file.canOpenApp) return
         Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
             if (!file.systemApp) {
-                ReviewOutlinedAction(R.string.library_uninstall, Modifier.weight(1f)) {
+                ReviewOutlinedAction(uninstallLabel, Modifier.weight(1f), enabled = idle) {
                     onAction(ProductAction.UninstallReviewedApp)
                 }
             }
             if (file.canOpenApp) {
-                ProductButton(R.string.flow_review_open_app, Modifier.weight(1f)) { onAction(ProductAction.OpenReviewedApp) }
+                ProductButton(R.string.flow_review_open_app, Modifier.weight(1f), enabled = idle) {
+                    onAction(ProductAction.OpenReviewedApp)
+                }
             }
         }
         return
     }
     val appOnly = file.assets == ProductAssets.Unsupported
     val installed = file.hasMatchingInstall || (page.inspecting && file.installedOnDevice)
-    val idle = progress == null && page.requestedAction == null
     val actionsReady = idle && (!page.inspecting || installed)
     val installReady = actionsReady || (idle && page.inspecting && page.canQueueInstall)
     var consent by rememberSaveable(file.packageName, file.fileName, file.version, file.sizeBytes) { mutableStateOf(false) }
@@ -190,9 +196,7 @@
                 enabled = installReady && (!appOnly || consent),
                 secondaryEnabled = actionsReady,
                 installing = progress != null || page.requestedAction == ProductAction.Install,
-                uninstallLabel = if (page.requestedAction == ProductAction.UninstallReviewedApp) {
-                    R.string.product_checking_package
-                } else R.string.library_uninstall,
+                uninstallLabel = uninstallLabel,
                 onPrimary = { onAction(primaryAction) },
                 onUninstall = uninstall.takeIf { installed && !file.systemApp },
                 onOpen = open.takeIf { installed },
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -192,6 +192,7 @@
     val installedAppLabel: String? = null,
     val installedOnDevice: Boolean = false,
     val installedOnly: Boolean = false,
+    val installedFromPlayStore: Boolean = false,
     val canShare: Boolean = false,
     val canSharePlayStoreLink: Boolean = false,
     val systemApp: Boolean = false,
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -679,7 +679,7 @@
             preview.copy(canShare = canShare, systemApp = systemApp, fileLocation = directory),
             inspecting = true,
             requestedAction = ProductAction.Install.takeIf { request == FileRequest.Install },
-            canQueueInstall = initialReview != null && request == FileRequest.Review,
+            canQueueInstall = initialReview != null && request == FileRequest.Review && !preview.installedFromPlayStore,
         )
         mutablePage.value = pendingReview
         work = viewModelScope.launch {
@@ -856,6 +856,7 @@
                 assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
                 icon = icon,
                 installedAppLabel = installedPreview?.label,
+                installedFromPlayStore = matchesInstalledApp && previousReview?.installedFromPlayStore == true,
                 installedMinSdk = installedDetails?.minSdk,
                 firstInstalledAtMillis = installedDetails?.firstInstalledAtMillis,
                 installedPermissions = installedDetails?.permissions,
@@ -896,8 +897,8 @@
         if (action == ProductAction.UninstallReviewedApp && review.packageReview.systemApp) return
         if (review.inspecting) {
             if (review.requestedAction != null || snapshot.active != null || unknownSession) return
-            if (action == ProductAction.Install && review.canQueueInstall) {
-                mutablePage.value = review.copy(requestedAction = action)
+            if (action == ProductAction.Install) {
+                if (review.canQueueInstall) mutablePage.value = review.copy(requestedAction = action)
                 return
             }
             val file = review.packageReview
@@ -1432,6 +1433,7 @@
         val details = indexed?.details
         val label = launcher?.appsDisplayName ?: indexed?.label ?: archive?.installedAppLabel
         val systemApp = launcher?.systemApp ?: indexed?.systemApp ?: isInstalledSystemApp(packageName)
+        val fromPlayStore = launcher?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
         val preview = ProductReview(
             appLabel = label ?: packageName, fileName = "", packageName = packageName, format = "", sizeBytes = launcher?.sizeBytes,
             icon = launcher?.installedIcon ?: indexed?.icon ?: archive?.icon, installedAppLabel = label,
@@ -1442,7 +1444,8 @@
             firstInstalledAtMillis = details?.firstInstalledAtMillis ?: launcher?.addedAtMillis,
             installedMinSdk = details?.minSdk,
             installedPermissions = details?.permissions,
-            canSharePlayStoreLink = !systemApp && (launcher?.installedFromPlayStore ?: isPlayStoreInstall(packageName)),
+            installedFromPlayStore = fromPlayStore,
+            canSharePlayStoreLink = !systemApp && fromPlayStore,
             systemApp = systemApp,
         )
         val page = ProductPage.Review(preview)
@@ -1483,6 +1486,9 @@
         val installed = installedPackages?.get(file.packageName)?.takeIf { file.installed }
         val details = installed?.details
         val archive = file.archiveDetails
+        val fromPlayStore = file.packageName?.takeIf { file.installed }?.let { packageName ->
+            launcherApps.firstOrNull { it.packageName == packageName }?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
+        } == true
         return ProductReview(
             appLabel = file.appsDisplayName,
             fileName = file.name,
@@ -1495,6 +1501,7 @@
             signerFingerprints = archive?.signerFingerprints.orEmpty(),
             installedAppLabel = file.installedAppLabel,
             installedOnDevice = file.installed,
+            installedFromPlayStore = fromPlayStore,
             canOpenApp = installed?.canOpenApp == true,
             addedAtMillis = file.addedAtMillis,
             modifiedAtMillis = file.modifiedAtMillis,
```

### Patch 36

Display the installed base APK path for an app installed through Google Play.

<!-- patch-file: 36.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -706,6 +706,30 @@
     }
 
     @Test
+    fun playStoreAppShowsAndCopiesItsInstalledBaseApkLocation() {
+        val baseApk = "/data/app/~~example/com.example.installer.fixture-123/base.apk"
+        val installed = review.copy(
+            installedOnDevice = true, installedOnly = true, installedFromPlayStore = true,
+            relation = ProductRelation.Update, installedBaseApkPath = baseApk,
+        )
+        display(ProductPage.Review(installed))
+        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
+        compose.onNodeWithContentDescription("Open containing folder").assertDoesNotExist()
+        compose.onNodeWithText("base.apk").performScrollTo().performClick()
+        compose.onNodeWithText(baseApk).assertIsDisplayed()
+        compose.onNodeWithText("Copy path").performClick()
+        compose.runOnIdle {
+            val clip = compose.activity.getSystemService(ClipboardManager::class.java)?.primaryClip
+            assertEquals(baseApk, clip?.getItemAt(0)?.text?.toString())
+        }
+
+        display(ProductPage.Review(installed.copy(installedOnly = false, fileLocation = "/storage/Download")))
+        compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
+        compose.onNodeWithText("Installed APK location").performScrollTo().assertIsDisplayed()
+        compose.onNodeWithText("base.apk").performScrollTo().assertIsDisplayed()
+    }
+
+    @Test
     fun playStoreAppShowsReinstallOnlyAfterItsLocalArchiveIsVerified() {
         val installed = review.copy(installedOnDevice = true, installedFromPlayStore = true, canOpenApp = true)
         display(ProductPage.Review(installed, inspecting = true))
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -139,6 +139,7 @@
                 assertTrue(review.canSharePlayStoreLink)
                 assertEquals(details.permissions, review.installedPermissions)
                 assertEquals(details.version, review.version)
+                assertEquals(application.applicationInfo.sourceDir, review.installedBaseApkPath)
                 model.action(ProductAction.ShareReviewedFile)
             }
             val effect = runBlocking { withTimeout(5_000) { model.effects.first() } }
@@ -180,6 +181,7 @@
                 val pending = model.page.value as ProductPage.Review
                 assertTrue(pending.inspecting)
                 assertTrue(pending.packageReview.installedFromPlayStore)
+                assertEquals(application.applicationInfo.sourceDir, pending.packageReview.installedBaseApkPath)
                 assertFalse(pending.canQueueInstall)
                 model.action(ProductAction.Install)
                 assertEquals(pending, model.page.value)
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -551,6 +551,11 @@
                     onOpenFolder = onOpenFolder.takeIf { file.fileBrowserUri != null },
                 )
             }
+            if (file.installedFromPlayStore) file.installedBaseApkPath?.let { path ->
+                val label = if (file.installedOnly) R.string.flow_review_file_location
+                    else R.string.flow_review_installed_apk_location
+                DetailField(label, path, inline)
+            }
             val packageName = file.packageName
             if (packageName != null) AdaptiveTechnicalField(R.string.product_package_id, packageName, widthPx)
             if (showCertificate && !file.installedOnly) {
@@ -639,8 +644,8 @@
     onOpenFolder: (() -> Unit)?,
 ) {
     Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
-        if (label == R.string.flow_review_file_location) {
-            FileLocationValue(value, alignment, Modifier.weight(1f))
+        if (label == R.string.flow_review_file_location || label == R.string.flow_review_installed_apk_location) {
+            FileLocationValue(label, value, alignment, Modifier.weight(1f))
         } else {
             SelectableDetailValue(value, alignment, Modifier.weight(1f))
         }
@@ -665,7 +670,7 @@
 
 @Suppress("DEPRECATION")
 @Composable
-private fun FileLocationValue(value: String, alignment: TextAlign, modifier: Modifier) {
+private fun FileLocationValue(@StringRes label: Int, value: String, alignment: TextAlign, modifier: Modifier) {
     val primaryStoragePath = Environment.getExternalStorageDirectory().path
     val displayPath = if (value == primaryStoragePath || value.startsWith("$primaryStoragePath/")) {
         stringResource(R.string.flow_review_internal_storage) + value.removePrefix(primaryStoragePath)
@@ -709,7 +714,7 @@
     if (showLocation) {
         val clipboard = LocalClipboard.current
         val scope = rememberCoroutineScope()
-        val locationLabel = stringResource(R.string.flow_review_file_location)
+        val locationLabel = stringResource(label)
         AlertDialog(
             onDismissRequest = { showLocation = false },
             title = { Text(locationLabel) },
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -196,6 +196,7 @@
     val canShare: Boolean = false,
     val canSharePlayStoreLink: Boolean = false,
     val systemApp: Boolean = false,
+    val installedBaseApkPath: String? = null,
 ) {
     val hasMatchingInstall get() = problem == null && relation == ProductRelation.Update
 }
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
@@ -29,6 +29,7 @@
     val minSdk: Int?,
     val firstInstalledAtMillis: Long?,
     val permissions: List<InstalledPermission>,
+    val baseApkPath: String? = null,
 )
 
 @Serializable
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -839,6 +839,8 @@
         val archiveDetails = selected?.archiveDetails ?: source?.let { deviceFiles[it.toString()]?.archiveDetails }
         val previousReview = (mutablePage.value as? ProductPage.Review)?.packageReview
             ?.takeIf { it.packageName == inspected.packageName }
+        val fromPlayStore = matchesInstalledApp &&
+            (previousReview?.installedFromPlayStore == true || indexedPlayStoreInstall(inspected.packageName))
         val systemApp = previousReview?.systemApp == true || isInstalledSystemApp(inspected.packageName)
         val icon = installedPreview?.icon
         val review = ProductPage.Review(
@@ -856,7 +858,10 @@
                 assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
                 icon = icon,
                 installedAppLabel = installedPreview?.label,
-                installedFromPlayStore = matchesInstalledApp && previousReview?.installedFromPlayStore == true,
+                installedFromPlayStore = fromPlayStore,
+                installedBaseApkPath = if (fromPlayStore) {
+                    previousReview?.installedBaseApkPath ?: installedBaseApkPath(inspected.packageName, installedDetails)
+                } else null,
                 installedMinSdk = installedDetails?.minSdk,
                 firstInstalledAtMillis = installedDetails?.firstInstalledAtMillis,
                 installedPermissions = installedDetails?.permissions,
@@ -1445,6 +1450,7 @@
             installedMinSdk = details?.minSdk,
             installedPermissions = details?.permissions,
             installedFromPlayStore = fromPlayStore,
+            installedBaseApkPath = if (fromPlayStore) installedBaseApkPath(packageName, details) else null,
             canSharePlayStoreLink = !systemApp && fromPlayStore,
             systemApp = systemApp,
         )
@@ -1468,6 +1474,7 @@
                     modifiedAtMillis = info.lastUpdateTime.takeIf { it > 0 },
                     firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
                     installedPermissions = details?.permissions ?: readInstalledPermissions(info),
+                    installedBaseApkPath = if (fromPlayStore) application?.sourceDir ?: preview.installedBaseApkPath else null,
                 )
             }
             if (mutablePage.value === page) {
@@ -1486,9 +1493,7 @@
         val installed = installedPackages?.get(file.packageName)?.takeIf { file.installed }
         val details = installed?.details
         val archive = file.archiveDetails
-        val fromPlayStore = file.packageName?.takeIf { file.installed }?.let { packageName ->
-            launcherApps.firstOrNull { it.packageName == packageName }?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
-        } == true
+        val playStorePackage = file.packageName?.takeIf { file.installed && indexedPlayStoreInstall(it) }
         return ProductReview(
             appLabel = file.appsDisplayName,
             fileName = file.name,
@@ -1501,7 +1506,8 @@
             signerFingerprints = archive?.signerFingerprints.orEmpty(),
             installedAppLabel = file.installedAppLabel,
             installedOnDevice = file.installed,
-            installedFromPlayStore = fromPlayStore,
+            installedFromPlayStore = playStorePackage != null,
+            installedBaseApkPath = playStorePackage?.let { installedBaseApkPath(it, details) },
             canOpenApp = installed?.canOpenApp == true,
             addedAtMillis = file.addedAtMillis,
             modifiedAtMillis = file.modifiedAtMillis,
@@ -1836,13 +1842,6 @@
     private fun ApplicationInfo.isSystemApp() =
         flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
 
-    private fun installedAppSize(application: ApplicationInfo): Long? =
-        (listOfNotNull(application.publicSourceDir) + application.splitPublicSourceDirs.orEmpty())
-            .sumOf { File(it).length() }.takeIf { it > 0 }
-
-    private fun isInstalledSystemApp(packageName: String): Boolean =
-        installedPackages?.get(packageName)?.systemApp ?: (installedApplication(packageName)?.isSystemApp() == true)
-
     @Suppress("DEPRECATION")
     private fun isPlayStoreInstall(packageName: String): Boolean = runCatching {
         val manager = app.packageManager
@@ -1850,6 +1849,19 @@
             else manager.getInstallerPackageName(packageName)
         installer == "com.android.vending"
     }.getOrDefault(false)
+
+    private fun installedAppSize(application: ApplicationInfo): Long? =
+        (listOfNotNull(application.publicSourceDir) + application.splitPublicSourceDirs.orEmpty())
+            .sumOf { File(it).length() }.takeIf { it > 0 }
+
+    private fun isInstalledSystemApp(packageName: String): Boolean =
+        installedPackages?.get(packageName)?.systemApp ?: (installedApplication(packageName)?.isSystemApp() == true)
+
+    private fun indexedPlayStoreInstall(packageName: String): Boolean =
+        launcherApps.firstOrNull { it.packageName == packageName }?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
+
+    private fun installedBaseApkPath(packageName: String, details: InstalledAppDetails?): String? =
+        details?.baseApkPath ?: installedApplication(packageName)?.sourceDir
 
     @Suppress("DEPRECATION")
     private fun installedApplication(packageName: String): ApplicationInfo? = try {
@@ -1887,6 +1899,7 @@
         minSdk = info.applicationInfo?.minSdkVersion?.takeIf { it > 0 },
         firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
         permissions = readInstalledPermissions(info, permissionLabels),
+        baseApkPath = info.applicationInfo?.sourceDir,
     )
 
     private fun readInstalledPermissions(
--- a/app/src/main/res/values-ar/flow_strings.xml
+++ b/app/src/main/res/values-ar/flow_strings.xml
@@ -5,6 +5,7 @@
     <string name="flow_review_file_name">اسم الملف</string>
     <string name="flow_review_app_name">اسم التطبيق</string>
     <string name="flow_review_file_location">موقع الملف</string>
+    <string name="flow_review_installed_apk_location">موقع ملف APK المثبّت</string>
     <string name="flow_review_show_full_location">عرض الموقع الكامل</string>
     <string name="flow_review_copy_path">نسخ المسار</string>
     <string name="flow_review_open_folder">فتح المجلد الذي يحتوي على الملف</string>
--- a/app/src/main/res/values/flow_strings.xml
+++ b/app/src/main/res/values/flow_strings.xml
@@ -5,6 +5,7 @@
     <string name="flow_review_file_name">File name</string>
     <string name="flow_review_app_name">App name</string>
     <string name="flow_review_file_location">File location</string>
+    <string name="flow_review_installed_apk_location">Installed APK location</string>
     <string name="flow_review_show_full_location">Show full location</string>
     <string name="flow_review_copy_path">Copy path</string>
     <string name="flow_review_open_folder">Open containing folder</string>
```

### Patch 37

Keep the Share and Play Store controls available in the header during reinstall.

<!-- patch-file: 37.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -774,14 +774,24 @@
     @Test
     fun reinstallKeepsItsButtonAndShowsProgressThroughTheAndroidSession() {
         for ((width, assets) in listOf(390.dp to ProductAssets.None, 320.dp to ProductAssets.Unsupported)) {
-            val installed = review.copy(relation = ProductRelation.Update, canOpenApp = true, assets = assets)
+            val shareFile = assets == ProductAssets.None
+            val installed = review.copy(
+                relation = ProductRelation.Update, canOpenApp = true, assets = assets,
+                canShare = shareFile, canSharePlayStoreLink = !shareFile,
+            )
             val label = if (assets == ProductAssets.Unsupported) "Reinstall without extra data" else "Reinstall"
             val screen = Modifier.width(width)
             display(ProductPage.Review(installed), screen)
             val bounds = compose.onNodeWithText(label).performScrollTo().fetchSemanticsNode().boundsInRoot
+            val store = compose.onNodeWithContentDescription("View on Play Store")
+            val share = compose.onNodeWithContentDescription(if (shareFile) "Share original" else "Share Google Play link")
+            val storeBounds = store.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
+            val shareBounds = share.assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
 
             for (phase in listOf(ProductPhase.Preparing, ProductPhase.AwaitingConfirmation, ProductPhase.Installing)) {
                 display(ProductPage.Progress("Pocket Notes", phase, review = installed), screen)
+                assertEquals(storeBounds, store.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
+                assertEquals(shareBounds, share.assertIsDisplayed().assertIsNotEnabled().fetchSemanticsNode().boundsInRoot)
                 val button = compose.onNodeWithText("Installing").performScrollTo().assertIsNotEnabled()
                 installingSpinner().assertIsDisplayed()
                 assertLockedInstallingBackground()
@@ -793,6 +803,8 @@
             display(ProductPage.Review(installed), screen)
             compose.onNodeWithText(label).assertIsDisplayed()
             compose.onNodeWithText("Installing").assertDoesNotExist()
+            store.assertIsDisplayed().assertIsEnabled()
+            share.assertIsDisplayed().assertIsEnabled()
         }
     }
 
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
@@ -261,14 +261,19 @@
             val result = page as? ProductPage.Result
             val review = (page as? ProductPage.Review)
                 ?: (progress?.review ?: result?.review)?.let { ProductPage.Review(it) }
+            val reviewing = page is ProductPage.Review
+            val headerReview = review?.packageReview?.takeIf {
+                !it.systemApp && (reviewing || (progress != null && it.hasMatchingInstall))
+            }
             val showBack = progress == null || (review != null && progress.phase != ProductPhase.StatusUnavailable)
             ProductFrame(
                 R.string.product_review, modifier, back.takeIf { showBack }, backEnabled = progress == null,
                 actions = {
-                    if (page is ProductPage.Review && !page.packageReview.systemApp) {
-                        if (!page.packageReview.packageName.isNullOrBlank()) {
+                    if (headerReview != null) {
+                        if (!headerReview.packageName.isNullOrBlank()) {
                             IconButton(
                                 onClick = { onAction(ProductAction.ViewOnPlayStore) },
+                                enabled = reviewing,
                                 modifier = Modifier.productFocusRing(CircleShape),
                             ) {
                                 Icon(
@@ -279,12 +284,12 @@
                             }
                         }
                         val label = when {
-                            page.packageReview.canShare -> R.string.product_share_original
-                            page.packageReview.canSharePlayStoreLink -> R.string.product_share_play_store_link
+                            headerReview.canShare -> R.string.product_share_original
+                            headerReview.canSharePlayStoreLink -> R.string.product_share_play_store_link
                             else -> null
                         }
                         if (label != null) {
-                            PackageShareButton(stringResource(label)) {
+                            PackageShareButton(stringResource(label), enabled = reviewing) {
                                 onAction(ProductAction.ShareReviewedFile)
                             }
                         }
@@ -414,8 +419,8 @@
 }
 
 @Composable
-private fun PackageShareButton(label: String, onClick: () -> Unit) {
-    IconButton(onClick, modifier = Modifier.productFocusRing(CircleShape)) {
+private fun PackageShareButton(label: String, enabled: Boolean, onClick: () -> Unit) {
+    IconButton(onClick, enabled = enabled, modifier = Modifier.productFocusRing(CircleShape)) {
         Icon(Icons.Outlined.Share, label)
     }
 }
```

### Patch 38

Track whether a session is a reinstall and show a completion message after a successful result.

<!-- patch-file: 38.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
@@ -269,6 +269,7 @@
                 )
                 is ProductEffect.Share -> shareFile(effect.uri, effect.format)
                 ProductEffect.ShareFileUnavailable -> showMessage(R.string.product_share_file_unavailable)
+                ProductEffect.ReinstallComplete -> showMessage(R.string.flow_reinstall_complete)
                 is ProductEffect.Export -> {
                     model.beginExport(effect.file)
                     createDocument.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
--- a/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
@@ -55,6 +55,7 @@
     val usageFormat: String? = null,
     val firstUsageVisit: Boolean = false,
     val stagingId: String? = null,
+    val reinstall: Boolean = false,
 ) {
     val stageId get() = stagingId ?: id
 }
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -99,6 +99,7 @@
     data class SharePlayStoreLink(val packageName: String, val appLabel: String) : ProductEffect
     data class Share(val uri: Uri, val format: String) : ProductEffect
     data object ShareFileUnavailable : ProductEffect
+    data object ReinstallComplete : ProductEffect
     data class Export(val file: SelectedFile) : ProductEffect
     data class OpenLink(val uri: Uri, val closeTermsOnReturn: Boolean = false) : ProductEffect
     data class OpenApp(val packageName: String, val activityName: String?) : ProductEffect
@@ -1006,6 +1007,7 @@
                     startedAt = System.currentTimeMillis(), launchActivity = current.launchActivity,
                     fileName = review.packageReview.fileName, version = current.versionName ?: current.versionCode.toString(),
                     stagingId = current.operationId.toString(),
+                    reinstall = review.packageReview.hasMatchingInstall,
                 )
                 // Journal first, bind the ID second, and only then let Ackpine launch.
                 creatingSession = true
@@ -1248,7 +1250,7 @@
             preview to encodeHistoryIcon(icon)
         }
         val record = HistoryRecord(
-            operation.copy(usageEpoch = null, usageSource = null, usageFormat = null, firstUsageVisit = false),
+            operation.copy(usageEpoch = null, usageSource = null, usageFormat = null, firstUsageVisit = false, reinstall = false),
             endedAt, outcome, code, problem?.name, iconPng = iconPng,
         )
         var completed = false
@@ -1285,6 +1287,7 @@
         lastDiagnostic = code
         latestRecord = record
         unknownSession = false
+        if (outcome == Outcome.Installed && operation.reinstall) emit(ProductEffect.ReinstallComplete)
         val stageId = UUID.fromString(operation.stageId)
         val review = (mutablePage.value as? ProductPage.Progress)?.review
         val reviewedPlan = plan?.takeIf { it.operationId == stageId && review != null }
--- a/app/src/main/res/values-ar/flow_strings.xml
+++ b/app/src/main/res/values-ar/flow_strings.xml
@@ -1,6 +1,7 @@
 <resources>
     <string name="flow_permission_explanation">في إعدادات Android، فعّل «السماح من هذا المصدر» لتطبيق PureApps Installer. ثم عُد إلى هنا لمراجعة الملف والمتابعة.</string>
     <string name="flow_reinstall_without_data">إعادة التثبيت بدون البيانات الإضافية</string>
+    <string name="flow_reinstall_complete">اكتملت إعادة التثبيت</string>
     <string name="flow_technical_details">التفاصيل التقنية</string>
     <string name="flow_review_file_name">اسم الملف</string>
     <string name="flow_review_app_name">اسم التطبيق</string>
--- a/app/src/main/res/values/flow_strings.xml
+++ b/app/src/main/res/values/flow_strings.xml
@@ -1,6 +1,7 @@
 <resources>
     <string name="flow_permission_explanation">Turn on “Allow from this source” for PureApps Installer in Android settings. Then return here to review the file and continue.</string>
     <string name="flow_reinstall_without_data">Reinstall without extra data</string>
+    <string name="flow_reinstall_complete">Reinstall complete</string>
     <string name="flow_technical_details">Technical details</string>
     <string name="flow_review_file_name">File name</string>
     <string name="flow_review_app_name">App name</string>
--- a/app/src/test/java/app/pwhs/universalinstaller/state/JournalStateTest.kt
+++ b/app/src/test/java/app/pwhs/universalinstaller/state/JournalStateTest.kt
@@ -40,7 +40,7 @@
             operation.copy(id = "uninstall-id", fileId = null, selectedSplits = emptyList(), startedAt = 50),
             51, Outcome.Uninstalled, iconPng = "aWNvbg==",
         )
-        val active = operation.copy(id = "other-session")
+        val active = operation.copy(id = "other-session", reinstall = true)
         val combined = JournalState(history = listOf(installed), active = active).appendHistory(uninstall)
 
         assertEquals(listOf(uninstall, installed), combined.history)
@@ -66,6 +66,7 @@
         assertFalse(old.files.single().needsReselection)
         assertNull(old.history.single().operation.fileName)
         assertNull(old.history.single().operation.version)
+        assertFalse(old.history.single().operation.reinstall)
         assertNull(old.history.single().iconPng)
         assertNull(old.history.single().failureProblem)
     }
```

### Patch 39

Return to App details with Install or Reinstall available after Android rejects a package.

<!-- patch-file: 39.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -1291,7 +1291,10 @@
         val stageId = UUID.fromString(operation.stageId)
         val review = (mutablePage.value as? ProductPage.Progress)?.review
         val reviewedPlan = plan?.takeIf { it.operationId == stageId && review != null }
-        if (outcome == Outcome.Canceled && review != null && reviewedPlan != null) {
+        val androidRejected = outcome == Outcome.Failed &&
+            (problem == ProductProblem.AndroidRejected || problem == ProductProblem.Downgrade)
+        val returnToReview = outcome == Outcome.Canceled || androidRejected
+        if (returnToReview && review != null && reviewedPlan != null) {
             mutablePage.value = ProductPage.Review(review)
             return
         }
@@ -1304,7 +1307,9 @@
             }
         }
         plan = null
-        if (outcome == Outcome.Canceled && savedState.get<String>(REVIEW_FILE) != null) {
+        val reviewId = operation.fileId.takeIf { androidRejected } ?: savedState.get<String>(REVIEW_FILE)
+        if (returnToReview && (reviewId != null || androidRejected)) {
+            if (reviewId != null) savedState[REVIEW_FILE] = reviewId
             unconditionallyDiscard(stageId)
             restoreSession()
             return
```

### Patch 40

Remove the match count while keeping the no-results message from patch 31.

<!-- patch-file: 40.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -105,13 +105,15 @@
     fun exactFormatSearchMatchesTheSameSingleFileInFolderAndLibrary() {
         display(ProductPage.Picker(PickerFolderState("Packages", listOf(app, bundle))))
         compose.onNodeWithContentDescription("Search by name or format").performTextReplacement(".apk")
-        compose.onNodeWithText("1 matching file").assertIsDisplayed()
+        compose.onNodeWithText("1 matching file").assertDoesNotExist()
+        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
         compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
         display(ProductPage.Files(listOf(app, bundle).map { ProductFile(it.id, it.name, it.format, it.sizeBytes, 1L) }))
         compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
         compose.onNodeWithContentDescription("Search files").performClick()
         compose.onNodeWithContentDescription("Search by name or format").assertIsFocused().performTextReplacement("APK")
-        compose.onNodeWithText("1 matching file").assertIsDisplayed()
+        compose.onNodeWithText("1 matching file").assertDoesNotExist()
+        compose.onNodeWithText("Notes.apk").assertIsDisplayed()
         compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
         compose.onNodeWithContentDescription("Close search").performClick()
         compose.onNodeWithContentDescription("Search by name or format").assertDoesNotExist()
@@ -434,6 +436,7 @@
         compose.onNodeWithText("XAPK").performClick()
         compose.onNodeWithText("Notes.xapk").assertIsDisplayed()
         compose.onNodeWithText("Notes.apk").assertDoesNotExist()
+        compose.onNodeWithText("1 matching file").assertDoesNotExist()
         compose.onNodeWithText("All files").performClick()
         compose.onNodeWithText("Notes.apk").assertIsDisplayed()
         compose.onNodeWithText("Sort").performClick()
@@ -564,10 +567,10 @@
         search.performTextReplacement("Package")
         list.performScrollToIndex(31)
         assertTrue(scrollPosition() > 0f)
-        compose.onNodeWithText(files[30].name).assertIsDisplayed()
+        compose.onNodeWithText(files[31].name).assertIsDisplayed()
         search.performTextReplacement("APK")
         assertEquals(0f, scrollPosition(), 0f)
-        compose.onNodeWithText("24 matching files").assertIsDisplayed()
+        compose.onNodeWithText("24 matching files").assertDoesNotExist()
         first.assertIsDisplayed()
 
         search.performTextReplacement("missing package")
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -142,7 +142,7 @@
     Size(R.string.product_sort_size),
 }
 
-private enum class AppsListContent { Empty, MatchCount, Package }
+private enum class AppsListContent { Empty, NoMatches, Package }
 
 private enum class AppsToolPanel { Closed, Search, Filters }
 
@@ -354,8 +354,8 @@
         }
     }
     val showEmptyLibrary = files.isEmpty() && !page.loading && filter == FileTypeFilter.All
-    val showMatchCount = query.isNotBlank() || filter != FileTypeFilter.All
-    val showNoMatches = showMatchCount && visible.isEmpty() && !page.loading && !showEmptyLibrary
+    val showNoMatches = (query.isNotBlank() || filter != FileTypeFilter.All) &&
+        visible.isEmpty() && !page.loading && !showEmptyLibrary
     val firstFileId = visible.firstOrNull()?.id
     var previousFirstId by rememberSaveable { mutableStateOf<String?>(null) }
     if (previousFirstId != firstFileId) {
@@ -428,8 +428,8 @@
                             )
                         }
                     } else {
-                        if (showMatchCount && (visible.isNotEmpty() || showNoMatches)) {
-                            item(key = "search-count", contentType = AppsListContent.MatchCount) { SearchCount(visible.size) }
+                        if (showNoMatches) {
+                            item(key = "no-match", contentType = AppsListContent.NoMatches) { NoMatchingFiles() }
                         }
                         items(visible, key = ProductFile::id, contentType = { AppsListContent.Package }) { file ->
                             ProductFileRow(file, onAction, showDate = true,
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductPackagePicker.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductPackagePicker.kt
@@ -119,7 +119,6 @@
                             onSearchFocus(it)
                         }
                     }
-                    if (term.isNotEmpty() && matches.isNotEmpty()) SearchCount(matches.size)
                 }
                 when {
                     folder.loading -> item(key = "loading") {
@@ -158,7 +157,7 @@
                             }
                         }
                     }
-                    matches.isEmpty() -> item(key = "no-match") { SearchCount(0) }
+                    matches.isEmpty() -> item(key = "no-match") { NoMatchingFiles() }
                 }
                 items(matches, key = PickerFolderFile::id) { file ->
                     PackageRow(
@@ -249,10 +248,9 @@
 }
 
 @Composable
-internal fun SearchCount(count: Int) {
-    val message = if (count == 0) stringResource(R.string.product_no_matching_files)
-        else pluralStringResource(R.plurals.library_matching_files, count, count)
-    Text(message, Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
+internal fun NoMatchingFiles() {
+    Text(stringResource(R.string.product_no_matching_files),
+        Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
         style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
 }
 
--- a/app/src/main/res/values-ar/picker_strings.xml
+++ b/app/src/main/res/values-ar/picker_strings.xml
@@ -23,12 +23,4 @@
         <item quantity="many">%1$d ملفًا معروضًا</item>
         <item quantity="other">%1$d ملف معروض</item>
     </plurals>
-    <plurals name="library_matching_files">
-        <item quantity="zero">عدد الملفات المطابقة: %1$d</item>
-        <item quantity="one">ملف مطابق واحد (%1$d)</item>
-        <item quantity="two">ملفان مطابقان (%1$d)</item>
-        <item quantity="few">%1$d ملفات مطابقة</item>
-        <item quantity="many">%1$d ملفًا مطابقًا</item>
-        <item quantity="other">%1$d ملف مطابق</item>
-    </plurals>
 </resources>
--- a/app/src/main/res/values/picker_strings.xml
+++ b/app/src/main/res/values/picker_strings.xml
@@ -19,8 +19,4 @@
         <item quantity="one">%1$d file shown</item>
         <item quantity="other">%1$d files shown</item>
     </plurals>
-    <plurals name="library_matching_files">
-        <item quantity="one">%1$d matching file</item>
-        <item quantity="other">%1$d matching files</item>
-    </plurals>
 </resources>
```

### Patch 41

Preserve search text, results, and scroll position when returning from App details.

<!-- patch-file: 41.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -29,8 +29,10 @@
 import androidx.compose.ui.test.assertCountEquals
 import androidx.compose.ui.test.assertIsDisplayed
 import androidx.compose.ui.test.assertIsFocused
+import androidx.compose.ui.test.assertIsNotFocused
 import androidx.compose.ui.test.assertIsNotSelected
 import androidx.compose.ui.test.assertIsSelected
+import androidx.compose.ui.test.assertTextContains
 import androidx.compose.ui.test.captureToImage
 import androidx.compose.ui.test.click
 import androidx.compose.ui.test.hasText
@@ -511,10 +513,11 @@
     }
 
     @Test
-    fun returningFromAppDetailsClosesAppsSearchAndClearsItsQuery() {
-        val notes = ProductFile("notes", "Notes.apk", "APK", 100L, 1L)
+    fun returningFromAppDetailsPreservesAppsSearchAndScrollPosition() {
+        val results = (1..32).map { ProductFile("notes-$it", "Notes $it.apk", "APK", 100L, 1L) }
+        val notes = results[14]
         val weather = ProductFile("weather", "Weather.apk", "APK", 200L, 2L)
-        val files = ProductPage.Files(listOf(notes, weather), deviceAccess = DeviceAccess.Ready)
+        val files = ProductPage.Files(listOf(weather) + results, deviceAccess = DeviceAccess.Ready)
         val details = ProductPage.Review(ProductReview("Notes", notes.name, "com.example.notes", "APK", notes.sizeBytes))
         var page by mutableStateOf<ProductPage>(files)
         compose.runOnUiThread {
@@ -532,17 +535,25 @@
         }
 
         val search = compose.onNodeWithContentDescription("Search by name or format")
+        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
+        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
         compose.onNodeWithContentDescription("Search files").performClick()
         search.performTextReplacement("Notes")
         compose.onNodeWithText(weather.name).assertDoesNotExist()
+        list.performScrollToIndex(14)
+        val before = scrollPosition()
+        assertTrue(before > 0f)
         compose.onNodeWithText(notes.name).performClick()
         compose.onNodeWithText("App details").assertIsDisplayed()
         compose.onNodeWithContentDescription("Back").performClick()
 
-        search.assertDoesNotExist()
-        compose.onNodeWithContentDescription("Search files").assertIsDisplayed()
+        search.assertIsDisplayed().assertTextContains("Notes").assertIsNotFocused()
+        compose.onNodeWithContentDescription("Close search").assertIsDisplayed()
+        assertEquals(before, scrollPosition(), 0f)
         compose.onNodeWithText(notes.name).assertIsDisplayed()
+        search.performTextReplacement("Weather")
         compose.onNodeWithText(weather.name).assertIsDisplayed()
+        compose.onNodeWithText(notes.name).assertDoesNotExist()
     }
 
     @Test
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -278,9 +278,7 @@
                 page, search = search, listState = listState, showSearch = showSearch, showFilters = filtersOpen,
                 sort = sort, filter = filter, filterOptions = filterOptions,
                 onAction = { action ->
-                    if (searchOpen && action is ProductAction.OpenFile &&
-                        page.files.any { it.id == action.id && it.available }
-                    ) closeSearch()
+                    if (showSearch && action is ProductAction.OpenFile) focus.clearFocus()
                     onAction(action)
                 },
                 requestSearchFocus = requestSearchFocus,
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
@@ -38,7 +38,7 @@
 import androidx.compose.foundation.layout.width
 import androidx.compose.foundation.layout.widthIn
 import androidx.compose.foundation.layout.windowInsetsPadding
-import androidx.compose.foundation.lazy.LazyListState
+import androidx.compose.foundation.lazy.rememberLazyListState
 import androidx.compose.foundation.rememberScrollState
 import androidx.compose.foundation.selection.selectable
 import androidx.compose.foundation.selection.selectableGroup
@@ -197,8 +197,8 @@
     }
     var searching by remember(tab, page is ProductPage.Picker) { mutableStateOf(false) }
     var showRating by rememberSaveable(page::class) { mutableStateOf(false) }
-    // Keep the position when backing out of App details within this activity.
-    val appsListState = remember { LazyListState() }
+    // Keep the Apps position while viewing details, including activity recreation.
+    val appsListState = rememberLazyListState()
     val onNavigationAction: (ProductAction) -> Unit = { action ->
         if (action == ProductAction.ShowFiles ||
             (action is ProductAction.SelectTab && action.tab == ProductTab.Files && tab != ProductTab.Files)
```

### Patch 42

Read Android’s install source and show it in Apps and App details.

<!-- patch-file: 42.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -48,6 +48,7 @@
 import androidx.compose.ui.text.TextLayoutResult
 import androidx.compose.ui.text.style.TextOverflow
 import androidx.compose.ui.unit.dp
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductAction
 import app.pwhs.universalinstaller.presentation.product.ProductAssets
@@ -695,8 +696,11 @@
         display(ProductPage.Review(review.copy(
             fileName = "", format = "", relation = ProductRelation.Update,
             installedOnDevice = true, installedOnly = true, canOpenApp = true,
+            installSource = AppInstallSource.Apk,
         )))
         reviewHeading(review.appLabel).assertIsDisplayed()
+        compose.onNodeWithText("Installed from").performScrollTo().assertIsDisplayed()
+        compose.onNodeWithText("APK file").assertIsDisplayed()
         compose.onNodeWithText("File name").assertDoesNotExist()
         compose.onNodeWithText("File location").assertDoesNotExist()
         compose.onNodeWithText("Reinstall").assertDoesNotExist()
@@ -709,10 +713,12 @@
     fun playStoreAppShowsAndCopiesItsInstalledBaseApkLocation() {
         val baseApk = "/data/app/~~example/com.example.installer.fixture-123/base.apk"
         val installed = review.copy(
-            installedOnDevice = true, installedOnly = true, installedFromPlayStore = true,
-            relation = ProductRelation.Update, installedBaseApkPath = baseApk,
+            installedOnDevice = true, installedOnly = true,
+            relation = ProductRelation.Update, installedBaseApkPath = baseApk, installSource = AppInstallSource.GooglePlay,
         )
         display(ProductPage.Review(installed))
+        compose.onNodeWithText("Installed from").performScrollTo().assertIsDisplayed()
+        compose.onNodeWithText("Google Play").assertIsDisplayed()
         compose.onNodeWithText("File location").performScrollTo().assertIsDisplayed()
         compose.onNodeWithContentDescription("Open containing folder").assertDoesNotExist()
         compose.onNodeWithText("base.apk").performScrollTo().performClick()
@@ -731,7 +737,7 @@
 
     @Test
     fun playStoreAppShowsReinstallOnlyAfterItsLocalArchiveIsVerified() {
-        val installed = review.copy(installedOnDevice = true, installedFromPlayStore = true, canOpenApp = true)
+        val installed = review.copy(installedOnDevice = true, installSource = AppInstallSource.GooglePlay, canOpenApp = true)
         display(ProductPage.Review(installed, inspecting = true))
         compose.onNodeWithText("Reinstall").assertDoesNotExist()
         compose.onNodeWithText("Install").assertDoesNotExist()
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -55,6 +55,7 @@
 import androidx.lifecycle.SavedStateHandle
 import androidx.lifecycle.ViewModelProvider
 import androidx.lifecycle.viewModelScope
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.DeviceAccess
 import app.pwhs.universalinstaller.presentation.product.FileTypeFilter
 import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
@@ -164,6 +165,23 @@
     }
 
     @Test
+    fun appsShowTheInstallSourceForInstalledPackages() {
+        val play = ProductFile("play", "Play Notes", "", 100L, 1L,
+            installed = true, installedOnly = true, installSource = AppInstallSource.GooglePlay)
+        val apk = ProductFile("apk", "Reader.apk", "APK", 100L, 1L,
+            installed = true, installSource = AppInstallSource.Apk)
+        val unknown = ProductFile("unknown", "Clock", "", 100L, 1L,
+            installed = true, installedOnly = true, installSource = AppInstallSource.Unknown)
+        val download = ProductFile("download", "Camera.apk", "APK", 100L, 1L)
+        display(ProductPage.Files(listOf(play, apk, unknown, download), deviceAccess = DeviceAccess.Ready))
+        compose.onNode(hasText(play.name) and hasText("Google Play", substring = true)).assertIsDisplayed()
+        compose.onNode(hasText(apk.name) and hasText("APK file", substring = true)).assertIsDisplayed()
+        compose.onNode(hasText(unknown.name) and hasText("Unknown source", substring = true)).assertIsDisplayed()
+        compose.onNodeWithText(download.name).assertIsDisplayed()
+        compose.onNode(hasText(download.name) and hasText("APK file", substring = true)).assertDoesNotExist()
+    }
+
+    @Test
     fun newlyInstalledAppAppearsAtTheTopAndCanBeFilteredOutWithArchives() {
         var files by mutableStateOf((1..20).map {
             ProductFile("file-$it", "Package $it.apk", "APK", 100L, 1L, addedAtMillis = 1L)
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -16,6 +16,7 @@
 import app.pwhs.core.install.PackageProblem
 import app.pwhs.core.install.readDevicePackagePreview
 import app.pwhs.universalinstaller.BuildConfig
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.DeviceAccess
 import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductAction
@@ -137,6 +138,7 @@
                 val review = (model.page.value as ProductPage.Review).packageReview
                 assertFalse(review.canShare)
                 assertTrue(review.canSharePlayStoreLink)
+                assertEquals(AppInstallSource.GooglePlay, review.installSource)
                 assertEquals(details.permissions, review.installedPermissions)
                 assertEquals(details.version, review.version)
                 assertEquals(application.applicationInfo.sourceDir, review.installedBaseApkPath)
@@ -177,10 +179,13 @@
             runBlocking { withTimeout(10_000) { model.initialized.first { it } } }
             instrumentation.runOnMainSync {
                 model.action(ProductAction.ShowFiles)
+                val apps = model.page.value as ProductPage.Files
+                assertEquals(AppInstallSource.GooglePlay, apps.files.single { it.id == archive.id }.reportedInstallSource)
                 model.action(ProductAction.OpenFile(archive.id))
                 val pending = model.page.value as ProductPage.Review
                 assertTrue(pending.inspecting)
                 assertTrue(pending.packageReview.installedFromPlayStore)
+                assertEquals(AppInstallSource.GooglePlay, pending.packageReview.installSource)
                 assertEquals(application.applicationInfo.sourceDir, pending.packageReview.installedBaseApkPath)
                 assertFalse(pending.canQueueInstall)
                 model.action(ProductAction.Install)
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -987,16 +987,20 @@
 private class AppsFileMetadata(private val context: Context, locale: Locale, timeZone: TimeZone) {
     private val formatter = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { this.timeZone = timeZone }
     private val bidi = BidiFormatter.getInstance(locale)
-    private val rows = LruCache<Pair<Long?, Long?>, String>(256)
+    private val rows = LruCache<Triple<Long?, Long?, AppInstallSource?>, String>(256)
 
     fun text(file: ProductFile): String {
-        val key = file.sizeBytes to file.storageDateMillis
+        val source = file.reportedInstallSource.takeIf { file.installed && it != AppInstallSource.System }
+        val key = Triple(file.sizeBytes, file.storageDateMillis, source)
         rows.get(key)?.let { return it }
         val size = key.first?.let { Formatter.formatFileSize(context, it) } ?: context.getString(R.string.picker_size_unknown)
         val date = key.second?.let { formatter.format(Date(it)) } ?: context.getString(R.string.library_file_date_unknown)
-        return context.getString(R.string.product_file_meta, bidi.unicodeWrap(size), bidi.unicodeWrap(date)).also {
-            rows.put(key, it)
-        }
+        val fileInfo = context.getString(R.string.product_file_meta, bidi.unicodeWrap(size), bidi.unicodeWrap(date))
+        val metadata = if (source == null) fileInfo else context.getString(
+            R.string.product_file_meta, fileInfo, bidi.unicodeWrap(context.getString(source.label)),
+        )
+        rows.put(key, metadata)
+        return metadata
     }
 }
 
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -543,6 +543,9 @@
             } else if (file.format != "APK SET" && file.fileName.isNotEmpty()) {
                 AdaptiveTechnicalField(R.string.flow_review_file_name, file.fileName, widthPx, allowInline = inline)
             }
+            file.installSource?.let { source ->
+                DetailField(R.string.flow_review_install_source, stringResource(source.label), inline)
+            }
             if (file.format != "APK SET" && !file.installedOnly) {
                 DetailField(
                     R.string.flow_review_file_location,
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -158,14 +158,26 @@
     val newSinceRefresh: Boolean = false,
     val installedOnly: Boolean = false,
     val systemApp: Boolean = false,
+    // Older Apps indexes stored only whether the installer was Google Play.
     val installedFromPlayStore: Boolean? = null,
     val version: String? = null,
     val minSdk: Int? = null,
     val archiveDetails: ArchiveDetails? = null,
+    val installSource: AppInstallSource? = null,
 ) {
     val storageDateMillis get() = addedAtMillis ?: modifiedAtMillis
     val appsDisplayName get() = installedAppLabel?.takeIf { installed } ?: name
     val canShare get() = available && !installedOnly
+    val reportedInstallSource get() = installSource ?: AppInstallSource.GooglePlay.takeIf { installedFromPlayStore == true }
+}
+
+@Serializable
+enum class AppInstallSource(@StringRes val label: Int) {
+    GooglePlay(R.string.product_install_source_play_store),
+    Apk(R.string.product_install_source_apk),
+    OtherStore(R.string.product_install_source_other_store),
+    System(R.string.product_install_source_system),
+    Unknown(R.string.product_install_source_unknown),
 }
 
 data class ProductReview(
@@ -192,13 +204,14 @@
     val installedAppLabel: String? = null,
     val installedOnDevice: Boolean = false,
     val installedOnly: Boolean = false,
-    val installedFromPlayStore: Boolean = false,
     val canShare: Boolean = false,
     val canSharePlayStoreLink: Boolean = false,
     val systemApp: Boolean = false,
     val installedBaseApkPath: String? = null,
+    val installSource: AppInstallSource? = null,
 ) {
     val hasMatchingInstall get() = problem == null && relation == ProductRelation.Update
+    val installedFromPlayStore get() = installSource == AppInstallSource.GooglePlay
 }
 
 @Serializable
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
@@ -2,6 +2,7 @@
 
 import android.util.AtomicFile
 import androidx.compose.ui.graphics.ImageBitmap
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductFile
 import java.io.File
@@ -21,6 +22,7 @@
     val canOpenApp: Boolean,
     val systemApp: Boolean = false,
     val details: InstalledAppDetails? = null,
+    val installSource: AppInstallSource? = null,
 )
 
 @Serializable
--- /dev/null
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/InstalledAppSource.kt
@@ -0,0 +1,35 @@
+package app.pwhs.universalinstaller.state
+
+import android.content.pm.PackageInstaller
+import android.content.pm.PackageManager
+import android.os.Build
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
+
+@Suppress("DEPRECATION")
+internal fun PackageManager.readInstallSource(packageName: String, installerApp: String, systemApp: Boolean): AppInstallSource = runCatching {
+    if (Build.VERSION.SDK_INT >= 30) {
+        val source = getInstallSourceInfo(packageName)
+        val initiatingApp = source.initiatingPackageName
+        val installer = source.installingPackageName ?: initiatingApp
+        val packageSource = if (Build.VERSION.SDK_INT >= 33) source.packageSource else null
+        val reported = classifyInstallSource(installer, packageSource, installerApp, systemApp)
+        if (reported == AppInstallSource.Unknown && initiatingApp != installer && initiatingApp != null) {
+            classifyInstallSource(initiatingApp, packageSource, installerApp, systemApp)
+        } else reported
+    } else {
+        classifyInstallSource(getInstallerPackageName(packageName), null, installerApp, systemApp)
+    }
+}.getOrElse { classifyInstallSource(null, null, installerApp, systemApp) }
+
+internal fun classifyInstallSource(
+    installer: String?, packageSource: Int?, installerApp: String, systemApp: Boolean,
+): AppInstallSource = when {
+    installer == "com.android.vending" -> AppInstallSource.GooglePlay
+    installer == installerApp -> AppInstallSource.Apk
+    packageSource == PackageInstaller.PACKAGE_SOURCE_STORE -> AppInstallSource.OtherStore
+    packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
+        packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> AppInstallSource.Apk
+    installer == "com.android.packageinstaller" || installer == "com.google.android.packageinstaller" -> AppInstallSource.Apk
+    systemApp -> AppInstallSource.System
+    else -> AppInstallSource.Unknown
+}
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -48,6 +48,7 @@
 import app.pwhs.universalinstaller.BuildConfig
 import app.pwhs.universalinstaller.R
 import android.provider.DocumentsContract
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
 import app.pwhs.universalinstaller.presentation.product.DeviceAccess
 import app.pwhs.universalinstaller.presentation.product.FileTypeFilter
@@ -840,9 +841,11 @@
         val archiveDetails = selected?.archiveDetails ?: source?.let { deviceFiles[it.toString()]?.archiveDetails }
         val previousReview = (mutablePage.value as? ProductPage.Review)?.packageReview
             ?.takeIf { it.packageName == inspected.packageName }
-        val fromPlayStore = matchesInstalledApp &&
-            (previousReview?.installedFromPlayStore == true || indexedPlayStoreInstall(inspected.packageName))
         val systemApp = previousReview?.systemApp == true || isInstalledSystemApp(inspected.packageName)
+        val installSource = if (matchesInstalledApp) {
+            indexedInstallSource(inspected.packageName) ?: previousReview?.installSource
+                ?: app.packageManager.readInstallSource(inspected.packageName, app.packageName, systemApp)
+        } else null
         val icon = installedPreview?.icon
         val review = ProductPage.Review(
             packageReview = ProductReview(
@@ -859,8 +862,8 @@
                 assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
                 icon = icon,
                 installedAppLabel = installedPreview?.label,
-                installedFromPlayStore = fromPlayStore,
-                installedBaseApkPath = if (fromPlayStore) {
+                installSource = installSource,
+                installedBaseApkPath = if (installSource == AppInstallSource.GooglePlay) {
                     previousReview?.installedBaseApkPath ?: installedBaseApkPath(inspected.packageName, installedDetails)
                 } else null,
                 installedMinSdk = installedDetails?.minSdk,
@@ -1245,6 +1248,7 @@
         val (installed, iconPng) = withContext(Dispatchers.IO) {
             val preview = if (installApplied) installedAppPreview(operation.packageName) ?: InstalledAppPreview(
                 operation.label, null, canOpenApp = runCatching { canLaunch(operation) }.getOrDefault(false),
+                installSource = AppInstallSource.Apk,
             ) else null
             val icon = preview?.icon ?: installedApplication(operation.packageName)?.let(::loadInstalledIcon)
             preview to encodeHistoryIcon(icon)
@@ -1446,7 +1450,9 @@
         val details = indexed?.details
         val label = launcher?.appsDisplayName ?: indexed?.label ?: archive?.installedAppLabel
         val systemApp = launcher?.systemApp ?: indexed?.systemApp ?: isInstalledSystemApp(packageName)
-        val fromPlayStore = launcher?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
+        val installSource = indexedInstallSource(packageName) ?: archive?.installSource
+            ?: app.packageManager.readInstallSource(packageName, app.packageName, systemApp)
+        val fromPlayStore = installSource == AppInstallSource.GooglePlay
         val preview = ProductReview(
             appLabel = label ?: packageName, fileName = "", packageName = packageName, format = "", sizeBytes = launcher?.sizeBytes,
             icon = launcher?.installedIcon ?: indexed?.icon ?: archive?.icon, installedAppLabel = label,
@@ -1457,7 +1463,7 @@
             firstInstalledAtMillis = details?.firstInstalledAtMillis ?: launcher?.addedAtMillis,
             installedMinSdk = details?.minSdk,
             installedPermissions = details?.permissions,
-            installedFromPlayStore = fromPlayStore,
+            installSource = installSource,
             installedBaseApkPath = if (fromPlayStore) installedBaseApkPath(packageName, details) else null,
             canSharePlayStoreLink = !systemApp && fromPlayStore,
             systemApp = systemApp,
@@ -1501,7 +1507,9 @@
         val installed = installedPackages?.get(file.packageName)?.takeIf { file.installed }
         val details = installed?.details
         val archive = file.archiveDetails
-        val playStorePackage = file.packageName?.takeIf { file.installed && indexedPlayStoreInstall(it) }
+        val installSource = file.packageName?.takeIf { file.installed }?.let { packageName ->
+            file.reportedInstallSource ?: app.packageManager.readInstallSource(packageName, app.packageName, file.systemApp)
+        }
         return ProductReview(
             appLabel = file.appsDisplayName,
             fileName = file.name,
@@ -1514,8 +1522,9 @@
             signerFingerprints = archive?.signerFingerprints.orEmpty(),
             installedAppLabel = file.installedAppLabel,
             installedOnDevice = file.installed,
-            installedFromPlayStore = playStorePackage != null,
-            installedBaseApkPath = playStorePackage?.let { installedBaseApkPath(it, details) },
+            installSource = installSource,
+            installedBaseApkPath = file.packageName?.takeIf { installSource == AppInstallSource.GooglePlay }
+                ?.let { installedBaseApkPath(it, details) },
             canOpenApp = installed?.canOpenApp == true,
             addedAtMillis = file.addedAtMillis,
             modifiedAtMillis = file.modifiedAtMillis,
@@ -1835,13 +1844,16 @@
                 val label = loadInstalledLabel(application) ?: application.packageName
                 val icon = previousApps[application.packageName]?.takeIf { it.modifiedAtMillis == lastUpdated }?.installedIcon
                     ?: loadInstalledIcon(application)
-                installed[application.packageName] = InstalledAppPreview(label, icon, canOpenApp = true, systemApp, details)
+                val installSource = app.packageManager.readInstallSource(application.packageName, app.packageName, systemApp)
+                installed[application.packageName] = InstalledAppPreview(
+                    label, icon, canOpenApp = true, systemApp, details, installSource,
+                )
                 ProductFile(
                     id = "installed:${application.packageName}", name = label, format = "", sizeBytes = installedAppSize(application),
                     selectedAtMillis = firstInstalled ?: 0L, addedAtMillis = firstInstalled,
                     modifiedAtMillis = lastUpdated, packageName = application.packageName,
                     installed = true, installedIcon = icon, installedAppLabel = label, installedOnly = true,
-                    systemApp = systemApp, installedFromPlayStore = isPlayStoreInstall(application.packageName),
+                    systemApp = systemApp, installSource = installSource,
                     version = details.version, minSdk = details.minSdk,
                 )
             }.toList()
@@ -1850,14 +1862,6 @@
     private fun ApplicationInfo.isSystemApp() =
         flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
 
-    @Suppress("DEPRECATION")
-    private fun isPlayStoreInstall(packageName: String): Boolean = runCatching {
-        val manager = app.packageManager
-        val installer = if (Build.VERSION.SDK_INT >= 30) manager.getInstallSourceInfo(packageName).installingPackageName
-            else manager.getInstallerPackageName(packageName)
-        installer == "com.android.vending"
-    }.getOrDefault(false)
-
     private fun installedAppSize(application: ApplicationInfo): Long? =
         (listOfNotNull(application.publicSourceDir) + application.splitPublicSourceDirs.orEmpty())
             .sumOf { File(it).length() }.takeIf { it > 0 }
@@ -1865,8 +1869,8 @@
     private fun isInstalledSystemApp(packageName: String): Boolean =
         installedPackages?.get(packageName)?.systemApp ?: (installedApplication(packageName)?.isSystemApp() == true)
 
-    private fun indexedPlayStoreInstall(packageName: String): Boolean =
-        launcherApps.firstOrNull { it.packageName == packageName }?.installedFromPlayStore ?: isPlayStoreInstall(packageName)
+    private fun indexedInstallSource(packageName: String): AppInstallSource? = installedPackages?.get(packageName)?.installSource
+        ?: launcherApps.firstOrNull { it.packageName == packageName }?.reportedInstallSource
 
     private fun installedBaseApkPath(packageName: String, details: InstalledAppDetails?): String? =
         details?.baseApkPath ?: installedApplication(packageName)?.sourceDir
@@ -1885,11 +1889,13 @@
     ): InstalledAppPreview? {
         val info = installedPackageInfo(packageName) ?: return null
         val application = info.applicationInfo ?: return null
+        val systemApp = application.isSystemApp()
         return InstalledAppPreview(
             loadInstalledLabel(application), loadInstalledIcon(application),
             canOpenApp = runCatching { app.packageManager.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false),
-            systemApp = application.isSystemApp(),
+            systemApp = systemApp,
             details = installedAppDetails(info, permissionLabels),
+            installSource = app.packageManager.readInstallSource(packageName, app.packageName, systemApp),
         )
     }
 
@@ -1996,6 +2002,9 @@
         val represented = matching.filter(ProductFile::available).mapNotNullTo(mutableSetOf(), ProductFile::packageName)
         val unbackedApps = launcherApps.filter {
             it.packageName !in represented && (snapshot.showSystemApps || !it.systemApp)
+        }.map { file ->
+            val source = installedByName?.get(file.packageName)?.installSource
+            if (source != null && source != file.installSource) file.copy(installSource = source) else file
         }
         val visibleArchives = matching.mapNotNull { file ->
             val installed = installedByName?.get(file.packageName)
@@ -2004,6 +2013,7 @@
                 installed = installed != null, installedIcon = installed?.icon, installedAppLabel = installed?.label,
                 newSinceRefresh = (savedUris[file.id] ?: file.id) in newDeviceFileIds,
                 systemApp = installed?.systemApp == true,
+                installSource = file.packageName?.takeIf { installed != null }?.let(::indexedInstallSource),
             )
         }
         val visible = if (hideInstalled) visibleArchives else visibleArchives + unbackedApps
--- a/app/src/main/res/values-ar/flow_strings.xml
+++ b/app/src/main/res/values-ar/flow_strings.xml
@@ -5,6 +5,12 @@
     <string name="flow_technical_details">التفاصيل التقنية</string>
     <string name="flow_review_file_name">اسم الملف</string>
     <string name="flow_review_app_name">اسم التطبيق</string>
+    <string name="flow_review_install_source">مصدر التثبيت</string>
+    <string name="product_install_source_play_store">Google Play</string>
+    <string name="product_install_source_apk">ملف APK</string>
+    <string name="product_install_source_other_store">متجر آخر</string>
+    <string name="product_install_source_system">نظام Android</string>
+    <string name="product_install_source_unknown">مصدر غير معروف</string>
     <string name="flow_review_file_location">موقع الملف</string>
     <string name="flow_review_installed_apk_location">موقع ملف APK المثبّت</string>
     <string name="flow_review_show_full_location">عرض الموقع الكامل</string>
--- a/app/src/main/res/values/flow_strings.xml
+++ b/app/src/main/res/values/flow_strings.xml
@@ -5,6 +5,12 @@
     <string name="flow_technical_details">Technical details</string>
     <string name="flow_review_file_name">File name</string>
     <string name="flow_review_app_name">App name</string>
+    <string name="flow_review_install_source">Installed from</string>
+    <string name="product_install_source_play_store">Google Play</string>
+    <string name="product_install_source_apk">APK file</string>
+    <string name="product_install_source_other_store">Other store</string>
+    <string name="product_install_source_system">Android system</string>
+    <string name="product_install_source_unknown">Unknown source</string>
     <string name="flow_review_file_location">File location</string>
     <string name="flow_review_installed_apk_location">Installed APK location</string>
     <string name="flow_review_show_full_location">Show full location</string>
--- /dev/null
+++ b/app/src/test/java/app/pwhs/universalinstaller/state/InstalledAppSourceTest.kt
@@ -0,0 +1,25 @@
+package app.pwhs.universalinstaller.state
+
+import android.content.pm.PackageInstaller
+import app.pwhs.universalinstaller.presentation.product.AppInstallSource
+import org.junit.Assert.assertEquals
+import org.junit.Test
+
+class InstalledAppSourceTest {
+    @Test
+    fun reportsOnlyKnownApkAndStoreInstalls() {
+        val pureApps = "com.example.installer"
+        fun source(installer: String?, type: Int? = null, systemApp: Boolean = false) =
+            classifyInstallSource(installer, type, pureApps, systemApp)
+
+        assertEquals(AppInstallSource.GooglePlay, source("com.android.vending"))
+        assertEquals(AppInstallSource.Apk, source(pureApps))
+        assertEquals(AppInstallSource.Apk, source("com.android.packageinstaller"))
+        assertEquals(AppInstallSource.Apk, source(null, PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE))
+        assertEquals(AppInstallSource.Apk, source("browser", PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE))
+        assertEquals(AppInstallSource.OtherStore, source("another.store", PackageInstaller.PACKAGE_SOURCE_STORE))
+        assertEquals(AppInstallSource.System, source(null, systemApp = true))
+        assertEquals(AppInstallSource.Unknown, source("unrecognized"))
+        assertEquals(AppInstallSource.Unknown, source(null))
+    }
+}
```

### Patch 43

Use the dedicated APKM icon on Apps and App details.

<!-- patch-file: 43.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -230,9 +230,9 @@
     }
 
     @Test
-    fun reviewShowsApkAndXapkIconsWithoutABackground() {
+    fun reviewShowsApkXapkAndApkmIconsWithoutABackground() {
         assumeTrue(Build.VERSION.SDK_INT >= 26)
-        for (format in listOf("APK", "XAPK")) {
+        for (format in listOf("APK", "XAPK", "APKM")) {
             display(ProductPage.Review(review.copy(format = format)))
             val root = compose.onRoot()
             val rootBounds = root.fetchSemanticsNode().boundsInRoot
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -682,7 +682,8 @@
 internal fun packageFileGlyph(format: String): Int = when (format) {
     "APK" -> R.drawable.library_package_apk
     "XAPK" -> R.drawable.library_package_xpk
-    "APKS", "APKM", "APK+", "APK SET" -> R.drawable.library_package_bundle
+    "APKM" -> R.drawable.library_package_apkm
+    "APKS", "APK+", "APK SET" -> R.drawable.library_package_bundle
     else -> R.drawable.library_package_file
 }
 
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt
@@ -498,7 +498,11 @@
 @Composable
 private fun PackageIcon(file: ProductReview, size: Dp) {
     if (file.icon == null) {
-        PackageMark(size, packageFileGlyph(file.format), showBackground = file.format != "APK" && file.format != "XAPK")
+        val showBackground = when (file.format) {
+            "APK", "XAPK", "APKM" -> false
+            else -> true
+        }
+        PackageMark(size, packageFileGlyph(file.format), showBackground = showBackground)
     } else {
         Image(file.icon, null, Modifier.size(size).clip(MaterialTheme.shapes.medium))
     }
--- /dev/null
+++ b/app/src/main/res/drawable/library_package_apkm.xml
@@ -0,0 +1,18 @@
+<vector xmlns:android="http://schemas.android.com/apk/res/android"
+    android:width="32dp" android:height="36dp"
+    android:viewportWidth="32" android:viewportHeight="36">
+    <path android:fillColor="@android:color/transparent" android:strokeColor="#FF000000"
+        android:strokeWidth="1.55" android:strokeLineCap="round" android:strokeLineJoin="round"
+        android:pathData="M1.75,12V6a3.5,3.5 0,0 1,3.5 -3.5H17" />
+    <path android:fillColor="#FF000000" android:fillAlpha=".1"
+        android:pathData="M8.5,6H21l9,8.5v15a3,3 0,0 1,-3 3H8.5a3,3 0,0 1,-3 -3V9a3,3 0,0 1,3 -3Z" />
+    <path android:fillColor="#FF000000" android:fillAlpha=".22"
+        android:pathData="M21,6v5.5a3,3 0,0 0,3 3h6Z" />
+    <path android:fillColor="@android:color/transparent" android:strokeColor="#FF000000"
+        android:strokeWidth="1.55" android:strokeLineCap="round" android:strokeLineJoin="round"
+        android:pathData="M8.5,6H21l9,8.5v15a3,3 0,0 1,-3 3H8.5a3,3 0,0 1,-3 -3V9a3,3 0,0 1,3 -3ZM21,6v5.5a3,3 0,0 0,3 3h6" />
+    <!-- APKM uses a narrower stroke so all four letters fit at the file row size. -->
+    <path android:fillColor="@android:color/transparent" android:strokeColor="#FF000000"
+        android:strokeWidth="1.2" android:strokeLineCap="round" android:strokeLineJoin="round"
+        android:pathData="M8.2,27.25l2.05,-7.5 2.05,7.5M8.95,24.7h2.6M14.15,27.25v-7.5h1.6a1.65,1.65 0,0 1,0 3.3h-1.6M19.2,19.75v7.5M22.65,19.75l-3.45,3.7 3.45,3.8M24.55,27.25v-7.5l1.85,4.2 1.85,-4.2v7.5" />
+</vector>
```

### Patch 44

Group APK files that represent the same installed version and retain older versions with a badge.

<!-- patch-file: 44.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -107,9 +107,82 @@
             val preview = checkNotNull(readDevicePackagePreview(fixture) {})
             assertEquals(application.packageName, preview.packageName)
             assertEquals(BuildConfig.VERSION_NAME, preview.version)
+            assertEquals(BuildConfig.VERSION_CODE.toLong(), preview.versionCode)
             assertEquals(application.applicationInfo.minSdkVersion, preview.minSdk)
         } finally {
             fixture.delete()
+        }
+    }
+
+    @Test
+    fun appsGroupsArchivesByVersionOfAnInstalledPackage() {
+        val instrumentation = InstrumentationRegistry.getInstrumentation()
+        val application = ApplicationProvider.getApplicationContext<Application>()
+        assumeTrue("The Apps index requires shared file access", DevicePackageFiles.hasAccess(application))
+        val indexFile = File.createTempFile("apps-archive-versions-", ".json", application.cacheDir)
+        val index = DeviceAppsIndex(indexFile)
+        val journal = InstallerJournal(application)
+        val packageName = "com.example.pureapps.archiveversions"
+        val packageWithOnlyOlderArchive = "$packageName.other"
+        val sameNameUninstalledPackage = "$packageName.uninstalled"
+        fun archive(id: String, name: String, code: Long) = ProductFile(
+            id, "Same name.apk", "APK", 100L, 1L, discovered = true,
+            packageName = name, version = "1.0", versionCode = code,
+        )
+        val current = archive("current", packageName, 12L)
+        val older = archive("older", packageName, 11L)
+        val newer = archive("newer", packageName, 13L)
+        val bundle = current.copy(id = "bundle", name = "Same name.xapk", format = "XAPK")
+        val onlyOlder = archive("only-older", packageWithOnlyOlderArchive, 11L)
+        val uninstalled = archive("uninstalled", sameNameUninstalledPackage, 12L)
+        val launchers = listOf(packageName, packageWithOnlyOlderArchive).map { name ->
+            ProductFile("installed:$name", name, "", null, 1L, packageName = name, installed = true, installedOnly = true)
+        }
+        val installed = launchers.associate { launcher ->
+            checkNotNull(launcher.packageName) to InstalledAppPreview(
+                launcher.name, canOpenApp = true,
+                details = InstalledAppDetails("1.0", 24, 1L, emptyList(), versionCode = 12L),
+            )
+        }
+        val unavailable = SelectedFile(
+            UUID.randomUUID().toString(), "content://invalid.pureapps/$packageName", current.name, current.format,
+            bytes = 100L, selectedAt = 1L, needsReselection = true, packageName = packageName, version = "1.0",
+        )
+        val previous = runBlocking { journal.read() }
+        var model: ProductViewModel? = null
+        try {
+            runBlocking {
+                journal.edit { it.copy(files = listOf(unavailable) + it.files, hideInstalledApps = false) }
+                index.save(DeviceAppsSnapshot(
+                    listOf(current, current.copy(id = "duplicate-current"), older, older.copy(id = "duplicate-older"),
+                        newer, bundle, onlyOlder, uninstalled),
+                    launchers, installed,
+                ))
+            }
+            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), index) }
+            val loadedModel = checkNotNull(model)
+            runBlocking { withTimeout(10_000) { loadedModel.initialized.first { it } } }
+            lateinit var rows: List<ProductFile>
+            instrumentation.runOnMainSync {
+                loadedModel.action(ProductAction.ShowFiles)
+                rows = (loadedModel.page.value as ProductPage.Files).files.filter {
+                    it.packageName in setOf(packageName, packageWithOnlyOlderArchive, sameNameUninstalledPackage)
+                }
+            }
+            assertEquals(setOf(current.id, older.id, newer.id, bundle.id, onlyOlder.id, uninstalled.id, launchers.last().id),
+                rows.mapTo(mutableSetOf(), ProductFile::id))
+            assertEquals(setOf(older.id, onlyOlder.id), rows.filter(ProductFile::isOlderVersion).mapTo(mutableSetOf(), ProductFile::id))
+            assertEquals(setOf(current.id, bundle.id, launchers.last().id),
+                rows.filter(ProductFile::isInstalledVersion).mapTo(mutableSetOf(), ProductFile::id))
+        } finally {
+            runBlocking {
+                model?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
+                journal.edit {
+                    it.copy(files = it.files.filterNot { file -> file.id == unavailable.id },
+                        hideInstalledApps = previous.hideInstalledApps)
+                }
+            }
+            indexFile.delete()
         }
     }
 
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -731,6 +731,7 @@
         metadataColor = if (inFilesPage) colors.packageMetadataColor else colors.onSurfaceVariant,
         newSinceRefresh = inFilesPage && file.newSinceRefresh,
         systemApp = inFilesPage && file.systemApp,
+        olderVersion = inFilesPage && file.isOlderVersion,
         installedIcon = file.installedIcon,
         singleLineFilename = inFilesPage && !file.installed,
         appLabel = inFilesPage && file.installed,
@@ -784,6 +785,7 @@
     metadataColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
     newSinceRefresh: Boolean = false,
     systemApp: Boolean = false,
+    olderVersion: Boolean = false,
     showFilenamePreview: Boolean = true,
     trailingGap: Dp = 0.dp,
     dividerEndInset: Dp? = null,
@@ -831,6 +833,9 @@
                     PackageFilename(title, Modifier.fillMaxWidth(), singleLine = singleLineFilename, appLabel = appLabel)
                 }
                 Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
+                    if (olderVersion) {
+                        FileRowBadge(R.string.library_older_version, colors.secondaryContainer, colors.onSecondaryContainer)
+                    }
                     Text(metadata, Modifier.weight(1f, fill = false),
                         style = MaterialTheme.typography.bodySmall, color = metadataColor)
                     if (newSinceRefresh) {
@@ -926,14 +931,14 @@
 private fun FileInstallButton(file: ProductFile, actionLabelWidth: Dp, onAction: (ProductAction) -> Unit) {
     val label = when {
         !file.available -> R.string.library_find_file
-        file.installed -> R.string.library_uninstall
+        file.isInstalledVersion -> R.string.library_uninstall
         else -> R.string.library_install
     }
     TextButton(
         onClick = {
             onAction(when {
                 !file.available -> ProductAction.OpenFile(file.id)
-                file.installed -> ProductAction.UninstallFile(file.id)
+                file.isInstalledVersion -> ProductAction.UninstallFile(file.id)
                 else -> ProductAction.InstallFile(file.id)
             })
         },
@@ -991,7 +996,7 @@
     private val rows = LruCache<Triple<Long?, Long?, AppInstallSource?>, String>(256)
 
     fun text(file: ProductFile): String {
-        val source = file.reportedInstallSource.takeIf { file.installed && it != AppInstallSource.System }
+        val source = file.reportedInstallSource.takeIf { file.isInstalledVersion && it != AppInstallSource.System }
         val key = Triple(file.sizeBytes, file.storageDateMillis, source)
         rows.get(key)?.let { return it }
         val size = key.first?.let { Formatter.formatFileSize(context, it) } ?: context.getString(R.string.picker_size_unknown)
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -164,9 +164,14 @@
     val minSdk: Int? = null,
     val archiveDetails: ArchiveDetails? = null,
     val installSource: AppInstallSource? = null,
+    val versionCode: Long? = null,
+    val installedVersionCode: Long? = null,
 ) {
     val storageDateMillis get() = addedAtMillis ?: modifiedAtMillis
     val appsDisplayName get() = installedAppLabel?.takeIf { installed } ?: name
+    val isDifferentVersion get() = versionCode != null && installedVersionCode != null && versionCode != installedVersionCode
+    val isOlderVersion get() = versionCode != null && installedVersionCode != null && versionCode < installedVersionCode
+    val isInstalledVersion get() = installed && !isDifferentVersion
     val canShare get() = available && !installedOnly
     val reportedInstallSource get() = installSource ?: AppInstallSource.GooglePlay.takeIf { installedFromPlayStore == true }
 }
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DeviceAppsIndex.kt
@@ -32,6 +32,7 @@
     val firstInstalledAtMillis: Long?,
     val permissions: List<InstalledPermission>,
     val baseApkPath: String? = null,
+    val versionCode: Long? = null,
 )
 
 @Serializable
@@ -39,6 +40,7 @@
     val archives: List<ProductFile>,
     val launchers: List<ProductFile>,
     val installed: Map<String, InstalledAppPreview>,
+    val archiveVersionCodesIndexed: Boolean = false,
 )
 
 /** A disposable copy of the last completed scan. Android and the file scan remain authoritative. */
--- a/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/InstallerJournal.kt
@@ -29,6 +29,7 @@
     val version: String? = null,
     val minSdk: Int? = null,
     val archiveDetails: ArchiveDetails? = null,
+    val versionCode: Long? = null,
 )
 
 @Serializable
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -167,6 +167,7 @@
     private var newDeviceFileIds = emptySet<String>()
     private var deviceFiles = emptyMap<String, ProductFile>()
     private var initialAppsScanComplete = false
+    private var archiveVersionCodesIndexed = false
     private var installedPackages: Map<String, InstalledAppPreview>? = null
     private var launcherApps = emptyList<ProductFile>()
     private var sessionObserver: Job? = null
@@ -755,6 +756,7 @@
                     version = inspected.versionName ?: inspected.versionCode.toString(),
                     minSdk = inspected.minSdk,
                     archiveDetails = archiveDetails,
+                    versionCode = inspected.versionCode,
                 )
                 val old = snapshot.files
                 snapshot = journal.edit { state ->
@@ -1362,8 +1364,8 @@
     private fun requestFileAction(id: String, install: Boolean) {
         val files = mutablePage.value as? ProductPage.Files ?: return
         val file = files.files.firstOrNull { it.id == id && it.available } ?: return
-        if (install && !file.installed) openFile(id, FileRequest.Install)
-        if (!install && file.installed && !file.systemApp) {
+        if (install && !file.isInstalledVersion) openFile(id, FileRequest.Install)
+        if (!install && file.isInstalledVersion && !file.systemApp) {
             if (file.installedOnly) performInstalledAppAction(file.packageName) { ProductEffect.UninstallApp(it) }
             else uninstallFile(file)
         }
@@ -1686,6 +1688,7 @@
         deviceFiles = cached.archives.associateBy(ProductFile::id)
         launcherApps = cached.launchers
         installedPackages = cached.installed
+        archiveVersionCodesIndexed = cached.archiveVersionCodesIndexed
         initialAppsScanComplete = true
         refreshAppsAfterScan()
     }
@@ -1696,6 +1699,7 @@
             if (initialAppsScanComplete || deviceFiles.isNotEmpty()) viewModelScope.launch { appsIndex.clear() }
             deviceFiles = emptyMap()
             initialAppsScanComplete = false
+            archiveVersionCodesIndexed = false
             newDeviceFileIds = emptySet()
         }
         // A granted file permission allows preloading while Unknown sources is still pending.
@@ -1713,6 +1717,7 @@
             val publishPartialResults = hasDeviceAccess && !initialAppsScanComplete && deviceFiles.isEmpty()
             val previousLauncherApps = launcherApps.associateBy(ProductFile::packageName)
             val previousFiles = deviceFiles
+            val reuseArchiveMetadata = archiveVersionCodesIndexed
             val showSystemApps = snapshot.showSystemApps
             deviceScan = viewModelScope.launch {
                 val (files, installed) = withContext(Dispatchers.IO) {
@@ -1748,7 +1753,8 @@
                             val id = uri.toString()
                             val bytes = file.length()
                             val cached = previousFiles[id]?.takeIf {
-                                it.archiveDetails != null && it.sizeBytes == bytes && it.modifiedAtMillis == modifiedAt
+                                reuseArchiveMetadata && it.archiveDetails != null &&
+                                    it.sizeBytes == bytes && it.modifiedAtMillis == modifiedAt
                             }
                             val row = if (cached != null) cached.copy(addedAtMillis = addedAt) else {
                                 val preview = readDevicePackagePreview(file, app.cacheDir, scope::ensureActive)
@@ -1761,6 +1767,7 @@
                                     modifiedAt ?: 0L, sourceLabel = safeDisplayFileName(file.parentFile?.name),
                                     discovered = true, addedAtMillis = addedAt, modifiedAtMillis = modifiedAt,
                                     packageName = preview?.packageName, version = preview?.version, minSdk = preview?.minSdk,
+                                    versionCode = preview?.versionCode,
                                     archiveDetails = ArchiveDetails(safeDisplayFileName(file.parent), folder?.toString(),
                                         preview?.signerFingerprints.orEmpty()),
                                 )
@@ -1783,13 +1790,14 @@
                     discovered to installed
                 }
                 if (hasDeviceAccess && DevicePackageFiles.hasAccess(app)) {
-                    appsIndex.save(DeviceAppsSnapshot(files.values.toList(), launcherApps, installed))
+                    appsIndex.save(DeviceAppsSnapshot(files.values.toList(), launcherApps, installed, archiveVersionCodesIndexed = true))
                 }
                 // Leave time to see the spinner move when a manual scan finishes quickly.
                 manualDeviceRefresh?.let { delay(600.milliseconds - it.startedAt.elapsedNow()) }
                 val stillHasDeviceAccess = DevicePackageFiles.hasAccess(app)
                 deviceFiles = if (stillHasDeviceAccess) files else emptyMap()
                 initialAppsScanComplete = stillHasDeviceAccess || !DevicePackageFiles.enabled
+                archiveVersionCodesIndexed = stillHasDeviceAccess
                 val completedRefresh = manualDeviceRefresh
                 if (completedRefresh != null && initialAppsScanComplete) {
                     newDeviceFileIds = deviceFiles.keys - completedRefresh.knownFiles
@@ -1816,7 +1824,7 @@
         val format = packageFileFormat(file.filename) ?: file.format
         ProductFile(file.id, file.filename, format, file.bytes, file.selectedAt, available, file.sourceLabel,
             addedAtMillis = file.addedAtMillis, modifiedAtMillis = file.modifiedAtMillis, packageName = savedPackageName(file),
-            version = file.version, minSdk = file.minSdk, archiveDetails = file.archiveDetails)
+            version = file.version, minSdk = file.minSdk, archiveDetails = file.archiveDetails, versionCode = file.versionCode)
     }
 
     private fun savedPackageName(file: SelectedFile): String? = file.packageName
@@ -1914,6 +1922,7 @@
         firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
         permissions = readInstalledPermissions(info, permissionLabels),
         baseApkPath = info.applicationInfo?.sourceDir,
+        versionCode = PackageInfoCompat.getLongVersionCode(info),
     )
 
     private fun readInstalledPermissions(
@@ -1986,6 +1995,7 @@
         val savedUris = snapshot.files.associate { it.id to it.uri }
         val listed = files.map { file ->
             deviceFiles[savedUris[file.id]]?.let { deviceFile ->
+                if (!file.available) return@let deviceFile
                 val sameSnapshot = file.packageName == deviceFile.packageName && file.sizeBytes == deviceFile.sizeBytes &&
                     file.modifiedAtMillis == deviceFile.modifiedAtMillis
                 file.copy(format = deviceFile.format, sizeBytes = deviceFile.sizeBytes, listedOnDevice = true,
@@ -1993,28 +2003,37 @@
                     modifiedAtMillis = deviceFile.modifiedAtMillis,
                     packageName = deviceFile.packageName ?: file.packageName,
                     version = deviceFile.version ?: file.version.takeIf { sameSnapshot },
+                    versionCode = deviceFile.versionCode ?: file.versionCode.takeIf { sameSnapshot },
                     minSdk = deviceFile.minSdk ?: file.minSdk.takeIf { sameSnapshot },
                     archiveDetails = file.archiveDetails.takeIf { sameSnapshot } ?: deviceFile.archiveDetails)
             } ?: file
         }
         val knownSources = savedUris.values.toHashSet()
         val matching = listed + deviceFiles.values.filterNot { it.id in knownSources }
-        val represented = matching.filter(ProductFile::available).mapNotNullTo(mutableSetOf(), ProductFile::packageName)
+        val installedApkVersions = mutableSetOf<Pair<String, Long>>()
+        val visibleArchives = matching.mapNotNull { file ->
+            val packageName = file.packageName
+            val installed = installedByName?.get(packageName)
+            if (installed != null && (hideInstalled || !file.available)) return@mapNotNull null
+            // Keep one readable APK per version. Bundles can contain different splits or extra data.
+            if (installed != null && file.format == "APK" && packageName != null && file.versionCode != null &&
+                !installedApkVersions.add(packageName to file.versionCode)
+            ) return@mapNotNull null
+            file.copy(
+                installed = installed != null, installedIcon = installed?.icon, installedAppLabel = installed?.label,
+                installedVersionCode = installed?.details?.versionCode,
+                newSinceRefresh = (savedUris[file.id] ?: file.id) in newDeviceFileIds,
+                systemApp = installed?.systemApp == true,
+                installSource = packageName?.takeIf { installed != null }?.let(::indexedInstallSource),
+            )
+        }
+        val represented = visibleArchives.filter { it.available && it.isInstalledVersion }
+            .mapNotNullTo(mutableSetOf(), ProductFile::packageName)
         val unbackedApps = launcherApps.filter {
             it.packageName !in represented && (snapshot.showSystemApps || !it.systemApp)
         }.map { file ->
             val source = installedByName?.get(file.packageName)?.installSource
             if (source != null && source != file.installSource) file.copy(installSource = source) else file
-        }
-        val visibleArchives = matching.mapNotNull { file ->
-            val installed = installedByName?.get(file.packageName)
-            if (hideInstalled && installed != null) return@mapNotNull null
-            file.copy(
-                installed = installed != null, installedIcon = installed?.icon, installedAppLabel = installed?.label,
-                newSinceRefresh = (savedUris[file.id] ?: file.id) in newDeviceFileIds,
-                systemApp = installed?.systemApp == true,
-                installSource = file.packageName?.takeIf { installed != null }?.let(::indexedInstallSource),
-            )
         }
         val visible = if (hideInstalled) visibleArchives else visibleArchives + unbackedApps
         val loading = deviceScan?.isActive == true && (!initialAppsScanComplete || manualDeviceRefresh != null)
--- a/app/src/main/res/values-ar/library_strings.xml
+++ b/app/src/main/res/values-ar/library_strings.xml
@@ -16,6 +16,7 @@
     <string name="library_find_file">تحديد موقع الملف</string>
     <string name="library_new_file">جديد</string>
     <string name="library_system_app">تطبيق نظام</string>
+    <string name="library_older_version">إصدار أقدم</string>
     <string name="library_dismiss">إغلاق الرسالة</string>
     <string name="library_file_date_unknown">التاريخ غير متاح</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
--- a/app/src/main/res/values/library_strings.xml
+++ b/app/src/main/res/values/library_strings.xml
@@ -16,6 +16,7 @@
     <string name="library_find_file">Find file</string>
     <string name="library_new_file">New</string>
     <string name="library_system_app">System app</string>
+    <string name="library_older_version">Older version</string>
     <string name="library_dismiss">Dismiss message</string>
     <string name="library_file_date_unknown">Date unavailable</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
--- a/core/src/main/java/app/pwhs/core/install/ApkMetadata.kt
+++ b/core/src/main/java/app/pwhs/core/install/ApkMetadata.kt
@@ -19,31 +19,33 @@
         val packageName = parser.attribute("package", "")
             ?.takeIf { it.length <= 255 && ANDROID_PACKAGE_NAME.matches(it) } ?: return null
         val versionName = parser.attribute("versionName")
+        val versionCode = parser.attribute("versionCode")?.toLongOrNull()?.let { code ->
+            val major = parser.attribute("versionCodeMajor")?.toLongOrNull() ?: 0L
+            (major shl 32) or (code and 0xffffffffL)
+        }
         val version = if (versionName == null) {
-            parser.attribute("versionCode")?.toLongOrNull()?.let { code ->
-                val major = parser.attribute("versionCodeMajor")?.toLongOrNull() ?: 0L
-                ((major shl 32) or (code and 0xffffffffL)).toString()
-            }
+            versionCode?.toString()
         } else {
             safeDisplayFileName(versionName.take(160)).takeUnless { it?.startsWith('@') == true }
         }
+        val preview = DevicePackagePreview(packageName, version, minSdk = null, versionCode = versionCode)
         repeat(MAX_PREVIEW_MANIFEST_EVENTS) {
             checkActive()
             when (parser.next()) {
-                AndroidBinXmlParser.EVENT_END_DOCUMENT -> return DevicePackagePreview(packageName, version, null)
+                AndroidBinXmlParser.EVENT_END_DOCUMENT -> return preview
                 AndroidBinXmlParser.EVENT_END_ELEMENT -> if (parser.depth == 1) {
-                    return DevicePackagePreview(packageName, version, 1)
+                    return preview.copy(minSdk = 1)
                 }
                 AndroidBinXmlParser.EVENT_START_ELEMENT -> if (parser.depth == 2 && parser.name == "uses-sdk" &&
                     parser.namespace.isEmpty()
                 ) {
                     val minimum = parser.attribute("minSdkVersion")
                     val minSdk = if (minimum == null) 1 else minimum.toIntOrNull()
-                    return DevicePackagePreview(packageName, version, minSdk)
+                    return preview.copy(minSdk = minSdk)
                 }
             }
         }
-        return DevicePackagePreview(packageName, version, null)
+        return preview
     }
     return null
 }
--- a/core/src/main/java/app/pwhs/core/install/DevicePackageIdentity.kt
+++ b/core/src/main/java/app/pwhs/core/install/DevicePackageIdentity.kt
@@ -25,6 +25,7 @@
     val version: String?,
     val minSdk: Int?,
     val signerFingerprints: List<String> = emptyList(),
+    val versionCode: Long? = null,
 )
 
 /** Bounded display hints. Installation and removal re-inspect the selected file. */
```

### Patch 45

Use the primary text color for Install and the error text color for Uninstall.

<!-- patch-file: 45.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -929,6 +929,7 @@
 
 @Composable
 private fun FileInstallButton(file: ProductFile, actionLabelWidth: Dp, onAction: (ProductAction) -> Unit) {
+    val colors = MaterialTheme.colorScheme
     val label = when {
         !file.available -> R.string.library_find_file
         file.isInstalledVersion -> R.string.library_uninstall
@@ -943,6 +944,9 @@
             })
         },
         modifier = Modifier.productFocusRing(),
+        colors = ButtonDefaults.textButtonColors(
+            contentColor = if (label == R.string.library_uninstall) colors.error else colors.primary,
+        ),
     ) {
         Text(stringResource(label), Modifier.widthIn(min = actionLabelWidth), textAlign = TextAlign.Center)
     }
```

### Patch 46

Shorten the system app badge to System in English and update its Arabic string.

<!-- patch-file: 46.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -368,7 +368,7 @@
             assertTrue(runBlocking { InstallerJournal(application).read().showSystemApps })
             showApps()
             compose.waitUntil(timeoutMillis = 15_000) { systemRow() != null }
-            val row = hasText(checkNotNull(systemRow()).appsDisplayName) and hasText("System app")
+            val row = hasText(checkNotNull(systemRow()).appsDisplayName) and hasText("System")
             compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(row)
             compose.onNode(row).assertIsDisplayed().performClick()
             compose.onNodeWithText("App details").assertIsDisplayed()
@@ -417,7 +417,7 @@
             display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready), Modifier.width(320.dp))
             val title = compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
                 .fetchSemanticsNode().boundsInRoot
-            val badge = compose.onNodeWithText("System app", useUnmergedTree = true).assertIsDisplayed()
+            val badge = compose.onNodeWithText("System", useUnmergedTree = true).assertIsDisplayed()
                 .fetchSemanticsNode().boundsInRoot
             assertTrue(badge.left > title.right)
             assertEquals(title.center.y, badge.center.y, 1f)
--- a/app/src/main/res/values-ar/library_strings.xml
+++ b/app/src/main/res/values-ar/library_strings.xml
@@ -15,7 +15,7 @@
     <string name="library_review_again">مراجعة الملف مجددًا</string>
     <string name="library_find_file">تحديد موقع الملف</string>
     <string name="library_new_file">جديد</string>
-    <string name="library_system_app">تطبيق نظام</string>
+    <string name="library_system_app">النظام</string>
     <string name="library_older_version">إصدار أقدم</string>
     <string name="library_dismiss">إغلاق الرسالة</string>
     <string name="library_file_date_unknown">التاريخ غير متاح</string>
--- a/app/src/main/res/values/library_strings.xml
+++ b/app/src/main/res/values/library_strings.xml
@@ -15,7 +15,7 @@
     <string name="library_review_again">Review again</string>
     <string name="library_find_file">Find file</string>
     <string name="library_new_file">New</string>
-    <string name="library_system_app">System app</string>
+    <string name="library_system_app">System</string>
     <string name="library_older_version">Older version</string>
     <string name="library_dismiss">Dismiss message</string>
     <string name="library_file_date_unknown">Date unavailable</string>
```

### Patch 47

Offer permanent deletion of a chosen local package file from the Apps page.

<!-- patch-file: 47.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -124,22 +124,28 @@
     }
 
     @Test
-    fun pressingAnAppForLongerDoesNothingAndATapStillOpensDetails() {
+    fun longPressOffersDeletionOnlyForPackageFiles() {
         val files = listOf(
             ProductFile(app.id, app.name, app.format, app.sizeBytes, 1L),
             ProductFile(bundle.id, bundle.name, bundle.format, bundle.sizeBytes, 2L,
                 installed = true, installedAppLabel = "Pocket Notes"),
         )
-        display(ProductPage.Files(files, deviceAccess = DeviceAccess.Ready))
+        val installedOnly = ProductFile("installed", "Calendar", "", null, 3L, installed = true, installedOnly = true)
+        display(ProductPage.Files(files + installedOnly, deviceAccess = DeviceAccess.Ready))
 
         for (file in files) {
             val row = compose.onNodeWithText(file.installedAppLabel ?: file.name).assertIsDisplayed()
             row.performTouchInput { longClick() }
-            compose.onNodeWithText("Source file").assertDoesNotExist()
-            row.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
+            compose.onNodeWithText("Delete file").assertIsDisplayed().performClick()
+            compose.onNodeWithText("Permanently delete “${file.name}” from storage?").assertIsDisplayed()
+            compose.onNodeWithText("Cancel").performClick()
             compose.runOnIdle { assertTrue(actions.isEmpty()) }
         }
 
+        val installedRow = compose.onNodeWithText(installedOnly.name).assertIsDisplayed()
+        installedRow.performTouchInput { longClick() }
+        compose.onNodeWithText("Delete file").assertDoesNotExist()
+        installedRow.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
         compose.onNodeWithText(app.name).performTouchInput { click() }
         compose.runOnIdle { assertEquals(listOf(ProductAction.OpenFile(app.id)), actions) }
     }
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/state/ProductStartupTest.kt
@@ -54,6 +54,59 @@
 import org.junit.Test
 
 class ProductStartupTest {
+    @Suppress("DEPRECATION")
+    @Test
+    fun deletingAnArchiveChecksItHasNotChangedAndRemovesOnlyThatFile() {
+        val instrumentation = InstrumentationRegistry.getInstrumentation()
+        val application = ApplicationProvider.getApplicationContext<Application>()
+        assumeTrue("Deleting indexed files requires shared storage access", DevicePackageFiles.hasAccess(application))
+        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
+        val folder = File(downloads, "PureAppsDelete-${UUID.randomUUID()}").apply { check(mkdirs()) }
+        val target = File(folder, "${folder.name}.apk").apply { writeText("Original package") }
+        val other = File(folder, "${folder.name}.xapk").apply { writeText("Separate package") }
+        val targetId = DevicePackageFiles.uri(application, target.canonicalFile).toString()
+        val saved = SelectedFile(
+            UUID.randomUUID().toString(), checkNotNull(DevicePackageFiles.fileDocumentUri(application, target.canonicalFile)).toString(),
+            target.name, "APK", target.length(), 1L, needsReselection = true, sourceLabel = folder.name,
+        )
+        val journal = InstallerJournal(application)
+        val indexFile = File.createTempFile("apps-delete-", ".json", application.cacheDir)
+        lateinit var model: ProductViewModel
+        runBlocking { journal.edit { it.copy(files = listOf(saved) + it.files) } }
+        instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle(), DeviceAppsIndex(indexFile)) }
+        try {
+            instrumentation.runOnMainSync { model.action(ProductAction.ShowFiles) }
+            fun awaitApps(predicate: (ProductPage.Files) -> Boolean) = runBlocking {
+                withTimeout(15_000) { model.page.first { it is ProductPage.Files && predicate(it) } as ProductPage.Files }
+            }
+            val row = awaitApps { !it.loading && it.files.any { file -> file.id == targetId } }
+                .files.single { it.id == targetId }
+            target.writeText("A replacement package of a different size")
+            instrumentation.runOnMainSync { model.action(ProductAction.DeleteFile(row.id, row.sizeBytes, row.modifiedAtMillis)) }
+            awaitApps { it.feedback?.startsWith("Couldn’t delete the file") == true }
+            assertTrue(target.isFile)
+
+            instrumentation.runOnMainSync { model.action(ProductAction.RefreshDeviceFiles) }
+            val refreshed = awaitApps { !it.loading && it.files.any { file -> file.id == row.id && file.sizeBytes == target.length() } }
+                .files.single { it.id == row.id }
+            instrumentation.runOnMainSync {
+                model.action(ProductAction.DeleteFile(refreshed.id, refreshed.sizeBytes, refreshed.modifiedAtMillis))
+            }
+            val finished = awaitApps { it.feedback?.startsWith("Deleted") == true }
+            assertFalse("Deletion must remove the file itself", target.exists())
+            assertTrue("Deletion must preserve the sibling package", other.isFile)
+            assertFalse(finished.files.any { it.id in setOf(row.id, saved.id) })
+            assertFalse(runBlocking { InstallerJournal(application).read().files.any { it.id == saved.id } })
+        } finally {
+            runBlocking {
+                model.viewModelScope.coroutineContext.job.cancelAndJoin()
+                InstallerJournal(application).edit { it.copy(files = it.files.filterNot { file -> file.id == saved.id }) }
+            }
+            folder.deleteRecursively()
+            indexFile.delete()
+        }
+    }
+
     @Test
     fun startupWaitsForTheSavedAppearance() {
         val instrumentation = InstrumentationRegistry.getInstrumentation()
--- a/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
@@ -89,6 +89,11 @@
 
     private val browseFileLocation = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
 
+    private val chooseFileForDeletion = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
+        val picked = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
+        model.deleteFileDocument(picked?.data, picked?.flags ?: 0)
+    }
+
     private val installSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
         model.onForeground()
     }
@@ -253,6 +258,16 @@
                         addCategory(Intent.CATEGORY_OPENABLE)
                         type = "*/*"
                         putExtra(DocumentsContract.EXTRA_INITIAL_URI, effect.initialUri)
+                    })
+                }
+                is ProductEffect.GrantFileDeletion -> {
+                    showMessage(R.string.library_delete_file_pick_same)
+                    chooseFileForDeletion.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
+                        addCategory(Intent.CATEGORY_OPENABLE)
+                        type = "*/*"
+                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
+                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
+                        if (Build.VERSION.SDK_INT >= 26) putExtra(DocumentsContract.EXTRA_INITIAL_URI, effect.document)
                     })
                 }
                 ProductEffect.InstallSettings -> if (Build.VERSION.SDK_INT >= 26) {
@@ -290,7 +305,7 @@
             launchedExternalUi = when (effect) {
                 ProductEffect.ChooseFolder, ProductEffect.ChooseDocument, ProductEffect.RequestDeviceAccess, ProductEffect.InstallSettings,
                 ProductEffect.SecuritySettings, ProductEffect.ShareApp, is ProductEffect.BrowseFileLocation, is ProductEffect.Share,
-                is ProductEffect.Export, is ProductEffect.SharePlayStoreLink -> true
+                is ProductEffect.Export, is ProductEffect.SharePlayStoreLink, is ProductEffect.GrantFileDeletion -> true
                 else -> false
             }
         } catch (_: ActivityNotFoundException) {
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -326,6 +326,7 @@
         transitionSpec = { tween(appsToolPanelDurationMillis) }, label = "Apps list top inset",
     ) { panel -> if (panel == AppsToolPanel.Closed) listInset else 0.dp }
     var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
+    var deletionTarget by remember { mutableStateOf<ProductFile?>(null) }
     val locale = LocalConfiguration.current.locales[0]
     val context = LocalContext.current
     val timeZone = TimeZone.getDefault()
@@ -436,6 +437,7 @@
                                 actionLabelWidth = actionLayout.labelWidth,
                                 dividerEndInset = actionLayout.dividerEndInset,
                                 formattedMetadata = metadata.text(file),
+                                onDelete = if (file.available && !file.installedOnly) ({ deletionTarget = file }) else null,
                             )
                         }
                     }
@@ -493,6 +495,27 @@
             AppsRefreshIndicator(Modifier.align(Alignment.Center))
         }
     }
+    deletionTarget?.let { file ->
+        val name = BidiFormatter.getInstance(locale).unicodeWrap(file.name)
+        val dismiss = { deletionTarget = null }
+        AlertDialog(
+            onDismissRequest = dismiss,
+            title = { Text(stringResource(R.string.library_delete_file_title)) },
+            text = { Text(stringResource(R.string.library_delete_file_detail, name)) },
+            dismissButton = {
+                TextButton(onClick = dismiss) { Text(stringResource(R.string.product_cancel)) }
+            },
+            confirmButton = {
+                TextButton(
+                    onClick = {
+                        dismiss()
+                        onAction(ProductAction.DeleteFile(file.id, file.sizeBytes, file.modifiedAtMillis))
+                    },
+                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
+                ) { Text(stringResource(R.string.library_delete_file_confirm)) }
+            },
+        )
+    }
 }
 
 @Composable
@@ -714,6 +737,7 @@
     actionLabelWidth: Dp? = null,
     dividerEndInset: Dp? = null,
     formattedMetadata: String? = null,
+    onDelete: (() -> Unit)? = null,
 ) {
     val inFilesPage = actionLabelWidth != null
     val colors = MaterialTheme.colorScheme
@@ -722,32 +746,47 @@
         file.available -> R.string.product_review_file
         else -> R.string.library_find_file
     })
-    PackageRow(
-        name = file.name, format = file.format, size = file.sizeBytes, available = file.available,
-        title = if (inFilesPage) file.appsDisplayName else file.name,
-        date = if (!inFilesPage && showDate && !file.discovered) localizedFileDate(file.selectedAtMillis, DateFormat.SHORT) else null,
-        source = file.sourceLabel.takeUnless { inFilesPage },
-        includeFormat = !inFilesPage,
-        metadataColor = if (inFilesPage) colors.packageMetadataColor else colors.onSurfaceVariant,
-        newSinceRefresh = inFilesPage && file.newSinceRefresh,
-        systemApp = inFilesPage && file.systemApp,
-        olderVersion = inFilesPage && file.isOlderVersion,
-        installedIcon = file.installedIcon,
-        singleLineFilename = inFilesPage && !file.installed,
-        appLabel = inFilesPage && file.installed,
-        formattedMetadata = formattedMetadata,
-        selected = if (onClick == null) null else selected,
-        openLabel = actionLabel, onOpen = onClick ?: { onAction(ProductAction.OpenFile(file.id)) },
-        showFilenamePreview = !inFilesPage && !file.installedOnly,
-        trailingGap = if (inFilesPage) 8.dp else 0.dp,
-        dividerEndInset = dividerEndInset,
-        trailingContent = when {
-            actionLabelWidth != null && file.systemApp && file.available -> null
-            actionLabelWidth != null -> {{ FileInstallButton(file, actionLabelWidth, onAction) }}
-            onClick == null && !file.discovered -> {{ showName -> FileMenu(file, onAction, showName) }}
-            else -> null
-        },
-    )
+    var menuOpen by remember { mutableStateOf(false) }
+    Box {
+        PackageRow(
+            name = file.name, format = file.format, size = file.sizeBytes, available = file.available,
+            title = if (inFilesPage) file.appsDisplayName else file.name,
+            date = if (!inFilesPage && showDate && !file.discovered) localizedFileDate(file.selectedAtMillis, DateFormat.SHORT) else null,
+            source = file.sourceLabel.takeUnless { inFilesPage },
+            includeFormat = !inFilesPage,
+            metadataColor = if (inFilesPage) colors.packageMetadataColor else colors.onSurfaceVariant,
+            newSinceRefresh = inFilesPage && file.newSinceRefresh,
+            systemApp = inFilesPage && file.systemApp,
+            olderVersion = inFilesPage && file.isOlderVersion,
+            installedIcon = file.installedIcon,
+            singleLineFilename = inFilesPage && !file.installed,
+            appLabel = inFilesPage && file.installed,
+            formattedMetadata = formattedMetadata,
+            selected = if (onClick == null) null else selected,
+            openLabel = actionLabel, onOpen = onClick ?: { onAction(ProductAction.OpenFile(file.id)) },
+            showFilenamePreview = !inFilesPage && !file.installedOnly,
+            onLongPress = if (onDelete != null) ({ menuOpen = true }) else null,
+            trailingGap = if (inFilesPage) 8.dp else 0.dp,
+            dividerEndInset = dividerEndInset,
+            trailingContent = when {
+                actionLabelWidth != null && file.systemApp && file.available -> null
+                actionLabelWidth != null -> {{ FileInstallButton(file, actionLabelWidth, onAction) }}
+                onClick == null && !file.discovered -> {{ showName -> FileMenu(file, onAction, showName) }}
+                else -> null
+            },
+        )
+        if (onDelete != null && menuOpen) {
+            DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
+                DropdownMenuItem(
+                    text = { Text(stringResource(R.string.library_delete_file), color = colors.error) },
+                    onClick = {
+                        menuOpen = false
+                        onDelete()
+                    },
+                )
+            }
+        }
+    }
 }
 
 /** Keep the prefix and distinguishing suffix readable. Accessibility services receive the complete filename. */
@@ -787,6 +826,7 @@
     systemApp: Boolean = false,
     olderVersion: Boolean = false,
     showFilenamePreview: Boolean = true,
+    onLongPress: (() -> Unit)? = null,
     trailingGap: Dp = 0.dp,
     dividerEndInset: Dp? = null,
     title: String = name,
@@ -798,13 +838,16 @@
     val showName = if (showFilenamePreview) rememberSaveable(name) { mutableStateOf(false) } else null
     val showFileName = { showName?.value = true }
     val role = if (selected == null) Role.Button else Role.RadioButton
-    val rowAction = if (showFilenamePreview) {
-        Modifier.combinedClickable(
+    val rowAction = when {
+        onLongPress != null -> Modifier.combinedClickable(
+            role = role, onClickLabel = openLabel, onClick = onOpen,
+            onLongClickLabel = stringResource(R.string.library_delete_file), onLongClick = onLongPress,
+        )
+        showFilenamePreview -> Modifier.combinedClickable(
             role = role, onClickLabel = openLabel, onClick = onOpen,
             onLongClickLabel = stringResource(R.string.library_show_filename), onLongClick = showFileName,
         )
-    } else {
-        Modifier.ignoreLongPress().clickable(role = role, onClickLabel = openLabel, onClick = onOpen)
+        else -> Modifier.ignoreLongPress().clickable(role = role, onClickLabel = openLabel, onClick = onOpen)
     }
     val metadata = formattedMetadata ?: fileMetadata(format, size, source ?: date, includeFormat)
     Row(
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -104,6 +104,7 @@
     data object ViewOnPlayStore : ProductAction
     data class ExportFile(val id: String) : ProductAction
     data class RemoveFile(val id: String) : ProductAction
+    data class DeleteFile(val id: String, val sizeBytes: Long?, val modifiedAtMillis: Long?) : ProductAction
     data class Retry(val historyId: String? = null) : ProductAction
     data object Install : ProductAction
     data object InstallWithoutData : ProductAction
--- a/app/src/main/java/app/pwhs/universalinstaller/state/DevicePackageFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/DevicePackageFiles.kt
@@ -116,11 +116,31 @@
 
     fun folderDocumentUri(context: Context, file: File, roots: List<File>): Uri? {
         val parent = file.parentFile ?: return null
+        return storageDocumentUri(context, file, parent, roots)
+    }
+
+    fun fileDocumentUri(context: Context, file: File): Uri? = storageDocumentUri(context, file, file, roots(context))
+
+    fun resolveDocument(context: Context, document: Uri): File? {
+        if (document.authority != EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY || !hasAccess(context) ||
+            !DocumentsContract.isDocumentUri(context, document)
+        ) return null
+        val id = DocumentsContract.getDocumentId(document)
+        val volume = id.substringBefore(':')
+        val path = id.substringAfter(':', "").takeIf(String::isNotEmpty) ?: return null
+        val storage = context.getSystemService(StorageManager::class.java)
+        val root = roots(context).firstOrNull { directory ->
+            storage.getStorageVolume(directory)?.let { if (it.isPrimary) "primary" else it.uuid } == volume
+        } ?: return null
+        return resolve(context, uri(context, File(root, path)))
+    }
+
+    private fun storageDocumentUri(context: Context, file: File, target: File, roots: List<File>): Uri? {
         val storage = context.getSystemService(StorageManager::class.java)
         val volume = storage.getStorageVolume(file) ?: return null
         val volumeId = if (volume.isPrimary) "primary" else volume.uuid ?: return null
         val root = roots.filter { allowedRelativePath(it, file) }.maxByOrNull { it.path.length } ?: return null
-        val relativePath = parent.relativeTo(root).invariantSeparatorsPath
+        val relativePath = target.relativeTo(root).invariantSeparatorsPath
         return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY, "$volumeId:$relativePath")
     }
 
--- /dev/null
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/PackageFileDeletion.kt
@@ -0,0 +1,77 @@
+package app.pwhs.universalinstaller.state
+
+import android.content.Context
+import android.content.Intent
+import android.content.pm.PackageManager
+import android.net.Uri
+import android.os.Process
+import android.provider.DocumentsContract
+import android.provider.DocumentsContract.Document
+import app.pwhs.core.install.safeDisplayFileName
+import app.pwhs.universalinstaller.presentation.product.ProductFile
+import java.io.IOException
+
+internal sealed interface PackageFileDeletion {
+    data class Deleted(val sources: Set<Uri>) : PackageFileDeletion
+    data class NeedsGrant(val document: Uri) : PackageFileDeletion
+    data object Failed : PackageFileDeletion
+}
+
+internal fun deletePackageFile(
+    context: Context, source: Uri, row: ProductFile, grantedDocument: Uri?,
+): PackageFileDeletion = try {
+    deleteFromStorage(context, source, row, grantedDocument)
+} catch (_: IOException) {
+    PackageFileDeletion.Failed
+} catch (_: IllegalArgumentException) {
+    PackageFileDeletion.Failed
+} catch (_: SecurityException) {
+    PackageFileDeletion.Failed
+} catch (_: UnsupportedOperationException) {
+    PackageFileDeletion.Failed
+}
+
+private fun deleteFromStorage(
+    context: Context, source: Uri, row: ProductFile, grantedDocument: Uri?,
+): PackageFileDeletion {
+    val local = DevicePackageFiles.resolve(context, source) ?: DevicePackageFiles.resolveDocument(context, source)
+    val localDocument = local?.let { DevicePackageFiles.fileDocumentUri(context, it) }
+    val deleted = PackageFileDeletion.Deleted(
+        setOfNotNull(source, local?.let { DevicePackageFiles.uri(context, it) }, localDocument, grantedDocument),
+    )
+    if (local != null) {
+        if (!row.matchesFile(local.name, local.length(), local.lastModified())) return PackageFileDeletion.Failed
+        if (grantedDocument == null) {
+            if (local.isFile && local.delete()) return deleted
+            if (localDocument != null) return PackageFileDeletion.NeedsGrant(localDocument)
+        }
+    }
+
+    val document = grantedDocument ?: source
+    if (!DocumentsContract.isDocumentUri(context, document)) return PackageFileDeletion.Failed
+    val resolver = context.contentResolver
+    val columns = arrayOf(
+        Document.COLUMN_FLAGS, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE,
+        Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE,
+    )
+    val canDelete = resolver.query(document, columns, null, null, null)?.use { cursor ->
+        cursor.moveToFirst() && cursor.getInt(0) and Document.FLAG_SUPPORTS_DELETE != 0 &&
+            !cursor.isNull(4) && cursor.getString(4) != Document.MIME_TYPE_DIR &&
+            row.matchesFile(
+                cursor.getString(1),
+                cursor.getLong(2).takeUnless { cursor.isNull(2) },
+                cursor.getLong(3).takeIf { it > 0L },
+            )
+    } == true
+    if (!canDelete) return PackageFileDeletion.Failed
+    val canWrite = context.checkUriPermission(
+        document, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
+    ) == PackageManager.PERMISSION_GRANTED
+    if (!canWrite) return PackageFileDeletion.NeedsGrant(document)
+    return if (DocumentsContract.deleteDocument(resolver, document)) deleted else PackageFileDeletion.Failed
+}
+
+private fun ProductFile.matchesFile(filename: String?, bytes: Long?, modified: Long?): Boolean =
+    safeDisplayFileName(filename) == name &&
+        (sizeBytes == null || bytes == null || sizeBytes == bytes) &&
+        (modifiedAtMillis == null || modified == null || modifiedAtMillis == modified)
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -106,6 +106,7 @@
     data class OpenApp(val packageName: String, val activityName: String?) : ProductEffect
     data class UninstallApp(val packageName: String) : ProductEffect
     data class BrowseFileLocation(val initialUri: Uri) : ProductEffect
+    data class GrantFileDeletion(val document: Uri) : ProductEffect
     data class CopyDiagnostic(val diagnostic: String) : ProductEffect
 }
 
@@ -117,6 +118,8 @@
     private enum class Destination { Home, Files, History, Settings, Feedback, Help, Licenses, Terms }
 
     private enum class FileRequest { Review, Install }
+
+    private data class PendingFileDeletion(val file: ProductFile, val source: Uri, val document: Uri)
 
     private val inspector = PackageInspector(app)
     private val gateway = SystemInstallGateway(app)
@@ -150,6 +153,7 @@
     val initialized = startupComplete.asStateFlow()
     private val ready get() = startupComplete.value
     private var busy = false
+    private var pendingFileDeletion: PendingFileDeletion? = null
     private var unknownSession = false
     private val temporaryReadGrants = mutableSetOf<String>()
     private var persistedReadGrants = emptySet<String>()
@@ -519,6 +523,7 @@
             }
             is ProductAction.ExportFile -> withFile(action.id) { emit(ProductEffect.Export(it)) }
             is ProductAction.RemoveFile -> removeFile(action.id)
+            is ProductAction.DeleteFile -> deleteFile(action)
             is ProductAction.Retry -> retry(action.historyId)
             ProductAction.Install, ProductAction.OpenReviewedApp, ProductAction.UninstallReviewedApp -> requestReviewedAction(action)
             ProductAction.InstallWithoutData -> startInstall(acceptIncompleteData = true)
@@ -1600,6 +1605,73 @@
                 setFeedback(R.string.state_removed, file.filename)
             },
         )
+    }
+
+    private fun deleteFile(request: ProductAction.DeleteFile) {
+        if (busy || snapshot.active != null || unknownSession) return
+        val page = mutablePage.value as? ProductPage.Files ?: return
+        val file = page.files.firstOrNull { it.id == request.id && it.available && !it.installedOnly }
+        if (file == null || file.sizeBytes != request.sizeBytes || file.modifiedAtMillis != request.modifiedAtMillis) {
+            setFeedback(R.string.library_delete_file_failed)
+            return
+        }
+        val source = deviceFiles[file.id]?.id ?: snapshot.files.firstOrNull { it.id == file.id }?.uri
+        if (source == null) {
+            setFeedback(R.string.library_delete_file_failed)
+            return
+        }
+        pendingFileDeletion = null
+        deleteFile(file, source.toUri())
+    }
+
+    fun deleteFileDocument(document: Uri?, flags: Int) {
+        val pending = pendingFileDeletion ?: return
+        pendingFileDeletion = null
+        if (document == null || busy || snapshot.active != null || unknownSession || mutablePage.value !is ProductPage.Files) return
+        if (documentKey(document.toString()) != documentKey(pending.document.toString())) {
+            setFeedback(R.string.library_delete_file_pick_same)
+        } else if (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == 0) {
+            setFeedback(R.string.library_delete_file_failed)
+        } else deleteFile(pending.file, pending.source, document)
+    }
+
+    private fun deleteFile(file: ProductFile, source: Uri, document: Uri? = null) {
+        busy = true
+        viewModelScope.launch {
+            try {
+                when (val result = withContext(Dispatchers.IO) { deletePackageFile(app, source, file, document) }) {
+                    is PackageFileDeletion.Deleted -> finishFileDeletion(file, result.sources)
+                    is PackageFileDeletion.NeedsGrant -> if (document == null) {
+                        pendingFileDeletion = PendingFileDeletion(file, source, result.document)
+                        emit(ProductEffect.GrantFileDeletion(result.document))
+                    } else setFeedback(R.string.library_delete_file_failed)
+                    PackageFileDeletion.Failed -> setFeedback(R.string.library_delete_file_failed)
+                }
+            } finally {
+                busy = false
+            }
+        }
+    }
+
+    private suspend fun finishFileDeletion(file: ProductFile, sources: Set<Uri>) {
+        cancelDeviceScan()
+        val removedUris = sources.mapTo(mutableSetOf(), Uri::toString)
+        val removedKeys = removedUris.mapTo(mutableSetOf(), ::documentKey)
+        val remembered = snapshot.files.filter { documentKey(it.uri) in removedKeys }
+        if (remembered.isNotEmpty()) {
+            val ids = remembered.mapTo(mutableSetOf(), SelectedFile::id)
+            snapshot = snapshot.copy(files = snapshot.files.filterNot { it.id in ids })
+            try {
+                snapshot = journal.edit { state -> state.copy(files = state.files.filterNot { it.id in ids }) }
+            } catch (_: IOException) {
+                // The archive is already gone. Keep the current list in sync even if the journal write fails.
+            }
+            remembered.forEach { releaseReadGrant(it.uri) }
+        }
+        deviceFiles = deviceFiles - removedUris
+        newDeviceFileIds = newDeviceFileIds - removedUris
+        scanDeviceFiles()
+        setFeedback(R.string.library_delete_file_done, file.name)
     }
 
     private fun back() {
--- a/app/src/main/res/values-ar/library_strings.xml
+++ b/app/src/main/res/values-ar/library_strings.xml
@@ -17,6 +17,13 @@
     <string name="library_new_file">جديد</string>
     <string name="library_system_app">النظام</string>
     <string name="library_older_version">إصدار أقدم</string>
+    <string name="library_delete_file">حذف الملف</string>
+    <string name="library_delete_file_title">هل تريد حذف الملف؟</string>
+    <string name="library_delete_file_detail">هل تريد حذف «%1$s» نهائيًا من مساحة التخزين؟</string>
+    <string name="library_delete_file_confirm">حذف</string>
+    <string name="library_delete_file_done">تم حذف %1$s.</string>
+    <string name="library_delete_file_failed">تعذّر حذف الملف. حدّث قائمة التطبيقات أو جرّب تطبيق الملفات على هاتفك.</string>
+    <string name="library_delete_file_pick_same">اختر الملف نفسه للسماح بحذفه.</string>
     <string name="library_dismiss">إغلاق الرسالة</string>
     <string name="library_file_date_unknown">التاريخ غير متاح</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
--- a/app/src/main/res/values/library_strings.xml
+++ b/app/src/main/res/values/library_strings.xml
@@ -17,6 +17,13 @@
     <string name="library_new_file">New</string>
     <string name="library_system_app">System</string>
     <string name="library_older_version">Older version</string>
+    <string name="library_delete_file">Delete file</string>
+    <string name="library_delete_file_title">Delete file?</string>
+    <string name="library_delete_file_detail">Permanently delete “%1$s” from storage?</string>
+    <string name="library_delete_file_confirm">Delete</string>
+    <string name="library_delete_file_done">Deleted %1$s.</string>
+    <string name="library_delete_file_failed">Couldn’t delete the file. Refresh Apps or try your phone’s Files app.</string>
+    <string name="library_delete_file_pick_same">Select the same file to allow deletion.</string>
     <string name="library_dismiss">Dismiss message</string>
     <string name="library_file_date_unknown">Date unavailable</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
```

### Patch 48

Open the Android email chooser addressed to installer@pureapps.com from Settings feedback.

<!-- patch-file: 48.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
@@ -16,14 +16,12 @@
 import androidx.compose.ui.test.assertCountEquals
 import androidx.compose.ui.test.assertHasClickAction
 import androidx.compose.ui.test.assertIsDisplayed
-import androidx.compose.ui.test.assertIsNotEnabled
 import androidx.compose.ui.test.assertIsNotSelected
 import androidx.compose.ui.test.assertIsSelected
 import androidx.compose.ui.test.captureToImage
 import androidx.compose.ui.test.click
 import androidx.compose.ui.test.hasAnyAncestor
 import androidx.compose.ui.test.hasClickAction
-import androidx.compose.ui.test.hasSetTextAction
 import androidx.compose.ui.test.hasText
 import androidx.compose.ui.test.isDialog
 import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
@@ -34,7 +32,6 @@
 import androidx.compose.ui.test.performClick
 import androidx.compose.ui.test.performScrollTo
 import androidx.compose.ui.test.performSemanticsAction
-import androidx.compose.ui.test.performTextInput
 import androidx.compose.ui.test.performTouchInput
 import androidx.compose.ui.text.TextLayoutResult
 import androidx.compose.ui.unit.Density
@@ -219,24 +216,34 @@
     }
 
     @Test
-    fun feedbackShowsSendAndContactWhileDeliveryIsPending() {
+    fun feedbackOpensEmailChooserWithInstallerAddress() {
         resetWelcome()
         text(R.string.product_apps).performClick()
         homeTab().performClick()
         compose.onNodeWithContentDescription("Settings").performClick()
-        compose.onNodeWithText("Feedback").performScrollTo().performClick()
-
-        val send = compose.onNodeWithText("Send")
-        send.performScrollTo().assertIsNotEnabled()
-        compose.onNodeWithText("Open email app").assertDoesNotExist()
-        compose.onNodeWithText("info@pureapps.com", substring = true).performScrollTo().assertIsDisplayed()
-        compose.onNodeWithText("Installation issue").performScrollTo().performClick()
-
-        val details = "Import stopped & showed an error.\nI retried once."
-        compose.onNode(hasText("Details") and hasSetTextAction()).performScrollTo().performTextInput(details)
-        send.performScrollTo().assertIsNotEnabled()
-        compose.onNodeWithContentDescription("Back").performClick()
-        text(R.string.product_settings_appearance).assertIsDisplayed()
+
+        val instrumentation = InstrumentationRegistry.getInstrumentation()
+        val intents = IntentMonitorRegistry.getInstance()
+        val chooser = AtomicReference<Intent>()
+        val callback = IntentCallback { intent ->
+            if (intent?.action == Intent.ACTION_CHOOSER) chooser.compareAndSet(null, Intent(intent))
+        }
+        val monitor = instrumentation.addMonitor(IntentFilter(Intent.ACTION_CHOOSER), null, true)
+        intents.addIntentCallback(callback)
+        try {
+            text(R.string.product_settings_feedback).performScrollTo().performClick()
+            compose.waitUntil { chooser.get() != null }
+            val email = checkNotNull(IntentCompat.getParcelableExtra(
+                checkNotNull(chooser.get()), Intent.EXTRA_INTENT, Intent::class.java,
+            ))
+            assertEquals(Intent.ACTION_SENDTO, email.action)
+            assertEquals("mailto", email.data?.scheme)
+            assertEquals("installer@pureapps.com", email.data?.schemeSpecificPart)
+            text(R.string.product_settings_appearance).performScrollTo().assertIsDisplayed()
+        } finally {
+            intents.removeIntentCallback(callback)
+            instrumentation.removeMonitor(monitor)
+        }
     }
 
     @Test
--- a/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/MainActivity.kt
@@ -279,6 +279,11 @@
                 ProductEffect.LeaveInstaller -> moveTaskToBack(true)
                 is ProductEffect.OpenPlayStore -> openPlayStore(effect.packageName)
                 ProductEffect.ShareApp -> shareApp()
+                ProductEffect.EmailFeedback -> {
+                    val recipient = Uri.fromParts("mailto", getString(R.string.product_feedback_email), null)
+                    val email = Intent(Intent.ACTION_SENDTO, recipient)
+                    startActivity(Intent.createChooser(email, getString(R.string.product_feedback_chooser)))
+                }
                 is ProductEffect.SharePlayStoreLink -> shareText(
                     effect.appLabel, "${effect.appLabel}\n${playStoreListing(effect.packageName)}",
                 )
@@ -304,7 +309,8 @@
             }
             launchedExternalUi = when (effect) {
                 ProductEffect.ChooseFolder, ProductEffect.ChooseDocument, ProductEffect.RequestDeviceAccess, ProductEffect.InstallSettings,
-                ProductEffect.SecuritySettings, ProductEffect.ShareApp, is ProductEffect.BrowseFileLocation, is ProductEffect.Share,
+                ProductEffect.SecuritySettings, ProductEffect.ShareApp, ProductEffect.EmailFeedback,
+                is ProductEffect.BrowseFileLocation, is ProductEffect.Share,
                 is ProductEffect.Export, is ProductEffect.SharePlayStoreLink, is ProductEffect.GrantFileDeletion -> true
                 else -> false
             }
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFeedback.kt
+++ /dev/null
@@ -1,62 +0,0 @@
-package app.pwhs.universalinstaller.presentation.product
-
-import androidx.compose.foundation.layout.Arrangement
-import androidx.compose.foundation.layout.Column
-import androidx.compose.foundation.layout.Row
-import androidx.compose.foundation.layout.fillMaxWidth
-import androidx.compose.foundation.layout.heightIn
-import androidx.compose.foundation.selection.selectable
-import androidx.compose.foundation.selection.selectableGroup
-import androidx.compose.foundation.text.KeyboardOptions
-import androidx.compose.material3.MaterialTheme
-import androidx.compose.material3.OutlinedTextField
-import androidx.compose.material3.RadioButton
-import androidx.compose.material3.Text
-import androidx.compose.runtime.Composable
-import androidx.compose.runtime.getValue
-import androidx.compose.runtime.mutableStateOf
-import androidx.compose.runtime.saveable.rememberSaveable
-import androidx.compose.runtime.setValue
-import androidx.compose.ui.Alignment
-import androidx.compose.ui.Modifier
-import androidx.compose.ui.res.stringResource
-import androidx.compose.ui.semantics.Role
-import androidx.compose.ui.text.input.KeyboardCapitalization
-import androidx.compose.ui.unit.dp
-import app.pwhs.universalinstaller.R
-
-@Composable
-internal fun ProductFeedback() {
-    var topic by rememberSaveable { mutableStateOf<FeedbackTopic?>(null) }
-    var details by rememberSaveable { mutableStateOf("") }
-
-    ProductColumn {
-        ProductSupportingText(stringResource(R.string.product_feedback_pending, stringResource(R.string.product_feedback_email)))
-        Column(Modifier.selectableGroup()) {
-            LibraryHeading(R.string.product_feedback_topic)
-            for (option in FeedbackTopic.entries) {
-                val selected = topic == option
-                Row(
-                    Modifier.fillMaxWidth().productFocusRing()
-                        .selectable(selected, role = Role.RadioButton) { topic = option }
-                        .heightIn(min = 48.dp),
-                    horizontalArrangement = Arrangement.spacedBy(12.dp),
-                    verticalAlignment = Alignment.CenterVertically,
-                ) {
-                    RadioButton(selected = selected, onClick = null)
-                    Text(stringResource(option.label), style = MaterialTheme.typography.bodyLarge)
-                }
-            }
-        }
-        OutlinedTextField(
-            value = details,
-            onValueChange = { details = it },
-            modifier = Modifier.fillMaxWidth(),
-            label = { Text(stringResource(R.string.product_feedback_details)) },
-            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
-            minLines = 4,
-            maxLines = 7,
-        )
-        ProductButton(R.string.product_feedback_send, enabled = false, onClick = {})
-    }
-}
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt
@@ -49,7 +49,6 @@
         val showInstalledApps: Boolean = true,
         val showSystemApps: Boolean = false,
     ) : ProductPage
-    data object Feedback : ProductPage
     data object Help : ProductPage
     data object Licenses : ProductPage
     data class Terms(val uri: Uri) : ProductPage
@@ -66,13 +65,6 @@
     Apkm("APKM"),
     ApkPlus("APK+"),
     Apks("APKS"),
-}
-
-enum class FeedbackTopic(@StringRes val label: Int) {
-    Installation(R.string.product_feedback_installation),
-    AppsList(R.string.product_feedback_apps_list),
-    FeatureRequest(R.string.product_feedback_feature),
-    Other(R.string.product_feedback_other),
 }
 
 sealed interface ProductAction {
@@ -90,7 +82,7 @@
     data object ShowSettings : ProductAction
     data object RateApp : ProductAction
     data object ShareApp : ProductAction
-    data object ShowFeedback : ProductAction
+    data object EmailFeedback : ProductAction
     data object ShowHelp : ProductAction
     data object ShowLicenses : ProductAction
     data object ShowTerms : ProductAction
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
@@ -313,11 +313,6 @@
         is ProductPage.Settings -> ProductFrame(R.string.product_settings, modifier, back) {
             pageState.SaveableStateProvider("settings") { ProductSettings(page, onAction, onRate = { showRating = true }) }
         }
-        ProductPage.Feedback -> ProductFrame(
-            R.string.product_send_feedback, modifier, back, editingText = true, keepHeaderWhileEditing = true,
-        ) {
-            ProductFeedback()
-        }
         ProductPage.Help -> ProductFrame(R.string.product_help, modifier, back) { ProductHelp() }
         ProductPage.Licenses -> ProductLicenses(modifier, back)
         is ProductPage.Terms -> ProductFrame(
@@ -351,7 +346,6 @@
     modifier: Modifier = Modifier,
     onBack: (() -> Unit)? = null,
     editingText: Boolean = false,
-    keepHeaderWhileEditing: Boolean = false,
     avoidKeyboard: Boolean = editingText,
     navigation: @Composable () -> Unit = {},
     headingTab: ProductTab? = null,
@@ -375,7 +369,7 @@
                     .windowInsetsPadding(systemInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
                 horizontalAlignment = Alignment.CenterHorizontally,
             ) {
-                if (!editingText || keepHeaderWhileEditing) BoxWithConstraints(
+                if (!editingText) BoxWithConstraints(
                     Modifier.fillMaxWidth(), contentAlignment = Alignment.Center,
                 ) {
                     val compact = maxWidth < 840.dp
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductSettings.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductSettings.kt
@@ -93,10 +93,10 @@
                 leadingIcon = { Icon(Icons.Outlined.Info, null, Modifier.size(22.dp)) },
             ) { onAction(ProductAction.ShowHelp) }
             LibraryActionRow(
-                R.string.product_settings_feedback,
+                R.string.product_settings_feedback, external = true,
                 contentInsets = PaddingValues(start = 12.dp, end = 12.dp, bottom = if (hasSupport) 0.dp else 4.dp),
                 leadingIcon = { Icon(Icons.Outlined.Email, null, Modifier.size(22.dp)) },
-            ) { onAction(ProductAction.ShowFeedback) }
+            ) { onAction(ProductAction.EmailFeedback) }
             if (hasSupport) {
                 LibraryActionRow(
                     R.string.product_support, external = true,
--- a/app/src/main/java/app/pwhs/universalinstaller/state/AnalyticsVisit.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/AnalyticsVisit.kt
@@ -53,7 +53,7 @@
     is ProductPage.Home -> if (welcome) AnalyticsScreen.WELCOME else AnalyticsScreen.HOME
     is ProductPage.Files -> AnalyticsScreen.FILES
     is ProductPage.History -> AnalyticsScreen.HISTORY
-    is ProductPage.Settings, is ProductPage.Terms, ProductPage.Feedback -> AnalyticsScreen.SETTINGS
+    is ProductPage.Settings, is ProductPage.Terms -> AnalyticsScreen.SETTINGS
     ProductPage.Help -> AnalyticsScreen.HELP
     ProductPage.Licenses -> AnalyticsScreen.LICENSES
     is ProductPage.Picker -> AnalyticsScreen.FOLDER
--- a/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/state/ProductViewModel.kt
@@ -97,6 +97,7 @@
     data object LeaveInstaller : ProductEffect
     data class OpenPlayStore(val packageName: String? = null) : ProductEffect
     data object ShareApp : ProductEffect
+    data object EmailFeedback : ProductEffect
     data class SharePlayStoreLink(val packageName: String, val appLabel: String) : ProductEffect
     data class Share(val uri: Uri, val format: String) : ProductEffect
     data object ShareFileUnavailable : ProductEffect
@@ -115,7 +116,7 @@
     private val savedState: SavedStateHandle,
     private val appsIndex: DeviceAppsIndex = DeviceAppsIndex(File(app.noBackupFilesDir, "device-apps-index.json")),
 ) : AndroidViewModel(app) {
-    private enum class Destination { Home, Files, History, Settings, Feedback, Help, Licenses, Terms }
+    private enum class Destination { Home, Files, History, Settings, Help, Licenses, Terms }
 
     private enum class FileRequest { Review, Install }
 
@@ -491,7 +492,7 @@
             }
             ProductAction.ShowHistory -> navigate(Destination.History)
             ProductAction.ShowSettings -> navigate(Destination.Settings)
-            ProductAction.ShowFeedback -> if (mutablePage.value is ProductPage.Settings) navigate(Destination.Feedback)
+            ProductAction.EmailFeedback -> if (mutablePage.value is ProductPage.Settings) emit(ProductEffect.EmailFeedback)
             ProductAction.ShowHelp -> viewModelScope.launch {
                 startup.join()
                 // A restored install can replace the initial Home page while the journal loads.
@@ -2038,7 +2039,6 @@
                 showInstalledApps = !snapshot.hideInstalledApps,
                 showSystemApps = snapshot.showSystemApps,
             )
-            Destination.Feedback -> ProductPage.Feedback
             Destination.Help -> ProductPage.Help
             Destination.Licenses -> ProductPage.Licenses
             Destination.Terms -> ProductPage.Terms("https://pureapps.com/terms/".toUri())
--- a/app/src/main/res/values-ar/product_strings.xml
+++ b/app/src/main/res/values-ar/product_strings.xml
@@ -11,15 +11,7 @@
     <string name="product_settings_share">مشاركة</string>
     <string name="product_settings_feedback">ملاحظات</string>
     <string name="product_share_app_message">جرّب %1$s لتثبيت ملفات APK وXAPK.\n\n%2$s</string>
-    <string name="product_send_feedback">إرسال ملاحظات</string>
-    <string name="product_feedback_topic">الموضوع</string>
-    <string name="product_feedback_installation">مشكلة في التثبيت</string>
-    <string name="product_feedback_apps_list">مشكلة في قائمة التطبيقات</string>
-    <string name="product_feedback_feature">اقتراح ميزة</string>
-    <string name="product_feedback_other">ملاحظات أخرى</string>
-    <string name="product_feedback_details">التفاصيل</string>
-    <string name="product_feedback_send">إرسال</string>
-    <string name="product_feedback_pending">إلى أن يتاح الإرسال من التطبيق، راسلنا على %1$s.</string>
+    <string name="product_feedback_chooser">اختر تطبيق بريد إلكتروني</string>
     <string name="product_recents">الملفات الأخيرة</string>
     <string name="product_no_recents">ستظهر هنا الملفات التي تراجعها.</string>
     <string name="product_see_all_files">عرض الكل</string>
--- a/app/src/main/res/values/product_strings.xml
+++ b/app/src/main/res/values/product_strings.xml
@@ -11,16 +11,8 @@
     <string name="product_settings_share">Share</string>
     <string name="product_settings_feedback">Feedback</string>
     <string name="product_share_app_message">Try %1$s to install APK and XAPK files.\n\n%2$s</string>
-    <string name="product_send_feedback">Send feedback</string>
-    <string name="product_feedback_topic">Topic</string>
-    <string name="product_feedback_installation">Installation issue</string>
-    <string name="product_feedback_apps_list">Apps list issue</string>
-    <string name="product_feedback_feature">Feature request</string>
-    <string name="product_feedback_other">Other feedback</string>
-    <string name="product_feedback_details">Details</string>
-    <string name="product_feedback_send">Send</string>
-    <string name="product_feedback_pending">Until in-app sending is available, email %1$s.</string>
-    <string name="product_feedback_email" translatable="false">info@pureapps.com</string>
+    <string name="product_feedback_chooser">Choose an email app</string>
+    <string name="product_feedback_email" translatable="false">installer@pureapps.com</string>
     <string name="product_recents">Recent files</string>
     <string name="product_no_recents">Files you review will appear here.</string>
     <string name="product_see_all_files">View all</string>
```

### Patch 49

Align Apps and History dividers with the entry text and trailing action or time.

<!-- patch-file: 49.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -8,12 +8,16 @@
 import android.os.Environment
 import androidx.activity.compose.setContent
 import androidx.compose.foundation.layout.width
+import androidx.compose.material3.MaterialTheme
+import androidx.compose.runtime.CompositionLocalProvider
+import androidx.compose.runtime.SideEffect
 import androidx.compose.ui.Modifier
 import androidx.compose.ui.graphics.Color
 import androidx.compose.ui.geometry.Offset
 import androidx.compose.ui.graphics.asImageBitmap
 import androidx.compose.ui.graphics.toArgb
 import androidx.compose.ui.graphics.toPixelMap
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.semantics.ProgressBarRangeInfo
 import androidx.compose.ui.semantics.Role
 import androidx.compose.ui.semantics.SemanticsActions
@@ -47,6 +51,7 @@
 import androidx.compose.ui.test.swipeRight
 import androidx.compose.ui.text.TextLayoutResult
 import androidx.compose.ui.text.style.TextOverflow
+import androidx.compose.ui.unit.Density
 import androidx.compose.ui.unit.dp
 import app.pwhs.universalinstaller.presentation.product.AppInstallSource
 import app.pwhs.universalinstaller.presentation.product.InstalledPermission
@@ -64,6 +69,7 @@
 import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
 import app.pwhs.universalinstaller.presentation.product.encodeHistoryIcon
 import java.util.Calendar
+import java.util.Date
 import java.util.GregorianCalendar
 import kotlin.math.roundToInt
 import org.junit.Assert.assertEquals
@@ -156,6 +162,48 @@
         compose.onNodeWithText("pocket-notes.apk").assertDoesNotExist()
         compose.onNodeWithText("trail-maps.xapk").assertDoesNotExist()
         compose.onNodeWithText("Version 2.0").assertDoesNotExist()
+    }
+
+    @Test
+    fun historyDividerRunsFromTheAppNameToTheEndOfTheTime() {
+        assumeTrue(Build.VERSION.SDK_INT >= 26)
+        val timestamp = GregorianCalendar(2026, Calendar.DECEMBER, 2, 13, 12).timeInMillis
+        val page = ProductPage.History(listOf(
+            ProductHistoryEntry("first", "Pocket Notes", timestamp, ProductOutcome.Installed),
+            ProductHistoryEntry("second", "Trail Maps", timestamp - 60_000, ProductOutcome.Uninstalled),
+        ))
+        val timeText = android.text.format.DateFormat.getTimeFormat(compose.activity).format(Date(timestamp))
+        var lineColor = Color.Unspecified
+        for ((dark, fontScale) in listOf(false to 1f, true to 1.6f)) {
+            compose.runOnUiThread {
+                compose.activity.setContent {
+                    val density = LocalDensity.current
+                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
+                        PureAppsTheme(darkTheme = dark) {
+                            val color = MaterialTheme.colorScheme.outlineVariant
+                            SideEffect { lineColor = color }
+                            ProductScreen(page, {}, Modifier.width(320.dp))
+                        }
+                    }
+                }
+            }
+            val title = compose.onNodeWithText("Pocket Notes").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
+            val status = compose.onNodeWithText("App installed").fetchSemanticsNode().boundsInRoot
+            val time = compose.onNodeWithText(timeText).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
+            val nextTitle = compose.onNodeWithText("Trail Maps").fetchSemanticsNode().boundsInRoot
+            val root = compose.onRoot()
+            val bounds = root.fetchSemanticsNode().boundsInRoot
+            val pixels = root.captureToImage().toPixelMap()
+            val from = (maxOf(status.bottom, time.bottom) - bounds.top).roundToInt()
+            val until = (nextTitle.top - bounds.top).roundToInt()
+            val divider = (from until until).map { y ->
+                (0 until pixels.width).filter { x -> pixels[x, y].toArgb() == lineColor.toArgb() }
+            }.maxBy { it.size }
+
+            assertTrue("The divider should be visible between history entries", divider.isNotEmpty())
+            assertEquals("Divider start", title.left - bounds.left, divider.first().toFloat(), 2f)
+            assertEquals("Divider end", time.right - bounds.left, divider.last() + 1f, 2f)
+        }
     }
 
     @Test
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -41,6 +41,7 @@
 import androidx.compose.foundation.lazy.LazyColumn
 import androidx.compose.foundation.lazy.LazyListState
 import androidx.compose.foundation.lazy.items
+import androidx.compose.foundation.lazy.itemsIndexed
 import androidx.compose.foundation.progressSemantics
 import androidx.compose.foundation.rememberScrollState
 import androidx.compose.foundation.shape.CircleShape
@@ -747,7 +748,7 @@
         else -> R.string.library_find_file
     })
     var menuOpen by remember { mutableStateOf(false) }
-    Box {
+    Column {
         PackageRow(
             name = file.name, format = file.format, size = file.sizeBytes, available = file.available,
             title = if (inFilesPage) file.appsDisplayName else file.name,
@@ -897,12 +898,14 @@
             selected == true -> fileSelectionIconSize + fileRowGap
             else -> 0.dp
         }
-        HorizontalDivider(
-            modifier = Modifier.padding(start = contentInset + leadingSpace, end = dividerEndInset),
-            color = colors.outlineVariant,
-        )
+        PackageListDivider(Modifier.padding(start = contentInset + leadingSpace, end = dividerEndInset))
     }
     if (showName?.value == true) FullTextDialog(R.string.product_file_name, name) { showName.value = false }
+}
+
+@Composable
+private fun PackageListDivider(modifier: Modifier) {
+    HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)
 }
 
 private fun Modifier.ignoreLongPress() = pointerInput(Unit) {
@@ -1126,10 +1129,10 @@
                     HorizontalDivider()
                 }
             }
-            items(records, key = ProductHistoryEntry::id) { entry ->
+            itemsIndexed(records, key = { _, entry -> entry.id }) { index, entry ->
                 Row(
                     Modifier.fillMaxWidth().padding(vertical = 14.dp),
-                    horizontalArrangement = Arrangement.spacedBy(12.dp),
+                    horizontalArrangement = Arrangement.spacedBy(fileRowGap),
                     verticalAlignment = Alignment.CenterVertically,
                 ) {
                     HistoryEntryIcon(entry)
@@ -1159,7 +1162,8 @@
                         }
                         Text(stringResource(entry.problem?.takeIf { entry.outcome == ProductOutcome.Failed }?.title() ?: entry.outcome.label()), modifier = Modifier.padding(top = 3.dp),
                             style = MaterialTheme.typography.labelLarge)
-                        if (stackedTime) Text(time, style = MaterialTheme.typography.bodySmall, color = supporting)
+                        if (stackedTime) Text(time, Modifier.align(Alignment.End),
+                            style = MaterialTheme.typography.bodySmall, color = supporting)
                         if (entry.outcome == ProductOutcome.Failed && entry.problem == ProductProblem.LegacyBlocked) {
                             TextButton(onClick = { onAction(ProductAction.OpenHistorySecuritySettings(entry.id)) },
                                 modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
@@ -1173,6 +1177,9 @@
                             }
                         }
                     }
+                }
+                if (index < records.lastIndex) {
+                    PackageListDivider(Modifier.padding(start = compactResultIconSize + fileRowGap))
                 }
             }
         }
```

## Saved variants for isolated UI testing

### Patch 30 · Rating dialog only

Auto-size the rating title inside the dialog while preserving the signatures of the shared heading and confirmation dialog functions. This file replaces the original patch 30 for an isolated test.

<!-- patch-file: 30-rating-title-local.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductScreen.kt
@@ -44,6 +44,7 @@
 import androidx.compose.foundation.selection.selectableGroup
 import androidx.compose.foundation.shape.CircleShape
 import androidx.compose.foundation.shape.RoundedCornerShape
+import androidx.compose.foundation.text.TextAutoSize
 import androidx.compose.foundation.verticalScroll
 import androidx.compose.material.icons.Icons
 import androidx.compose.material.icons.automirrored.outlined.ArrowBack
@@ -93,8 +94,10 @@
 import androidx.compose.ui.semantics.liveRegion
 import androidx.compose.ui.semantics.progressBarRangeInfo
 import androidx.compose.ui.semantics.semantics
+import androidx.compose.ui.text.style.TextOverflow
 import androidx.compose.ui.unit.Dp
 import androidx.compose.ui.unit.dp
+import androidx.compose.ui.unit.sp
 import androidx.compose.ui.window.Dialog
 import androidx.compose.ui.window.DialogProperties
 import app.pwhs.core.presentation.adaptive.FoldablePosture
@@ -516,7 +519,19 @@
                     Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                     verticalArrangement = Arrangement.spacedBy(16.dp),
                 ) {
-                    ProductHeading(stringResource(title))
+                    if (title == R.string.product_rate_title) {
+                        val style = MaterialTheme.typography.headlineMedium
+                        Text(
+                            text = stringResource(title),
+                            modifier = Modifier.semantics { heading() },
+                            style = style,
+                            maxLines = 1,
+                            overflow = TextOverflow.Ellipsis,
+                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
+                        )
+                    } else {
+                        ProductHeading(stringResource(title))
+                    }
                     Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
                     ProductButton(confirm, destructive = destructive, onClick = onConfirm)
                     TextButton(
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductHomeTest.kt
@@ -3,9 +3,13 @@
 import android.content.Context
 import android.content.Intent
 import android.content.IntentFilter
+import androidx.activity.compose.setContent
 import androidx.annotation.StringRes
+import androidx.compose.runtime.CompositionLocalProvider
 import androidx.compose.ui.graphics.toPixelMap
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.semantics.Role
+import androidx.compose.ui.semantics.SemanticsActions
 import androidx.compose.ui.semantics.SemanticsProperties
 import androidx.compose.ui.test.SemanticsMatcher
 import androidx.compose.ui.test.assert
@@ -29,18 +33,25 @@
 import androidx.compose.ui.test.onRoot
 import androidx.compose.ui.test.performClick
 import androidx.compose.ui.test.performScrollTo
+import androidx.compose.ui.test.performSemanticsAction
 import androidx.compose.ui.test.performTextInput
 import androidx.compose.ui.test.performTouchInput
+import androidx.compose.ui.text.TextLayoutResult
+import androidx.compose.ui.unit.Density
 import androidx.compose.ui.unit.dp
 import androidx.core.content.IntentCompat
 import androidx.test.platform.app.InstrumentationRegistry
 import androidx.test.runner.intent.IntentCallback
 import androidx.test.runner.intent.IntentMonitorRegistry
+import app.pwhs.universalinstaller.presentation.product.ProductPage
+import app.pwhs.universalinstaller.presentation.product.ProductScreen
+import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
 import java.util.concurrent.atomic.AtomicReference
 import kotlin.math.roundToInt
 import org.junit.Rule
 import org.junit.Test
 import org.junit.Assert.assertEquals
+import org.junit.Assert.assertFalse
 import org.junit.Assert.assertTrue
 
 class ProductHomeTest {
@@ -152,6 +163,26 @@
     }
 
     @Test
+    fun ratingTitleFitsOnOneLineWithLargeText() {
+        compose.runOnUiThread {
+            compose.activity.setContent {
+                val density = LocalDensity.current
+                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
+                    PureAppsTheme { ProductScreen(ProductPage.Home(), onAction = {}) }
+                }
+            }
+        }
+        compose.onNodeWithContentDescription("Rate us").performClick()
+        val layouts = mutableListOf<TextLayoutResult>()
+        text(R.string.product_rate_title).assertIsDisplayed()
+            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
+        val layout = layouts.single()
+        assertEquals(1, layout.lineCount)
+        assertFalse(layout.hasVisualOverflow)
+        assertFalse(layout.isLineEllipsized(0))
+    }
+
+    @Test
     fun sharingFromSettingsUsesAndroidSharesheetWithThePlayStoreListing() {
         resetWelcome()
         text(R.string.product_apps).performClick()
```

### Patch 45 · Button colors on the working baseline

Change the install and uninstall colors using the earlier Apps row code. This version fits the UI-only sequence.

<!-- patch-file: 45-simple-first.patch -->
```diff
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -926,6 +926,7 @@
 
 @Composable
 private fun FileInstallButton(file: ProductFile, actionLabelWidth: Dp, onAction: (ProductAction) -> Unit) {
+    val colors = MaterialTheme.colorScheme
     val label = when {
         !file.available -> R.string.library_find_file
         file.installed -> R.string.library_uninstall
@@ -940,6 +941,9 @@
             })
         },
         modifier = Modifier.productFocusRing(),
+        colors = ButtonDefaults.textButtonColors(
+            contentColor = if (label == R.string.library_uninstall) colors.error else colors.primary,
+        ),
     ) {
         Text(stringResource(label), Modifier.widthIn(min = actionLabelWidth), textAlign = TextAlign.Center)
     }
```

### Patch 46 · System badge on the working baseline

Shorten the System badge using the resource and test context from the UI-only sequence.

<!-- patch-file: 46-simple-first.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductLibraryTest.kt
@@ -348,7 +348,7 @@
             assertTrue(runBlocking { InstallerJournal(application).read().showSystemApps })
             showApps()
             compose.waitUntil(timeoutMillis = 15_000) { systemRow() != null }
-            val row = hasText(checkNotNull(systemRow()).appsDisplayName) and hasText("System app")
+            val row = hasText(checkNotNull(systemRow()).appsDisplayName) and hasText("System")
             compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(row)
             compose.onNode(row).assertIsDisplayed().performClick()
             compose.onNodeWithText("App details").assertIsDisplayed()
@@ -397,7 +397,7 @@
             display(ProductPage.Files(listOf(file), deviceAccess = DeviceAccess.Ready), Modifier.width(320.dp))
             val title = compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
                 .fetchSemanticsNode().boundsInRoot
-            val badge = compose.onNodeWithText("System app", useUnmergedTree = true).assertIsDisplayed()
+            val badge = compose.onNodeWithText("System", useUnmergedTree = true).assertIsDisplayed()
                 .fetchSemanticsNode().boundsInRoot
             assertTrue(badge.left > title.right)
             assertEquals(title.center.y, badge.center.y, 1f)
--- a/app/src/main/res/values-ar/library_strings.xml
+++ b/app/src/main/res/values-ar/library_strings.xml
@@ -15,7 +15,7 @@
     <string name="library_review_again">مراجعة الملف مجددًا</string>
     <string name="library_find_file">تحديد موقع الملف</string>
     <string name="library_new_file">جديد</string>
-    <string name="library_system_app">تطبيق نظام</string>
+    <string name="library_system_app">النظام</string>
     <string name="library_dismiss">إغلاق الرسالة</string>
     <string name="library_file_date_unknown">التاريخ غير متاح</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
--- a/app/src/main/res/values/library_strings.xml
+++ b/app/src/main/res/values/library_strings.xml
@@ -15,7 +15,7 @@
     <string name="library_review_again">Review again</string>
     <string name="library_find_file">Find file</string>
     <string name="library_new_file">New</string>
-    <string name="library_system_app">System app</string>
+    <string name="library_system_app">System</string>
     <string name="library_dismiss">Dismiss message</string>
     <string name="library_file_date_unknown">Date unavailable</string>
     <string name="library_file_summary">%1$s · %2$s · %3$s</string>
```

### Patch 49 · Dividers on the working baseline

Reuse the Apps divider style in History and align stacked timestamps to the right. This version fits the UI-only sequence.

<!-- patch-file: 49-simple-first.patch -->
```diff
--- a/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
+++ b/app/src/androidTest/java/app/pwhs/universalinstaller/ProductFlowTest.kt
@@ -8,12 +8,16 @@
 import android.os.Environment
 import androidx.activity.compose.setContent
 import androidx.compose.foundation.layout.width
+import androidx.compose.material3.MaterialTheme
+import androidx.compose.runtime.CompositionLocalProvider
+import androidx.compose.runtime.SideEffect
 import androidx.compose.ui.Modifier
 import androidx.compose.ui.graphics.Color
 import androidx.compose.ui.geometry.Offset
 import androidx.compose.ui.graphics.asImageBitmap
 import androidx.compose.ui.graphics.toArgb
 import androidx.compose.ui.graphics.toPixelMap
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.semantics.ProgressBarRangeInfo
 import androidx.compose.ui.semantics.Role
 import androidx.compose.ui.semantics.SemanticsActions
@@ -47,6 +51,7 @@
 import androidx.compose.ui.test.swipeRight
 import androidx.compose.ui.text.TextLayoutResult
 import androidx.compose.ui.text.style.TextOverflow
+import androidx.compose.ui.unit.Density
 import androidx.compose.ui.unit.dp
 import app.pwhs.universalinstaller.presentation.product.InstalledPermission
 import app.pwhs.universalinstaller.presentation.product.ProductAction
@@ -63,6 +68,7 @@
 import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
 import app.pwhs.universalinstaller.presentation.product.encodeHistoryIcon
 import java.util.Calendar
+import java.util.Date
 import java.util.GregorianCalendar
 import kotlin.math.roundToInt
 import org.junit.Assert.assertEquals
@@ -155,6 +161,48 @@
         compose.onNodeWithText("pocket-notes.apk").assertDoesNotExist()
         compose.onNodeWithText("trail-maps.xapk").assertDoesNotExist()
         compose.onNodeWithText("Version 2.0").assertDoesNotExist()
+    }
+
+    @Test
+    fun historyDividerRunsFromTheAppNameToTheEndOfTheTime() {
+        assumeTrue(Build.VERSION.SDK_INT >= 26)
+        val timestamp = GregorianCalendar(2026, Calendar.DECEMBER, 2, 13, 12).timeInMillis
+        val page = ProductPage.History(listOf(
+            ProductHistoryEntry("first", "Pocket Notes", timestamp, ProductOutcome.Installed),
+            ProductHistoryEntry("second", "Trail Maps", timestamp - 60_000, ProductOutcome.Uninstalled),
+        ))
+        val timeText = android.text.format.DateFormat.getTimeFormat(compose.activity).format(Date(timestamp))
+        var lineColor = Color.Unspecified
+        for ((dark, fontScale) in listOf(false to 1f, true to 1.6f)) {
+            compose.runOnUiThread {
+                compose.activity.setContent {
+                    val density = LocalDensity.current
+                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
+                        PureAppsTheme(darkTheme = dark) {
+                            val color = MaterialTheme.colorScheme.outlineVariant
+                            SideEffect { lineColor = color }
+                            ProductScreen(page, {}, Modifier.width(320.dp))
+                        }
+                    }
+                }
+            }
+            val title = compose.onNodeWithText("Pocket Notes").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
+            val status = compose.onNodeWithText("App installed").fetchSemanticsNode().boundsInRoot
+            val time = compose.onNodeWithText(timeText).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
+            val nextTitle = compose.onNodeWithText("Trail Maps").fetchSemanticsNode().boundsInRoot
+            val root = compose.onRoot()
+            val bounds = root.fetchSemanticsNode().boundsInRoot
+            val pixels = root.captureToImage().toPixelMap()
+            val from = (maxOf(status.bottom, time.bottom) - bounds.top).roundToInt()
+            val until = (nextTitle.top - bounds.top).roundToInt()
+            val divider = (from until until).map { y ->
+                (0 until pixels.width).filter { x -> pixels[x, y].toArgb() == lineColor.toArgb() }
+            }.maxBy { it.size }
+
+            assertTrue("The divider should be visible between history entries", divider.isNotEmpty())
+            assertEquals("Divider start", title.left - bounds.left, divider.first().toFloat(), 2f)
+            assertEquals("Divider end", time.right - bounds.left, divider.last() + 1f, 2f)
+        }
     }
 
     @Test
--- a/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
+++ b/app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductFiles.kt
@@ -41,6 +41,7 @@
 import androidx.compose.foundation.lazy.LazyColumn
 import androidx.compose.foundation.lazy.LazyListState
 import androidx.compose.foundation.lazy.items
+import androidx.compose.foundation.lazy.itemsIndexed
 import androidx.compose.foundation.progressSemantics
 import androidx.compose.foundation.rememberScrollState
 import androidx.compose.foundation.shape.CircleShape
@@ -851,12 +852,14 @@
             selected == true -> fileSelectionIconSize + fileRowGap
             else -> 0.dp
         }
-        HorizontalDivider(
-            modifier = Modifier.padding(start = contentInset + leadingSpace, end = dividerEndInset),
-            color = colors.outlineVariant,
-        )
+        PackageListDivider(Modifier.padding(start = contentInset + leadingSpace, end = dividerEndInset))
     }
     if (showName?.value == true) FullTextDialog(R.string.product_file_name, name) { showName.value = false }
+}
+
+@Composable
+private fun PackageListDivider(modifier: Modifier) {
+    HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)
 }
 
 private fun Modifier.ignoreLongPress() = pointerInput(Unit) {
@@ -1076,10 +1079,10 @@
                     HorizontalDivider()
                 }
             }
-            items(records, key = ProductHistoryEntry::id) { entry ->
+            itemsIndexed(records, key = { _, entry -> entry.id }) { index, entry ->
                 Row(
                     Modifier.fillMaxWidth().padding(vertical = 14.dp),
-                    horizontalArrangement = Arrangement.spacedBy(12.dp),
+                    horizontalArrangement = Arrangement.spacedBy(fileRowGap),
                     verticalAlignment = Alignment.CenterVertically,
                 ) {
                     HistoryEntryIcon(entry)
@@ -1109,7 +1112,8 @@
                         }
                         Text(stringResource(entry.problem?.takeIf { entry.outcome == ProductOutcome.Failed }?.title() ?: entry.outcome.label()), modifier = Modifier.padding(top = 3.dp),
                             style = MaterialTheme.typography.labelLarge)
-                        if (stackedTime) Text(time, style = MaterialTheme.typography.bodySmall, color = supporting)
+                        if (stackedTime) Text(time, Modifier.align(Alignment.End),
+                            style = MaterialTheme.typography.bodySmall, color = supporting)
                         if (entry.outcome == ProductOutcome.Failed && entry.problem == ProductProblem.LegacyBlocked) {
                             TextButton(onClick = { onAction(ProductAction.OpenHistorySecuritySettings(entry.id)) },
                                 modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
@@ -1123,6 +1127,9 @@
                             }
                         }
                     }
+                }
+                if (index < records.lastIndex) {
+                    PackageListDivider(Modifier.padding(start = compactResultIconSize + fileRowGap))
                 }
             }
         }
```

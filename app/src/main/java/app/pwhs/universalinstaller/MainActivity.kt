package app.pwhs.universalinstaller

import android.Manifest
import android.app.Activity
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import app.pwhs.universalinstaller.presentation.product.productLaunchIntent
import app.pwhs.universalinstaller.presentation.product.isTvMode
import app.pwhs.core.install.isTelevisionDevice
import android.content.IntentSender
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.pwhs.universalinstaller.analytics.AnalyticsSource
import app.pwhs.universalinstaller.state.analyticsScreen
import app.pwhs.core.install.MAX_SELECTED_APKS
import app.pwhs.core.presentation.adaptive.ProvideAdaptiveLayoutInfo
import app.pwhs.universalinstaller.presentation.product.AnalyticsConsentDialog
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.presentation.product.ProductStartup
import app.pwhs.universalinstaller.presentation.product.ProductTheme
import app.pwhs.universalinstaller.presentation.product.ProductUpdateDialog
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import app.pwhs.universalinstaller.presentation.product.productColorScheme
import app.pwhs.universalinstaller.state.ProductEffect
import app.pwhs.universalinstaller.state.ProductViewModel
import app.pwhs.universalinstaller.state.packageMimeType
import app.pwhs.universalinstaller.updates.UpdateCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: ProductViewModel by viewModels()
    private var launchedExternalUi = false
    private var appliedDarkAppearance by mutableStateOf<Boolean?>(null)

    private val storageSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.onForeground()
    }

    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.onForeground()
    }

    private val chooseDocument = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        val clips = picked?.clipData
        when {
            clips == null -> model.document(picked?.data, picked?.flags ?: 0, fromPicker = true)
            clips.itemCount > MAX_SELECTED_APKS -> model.selectionTooLarge()
            else -> {
                val sources = (0 until clips.itemCount).map { clips.getItemAt(it).uri }
                if (sources.any { it == null }) model.inaccessibleHandoff(fromPicker = true)
                else model.documents((listOfNotNull(picked.data) + sources.requireNoNulls()).distinct(),
                    picked.flags, fromPicker = true)
            }
        }
    }

    private val chooseTransferDocument = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        model.transferDocumentSelected(picked?.data, picked?.flags ?: 0)
    }

    private val chooseFolder = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        model.folderSelected(picked?.data, picked?.flags ?: 0)
    }

    private val chooseFileForDeletion = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        model.deleteFileDocument(picked?.data, picked?.flags ?: 0)
    }

    private val installSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Some TV settings panels deliver a result while still closing. onResume refreshes
        // the actual permission once the installer is visible again.
        if (!isTelevisionDevice() || lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            model.onForeground()
        }
    }

    private val uninstallApp = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.uninstallConfirmationFinished(result.resultCode == Activity.RESULT_OK)
    }

    private val createDocument = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.exportResult(result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK })
    }

    private fun applyAppearance(theme: ProductTheme) {
        val uiMode = resources.configuration.uiMode
        val dark = when (theme) {
            ProductTheme.Dark -> true
            ProductTheme.Light -> false
            ProductTheme.System -> isTelevisionDevice() ||
                uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        window.setBackgroundDrawable(ColorDrawable(productColorScheme(dark).background.toArgb()))
        appliedDarkAppearance = dark
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        model.theme.value?.let(::applyAppearance)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.restoredSystemScreen(savedInstanceState?.getString(SYSTEM_RETURN_SCREEN),
            savedInstanceState?.getBoolean(SYSTEM_RETURN_FIRST_VISIT) == true)
        enableEdgeToEdge()
        val decorView = window.decorView
        val showStartup = savedInstanceState == null
        if (showStartup && Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        // The first app frame must already use the persisted appearance.
        decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (appliedDarkAppearance == null || (!showStartup && !model.launchContentReady.value)) return false
                decorView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        lifecycleScope.launch {
            model.theme.filterNotNull().collect { theme ->
                val television = isTelevisionDevice()
                if (Build.VERSION.SDK_INT >= 31) {
                    // Android remembers the app preference for the next system-managed splash.
                    val nightMode = when (theme) {
                        ProductTheme.Dark -> UiModeManager.MODE_NIGHT_YES
                        ProductTheme.Light -> UiModeManager.MODE_NIGHT_NO
                        ProductTheme.System -> if (television) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_AUTO
                    }
                    getSystemService(UiModeManager::class.java)?.setApplicationNightMode(nightMode)
                }
                applyAppearance(theme)
            }
        }
        setContent {
            val savedAppearance = appliedDarkAppearance
            val launchReady by model.launchContentReady.collectAsStateWithLifecycle()
            var contentPlaced by remember { mutableStateOf(false) }
            var contentReady by remember { mutableStateOf(!showStartup) }
            if (showStartup && contentPlaced) {
                LaunchedEffect(Unit) {
                    // Allow the first layout and its window insets to settle behind the logo.
                    withFrameNanos { }
                    contentReady = true
                }
            }
            val showLogo = showStartup && !contentReady
            val platformConfiguration = LocalConfiguration.current
            val deviceConfiguration = if (isTelevisionDevice() && !platformConfiguration.isTvMode()) {
                remember(platformConfiguration) {
                    Configuration(platformConfiguration).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_TYPE_MASK.inv()) or Configuration.UI_MODE_TYPE_TELEVISION
                    }
                }
            } else platformConfiguration
            CompositionLocalProvider(LocalConfiguration provides deviceConfiguration) {
                Box(Modifier.fillMaxSize()) {
                    if (savedAppearance != null && launchReady) {
                        val currentPage by model.page.collectAsStateWithLifecycle()
                        val pickerPage by model.pickerPage.collectAsStateWithLifecycle()
                        val page = pickerPage ?: currentPage
                        val analyticsEnabled by model.analytics.enabled.collectAsStateWithLifecycle()
                        val showAnalyticsPrompt by model.analytics.shouldPromptOnLaunch.collectAsStateWithLifecycle()
                        val started by model.initialized.collectAsStateWithLifecycle()
                        val lifecycleState by lifecycle.currentStateAsState()
                        val screen = page.analyticsScreen()
                        LaunchedEffect(screen, analyticsEnabled, started, lifecycleState, showLogo) {
                            if (!showLogo && (started || page is ProductPage.Result) && lifecycleState == Lifecycle.State.RESUMED) {
                                model.visibleScreen(screen, analyticsEnabled)
                            }
                        }
                        val finishingUninstall by model.finishingUninstall.collectAsStateWithLifecycle()
                        val screenModifier = if (showLogo) Modifier.onGloballyPositioned { contentPlaced = true }
                            .clearAndSetSemantics {} else Modifier
                        val updates = model.updates
                        PureAppsTheme(darkTheme = savedAppearance) {
                            ProvideAdaptiveLayoutInfo(this@MainActivity) {
                                BackHandler(enabled = !showLogo && page !is ProductPage.Home) { model.action(ProductAction.Back) }
                                val tv = isTelevisionDevice()
                                // The internal directory is an overlay of the sender's transfer workflow.
                                // Keep discovery and the selected receiver alive while choosing a file.
                                if (currentPage is ProductPage.Transfer && (page is ProductPage.Transfer || !tv && page is ProductPage.Picker)) {
                                    LifecycleStartEffect(model, tv) {
                                        model.transfer.start(tv)
                                        onStopOrDispose { model.transfer.stop() }
                                    }
                                }
                                val presented = if (page is ProductPage.Transfer) {
                                    val wifi by model.transfer.state.collectAsStateWithLifecycle()
                                    page.copy(wifi = wifi)
                                } else page
                                ProductScreen(
                                    presented, model::action, modifier = screenModifier,
                                    finishingUninstall = finishingUninstall,
                                    onCheckForUpdates = if (updates != null) ::checkForUpdates else null,
                                )
                            }
                            val notice = updates?.state?.collectAsStateWithLifecycle()?.value?.notice?.takeIf {
                                !showLogo && page !is ProductPage.Progress && !finishingUninstall
                            }
                            if (showAnalyticsPrompt && started && !showLogo && page is ProductPage.Home && notice?.required != true) {
                                AnalyticsConsentDialog(
                                    onKeepOff = { model.analytics.setEnabled(false) },
                                    onAllow = { model.analytics.setEnabled(true) },
                                )
                            } else if (notice != null) {
                                ProductUpdateDialog(
                                    notice = notice,
                                    onPlayStore = { runEffect(ProductEffect.OpenPlayStore(packageName)) },
                                    onHelp = { runEffect(ProductEffect.EmailFeedback) },
                                    onLater = { lifecycleScope.launch { updates.dismissSuggested() } },
                                    onExit = ::finishAndRemoveTask,
                                    showArtifactSize = BuildConfig.BUILD_TYPE == "direct",
                                )
                            }
                        }
                    }
                    if (showLogo && savedAppearance != null) {
                        PureAppsTheme(darkTheme = savedAppearance) {
                            ProductStartup(
                                modifier = Modifier.pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.effects.collect(::runEffect)
            }
        }
        model.updates?.let { updates ->
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (isActive) {
                        updates.check(manual = false)
                        delay(60_000)
                    }
                }
            }
        }
        if (savedInstanceState == null) handleIncoming(intent)
    }

    private fun checkForUpdates() {
        val updates = model.updates ?: return
        if (updates.state.value.checking) return
        lifecycleScope.launch {
            when (updates.checkVersion(BuildConfig.VERSION_NAME)) {
                UpdateCheck.Current -> showMessage(R.string.update_current)
                UpdateCheck.Incompatible -> showMessage(R.string.update_check_incompatible)
                UpdateCheck.Unavailable -> showMessage(R.string.update_check_unavailable)
                UpdateCheck.InvalidRelease -> showMessage(R.string.update_check_invalid_release)
                UpdateCheck.Available, UpdateCheck.Skipped -> Unit
            }
        }
    }

    override fun onResume() {
        super.onResume()
        launchedExternalUi = false
        model.onForeground(activityResumed = true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Build.VERSION.SDK_INT < 30) ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onPause() {
        model.onBackground()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        model.screenForSystemReturn(launchedExternalUi)?.let {
            outState.putString(SYSTEM_RETURN_SCREEN, it.name)
            outState.putBoolean(SYSTEM_RETURN_FIRST_VISIT, model.firstUsageVisit)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        if (!isChangingConfigurations && !launchedExternalUi) model.appStopped()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
        if (intent.action == Intent.ACTION_MAIN && isTelevisionDevice()) {
            // A launcher may deliver the existing Activity a new intent after Settings returns.
            model.onForeground(activityResumed = true)
        }
    }

    // Reuse the document intake checks and inspect the granted content before showing package actions.
    private fun handleIncoming(intent: Intent) {
        val source = when (intent.action) {
            Intent.ACTION_VIEW -> AnalyticsSource.OPEN_WITH
            Intent.ACTION_SEND -> AnalyticsSource.SHARE
            else -> AnalyticsSource.LAUNCHER
        }
        model.analyticsEntry(source)
        if (intent.action != Intent.ACTION_VIEW && intent.action != Intent.ACTION_SEND) return
        val uri = try {
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.data
                Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.uri
                else -> null
            }
        } catch (_: RuntimeException) {
            null
        }
        // All file entry points share the scheme, authority and OS read-grant checks in documents().
        if (uri == null) model.inaccessibleHandoff() else model.document(uri, intent.flags, source = source, mimeType = intent.type)
    }

    private fun runEffect(effect: ProductEffect) {
        try {
            when (effect) {
                ProductEffect.ChooseTransferDocument -> chooseTransferDocument.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
                ProductEffect.ChooseDocument -> {
                    if (isTelevisionDevice()) {
                        if (!launchTvPackagePicker(chooseDocument::launch)) {
                            model.document(null, 0, fromPicker = true)
                            Toast.makeText(this, R.string.product_tv_picker_unavailable, Toast.LENGTH_LONG).show()
                            return
                        }
                    } else {
                        chooseDocument.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        })
                    }
                }
                ProductEffect.RequestDeviceAccess -> if (Build.VERSION.SDK_INT >= 30) {
                    val tv = isTelevisionDevice()
                    launchFileAccessSettings(packageName, storageSettings::launch) {
                        if (!tv) Toast.makeText(this, R.string.product_file_access_manual, Toast.LENGTH_LONG).show()
                    }
                } else {
                    storagePermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                ProductEffect.ChooseFolder -> chooseFolder.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
                ProductEffect.FileLocationUnavailable -> showMessage(R.string.picker_failed)
                ProductEffect.RefreshFailed -> showMessage(R.string.device_access_refresh_failed)
                is ProductEffect.GrantFileDeletion -> {
                    showMessage(R.string.library_delete_file_pick_same)
                    chooseFileForDeletion.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        if (Build.VERSION.SDK_INT >= 26) putExtra(DocumentsContract.EXTRA_INITIAL_URI, effect.document)
                    })
                }
                ProductEffect.InstallSettings -> if (Build.VERSION.SDK_INT >= 26) {
                    val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null))
                    if (Build.VERSION.SDK_INT == Build.VERSION_CODES.R && isTelevisionDevice()) {
                        // Some Android 11 TV panels close their entire task on Back. Keep
                        // Library in its own task and read the grant in onResume.
                        startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else {
                        installSettings.launch(settings)
                    }
                } else {
                    installSettings.launch(Intent(Settings.ACTION_SECURITY_SETTINGS))
                }
                ProductEffect.SecuritySettings -> startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                ProductEffect.LeaveInstaller -> moveTaskToBack(true)
                ProductEffect.ExitApp -> finishAndRemoveTask()
                is ProductEffect.OpenPlayStore -> openPlayStore(effect.packageName)
                ProductEffect.ShareApp -> shareApp()
                ProductEffect.EmailFeedback -> {
                    val recipient = Uri.fromParts("mailto", getString(R.string.product_feedback_email), null)
                    val email = Intent(Intent.ACTION_SENDTO, recipient)
                    startActivity(Intent.createChooser(email, getString(R.string.product_feedback_chooser)))
                }
                is ProductEffect.SharePlayStoreLink -> shareText(
                    effect.appLabel,
                    getString(R.string.product_share_listing_message, effect.appLabel, playStoreListing(effect.packageName).toString()),
                )
                is ProductEffect.Share -> shareFile(effect)
                ProductEffect.ShareFileUnavailable -> showMessage(R.string.product_share_file_unavailable)
                ProductEffect.ReinstallComplete -> showMessage(R.string.flow_reinstall_complete)
                is ProductEffect.Export -> {
                    model.beginExport(effect.file)
                    createDocument.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                type = packageMimeType(effect.file.format)
                        putExtra(Intent.EXTRA_TITLE, effect.file.filename)
                    })
                }
                is ProductEffect.OpenLink -> if (effect.uri.scheme in setOf("https", "mailto")) {
                    startActivity(Intent(Intent.ACTION_VIEW, effect.uri))
                    if (effect.closeTermsOnReturn) model.onTermsBrowserOpened()
                }
                is ProductEffect.OpenApp -> openApp(effect.packageName, effect.activityName)
                is ProductEffect.UninstallApp -> openUninstall(effect.packageName)
                is ProductEffect.CopyDiagnostic -> (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.setPrimaryClip(ClipData.newPlainText(getString(R.string.product_diagnostic_label), effect.diagnostic))
            }
            launchedExternalUi = when (effect) {
                ProductEffect.ChooseFolder, ProductEffect.ChooseDocument, ProductEffect.ChooseTransferDocument, ProductEffect.RequestDeviceAccess, ProductEffect.InstallSettings,
                ProductEffect.SecuritySettings, ProductEffect.ShareApp, ProductEffect.EmailFeedback,
                is ProductEffect.Share,
                is ProductEffect.Export, is ProductEffect.SharePlayStoreLink, is ProductEffect.GrantFileDeletion -> true
                else -> false
            }
        } catch (_: ActivityNotFoundException) {
            if (effect == ProductEffect.InstallSettings) model.onForeground()
            showMessage(R.string.product_action_unavailable)
        } catch (_: SecurityException) {
            if (effect == ProductEffect.InstallSettings) model.onForeground()
            showMessage(R.string.product_action_unavailable)
        } catch (_: IntentSender.SendIntentException) {
            showMessage(R.string.product_action_unavailable)
        }
    }

    private fun playStoreListing(packageName: String? = null): Uri {
        val listingId = packageName ?: BuildConfig.APPLICATION_ID.removeSuffix(".debug").removeSuffix(".qa")
        return "https://play.google.com/store/apps/details".toUri().buildUpon()
            .appendQueryParameter("id", listingId)
            .build()
    }

    private fun openPlayStore(packageName: String?) {
        val viewListing = Intent(Intent.ACTION_VIEW, playStoreListing(packageName))
        try {
            startActivity(Intent(viewListing).setPackage("com.android.vending"))
        } catch (_: ActivityNotFoundException) {
            startActivity(viewListing)
        }
    }

    private fun shareApp() {
        val appName = getString(R.string.product_name)
        shareText(appName, getString(R.string.product_share_app_message, appName, playStoreListing().toString()))
    }

    private fun shareText(title: String, text: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, attributedShareMessage(text))
        }
        startActivity(Intent.createChooser(share, null))
    }

    private fun openUninstall(target: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", target, null))
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        val handler = if (Build.VERSION.SDK_INT >= 24) {
            packageManager.resolveActivity(intent, PackageManager.MATCH_SYSTEM_ONLY)?.activityInfo
        } else {
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo }
                .firstOrNull { it.exported && it.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 }
        }
        if (handler == null) {
            showMessage(R.string.product_action_unavailable)
        } else if (model.beginUninstallConfirmation(target)) {
            try {
                uninstallApp.launch(intent.setClassName(handler.packageName, handler.name))
            } catch (failure: RuntimeException) {
                model.uninstallConfirmationFinished(false)
                throw failure
            }
        }
    }

    private fun shareFile(file: ProductEffect.Share) {
        val fileName = file.fileName.ifBlank { getString(R.string.product_selected_file) }
        val appLabel = file.appLabel?.takeIf { it.isNotBlank() && it != fileName }
        val title = appLabel ?: fileName
        val attachment = if (file.format.isBlank()) getString(R.string.product_share_file_attachment, fileName)
            else getString(R.string.product_share_package_attachment, file.format, fileName)
        val message = listOfNotNull(appLabel, attachment).joinToString("\n\n")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = packageMimeType(file.format)
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, attributedShareMessage(message))
            putExtra(Intent.EXTRA_STREAM, file.uri)
            clipData = ClipData.newUri(contentResolver, fileName, file.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.product_share_chooser)).apply {
            if (Build.VERSION.SDK_INT >= 24) putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(componentName))
        })
    }

    private fun attributedShareMessage(body: String): String =
        body + "\n\n" + getString(R.string.product_share_attribution, getString(R.string.product_name))

    private fun openApp(packageName: String, activityName: String?) {
        val launch = productLaunchIntent(packageName)
        if (launch != null) {
            startActivity(launch)
        } else if (Build.VERSION.SDK_INT >= 33) {
            startIntentSender(packageManager.getLaunchIntentSenderForPackage(packageName), null, 0, 0, 0)
        } else if (activityName != null) {
            // API 30–32 can hide the target from queries. Launch the reviewed front-door component.
            startActivity(Intent(Intent.ACTION_MAIN).apply {
                setClassName(packageName, activityName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            })
        } else {
            showMessage(R.string.product_action_unavailable)
        }
    }

    private fun showMessage(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val SYSTEM_RETURN_FIRST_VISIT = "analytics_system_return_first_visit"
        const val SYSTEM_RETURN_SCREEN = "analytics_system_return_screen"
    }
}


/** Open an Android-owned permission screen, falling back to Settings on devices without it. */
internal fun launchFileAccessSettings(
    packageName: String,
    launch: (Intent) -> Unit,
    showManualInstructions: () -> Unit,
) {
    val packageUri = Uri.fromParts("package", packageName, null)
    fun tryLaunch(intent: Intent): Boolean = try {
        launch(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    if (tryLaunch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)) ||
        tryLaunch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    ) return

    showManualInstructions()
    if (!tryLaunch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))) {
        tryLaunch(Intent(Settings.ACTION_SETTINGS))
    }
}


/** Use the TV's document picker or a compatible file-manager picker, with user-selected read grants. */
internal fun launchTvPackagePicker(launch: (Intent) -> Unit): Boolean {
    val downloads = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
    fun picker(action: String): Intent = Intent(action).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        if (Build.VERSION.SDK_INT >= 26) putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloads)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (action == Intent.ACTION_OPEN_DOCUMENT) addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    }

    for (action in listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT)) {
        try {
            launch(picker(action))
            return true
        } catch (_: ActivityNotFoundException) {
            // Some TVs have a file manager but no system document picker.
        } catch (_: SecurityException) {
            // A vendor can restrict one picker; try the other supported intent.
        }
    }
    return false
}

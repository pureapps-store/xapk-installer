package app.pwhs.universalinstaller.state

import android.app.ActivityManager
import android.app.Application
import android.content.ContentResolver
import android.content.Intent
import android.content.Context
import app.pwhs.universalinstaller.presentation.product.TransferFile
import app.pwhs.universalinstaller.transfer.WifiTransfer
import app.pwhs.universalinstaller.transfer.validOffer
import app.pwhs.universalinstaller.transfer.receivedUris
import app.pwhs.core.install.isTelevisionDevice
import app.pwhs.universalinstaller.presentation.product.productLaunchIntent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.BidiFormatter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.app.LocaleManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.pwhs.core.install.InstallHandle
import app.pwhs.core.install.InstallProblem
import app.pwhs.core.install.InstallStatus
import app.pwhs.core.install.InstallUpdate
import app.pwhs.core.install.InstalledRelation
import app.pwhs.core.install.MAX_SELECTED_APKS
import app.pwhs.core.install.PackageInspectionException
import app.pwhs.core.install.SdkCompatibilityIssue
import app.pwhs.core.install.AbiCompatibilityIssue
import app.pwhs.core.install.PackageFormat
import app.pwhs.core.install.PackageInspectionPreview
import app.pwhs.core.install.PackageInspector
import app.pwhs.core.install.PackagePlan
import app.pwhs.core.install.PackageProblem
import app.pwhs.core.install.SystemInstallGateway
import app.pwhs.core.install.apkSignerFingerprints
import app.pwhs.core.install.packageBundleFormats
import app.pwhs.core.install.packageFileFormat
import app.pwhs.core.install.DevicePackagePreview
import app.pwhs.core.install.readDevicePackagePreview
import app.pwhs.core.install.safeDisplayFileName
import app.pwhs.universalinstaller.analytics.AnalyticsDuration
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsFormat
import app.pwhs.universalinstaller.analytics.AnalyticsOutcome
import app.pwhs.universalinstaller.analytics.AnalyticsSize
import app.pwhs.universalinstaller.analytics.AnalyticsReason
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.AnalyticsSource
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import app.pwhs.universalinstaller.BuildConfig
import app.pwhs.universalinstaller.R
import android.provider.DocumentsContract
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.HomeStorage
import app.pwhs.universalinstaller.presentation.product.StorageSummary
import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
import app.pwhs.universalinstaller.presentation.product.DeviceAccess
import app.pwhs.universalinstaller.presentation.product.FileTypeFilter
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductAssets
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.ProductHistoryEntry
import app.pwhs.universalinstaller.presentation.product.ProductLink
import app.pwhs.universalinstaller.presentation.product.ProductOutcome
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.isTopLevel
import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.presentation.product.ProductRelation
import app.pwhs.universalinstaller.presentation.product.ProductResult
import app.pwhs.universalinstaller.presentation.product.ProductReview
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.newestPackageFirst
import app.pwhs.universalinstaller.presentation.product.ProductTheme
import app.pwhs.universalinstaller.presentation.product.encodeHistoryIcon
import app.pwhs.universalinstaller.updates.createPublishedUpdateCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipFile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal sealed interface ProductEffect {
    data object ChooseDocument : ProductEffect
    data object ChooseTransferDocument : ProductEffect
    data object RequestDeviceAccess : ProductEffect
    data object ChooseFolder : ProductEffect
    data object InstallSettings : ProductEffect
    data object SecuritySettings : ProductEffect
    data object LeaveInstaller : ProductEffect
    data object ExitApp : ProductEffect
    data class OpenPlayStore(val packageName: String? = null) : ProductEffect
    data object ShareApp : ProductEffect
    data object EmailFeedback : ProductEffect
    data class SharePlayStoreLink(val packageName: String, val appLabel: String) : ProductEffect
    data class Share(val uri: Uri, val format: String, val fileName: String, val appLabel: String? = null) : ProductEffect
    data object ShareFileUnavailable : ProductEffect
    data object ReinstallComplete : ProductEffect
    data class Export(val file: SelectedFile) : ProductEffect
    data class OpenLink(val uri: Uri, val closeTermsOnReturn: Boolean = false) : ProductEffect
    data class OpenApp(val packageName: String, val activityName: String?) : ProductEffect
    data class UninstallApp(val packageName: String) : ProductEffect
    data object FileLocationUnavailable : ProductEffect
    data object RefreshFailed : ProductEffect
    data class GrantFileDeletion(val document: Uri) : ProductEffect
    data class CopyDiagnostic(val diagnostic: String) : ProductEffect
}

internal class ProductViewModel @JvmOverloads constructor(
    private val app: Application,
    private val savedState: SavedStateHandle,
    private val appsIndex: DeviceAppsIndex = DeviceAppsIndex(File(app.noBackupFilesDir, "device-apps-index.json")),
    private val queryInstalledPackage: (String, Int) -> PackageInfo? = { name, flags ->
        app.packageManager.getPackageInfo(name, flags)
    },
    private val readArchivePreview: (File, File?, () -> Unit) -> DevicePackagePreview? = ::readDevicePackagePreview,
) : AndroidViewModel(app) {
    private enum class Destination {
        Home, Apks, Files, History, Settings, Help, Licenses, Terms, Privacy, Transfer;

        val isLibrary get() = this == Apks || this == Files
    }

    private enum class FileRequest { Review, Install }

    private data class PendingFileDeletion(val file: ProductFile, val source: Uri, val document: Uri)

    private val inspector = PackageInspector(app)
    private val gateway = SystemInstallGateway(app)
    val updates = createPublishedUpdateCoordinator(app)
    private val ownSignerFingerprints by lazy {
        installedPackageInfo(app.packageName, signingInfoFlag)?.apkSignerFingerprints().orEmpty().toSet()
    }
    private val journal = InstallerJournal(app)
    private val archiveIcons = PackageIconCache(File(app.cacheDir, "archive-icons"))
    private val installedIcons = PackageIconCache(File(app.cacheDir, "installed-icons"), maxPixels = 96, maxEntries = 256)
    private val resolver = app.contentResolver

    private val mutablePage = MutableStateFlow<ProductPage>(ProductPage.Home())
    val page = mutablePage.asStateFlow()
    val transfer = WifiTransfer(app, viewModelScope)
    private var transferSource: Uri? = null
    private var transferFile: TransferFile? = null
    private val mutableFinishingUninstall = MutableStateFlow(false)
    val finishingUninstall = mutableFinishingUninstall.asStateFlow()
    private val picker = PackagePickerSession(app, viewModelScope)
    val pickerPage = picker.page
    private val mutableTheme = MutableStateFlow<ProductTheme?>(null)
    val theme = mutableTheme.asStateFlow()
    private val pendingEffects = Channel<ProductEffect>(Channel.BUFFERED)
    val effects = pendingEffects.receiveAsFlow()

    private val links = listOfNotNull(
        app.getString(R.string.product_privacy_url).takeIf(String::isNotBlank)
            ?.let { ProductLink.Privacy to it.toUri() },
        app.getString(R.string.product_source_url).takeIf(String::isNotBlank)
            ?.let { ProductLink.Source to it.toUri() },
        app.getString(R.string.product_support_email).takeIf(String::isNotBlank)
            ?.let { ProductLink.Support to Uri.fromParts("mailto", it, null) },
    ).toMap()

    private var snapshot = JournalState()
    val analytics = ProductAnalytics.get(app)
    private val visit = AnalyticsVisit()
    private val startupComplete = MutableStateFlow(false)
    val initialized = startupComplete.asStateFlow()
    private val mutableLaunchContentReady = MutableStateFlow(false)
    val launchContentReady = mutableLaunchContentReady.asStateFlow()
    private val ready get() = startupComplete.value
    private var busy = false
    // Identifies the package check that holds [busy], so one cancelled by Back cannot release a later one.
    private var busyInspection: Any? = null
    private var pendingFileDeletion: PendingFileDeletion? = null
    private var unknownSession = false
    private val temporaryReadGrants = mutableSetOf<String>()
    private var persistedReadGrants = emptySet<String>()
    private var receivedDownloads = emptySet<String>()
    private val route = savedState.get<ArrayList<String>>(ROUTE)?.mapNotNull { name ->
        Destination.entries.find { it.name == name }
    }?.takeIf { it.firstOrNull() == Destination.Home }?.toMutableList() ?: mutableListOf(Destination.Home)
    private val destination get() = route.last()
    private data class InspectionMeasurement(val epoch: Long, val source: AnalyticsSource, val startedAt: Long)
    private data class ManualDeviceRefresh(val startedAt: TimeMark, val knownFiles: Set<String>)
    private var inspectionMeasurement: InspectionMeasurement? = null
    private var work: Job? = null
    private var preparingInstalledShare: Job? = null
    private var deviceScan: Job? = null
    private var scanningSharedStorage = false
    private val devicePreviewDispatcher = Dispatchers.IO.limitedParallelism(
        if ((app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true ||
            Runtime.getRuntime().availableProcessors() <= 4
        ) 1 else 2,
    )
    private var manualDeviceRefresh: ManualDeviceRefresh? = null
    private var completedDeviceRefreshes = 0
    private val completedLibraryUninstalls = mutableMapOf<Destination, Int>()
    private var newDeviceFileIds = emptySet<String>()
    private var deviceFiles = emptyMap<String, ProductFile>()
    private var pendingDeviceFiles = emptyMap<String, ProductFile>()
    private val listedDeviceFiles get() = pendingDeviceFiles.ifEmpty { deviceFiles }
    private var initialAppsScanComplete = false
    private var archiveSplitRequirementsIndexed = false
    // Discovery may finish before the optional package previews. Resume interrupted work on return.
    private var pendingArchiveInspection = false
    private var installedPackages: Map<String, InstalledAppPreview>? = null
    private var launcherApps = emptyList<ProductFile>()
    private var launcherScanLocales: String? = null
    private var pendingLauncherInspection = false
    private data class InstalledStorage(val summary: StorageSummary, val largest: ProductFile?)
    private var startupInstalledStorage: InstalledStorage? = null
    private var sessionObserver: Job? = null
    private var plan: PackagePlan? = null
    private var installDeferredArchive: ((ProductReview, Boolean) -> Unit)? = null
    private data class CachedReview(val plan: PackagePlan, val fileId: String, val configuration: String)
    private val cachedReviews = linkedMapOf<Uri, CachedReview>()
    private var latestSources = emptyList<Uri>()
    private val latestSource get() = latestSources.singleOrNull()
    private var latestFileName: String? = null
    private var latestRecord: HistoryRecord? = null
    private var returnToFolder = false
    private var handle: InstallHandle? = null
    private var installStatus: InstallStatus? = null
    private var driveSession = false
    private var confirmationInFlight = false
    private var leftForConfirmation = false
    private var launchingTvInstallSettings = false
    private var allowResume = false
    private var rechecking = false
    private var creatingSession = false
    private var progress: Float? = null
    private var lastDiagnostic: String? = null

    private val knownDocumentProviders = mutableMapOf<String, Boolean>()

    private val startup = viewModelScope.launch {
        val homePreload = if (destination == Destination.Home) viewModelScope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val checkActive = currentCoroutineContext()::ensureActive
            try {
                readStartupInstalledStorage(checkActive)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                null
            }
        } else null
        attempt {
            snapshot = journal.read()
            if (snapshot.resumeTvInstallPermissionSetup && snapshot.active == null && app.isTelevisionDevice()) {
                // Some TV Settings implementations discard the caller task when a permission changes.
                route.clear()
                route.addAll(listOf(Destination.Home, Destination.Apks))
                saveRoute()
            }
            mutableTheme.value = runCatching { ProductTheme.valueOf(snapshot.theme) }.getOrDefault(ProductTheme.System)
            restoreDeviceAppsIndex()
            if (homePreload != null && installedPackages == null && snapshot.active == null) {
                // Only the lightweight Home summary can hold the launch screen, and only briefly.
                startupInstalledStorage = withTimeoutOrNull(HOME_PRELOAD_TIMEOUT_MILLIS) { homePreload.await() }
                refreshAppsAfterScan()
            }
            homePreload?.cancel()
            mutableLaunchContentReady.value = true
            refreshGrants()
            receivedDownloads = withContext(Dispatchers.IO) { receivedUris(app) }
            snapshot = journal.edit { state ->
                val merged = state.consolidateFiles(::documentKey, persistedReadGrants)
                val canReadSharedFiles = DevicePackageFiles.hasAccess(app)
                merged.copy(files = merged.files.map { file ->
                    val source = file.uri.toUri()
                    val sharedFile = if (canReadSharedFiles && file.sharedFileUri == null &&
                        (isMediaLocationSource(source) || source.authority == EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY)
                    ) DevicePackageFiles.resolveDirectoryFile(app, source) else null
                    file.copy(
                        sourceLabel = file.sourceLabel ?: documentSourceLabel(source),
                        sharedFileUri = sharedFile?.let { DevicePackageFiles.uri(app, it).toString() } ?: file.sharedFileUri,
                    )
                })
            }
            reconcileReadGrants()
            restoreSession()
            startupComplete.value = true
            val activeId = snapshot.active?.stageId?.let(UUID::fromString)
            val keep = listOfNotNull(activeId, plan?.operationId).toSet()
            if (!unknownSession) viewModelScope.launch { attempt { inspector.prune(keep) } }
        }
        homePreload?.cancel()
        if (mutableTheme.value == null) mutableTheme.value = ProductTheme.System
        mutableLaunchContentReady.value = true
    }

    fun analyticsEntry(source: AnalyticsSource) = visit.entry(source)

    fun appStopped() {
        // Ackpine owns the separate native confirmation UI for the active session.
        if (snapshot.active?.confirmationStarted != true) visit.leave()
    }

    fun screenForSystemReturn(external: Boolean): AnalyticsScreen? =
        visit.screen.takeIf { analytics.enabled.value && (external || snapshot.active?.confirmationStarted == true) }

    val firstUsageVisit get() = visit.firstVisit

    fun restoredSystemScreen(name: String?, firstVisit: Boolean) {
        if (name == null || !analytics.enabled.value) return
        AnalyticsScreen.entries.firstOrNull { it.name == name }?.let { visit.restoreSystemExcursion(it, firstVisit) }
    }

    fun visibleScreen(screen: AnalyticsScreen, enabled: Boolean) {
        visit.visible(screen, enabled, analytics::trackOpen) { analytics.track(AnalyticsEvent.SCREEN, it) }
    }

    private val currentScreen get() = visit.screen ?: (pickerPage.value ?: mutablePage.value).analyticsScreen()

    fun document(
        uri: Uri?, flags: Int, fromPicker: Boolean = false, source: AnalyticsSource = AnalyticsSource.OPEN_WITH,
        mimeType: String? = null,
    ) = documents(listOfNotNull(uri), flags, fromPicker, source, mimeType)

    fun documents(
        sources: List<Uri>, flags: Int, fromPicker: Boolean = false, source: AnalyticsSource = AnalyticsSource.OPEN_WITH,
        mimeType: String? = null,
    ) {
        val retryPicker = fromPicker && savedState.remove<Boolean>(RETRY_PICKER) == true
        val relink = if (fromPicker) savedState.remove<String>(RELINK_FILE) else null
        if (sources.isEmpty()) {
            if (fromPicker) analytics.track(AnalyticsEvent.PICKER_CANCELED, currentScreen, source = AnalyticsSource.DOCUMENT)
            return
        }
        if (sources.size > MAX_SELECTED_APKS) {
            selectionTooLarge()
            return
        }
        if (sources.any { it.scheme != ContentResolver.SCHEME_CONTENT || it.authority.isNullOrBlank() ||
                it.authority?.startsWith(BuildConfig.APPLICATION_ID) == true } ||
            flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0 || !sources.all(::hasReadGrant)
        ) {
            inaccessibleHandoff(fromPicker)
            return
        }
        viewModelScope.launch {
            startup.join()
            if (!ready || busy || snapshot.active != null || unknownSession) return@launch
            returnToFolder = fromPicker && pickerPage.value != null
            picker.close()
            if (sources.size == 1) temporaryReadGrants.add(sources.single().toString())
            val selectedFrom = if (retryPicker) AnalyticsSource.RETRY else if (fromPicker) AnalyticsSource.DOCUMENT else source
            val sourceFormat = packageFormatFromMimeType(mimeType)
            // File providers often report XAPK downloads as plain ZIP or octet-stream.
            val archivePreview = sources.singleOrNull()?.let { uri ->
                withContext(Dispatchers.IO) { documentArchivePreview(uri, sourceFormat, selectedFrom == AnalyticsSource.DOCUMENT) }
            }
            inspect(sources, flags, relink, source = selectedFrom, sourceFormat = sourceFormat, initialReview = archivePreview)
        }
    }

    /** Query the provider's file metadata without opening the archive contents. */
    private fun documentArchivePreview(uri: Uri, format: String?, includeApk: Boolean): ProductReview? {
        val (name, size) = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                        ?.let { safeDisplayFileName(cursor.getString(it)) }
                    val size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let { cursor.getLong(it).takeIf { bytes -> bytes >= 0L } }
                    name to size
                }
        }.getOrNull() ?: (null to null)
        val extension = packageFileFormat(name ?: uri.lastPathSegment.orEmpty())
        val previewFormat = when {
            format == "XAPK" || extension == "XAPK" -> "XAPK"
            includeApk && (format == "APK" || extension == "APK") -> "APK"
            else -> return null
        }
        return ProductReview(
            appLabel = name ?: app.getString(R.string.product_selected_package),
            fileName = name.orEmpty(),
            packageName = null,
            format = previewFormat,
            sizeBytes = size,
        )
    }

    fun transferDocumentSelected(uri: Uri?, flags: Int) {
        if (uri == null || destination != Destination.Transfer || mutablePage.value !is ProductPage.Transfer) return
        if (flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0) {
            picker.close()
            mutablePage.value = ProductPage.Transfer(transferFile, invalidFile = true)
            return
        }
        selectTransferDocument(uri)
    }

    private fun selectTransferDocument(uri: Uri) {
        if (destination != Destination.Transfer || mutablePage.value !is ProductPage.Transfer ||
            busy || snapshot.active != null || unknownSession) return
        picker.close()
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || !hasReadGrant(uri)) {
            mutablePage.value = ProductPage.Transfer(transferFile, invalidFile = true)
            return
        }
        val readingPage = ProductPage.Transfer(transferFile, reading = true)
        mutablePage.value = readingPage
        viewModelScope.launch {
            val selected = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                        ?.use { cursor ->
                            if (!cursor.moveToFirst()) return@use null
                            val name = safeDisplayFileName(cursor.getString(0)) ?: return@use null
                            val format = packageFileFormat(name) ?: return@use null
                            val size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                                ?.let { cursor.getLong(it).takeIf { bytes -> bytes >= 0 } }
                            if (size == null || !validOffer(name, size)) return@use null
                            TransferFile(name, format, size)
                        }
                }.getOrNull()
            }
            if (destination != Destination.Transfer || mutablePage.value !== readingPage) return@launch
            if (selected != null && hasReadGrant(uri)) {
                transferSource = uri
                transferFile = selected
                mutablePage.value = ProductPage.Transfer(selected)
            } else mutablePage.value = ProductPage.Transfer(transferFile, invalidFile = true)
        }
    }

    fun folderSelected(tree: Uri?, flags: Int) {
        viewModelScope.launch {
            startup.join()
            val requested = savedState.remove<Boolean>(TREE_REQUESTED) == true
            if (requested && tree == null) analytics.track(AnalyticsEvent.PICKER_CANCELED, currentScreen, source = AnalyticsSource.FOLDER)
            if (!requested || tree == null || busy || unknownSession || snapshot.active != null) return@launch
            if (tree.scheme != ContentResolver.SCHEME_CONTENT || tree.authority.isNullOrBlank() ||
                tree.authority?.startsWith(BuildConfig.APPLICATION_ID) == true || !androidx.core.provider.DocumentsContractCompat.isTreeUri(tree) ||
                flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0 ||
                app.checkUriPermission(tree, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED
            ) {
                picker.enter(null)
                return@launch
            }
            picker.enter(tree)
        }
    }

    fun inaccessibleHandoff(fromPicker: Boolean = false) {
        if (fromPicker) rejectSelection(ProductProblem.Unreadable, "picker_read_grant_unavailable")
        else rejectSelection(ProductProblem.SharedFileUnavailable, "share_read_grant_unavailable")
    }

    fun selectionTooLarge() = rejectSelection(PackageProblem.TOO_LARGE.toProduct(), "inspect_too_many_apks")

    private fun rejectSelection(problem: ProductProblem, diagnostic: String) {
        viewModelScope.launch {
            startup.join()
            if (!ready || busy || snapshot.active != null || unknownSession) return@launch
            returnToFolder = false
            picker.close()
            val oldPlan = plan
            plan = null
            clearReview()
            latestRecord = null
            latestSources = emptyList()
            latestFileName = null
            inspectionMeasurement = null
            analytics.track(AnalyticsEvent.SELECTION_REJECTED, AnalyticsScreen.RESULT, reason = problem.analyticsReason())
            showFailure(problem, diagnostic, retry = false, reviewFailure = true)
            oldPlan?.let { discardUnlessCached(it) }
        }
    }

    private fun requestInstallAccess(screen: AnalyticsScreen) {
        val tvSetup = screen == AnalyticsScreen.FILES && app.isTelevisionDevice()
        if (tvSetup && (launchingTvInstallSettings || savedState.get<String>(PENDING_INSTALL_SETTINGS) != null)) return
        savedState[PENDING_INSTALL_SETTINGS] = screen.name
        if (!initialAppsScanComplete && DevicePackageFiles.hasAccess(app)) scanDeviceFiles()
        if (tvSetup) {
            launchingTvInstallSettings = true
            viewModelScope.launch {
                try {
                    saveTvInstallPermissionReturn(true)
                    emit(ProductEffect.InstallSettings)
                } finally {
                    launchingTvInstallSettings = false
                }
            }
        } else emit(ProductEffect.InstallSettings)
    }

    private suspend fun saveTvInstallPermissionReturn(pending: Boolean) {
        try {
            snapshot = journal.edit { state ->
                // A previously completed setup can reopen after access was revoked.
                // Keep the permission controls mounted until Show APKs is pressed again.
                state.copy(
                    resumeTvInstallPermissionSetup = pending,
                    appsPermissionSetupComplete = !pending && state.appsPermissionSetupComplete,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed optional resume write must not prevent the user from opening Android settings.
        }
    }

    private suspend fun recordInstallSettingsReturn() {
        if (launchingTvInstallSettings) return
        // A foreground callback may arrive before Settings has fully finished. Keep the
        // recovery route until the user completes setup or deliberately leaves the page.
        if (snapshot.resumeTvInstallPermissionSetup && snapshot.appsPermissionSetupComplete && canInstall()) {
            saveTvInstallPermissionReturn(false)
        }
        val origin = savedState.remove<String>(PENDING_INSTALL_SETTINGS) ?: return
        val screen = AnalyticsScreen.entries.firstOrNull { it.name == origin } ?: return
        analytics.track(AnalyticsEvent.PERMISSION_RETURNED, screen,
            outcome = if (canInstall()) AnalyticsOutcome.GRANTED else AnalyticsOutcome.DENIED)
    }

    fun onBackground() {
        if (snapshot.active != null) leftForConfirmation = true
        // Keep using the file access already granted while Android shows the install permission.
        if (savedState.get<String>(PENDING_INSTALL_SETTINGS) == null || !DevicePackageFiles.hasAccess(app)) {
            cancelDeviceScan()
        }
    }

    fun onTermsBrowserOpened() {
        if (mutablePage.value is ProductPage.Terms) savedState[RETURN_FROM_TERMS_BROWSER] = true
    }

    fun onForeground(activityResumed: Boolean = false) {
        viewModelScope.launch { refreshForeground(activityResumed) }
    }

    private suspend fun refreshForeground(activityResumed: Boolean = false) {
        startup.join()
        if (!ready) return
        if (activityResumed && savedState.remove<Boolean>(RETURN_FROM_TERMS_BROWSER) == true &&
            mutablePage.value is ProductPage.Terms
        ) {
            back()
        }
        recordInstallSettingsReturn()
        // Returning from the TV installer does not change document grants. Avoid a
        // synchronous provider call while Android is committing the package.
        val confirmingOnTv = mutablePage.value is ProductPage.Progress &&
            snapshot.active?.confirmationStarted == true && app.isTelevisionDevice()
        if (!confirmingOnTv) refreshGrants()
        val current = mutablePage.value
        if ((current !is ProductPage.Review || !current.inspecting) && current !is ProductPage.Progress &&
            (DevicePackageFiles.enabled || destination.isLibrary || destination == Destination.Home)
        ) scanDeviceFiles()
        val folder = pickerPage.value?.takeIf { it.sharedStorage }?.folder
        if (folder != null && folder.needsDeviceAccess == DevicePackageFiles.hasAccess(app)) picker.refresh()
        when (current) {
            is ProductPage.Review -> {
                val review = current.packageReview
                if (review.installedOnly && review.packageName?.let(::installedApplication) == null) showDestination()
                else plan?.let { showReview(it, installedRelation = inspector.installedRelation(it)) }
            }
            is ProductPage.Progress -> if (leftForConfirmation && !unknownSession) {
                leftForConfirmation = false
                allowResume = true
                showProgress()
            }
            is ProductPage.Files, is ProductPage.Home, is ProductPage.History -> showDestination()
            else -> Unit
        }
    }

    fun beginUninstallConfirmation(packageName: String): Boolean {
        if (savedState.get<String>(UNINSTALL_TARGET) != null || mutableFinishingUninstall.value) return false
        val review = (mutablePage.value as? ProductPage.Review)?.packageReview?.takeIf { it.packageName == packageName }
        val preview = installedPackages?.get(packageName)
        val launcher = launcherApps.firstOrNull { it.packageName == packageName }
        val installed = installedPackageInfo(packageName, flags = signingInfoFlag)
        val application = installed?.applicationInfo
        if (application?.isSystemApp() == true || review?.systemApp == true ||
            preview?.systemApp == true || launcher?.systemApp == true
        ) return false
        val label = review?.installedAppLabel ?: preview?.label ?: launcher?.installedAppLabel
            ?: application?.let(::loadInstalledLabel) ?: review?.appLabel ?: packageName
        val icon = review?.icon ?: preview?.icon ?: launcher?.installedIcon ?: application?.let(::loadInstalledIcon)
        val version = installed?.let { safeDisplayFileName(it.versionName) ?: PackageInfoCompat.getLongVersionCode(it).toString() }
        savedState[UNINSTALL_DETAILS] = Bundle().apply {
            putString("id", UUID.randomUUID().toString())
            putString("label", label)
            putLong("startedAt", System.currentTimeMillis())
            putString("version", version)
            putString("iconPng", encodeHistoryIcon(icon))
            putStringArrayList("signers", ArrayList(installed?.apkSignerFingerprints().orEmpty()))
            putInt("minSdk", application?.supportedMinSdk() ?: 0)
            putLong("firstInstalledAt", installed?.firstInstallTime ?: 0L)
        }
        savedState[UNINSTALL_TARGET] = packageName
        return true
    }

    fun uninstallConfirmationFinished(succeeded: Boolean) {
        val packageName = savedState.remove<String>(UNINSTALL_TARGET)
        val details = savedState.remove<Bundle>(UNINSTALL_DETAILS)
        if (!succeeded || packageName == null) {
            onForeground()
            return
        }
        val endedAt = System.currentTimeMillis()
        mutableFinishingUninstall.value = true
        viewModelScope.launch {
            val shownAt = TimeSource.Monotonic.markNow()
            try {
                startup.join()
                val removed = withContext(Dispatchers.IO) { installedApplication(packageName) == null }
                cancelDeviceScan()
                if (removed) {
                    installedPackages = installedPackages?.minus(packageName)
                    launcherApps = launcherApps.filterNot { it.packageName == packageName }
                    recordUninstalledApp(packageName, details, endedAt)
                }
                refreshForeground()
                delay(750.milliseconds - shownAt.elapsedNow())
                if (removed && app.isTelevisionDevice() && destination.isLibrary && !returnToFolder) {
                    completedLibraryUninstalls[destination] = (completedLibraryUninstalls[destination] ?: 0) + 1
                    if (mutablePage.value is ProductPage.Review || mutablePage.value is ProductPage.Result) back()
                    else showDestination()
                }
            } finally {
                mutableFinishingUninstall.value = false
            }
        }
    }

    private suspend fun recordUninstalledApp(packageName: String, details: Bundle?, endedAt: Long) {
        val operation = Operation(
            id = details?.getString("id") ?: UUID.randomUUID().toString(),
            fileId = null, label = details?.getString("label") ?: packageName, packageName = packageName,
            selectedSplits = emptyList(), expansionRequired = false,
            startedAt = details?.getLong("startedAt", endedAt) ?: endedAt,
            version = details?.getString("version"),
        )
        val record = HistoryRecord(operation, endedAt, Outcome.Uninstalled, iconPng = details?.getString("iconPng"))
        val knownInstall = KnownAppInstall(
            packageName, details?.getStringArrayList("signers").orEmpty(),
            details?.getInt("minSdk")?.takeIf { it > 0 },
            details?.getLong("firstInstalledAt")?.takeIf { it > 0 },
        )
        try {
            snapshot = journal.edit { it.appendHistory(record).rememberAppInstall(knownInstall) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            setFeedback(R.string.state_uninstall_history_failed)
        }
    }

    private suspend fun rememberViewedInstall(install: KnownAppInstall) {
        if (snapshot.rememberAppInstall(install) === snapshot) return
        try {
            snapshot = journal.edit { it.rememberAppInstall(install) }
        } catch (_: IOException) {
            // Details remain readable if saving the local record fails.
        }
    }

    fun action(action: ProductAction) {
        if (!ready && action !is ProductAction.SelectTab &&
            action !in setOf(ProductAction.Back, ProductAction.CloseDirectory, ProductAction.ChooseFile,
                ProductAction.ChooseFolder, ProductAction.BrowseDirectory, ProductAction.SelectInstallerFromHome,
                ProductAction.ShowFiles, ProductAction.ShowHelp)
        ) return
        val filesPage = mutablePage.value as? ProductPage.Files
        if (filesPage?.showsLoadingIndicator == true && action != ProductAction.Back && action != ProductAction.CloseDirectory &&
            !(filesPage.initialScanInProgress && action is ProductAction.SelectTab) &&
            !(filesPage.canBrowseEarlyOnTv && app.isTelevisionDevice())
        ) return
        when (action) {
            ProductAction.ChooseTransferFile -> {
                if ((mutablePage.value as? ProductPage.Transfer)?.reading == false && pickerPage.value == null &&
                    !busy && snapshot.active == null && !unknownSession && !app.isTelevisionDevice()) {
                    openPackageDirectory()
                }
            }
            ProductAction.SendTransferFile -> {
                val current = mutablePage.value as? ProductPage.Transfer ?: return
                val source = transferSource ?: return
                val selected = current.file ?: return
                if (!current.reading && !current.invalidFile && pickerPage.value == null && !busy &&
                    snapshot.active == null && !unknownSession && !app.isTelevisionDevice() &&
                    hasReadGrant(source)) transfer.send(source, selected)
            }
            is ProductAction.SelectTv -> if (mutablePage.value is ProductPage.Transfer) transfer.select(action.tv)
            is ProductAction.AnswerTransfer -> if (mutablePage.value is ProductPage.Transfer) transfer.answer(action.accepted)
            ProductAction.ResetTransfer -> if (mutablePage.value is ProductPage.Transfer) transfer.restart()
            ProductAction.SendAnotherFile -> {
                val current = mutablePage.value as? ProductPage.Transfer ?: return
                if (app.isTelevisionDevice() || current.reading || pickerPage.value != null) return
                transferSource = null
                transferFile = null
                mutablePage.value = ProductPage.Transfer()
                transfer.restart()
            }
            ProductAction.ReviewReceived -> {
                if (mutablePage.value !is ProductPage.Transfer || busy || snapshot.active != null || unknownSession) return
                val received = transfer.state.value
                val uri = received.received ?: return
                receivedDownloads = receivedUris(app)
                inspect(uri, source = AnalyticsSource.SHARE, initialReview = ProductReview(
                    appLabel = received.name, fileName = received.name, packageName = null,
                    format = packageFileFormat(received.name).orEmpty(), sizeBytes = received.bytes,
                ))
            }
            ProductAction.RequestDeviceAccess -> if ((mutablePage.value as? ProductPage.Files)?.deviceAccess == DeviceAccess.NeedsPermission ||
                pickerPage.value?.folder?.needsDeviceAccess == true
            ) {
                emit(ProductEffect.RequestDeviceAccess)
            }
            ProductAction.RequestInstallAccess -> if ((mutablePage.value as? ProductPage.Files)?.tab == ProductTab.Apks &&
                !canInstall()
            ) {
                requestInstallAccess(AnalyticsScreen.FILES)
            }
            ProductAction.ShowAppsAfterPermissions -> {
                val page = mutablePage.value as? ProductPage.Files
                if (page?.showPermissionSetup == true && page.permissionsGranted && canInstall() &&
                    (!DevicePackageFiles.enabled || DevicePackageFiles.hasAccess(app))
                ) {
                    changeJournal(transform = { it.copy(appsPermissionSetupComplete = true, resumeTvInstallPermissionSetup = false) })
                }
            }
            ProductAction.RefreshDeviceFiles -> if ((mutablePage.value as? ProductPage.Files)?.showPermissionSetup == false) {
                refreshDeviceFiles(manual = true)
            }
            ProductAction.ChooseFile -> viewModelScope.launch {
                startup.join()
                if (ready && !busy && snapshot.active == null && !unknownSession) {
                    if (destination == Destination.Transfer && mutablePage.value is ProductPage.Transfer) {
                        if (!app.isTelevisionDevice()) emit(ProductEffect.ChooseTransferDocument)
                    } else {
                        val unreadable = (mutablePage.value as? ProductPage.Result)?.result?.problem == ProductProblem.Unreadable
                        chooseDocument(if (unreadable) snapshot.files.find { it.uri == latestSource?.toString() }?.id else null)
                    }
                }
            }
            ProductAction.ChooseFolder, ProductAction.ChangeFolder -> viewModelScope.launch {
                startup.join()
                if (ready && !busy && snapshot.active == null && !unknownSession) {
                    when {
                        action == ProductAction.ChangeFolder && pickerPage.value?.sharedStorage == true -> picker.showStorageLocations()
                        action == ProductAction.ChooseFolder && picker.hasTree -> picker.open()
                        else -> chooseFolder()
                    }
                }
            }
            ProductAction.BrowseDirectory -> viewModelScope.launch {
                startup.join()
                if (ready && !busy && snapshot.active == null && !unknownSession) {
                    openPackageDirectory()
                }
            }
            is ProductAction.EnterDirectory -> picker.enterDirectory(action.id)
            is ProductAction.OpenDirectoryBreadcrumb -> picker.openBreadcrumb(action.index)
            ProductAction.CloseDirectory -> picker.close()
            ProductAction.RefreshFolder -> if (pickerPage.value != null) {
                if (picker.hasTree || picker.isSharedStorage) picker.refresh() else chooseFolder()
            }
            is ProductAction.ChooseFolderFile -> picker.selectedUri(action.documentId)?.let { uri ->
                if (busy || snapshot.active != null || unknownSession) return
                if (destination == Destination.Transfer && mutablePage.value is ProductPage.Transfer) {
                    if (!app.isTelevisionDevice()) selectTransferDocument(uri)
                    return
                }
                // Use this selected child's temporary read access. Never persist a tree grant.
                val folder = pickerPage.value?.folder
                val preview = listedDeviceFiles[uri.toString()]?.let(::fileReviewPreview)
                    ?: folder?.files?.firstOrNull { it.id == action.documentId }?.let { file ->
                        ProductReview(file.name, file.name, null, file.format, file.sizeBytes, fileLocation = folder.label)
                    }
                if (mutablePage.value is ProductPage.Review) back()
                returnToFolder = true
                picker.close()
                if (!DevicePackageFiles.owns(app, uri)) temporaryReadGrants.add(uri.toString())
                inspect(uri, sourceLabel = folder?.label, source = AnalyticsSource.FOLDER, initialReview = preview)
            }
            ProductAction.Back -> if (pickerPage.value != null) picker.back() else back()
            ProductAction.Done -> back()
            ProductAction.SelectInstallerFromHome -> viewModelScope.launch {
                startup.join()
                if (ready && mutablePage.value is ProductPage.Home && !busy && snapshot.active == null && !unknownSession) {
                    selectTab(ProductTab.Apks)
                    // The Play build can access individual documents the user selects.
                    if (!DevicePackageFiles.enabled) chooseDocument()
                }
            }
            is ProductAction.SelectTab -> viewModelScope.launch {
                startup.join()
                if (ready) selectTab(action.tab)
            }
            ProductAction.ShowFiles -> viewModelScope.launch {
                startup.join()
                if (ready) navigate(Destination.Files)
            }
            ProductAction.ShowHistory -> navigate(Destination.History)
            ProductAction.ShowSettings -> navigate(Destination.Settings)
            ProductAction.EmailFeedback -> if (mutablePage.value is ProductPage.Settings) emit(ProductEffect.EmailFeedback)
            ProductAction.ShowHelp -> viewModelScope.launch {
                startup.join()
                // A restored install can replace the initial Home page while the journal loads.
                if (ready && (mutablePage.value is ProductPage.Home || mutablePage.value is ProductPage.Settings)) {
                    navigate(Destination.Help)
                }
            }
            ProductAction.ShowLicenses -> navigate(Destination.Licenses)
            ProductAction.ShowTerms -> if (mutablePage.value is ProductPage.Settings) navigate(Destination.Terms)
            ProductAction.LeaveTermsForWebsite -> if (mutablePage.value is ProductPage.Terms &&
                savedState.get<Boolean>(RETURN_FROM_TERMS_BROWSER) != true
            ) {
                emit(ProductEffect.OpenLink("https://pureapps.com/".toUri(), closeTermsOnReturn = true))
            }
            is ProductAction.OpenLegalLink -> if (mutablePage.value is ProductPage.Terms || mutablePage.value is ProductPage.Privacy) {
                emit(ProductEffect.OpenLink(action.uri))
            }
            is ProductAction.OpenFile -> openFile(action.id)
            is ProductAction.InstallFile -> requestFileInstall(action.id)
            is ProductAction.ShareFile -> shareFile(action.id)
            ProductAction.ShareReviewedFile -> shareReviewedFile()
            ProductAction.ViewOnPlayStore -> {
                val review = (mutablePage.value as? ProductPage.Review)?.packageReview ?: return
                val packageName = review.packageName
                if (!review.systemApp && !packageName.isNullOrBlank()) {
                    emit(ProductEffect.OpenPlayStore(packageName))
                }
            }
            is ProductAction.ExportFile -> withFile(action.id) { emit(ProductEffect.Export(it)) }
            is ProductAction.RemoveFile -> removeFile(action.id)
            is ProductAction.DeleteFile -> deleteFile(action)
            is ProductAction.Retry -> retry(action.historyId)
            ProductAction.Install, ProductAction.OpenReviewedApp, ProductAction.UninstallReviewedApp -> requestReviewedAction(action)
            ProductAction.InstallWithoutData -> {
                val review = mutablePage.value as? ProductPage.Review
                if (review?.awaitingArchiveInstall == true && review.packageReview.assets == ProductAssets.Unsupported) {
                    installDeferredArchive?.invoke(review.packageReview, true)
                } else {
                    startInstall(acceptIncompleteData = true)
                }
            }
            ProductAction.OpenFileLocation -> openReviewFileLocation()
            ProductAction.OpenSecuritySettings -> if (Build.VERSION.SDK_INT < 26 &&
                (mutablePage.value as? ProductPage.Result)?.result?.problem == ProductProblem.LegacyBlocked
            ) emit(ProductEffect.SecuritySettings)
            is ProductAction.OpenHistorySecuritySettings -> if (Build.VERSION.SDK_INT < 26 &&
                mutablePage.value is ProductPage.History && snapshot.history.any {
                    it.operation.id == action.historyId && it.failureProblem == ProductProblem.LegacyBlocked.name
                }
            ) emit(ProductEffect.SecuritySettings)
            ProductAction.LeaveInstaller -> if (unknownSession) emit(ProductEffect.LeaveInstaller)
            ProductAction.ExitApp -> if (mutablePage.value.isTopLevel && pickerPage.value == null && snapshot.active == null) {
                if (snapshot.resumeTvInstallPermissionSetup) viewModelScope.launch {
                    saveTvInstallPermissionReturn(false)
                    emit(ProductEffect.ExitApp)
                } else emit(ProductEffect.ExitApp)
            }
            ProductAction.ResumeConfirmation -> resumeSession()
            ProductAction.Cancel -> cancel()
            ProductAction.OpenInstalledApp -> latestRecord?.takeIf { it.outcome == Outcome.Installed }
                ?.operation?.let { emit(ProductEffect.OpenApp(it.packageName, it.launchActivity)) }
            ProductAction.ClearHistory -> changeJournal(transform = { it.copy(history = emptyList(), knownAppInstalls = emptyList()) },
                after = { analytics.track(AnalyticsEvent.HISTORY_CLEARED, AnalyticsScreen.HISTORY) })
            is ProductAction.SetFileTypeFilter -> {
                val files = mutablePage.value as? ProductPage.Files ?: return
                if (files.tab == ProductTab.Apks && files.typeFilter != action.filter) {
                    changeJournal(transform = { it.copy(appsFormatFilter = action.filter.format) })
                }
            }
            is ProductAction.SetTheme -> changeJournal(transform = { it.copy(theme = action.mode.name) })
            is ProductAction.SetShowInstalledApps -> changeJournal(transform = { it.copy(hideInstalledApps = !action.show) })
            is ProductAction.SetShowSystemApps -> changeJournal(
                transform = { it.copy(showSystemApps = action.show) },
                after = {
                    cancelDeviceScan()
                    scanDeviceFiles()
                },
            )
            is ProductAction.OpenLink -> links[action.link]?.let { uri ->
                if (action.link == ProductLink.Privacy && app.isTelevisionDevice() &&
                    mutablePage.value is ProductPage.Settings
                ) {
                    navigate(Destination.Privacy)
                } else {
                    emit(ProductEffect.OpenLink(uri))
                }
            }
            ProductAction.RateApp -> emit(ProductEffect.OpenPlayStore())
            ProductAction.ShareApp -> emit(ProductEffect.ShareApp)
            ProductAction.CopyDiagnostic -> lastDiagnostic?.let { emit(ProductEffect.CopyDiagnostic(it)) }
            ProductAction.DismissHomeInstructions -> if (mutablePage.value is ProductPage.Home && !snapshot.homeInstructionsDismissed) {
                changeJournal(transform = { it.copy(homeInstructionsDismissed = true) })
            }
            ProductAction.DismissFeedback -> {
                savedState.remove<String>(FEEDBACK)
                refreshLibrary()
            }
        }
    }

    private fun openPackageDirectory() {
        when {
            DevicePackageFiles.enabled -> picker.openSharedStorage()
            picker.hasTree -> picker.openGrantedFolder()
            app.isTelevisionDevice() -> chooseDocument()
            else -> chooseFolder()
        }
    }

    private fun chooseFolder() {
        savedState[TREE_REQUESTED] = true
        emit(ProductEffect.ChooseFolder)
    }

    private fun chooseDocument(relinkFileId: String? = null, retrying: Boolean = false) {
        savedState[RETRY_PICKER] = retrying
        savedState[RELINK_FILE] = relinkFileId
        emit(ProductEffect.ChooseDocument)
    }

    fun beginExport(file: SelectedFile) {
        savedState[EXPORT_FILE] = file.id
    }

    fun exportResult(destination: Uri?) {
        val id = savedState.remove<String>(EXPORT_FILE)
        if (destination == null || id == null) return
        viewModelScope.launch {
            startup.join()
            val file = snapshot.files.firstOrNull { it.id == id } ?: return@launch
            export(file, destination)
        }
    }

    private fun export(file: SelectedFile, destination: Uri) {
        if (destination.scheme != ContentResolver.SCHEME_CONTENT) return
        viewModelScope.launch {
            try {
                val outputName = withContext(Dispatchers.IO) {
                    val source = file.uri.toUri()
                    require(documentKey(source.toString()) != documentKey(destination.toString()))
                    resolver.openInputStream(source)?.use { input ->
                        resolver.openOutputStream(destination, "wt")?.use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > file.bytes) throw IOException("Selected file changed")
                                output.write(buffer, 0, count)
                            }
                            if (total != file.bytes) throw IOException("Selected file changed")
                        } ?: throw IOException("Destination unavailable")
                    } ?: throw IOException("Source unavailable")
                    val name = runCatching {
                        resolver.query(destination, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                            if (it.moveToFirst()) it.getString(0) else null
                        }
                    }.getOrNull()
                    safeDisplayFileName(name) ?: file.filename
                }
                analytics.track(AnalyticsEvent.FILE_EXPORTED, currentScreen, file.format.analyticsFormat())
                setFeedback(R.string.state_exported, outputName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setFeedback(R.string.state_export_failed, file.filename)
            }
        }
    }

    private fun inspect(
        uri: Uri, flags: Int = 0, relinkFileId: String? = null, sourceLabel: String? = null,
        restoringReview: Boolean = false,
        source: AnalyticsSource = AnalyticsSource.LIBRARY,
        request: FileRequest = FileRequest.Review,
        initialReview: ProductReview? = null,
        alternateArchive: Boolean = false,
        expectedSourceRevision: String? = null,
        acceptIncompleteData: Boolean = false,
    ) = inspect(listOf(uri), flags, relinkFileId, sourceLabel, restoringReview, source, request, initialReview,
        alternateArchive, expectedSourceRevision = expectedSourceRevision, acceptIncompleteData = acceptIncompleteData)

    private fun inspect(
        sources: List<Uri>, flags: Int = 0, relinkFileId: String? = null, sourceLabel: String? = null,
        restoringReview: Boolean = false,
        source: AnalyticsSource = AnalyticsSource.LIBRARY,
        request: FileRequest = FileRequest.Review,
        initialReview: ProductReview? = null,
        alternateArchive: Boolean = false,
        sourceFormat: String? = null,
        expectedSourceRevision: String? = null,
        acceptIncompleteData: Boolean = false,
    ) {
        if (busy || snapshot.active != null || unknownSession) return
        manualDeviceRefresh = null
        latestSources = sources
        val uri = sources.singleOrNull()
        val key = uri?.let { documentKey(it.toString()) }
        val previous = if (key == null) null else snapshot.files.firstOrNull { documentKey(it.uri) == key }
        latestFileName = if (uri == null) app.getString(R.string.state_selected_apks, sources.size)
            else initialReview?.fileName ?: previous?.filename
        latestRecord = null
        lastDiagnostic = null
        val previewName = latestFileName?.takeIf { uri != null }
        val preview = initialReview ?: ProductReview(
            appLabel = previewName ?: app.getString(R.string.product_selected_package),
            fileName = previewName.orEmpty(),
            packageName = previous?.let(::savedPackageName),
            format = if (uri == null) "APK SET" else previous?.format?.replace('_', ' ') ?: sourceFormat.orEmpty(),
            sizeBytes = previous?.bytes,
            version = previous?.version,
            minSdk = previous?.minSdk,
            addedAtMillis = previous?.addedAtMillis,
            modifiedAtMillis = previous?.modifiedAtMillis,
            fileLocation = sourceLabel ?: previous?.sourceLabel,
        )
        val systemApp = preview.systemApp || preview.packageName?.let(::isInstalledSystemApp) == true
        val canShare = !systemApp && uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT &&
            (preview.canShare || hasReadGrant(uri))
        val directory = when {
            uri != null && DevicePackageFiles.owns(app, uri) ->
                reviewFileDirectory(uri) ?: previous?.archiveDetails?.location ?: preview.fileLocation
            uri != null && isMediaLocationSource(uri) ->
                previous?.archiveDetails?.location ?: sourceLabel?.takeIf { source == AnalyticsSource.FOLDER }
            else -> previous?.archiveDetails?.location ?: preview.fileLocation ?: uri?.let(::reviewFileDirectory)
        }
        val reviewPreview = preview.copy(
            canShare = canShare, systemApp = systemApp, fileLocation = directory,
            canBrowseFileLocation = canBrowseFileLocation(uri, directory),
        )
        val isXapk = preview.format == "XAPK" || packageFileFormat(preview.fileName) == "XAPK"
        val externalReview = request == FileRequest.Review &&
            source in setOf(AnalyticsSource.OPEN_WITH, AnalyticsSource.SHARE)
        val isApk = preview.format == "APK" || packageFileFormat(preview.fileName) == "APK"
        val canDeferApk = isApk && !restoringReview && relinkFileId == null && !preview.installedOnDevice &&
            preview.packageName?.let(::installedApplication) == null
        // A known standalone APK can be staged as soon as the user selects it on TV.
        // Keep the Install button available while preparation runs; bundles still defer extraction.
        val prepareTvApk = request == FileRequest.Review && isApk && !restoringReview && relinkFileId == null &&
            !externalReview && initialReview?.packageName != null && preview.problem == null && app.isTelevisionDevice()
        if (request == FileRequest.Review && uri != null && (isXapk || (canDeferApk && !prepareTvApk)) && !externalReview) {
            val format = if (isXapk) "XAPK" else "APK"
            val oldPlan = plan
            plan = null
            val isAlternate = alternateArchive || (restoringReview && savedState.get<Boolean>(REVIEW_ALTERNATE_ARCHIVE) == true)
            if (!restoringReview) clearReview()
            inspectionMeasurement = null
            val deferredReview = ProductPage.Review(reviewPreview.copy(format = format), awaitingArchiveInstall = true)
            installDeferredArchive = { chosen, _ ->
                inspect(uri, flags, relinkFileId, sourceLabel, source = source, request = FileRequest.Install,
                    initialReview = chosen, alternateArchive = isAlternate)
            }
            mutablePage.value = deferredReview
            viewModelScope.launch {
                oldPlan?.let { discardUnlessCached(it) }
                if (reviewPreview.canBrowseFileLocation) return@launch
                val location = withContext(Dispatchers.IO) {
                    DevicePackageFiles.resolveDirectoryFile(app, uri)?.parent ?: DevicePackageFiles.mediaDirectory(app, uri)
                } ?: return@launch
                if (mutablePage.value === deferredReview) {
                    mutablePage.value = deferredReview.copy(packageReview = reviewPreview.copy(
                        format = format, fileLocation = location, canBrowseFileLocation = canBrowseFileLocation(uri, location),
                    ))
                }
            }
            return
        }
        installDeferredArchive = null
        busy = true
        val inspection = Any()
        busyInspection = inspection
        val recordInspection = !restoringReview
        inspectionMeasurement = if (!recordInspection) null else analytics.consentEpoch()?.let {
            InspectionMeasurement(it, source, SystemClock.elapsedRealtime())
        }
        if (recordInspection) analytics.track(AnalyticsEvent.INSPECTION_STARTED, AnalyticsScreen.INSPECTION, source = source)
        val splitConfiguration = splitConfiguration()
        val cached = uri?.let(cachedReviews::get)?.takeIf {
            relinkFileId == null && previous != null && previous.id == it.fileId &&
                !previous.needsReselection && it.configuration == splitConfiguration &&
                (request == FileRequest.Review ||
                    ((preview.packageName == null || preview.packageName == it.plan.packageName) &&
                        (expectedSourceRevision == null || expectedSourceRevision == it.plan.sourceRevision)))
        }
        val savedXapk = previous?.xapkReview?.takeIf {
            externalReview && relinkFileId == null && previous.format == PackageFormat.XAPK.name &&
                it.configuration == splitConfiguration
        }
        val pendingReview = ProductPage.Review(
            reviewPreview,
            inspecting = true,
            requestedAction = ProductAction.Install.takeIf { request == FileRequest.Install },
            canQueueInstall = !externalReview && initialReview != null && request == FileRequest.Review &&
                !preview.installedFromPlayStore,
            unpackingBundle = savedXapk == null &&
                (preview.format in packageBundleFormats || packageFileFormat(preview.fileName) in packageBundleFormats),
        )
        if (cached == null || request == FileRequest.Install) {
            mutablePage.value = pendingReview.copy(unpackingBundle = cached == null && pendingReview.unpackingBundle)
        }
        // Prioritize the explicitly selected file over competing library reads, including reinstalls.
        if (externalReview || request == FileRequest.Install || prepareTvApk) {
            cancelDeviceScanForReview()
        }
        work = viewModelScope.launch {
            val oldPlan = plan
            plan = null
            if (!restoringReview) {
                clearReview()
                if (alternateArchive) savedState[REVIEW_ALTERNATE_ARCHIVE] = true
            }
            var staged: PackagePlan? = null
            var actionAfterInspection: ProductAction? = null
            var indexedArchive: Pair<File, ProductFile>? = null
            try {
                oldPlan?.let { discardUnlessCached(it) }
                if (cached != null && uri != null) {
                    if (hasReadGrant(uri) && inspector.canReuse(cached.plan)) {
                        cachedReviews.remove(uri)
                        cachedReviews[uri] = cached
                        latestFileName = cached.plan.filename
                        takeReadGrant(uri, flags)
                        plan = cached.plan
                        savedState[REVIEW_FILE] = cached.fileId
                        showReview(cached.plan, recordInspection, inspector.installedRelation(cached.plan))
                        if (request == FileRequest.Install && (cached.plan.obbCount == 0 || acceptIncompleteData)) {
                            actionAfterInspection = ProductAction.Install
                        }
                        return@launch
                    }
                    unconditionallyDiscard(cached.plan.operationId)
                    mutablePage.value = pendingReview
                }
                val onPreview: (PackageInspectionPreview) -> Unit = { details ->
                    if (uri != null) launch(Dispatchers.Main.immediate) {
                        val current = mutablePage.value as? ProductPage.Review
                        if (current?.inspecting == true && latestSources === sources) {
                            val name = details.filename
                            val preview = current.packageReview
                            val format = details.format?.name ?: name?.let(::packageFileFormat) ?: preview.format
                            if (name != null) latestFileName = name
                            val queuePackage = details.packageName?.takeIf {
                                externalReview && !requiresPlaySelfUpdate(it) &&
                                    (details.minSdk ?: 0) <= Build.VERSION.SDK_INT
                            }
                            mutablePage.value = current.copy(
                                packageReview = preview.copy(
                                    appLabel = if (preview.fileName.isEmpty() && name != null) name else preview.appLabel,
                                    fileName = name ?: preview.fileName,
                                    format = format,
                                    sizeBytes = details.sizeBytes ?: preview.sizeBytes,
                                    version = details.version ?: preview.version,
                                    minSdk = details.minSdk ?: preview.minSdk,
                                ),
                                unpackingBundle = when (details.format) {
                                    null -> current.unpackingBundle || format in packageBundleFormats
                                    PackageFormat.APK -> false
                                    else -> current.unpackingBundle
                                },
                                canQueueInstall = current.canQueueInstall || queuePackage != null,
                                queuedInstallPackageName = current.queuedInstallPackageName ?: queuePackage,
                            )
                        }
                    }
                }
                val localFile = if (uri != null) {
                    withContext(Dispatchers.IO) {
                        if (DevicePackageFiles.owns(app, uri)) {
                            DevicePackageFiles.resolve(app, uri)
                        } else if (hasReadGrant(uri)) {
                            DevicePackageFiles.resolveDocument(app, uri)
                        } else null
                    }
                } else null
                if (localFile != null) {
                    deviceFiles[DevicePackageFiles.uri(app, localFile).toString()]?.let { indexedArchive = localFile to it }
                }
                val localBundle = localFile?.takeIf { packageFileFormat(it.name) in packageBundleFormats }
                // Keep the original grant for opening and sharing, and record its exact shared-storage alias.
                val sharedFile = localFile ?: uri?.takeIf(::hasReadGrant)?.let { document ->
                    withContext(Dispatchers.IO) { DevicePackageFiles.resolveDirectoryFile(app, document) }
                }
                if (savedXapk != null && uri != null && previous.packageName != null && previous.versionCode != null &&
                    hasReadGrant(uri) && inspector.sourceRevision(uri, localBundle) == savedXapk.sourceRevision
                ) {
                    takeReadGrant(uri, flags)
                    val alias = findSharedFileAlias(uri, sharedFile, previous.filename, savedXapk.sourceRevision)
                    if (alias != previous.sharedFileUri) {
                        snapshot = journal.edit { state ->
                            state.copy(files = state.files.map { if (it.id == previous.id) it.copy(sharedFileUri = alias) else it })
                        }
                    }
                    latestFileName = previous.filename
                    savedState[REVIEW_FILE] = previous.id
                    installDeferredArchive = { chosen, withoutData ->
                        inspect(uri, flags, sourceLabel = sourceLabel, source = source, request = FileRequest.Install,
                            initialReview = chosen, expectedSourceRevision = savedXapk.sourceRevision,
                            acceptIncompleteData = withoutData)
                    }
                    val stored = savedXapkDetails(previous, savedXapk)
                    val problem = showReview(stored, uri, savedXapkInstalledRelation(previous, savedXapk), awaitingArchiveInstall = true)
                    if (recordInspection) recordInspectionEnd(
                        if (problem == null) AnalyticsOutcome.READY else AnalyticsOutcome.BLOCKED,
                        AnalyticsScreen.REVIEW, problem,
                    )
                    return@launch
                }
                if (savedXapk != null) mutablePage.value = pendingReview.copy(unpackingBundle = true)
                if (preview.format in packageBundleFormats || localBundle != null) {
                    // Let the user-selected bundle use the storage bandwidth before background discovery.
                    cancelDeviceScanForReview()
                }
                val sourceMetadata = uri?.let { document ->
                    val sharedUri = sharedFile?.let { DevicePackageFiles.uri(app, it).toString() }
                    val onDevice = deviceFiles[sharedUri ?: document.toString()]
                    async(Dispatchers.IO) {
                        val dates = when {
                            onDevice != null -> onDevice.addedAtMillis to onDevice.modifiedAtMillis
                            DevicePackageFiles.owns(app, document) ->
                                DevicePackageFiles.readDates(app, document, currentCoroutineContext()::ensureActive)
                            sharedFile != null -> {
                                val metadata = DevicePackageFiles.readFileMetadata(sharedFile)
                                val dates = readDocumentDates(resolver, document)
                                (dates.first ?: metadata.createdAtMillis) to metadata.modifiedAtMillis
                            }
                            else -> readDocumentDates(resolver, document)
                        }
                        val details = onDevice?.archiveDetails?.let { cached ->
                            cached.copy(location = sharedFile?.parent ?: cached.location)
                        } ?: ArchiveDetails(
                            sharedFile?.parent ?: DevicePackageFiles.mediaDirectory(app, document)
                                ?: reviewFileDirectory(document)
                                ?: sourceLabel?.takeIf { source == AnalyticsSource.FOLDER },
                            reviewBrowserUri(document)?.toString(),
                            emptyList(),
                        )
                        withContext(Dispatchers.Main) {
                            val current = mutablePage.value as? ProductPage.Review
                            if (current?.inspecting == true && latestSources === sources) {
                                val file = current.packageReview
                                val location = details.location ?: file.fileLocation
                                mutablePage.value = current.copy(packageReview = file.copy(
                                    addedAtMillis = dates.first ?: file.addedAtMillis,
                                    modifiedAtMillis = dates.second ?: file.modifiedAtMillis,
                                    fileLocation = location,
                                    canBrowseFileLocation = canBrowseFileLocation(document, location),
                                ))
                            }
                        }
                        dates to details
                    }
                }
                val onBundleUnpacking: suspend (Boolean) -> Unit = { unpacking ->
                    withContext(Dispatchers.Main) {
                        val current = mutablePage.value as? ProductPage.Review
                        if (current?.inspecting == true && latestSources === sources && current.unpackingBundle != unpacking) {
                            mutablePage.value = current.copy(unpackingBundle = unpacking)
                        }
                    }
                }
                val inspected = if (uri != null && localBundle != null) {
                    inspector.inspectLocalBundle(uri, localBundle, onBundleUnpacking, onPreview)
                } else inspector.inspect(sources, onBundleUnpacking, onPreview)
                staged = inspected
                if (uri == null) {
                    // A loose split set is a single installation, with no single document to share or export.
                    // Keep only a bounded reference list for review/Settings recreation in this task.
                    val references = ArrayList(sources.map(Uri::toString))
                    savedState[REVIEW_FILE] = GROUP_REVIEW
                    if (references.sumOf(String::length) <= MAX_SAVED_URI_CHARS) savedState[REVIEW_SET] = references
                    plan = inspected
                    staged = null
                    showReview(inspected, recordInspection = recordInspection)
                    return@launch
                }
                latestFileName = inspected.filename
                takeReadGrant(uri, flags)
                val (dates, sourceDetails) = checkNotNull(sourceMetadata).await()
                val (addedAt, modifiedAt) = dates
                val archiveDetails = sourceDetails.copy(signerFingerprints = inspected.signerFingerprints)
                val item = SelectedFile(
                    previous?.id ?: UUID.randomUUID().toString(),
                    if (previous != null && previous.uri in persistedReadGrants && uri.toString() !in persistedReadGrants)
                        previous.uri else uri.toString(),
                    inspected.filename, inspected.format.name, inspected.sourceBytes, System.currentTimeMillis(),
                    sourceLabel = if (isMediaLocationSource(uri)) archiveDetails.location
                        else documentSourceLabel(uri, sourceLabel ?: previous?.sourceLabel),
                    addedAtMillis = addedAt ?: previous?.addedAtMillis,
                    modifiedAtMillis = modifiedAt ?: previous?.modifiedAtMillis,
                    packageName = inspected.packageName,
                    version = inspected.versionName ?: inspected.versionCode.toString(),
                    minSdk = inspected.minSdk,
                    archiveDetails = archiveDetails,
                    versionCode = inspected.versionCode,
                    sharedFileUri = findSharedFileAlias(uri, sharedFile, inspected.filename, inspected.sourceRevision),
                    xapkReview = inspected.sourceRevision?.takeIf { inspected.format == PackageFormat.XAPK }?.let { revision ->
                        SavedXapkReview(revision, splitConfiguration, inspected.label, inspected.obbCount > 0, inspected.signerHistory)
                    },
                )
                val old = snapshot.files
                snapshot = journal.edit { state ->
                    // A reselected different document gets a new ID; its predecessor's history stays separate.
                    val remaining = state.files.filterNot { it.id == item.id || it.id == relinkFileId }
                    state.copy(files = (listOf(item) + remaining).take(JournalState.MAX_FILES))
                }
                val retainedUris = snapshot.files.mapTo(mutableSetOf(), SelectedFile::uri)
                old.filterNot { it.uri in retainedUris }.forEach { releaseReadGrant(it.uri) }
                plan = inspected
                savedState[REVIEW_FILE] = item.id
                staged = null
                rememberReusableReview(uri, inspected, item.id, splitConfiguration)
                val pending = (mutablePage.value as? ProductPage.Review)?.takeIf { it.inspecting }
                val requested = pending?.requestedAction?.takeIf { action ->
                    val previewPackage = pending.queuedInstallPackageName ?: pending.packageReview.packageName
                    previewPackage == inspected.packageName ||
                        (previewPackage == null && pending.canQueueInstall && action == ProductAction.Install)
                }
                showReview(inspected, recordInspection = recordInspection)
                val matchesInstalled = (mutablePage.value as? ProductPage.Review)?.packageReview?.hasMatchingInstall == true
                actionAfterInspection = when {
                    request == FileRequest.Install -> ProductAction.Install.takeIf {
                        (inspected.obbCount == 0 || acceptIncompleteData) &&
                            (!(isXapk || isApk) || preview.packageName == null || preview.packageName == inspected.packageName) &&
                            (expectedSourceRevision == null || expectedSourceRevision == inspected.sourceRevision)
                    }
                    requested == ProductAction.Install -> requested.takeIf {
                        inspected.obbCount == 0 && (!preview.installedOnDevice || matchesInstalled)
                    }
                    matchesInstalled -> requested
                    else -> null
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: PackageInspectionException) {
                if (failure.problem == PackageProblem.MISSING_SPLITS) {
                    indexedArchive?.let { (file, indexed) -> rememberIncompleteArchive(file, indexed, splitConfiguration) }
                }
                if (failure.problem == PackageProblem.UNREADABLE && previous != null && !previous.needsReselection) {
                    attempt {
                        snapshot = journal.edit { state ->
                            state.copy(files = state.files.map { if (it.id == previous.id) it.copy(needsReselection = true) else it })
                        }
                    }
                }
                val problem = failure.problem.toProduct()
                val requestedAction = (mutablePage.value as? ProductPage.Review)?.requestedAction
                if (failure.problem == PackageProblem.MISSING_SPLITS && request == FileRequest.Review &&
                    requestedAction == null && showInstalledAppAfterMissingSplits(preview)
                ) {
                    if (recordInspection) recordInspectionEnd(AnalyticsOutcome.FAILED, AnalyticsScreen.REVIEW, problem)
                } else {
                    showFailure(problem, failure.diagnostic, retry = sources.all(::hasReadGrant),
                        reviewFailure = true, recordInspection = recordInspection, sdkIssue = failure.sdkIssue, abiIssue = failure.abiIssue)
                }
            } catch (_: Exception) {
                showFailure(ProductProblem.Unknown, "inspect_unavailable", retry = sources.all(::hasReadGrant), reviewFailure = true, recordInspection = recordInspection)
            } finally {
                if (busyInspection === inspection) {
                    busyInspection = null
                    busy = false
                }
                staged?.let { unconditionallyDiscard(it.operationId) }
                if (currentCoroutineContext().isActive) {
                    if (actionAfterInspection == ProductAction.Install) startInstall(acceptIncompleteData)
                    else actionAfterInspection?.let(::requestReviewedAction)
                }
            }
        }
    }

    private suspend fun findSharedFileAlias(
        source: Uri, sharedFile: File?, fileName: String, sourceRevision: String?,
    ): String? {
        if (DevicePackageFiles.owns(app, source)) return null
        if (sharedFile != null) return DevicePackageFiles.uri(app, sharedFile).toString()
        if (sourceRevision == null || !DevicePackageFiles.hasAccess(app)) return null
        return withContext(Dispatchers.IO) {
            val downloads = runCatching { DevicePackageFiles.primaryDownloads.canonicalFile }.getOrNull()
                ?: return@withContext null
            val candidate = DevicePackageFiles.uri(app, File(downloads, fileName))
            val actual = DevicePackageFiles.resolve(app, candidate) ?: return@withContext null
            // Opaque browser providers can expose the same file descriptor under a different URI.
            candidate.toString().takeIf { inspector.sourceRevision(source, actual) == sourceRevision }
        }
    }

    private suspend fun rememberIncompleteArchive(file: File, indexed: ProductFile, configuration: String) {
        val unchanged = withContext(Dispatchers.IO) {
            file.isFile && file.length() == indexed.sizeBytes &&
                sameModifiedTime(file.lastModified().takeIf { it > 0 }, indexed.modifiedAtMillis)
        }
        if (!unchanged || configuration != splitConfiguration()) return
        val current = deviceFiles[indexed.id] ?: return
        if (current.requiresAdditionalApks == true || current.splitFailureConfiguration == configuration ||
            current.sizeBytes != indexed.sizeBytes ||
            current.modifiedAtMillis != indexed.modifiedAtMillis
        ) return
        cancelDeviceScan()
        deviceFiles = deviceFiles + (current.id to current.copy(splitFailureConfiguration = configuration))
        if (DevicePackageFiles.hasAccess(app)) {
            appsIndex.save(DeviceAppsSnapshot(
                deviceFiles.values.toList(), launcherApps, installedPackages.orEmpty(), archiveSplitRequirementsIndexed,
                launcherLocales = launcherScanLocales,
            ))
        }
    }

    private fun splitConfiguration(): String {
        val locales = LocaleManagerCompat.getSystemLocales(app).toLanguageTags()
        return "${Build.VERSION.SDK_INT}:${app.resources.configuration.densityDpi}:$locales"
    }

    private fun showReview(
        inspected: PackagePlan,
        recordInspection: Boolean = false,
        installedRelation: InstalledRelation = inspected.installedRelation,
    ) {
        val selected = snapshot.files.find { it.id == savedState.get<String>(REVIEW_FILE) }
        val source = inspected.sources.singleOrNull()
        val archiveDetails = selected?.archiveDetails ?: source?.let { deviceFiles[it.toString()]?.archiveDetails }
        val fileLocation = source?.takeIf { DevicePackageFiles.owns(app, it) }?.let(::reviewFileDirectory)
            ?: archiveDetails?.location ?: source?.let(::reviewFileDirectory)
            ?: selected?.sourceLabel?.takeUnless { source?.let(::isMediaLocationSource) == true }
        val details = ProductReview(
            appLabel = inspected.label, fileName = latestFileName ?: inspected.filename, packageName = inspected.packageName,
            format = inspected.format.name.replace('_', ' '), sizeBytes = inspected.sourceBytes,
            version = inspected.versionName ?: inspected.versionCode.toString(), minSdk = inspected.minSdk,
            signerFingerprints = inspected.signerFingerprints, addedAtMillis = selected?.addedAtMillis,
            modifiedAtMillis = selected?.modifiedAtMillis, fileLocation = fileLocation,
            assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
        )
        val problem = showReview(details, source, installedRelation)
        if (recordInspection) recordInspectionEnd(if (problem == null) AnalyticsOutcome.READY else AnalyticsOutcome.BLOCKED,
            AnalyticsScreen.REVIEW, problem, inspected)
    }

    private fun savedXapkDetails(file: SelectedFile, saved: SavedXapkReview) = ProductReview(
        appLabel = saved.label, fileName = file.filename, packageName = file.packageName,
        format = PackageFormat.XAPK.name, sizeBytes = file.bytes, version = file.version, minSdk = file.minSdk,
        signerFingerprints = file.archiveDetails?.signerFingerprints.orEmpty(),
        addedAtMillis = file.addedAtMillis, modifiedAtMillis = file.modifiedAtMillis,
        fileLocation = file.archiveDetails?.location,
        assets = if (saved.hasExpansion) ProductAssets.Unsupported else ProductAssets.None,
    )

    private fun savedXapkInstalledRelation(file: SelectedFile, saved: SavedXapkReview): InstalledRelation =
        inspector.installedRelation(
            requireNotNull(file.packageName), requireNotNull(file.versionCode),
            file.archiveDetails?.signerFingerprints.orEmpty(), saved.signerHistory,
        )

    private fun showReview(
        details: ProductReview,
        source: Uri?,
        installedRelation: InstalledRelation,
        awaitingArchiveInstall: Boolean = false,
    ): ProductProblem? {
        val packageName = requireNotNull(details.packageName)
        val ownPackage = packageName == app.packageName
        val ownReinstall = ownPackage && installedRelation == InstalledRelation.REINSTALL
        val problem = when {
            requiresPlaySelfUpdate(packageName) -> ProductProblem.PlaySelfUpdate
            !ownPackage && installedRelation == InstalledRelation.SIGNATURE_CONFLICT -> ProductProblem.SignatureConflict
            else -> null
        }
        val knownInstall = snapshot.knownAppInstall(packageName, details.signerFingerprints)
        val previousReview = when (val current = mutablePage.value) {
            is ProductPage.Review -> current.packageReview
            is ProductPage.Progress -> current.review
            else -> null
        }?.takeIf { it.packageName == packageName }
        val systemApp = previousReview?.systemApp == true || isInstalledSystemApp(packageName)
        val hasRelatedInstall = installedRelation in setOf(InstalledRelation.UPDATE, InstalledRelation.REINSTALL, InstalledRelation.DOWNGRADE)
        val relatedInstallSource = if (hasRelatedInstall) {
            indexedInstallSource(packageName) ?: previousReview?.installSource
                ?: readInstalledSource(packageName, systemApp)
        } else null
        val matchesInstalledApp = if (ownPackage) ownReinstall else
            hasRelatedInstall && (installedRelation == InstalledRelation.REINSTALL ||
                savedState.get<Boolean>(REVIEW_ALTERNATE_ARCHIVE) != true) &&
            (relatedInstallSource != AppInstallSource.GooglePlay || installedRelation == InstalledRelation.REINSTALL)
        val installSource = relatedInstallSource.takeIf { matchesInstalledApp }
        val installedPreview = if (matchesInstalledApp) installedPackages?.get(packageName) else null
        val installedDetails = installedPreview?.details
        val previousInstalledReview = previousReview?.takeIf {
            matchesInstalledApp && (it.hasMatchingInstall || it.installedOnDevice)
        }
        val icon = installedPreview?.icon ?: previousInstalledReview?.icon
        val review = ProductPage.Review(
            packageReview = details.copy(
                canBrowseFileLocation = canBrowseFileLocation(source, details.fileLocation),
                relation = if (matchesInstalledApp) ProductRelation.Update else ProductRelation.Unknown,
                problem = problem,
                icon = icon,
                installedAppLabel = installedPreview?.label ?: previousInstalledReview?.installedAppLabel,
                installSource = installSource,
                installedBaseApkPath = if (installSource == AppInstallSource.GooglePlay) {
                    previousReview?.installedBaseApkPath ?: installedBaseApkPath(packageName, installedDetails)
                } else null,
                installedMinSdk = installedDetails?.minSdk ?: previousInstalledReview?.installedMinSdk
                    ?: knownInstall?.let { details.minSdk ?: it.minSdk },
                firstInstalledAtMillis = listOfNotNull(
                    knownInstall?.firstInstalledAtMillis, installedDetails?.firstInstalledAtMillis,
                    previousInstalledReview?.firstInstalledAtMillis,
                ).minOrNull(),
                installedPermissions = installedDetails?.permissions ?: previousInstalledReview?.installedPermissions,
                canOpenApp = problem == null && matchesInstalledApp &&
                    (ownReinstall || installedPreview?.canOpenApp == true || previousReview?.canOpenApp == true),
                canShare = !systemApp && source != null && hasReadGrant(source),
                systemApp = systemApp,
            ),
            awaitingArchiveInstall = awaitingArchiveInstall,
        )
        mutablePage.value = review
        val needsInstalledDetails = matchesInstalledApp &&
            (installedDetails?.minSdk == null || installedDetails.firstInstalledAtMillis == null || icon == null)
        val needsSavedDetails = matchesInstalledApp && knownInstall?.firstInstalledAtMillis == null
        if (needsInstalledDetails || needsSavedDetails) {
            viewModelScope.launch {
                val installed = if (needsInstalledDetails) withContext(Dispatchers.IO) {
                    installedAppPreview(packageName)
                } else null
                if (mutablePage.value === review) {
                    val fresh = installed?.withKnownDetails(installedPackages?.get(packageName))
                    if (fresh != null) installedPackages = installedPackages.orEmpty() + (packageName to fresh)
                    val installedInfo = fresh?.details
                    val previous = review.packageReview
                    val updated = previous.copy(
                        icon = fresh?.icon ?: previous.icon,
                        installedAppLabel = fresh?.label ?: previous.installedAppLabel,
                        installedMinSdk = installedInfo?.minSdk ?: previous.installedMinSdk,
                        firstInstalledAtMillis = listOfNotNull(
                            installedInfo?.firstInstalledAtMillis, previous.firstInstalledAtMillis,
                        ).minOrNull(),
                        installedPermissions = installedInfo?.permissions ?: previous.installedPermissions,
                        canOpenApp = previous.canOpenApp || (previous.hasMatchingInstall && fresh?.canOpenApp == true),
                    )
                    mutablePage.value = review.copy(packageReview = updated)
                    if (matchesInstalledApp) rememberViewedInstall(KnownAppInstall(
                        packageName, details.signerFingerprints, updated.installedMinSdk, updated.firstInstalledAtMillis,
                    ))
                }
            }
        }
        return problem
    }

    private fun requiresPlaySelfUpdate(packageName: String?): Boolean =
        BuildConfig.BUILD_TYPE == "release" && packageName == app.packageName

    private fun canBrowseFileLocation(source: Uri?, path: String?): Boolean = source != null &&
        (picker.canReopenContainingFolder(source) ||
            (DevicePackageFiles.hasAccess(app) && (DevicePackageFiles.owns(app, source) || path?.startsWith('/') == true)))

    private fun browsableReview(): ProductReview? = when (val page = mutablePage.value) {
        is ProductPage.Review -> page.packageReview.takeIf { page.requestedAction == null && (!busy || page.inspecting) }
        is ProductPage.Result -> page.review?.takeIf { page.result.reviewFailure }
        else -> null
    }?.takeIf { it.canBrowseFileLocation }

    private fun openReviewFileLocation() {
        val details = browsableReview() ?: return
        if (pickerPage.value != null || snapshot.active != null || unknownSession) return
        val source = latestSource ?: return
        if (picker.reopenContainingFolder(source)) return
        viewModelScope.launch {
            val (path, locatedFileId) = withContext(Dispatchers.IO) {
                val file = runCatching { DevicePackageFiles.resolveDirectoryFile(app, source) }.getOrNull()
                val breadcrumbs = runCatching {
                    (file?.parent ?: details.fileLocation)?.let { DevicePackageFiles.directoryBreadcrumbs(app, it) }
                }.getOrNull()
                breadcrumbs to file?.let { DevicePackageFiles.uri(app, it).toString() }
            }
            if (latestSource != source || browsableReview() == null || pickerPage.value != null ||
                snapshot.active != null || unknownSession
            ) return@launch
            if (path != null) picker.openFileLocation(path, locatedFileId) else emit(ProductEffect.FileLocationUnavailable)
        }
    }

    private fun requestReviewedAction(action: ProductAction) {
        val review = mutablePage.value as? ProductPage.Review ?: return
        if (action == ProductAction.UninstallReviewedApp && review.packageReview.systemApp) return
        if (action == ProductAction.Install && review.packageReview.installedOnly) return
        if (review.awaitingArchiveInstall && action == ProductAction.Install) {
            if (review.packageReview.assets != ProductAssets.Unsupported) installDeferredArchive?.invoke(review.packageReview, false)
            return
        }
        if (review.inspecting) {
            if (review.requestedAction != null || snapshot.active != null || unknownSession) return
            if (action == ProductAction.Install) {
                if (review.canQueueInstall) mutablePage.value = review.copy(requestedAction = action)
                return
            }
            val file = review.packageReview
            val packageName = file.packageName ?: return
            if (!file.installedOnDevice) return
            if (action == ProductAction.OpenReviewedApp) {
                if (file.canOpenApp && installedApplication(packageName) != null) {
                    emit(ProductEffect.OpenApp(packageName, activityName = null))
                }
            } else {
                mutablePage.value = review.copy(requestedAction = action)
            }
            return
        }
        when (action) {
            ProductAction.Install -> startInstall(acceptIncompleteData = false)
            ProductAction.OpenReviewedApp -> if (review.packageReview.canOpenApp) {
                performReviewedAppAction { ProductEffect.OpenApp(it, activityName = null) }
            }
            ProductAction.UninstallReviewedApp -> performReviewedAppAction { ProductEffect.UninstallApp(it) }
            else -> Unit
        }
    }

    private fun performReviewedAppAction(effect: (String) -> ProductEffect) {
        val review = mutablePage.value as? ProductPage.Review ?: return
        if (busy || snapshot.active != null || unknownSession || !review.packageReview.hasMatchingInstall) return
        if (review.packageReview.installedOnly) {
            performInstalledAppAction(review.packageReview.packageName, effect)
            return
        }
        val current = plan
        if (current != null) {
            when (val relation = inspector.installedRelation(current)) {
                InstalledRelation.UPDATE, InstalledRelation.REINSTALL, InstalledRelation.DOWNGRADE ->
                    emit(effect(current.packageName))
                InstalledRelation.UNKNOWN, InstalledRelation.SIGNATURE_CONFLICT ->
                    showReview(current, installedRelation = relation)
            }
        } else if (review.awaitingArchiveInstall) {
            val selectedId = savedState.get<String>(REVIEW_FILE)
            val selected = snapshot.files.firstOrNull { it.id == selectedId } ?: return
            val saved = selected.xapkReview ?: return
            when (val relation = savedXapkInstalledRelation(selected, saved)) {
                InstalledRelation.UPDATE, InstalledRelation.REINSTALL, InstalledRelation.DOWNGRADE ->
                    emit(effect(requireNotNull(selected.packageName)))
                InstalledRelation.UNKNOWN, InstalledRelation.SIGNATURE_CONFLICT ->
                    showReview(savedXapkDetails(selected, saved), latestSource, relation, awaitingArchiveInstall = true)
            }
        }
    }

    private fun recordInspectionEnd(outcome: AnalyticsOutcome, screen: AnalyticsScreen, problem: ProductProblem? = null, inspected: PackagePlan? = null) {
        val measurement = inspectionMeasurement ?: return
        if (measurement.epoch != analytics.consentEpoch()) return
        analytics.track(AnalyticsEvent.INSPECTION_FINISHED, screen, inspected?.let { AnalyticsFormat.valueOf(it.format.name) },
            outcome, problem?.analyticsReason(), measurement.source,
            AnalyticsDuration.fromMillis(SystemClock.elapsedRealtime() - measurement.startedAt),
            inspected?.let { AnalyticsSize.fromBytes(it.sourceBytes) })
    }

    private fun startInstall(acceptIncompleteData: Boolean) {
        val review = mutablePage.value as? ProductPage.Review ?: return
        val current = plan ?: return
        if (busy || snapshot.active != null || unknownSession || review.packageReview.problem != null) return
        if (current.obbCount > 0 && !acceptIncompleteData) return
        val updateFeed = updates
        if (updateFeed == null) {
            startInstall(review, current)
        } else {
            viewModelScope.launch {
                if (!updateFeed.blocksInstall() && mutablePage.value === review && plan === current &&
                    !busy && snapshot.active == null && !unknownSession
                ) startInstall(review, current)
            }
        }
    }

    private fun startInstall(review: ProductPage.Review, current: PackagePlan) {
        if (!canInstall()) {
            requestInstallAccess(AnalyticsScreen.REVIEW)
            return
        }

        val installEpoch = analytics.consentEpoch()
        val firstVisit = installEpoch != null && visit.firstVisit
        val source = inspectionMeasurement?.takeIf { it.epoch == installEpoch }?.source
        val format = AnalyticsFormat.valueOf(current.format.name)
        analytics.track(AnalyticsEvent.INSTALL_REQUESTED, AnalyticsScreen.REVIEW, format, source = source)
        fun preparationFailed(reason: AnalyticsReason, outcome: AnalyticsOutcome = AnalyticsOutcome.FAILED) {
            if (installEpoch != null && installEpoch == analytics.consentEpoch()) {
                analytics.track(AnalyticsEvent.INSTALL_PREPARATION_FAILED, AnalyticsScreen.INSTALL, format, outcome, reason, source)
            }
        }
        busy = true
        cancelDeviceScanForReview()
        progress = null
        mutablePage.value = ProductPage.Progress(
            current.label, ProductPhase.Preparing, canCancel = true, review = review.packageReview,
        )
        work = viewModelScope.launch {
            var created: InstallHandle? = null
            try {
                if (requiresPlaySelfUpdate(current.packageName)) {
                    preparationFailed(AnalyticsReason.POLICY, AnalyticsOutcome.BLOCKED)
                    showReview(current)
                    return@launch
                }
                // Both the sealed snapshot and the Android session state must pass before creation.
                // These independent checks can overlap while the selected file is ready.
                val sessionAvailable = coroutineScope {
                    val sessionCheck = async { gateway.clearUnstartedAndCheck() }
                    inspector.verify(current)
                    sessionCheck.await()
                }
                if (!sessionAvailable) {
                    preparationFailed(AnalyticsReason.SESSION_BUSY, AnalyticsOutcome.BLOCKED)
                    unknownSession = true
                    showUnavailable()
                    return@launch
                }
                if (!canInstall()) {
                    preparationFailed(AnalyticsReason.POLICY, AnalyticsOutcome.BLOCKED)
                    showReview(current)
                    requestInstallAccess(AnalyticsScreen.REVIEW)
                    return@launch
                }
                if (updates?.blocksInstall() == true) {
                    preparationFailed(AnalyticsReason.POLICY, AnalyticsOutcome.BLOCKED)
                    showReview(current)
                    return@launch
                }
                val reportingEpoch = installEpoch?.takeIf { it == analytics.consentEpoch() }
                val operation = Operation(
                    id = UUID.randomUUID().toString(),
                    fileId = savedState.get<String>(REVIEW_FILE)?.takeUnless { it == GROUP_REVIEW },
                    label = current.label, packageName = current.packageName,
                    usageEpoch = reportingEpoch, usageFormat = format.name.takeIf { reportingEpoch != null },
                    usageSource = source?.name?.takeIf { reportingEpoch != null }, firstUsageVisit = reportingEpoch != null && firstVisit,
                    selectedSplits = current.apkFiles.map { it.name }, expansionRequired = current.obbCount > 0,
                    startedAt = System.currentTimeMillis(), launchActivity = current.launchActivity,
                    fileName = review.packageReview.fileName, version = current.versionName ?: current.versionCode.toString(),
                    stagingId = current.operationId.toString(),
                    reinstall = review.packageReview.hasMatchingInstall,
                    tvCheck = if (app.isTelevisionDevice()) withContext(Dispatchers.IO) {
                        TvInstallCheck(current.versionCode, current.signerFingerprints,
                            installedPackageInfo(current.packageName, 0)?.lastUpdateTime)
                    } else null,
                    fileInstallSource = current.format.toFileInstallSource(current.filename),
                )
                // Journal first, bind the ID second, and only then let Ackpine launch.
                creatingSession = true
                mutablePage.value = ProductPage.Progress(current.label, ProductPhase.Preparing, review = review.packageReview)
                snapshot = journal.edit { it.begin(operation) }
                if (installEpoch != null && installEpoch == analytics.consentEpoch())
                    analytics.track(AnalyticsEvent.INSTALL_STARTED, AnalyticsScreen.INSTALL, format, source = source)
                val session = gateway.create(current.apkFiles, current.label)
                created = session
                snapshot = journal.edit { it.bind(operation.id, session.id.toString()) }
                watch(session, start = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: PackageInspectionException) {
                preparationFailed(failure.problem.toProduct().analyticsReason())
                showFailure(failure.problem.toProduct(), "verify_${failure.problem.name.lowercase()}", retry = true, sdkIssue = failure.sdkIssue, abiIssue = failure.abiIssue)
            } catch (_: Exception) {
                created?.cancelPreparation()
                if (snapshot.active == null) {
                    preparationFailed(AnalyticsReason.OTHER)
                    showFailure(ProductProblem.Unknown, "install_initialization", retry = true)
                } else restoreSession()
            } finally {
                creatingSession = false
                busy = false
            }
        }
    }

    private suspend fun restoreSession() {
        val active = snapshot.active
        if (active == null) {
            unknownSession = !gateway.clearUnstartedAndCheck()
            if (unknownSession) {
                showUnavailable()
            } else {
                showDestination()
                val reviewId = savedState.get<String>(REVIEW_FILE)
                val file = snapshot.files.firstOrNull { it.id == reviewId && (fileAvailable(it) || regainsReadGrant(it)) }
                if (reviewId == GROUP_REVIEW) {
                    val group = savedState.get<ArrayList<String>>(REVIEW_SET)?.map(Uri::parse).orEmpty()
                    if (group.size in 2..MAX_SELECTED_APKS && group.all(::hasReadGrant)) {
                        inspect(group, restoringReview = true)
                    } else {
                        clearReview()
                        showFailure(ProductProblem.Unreadable, "split_set_reselect", retry = false, reviewFailure = true)
                    }
                } else if (file != null) inspect(file.uri.toUri(), restoringReview = true)
            }
            return
        }

        val session = active.sessionId?.let { gateway.find(UUID.fromString(it)) }
        if (session != null) {
            unknownSession = false
            watch(session, start = false)
        } else if (gateway.clearUnstartedAndCheck()) {
            finish(active, Outcome.Unknown, ProductProblem.Unknown, "session_unavailable")
        } else {
            unknownSession = true
            showUnavailable()
        }
    }

    // Some TVs deliver the installer callback late. Check the exact package independently,
    // including after process restoration, without ever resubmitting the installation.
    private fun verifiedTvInstall(operation: Operation, check: TvInstallCheck) = flow {
        var attempts = 0
        while (snapshot.active?.id == operation.id) {
            if (snapshot.active?.confirmationStarted == true) {
                val installed = withContext(Dispatchers.IO) {
                    try {
                        val info = installedPackageInfo(operation.packageName, 0)
                        if (info == null || info.lastUpdateTime < operation.startedAt ||
                            info.lastUpdateTime == check.previousUpdate) return@withContext false
                        val signed = installedPackageInfo(operation.packageName, signingInfoFlag)
                            ?: return@withContext false
                        check.matches(operation.startedAt, signed.lastUpdateTime,
                            PackageInfoCompat.getLongVersionCode(signed), signed.apkSignerFingerprints())
                    } catch (_: RuntimeException) {
                        // PackageManager can be temporarily unavailable during replacement.
                        false
                    }
                }
                if (installed) {
                    emit(InstallUpdate(InstallStatus.Installed))
                    return@flow
                }
                attempts++
            }
            delay(if (attempts < 60) 500L else 2000L)
        }
    }

    private fun watch(session: InstallHandle, start: Boolean) {
        sessionObserver?.cancel()
        handle = session
        driveSession = start
        allowResume = !start
        leftForConfirmation = false
        confirmationInFlight = false
        installStatus = null
        progress = null
        showProgress()
        sessionObserver = viewModelScope.launch {
            attempt {
                coroutineScope {
                    val progressJob = launch {
                        session.progress.collect { amount ->
                            progress = amount.takeIf { it > 0f }
                            val inlineTvReview = app.isTelevisionDevice() &&
                                (mutablePage.value as? ProductPage.Progress)?.review != null
                            // The TV's inline button displays an indeterminate spinner, so repeatedly
                            // composing the full details view for percentage updates is unnecessary.
                            if (installStatus == InstallStatus.Preparing && !inlineTvReview) showProgress()
                        }
                    }
                    try {
                        val operation = snapshot.active
                        val check = operation?.tvCheck
                        if (check == null) {
                            session.updates.collect { update -> onInstallUpdate(session, update) }
                        } else {
                            // Serialize both sources so only one terminal event can finish the journal.
                            merge(session.updates, verifiedTvInstall(operation, check)).takeWhile { update ->
                                onInstallUpdate(session, update)
                                snapshot.active?.id == operation.id
                            }.collect {}
                        }
                    } finally {
                        progressJob.cancel()
                    }
                }
            }
        }
    }

    private suspend fun onInstallUpdate(session: InstallHandle, update: InstallUpdate) {
        val operation = snapshot.active ?: return
        if (operation.sessionId != session.id.toString()) return
        installStatus = update.status
        when (update.status) {
            InstallStatus.Pending, InstallStatus.Preparing -> {
                showProgress()
                if (driveSession) session.prepare()
            }
            InstallStatus.ReadyForConfirmation -> {
                showProgress()
                if (driveSession) confirm(session)
            }
            InstallStatus.Committed -> {
                driveSession = false
                showProgress()
            }
            InstallStatus.Installed -> {
                if (operation.expansionRequired) finish(operation, Outcome.Partial, ProductProblem.AssetBlocked, "expansion_unavailable")
                else finish(operation, Outcome.Installed)
            }
            InstallStatus.Canceled -> {
                if (operation.reinstall) showProgress()
                finish(operation, Outcome.Canceled, code = "install_canceled")
            }
            InstallStatus.Failed -> {
                val platformProblem = update.problem.toProduct()
                val problem = if (platformProblem in setOf(ProductProblem.PlatformBlocked, ProductProblem.Unknown) &&
                    legacySourcesBlocked()
                ) ProductProblem.LegacyBlocked else platformProblem
                finish(operation, Outcome.Failed, problem, update.diagnostic ?: "android_${update.problem?.name?.lowercase() ?: "failed"}")
            }
        }
    }

    private suspend fun confirm(session: InstallHandle) {
        val operation = snapshot.active ?: return
        if (confirmationInFlight || operation.sessionId != session.id.toString()) return
        if (!canInstall()) {
            driveSession = false
            allowResume = true
            showProgress()
            return
        }
        confirmationInFlight = true
        try {
            snapshot = journal.edit { it.confirming(operation.id, session.id.toString()) }
            if (!operation.confirmationStarted && operation.participating()) analytics.track(AnalyticsEvent.CONFIRMATION_REQUESTED, AnalyticsScreen.INSTALL, operationFormat(operation))
            session.confirm()
        } finally {
            confirmationInFlight = false
        }
    }

    private fun showProgress() {
        val operation = snapshot.active ?: return
        val review = (mutablePage.value as? ProductPage.Progress)?.review
        val waiting = installStatus in setOf(InstallStatus.ReadyForConfirmation, InstallStatus.Committed) ||
            operation.confirmationStarted
        mutablePage.value = ProductPage.Progress(
            appLabel = operation.label,
            phase = when {
                installStatus == InstallStatus.Committed -> ProductPhase.Installing
                waiting -> ProductPhase.AwaitingConfirmation
                else -> ProductPhase.Preparing
            },
            progress = if (waiting) null else progress,
            canCancel = !waiting && !confirmationInFlight,
            canResume = allowResume && !confirmationInFlight,
            review = review,
            confirmationDismissed = operation.reinstall && installStatus == InstallStatus.Canceled,
        )
    }

    private fun resumeSession() {
        viewModelScope.launch {
            val page = mutablePage.value as? ProductPage.Progress ?: return@launch
            if (!page.canResume || busy || confirmationInFlight || rechecking) return@launch
            analytics.track(AnalyticsEvent.RECOVERY, AnalyticsScreen.INSTALL)
            rechecking = true
            if (page.phase == ProductPhase.StatusUnavailable) mutablePage.value = page.copy(rechecking = true)
            try {
                attempt {
                    val session = handle
                    if (unknownSession || session == null) {
                        restoreSession()
                        if (!unknownSession && snapshot.active == null && mutablePage.value !is ProductPage.Result) {
                            savedState[FEEDBACK] = app.getString(R.string.state_no_active_install)
                            refreshLibrary()
                        }
                        return@attempt
                    }
                    if (installStatus != InstallStatus.Committed && !canInstall()) {
                        requestInstallAccess(AnalyticsScreen.INSTALL)
                        return@attempt
                    }
                    driveSession = true
                    allowResume = false
                    when (installStatus) {
                        InstallStatus.Pending, InstallStatus.Preparing, null -> session.prepare()
                        InstallStatus.ReadyForConfirmation, InstallStatus.Committed -> confirm(session)
                        else -> Unit
                    }
                    showProgress()
                }
            } finally {
                rechecking = false
                val current = mutablePage.value as? ProductPage.Progress
                if (current?.phase == ProductPhase.StatusUnavailable) {
                    mutablePage.value = current.copy(rechecking = false, recheckComplete = true)
                }
            }
        }
    }

    private fun cancel() {
        val current = mutablePage.value
        val inspecting = current is ProductPage.Review && current.inspecting
        if (inspecting || (current is ProductPage.Progress && busy && !creatingSession && snapshot.active == null)) {
            if (inspecting) recordInspectionEnd(AnalyticsOutcome.CANCELED, AnalyticsScreen.INSPECTION)
            work?.cancel()
            work = null
            if (inspecting && busyInspection != null) {
                // A signature check cannot be interrupted. Accept the next selection now instead of
                // ignoring it until the cancelled check has run to its end.
                busyInspection = null
                busy = false
            }
            val pendingPlan = plan
            plan = null
            clearReview()
            if (destination.isLibrary && app.isTelevisionDevice()) showNavigationDestination(destination)
            else showDestination()
            if (returnToFolder) picker.open()
            returnToFolder = false
            pendingPlan?.let { viewModelScope.launch { discardUnlessCached(it) } }
            return
        }
        if (current is ProductPage.Progress && current.canCancel && !busy && !confirmationInFlight &&
            snapshot.active?.confirmationStarted == false &&
            installStatus in setOf(null, InstallStatus.Pending, InstallStatus.Preparing)
        ) {
            driveSession = false
            handle?.cancelPreparation()
        }
    }

    private suspend fun finish(operation: Operation, outcome: Outcome, problem: ProductProblem? = null, code: String? = null) {
        val active = snapshot.active ?: return
        if (active.id != operation.id || active.sessionId != operation.sessionId) return
        val endedAt = System.currentTimeMillis()
        val installApplied = outcome == Outcome.Installed || outcome == Outcome.Partial
        val stageId = UUID.fromString(operation.stageId)
        val installedPlan = plan?.takeIf { it.operationId == stageId && it.packageName == operation.packageName }
        val installedBeforeReinstall = installedPackages?.get(operation.packageName).takeIf { operation.reinstall }
        val (installed, iconPng, observedInstall) = withContext(Dispatchers.IO) {
            val preview = if (installApplied) {
                installedAppPreview(operation.packageName)?.withKnownDetails(installedBeforeReinstall)
                    ?: installedBeforeReinstall
                    ?: InstalledAppPreview(
                        operation.label, null, canOpenApp = runCatching { canLaunch(operation) }.getOrDefault(false),
                    )
            } else null
            val icon = preview?.icon ?: installedApplication(operation.packageName)?.let(::loadInstalledIcon)
            val knownInstall = if (installApplied) {
                val info = if (installedPlan == null) installedPackageInfo(operation.packageName, signingInfoFlag) else null
                KnownAppInstall(
                    operation.packageName, installedPlan?.signerFingerprints ?: info?.apkSignerFingerprints().orEmpty(),
                    preview?.details?.minSdk ?: installedPlan?.minSdk ?: info?.applicationInfo?.supportedMinSdk()?.takeIf { it > 0 },
                    preview?.details?.firstInstalledAtMillis ?: info?.firstInstallTime?.takeIf { it > 0 }
                        ?: endedAt.takeUnless { operation.reinstall },
                )
            } else null
            Triple(preview?.copy(installSource = AppInstallSource.PureApps), encodeHistoryIcon(icon), knownInstall)
        }
        val record = HistoryRecord(
            operation.copy(usageEpoch = null, usageSource = null, usageFormat = null, firstUsageVisit = false, reinstall = false, tvCheck = null),
            endedAt, outcome, code, problem?.name, iconPng = iconPng,
        )
        var completed = false
        snapshot = journal.edit { state ->
            val updated = state.complete(record)
            completed = updated !== state
            if (completed && observedInstall != null) updated.rememberAppInstall(observedInstall) else updated
        }
        if (!completed) return
        if (installed != null) {
            // A scan started during Android's confirmation can still contain the pre-install state.
            cancelDeviceScan()
            installedPackages = installedPackages.orEmpty() + (operation.packageName to installed)
        }
        if (operation.participating()) {
            val format = operationFormat(operation)
            val source = AnalyticsSource.entries.find { it.name == operation.usageSource }
            val finalOutcome = when (outcome) {
                Outcome.Installed -> AnalyticsOutcome.INSTALLED
                Outcome.Partial -> AnalyticsOutcome.PARTIAL
                Outcome.Failed -> AnalyticsOutcome.FAILED
                Outcome.Canceled -> AnalyticsOutcome.CANCELED
                Outcome.Unknown -> AnalyticsOutcome.UNKNOWN
                Outcome.Uninstalled -> null
            }
            if (finalOutcome != null) {
                analytics.track(AnalyticsEvent.INSTALL_FINISHED, AnalyticsScreen.RESULT, format, finalOutcome,
                    problem?.analyticsReason(), source, AnalyticsDuration.fromMillis(record.endedAt - operation.startedAt))
            }
            if (outcome == Outcome.Installed && operation.firstUsageVisit && visit.firstVisit) {
                analytics.trackFirstActivation(format, source)
            }
        }
        handle = null
        driveSession = false
        lastDiagnostic = code
        latestRecord = record
        unknownSession = false
        if (outcome == Outcome.Installed && operation.reinstall) emit(ProductEffect.ReinstallComplete)
        // Android restarts this process on self-reinstall, so the recovered session returns to Home.
        if (outcome == Outcome.Installed && operation.packageName == app.packageName) {
            plan = null
            latestSources = emptyList()
            latestFileName = null
            returnToFolder = false
            clearReview()
            picker.close()
            route.clear()
            route.add(Destination.Home)
            saveRoute()
            showDestination()
            unconditionallyDiscard(stageId)
            return
        }
        val review = (mutablePage.value as? ProductPage.Progress)?.review
        val reviewedPlan = installedPlan.takeIf { review != null }
        val androidRejected = outcome == Outcome.Failed && !app.isTelevisionDevice() &&
            (problem == ProductProblem.AndroidRejected || problem == ProductProblem.Downgrade ||
                (problem == ProductProblem.SignatureConflict && operation.packageName == app.packageName))
        val returnToReview = outcome == Outcome.Canceled || androidRejected
        if (returnToReview && review != null && reviewedPlan != null) {
            mutablePage.value = ProductPage.Review(review)
            return
        }
        if (outcome == Outcome.Installed && reviewedPlan != null) {
            val installedRelation = inspector.installedRelation(reviewedPlan)
            if (installedRelation == InstalledRelation.REINSTALL || installedRelation == InstalledRelation.UPDATE) {
                savedState.remove<Boolean>(REVIEW_ALTERNATE_ARCHIVE)
                showReview(reviewedPlan, installedRelation = installedRelation)
                return
            }
        }
        plan = null
        val reviewId = operation.fileId.takeIf { androidRejected } ?: savedState.get<String>(REVIEW_FILE)
        if (returnToReview && (reviewId != null || androidRejected)) {
            if (reviewId != null) savedState[REVIEW_FILE] = reviewId
            unconditionallyDiscard(stageId)
            restoreSession()
            return
        }
        val retryable = outcome == Outcome.Canceled || outcome == Outcome.Failed && problem?.canRetry == true
        val retryGroup = operation.fileId == null && retryable &&
            latestSources.size > 1 && latestSources.all(::hasReadGrant)
        if (!retryGroup) latestSources = emptyList()
        latestFileName = operation.fileName ?: snapshot.files.find { it.id == operation.fileId }?.filename
        clearReview()
        val knownInstall = observedInstall?.let { snapshot.knownAppInstall(it.packageName, it.signerFingerprints) ?: it }
        val resultReview = if (review != null && knownInstall != null && review.packageName == knownInstall.packageName) {
            review.copy(
                installedMinSdk = knownInstall.minSdk ?: review.installedMinSdk,
                firstInstalledAtMillis = knownInstall.firstInstalledAtMillis ?: review.firstInstalledAtMillis,
                installSource = installed?.installSource ?: review.installSource,
            )
        } else review
        mutablePage.value = ProductPage.Result(
            ProductResult(
                outcome = outcome.toProduct(), appLabel = operation.label, problem = problem,
                canRetry = retryGroup || retryable && availableFile(record) != null,
                canOpenApp = outcome == Outcome.Installed && canLaunch(operation),
                diagnostic = code, fileName = latestFileName,
                abiIssue = if (problem == ProductProblem.Incompatible && installedPlan != null) {
                    AbiCompatibilityIssue(installedPlan.nativeAbis, Build.SUPPORTED_ABIS.toList())
                } else null,
            ),
            review = resultReview,
        )
        unconditionallyDiscard(stageId)
    }

    private fun Operation.participating() = usageEpoch != null && usageEpoch == analytics.consentEpoch()

    private fun operationFormat(operation: Operation): AnalyticsFormat? =
        AnalyticsFormat.entries.find { it.name == operation.usageFormat }

    private fun canLaunch(operation: Operation): Boolean =
        operation.launchActivity != null || (Build.VERSION.SDK_INT >= 33 && operation.launchable) ||
            app.productLaunchIntent(operation.packageName) != null

    private fun retry(historyId: String?) {
        if (snapshot.active != null || unknownSession || busy) return
        analytics.track(AnalyticsEvent.RETRY, currentScreen)
        val record = if (historyId == null) latestRecord else snapshot.history.firstOrNull { it.operation.id == historyId }
        val file = record?.let(::availableFile)
        val sources = when {
            file != null -> listOf(file.uri.toUri())
            historyId == null -> latestSources
            else -> emptyList()
        }
        if (sources.isNotEmpty() && sources.all(::hasReadGrant)) {
            val preview = file?.let {
                val row = libraryFiles(listOf(it)).single()
                val installed = installedPackages?.get(row.packageName)
                val application = if (installed == null) row.packageName?.let(::installedApplication) else null
                fileReviewPreview(row.copy(
                    installed = installed != null || application != null,
                    installedIcon = installed?.icon,
                    installedAppLabel = installed?.label,
                    systemApp = installed?.systemApp ?: (application?.isSystemApp() == true),
                    installSource = installed?.installSource,
                ))
            }
            inspect(sources, source = AnalyticsSource.RETRY, initialReview = preview)
        } else chooseDocument(retrying = true)
    }

    private fun requestFileInstall(id: String) {
        val files = mutablePage.value as? ProductPage.Files ?: return
        val file = files.files.firstOrNull { it.id == id && it.available } ?: return
        if (!file.isInstalledVersion) openFile(id, FileRequest.Install)
    }

    private fun performInstalledAppAction(packageName: String?, effect: (String) -> ProductEffect) {
        if (packageName == null || busy || snapshot.active != null || unknownSession) return
        if (installedApplication(packageName) != null) emit(effect(packageName)) else refreshDeviceFiles()
    }

    private fun openFile(id: String, request: FileRequest = FileRequest.Review) {
        if (busy || snapshot.active != null || unknownSession) return
        val library = mutablePage.value as? ProductPage.Files
        val appsFile = library?.files?.firstOrNull { it.id == id }
        val isInstalledSelf = library?.tab == ProductTab.Files && appsFile?.isInstalledVersion == true &&
            requiresPlaySelfUpdate(appsFile.packageName)
        if (appsFile != null && (appsFile.installedOnly || isInstalledSelf)) {
            if (request == FileRequest.Review) {
                appsFile.packageName?.let { showInstalledAppDetails(it, appsFile) }
            }
            return
        }
        val alternateArchive = appsFile != null && !appsFile.isInstalledVersion &&
            !(appsFile.versionCode != null && appsFile.versionCode == appsFile.installedVersionCode) && (
            appsFile.isDifferentVersion || library.files.any {
                it.packageName == appsFile.packageName && it.isInstalledVersion
            }
        )
        val initialReview = fileReviewPreview(id)
        listedDeviceFiles[id]?.let { file ->
            val uri = id.toUri()
            if (DevicePackageFiles.resolve(app, uri) == null) {
                refreshDeviceFiles()
            } else {
                returnToFolder = false
                picker.close()
                inspect(uri, sourceLabel = file.sourceLabel, request = request, initialReview = initialReview,
                    alternateArchive = alternateArchive)
            }
            return
        }
        val file = snapshot.files.firstOrNull { it.id == id } ?: return
        if (fileAvailable(file)) {
            savedState.remove<String>(RELINK_FILE)
            returnToFolder = pickerPage.value != null
            picker.close()
            inspect(file.uri.toUri(), request = request, initialReview = initialReview, alternateArchive = alternateArchive)
        } else chooseDocument(file.id)
    }

    private fun showInstalledAppAfterMissingSplits(archive: ProductReview): Boolean {
        val packageName = archive.packageName?.takeIf { archive.installedOnDevice } ?: return false
        if (installedApplication(packageName) == null) return false
        latestSources = emptyList()
        latestFileName = null
        showInstalledAppDetails(packageName, launcherApps.firstOrNull { it.packageName == packageName }, archive)
        return true
    }

    private fun showInstalledAppDetails(packageName: String, launcher: ProductFile?, archive: ProductReview? = null) {
        val indexed = installedPackages?.get(packageName)
        val details = indexed?.details
        val minSdk = details?.minSdk ?: launcher?.minSdk ?: archive?.installedMinSdk
        val label = launcher?.appsDisplayName ?: indexed?.label ?: archive?.installedAppLabel
        val systemApp = launcher?.systemApp ?: indexed?.systemApp ?: isInstalledSystemApp(packageName)
        val installSource = indexedInstallSource(packageName) ?: archive?.installSource
            ?: readInstalledSource(packageName, systemApp)
        val fromPlayStore = installSource == AppInstallSource.GooglePlay
        val preview = ProductReview(
            appLabel = label ?: packageName, fileName = "", packageName = packageName, format = "", sizeBytes = launcher?.sizeBytes,
            icon = launcher?.installedIcon ?: indexed?.icon ?: archive?.icon, installedAppLabel = label,
            canOpenApp = indexed?.canOpenApp ?: (launcher != null || archive?.canOpenApp == true),
            relation = ProductRelation.Update, installedOnDevice = true, installedOnly = true,
            version = details?.version ?: launcher?.version, minSdk = minSdk,
            modifiedAtMillis = launcher?.modifiedAtMillis,
            firstInstalledAtMillis = details?.firstInstalledAtMillis ?: launcher?.addedAtMillis ?: archive?.firstInstalledAtMillis,
            installedMinSdk = minSdk,
            installedPermissions = details?.permissions ?: archive?.installedPermissions,
            installSource = installSource,
            installedBaseApkPath = installedBaseApkPath(packageName, details),
            canShare = !systemApp && !fromPlayStore && InstalledApkProvider.shareUri(app, packageName) != null,
            systemApp = systemApp,
        )
        val page = ProductPage.Review(preview)
        mutablePage.value = page
        viewModelScope.launch {
            val refreshed = withContext(Dispatchers.IO) {
                // Grants may change independently of the app version or its saved metadata.
                val info = installedPackageInfo(packageName, signingInfoFlag or PackageManager.GET_PERMISSIONS) ?: return@withContext null
                val application = info.applicationInfo
                val installedLabel = label ?: application?.let(::loadInstalledLabel)
                val refreshedMinSdk = application?.supportedMinSdk()?.takeIf { it > 0 } ?: preview.installedMinSdk
                val updated = preview.copy(
                    appLabel = installedLabel ?: packageName,
                    installedAppLabel = installedLabel,
                    icon = preview.icon ?: application?.let(::loadInstalledIcon),
                    sizeBytes = preview.sizeBytes ?: application?.let(::installedAppSize),
                    canOpenApp = preview.canOpenApp || app.productLaunchIntent(packageName) != null,
                    version = info.versionName ?: PackageInfoCompat.getLongVersionCode(info).toString(),
                    minSdk = refreshedMinSdk, installedMinSdk = refreshedMinSdk,
                    modifiedAtMillis = info.lastUpdateTime.takeIf { it > 0 },
                    firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 } ?: preview.firstInstalledAtMillis,
                    installedPermissions = readInstalledPermissions(info),
                    installedBaseApkPath = application?.sourceDir ?: preview.installedBaseApkPath,
                )
                updated to KnownAppInstall(packageName, info.apkSignerFingerprints(), updated.installedMinSdk, updated.firstInstalledAtMillis)
            }
            if (mutablePage.value === page) {
                if (refreshed == null) {
                    refreshDeviceFiles()
                } else {
                    val (updated, observedInstall) = refreshed
                    val remembered = snapshot.rememberAppInstall(observedInstall)
                        .knownAppInstall(packageName, observedInstall.signerFingerprints)
                    mutablePage.value = page.copy(packageReview = updated.copy(
                        minSdk = updated.minSdk ?: remembered?.minSdk,
                        installedMinSdk = updated.installedMinSdk ?: remembered?.minSdk,
                        firstInstalledAtMillis = remembered?.firstInstalledAtMillis ?: updated.firstInstalledAtMillis,
                    ))
                    rememberViewedInstall(observedInstall)
                }
            }
        }
    }

    private fun fileReviewPreview(id: String): ProductReview? {
        val files = when (val page = mutablePage.value) {
            is ProductPage.Files -> page.files
            is ProductPage.Home -> page.recent
            else -> return null
        }
        val file = files.firstOrNull { it.id == id && it.available } ?: return null
        return fileReviewPreview(file)
    }

    private fun fileReviewPreview(file: ProductFile): ProductReview {
        val archive = file.archiveDetails
        val signers = archive?.signerFingerprints.orEmpty()
        // Identifying our current build for display does not assign it as the original installer.
        val ownReinstall = !requiresPlaySelfUpdate(file.packageName) && file.packageName == app.packageName &&
            file.versionCode == BuildConfig.VERSION_CODE.toLong() &&
            (signers.isEmpty() || signers.toSet() == ownSignerFingerprints)
        val indexed = installedPackages?.get(file.packageName)
        // The fast scan provides display hints. Match them against Android's current installed identity
        // before showing related app controls; installation and removal still require full inspection.
        val matchingInstalledApk = file.format == "APK" &&
            file.packageName != null && file.versionCode != null && signers.isNotEmpty() &&
            inspector.installedRelation(file.packageName, file.versionCode, signers, emptySet()) == InstalledRelation.REINSTALL
        val showIdentity = ownReinstall || matchingInstalledApk ||
            (file.showsInstalledIdentity && file.installedArchiveCertificateMatches != false)
        val ownApp = app.applicationInfo.takeIf { ownReinstall }
        val installed = indexed.takeIf { showIdentity }
        val details = installed?.details
        val liveApp = ownApp ?: file.packageName?.takeIf { matchingInstalledApk && installed == null }
            ?.let(::installedApplication)
        val installedLabel = file.installedAppLabel.takeIf { showIdentity } ?: installed?.label
            ?: liveApp?.let(::loadInstalledLabel)
        val systemApp = file.systemApp || installed?.systemApp == true || liveApp?.isSystemApp() == true
        val installSource = file.packageName?.takeIf { showIdentity }?.let { packageName ->
            file.reportedInstallSource?.takeUnless { it == AppInstallSource.PackageFile }
                ?: indexedInstallSource(packageName) ?: readInstalledSource(packageName, systemApp)
        }
        return ProductReview(
            appLabel = installedLabel ?: file.appsDisplayName,
            fileName = file.name,
            packageName = file.packageName,
            format = file.format.replace('_', ' '),
            sizeBytes = file.sizeBytes,
            version = file.version,
            minSdk = file.minSdk,
            icon = file.installedIcon.takeIf { showIdentity } ?: installed?.icon ?: liveApp?.let(::loadInstalledIcon),
            signerFingerprints = signers,
            installedAppLabel = installedLabel,
            installedOnDevice = showIdentity,
            installSource = installSource,
            installedBaseApkPath = file.packageName?.takeIf { installSource == AppInstallSource.GooglePlay }
                ?.let { installedBaseApkPath(it, details) },
            canOpenApp = ownReinstall || installed?.canOpenApp == true ||
                (matchingInstalledApk && installed == null && file.packageName?.let { app.productLaunchIntent(it) } != null),
            addedAtMillis = file.addedAtMillis,
            modifiedAtMillis = file.modifiedAtMillis,
            fileLocation = archive?.location ?: file.sourceLabel,
            installedMinSdk = details?.minSdk ?: liveApp?.supportedMinSdk(),
            firstInstalledAtMillis = details?.firstInstalledAtMillis,
            installedPermissions = details?.permissions,
            canShare = file.canShare,
            systemApp = systemApp,
        )
    }

    private fun shareFile(id: String) {
        if (busy || snapshot.active != null || unknownSession) return
        val discovered = deviceFiles[id]
        if (discovered == null) {
            withFile(id) { shareArchive(it.uri.toUri(), packageFileFormat(it.filename) ?: it.format, it.filename) }
            return
        }
        val files = mutablePage.value as? ProductPage.Files ?: return
        val row = files.files.firstOrNull { it.id == id && it.canShare } ?: return
        shareArchive(discovered.id.toUri(), discovered.format, discovered.name, row.appsDisplayName)
    }

    private fun shareReviewedFile() {
        if (snapshot.active != null || unknownSession) return
        val page = mutablePage.value
        val details = when (page) {
            is ProductPage.Review -> page.packageReview.takeIf { !busy || page.inspecting }
            is ProductPage.Result -> page.review?.takeIf { page.result.reviewFailure }
            else -> null
        } ?: return
        if (details.systemApp) return
        if (details.canSharePlayStoreLink) {
            val packageName = details.packageName ?: return
            emit(ProductEffect.SharePlayStoreLink(packageName, details.appLabel))
        } else if (details.canShare && details.installedOnly) {
            val packageName = details.packageName ?: return
            if (preparingInstalledShare?.isActive == true) return
            preparingInstalledShare = viewModelScope.launch {
                val attachment = InstalledApkProvider.prepareShare(app, packageName)
                val current = (mutablePage.value as? ProductPage.Review)?.packageReview
                if (current?.packageName != packageName || !current.installedOnly || current.canSharePlayStoreLink) return@launch
                if (attachment != null) {
                    emit(ProductEffect.Share(attachment.uri, attachment.format, attachment.filename, current.appLabel))
                } else if (InstalledApkProvider.shareUri(app, packageName) == null) {
                    reportUnavailableShare()
                } else {
                    emit(ProductEffect.ShareFileUnavailable)
                }
            }
        } else if (details.canShare) {
            val source = if (page is ProductPage.Review && !page.inspecting && !page.awaitingArchiveInstall) {
                plan?.sources?.singleOrNull()
            } else latestSource
            if (source == null) {
                reportUnavailableShare()
                return
            }
            val extension = packageFileFormat(details.fileName)
            val format = if (details.format == "APKS" && extension == "APK+") extension
                else details.format.ifBlank { extension.orEmpty() }
            shareArchive(source, format, details.fileName, details.appLabel.takeIf { details.fileName.isNotBlank() })
        }
    }

    private fun shareArchive(uri: Uri, format: String, fileName: String, appLabel: String? = null) {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT && hasReadGrant(uri)) {
            emit(ProductEffect.Share(uri, format, fileName, appLabel))
            return
        }
        reportUnavailableShare()
    }

    private fun reportUnavailableShare() {
        when (val page = mutablePage.value) {
            is ProductPage.Files -> refreshDeviceFiles()
            is ProductPage.Review -> mutablePage.value = page.copy(packageReview = page.packageReview.copy(canShare = false))
            else -> Unit
        }
        emit(ProductEffect.ShareFileUnavailable)
    }

    private fun withFile(id: String, block: (SelectedFile) -> Unit) {
        if (busy || snapshot.active != null || unknownSession) return
        val file = snapshot.files.firstOrNull { it.id == id } ?: return
        if (fileAvailable(file)) block(file) else {
            latestSources = listOf(file.uri.toUri())
            latestFileName = file.filename
            latestRecord = null
            showFailure(ProductProblem.Unreadable, "source_grant_unavailable", retry = false, reviewFailure = true, recordInspection = false)
        }
    }

    private fun removeFile(id: String) {
        if (busy || snapshot.active != null) return
        val file = snapshot.files.firstOrNull { it.id == id } ?: return
        changeJournal(
            transform = { it.copy(files = it.files.filterNot { file -> file.id == id }) },
            after = {
                analytics.track(AnalyticsEvent.FILE_REMOVED, currentScreen, file.format.analyticsFormat())
                releaseReadGrant(file.uri)
                setFeedback(R.string.state_removed, file.filename)
            },
        )
    }

    private fun deleteFile(request: ProductAction.DeleteFile) {
        if (busy || snapshot.active != null || unknownSession) return
        val page = mutablePage.value as? ProductPage.Files ?: return
        val file = page.files.firstOrNull { it.id == request.id && it.available && !it.installedOnly }
        if (file == null || file.sizeBytes != request.sizeBytes || file.modifiedAtMillis != request.modifiedAtMillis) {
            setFeedback(R.string.library_delete_file_failed)
            return
        }
        val source = deviceFiles[file.id]?.id ?: snapshot.files.firstOrNull { it.id == file.id }?.uri
        if (source == null) {
            setFeedback(R.string.library_delete_file_failed)
            return
        }
        pendingFileDeletion = null
        deleteFile(file, source.toUri())
    }

    fun deleteFileDocument(document: Uri?, flags: Int) {
        val pending = pendingFileDeletion ?: return
        pendingFileDeletion = null
        if (document == null || busy || snapshot.active != null || unknownSession || mutablePage.value !is ProductPage.Files) return
        if (documentKey(document.toString()) != documentKey(pending.document.toString())) {
            setFeedback(R.string.library_delete_file_pick_same)
        } else if (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == 0) {
            setFeedback(R.string.library_delete_file_failed)
        } else deleteFile(pending.file, pending.source, document)
    }

    private fun deleteFile(file: ProductFile, source: Uri, document: Uri? = null) {
        busy = true
        viewModelScope.launch {
            try {
                when (val result = withContext(Dispatchers.IO) { deletePackageFile(app, source, file, document) }) {
                    is PackageFileDeletion.Deleted -> finishFileDeletion(result.sources)
                    is PackageFileDeletion.NeedsGrant -> if (document == null) {
                        pendingFileDeletion = PendingFileDeletion(file, source, result.document)
                        emit(ProductEffect.GrantFileDeletion(result.document))
                    } else setFeedback(R.string.library_delete_file_failed)
                    PackageFileDeletion.Failed -> setFeedback(R.string.library_delete_file_failed)
                }
            } finally {
                busy = false
            }
        }
    }

    private suspend fun finishFileDeletion(sources: Set<Uri>) {
        cancelDeviceScan()
        val removedUris = sources.mapTo(mutableSetOf(), Uri::toString)
        val removedKeys = removedUris.mapTo(mutableSetOf(), ::documentKey)
        val remembered = snapshot.files.filter { documentKey(it.uri) in removedKeys || it.sharedFileUri in removedUris }
        val rememberedIds = remembered.mapTo(mutableSetOf(), SelectedFile::id)
        val removedReviews = cachedReviews.filter { (uri, cached) ->
            cached.fileId in rememberedIds || documentKey(uri.toString()) in removedKeys
        }.values
        removedReviews.forEach { unconditionallyDiscard(it.plan.operationId) }
        if (remembered.isNotEmpty()) {
            snapshot = snapshot.copy(files = snapshot.files.filterNot { it.id in rememberedIds })
            try {
                snapshot = journal.edit { state -> state.copy(files = state.files.filterNot { it.id in rememberedIds }) }
            } catch (_: IOException) {
                // The archive is already gone. Keep the current list in sync even if the journal write fails.
            }
            remembered.forEach { releaseReadGrant(it.uri) }
        }
        deviceFiles = deviceFiles - removedUris
        newDeviceFileIds = newDeviceFileIds - removedUris
        when (savedState.get<String>(FEEDBACK)) {
            app.getString(R.string.library_delete_file_failed),
            app.getString(R.string.library_delete_file_pick_same) -> savedState.remove<String>(FEEDBACK)
        }
        scanDeviceFiles()
        refreshLibrary()
    }

    private fun back() {
        val page = mutablePage.value
        if (page is ProductPage.Review && page.inspecting) {
            cancel()
            return
        }
        when (page) {
            // The progress UI handles cancellable Back with the same confirmation as its cancel button.
            is ProductPage.Progress -> if (unknownSession ||
                (app.isTelevisionDevice() && snapshot.active?.confirmationStarted == true)
            ) emit(ProductEffect.LeaveInstaller)
            is ProductPage.Review, is ProductPage.Result -> {
                if (unknownSession || snapshot.active != null) return
                if (page is ProductPage.Review && !page.packageReview.installedOnly) analytics.track(AnalyticsEvent.REVIEW_LEFT,
                    AnalyticsScreen.REVIEW, plan?.let { AnalyticsFormat.valueOf(it.format.name) })
                val outcome = (page as? ProductPage.Result)?.result?.outcome
                val installationChanged = latestRecord?.outcome in setOf(Outcome.Installed, Outcome.Partial) ||
                    outcome in setOf(ProductOutcome.Installed, ProductOutcome.Partial)
                val resumeFolder = returnToFolder && outcome !in setOf(ProductOutcome.Installed, ProductOutcome.Partial)
                returnToFolder = false
                val toDiscard = plan
                plan = null
                latestRecord = null
                latestSources = emptyList()
                latestFileName = null
                clearReview()
                if (destination.isLibrary) {
                    if (!app.isTelevisionDevice() || installationChanged) refreshDeviceFiles()
                    else showNavigationDestination(destination)
                } else showDestination()
                if (resumeFolder) picker.open()
                if (toDiscard != null) viewModelScope.launch { discardUnlessCached(toDiscard) }
            }
            else -> {
                if (route.size > 1) {
                    route.removeAt(route.lastIndex)
                    saveRoute()
                }
                showDestination()
            }
        }
    }

    private fun cancelUnrequestedTvApkRead(onCanceled: () -> Unit): Boolean {
        val review = mutablePage.value as? ProductPage.Review ?: return false
        val preparation = work ?: return false
        if (!busy || !app.isTelevisionDevice() || !review.inspecting || !review.canQueueInstall ||
            review.requestedAction != null || review.packageReview.format != "APK" || review.unpackingBundle
        ) return false
        cancel()
        picker.close()
        viewModelScope.launch {
            preparation.join()
            onCanceled()
        }
        return true
    }

    private fun selectTab(tab: ProductTab) {
        if (cancelUnrequestedTvApkRead { selectTab(tab) }) return
        if (busy || snapshot.active != null || unknownSession) return
        when (val current = mutablePage.value) {
            is ProductPage.Home, is ProductPage.Files, is ProductPage.History, is ProductPage.Transfer -> Unit
            is ProductPage.Settings -> if (!app.isTelevisionDevice()) return
            is ProductPage.Review -> {
                if (!app.isTelevisionDevice() || current.inspecting || current.requestedAction != null) return
                back()
                picker.close()
            }
            is ProductPage.Result -> {
                if (!app.isTelevisionDevice() || !current.canNavigateTv) return
                back()
                picker.close()
            }
            else -> return
        }
        val to = when (tab) {
            ProductTab.Home -> Destination.Home
            ProductTab.Apks -> Destination.Apks
            ProductTab.Files -> Destination.Files
            ProductTab.Transfer -> Destination.Transfer
            ProductTab.History -> Destination.History
        }
        if (to == destination) return
        route.clear()
        route.add(Destination.Home)
        if (to != Destination.Home) route.add(to)
        saveRoute()
        showNavigationDestination(to)
    }

    private fun navigate(to: Destination) {
        if (cancelUnrequestedTvApkRead { navigate(to) }) return
        if (busy || snapshot.active != null || unknownSession) return
        val current = mutablePage.value
        if (to == Destination.Settings && app.isTelevisionDevice()) {
            when (current) {
                is ProductPage.Review -> {
                    if (current.inspecting || current.requestedAction != null) return
                    back()
                    picker.close()
                }
                is ProductPage.Result -> {
                    if (!current.canNavigateTv) return
                    back()
                    picker.close()
                }
                else -> Unit
            }
        }
        if (to != destination) {
            route.add(to)
            saveRoute()
        }
        showNavigationDestination(to)
    }

    private fun showNavigationDestination(to: Destination) {
        if (to.isLibrary || to == Destination.Home) {
            val hasDeviceAccess = DevicePackageFiles.hasAccess(app)
            if (installedPackages == null || pendingLauncherInspection ||
                hasDeviceAccess && (!initialAppsScanComplete || pendingArchiveInspection) ||
                !hasDeviceAccess && scanningSharedStorage
            ) scanDeviceFiles()
        }
        showDestination()
    }

    private fun refreshDeviceFiles(manual: Boolean = false) {
        scanDeviceFiles(manual)
        showDestination()
    }

    private fun cancelDeviceScanForReview() {
        // The TV can open a discovered file before the initial scan completes.
        // Keep the rows already shown so Back can restore the selected file immediately.
        if (app.isTelevisionDevice() && DevicePackageFiles.hasAccess(app) &&
            !initialAppsScanComplete && pendingDeviceFiles.isNotEmpty()
        ) {
            deviceFiles = pendingDeviceFiles
        }
        cancelDeviceScan()
    }

    private fun cancelDeviceScan() {
        deviceScan?.cancel()
        deviceScan = null
        manualDeviceRefresh = null
        pendingDeviceFiles = emptyMap()
    }

    private suspend fun restoreDeviceAppsIndex() {
        if (!DevicePackageFiles.enabled) return
        val cached = appsIndex.read() ?: return
        val hasAccess = DevicePackageFiles.hasAccess(app)
        val launchers = if (destination == Destination.Home && snapshot.active == null) {
            preloadLargestAppIcon(cached.launchers)
        } else cached.launchers
        // A shared-file grant is not needed for installed launchers. Do not restore archived
        // paths or non-launcher package records when that grant has been revoked.
        if (initialAppsScanComplete || deviceFiles.isNotEmpty()) return
        val stillHasAccess = hasAccess && DevicePackageFiles.hasAccess(app)
        val launcherNames = launchers.mapNotNull(ProductFile::packageName).toSet()
        val restoredInstalled = if (stillHasAccess) cached.installed
            else cached.installed.filterKeys { it in launcherNames }
        deviceFiles = if (stillHasAccess) cached.archives.associateBy(ProductFile::id) else emptyMap()
        launcherApps = launchers
        launcherScanLocales = cached.launcherLocales
        pendingLauncherInspection = launchers.any { it.installedIcon == null ||
            restoredInstalled[it.packageName]?.details == null }
        installedPackages = restoredInstalled
        archiveSplitRequirementsIndexed = stillHasAccess && cached.archiveSplitRequirementsIndexed
        pendingArchiveInspection = stillHasAccess && cached.archives.any { it.requiresAdditionalApks == null ||
            it.format == "APK" && !it.archiveIconChecked }
        initialAppsScanComplete = stillHasAccess
        if (!stillHasAccess && (cached.archives.isNotEmpty() || restoredInstalled.size != cached.installed.size)) {
            appsIndex.save(DeviceAppsSnapshot(emptyList(), launchers, restoredInstalled,
                launcherLocales = cached.launcherLocales))
        }
        refreshAppsAfterScan()
    }

    private suspend fun preloadLargestAppIcon(launchers: List<ProductFile>): List<ProductFile> {
        val largest = summarizeLauncherStorage(launchers).largest ?: return launchers
        val packageName = largest.packageName ?: return launchers
        val icon = withTimeoutOrNull(HOME_PRELOAD_TIMEOUT_MILLIS) {
            withContext(Dispatchers.IO) { installedApplication(packageName)?.let(::loadInstalledIcon) }
        } ?: return launchers
        return launchers.map { if (it.id == largest.id) it.copy(installedIcon = icon) else it }
    }

    private fun scanDeviceFiles(manual: Boolean = false) {
        val hasDeviceAccess = DevicePackageFiles.hasAccess(app)
        if (deviceScan?.isActive == true && scanningSharedStorage != hasDeviceAccess) cancelDeviceScan()
        if (DevicePackageFiles.enabled && !hasDeviceAccess) {
            if (initialAppsScanComplete || deviceFiles.isNotEmpty()) viewModelScope.launch { appsIndex.clear() }
            deviceFiles = emptyMap()
            initialAppsScanComplete = false
            archiveSplitRequirementsIndexed = false
            pendingArchiveInspection = false
            newDeviceFileIds = emptySet()
        }
        // A canceled scan can already have useful, revision-checked previews in its partial results.
        val previousFiles = listedDeviceFiles
        if (manual && manualDeviceRefresh == null) {
            // A scan that started earlier may have already passed the folder that just changed.
            cancelDeviceScan()
            manualDeviceRefresh = ManualDeviceRefresh(TimeSource.Monotonic.markNow(), deviceFiles.keys)
        }
        if (deviceScan?.isActive != true) {
            val scanSnapshot = snapshot
            val locales = androidx.core.os.ConfigurationCompat.getLocales(app.resources.configuration).toLanguageTags()
            val previousLauncherApps = launcherApps.associateBy(ProductFile::packageName)
            val previousInstalled = installedPackages.orEmpty()
            val reuseLauncherLabels = launcherScanLocales == locales
            val refreshInstalledApps = manual && destination == Destination.Files
            val prioritizeLaunchers = destination == Destination.Files || installedPackages == null
            val publishBeforeInspection = hasDeviceAccess &&
                (manual && destination == Destination.Apks || !manual && pendingArchiveInspection)
            val publishPartialResults = hasDeviceAccess && !manual && !publishBeforeInspection
            val progressiveTvScan = hasDeviceAccess && !manual && !initialAppsScanComplete &&
                app.isTelevisionDevice()
            // Reuse completed per-file inspections when the TV's first scan was paused for a review.
            val reuseArchiveMetadata = archiveSplitRequirementsIndexed || progressiveTvScan
            val showSystemApps = snapshot.showSystemApps
            scanningSharedStorage = hasDeviceAccess
            deviceScan = viewModelScope.launch {
                val scanJob = currentCoroutineContext()[Job]
                try {
                    val (files, installed) = withContext(Dispatchers.IO) {
                        val scope = currentCoroutineContext()
                        val savedPackages = scanSnapshot.files.mapNotNull { file ->
                            scope.ensureActive()
                            file.packageName ?: scanSnapshot.history.firstOrNull {
                                it.operation.fileId == file.id
                            }?.operation?.packageName
                        }.toSet()
                        val discovered = linkedMapOf<String, ProductFile>()
                        val installed = mutableMapOf<String, InstalledAppPreview>()
                        val permissionLabels = mutableMapOf<String, String?>()
                        val launcherScan = async(start = if (prioritizeLaunchers) CoroutineStart.UNDISPATCHED else CoroutineStart.DEFAULT) {
                            val launcherScope = currentCoroutineContext()
                            val replacedLaunchers = previousLauncherApps.keys.toMutableSet()
                            scanLauncherApps(previousLauncherApps, previousInstalled, reuseLauncherLabels,
                                showSystemApps, installed, permissionLabels, launcherScope::ensureActive) { rows, first, pending ->
                                val checkpoint = withContext(Dispatchers.Main) {
                                    if (first && refreshInstalledApps) {
                                        manualDeviceRefresh?.let { delay(600.milliseconds - it.startedAt.elapsedNow()) }
                                    }
                                    if (first && pending && startupInstalledStorage == null && launcherApps.isNotEmpty()) {
                                        startupInstalledStorage = summarizeLauncherStorage(launcherApps)
                                    }
                                    replacedLaunchers.addAll(rows.map(ProductFile::packageName))
                                    launcherApps = rows
                                    launcherScanLocales = locales
                                    pendingLauncherInspection = pending
                                    installedPackages = installedPackages.orEmpty().filterKeys { it !in replacedLaunchers } + installed
                                    if (!pending) startupInstalledStorage = null
                                    if (first && refreshInstalledApps && manualDeviceRefresh != null) {
                                        completedDeviceRefreshes++
                                        manualDeviceRefresh = null
                                    }
                                    if (!manual || manualDeviceRefresh == null) refreshAppsAfterScan()
                                    // Keep the installed inventory even if archive inspection is interrupted.
                                    if (!pending && DevicePackageFiles.enabled) {
                                        val access = DevicePackageFiles.hasAccess(app)
                                        val launcherNames = rows.mapNotNull(ProductFile::packageName).toSet()
                                        DeviceAppsSnapshot(
                                            if (access) deviceFiles.values.toList() else emptyList(), rows,
                                            if (access) installedPackages.orEmpty()
                                            else installedPackages.orEmpty().filterKeys { it in launcherNames },
                                            access && archiveSplitRequirementsIndexed, launcherLocales = locales,
                                        )
                                    } else null
                                }
                                checkpoint?.let { appsIndex.save(it) }
                            }
                        }
                        val roots = if (hasDeviceAccess) DevicePackageFiles.roots(app) else emptyList()
                        val folders = mutableMapOf<File?, Uri?>()
                        val filesToInspect = mutableListOf<Pair<File, ProductFile>>()
                        val filesToReadAddedDates = mutableListOf<File>()
                        val packages = scanDevicePackages(roots, scope::ensureActive)
                        val batches = if (publishPartialResults) firstDeviceScanBatches(packages) else packages.chunked(200)
                        for (batch in batches) {
                            var changed = false
                            val addedDates = if (publishBeforeInspection) emptyMap()
                            else DevicePackageFiles.indexedAddedDates(app, batch, scope::ensureActive)
                            for (file in batch) {
                                scope.ensureActive()
                                val name = safeDisplayFileName(file.name) ?: continue
                                val metadata = DevicePackageFiles.readFileMetadata(file)
                                val modifiedAt = metadata.modifiedAtMillis
                                val uri = DevicePackageFiles.uri(app, file)
                                val id = uri.toString()
                                val bytes = metadata.sizeBytes
                                val cached = previousFiles[id]?.takeIf {
                                    reuseArchiveMetadata && it.archiveDetails != null &&
                                        it.requiresAdditionalApks != null &&
                                        modifiedAt != null && it.sizeBytes == bytes && it.modifiedAtMillis == modifiedAt
                                }
                                if (publishBeforeInspection && (cached == null || cached.addedAtMillis == null)) {
                                    filesToReadAddedDates.add(file)
                                }
                                val addedAt = addedDates[file.path] ?:
                                    cached?.addedAtMillis?.takeIf { publishBeforeInspection } ?: metadata.createdAtMillis
                                val row = if (cached != null) cached.copy(addedAtMillis = addedAt) else {
                                    val folder = folders.getOrPut(file.parentFile) {
                                        if (Build.VERSION.SDK_INT >= 26) {
                                            runCatching { DevicePackageFiles.folderDocumentUri(app, file, roots) }.getOrNull()
                                        } else null
                                    }
                                    ProductFile(id, name, packageExtension(file)!!, bytes,
                                        modifiedAt ?: 0L, sourceLabel = safeDisplayFileName(file.parentFile?.name),
                                        discovered = true, addedAtMillis = addedAt, modifiedAtMillis = modifiedAt,
                                        archiveDetails = ArchiveDetails(safeDisplayFileName(file.parent), folder?.toString(), emptyList()),
                                    )
                                }
                                if (cached == null || (row.format == "APK" && !row.archiveIconChecked)) {
                                    filesToInspect.add(file to row)
                                }
                                discovered[id] = row
                                if (previousFiles[id] != row) changed = true
                            }
                            if (publishPartialResults && changed) {
                                // Keep cached entries during the walk, and publish new downloads before
                                // the slower metadata pass finishes. The completed walk removes absent files.
                                val pendingFiles = previousFiles + discovered
                                withContext(Dispatchers.Main) {
                                    if (DevicePackageFiles.hasAccess(app)) {
                                        pendingDeviceFiles = pendingFiles
                                        if (destination != Destination.Files) refreshAppsAfterScan()
                                    }
                                }
                            }
                        }
                        // Release the refresh lock as soon as the filesystem inventory is authoritative.
                        // Only the changed or incomplete rows need background package inspection.
                        if (publishBeforeInspection) {
                            val inventory = discovered.toMap()
                            withContext(Dispatchers.Main) {
                                manualDeviceRefresh?.let { delay(600.milliseconds - it.startedAt.elapsedNow()) }
                                val access = DevicePackageFiles.hasAccess(app)
                                publishDeviceInventory(inventory, access)
                                pendingArchiveInspection = access && filesToInspect.isNotEmpty()
                                refreshAppsAfterScan()
                            }
                        }
                        if (filesToReadAddedDates.isNotEmpty()) {
                            val dates = DevicePackageFiles.indexedAddedDates(app, filesToReadAddedDates, scope::ensureActive)
                            val datedRows = filesToReadAddedDates.mapNotNull { file ->
                                val id = DevicePackageFiles.uri(app, file).toString()
                                val row = discovered[id] ?: return@mapNotNull null
                                val date = dates[file.path] ?: return@mapNotNull null
                                row.copy(addedAtMillis = date).also { discovered[id] = it }
                            }
                            if (datedRows.isNotEmpty()) withContext(Dispatchers.Main) {
                                if (DevicePackageFiles.hasAccess(app)) {
                                    deviceFiles = deviceFiles + datedRows.associateBy(ProductFile::id)
                                    refreshAppsAfterScan()
                                }
                            }
                        }
                        // Bundle previews may have to decompress a base APK. Keep them off the discovery path
                        // and limit concurrent reads and temporary files.
                        // Show quick APK previews before a large compressed bundle can hold up the batch.
                        val previewBatches = if (progressiveTvScan || publishBeforeInspection) {
                            val (apks, bundles) = filesToInspect.partition { it.second.format == "APK" }
                            apks.chunked(6) + bundles.chunked(2)
                        } else filesToInspect.chunked(32)
                        var lastPreviewCheckpoint = TimeSource.Monotonic.markNow()
                        for (batch in previewBatches) {
                            val inspected = batch.map { (file, originalRow) ->
                                val row = discovered[originalRow.id] ?: originalRow
                                async(devicePreviewDispatcher) {
                                    val previewScope = currentCoroutineContext()
                                    val identified = if (row.requiresAdditionalApks != null) row else {
                                        val preview = readArchivePreview(file, app.cacheDir, previewScope::ensureActive)
                                        if (preview == null) row.copy(requiresAdditionalApks = false) else row.copy(
                                            packageName = preview.packageName, version = preview.version, minSdk = preview.minSdk,
                                            versionCode = preview.versionCode, requiresAdditionalApks = preview.requiresAdditionalApks,
                                            archiveDetails = row.archiveDetails?.copy(signerFingerprints = preview.signerFingerprints),
                                        )
                                    }
                                    previewScope.ensureActive()
                                    if (identified.format == "APK" && !identified.archiveIconChecked) {
                                        identified.copy(
                                            archiveIcon = if (identified.packageName != null && identified.requiresAdditionalApks != true) {
                                                archiveIcons.load(identified) { loadArchiveIcon(file) }
                                            } else null,
                                            archiveIconChecked = true,
                                        )
                                    } else identified
                                }
                            }.awaitAll()
                            for (row in inspected) discovered[row.id] = row
                            if (publishBeforeInspection) {
                                val updated = inspected.associateBy(ProductFile::id)
                                withContext(Dispatchers.Main) {
                                    if (DevicePackageFiles.hasAccess(app)) {
                                        deviceFiles = deviceFiles + updated
                                        refreshAppsAfterScan()
                                    }
                                }
                                // Save completed work periodically during long bundle inspections.
                                // Incomplete rows retain null preview metadata and are retried later.
                                if (lastPreviewCheckpoint.elapsedNow() >= 5_000.milliseconds) {
                                    val checkpoint = withContext(Dispatchers.Main) {
                                        if (DevicePackageFiles.hasAccess(app)) {
                                            DeviceAppsSnapshot(deviceFiles.values.toList(), launcherApps,
                                                installedPackages.orEmpty(), archiveSplitRequirementsIndexed = true,
                                                launcherLocales = launcherScanLocales)
                                        } else null
                                    }
                                    checkpoint?.let { appsIndex.save(it) }
                                    lastPreviewCheckpoint = TimeSource.Monotonic.markNow()
                                }
                            } else if (progressiveTvScan) {
                                val updated = previousFiles + discovered
                                withContext(Dispatchers.Main) {
                                    if (DevicePackageFiles.hasAccess(app)) {
                                        pendingDeviceFiles = updated
                                        if (destination != Destination.Files) refreshAppsAfterScan()
                                    }
                                }
                            }
                        }
                        launcherScan.await()
                        val checkedPackages = installed.keys.toMutableSet()
                        val packageNames = savedPackages.asSequence() + discovered.values.asSequence().mapNotNull(ProductFile::packageName)
                        for (name in packageNames) {
                            scope.ensureActive()
                            if (checkedPackages.add(name)) {
                                installedAppPreview(name, permissionLabels)?.let { installed[name] = it }
                            }
                        }
                        discovered to installed
                    }
                    // Leave time to see the spinner move when a manual scan finishes quickly.
                    manualDeviceRefresh?.let { delay(600.milliseconds - it.startedAt.elapsedNow()) }
                    val stillHasDeviceAccess = DevicePackageFiles.hasAccess(app)
                    publishDeviceInventory(files, stillHasDeviceAccess)
                    pendingArchiveInspection = false
                    installedPackages = installed
                    refreshAppsAfterScan()
                    // The index is optional. Show the completed scan before encoding and writing it.
                    if (DevicePackageFiles.enabled) {
                        val launcherNames = launcherApps.mapNotNull(ProductFile::packageName).toSet()
                        appsIndex.save(DeviceAppsSnapshot(
                            if (stillHasDeviceAccess) files.values.toList() else emptyList(), launcherApps,
                            if (stillHasDeviceAccess) installed else installed.filterKeys { it in launcherNames },
                            archiveSplitRequirementsIndexed = stillHasDeviceAccess, launcherLocales = launcherScanLocales,
                        ))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the previous inventory available if a provider or package lookup fails.
                    if (deviceScan === scanJob) {
                        pendingDeviceFiles = emptyMap()
                        installedPackages = installedPackages.orEmpty()
                        val failedManualRefresh = manualDeviceRefresh != null
                        manualDeviceRefresh = null
                        deviceScan = null
                        refreshAppsAfterScan()
                        if (failedManualRefresh) emit(ProductEffect.RefreshFailed)
                    }
                } finally {
                    if (deviceScan === scanJob) deviceScan = null
                }
            }
        }
    }

    private fun publishDeviceInventory(files: Map<String, ProductFile>, hasAccess: Boolean) {
        deviceFiles = if (hasAccess) files else emptyMap()
        pendingDeviceFiles = emptyMap()
        initialAppsScanComplete = hasAccess || !DevicePackageFiles.enabled
        archiveSplitRequirementsIndexed = hasAccess
        val completedRefresh = manualDeviceRefresh
        if (completedRefresh != null) completedDeviceRefreshes++
        newDeviceFileIds = if (completedRefresh != null && initialAppsScanComplete) {
            deviceFiles.keys - completedRefresh.knownFiles
        } else newDeviceFileIds.intersect(deviceFiles.keys)
        manualDeviceRefresh = null
    }

    private fun refreshAppsAfterScan() {
        if ((mutablePage.value is ProductPage.Files && destination.isLibrary) ||
            (mutablePage.value is ProductPage.Home && destination == Destination.Home)
        ) showDestination()
    }

    private fun libraryFiles(files: List<SelectedFile>, useDeviceIndex: Boolean = false) = files.map { file ->
        val available = if (useDeviceIndex && DevicePackageFiles.owns(app, file.uri.toUri())) {
            !file.needsReselection && file.uri in deviceFiles
        } else fileAvailable(file)
        val format = packageFileFormat(file.filename) ?: file.format
        ProductFile(file.id, file.filename, format, file.bytes, file.selectedAt, available, file.sourceLabel,
            addedAtMillis = file.addedAtMillis, modifiedAtMillis = file.modifiedAtMillis, packageName = savedPackageName(file),
            version = file.version, minSdk = file.minSdk, archiveDetails = file.archiveDetails, versionCode = file.versionCode)
    }

    private fun savedPackageName(file: SelectedFile): String? = file.packageName
        ?: snapshot.history.firstOrNull { it.operation.fileId == file.id }?.operation?.packageName

    @Suppress("DEPRECATION")
    private fun visibleLauncherApplications(): Sequence<ApplicationInfo> {
        val categories = if (app.isTelevisionDevice()) {
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        } else listOf(Intent.CATEGORY_LAUNCHER)
        return categories.asSequence().flatMap { category ->
            app.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0).asSequence()
        }
            .mapNotNull { it.activityInfo?.takeIf { activity -> activity.exported }?.applicationInfo }
            .distinctBy(ApplicationInfo::packageName)
    }

    private fun readStartupInstalledStorage(checkActive: () -> Unit): InstalledStorage {
        var count = 0
        var totalBytes = 0L
        var largest: ApplicationInfo? = null
        var largestBytes = 0L
        for (application in visibleLauncherApplications()) {
            checkActive()
            if (application.packageName == app.packageName || application.isSystemApp()) continue
            count++
            val bytes = installedAppSize(application) ?: continue
            totalBytes += bytes
            if (bytes > largestBytes) {
                largest = application
                largestBytes = bytes
            }
        }
        checkActive()
        val largestFile = largest?.let { application ->
            ProductFile(
                id = "installed:${application.packageName}",
                name = loadInstalledLabel(application) ?: application.packageName,
                format = "", sizeBytes = largestBytes, selectedAtMillis = 0L,
                installedIcon = loadInstalledIcon(application),
            )
        }
        return InstalledStorage(StorageSummary(count, totalBytes), largestFile)
    }

    private suspend fun scanLauncherApps(
        previousApps: Map<String?, ProductFile>,
        previousInstalled: Map<String, InstalledAppPreview>,
        reuseLabels: Boolean,
        showSystemApps: Boolean,
        installed: MutableMap<String, InstalledAppPreview>,
        permissionLabels: MutableMap<String, String?>,
        checkActive: () -> Unit,
        publish: suspend (List<ProductFile>, first: Boolean, pending: Boolean) -> Unit,
    ) {
        val rows = linkedMapOf<String, ProductFile>()
        val pending = mutableListOf<ApplicationInfo>()
        val configuration = app.resources.configuration
        val iconConfiguration = "${androidx.core.os.ConfigurationCompat.getLocales(configuration).toLanguageTags()}:${configuration.densityDpi}:${configuration.uiMode}"
        for (application in visibleLauncherApplications()) {
            checkActive()
            val name = application.packageName
            val systemApp = application.isSystemApp()
            if (systemApp && !showSystemApps) continue
            // Dates and version are available cheaply without asking Android for permissions or signers.
            val info = installedPackageInfo(name, 0) ?: continue
            val firstInstalled = info.firstInstallTime.takeIf { it > 0 }
            val lastUpdated = info.lastUpdateTime.takeIf { it > 0 }
            val versionCode = PackageInfoCompat.getLongVersionCode(info)
            val known = previousInstalled[name]
            val previous = previousApps[name]?.takeIf {
                firstInstalled != null && lastUpdated != null && it.addedAtMillis == firstInstalled &&
                    it.modifiedAtMillis == lastUpdated && (it.versionCode ?: known?.details?.versionCode) == versionCode
            }
            val details = known?.details?.takeIf {
                previous != null && reuseLabels && it.lastUpdatedAtMillis == lastUpdated &&
                    it.firstInstalledAtMillis == firstInstalled && it.versionCode == versionCode &&
                    it.baseApkPath == application.sourceDir && it.signerFingerprints.isNotEmpty()
            }
            val label = previous?.installedAppLabel?.takeIf { reuseLabels }
                ?: loadInstalledLabel(application) ?: name
            val icon = previous?.installedIcon?.takeIf { reuseLabels }
            val source = known?.installSource?.takeIf { details != null }
            val row = ProductFile(
                id = "installed:$name", name = label, format = "", sizeBytes = previous?.sizeBytes,
                selectedAtMillis = firstInstalled ?: 0L, addedAtMillis = firstInstalled,
                modifiedAtMillis = lastUpdated, packageName = name, installed = true, installedIcon = icon,
                installedAppLabel = label, installedOnly = true, systemApp = systemApp, installSource = source,
                version = safeDisplayFileName(info.versionName) ?: versionCode.toString(), versionCode = versionCode,
                minSdk = application.supportedMinSdk(),
            )
            rows[name] = row
            installed[name] = InstalledAppPreview(label, icon, canOpenApp = true, systemApp, details, source)
            if (details == null || icon == null || row.sizeBytes == null || source == null) pending += application
        }
        publish(rows.values.toList(), true, pending.isNotEmpty())
        for (batch in pending.chunked(6)) {
            for (application in batch) {
                checkActive()
                val name = application.packageName
                val row = rows.getValue(name)
                val cached = installed.getValue(name)
                val info = if (cached.details == null) {
                    installedPackageInfo(name, PackageManager.GET_PERMISSIONS or signingInfoFlag)
                } else null
                if (cached.details == null && info == null) {
                    rows.remove(name)
                    installed.remove(name)
                    continue
                }
                val current = info?.applicationInfo ?: application
                val details = cached.details ?: installedAppDetails(checkNotNull(info), permissionLabels)
                val sameRevision = row.addedAtMillis == details.firstInstalledAtMillis &&
                    row.modifiedAtMillis == details.lastUpdatedAtMillis && row.versionCode == details.versionCode
                val label = if (sameRevision) row.name else loadInstalledLabel(current) ?: name
                val source = cached.installSource ?: readInstalledSource(name, current.isSystemApp(), details.lastUpdatedAtMillis)
                val updated = row.copy(
                    name = label, installedAppLabel = label,
                    version = details.version, versionCode = details.versionCode, minSdk = details.minSdk,
                    addedAtMillis = details.firstInstalledAtMillis, modifiedAtMillis = details.lastUpdatedAtMillis,
                    selectedAtMillis = details.firstInstalledAtMillis ?: 0L,
                    sizeBytes = row.sizeBytes?.takeIf { sameRevision } ?: installedAppSize(current),
                    systemApp = current.isSystemApp(), installSource = source,
                )
                val icon = cached.icon?.takeIf { sameRevision }
                    ?: installedIcons.loadInstalled(updated, current.sourceDir, iconConfiguration) { loadInstalledIcon(current) }
                rows[name] = updated.copy(installedIcon = icon)
                installed[name] = InstalledAppPreview(label, icon, canOpenApp = true, updated.systemApp, details, source)
            }
            publish(rows.values.toList(), false, batch.last().packageName != pending.last().packageName)
        }
    }

    private fun ApplicationInfo.isSystemApp() =
        flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

    private fun installedAppSize(application: ApplicationInfo): Long? =
        (listOfNotNull(application.publicSourceDir) + application.splitPublicSourceDirs.orEmpty())
            .sumOf { File(it).length() }.takeIf { it > 0 }

    private fun isInstalledSystemApp(packageName: String): Boolean =
        installedPackages?.get(packageName)?.systemApp ?: (installedApplication(packageName)?.isSystemApp() == true)

    private fun indexedInstallSource(packageName: String): AppInstallSource? =
        (installedPackages?.get(packageName)?.installSource
            ?: launcherApps.firstOrNull { it.packageName == packageName }?.reportedInstallSource)
            ?.takeUnless { it == AppInstallSource.PackageFile }

    private fun readInstalledSource(packageName: String, systemApp: Boolean, lastUpdatedAt: Long? = null): AppInstallSource =
        app.packageManager.readInstallSource(packageName, app.packageName, systemApp) {
            val updatedAt = lastUpdatedAt ?: installedPackageInfo(packageName, 0)?.lastUpdateTime
            updatedAt?.let { snapshot.recordedFileInstallSource(packageName, it) }
        }

    private fun installedBaseApkPath(packageName: String, details: InstalledAppDetails?): String? =
        details?.baseApkPath ?: installedApplication(packageName)?.sourceDir

    @Suppress("DEPRECATION")
    private fun installedApplication(packageName: String): ApplicationInfo? = try {
        app.packageManager.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun installedAppPreview(
        packageName: String, permissionLabels: MutableMap<String, String?> = mutableMapOf(),
    ): InstalledAppPreview? {
        val info = installedPackageInfo(packageName, PackageManager.GET_PERMISSIONS or signingInfoFlag) ?: return null
        val application = info.applicationInfo ?: return null
        val systemApp = application.isSystemApp()
        return InstalledAppPreview(
            loadInstalledLabel(application), loadInstalledIcon(application),
            canOpenApp = runCatching { app.productLaunchIntent(packageName) != null }.getOrDefault(false),
            systemApp = systemApp,
            details = installedAppDetails(info, permissionLabels),
            installSource = readInstalledSource(packageName, systemApp, info.lastUpdateTime),
        )
    }

    @Suppress("DEPRECATION")
    private val signingInfoFlag: Int
        get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun installedPackageInfo(packageName: String, flags: Int = PackageManager.GET_PERMISSIONS): PackageInfo? = try {
        queryInstalledPackage(packageName, flags)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun installedAppDetails(info: PackageInfo, permissionLabels: MutableMap<String, String?>) = InstalledAppDetails(
        version = safeDisplayFileName(info.versionName) ?: PackageInfoCompat.getLongVersionCode(info).toString(),
        minSdk = info.applicationInfo?.supportedMinSdk()?.takeIf { it > 0 },
        firstInstalledAtMillis = info.firstInstallTime.takeIf { it > 0 },
        permissions = readInstalledPermissions(info, permissionLabels),
        baseApkPath = info.applicationInfo?.sourceDir,
        versionCode = PackageInfoCompat.getLongVersionCode(info),
        lastUpdatedAtMillis = info.lastUpdateTime.takeIf { it > 0 },
        signerFingerprints = info.apkSignerFingerprints(),
        signerHistory = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.signingCertificateHistory.orEmpty().map { signature ->
                java.security.MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }
        } else emptyList(),
    )

    private fun readInstalledPermissions(
        installed: PackageInfo, labels: MutableMap<String, String?> = mutableMapOf(),
    ): List<InstalledPermission> {
        val manager = app.packageManager
        val flags = installed.requestedPermissionsFlags
        return installed.requestedPermissions.orEmpty().mapIndexedNotNull { index, name ->
            val granted = flags?.getOrNull(index)?.let { it and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 }
            if (granted != true) return@mapIndexedNotNull null
            val displayName = safeDisplayFileName(name) ?: return@mapIndexedNotNull null
            val label = if (name in labels) labels[name] else {
                runCatching { manager.getPermissionInfo(name, 0).loadLabel(manager).toString() }
                    .getOrNull()?.let(::safeDisplayFileName)?.takeUnless { it == displayName }
                    .also { labels[name] = it }
            }
            InstalledPermission(name = displayName, label = label, granted = granted)
        }.distinctBy(InstalledPermission::name).sortedBy(InstalledPermission::name)
    }

    private fun loadInstalledLabel(application: ApplicationInfo): String? =
        runCatching { application.loadLabel(app.packageManager).toString() }.getOrNull()?.let(::safeDisplayFileName)

    private fun loadInstalledIcon(application: ApplicationInfo): ImageBitmap? = runCatching {
        application.loadIcon(app.packageManager).toBitmap(width = 96, height = 96).asImageBitmap()
    }.getOrNull()

    /** Use the selected archive's resources, even when another build of the app is installed. */
    private fun loadArchiveIcon(file: File): ImageBitmap? = runCatching {
        val resourcesSize = ZipFile(file).use { it.getEntry("resources.arsc")?.size } ?: return null
        if (resourcesSize !in 1L..(32L * 1024 * 1024)) return null

        val packages = app.packageManager
        @Suppress("DEPRECATION")
        val application = packages.getPackageArchiveInfo(file.absolutePath, 0)?.applicationInfo ?: return null
        if (application.icon == 0) return null
        application.sourceDir = file.absolutePath
        application.publicSourceDir = file.absolutePath
        packages.getResourcesForApplication(application).getDrawable(application.icon, null)
            .toBitmap(width = 64, height = 64).asImageBitmap()
    }.getOrNull()

    private fun showDestination() {
        mutablePage.value = when (destination) {
            Destination.Home -> ProductPage.Home(recentDownloads(), savedState[FEEDBACK], homeStorage(),
                instructionsDismissed = snapshot.homeInstructionsDismissed)
            Destination.Apks -> libraryPage(ProductTab.Apks)
            Destination.Files -> libraryPage(ProductTab.Files)
            Destination.Transfer -> ProductPage.Transfer(transferFile)
            Destination.History -> ProductPage.History(snapshot.history.map {
                ProductHistoryEntry(
                    it.operation.id, it.operation.label, it.endedAt, it.outcome.toProduct(), canRetry(it),
                    it.operation.fileName ?: snapshot.files.find { file -> file.id == it.operation.fileId }?.filename,
                    it.operation.version, ProductProblem.entries.find { problem -> problem.name == it.failureProblem },
                    packageName = it.operation.packageName, iconPng = it.iconPng,
                )
            })
            Destination.Settings -> ProductPage.Settings(
                mutableTheme.value ?: ProductTheme.System, BuildConfig.VERSION_NAME, links.keys,
                showInstalledApps = !snapshot.hideInstalledApps,
                showSystemApps = snapshot.showSystemApps,
            )
            Destination.Help -> ProductPage.Help
            Destination.Licenses -> ProductPage.Licenses
            Destination.Terms -> ProductPage.Terms("https://pureapps.com/terms/".toUri())
            Destination.Privacy -> ProductPage.Privacy(links[ProductLink.Privacy] ?: "https://pureapps.com/privacy/".toUri())
        }
    }

    private fun recentDownloads(): List<ProductFile> {
        if (DevicePackageFiles.enabled && !DevicePackageFiles.hasAccess(app)) return emptyList()
        val format = archiveTypeFilter.format
        return libraryRows(archivesTab = true).files.asSequence()
            .filter { format == null || it.format.equals(format, ignoreCase = true) }
            .sortedWith(newestPackageFirst)
            .take(3)
            .toList()
    }

    private val archiveTypeFilter: FileTypeFilter
        get() = FileTypeFilter.entries.firstOrNull { it.format == snapshot.appsFormatFilter } ?: FileTypeFilter.All

    private fun homeStorage(): HomeStorage {
        val canReadFiles = DevicePackageFiles.hasAccess(app)
        val installed = if (pendingLauncherInspection && startupInstalledStorage != null) startupInstalledStorage
        else if (installedPackages != null) summarizeLauncherStorage(launcherApps) else startupInstalledStorage
        val installers = when {
            !DevicePackageFiles.enabled -> {
                val authorizedFiles = snapshot.files.filter(::fileAvailable)
                StorageSummary(authorizedFiles.size, authorizedFiles.sumOf(SelectedFile::bytes))
            }
            canReadFiles && initialAppsScanComplete ->
                StorageSummary(deviceFiles.size, deviceFiles.values.sumOf { it.sizeBytes ?: 0L })
            else -> null
        }
        return HomeStorage(
            installed = installed?.summary,
            installers = installers,
            largestApp = installed?.largest,
            needsDeviceAccess = DevicePackageFiles.enabled && !canReadFiles,
            hasDeviceScan = DevicePackageFiles.enabled,
        )
    }

    private fun summarizeLauncherStorage(launchers: List<ProductFile>): InstalledStorage {
        val apps = launchers.filterNot { it.systemApp || it.packageName == app.packageName }
        return InstalledStorage(
            StorageSummary(apps.size, apps.sumOf { it.sizeBytes ?: 0L }),
            apps.filter { it.sizeBytes != null }.maxByOrNull { it.sizeBytes ?: 0L },
        )
    }

    private fun libraryPage(tab: ProductTab): ProductPage.Files {
        val archivesTab = tab == ProductTab.Apks
        val completedUninstalls = completedLibraryUninstalls[if (archivesTab) Destination.Apks else Destination.Files] ?: 0
        val installAccessGranted = canInstall()
        val filter = if (archivesTab) archiveTypeFilter else FileTypeFilter.All
        val access = when {
            !DevicePackageFiles.enabled -> DeviceAccess.Unavailable
            !DevicePackageFiles.hasAccess(app) -> if (archivesTab) DeviceAccess.NeedsPermission else DeviceAccess.Unavailable
            else -> DeviceAccess.Ready
        }
        if (archivesTab && (access == DeviceAccess.NeedsPermission || !installAccessGranted || !snapshot.appsPermissionSetupComplete)) {
            return ProductPage.Files(
                emptyList(), deviceAccess = access, typeFilter = filter, installAccessGranted = installAccessGranted,
                permissionSetupComplete = snapshot.appsPermissionSetupComplete,
                tab = tab, completedUninstalls = completedUninstalls,
                manualFileSelection = archivesTab && BuildConfig.BUILD_TYPE == "release" &&
                    access == DeviceAccess.NeedsPermission,
            )
        }
        if (manualDeviceRefresh != null) {
            val previous = mutablePage.value as? ProductPage.Files
            if (previous?.tab == tab) {
                return previous.copy(
                    deviceAccess = if (access == DeviceAccess.Ready) DeviceAccess.Loading else access,
                    checkingInstalledApps = access == DeviceAccess.Unavailable,
                    manualRefreshInProgress = true,
                    initialScanInProgress = false,
                    installAccessGranted = installAccessGranted,
                )
            }
        }
        val initialScanInProgress = deviceScan?.isActive == true && !initialAppsScanComplete && manualDeviceRefresh == null
        if (!archivesTab && installedPackages == null) {
            return ProductPage.Files(
                emptyList(), savedState[FEEDBACK], access, checkingInstalledApps = true, typeFilter = filter,
                installAccessGranted = installAccessGranted,
                initialScanInProgress = true,
                tab = tab, completedUninstalls = completedUninstalls,
            )
        }
        val rows = libraryRows(archivesTab)
        val loading = deviceScan?.isActive == true &&
            (manualDeviceRefresh != null || (archivesTab && initialScanInProgress))
        return ProductPage.Files(
            rows.files, savedState[FEEDBACK], if (loading && access == DeviceAccess.Ready) DeviceAccess.Loading else access,
            checkingInstalledApps = loading && access == DeviceAccess.Unavailable,
            installedAppsHidden = rows.installedAppsHidden,
            completedDeviceRefreshes = completedDeviceRefreshes,
            manualRefreshInProgress = loading && manualDeviceRefresh != null,
            installAccessGranted = installAccessGranted,
            typeFilter = filter,
            initialScanInProgress = archivesTab && initialScanInProgress,
            tab = tab, completedUninstalls = completedUninstalls,
            manualFileSelection = archivesTab && !DevicePackageFiles.enabled,
        )
    }

    private data class LibraryRows(val files: List<ProductFile>, val installedAppsHidden: Boolean)

    private fun libraryRows(archivesTab: Boolean): LibraryRows {
        val files = libraryFiles(snapshot.files, useDeviceIndex = initialAppsScanComplete)
        val installedByName = installedPackages
        val hideInstalled = snapshot.hideInstalledApps
        val saved = snapshot.files.associateBy(SelectedFile::id)
        val savedUris = saved.mapValues { (_, file) -> file.sharedFileUri ?: file.uri }
        val knownDeviceFiles = mutableSetOf<String>()
        val splitConfiguration = splitConfiguration()
        val incompleteDocuments = listedDeviceFiles.values.asSequence()
            .filter { it.requiresAdditionalApks == true || it.splitFailureConfiguration == splitConfiguration }
            .mapNotNull { file ->
                val directory = file.archiveDetails?.browserUri?.toUri()?.let(::externalStorageDocumentId) ?: return@mapNotNull null
                val name = file.id.toUri().pathSegments.singleOrNull()?.substringAfterLast('/') ?: return@mapNotNull null
                if (directory.endsWith(':')) directory + name else "$directory/$name"
            }.toSet()
        val listed = files.mapNotNull { file ->
            if (incompleteDocuments.isNotEmpty() &&
                saved[file.id]?.uri?.toUri()?.let(::externalStorageDocumentId) in incompleteDocuments
            ) return@mapNotNull null
            val sharedAlias = saved[file.id]?.sharedFileUri
            val deviceFile = listedDeviceFiles[savedUris[file.id]]
            val sharedSource = deviceFile?.id ?: sharedAlias?.takeIf { file.available }
            if (sharedSource != null && !knownDeviceFiles.add(sharedSource)) return@mapNotNull null
            deviceFile?.let {
                if (!file.available) return@let deviceFile
                val sameSnapshot = file.packageName == deviceFile.packageName && file.sizeBytes == deviceFile.sizeBytes &&
                    file.modifiedAtMillis == deviceFile.modifiedAtMillis
                val row = if (sharedAlias != null) deviceFile else file
                row.copy(format = deviceFile.format, sizeBytes = deviceFile.sizeBytes, listedOnDevice = true,
                    addedAtMillis = deviceFile.addedAtMillis,
                    modifiedAtMillis = deviceFile.modifiedAtMillis,
                    packageName = deviceFile.packageName ?: file.packageName,
                    version = deviceFile.version ?: file.version.takeIf { sameSnapshot },
                    versionCode = deviceFile.versionCode ?: file.versionCode.takeIf { sameSnapshot },
                    minSdk = deviceFile.minSdk ?: file.minSdk.takeIf { sameSnapshot },
                    requiresAdditionalApks = deviceFile.requiresAdditionalApks,
                    splitFailureConfiguration = deviceFile.splitFailureConfiguration,
                    archiveIcon = deviceFile.archiveIcon,
                    archiveIconChecked = deviceFile.archiveIconChecked,
                    archiveDetails = file.archiveDetails.takeIf { sameSnapshot } ?: deviceFile.archiveDetails)
            } ?: file
        }
        val matching = (listed + listedDeviceFiles.values.filterNot { it.id in knownDeviceFiles })
            .filter { it.available }
        // APKs is a file library. Inspection failure must not make a file that still exists disappear.
        // Incomplete packages cannot represent the installed app in the Apps tab.
        val completeArchives = matching.filter { it.requiresAdditionalApks != true && it.splitFailureConfiguration != splitConfiguration }
        val launchersByPackage = launcherApps.associateBy(ProductFile::packageName)
        val matchingInstalledVersions = completeArchives.asSequence()
            .filter { file -> file.versionCode != null && file.versionCode == installedByName?.get(file.packageName)?.details?.versionCode }
            .groupBy { requireNotNull(it.packageName) }
        // Package name and version alone cannot identify which copy Android installed.
        val owners = matchingInstalledVersions.mapNotNull { (packageName, candidates) ->
            val lastUpdate = installedByName?.get(packageName)?.details?.lastUpdatedAtMillis
                ?: launchersByPackage[packageName]?.modifiedAtMillis
            val sourceId = lastUpdate?.let { snapshot.completedInstall(packageName, it)?.operation?.fileId }
                ?: return@mapNotNull null
            val sourceUri = savedUris[sourceId]
            candidates.firstOrNull { it.id == sourceId || (savedUris[it.id] ?: it.id) == sourceUri }
                ?.let { packageName to it }
        }.toMap()
        val visibleArchives = (if (archivesTab) matching else completeArchives).mapNotNull { file ->
            val packageName = file.packageName
            val installed = installedByName?.get(packageName)
            val ownsInstall = owners[packageName]?.id == file.id
            if (!archivesTab && (!ownsInstall || hideInstalled || (installed?.systemApp == true && !snapshot.showSystemApps))) {
                return@mapNotNull null
            }
            file.copy(
                installed = ownsInstall, installedIcon = installed?.icon, installedAppLabel = installed?.label,
                installedVersionCode = installed?.details?.versionCode,
                installedArchiveCertificateMatches = if (file.format == "APK") {
                    installed?.details?.matchesArchiveSigners(file.archiveDetails?.signerFingerprints.orEmpty()) == true
                } else null,
                addedAtMillis = if (!archivesTab && ownsInstall) {
                    installed?.details?.firstInstalledAtMillis ?: installed?.details?.lastUpdatedAtMillis ?: file.addedAtMillis
                } else file.addedAtMillis,
                newSinceRefresh = archivesTab && (savedUris[file.id] ?: file.id) in newDeviceFileIds,
                systemApp = installed?.systemApp == true,
                installSource = packageName?.takeIf { ownsInstall }?.let(::indexedInstallSource),
            )
        }
        val installedWithoutLaunchers = if (archivesTab) emptyList() else matchingInstalledVersions.keys
            .filterNot(launchersByPackage::containsKey)
            .mapNotNull { packageName ->
                val installed = installedByName?.get(packageName) ?: return@mapNotNull null
                val details = installed.details
                val label = installed.label ?: packageName
                ProductFile(
                    id = "installed:$packageName", name = label, format = "", sizeBytes = null,
                    selectedAtMillis = details?.firstInstalledAtMillis ?: 0L, packageName = packageName,
                    installed = true, installedOnly = true, installedIcon = installed.icon, installedAppLabel = label,
                    systemApp = installed.systemApp, installSource = installed.installSource,
                    addedAtMillis = details?.firstInstalledAtMillis, modifiedAtMillis = details?.lastUpdatedAtMillis,
                    version = details?.version, versionCode = details?.versionCode, minSdk = details?.minSdk,
                )
            }
        val installedApps = launcherApps + installedWithoutLaunchers
        val visible = if (archivesTab || hideInstalled) visibleArchives else visibleArchives + installedApps
            .filter { owners[it.packageName] == null && (snapshot.showSystemApps || !it.systemApp) }
            .map { file ->
                val source = installedByName?.get(file.packageName)?.installSource
                if (source != null && source != file.installSource) file.copy(installSource = source) else file
            }
        return LibraryRows(
            visible,
            installedAppsHidden = !archivesTab && hideInstalled,
        )
    }

    private fun saveRoute() {
        savedState[ROUTE] = ArrayList(route.map { it.name })
        if (destination != Destination.Apks && snapshot.resumeTvInstallPermissionSetup) {
            viewModelScope.launch { saveTvInstallPermissionReturn(false) }
        }
    }

    private fun setFeedback(message: Int, name: String? = null) {
        savedState[FEEDBACK] = if (name == null) app.getString(message)
            else app.getString(message, BidiFormatter.getInstance().unicodeWrap(name))
        refreshLibrary()
    }

    private fun refreshLibrary() {
        if (mutablePage.value is ProductPage.Files || mutablePage.value is ProductPage.Home) showDestination()
    }

    private fun changeJournal(transform: (JournalState) -> JournalState, after: () -> Unit = {}) {
        if (busy || snapshot.active != null || unknownSession) return
        busy = true
        viewModelScope.launch {
            try {
                attempt {
                    snapshot = journal.edit(transform)
                    after()
                    mutableTheme.value = ProductTheme.valueOf(snapshot.theme)
                    showDestination()
                }
            } finally {
                busy = false
            }
        }
    }

    private fun showUnavailable() {
        lastDiagnostic = "session_recheck_required"
        val review = (mutablePage.value as? ProductPage.Progress)?.review
        mutablePage.value = ProductPage.Progress(
            snapshot.active?.label, ProductPhase.StatusUnavailable, canResume = true, rechecking = rechecking,
            review = review,
        )
    }

    private fun showFailure(
        problem: ProductProblem, code: String, retry: Boolean, reviewFailure: Boolean = false, recordInspection: Boolean = true,
        sdkIssue: SdkCompatibilityIssue? = null,
        abiIssue: AbiCompatibilityIssue? = null,
    ) {
        if (reviewFailure && recordInspection) recordInspectionEnd(AnalyticsOutcome.FAILED, AnalyticsScreen.RESULT, problem)
        lastDiagnostic = code
        val review = when (val page = mutablePage.value) {
            is ProductPage.Progress -> page.review
            is ProductPage.Review -> page.packageReview.takeIf { page.inspecting }
            else -> null
        }
        mutablePage.value = ProductPage.Result(ProductResult(
            ProductOutcome.Failed, problem = problem, canRetry = retry && problem.canRetry,
            diagnostic = code, fileName = latestFileName, reviewFailure = reviewFailure, sdkIssue = sdkIssue, abiIssue = abiIssue,
        ), review = review)
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (snapshot.active != null) {
                unknownSession = true
                showUnavailable()
            } else {
                showFailure(ProductProblem.Unknown, "local_state_unavailable", retry = false)
            }
        }
    }

    private suspend fun rememberReusableReview(
        uri: Uri, verified: PackagePlan, fileId: String, configuration: String,
    ) {
        val previous = cachedReviews.remove(uri)
        if (previous != null && previous.plan.operationId != verified.operationId) {
            unconditionallyDiscard(previous.plan.operationId)
        }
        if (!inspector.hasReusableSource(verified)) return
        cachedReviews[uri] = CachedReview(verified, fileId, configuration)
        // Each cached review holds a private copy of its APKs. Keep the newest and bound the rest.
        while (cachedReviews.size > MAX_CACHED_REVIEWS || cachedReviews.size > 1 &&
            cachedReviews.values.sumOf { it.plan.apkFiles.sumOf(File::length) } > MAX_CACHED_REVIEW_BYTES
        ) {
            unconditionallyDiscard(cachedReviews.values.first().plan.operationId)
        }
    }

    private suspend fun discardUnlessCached(discarded: PackagePlan) {
        if (cachedReviews.values.none { it.plan.operationId == discarded.operationId }) {
            unconditionallyDiscard(discarded.operationId)
        }
    }

    private suspend fun unconditionallyDiscard(id: UUID) = withContext(kotlinx.coroutines.NonCancellable) {
        cachedReviews.entries.removeAll { it.value.plan.operationId == id }
        runCatching { inspector.discard(id) }
        Unit
    }

    // Only normalize the two standard SAF document shapes from a registered document provider.
    // Other content URIs, including provider-specific query flags, keep their exact identity.
    private fun documentKey(raw: String): String {
        val uri = raw.toUri()
        val authority = uri.authority ?: return raw
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.query != null || uri.fragment != null) return raw
        val path = uri.pathSegments
        if (path.size != 4 || path[0] != "tree" || path[2] != "document") return raw
        val provider = synchronized(knownDocumentProviders) {
            knownDocumentProviders.getOrPut(authority) { runCatching { DocumentsContract.isDocumentUri(app, uri) }.getOrDefault(false) }
        }
        return if (provider) DocumentsContract.buildDocumentUri(authority, DocumentsContract.getDocumentId(uri)).toString() else raw
    }

    private fun reviewFileDirectory(uri: Uri): String? = runCatching {
        if (DevicePackageFiles.owns(app, uri)) {
            return@runCatching safeDisplayFileName(uri.pathSegments.singleOrNull()?.let { File(it).parent })
        }
        val id = externalStorageDocumentId(uri) ?: return@runCatching null
        val volume = id.substringBefore(':', "").takeIf(String::isNotBlank) ?: return@runCatching null
        val directory = id.substringAfter(':').substringBeforeLast('/', "")
        val storageLabel = if (volume == "primary") app.getString(R.string.flow_review_internal_storage) else volume
        safeDisplayFileName(if (directory.isEmpty()) storageLabel else "$storageLabel/$directory")
    }.getOrNull()

    private fun reviewBrowserUri(uri: Uri): Uri? = runCatching {
        if (Build.VERSION.SDK_INT < 26) return@runCatching null
        if (DevicePackageFiles.owns(app, uri)) DevicePackageFiles.folderDocumentUri(app, uri)
        else uri.takeIf { DocumentsContract.isDocumentUri(app, it) }
    }.getOrNull()

    // The system external storage provider exposes a volume-relative path. Other providers' IDs are opaque.
    private fun externalStorageDocumentId(uri: Uri): String? =
        uri.takeIf { it.authority == EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY && DocumentsContract.isDocumentUri(app, it) }
            ?.let(DocumentsContract::getDocumentId)

    private fun documentSourceLabel(uri: Uri, knownFolder: String? = null): String? = runCatching {
        externalStorageDocumentId(uri)?.let { id ->
            val directory = id.substringAfter(':', "").substringBeforeLast('/', "")
            safeDisplayFileName(directory)?.let { return@runCatching it }
        }
        if (isMediaLocationSource(uri)) return@runCatching knownFolder
        knownFolder ?: uri.authority?.let { app.packageManager.resolveContentProvider(it, 0) }
            ?.let { safeDisplayFileName(it.loadLabel(app.packageManager).toString()) }
    }.getOrNull()

    private fun refreshGrants() {
        persistedReadGrants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
    }

    private fun reconcileReadGrants() {
        refreshGrants()
        val libraryUris = snapshot.files.mapTo(mutableSetOf(), SelectedFile::uri)
        val orphanedUris = persistedReadGrants - libraryUris
        // A process can die between a platform grant change and the corresponding journal write.
        for (uri in orphanedUris) {
            runCatching { resolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        if (orphanedUris.isNotEmpty()) refreshGrants()
    }

    private fun takeReadGrant(uri: Uri, flags: Int) {
        if (flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION == 0) return
        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        refreshGrants()
    }

    private fun releaseReadGrant(raw: String) {
        if (raw in persistedReadGrants) {
            runCatching { resolver.releasePersistableUriPermission(raw.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            refreshGrants()
        }
        temporaryReadGrants.remove(raw)
    }

    private fun hasReadGrant(uri: Uri): Boolean = if (DevicePackageFiles.owns(app, uri)) {
        DevicePackageFiles.resolve(app, uri) != null
    } else {
        app.checkUriPermission(
            uri, android.os.Process.myPid(), android.os.Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isReadable(uri: Uri): Boolean =
        uri.toString() in receivedDownloads || (DevicePackageFiles.owns(app, uri) && hasReadGrant(uri)) || uri.toString() in persistedReadGrants ||
        (uri.toString() in temporaryReadGrants && hasReadGrant(uri))

    private fun clearReview() {
        installDeferredArchive = null
        savedState.remove<String>(REVIEW_FILE)
        savedState.remove<Boolean>(REVIEW_ALTERNATE_ARCHIVE)
        savedState.remove<ArrayList<String>>(REVIEW_SET)
    }

    private fun ApplicationInfo.supportedMinSdk(): Int? =
        if (Build.VERSION.SDK_INT >= 24) minSdkVersion.takeIf { it > 0 } else null

    private fun canInstall(): Boolean = if (Build.VERSION.SDK_INT >= 26) app.packageManager.canRequestPackageInstalls()
        else !legacySourcesBlocked()

    private fun fileAvailable(file: SelectedFile) = !file.needsReselection && isReadable(file.uri.toUri())

    /**
     * Android keeps the read access another app granted with a file for as long as this screen
     * stays in its task, but this process tracks it only in memory. Pick it up again after a restart.
     */
    private fun regainsReadGrant(file: SelectedFile): Boolean {
        val uri = file.uri.toUri()
        if (file.needsReselection || DevicePackageFiles.owns(app, uri) || !hasReadGrant(uri)) return false
        temporaryReadGrants.add(file.uri)
        return true
    }

    private fun availableFile(record: HistoryRecord) =
        snapshot.files.find { it.id == record.operation.fileId && fileAvailable(it) }

    private fun canRetry(record: HistoryRecord): Boolean {
        if (availableFile(record) == null) return false
        return when (record.outcome) {
            Outcome.Canceled -> true
            Outcome.Failed -> if (record.failureProblem != null) {
                ProductProblem.entries.firstOrNull { it.name == record.failureProblem }?.canRetry == true
            } else record.resultCode in setOf("android_storage", "android_timeout")
            else -> false
        }
    }

    @Suppress("DEPRECATION")
    private fun legacySourcesBlocked(): Boolean = Build.VERSION.SDK_INT < 26 &&
        Settings.Secure.getInt(resolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 1) == 0

    private fun emit(effect: ProductEffect) {
        if (pendingEffects.trySend(effect).isFailure) return
        when (effect) {
            ProductEffect.ChooseDocument, ProductEffect.ChooseTransferDocument -> analytics.track(AnalyticsEvent.PICKER_OPENED, currentScreen, source = AnalyticsSource.DOCUMENT)
            ProductEffect.ChooseFolder -> analytics.track(AnalyticsEvent.PICKER_OPENED, currentScreen, source = AnalyticsSource.FOLDER)
            ProductEffect.InstallSettings, ProductEffect.SecuritySettings -> analytics.track(AnalyticsEvent.PERMISSION_OPENED, currentScreen)
            is ProductEffect.Share -> analytics.track(AnalyticsEvent.FILE_SHARED, currentScreen, effect.format.analyticsFormat())
            is ProductEffect.OpenApp -> analytics.track(AnalyticsEvent.APP_LAUNCH_REQUESTED, currentScreen)
            else -> Unit
        }
    }

    companion object {
        private const val MAX_CACHED_REVIEWS = 3
        private const val MAX_CACHED_REVIEW_BYTES = 256L * 1024 * 1024
        private const val HOME_PRELOAD_TIMEOUT_MILLIS = 400L
        private const val REVIEW_SET = "review_set_uris"
        private const val GROUP_REVIEW = "selected_apk_set"
        private const val MAX_SAVED_URI_CHARS = 32_768
        private const val REVIEW_FILE = "review_file_id"
        private const val REVIEW_ALTERNATE_ARCHIVE = "review_alternate_archive"
        private const val PENDING_INSTALL_SETTINGS = "pending_install_settings_screen"
        private const val UNINSTALL_TARGET = "uninstall_target"
        private const val UNINSTALL_DETAILS = "uninstall_details"
        private const val RETURN_FROM_TERMS_BROWSER = "return_from_terms_browser"
        private const val EXPORT_FILE = "export_file_id"
        private const val RETRY_PICKER = "retry_picker"
        private const val RELINK_FILE = "relink_file_id"
        private const val FEEDBACK = "library_feedback"
        private const val TREE_REQUESTED = "folder_request_pending"
        private const val ROUTE = "navigation_route"
    }
}

private fun PackageProblem.toProduct(): ProductProblem = when (this) {
    PackageProblem.UNREADABLE -> ProductProblem.Unreadable
    PackageProblem.TEMPORARY_READ -> ProductProblem.TemporaryRead
    PackageProblem.INVALID -> ProductProblem.Invalid
    PackageProblem.UNSUPPORTED -> ProductProblem.Unsupported
    PackageProblem.TOO_LARGE -> ProductProblem.PackageTooLarge
    PackageProblem.CHANGED -> ProductProblem.Changed
    PackageProblem.STORAGE -> ProductProblem.Storage
    PackageProblem.MISMATCHED_SPLITS -> ProductProblem.MismatchedSplits
    PackageProblem.MISSING_SPLITS -> ProductProblem.MissingSplits
    PackageProblem.INCOMPATIBLE_ABI -> ProductProblem.Incompatible
    PackageProblem.INCOMPATIBLE_SDK -> ProductProblem.AndroidVersion
    PackageProblem.SIGNATURE_CONFLICT -> ProductProblem.MixedSigners
    PackageProblem.DOWNGRADE -> ProductProblem.Downgrade
}

private fun InstallProblem?.toProduct(): ProductProblem = when (this) {
    InstallProblem.Blocked -> ProductProblem.PlatformBlocked
    InstallProblem.Conflict -> ProductProblem.PackageConflict
    InstallProblem.SignatureConflict -> ProductProblem.SignatureConflict
    InstallProblem.Downgrade -> ProductProblem.Downgrade
    InstallProblem.MissingSplits -> ProductProblem.MissingSplits
    InstallProblem.AndroidVersion -> ProductProblem.AndroidVersion
    InstallProblem.AbiMismatch -> ProductProblem.Incompatible
    InstallProblem.Incompatible -> ProductProblem.DeviceIncompatible
    InstallProblem.MissingSystemLibrary -> ProductProblem.MissingSystemLibrary
    InstallProblem.TestOnly -> ProductProblem.TestOnly
    InstallProblem.Invalid -> ProductProblem.AndroidRejected
    InstallProblem.Storage -> ProductProblem.Storage
    InstallProblem.Timeout -> ProductProblem.InstallTimeout
    else -> ProductProblem.Unknown
}

private fun Outcome.toProduct(): ProductOutcome = ProductOutcome.valueOf(name)

internal val ProductProblem.canRetry: Boolean
    get() = this == ProductProblem.TemporaryRead || this == ProductProblem.Storage ||
        this == ProductProblem.LegacyBlocked || this == ProductProblem.InstallTimeout || this == ProductProblem.Unknown

private fun String.analyticsFormat(): AnalyticsFormat? =
    if (this == "APK+") AnalyticsFormat.APKS else AnalyticsFormat.entries.find { it.name == this }

internal fun ProductProblem.analyticsReason(): AnalyticsReason = when (this) {
    ProductProblem.Unreadable, ProductProblem.TemporaryRead, ProductProblem.SharedFileUnavailable -> AnalyticsReason.ACCESS
    ProductProblem.Invalid, ProductProblem.Unsupported, ProductProblem.TestOnly, ProductProblem.AndroidRejected -> AnalyticsReason.FORMAT
    ProductProblem.MissingSplits, ProductProblem.MismatchedSplits -> AnalyticsReason.SPLITS
    ProductProblem.MixedSigners, ProductProblem.SignatureConflict -> AnalyticsReason.SIGNATURE
    ProductProblem.Downgrade -> AnalyticsReason.DOWNGRADE
    ProductProblem.Incompatible, ProductProblem.DeviceIncompatible, ProductProblem.MissingSystemLibrary,
    ProductProblem.AndroidVersion -> AnalyticsReason.DEVICE
    ProductProblem.Storage -> AnalyticsReason.STORAGE
    ProductProblem.PackageTooLarge -> AnalyticsReason.SIZE
    ProductProblem.PlaySelfUpdate, ProductProblem.Permission, ProductProblem.PlatformBlocked,
    ProductProblem.LegacyBlocked -> AnalyticsReason.POLICY
    ProductProblem.AssetBlocked -> AnalyticsReason.EXTRA_DATA
    ProductProblem.Changed -> AnalyticsReason.FILE_CHANGED
    ProductProblem.PackageConflict, ProductProblem.InstallTimeout, ProductProblem.Unknown -> AnalyticsReason.OTHER
}

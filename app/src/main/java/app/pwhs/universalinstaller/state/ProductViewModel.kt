package app.pwhs.universalinstaller.state

import android.app.Application
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.BidiFormatter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import app.pwhs.core.install.PackageInspector
import app.pwhs.core.install.PackagePlan
import app.pwhs.core.install.PackageProblem
import app.pwhs.core.install.SystemInstallGateway
import app.pwhs.core.install.readDevicePackageName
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
import app.pwhs.universalinstaller.presentation.product.DeviceAccess
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductAssets
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.ProductHistoryEntry
import app.pwhs.universalinstaller.presentation.product.ProductLink
import app.pwhs.universalinstaller.presentation.product.ProductOutcome
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.presentation.product.ProductRelation
import app.pwhs.universalinstaller.presentation.product.ProductResult
import app.pwhs.universalinstaller.presentation.product.ProductReview
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.ProductTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

internal sealed interface ProductEffect {
    data object ChooseDocument : ProductEffect
    data object RequestDeviceAccess : ProductEffect
    data object ChooseFolder : ProductEffect
    data object InstallSettings : ProductEffect
    data object SecuritySettings : ProductEffect
    data object LeaveInstaller : ProductEffect
    data class Share(val file: SelectedFile) : ProductEffect
    data class Export(val file: SelectedFile) : ProductEffect
    data class OpenLink(val uri: Uri) : ProductEffect
    data class OpenApp(val packageName: String, val activityName: String?) : ProductEffect
    data class UninstallApp(val packageName: String) : ProductEffect
    data class CopyDiagnostic(val diagnostic: String) : ProductEffect
}

internal class ProductViewModel(
    private val app: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(app) {
    private enum class Destination { Home, Files, History, Settings, Help, Licenses }

    private sealed interface FileRequest {
        data object Review : FileRequest
        data object Install : FileRequest
        data class Uninstall(val packageName: String) : FileRequest
    }

    private val inspector = PackageInspector(app)
    private val gateway = SystemInstallGateway(app)
    private val journal = InstallerJournal(app)
    private val resolver = app.contentResolver

    private val mutablePage = MutableStateFlow<ProductPage>(ProductPage.Home())
    val page = mutablePage.asStateFlow()
    private val picker = PackagePickerSession(resolver, viewModelScope)
    val pickerPage = picker.page
    private val mutableTheme = MutableStateFlow(ProductTheme.System)
    val theme = mutableTheme.asStateFlow()
    private val pendingEffects = Channel<ProductEffect>(Channel.BUFFERED)
    val effects = pendingEffects.receiveAsFlow()

    private val links = listOfNotNull(
        ProductLink.Website to "https://pureapps.com/".toUri(),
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
    private val ready get() = startupComplete.value
    private var busy = false
    private var unknownSession = false
    private val temporaryReadGrants = mutableSetOf<String>()
    private var persistedReadGrants = emptySet<String>()
    private val route = savedState.get<ArrayList<String>>(ROUTE)?.mapNotNull { name ->
        Destination.entries.find { it.name == name }
    }?.takeIf { it.firstOrNull() == Destination.Home }?.toMutableList() ?: mutableListOf(Destination.Home)
    private val destination get() = route.last()
    private data class InspectionMeasurement(val epoch: Long, val source: AnalyticsSource, val startedAt: Long)
    private var inspectionMeasurement: InspectionMeasurement? = null
    private var work: Job? = null
    private var deviceScan: Job? = null
    private var deviceFiles = emptyMap<String, ProductFile>()
    private var installedPackages = emptyMap<String, ImageBitmap?>()
    private var installAfterSettings: UUID? = null
    private var sessionObserver: Job? = null
    private var plan: PackagePlan? = null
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
    private var allowResume = false
    private var rechecking = false
    private var creatingSession = false
    private var progress: Float? = null
    private var lastDiagnostic: String? = null

    private val knownDocumentProviders = mutableMapOf<String, Boolean>()

    private val startup = viewModelScope.launch {
        attempt {
            snapshot = journal.read()
            mutableTheme.value = runCatching { ProductTheme.valueOf(snapshot.theme) }.getOrDefault(ProductTheme.System)
            refreshGrants()
            snapshot = journal.edit { state ->
                val merged = state.consolidateFiles(::documentKey, persistedReadGrants)
                merged.copy(files = merged.files.map { file ->
                    if (file.sourceLabel != null) file else file.copy(sourceLabel = documentSourceLabel(file.uri.toUri()))
                })
            }
            reconcileReadGrants()
            restoreSession()
            startupComplete.value = true
            val activeId = snapshot.active?.id?.let(UUID::fromString)
            val keep = listOfNotNull(activeId, plan?.operationId).toSet()
            if (!unknownSession) inspector.prune(keep)
        }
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

    fun document(uri: Uri?, flags: Int, fromPicker: Boolean = false, source: AnalyticsSource = AnalyticsSource.OPEN_WITH) =
        documents(listOfNotNull(uri), flags, fromPicker, source)

    fun documents(sources: List<Uri>, flags: Int, fromPicker: Boolean = false, source: AnalyticsSource = AnalyticsSource.OPEN_WITH) {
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
            inspect(sources, flags, relink, source = selectedFrom)
        }
    }

    fun folderSelected(tree: Uri?, flags: Int) {
        viewModelScope.launch {
            startup.join()
            val requested = savedState.remove<Boolean>(TREE_REQUESTED) == true
            if (requested && tree == null) analytics.track(AnalyticsEvent.PICKER_CANCELED, currentScreen, source = AnalyticsSource.FOLDER)
            if (!requested || tree == null || busy || unknownSession || snapshot.active != null) return@launch
            if (tree.scheme != ContentResolver.SCHEME_CONTENT || tree.authority.isNullOrBlank() ||
                tree.authority?.startsWith(BuildConfig.APPLICATION_ID) == true || !DocumentsContract.isTreeUri(tree) ||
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
            oldPlan?.let { unconditionallyDiscard(it.operationId) }
        }
    }

    fun installSettingsReturned() {
        recordInstallSettingsReturn()
        val autoInstallId = installAfterSettings
        installAfterSettings = null
        if (mutablePage.value is ProductPage.Review) plan?.let {
            showReview(it)
            if (autoInstallId == it.operationId && canInstall()) startInstall(acceptIncompleteData = false)
        }
    }

    private fun recordInstallSettingsReturn() {
        val file = savedState.remove<String>(PENDING_INSTALL_SETTINGS) ?: return
        analytics.track(AnalyticsEvent.PERMISSION_RETURNED, AnalyticsScreen.REVIEW,
            outcome = if (canInstall()) AnalyticsOutcome.GRANTED else AnalyticsOutcome.DENIED)
        savedState[RETURNED_INSTALL_SETTINGS] = file
        savedState[SETTINGS_RETURN_COUNT] = (savedState.get<Int>(SETTINGS_RETURN_COUNT) ?: 0) + 1
    }

    fun onBackground() {
        if (snapshot.active != null) leftForConfirmation = true
    }

    fun onForeground() {
        viewModelScope.launch {
            startup.join()
            if (!ready) return@launch
            recordInstallSettingsReturn()
            refreshGrants()
            when (mutablePage.value) {
                is ProductPage.Review -> plan?.let { showReview(it) }
                is ProductPage.Progress -> if (leftForConfirmation && !unknownSession) {
                    leftForConfirmation = false
                    allowResume = true
                    showProgress()
                }
                is ProductPage.Files -> refreshDeviceFiles()
                is ProductPage.Home, is ProductPage.History -> showDestination()
                else -> Unit
            }
        }
    }

    fun action(action: ProductAction) {
        if (!ready && action !in setOf(ProductAction.Back, ProductAction.ChooseFile, ProductAction.ChooseFolder, ProductAction.ShowFiles, ProductAction.ShowHelp, ProductAction.RequestDeviceAccess)) return
        when (action) {
            ProductAction.RequestDeviceAccess -> if (DevicePackageFiles.enabled) {
                if (DevicePackageFiles.hasAccess(app)) action(ProductAction.ShowFiles) else emit(ProductEffect.RequestDeviceAccess)
            }
            ProductAction.RefreshDeviceFiles -> if (mutablePage.value is ProductPage.Files) refreshDeviceFiles(manual = true)
            ProductAction.ChooseFile -> viewModelScope.launch {
                startup.join()
                if (ready && !busy && snapshot.active == null && !unknownSession) {
                    val unreadable = (mutablePage.value as? ProductPage.Result)?.result?.problem == ProductProblem.Unreadable
                    chooseDocument(if (unreadable) snapshot.files.find { it.uri == latestSource?.toString() }?.id else null)
                }
            }
            ProductAction.ChooseFolder, ProductAction.ChangeFolder -> viewModelScope.launch {
                startup.join()
                if (ready && !busy && snapshot.active == null && !unknownSession) {
                    if (action == ProductAction.ChooseFolder && picker.hasTree) picker.open() else chooseFolder()
                }
            }
            ProductAction.RefreshFolder -> if (pickerPage.value != null) {
                if (picker.hasTree) picker.refresh() else chooseFolder()
            }
            is ProductAction.ChooseFolderFile -> picker.selectedUri(action.documentId)?.let { uri ->
                // Use this selected child's temporary read access. Never persist a tree grant.
                val label = pickerPage.value?.folder?.label
                returnToFolder = true
                picker.close()
                temporaryReadGrants.add(uri.toString())
                inspect(uri, sourceLabel = label, source = AnalyticsSource.FOLDER)
            }
            ProductAction.Back -> if (pickerPage.value != null) picker.close() else back()
            ProductAction.Done -> back()
            is ProductAction.SelectTab -> selectTab(action.tab)
            ProductAction.ShowFiles -> viewModelScope.launch {
                startup.join()
                if (ready) navigate(Destination.Files)
            }
            ProductAction.ShowHistory -> navigate(Destination.History)
            ProductAction.ShowSettings -> navigate(Destination.Settings)
            ProductAction.ShowHelp -> viewModelScope.launch {
                startup.join()
                // A restored install can replace the initial Home page while the journal loads.
                if (ready && (mutablePage.value is ProductPage.Home || mutablePage.value is ProductPage.Settings)) {
                    navigate(Destination.Help)
                }
            }
            ProductAction.ShowLicenses -> navigate(Destination.Licenses)
            is ProductAction.OpenFile -> openFile(action.id)
            is ProductAction.InstallFile -> requestFileAction(action.id, install = true)
            is ProductAction.UninstallFile -> requestFileAction(action.id, install = false)
            is ProductAction.ShareFile -> withFile(action.id) { emit(ProductEffect.Share(it)) }
            is ProductAction.ExportFile -> withFile(action.id) { emit(ProductEffect.Export(it)) }
            is ProductAction.RemoveFile -> removeFile(action.id)
            is ProductAction.Retry -> retry(action.historyId)
            ProductAction.Install -> startInstall(acceptIncompleteData = false)
            ProductAction.InstallWithoutData -> startInstall(acceptIncompleteData = true)
            ProductAction.OpenInstallSettings -> if ((mutablePage.value as? ProductPage.Review)?.permissionNeeded == true) {
                savedState.get<String>(REVIEW_FILE)?.let { file ->
                    savedState[PENDING_INSTALL_SETTINGS] = file
                    emit(ProductEffect.InstallSettings)
                }
            }
            ProductAction.OpenSecuritySettings -> if (Build.VERSION.SDK_INT < 26 &&
                (mutablePage.value as? ProductPage.Result)?.result?.problem == ProductProblem.LegacyBlocked
            ) emit(ProductEffect.SecuritySettings)
            is ProductAction.OpenHistorySecuritySettings -> if (Build.VERSION.SDK_INT < 26 &&
                mutablePage.value is ProductPage.History && snapshot.history.any {
                    it.operation.id == action.historyId && it.failureProblem == ProductProblem.LegacyBlocked.name
                }
            ) emit(ProductEffect.SecuritySettings)
            ProductAction.LeaveInstaller -> if (unknownSession) emit(ProductEffect.LeaveInstaller)
            ProductAction.ResumeConfirmation -> resumeSession()
            ProductAction.Cancel -> cancel()
            ProductAction.OpenInstalledApp -> latestRecord?.takeIf { it.outcome == Outcome.Installed }
                ?.operation?.let { emit(ProductEffect.OpenApp(it.packageName, it.launchActivity)) }
            ProductAction.ClearHistory -> changeJournal(transform = { it.copy(history = emptyList()) },
                after = { analytics.track(AnalyticsEvent.HISTORY_CLEARED, AnalyticsScreen.HISTORY) })
            is ProductAction.SetTheme -> changeJournal(transform = { it.copy(theme = action.mode.name) })
            is ProductAction.OpenLink -> links[action.link]?.let { emit(ProductEffect.OpenLink(it)) }
            ProductAction.CopyDiagnostic -> lastDiagnostic?.let { emit(ProductEffect.CopyDiagnostic(it)) }
            ProductAction.DismissFeedback -> {
                savedState.remove<String>(FEEDBACK)
                refreshLibrary()
            }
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
                analytics.track(AnalyticsEvent.FILE_EXPORTED, currentScreen, file.analyticsFormat())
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
    ) = inspect(listOf(uri), flags, relinkFileId, sourceLabel, restoringReview, source, request)

    private fun inspect(
        sources: List<Uri>, flags: Int = 0, relinkFileId: String? = null, sourceLabel: String? = null,
        restoringReview: Boolean = false,
        source: AnalyticsSource = AnalyticsSource.LIBRARY,
        request: FileRequest = FileRequest.Review,
    ) {
        if (busy || snapshot.active != null || unknownSession) return
        busy = true
        latestSources = sources
        val uri = sources.singleOrNull()
        val key = uri?.let { documentKey(it.toString()) }
        val previous = if (key == null) null else snapshot.files.firstOrNull { documentKey(it.uri) == key }
        val recordInspection = !restoringReview && request !is FileRequest.Uninstall
        inspectionMeasurement = if (!recordInspection) null else analytics.consentEpoch()?.let {
            InspectionMeasurement(it, source, SystemClock.elapsedRealtime())
        }
        if (!restoringReview) {
            if (recordInspection) analytics.track(AnalyticsEvent.INSPECTION_STARTED, AnalyticsScreen.INSPECTION, source = source)
            savedState.remove<String>(PENDING_INSTALL_SETTINGS)
            savedState.remove<String>(RETURNED_INSTALL_SETTINGS)
            savedState.remove<Int>(SETTINGS_RETURN_COUNT)
        }
        latestFileName = if (uri == null) app.getString(R.string.state_selected_apks, sources.size) else previous?.filename
        latestRecord = null
        lastDiagnostic = null
        mutablePage.value = ProductPage.Reading(latestFileName)
        work = viewModelScope.launch {
            val oldPlan = plan
            plan = null
            if (!restoringReview) clearReview()
            var staged: PackagePlan? = null
            var startRequestedInstall = false
            try {
                oldPlan?.let { inspector.discard(it.operationId) }
                val inspected = inspector.inspect(sources) { name ->
                    if (uri != null) viewModelScope.launch {
                        if (latestSource == uri && mutablePage.value is ProductPage.Reading) {
                            latestFileName = name
                            mutablePage.value = ProductPage.Reading(name)
                        }
                    }
                }
                staged = inspected
                if (request is FileRequest.Uninstall) {
                    when {
                        inspected.packageName != request.packageName ->
                            showFailure(ProductProblem.Changed, "uninstall_package_changed", retry = false, reviewFailure = true)
                        inspected.installedRelation == InstalledRelation.SIGNATURE_CONFLICT ->
                            showFailure(ProductProblem.SignatureConflict, "uninstall_signer_conflict", retry = false, reviewFailure = true)
                        inspected.installedRelation == InstalledRelation.UNKNOWN -> refreshDeviceFiles()
                        else -> {
                            showDestination()
                            emit(ProductEffect.UninstallApp(inspected.packageName))
                        }
                    }
                    return@launch
                }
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
                val onDevice = deviceFiles[uri.toString()]
                val (addedAt, modifiedAt) = if (DevicePackageFiles.owns(app, uri)) {
                    onDevice?.addedAtMillis to onDevice?.modifiedAtMillis
                } else {
                    withContext(Dispatchers.IO) { readDocumentDates(resolver, uri) }
                }
                val item = SelectedFile(
                    previous?.id ?: UUID.randomUUID().toString(),
                    if (previous != null && previous.uri in persistedReadGrants && uri.toString() !in persistedReadGrants)
                        previous.uri else uri.toString(),
                    inspected.filename, inspected.format.name, inspected.sourceBytes, System.currentTimeMillis(),
                    sourceLabel = documentSourceLabel(uri, sourceLabel ?: previous?.sourceLabel),
                    addedAtMillis = addedAt ?: previous?.addedAtMillis,
                    modifiedAtMillis = modifiedAt ?: previous?.modifiedAtMillis,
                    packageName = inspected.packageName,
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
                showReview(inspected, recordInspection = recordInspection)
                startRequestedInstall = request == FileRequest.Install && inspected.obbCount == 0
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: PackageInspectionException) {
                if (failure.problem == PackageProblem.UNREADABLE && previous != null && !previous.needsReselection) {
                    attempt {
                        snapshot = journal.edit { state ->
                            state.copy(files = state.files.map { if (it.id == previous.id) it.copy(needsReselection = true) else it })
                        }
                    }
                }
                showFailure(failure.problem.toProduct(), failure.diagnostic, retry = sources.all(::hasReadGrant), reviewFailure = true, recordInspection = recordInspection)
            } catch (_: Exception) {
                showFailure(ProductProblem.Unknown, "inspect_unavailable", retry = sources.all(::hasReadGrant), reviewFailure = true, recordInspection = recordInspection)
            } finally {
                busy = false
                staged?.let { unconditionallyDiscard(it.operationId) }
            }
            if (startRequestedInstall) {
                val review = mutablePage.value as? ProductPage.Review
                if (review != null && review.packageReview.problem == null) {
                    if (review.permissionNeeded) {
                        installAfterSettings = plan?.operationId
                        action(ProductAction.OpenInstallSettings)
                    } else startInstall(acceptIncompleteData = false)
                }
            }
        }
    }

    private fun showReview(inspected: PackagePlan, recordInspection: Boolean = false) {
        val problem = when {
            inspected.packageName == BuildConfig.APPLICATION_ID -> ProductProblem.RestrictedUpdate
            inspected.installedRelation == InstalledRelation.SIGNATURE_CONFLICT -> ProductProblem.SignatureConflict
            inspected.installedRelation == InstalledRelation.DOWNGRADE -> ProductProblem.Downgrade
            else -> null
        }
        if (recordInspection) recordInspectionEnd(if (problem == null) AnalyticsOutcome.READY else AnalyticsOutcome.BLOCKED,
            AnalyticsScreen.REVIEW, problem, inspected)
        val needsPermission = !canInstall()
        val fileId = savedState.get<String>(REVIEW_FILE)
        val returned = fileId != null && fileId == savedState.get<String>(RETURNED_INSTALL_SETTINGS)
        mutablePage.value = ProductPage.Review(
            packageReview = ProductReview(
                appLabel = inspected.label, fileName = latestFileName ?: inspected.filename, packageName = inspected.packageName,
                format = inspected.format.name.replace('_', ' '), sizeBytes = inspected.sourceBytes,
                version = inspected.versionName ?: inspected.versionCode.toString(), minSdk = inspected.minSdk,
                splitCount = (inspected.apkFiles.size - 1).coerceAtLeast(0),
                signerFingerprints = inspected.signerFingerprints,
                sourceLabel = snapshot.files.find { it.id == fileId }?.sourceLabel,
                relation = if (inspected.installedRelation in setOf(InstalledRelation.UPDATE, InstalledRelation.REINSTALL)) {
                    ProductRelation.Update
                } else ProductRelation.Unknown,
                problem = problem,
                assets = if (inspected.obbCount > 0) ProductAssets.Unsupported else ProductAssets.None,
            ),
            permissionNeeded = needsPermission,
            settingsReturnCount = if (returned) savedState.get<Int>(SETTINGS_RETURN_COUNT) ?: 0 else 0,
            permissionJustGranted = !needsPermission && returned,
        )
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
        if (!canInstall()) {
            showReview(current)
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
        progress = null
        mutablePage.value = ProductPage.Progress(current.label, ProductPhase.Preparing, canCancel = true)
        work = viewModelScope.launch {
            var created: InstallHandle? = null
            try {
                inspector.verify(current)
                if (!gateway.clearUnstartedAndCheck()) {
                    preparationFailed(AnalyticsReason.SESSION_BUSY, AnalyticsOutcome.BLOCKED)
                    unknownSession = true
                    showUnavailable()
                    return@launch
                }
                if (!canInstall()) {
                    preparationFailed(AnalyticsReason.POLICY, AnalyticsOutcome.BLOCKED)
                    showReview(current)
                    return@launch
                }
                val reportingEpoch = installEpoch?.takeIf { it == analytics.consentEpoch() }
                val operation = Operation(
                    id = current.operationId.toString(),
                    fileId = savedState.get<String>(REVIEW_FILE)?.takeUnless { it == GROUP_REVIEW },
                    label = current.label, packageName = current.packageName,
                    usageEpoch = reportingEpoch, usageFormat = format.name.takeIf { reportingEpoch != null },
                    usageSource = source?.name?.takeIf { reportingEpoch != null }, firstUsageVisit = reportingEpoch != null && firstVisit,
                    selectedSplits = current.apkFiles.map { it.name }, expansionRequired = current.obbCount > 0,
                    startedAt = System.currentTimeMillis(), launchActivity = current.launchActivity,
                    fileName = review.packageReview.fileName, version = current.versionName ?: current.versionCode.toString(),
                )
                // Journal first, bind the ID second, and only then let Ackpine launch.
                creatingSession = true
                mutablePage.value = ProductPage.Progress(current.label, ProductPhase.Preparing)
                snapshot = journal.edit { it.begin(operation) }
                if (installEpoch != null && installEpoch == analytics.consentEpoch())
                    analytics.track(AnalyticsEvent.INSTALL_STARTED, AnalyticsScreen.INSTALL, format, source = source)
                clearReview()
                val session = gateway.create(current.apkFiles, current.label)
                created = session
                snapshot = journal.edit { it.bind(operation.id, session.id.toString()) }
                plan = null
                watch(session, start = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: PackageInspectionException) {
                preparationFailed(failure.problem.toProduct().analyticsReason())
                showFailure(failure.problem.toProduct(), "verify_${failure.problem.name.lowercase()}", retry = true)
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
                val file = snapshot.files.firstOrNull { it.id == reviewId && fileAvailable(it) }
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
                            if (installStatus == InstallStatus.Preparing) showProgress()
                        }
                    }
                    try {
                        session.updates.collect { update -> onInstallUpdate(session, update) }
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
            InstallStatus.Canceled -> finish(operation, Outcome.Canceled, code = "install_canceled")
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
                        emit(ProductEffect.InstallSettings)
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
        if (current is ProductPage.Reading || (current is ProductPage.Progress && busy && !creatingSession && snapshot.active == null)) {
            if (current is ProductPage.Reading) recordInspectionEnd(AnalyticsOutcome.CANCELED, AnalyticsScreen.INSPECTION)
            work?.cancel()
            work = null
            val pendingPlan = plan
            plan = null
            clearReview()
            showDestination()
            if (returnToFolder) picker.open()
            returnToFolder = false
            pendingPlan?.let { viewModelScope.launch { unconditionallyDiscard(it.operationId) } }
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
        val record = HistoryRecord(operation.copy(usageEpoch = null, usageSource = null, usageFormat = null, firstUsageVisit = false), System.currentTimeMillis(), outcome, code, problem?.name)
        var completed = false
        snapshot = journal.edit { state ->
            state.complete(record).also { completed = it !== state }
        }
        if (!completed) return
        if (operation.participating()) {
            val format = operationFormat(operation)
            val source = AnalyticsSource.entries.find { it.name == operation.usageSource }
            val finalOutcome = when (outcome) {
                Outcome.Installed -> AnalyticsOutcome.INSTALLED
                Outcome.Partial -> AnalyticsOutcome.PARTIAL
                Outcome.Failed -> AnalyticsOutcome.FAILED
                Outcome.Canceled -> AnalyticsOutcome.CANCELED
                Outcome.Unknown -> AnalyticsOutcome.UNKNOWN
            }
            analytics.track(AnalyticsEvent.INSTALL_FINISHED, AnalyticsScreen.RESULT, format, finalOutcome,
                problem?.analyticsReason(), source, AnalyticsDuration.fromMillis(record.endedAt - operation.startedAt))
            if (outcome == Outcome.Installed && operation.firstUsageVisit && visit.firstVisit) {
                analytics.trackFirstActivation(format, source)
            }
        }
        handle = null
        driveSession = false
        lastDiagnostic = code
        latestRecord = record
        val retryable = outcome == Outcome.Canceled || outcome == Outcome.Failed && problem?.canRetry == true
        val retryGroup = operation.fileId == null && retryable &&
            latestSources.size > 1 && latestSources.all(::hasReadGrant)
        if (!retryGroup) latestSources = emptyList()
        latestFileName = operation.fileName ?: snapshot.files.find { it.id == operation.fileId }?.filename
        unknownSession = false
        clearReview()
        mutablePage.value = ProductPage.Result(
            ProductResult(
                outcome = outcome.toProduct(), appLabel = operation.label, problem = problem,
                canRetry = retryGroup || retryable && availableFile(record) != null,
                canOpenApp = outcome == Outcome.Installed && canLaunch(operation),
                diagnostic = code, fileName = latestFileName,
            ),
        )
        unconditionallyDiscard(UUID.fromString(operation.id))
    }

    private fun Operation.participating() = usageEpoch != null && usageEpoch == analytics.consentEpoch()

    private fun operationFormat(operation: Operation): AnalyticsFormat? =
        AnalyticsFormat.entries.find { it.name == operation.usageFormat }

    private fun canLaunch(operation: Operation): Boolean =
        operation.launchActivity != null || (Build.VERSION.SDK_INT >= 33 && operation.launchable) ||
            app.packageManager.getLaunchIntentForPackage(operation.packageName) != null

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
        if (sources.isNotEmpty() && sources.all(::hasReadGrant)) inspect(sources, source = AnalyticsSource.RETRY)
        else chooseDocument(retrying = true)
    }

    private fun requestFileAction(id: String, install: Boolean) {
        val files = mutablePage.value as? ProductPage.Files ?: return
        val file = files.files.firstOrNull { it.id == id && it.available } ?: return
        if (install && !file.installed) openFile(id, FileRequest.Install)
        if (!install && file.installed) file.packageName?.let { openFile(id, FileRequest.Uninstall(it)) }
    }

    private fun openFile(id: String, request: FileRequest = FileRequest.Review) {
        if (busy || snapshot.active != null || unknownSession) return
        deviceFiles[id]?.let { file ->
            val uri = id.toUri()
            if (DevicePackageFiles.resolve(app, uri) == null) {
                refreshDeviceFiles()
            } else {
                returnToFolder = false
                picker.close()
                inspect(uri, sourceLabel = file.sourceLabel, request = request)
            }
            return
        }
        val file = snapshot.files.firstOrNull { it.id == id } ?: return
        if (fileAvailable(file)) {
            savedState.remove<String>(RELINK_FILE)
            returnToFolder = pickerPage.value != null
            picker.close()
            inspect(file.uri.toUri(), request = request)
        } else chooseDocument(file.id)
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
                analytics.track(AnalyticsEvent.FILE_REMOVED, currentScreen, file.analyticsFormat())
                releaseReadGrant(file.uri)
                setFeedback(R.string.state_removed, file.filename)
            },
        )
    }

    private fun back() {
        when (mutablePage.value) {
            is ProductPage.Reading -> cancel()
            // The progress UI handles cancellable Back with the same confirmation as its cancel button.
            is ProductPage.Progress -> if (unknownSession) emit(ProductEffect.LeaveInstaller)
            is ProductPage.Review, is ProductPage.Result -> {
                if (unknownSession || snapshot.active != null) return
                if (mutablePage.value is ProductPage.Review) analytics.track(AnalyticsEvent.REVIEW_LEFT,
                    AnalyticsScreen.REVIEW, plan?.let { AnalyticsFormat.valueOf(it.format.name) })
                val outcome = (mutablePage.value as? ProductPage.Result)?.result?.outcome
                val resumeFolder = returnToFolder && outcome !in setOf(ProductOutcome.Installed, ProductOutcome.Partial)
                returnToFolder = false
                val toDiscard = plan
                plan = null
                latestRecord = null
                latestSources = emptyList()
                latestFileName = null
                clearReview()
                if (destination == Destination.Files) refreshDeviceFiles() else showDestination()
                if (resumeFolder) picker.open()
                if (toDiscard != null) viewModelScope.launch { unconditionallyDiscard(toDiscard.operationId) }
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

    private fun selectTab(tab: ProductTab) {
        if (busy || snapshot.active != null || unknownSession) return
        when (mutablePage.value) {
            is ProductPage.Home, is ProductPage.Files, is ProductPage.History -> Unit
            else -> return
        }
        val to = when (tab) {
            ProductTab.Home -> Destination.Home
            ProductTab.Files -> Destination.Files
            ProductTab.History -> Destination.History
        }
        if (to == destination) return
        route.clear()
        route.add(Destination.Home)
        if (to != Destination.Home) route.add(to)
        saveRoute()
        if (to == Destination.Files) refreshDeviceFiles() else showDestination()
    }

    private fun navigate(to: Destination) {
        if (busy || snapshot.active != null || unknownSession) return
        if (to != destination) {
            route.add(to)
            saveRoute()
        }
        if (to == Destination.Files) refreshDeviceFiles() else showDestination()
    }

    private fun refreshDeviceFiles(manual: Boolean = false) {
        val hasDeviceAccess = DevicePackageFiles.hasAccess(app)
        if (!hasDeviceAccess && deviceFiles.isNotEmpty()) {
            deviceScan?.cancel()
            deviceScan = null
            deviceFiles = emptyMap()
        }
        val savedPackages = snapshot.files.mapNotNull(::savedPackageName).toSet()
        if (deviceScan?.isActive != true && (hasDeviceAccess || savedPackages.isNotEmpty())) {
            deviceScan = viewModelScope.launch {
                val started = TimeSource.Monotonic.markNow()
                val (files, installed) = withContext(Dispatchers.IO) {
                    val scope = currentCoroutineContext()
                    val packages = if (hasDeviceAccess) {
                        scanDevicePackages(DevicePackageFiles.roots(app), scope::ensureActive).toList()
                    } else emptyList()
                    val addedDates = DevicePackageFiles.indexedAddedDates(app, packages, scope::ensureActive)
                    val discovered = packages.mapNotNull { file ->
                        scope.ensureActive()
                        val name = safeDisplayFileName(file.name) ?: return@mapNotNull null
                        val modifiedAt = file.lastModified().takeIf { it > 0 }
                        val addedAt = addedDates[file.path] ?: DevicePackageFiles.creationDate(file)
                        ProductFile(DevicePackageFiles.uri(app, file).toString(), name, packageExtension(file)!!,
                            file.length(), modifiedAt ?: 0L, sourceLabel = safeDisplayFileName(file.parentFile?.name),
                            discovered = true, addedAtMillis = addedAt, modifiedAtMillis = modifiedAt,
                            packageName = readDevicePackageName(file, scope::ensureActive))
                    }.associateBy(ProductFile::id)
                    val names = savedPackages + discovered.values.mapNotNull(ProductFile::packageName)
                    val installed = buildMap {
                        for (name in names) {
                            scope.ensureActive()
                            val application = installedApplication(name) ?: continue
                            val icon = runCatching {
                                application.loadIcon(app.packageManager).toBitmap(width = 96, height = 96).asImageBitmap()
                            }.getOrNull()
                            put(name, icon)
                        }
                    }
                    discovered to installed
                }
                // Give a tapped refresh visible feedback even when the scan finishes in one frame.
                if (manual) delay(400.milliseconds - started.elapsedNow())
                deviceFiles = if (DevicePackageFiles.hasAccess(app)) files else emptyMap()
                installedPackages = installed
                deviceScan = null
                if (mutablePage.value is ProductPage.Files && destination == Destination.Files) showDestination()
            }
        }
        showDestination()
    }

    private fun libraryFiles() = snapshot.files.map {
        ProductFile(it.id, it.filename, it.format, it.bytes, it.selectedAt, fileAvailable(it), it.sourceLabel,
            addedAtMillis = it.addedAtMillis, modifiedAtMillis = it.modifiedAtMillis, packageName = savedPackageName(it))
    }

    private fun savedPackageName(file: SelectedFile): String? = file.packageName
        ?: snapshot.history.firstOrNull { it.operation.fileId == file.id }?.operation?.packageName

    @Suppress("DEPRECATION")
    private fun installedApplication(packageName: String): ApplicationInfo? = try {
        app.packageManager.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun showDestination() {
        val files = libraryFiles()
        mutablePage.value = when (destination) {
            Destination.Home -> ProductPage.Home(files.take(3), savedState[FEEDBACK])
            Destination.Files -> {
                val access = when {
                    !DevicePackageFiles.enabled -> DeviceAccess.Unavailable
                    !DevicePackageFiles.hasAccess(app) -> DeviceAccess.NeedsPermission
                    deviceScan?.isActive == true -> DeviceAccess.Loading
                    else -> DeviceAccess.Ready
                }
                val scanned = if (access == DeviceAccess.Loading || access == DeviceAccess.Ready) deviceFiles else emptyMap()
                val savedUris = snapshot.files.associate { it.id to it.uri }
                val listed = files.map { file ->
                    scanned[savedUris[file.id]]?.let { deviceFile ->
                        file.copy(listedOnDevice = true, addedAtMillis = deviceFile.addedAtMillis,
                            modifiedAtMillis = deviceFile.modifiedAtMillis,
                            packageName = deviceFile.packageName ?: file.packageName)
                    } ?: file
                }
                val knownSources = savedUris.values.toHashSet()
                val matching = listed + scanned.values.filterNot { it.id in knownSources }
                val withIcons = matching.map { file ->
                    file.copy(
                        installed = file.packageName in installedPackages,
                        installedIcon = installedPackages[file.packageName],
                    )
                }
                ProductPage.Files(withIcons, savedState[FEEDBACK], access)
            }
            Destination.History -> ProductPage.History(snapshot.history.map {
                ProductHistoryEntry(
                    it.operation.id, it.operation.label, it.endedAt, it.outcome.toProduct(), canRetry(it),
                    it.operation.fileName ?: snapshot.files.find { file -> file.id == it.operation.fileId }?.filename,
                    it.operation.version, ProductProblem.entries.find { problem -> problem.name == it.failureProblem },
                )
            })
            Destination.Settings -> ProductPage.Settings(mutableTheme.value, BuildConfig.VERSION_NAME, links.keys)
            Destination.Help -> ProductPage.Help
            Destination.Licenses -> ProductPage.Licenses
        }
    }

    private fun saveRoute() {
        savedState[ROUTE] = ArrayList(route.map { it.name })
    }

    private fun setFeedback(message: Int, name: String) {
        savedState[FEEDBACK] = app.getString(message, BidiFormatter.getInstance().unicodeWrap(name))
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
        mutablePage.value = ProductPage.Progress(
            snapshot.active?.label, ProductPhase.StatusUnavailable, canResume = true, rechecking = rechecking,
        )
    }

    private fun showFailure(
        problem: ProductProblem, code: String, retry: Boolean, reviewFailure: Boolean = false, recordInspection: Boolean = true,
    ) {
        if (reviewFailure && recordInspection) recordInspectionEnd(AnalyticsOutcome.FAILED, AnalyticsScreen.RESULT, problem)
        lastDiagnostic = code
        mutablePage.value = ProductPage.Result(ProductResult(
            ProductOutcome.Failed, problem = problem, canRetry = retry && problem.canRetry,
            diagnostic = code, fileName = latestFileName, reviewFailure = reviewFailure,
        ))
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

    private suspend fun unconditionallyDiscard(id: UUID) = withContext(kotlinx.coroutines.NonCancellable) {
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

    private fun documentSourceLabel(uri: Uri, knownFolder: String? = null): String? = runCatching {
        // The system external storage provider exposes a volume-relative directory. Other providers' IDs are opaque.
        if (uri.authority == "com.android.externalstorage.documents" && DocumentsContract.isDocumentUri(app, uri)) {
            val directory = DocumentsContract.getDocumentId(uri).substringAfter(':', "").substringBeforeLast('/', "")
            safeDisplayFileName(directory)?.let { return@runCatching it }
        }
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
        (DevicePackageFiles.owns(app, uri) && hasReadGrant(uri)) || uri.toString() in persistedReadGrants ||
        (uri.toString() in temporaryReadGrants && hasReadGrant(uri))

    private fun clearReview() {
        savedState.remove<String>(REVIEW_FILE)
        savedState.remove<ArrayList<String>>(REVIEW_SET)
    }

    private fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || app.packageManager.canRequestPackageInstalls()

    private fun fileAvailable(file: SelectedFile) = !file.needsReselection && isReadable(file.uri.toUri())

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
            ProductEffect.ChooseDocument -> analytics.track(AnalyticsEvent.PICKER_OPENED, currentScreen, source = AnalyticsSource.DOCUMENT)
            ProductEffect.ChooseFolder -> analytics.track(AnalyticsEvent.PICKER_OPENED, currentScreen, source = AnalyticsSource.FOLDER)
            ProductEffect.InstallSettings, ProductEffect.SecuritySettings -> analytics.track(AnalyticsEvent.PERMISSION_OPENED, currentScreen)
            is ProductEffect.Share -> analytics.track(AnalyticsEvent.FILE_SHARED, currentScreen, effect.file.analyticsFormat())
            is ProductEffect.OpenApp -> analytics.track(AnalyticsEvent.APP_LAUNCH_REQUESTED, currentScreen)
            else -> Unit
        }
    }

    companion object {
        private const val REVIEW_SET = "review_set_uris"
        private const val GROUP_REVIEW = "selected_apk_set"
        private const val MAX_SAVED_URI_CHARS = 32_768
        private const val REVIEW_FILE = "review_file_id"
        private const val PENDING_INSTALL_SETTINGS = "pending_install_settings_file"
        private const val RETURNED_INSTALL_SETTINGS = "returned_install_settings_file"
        private const val SETTINGS_RETURN_COUNT = "install_settings_return_count"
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
    else -> ProductProblem.Unknown
}

private fun Outcome.toProduct(): ProductOutcome = ProductOutcome.valueOf(name)

internal val ProductProblem.canRetry: Boolean
    get() = this == ProductProblem.TemporaryRead || this == ProductProblem.Storage ||
        this == ProductProblem.LegacyBlocked || this == ProductProblem.Unknown

private fun SelectedFile.analyticsFormat(): AnalyticsFormat? = AnalyticsFormat.entries.find { it.name == format }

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
    ProductProblem.RestrictedUpdate, ProductProblem.Permission, ProductProblem.PlatformBlocked,
    ProductProblem.LegacyBlocked -> AnalyticsReason.POLICY
    ProductProblem.AssetBlocked -> AnalyticsReason.EXTRA_DATA
    ProductProblem.Changed -> AnalyticsReason.FILE_CHANGED
    ProductProblem.PackageConflict, ProductProblem.Unknown -> AnalyticsReason.OTHER
}

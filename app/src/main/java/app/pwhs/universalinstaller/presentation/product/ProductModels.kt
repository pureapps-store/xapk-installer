package app.pwhs.universalinstaller.presentation.product

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import app.pwhs.universalinstaller.R
import app.pwhs.core.install.SdkCompatibilityIssue
import app.pwhs.core.install.AbiCompatibilityIssue
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

sealed interface ProductPage {
    data class Home(
        val recent: List<ProductFile> = emptyList(), val feedback: String? = null, val storage: HomeStorage = HomeStorage(),
        val instructionsDismissed: Boolean = false,
    ) : ProductPage
    data class Picker(
        val folder: PickerFolderState,
        val sessionKey: String = "",
        val sharedStorage: Boolean = false,
        val breadcrumbs: List<String> = emptyList(),
        val locatedFileId: String? = null,
    ) : ProductPage
    data class Review(
        val packageReview: ProductReview,
        val inspecting: Boolean = false,
        val requestedAction: ProductAction? = null,
        val canQueueInstall: Boolean = false,
        val unpackingBundle: Boolean = false,
        val queuedInstallPackageName: String? = null,
        val awaitingArchiveInstall: Boolean = false,
    ) : ProductPage
    data class Progress(
        val appLabel: String?,
        val phase: ProductPhase,
        val progress: Float? = null,
        val canCancel: Boolean = false,
        val canResume: Boolean = false,
        val rechecking: Boolean = false,
        val recheckComplete: Boolean = false,
        val review: ProductReview? = null,
        val confirmationDismissed: Boolean = false,
    ) : ProductPage
    data class Result(val result: ProductResult, val review: ProductReview? = null) : ProductPage {
        val canNavigateTv get() = review != null && result.outcome == ProductOutcome.Failed
    }
    data class Files(
        val files: List<ProductFile>,
        val feedback: String? = null,
        val deviceAccess: DeviceAccess = DeviceAccess.Unavailable,
        val checkingInstalledApps: Boolean = false,
        val installedAppsHidden: Boolean = false,
        val completedDeviceRefreshes: Int = 0,
        val manualRefreshInProgress: Boolean = false,
        val installAccessGranted: Boolean = true,
        val typeFilter: FileTypeFilter = FileTypeFilter.All,
        val permissionSetupComplete: Boolean = true,
        val initialScanInProgress: Boolean = false,
        val tab: ProductTab = ProductTab.Files,
        val completedUninstalls: Int = 0,
        val manualFileSelection: Boolean = false,
    ) : ProductPage {
        val needsPermissions get() = deviceAccess == DeviceAccess.NeedsPermission
        val permissionsGranted get() = !needsPermissions && installAccessGranted
        val showPermissionSetup get() = tab == ProductTab.Apks && (!permissionsGranted || !permissionSetupComplete)
        val loading get() = deviceAccess == DeviceAccess.Loading || checkingInstalledApps
        val showsLoadingIndicator get() = loading && !showPermissionSetup
        val canBrowseEarlyOnTv get() = tab == ProductTab.Apks && initialScanInProgress &&
            !manualRefreshInProgress && !showPermissionSetup && files.isNotEmpty()
    }
    data class Transfer(val file: TransferFile? = null, val reading: Boolean = false, val invalidFile: Boolean = false,
        val wifi: app.pwhs.universalinstaller.transfer.TransferState = app.pwhs.universalinstaller.transfer.TransferState(),
    ) : ProductPage
    data class History(val entries: List<ProductHistoryEntry>) : ProductPage
    data class Settings(
        val theme: ProductTheme,
        val version: String,
        val links: Set<ProductLink> = emptySet(),
        val showInstalledApps: Boolean = true,
        val showSystemApps: Boolean = false,
    ) : ProductPage
    data object Help : ProductPage
    data object Licenses : ProductPage
    data class Terms(val uri: Uri) : ProductPage
    data class Privacy(val uri: Uri) : ProductPage
}

internal val ProductPage.isTopLevel: Boolean
    get() = this is ProductPage.Home || this is ProductPage.Files || this is ProductPage.History || this is ProductPage.Settings || this is ProductPage.Transfer

enum class DeviceAccess { Unavailable, NeedsPermission, Loading, Ready }

enum class ProductTab(@StringRes val title: Int) {
    Home(R.string.family_tab_home),
    Apks(R.string.product_apks),
    Files(R.string.product_apps),
    Transfer(R.string.product_send_to_tv),
    History(R.string.family_tab_history),
}

enum class FileTypeFilter(val format: String?) {
    All(null),
    Apk("APK"),
    Xapk("XAPK"),
    Apkm("APKM"),
    ApkPlus("APK+"),
    Apks("APKS"),
}

internal val newestPackageFirst = compareByDescending(ProductFile::newSinceRefresh)
    .thenByDescending(ProductFile::storageDateMillis)
    .thenByDescending(ProductFile::modifiedAtMillis)
    .thenBy(ProductFile::id)

sealed interface ProductAction {
    data class SelectTab(val tab: ProductTab) : ProductAction
    data object ChooseTransferFile : ProductAction
    data object SendTransferFile : ProductAction
    data object SendAnotherFile : ProductAction
    data class SelectTv(val tv: app.pwhs.universalinstaller.transfer.TvPeer) : ProductAction
    data class AnswerTransfer(val accepted: Boolean) : ProductAction
    data object ResetTransfer : ProductAction
    data object ReviewReceived : ProductAction
    data object SelectInstallerFromHome : ProductAction
    data object ChooseFile : ProductAction
    data object RequestDeviceAccess : ProductAction
    data object RequestInstallAccess : ProductAction
    data object ShowAppsAfterPermissions : ProductAction
    data object RefreshDeviceFiles : ProductAction
    data object ChangeFolder : ProductAction
    data object ChooseFolder : ProductAction
    data object BrowseDirectory : ProductAction
    data object CloseDirectory : ProductAction
    data object RefreshFolder : ProductAction
    data class ChooseFolderFile(val documentId: String) : ProductAction
    data class EnterDirectory(val id: String) : ProductAction
    data class OpenDirectoryBreadcrumb(val index: Int) : ProductAction
    data object Back : ProductAction
    data object ShowFiles : ProductAction
    data object ShowHistory : ProductAction
    data object ShowSettings : ProductAction
    data object RateApp : ProductAction
    data object ShareApp : ProductAction
    data object EmailFeedback : ProductAction
    data object ShowHelp : ProductAction
    data object ShowLicenses : ProductAction
    data object ShowTerms : ProductAction
    data object LeaveTermsForWebsite : ProductAction
    data class OpenLegalLink(val uri: Uri) : ProductAction
    data class OpenFile(val id: String) : ProductAction
    data class InstallFile(val id: String) : ProductAction
    data class ShareFile(val id: String) : ProductAction
    data object ShareReviewedFile : ProductAction
    data object ViewOnPlayStore : ProductAction
    data class ExportFile(val id: String) : ProductAction
    data class RemoveFile(val id: String) : ProductAction
    data class DeleteFile(val id: String, val sizeBytes: Long?, val modifiedAtMillis: Long?) : ProductAction
    data class Retry(val historyId: String? = null) : ProductAction
    data object Install : ProductAction
    data object InstallWithoutData : ProductAction
    data object OpenReviewedApp : ProductAction
    data object UninstallReviewedApp : ProductAction
    data object OpenFileLocation : ProductAction
    data class OpenHistorySecuritySettings(val historyId: String) : ProductAction
    data object OpenSecuritySettings : ProductAction
    data object LeaveInstaller : ProductAction
    data object ExitApp : ProductAction
    data object ResumeConfirmation : ProductAction
    data object Cancel : ProductAction
    data object OpenInstalledApp : ProductAction
    data object Done : ProductAction
    data object ClearHistory : ProductAction
    data class SetFileTypeFilter(val filter: FileTypeFilter) : ProductAction
    data class SetTheme(val mode: ProductTheme) : ProductAction
    data class SetShowInstalledApps(val show: Boolean) : ProductAction
    data class SetShowSystemApps(val show: Boolean) : ProductAction
    data class OpenLink(val link: ProductLink) : ProductAction
    data object CopyDiagnostic : ProductAction
    data object DismissHomeInstructions : ProductAction
    data object DismissFeedback : ProductAction
}

data class TransferFile(val name: String, val format: String, val sizeBytes: Long?)

data class PickerFolderFile(
    val id: String, val name: String, val format: String, val sizeBytes: Long?, val dateMillis: Long? = null,
)

data class PickerDirectory(
    val id: String,
    val name: String,
    val summary: PickerFolderSummary? = null,
)

data class PickerFolderSummary(val packageCount: Int = 0, val formats: List<String> = emptyList())

data class PickerFolderState(
    val label: String? = null,
    val files: List<PickerFolderFile> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val incomplete: Boolean = false,
    val directories: List<PickerDirectory> = emptyList(),
    val needsDeviceAccess: Boolean = false,
)

data class StorageSummary(val count: Int, val bytes: Long)

data class HomeStorage(
    val installed: StorageSummary? = null,
    val installers: StorageSummary? = null,
    val largestApp: ProductFile? = null,
    val needsDeviceAccess: Boolean = false,
    val hasDeviceScan: Boolean = true,
)

@Serializable
data class ProductFile(
    val id: String,
    val name: String,
    val format: String,
    val sizeBytes: Long?,
    val selectedAtMillis: Long,
    val available: Boolean = true,
    val sourceLabel: String? = null,
    val discovered: Boolean = false,
    val listedOnDevice: Boolean = false,
    val addedAtMillis: Long? = null,
    val modifiedAtMillis: Long? = null,
    val packageName: String? = null,
    val installed: Boolean = false,
    @Transient val installedIcon: ImageBitmap? = null,
    val installedAppLabel: String? = null,
    val newSinceRefresh: Boolean = false,
    val installedOnly: Boolean = false,
    val systemApp: Boolean = false,
    // Older Apps indexes stored only whether the installer was Google Play.
    val installedFromPlayStore: Boolean? = null,
    val version: String? = null,
    val minSdk: Int? = null,
    val archiveDetails: ArchiveDetails? = null,
    val installSource: AppInstallSource? = null,
    val versionCode: Long? = null,
    val installedVersionCode: Long? = null,
    val requiresAdditionalApks: Boolean? = null,
    val splitFailureConfiguration: String? = null,
    @Transient val archiveIcon: ImageBitmap? = null,
    @Transient val archiveIconChecked: Boolean = false,
    @Transient val installedArchiveCertificateMatches: Boolean? = null,
) {
    val storageDateMillis get() = addedAtMillis ?: modifiedAtMillis
    val appsDisplayName get() = installedAppLabel?.takeIf { showsInstalledIdentity } ?: name
    val isDifferentVersion get() = versionCode != null && installedVersionCode != null && versionCode != installedVersionCode
    val isOlderVersion get() = versionCode != null && installedVersionCode != null && versionCode < installedVersionCode
    val isNewerVersion get() = versionCode != null && installedVersionCode != null && versionCode > installedVersionCode
    val isInstalledVersion get() = installed && !isDifferentVersion
    val showsInstalledIdentity get() = installed && (!isDifferentVersion || reportedInstallSource != AppInstallSource.GooglePlay)
    val canShare get() = available && !installedOnly
    val reportedInstallSource get() = installSource ?: AppInstallSource.GooglePlay.takeIf { installedFromPlayStore == true }
}

@Serializable
enum class AppInstallSource(@StringRes val label: Int) {
    GooglePlay(R.string.product_install_source_play_store),
    PureApps(R.string.product_install_source_pureapps),
    @kotlinx.serialization.SerialName("SingleApk")
    Apk(R.string.product_install_source_pureapps),
    Xapk(R.string.product_install_source_pureapps),
    Apkm(R.string.product_install_source_pureapps),
    Apks(R.string.product_install_source_pureapps),
    ApkPlus(R.string.product_install_source_pureapps),
    ApkSet(R.string.product_install_source_pureapps),
    // Older indexes used "Apk" for every file-based install.
    @kotlinx.serialization.SerialName("Apk")
    PackageFile(R.string.product_install_source_package_file),
    OtherStore(R.string.product_install_source_other_store),
    System(R.string.product_install_source_system),
    Unknown(R.string.product_install_source_unknown),
}

data class ProductReview(
    val appLabel: String,
    val fileName: String,
    val packageName: String?,
    val format: String,
    val sizeBytes: Long?,
    val version: String? = null,
    val minSdk: Int? = null,
    val signerFingerprints: List<String> = emptyList(),
    val relation: ProductRelation = ProductRelation.Unknown,
    val problem: ProductProblem? = null,
    val assets: ProductAssets = ProductAssets.None,
    val icon: ImageBitmap? = null,
    val addedAtMillis: Long? = null,
    val modifiedAtMillis: Long? = null,
    val fileLocation: String? = null,
    val installedMinSdk: Int? = null,
    val firstInstalledAtMillis: Long? = null,
    val installedPermissions: List<InstalledPermission>? = null,
    val canBrowseFileLocation: Boolean = false,
    val canOpenApp: Boolean = false,
    val installedAppLabel: String? = null,
    val installedOnDevice: Boolean = false,
    val installedOnly: Boolean = false,
    val canShare: Boolean = false,
    val systemApp: Boolean = false,
    val installedBaseApkPath: String? = null,
    val installSource: AppInstallSource? = null,
) {
    val hasMatchingInstall get() = problem == null && relation == ProductRelation.Update
    val installedFromPlayStore get() = installSource == AppInstallSource.GooglePlay
    val canSharePlayStoreLink get() = !systemApp && !packageName.isNullOrBlank() && installedFromPlayStore
}

@Serializable
data class ArchiveDetails(
    val location: String?,
    val browserUri: String?,
    val signerFingerprints: List<String>,
)

@Serializable
data class InstalledPermission(val name: String, val label: String?, val granted: Boolean?)

data class ProductResult(
    val outcome: ProductOutcome,
    val appLabel: String? = null,
    val problem: ProductProblem? = null,
    val canRetry: Boolean = false,
    val canOpenApp: Boolean = false,
    val diagnostic: String? = null,
    val fileName: String? = null,
    val reviewFailure: Boolean = false,
    val sdkIssue: SdkCompatibilityIssue? = null,
    val abiIssue: AbiCompatibilityIssue? = null,
)

data class ProductHistoryEntry(
    val id: String,
    val appLabel: String,
    val endedAtMillis: Long,
    val outcome: ProductOutcome,
    val canRetry: Boolean = false,
    val fileName: String? = null,
    val version: String? = null,
    val problem: ProductProblem? = null,
    val packageName: String? = null,
    val iconPng: String? = null,
)

enum class ProductPhase { Preparing, AwaitingConfirmation, Installing, PlacingAssets, StatusUnavailable }

enum class ProductAssets { None, Supported, Unsupported }

enum class ProductRelation { Update, New, Unknown }

enum class ProductOutcome { Installed, Partial, Failed, Canceled, Unknown, Uninstalled }

enum class ProductTheme { System, Light, Dark }

enum class ProductLink { Privacy, Source, Support }

enum class ProductProblem {
    Unreadable,
    SharedFileUnavailable,
    TemporaryRead,
    Invalid,
    Unsupported,
    AndroidRejected,
    InstallTimeout,
    TestOnly,
    MissingSplits,
    MismatchedSplits,
    Incompatible,
    DeviceIncompatible,
    MissingSystemLibrary,
    AndroidVersion,
    Storage,
    PackageTooLarge,
    Changed,
    MixedSigners,
    SignatureConflict,
    PackageConflict,
    PlaySelfUpdate,
    Downgrade,
    LegacyBlocked,
    Permission,
    PlatformBlocked,
    AssetBlocked,
    Unknown,
}

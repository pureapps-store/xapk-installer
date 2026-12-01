package app.pwhs.universalinstaller.presentation.product

import androidx.compose.ui.graphics.ImageBitmap

sealed interface ProductPage {
    data class Home(val recent: List<ProductFile> = emptyList(), val feedback: String? = null) : ProductPage
    data class Picker(val folder: PickerFolderState, val sessionKey: String = "") : ProductPage
    data class Reading(val fileName: String? = null) : ProductPage
    data class Review(
        val packageReview: ProductReview,
        val permissionNeeded: Boolean = false,
        val permissionJustGranted: Boolean = false,
        val settingsReturnCount: Int = 0,
    ) : ProductPage
    data class Progress(
        val appLabel: String?,
        val phase: ProductPhase,
        val progress: Float? = null,
        val canCancel: Boolean = false,
        val canResume: Boolean = false,
        val rechecking: Boolean = false,
        val recheckComplete: Boolean = false,
    ) : ProductPage
    data class Result(val result: ProductResult) : ProductPage
    data class Files(
        val files: List<ProductFile>,
        val feedback: String? = null,
        val deviceAccess: DeviceAccess = DeviceAccess.Unavailable,
    ) : ProductPage
    data class History(val entries: List<ProductHistoryEntry>) : ProductPage
    data class Settings(
        val theme: ProductTheme,
        val version: String,
        val links: Set<ProductLink> = emptySet(),
    ) : ProductPage
    data object Help : ProductPage
    data object Licenses : ProductPage
}

enum class DeviceAccess { Unavailable, NeedsPermission, Loading, Ready }

enum class ProductTab { Home, Files, History }

sealed interface ProductAction {
    data class SelectTab(val tab: ProductTab) : ProductAction
    data object ChooseFile : ProductAction
    data object RequestDeviceAccess : ProductAction
    data object RefreshDeviceFiles : ProductAction
    data object ChangeFolder : ProductAction
    data object ChooseFolder : ProductAction
    data object RefreshFolder : ProductAction
    data class ChooseFolderFile(val documentId: String) : ProductAction
    data object Back : ProductAction
    data object ShowFiles : ProductAction
    data object ShowHistory : ProductAction
    data object ShowSettings : ProductAction
    data object ShowHelp : ProductAction
    data object ShowLicenses : ProductAction
    data class OpenFile(val id: String) : ProductAction
    data class InstallFile(val id: String) : ProductAction
    data class UninstallFile(val id: String) : ProductAction
    data class ShareFile(val id: String) : ProductAction
    data class ExportFile(val id: String) : ProductAction
    data class RemoveFile(val id: String) : ProductAction
    data class Retry(val historyId: String? = null) : ProductAction
    data object Install : ProductAction
    data object InstallWithoutData : ProductAction
    data object OpenInstallSettings : ProductAction
    data class OpenHistorySecuritySettings(val historyId: String) : ProductAction
    data object OpenSecuritySettings : ProductAction
    data object LeaveInstaller : ProductAction
    data object ResumeConfirmation : ProductAction
    data object Cancel : ProductAction
    data object OpenInstalledApp : ProductAction
    data object Done : ProductAction
    data object ClearHistory : ProductAction
    data class SetTheme(val mode: ProductTheme) : ProductAction
    data class OpenLink(val link: ProductLink) : ProductAction
    data object CopyDiagnostic : ProductAction
    data object DismissFeedback : ProductAction
}

data class PickerFolderFile(val id: String, val name: String, val format: String, val sizeBytes: Long?)

data class PickerFolderState(
    val label: String? = null,
    val files: List<PickerFolderFile> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val incomplete: Boolean = false,
)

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
    val installedIcon: ImageBitmap? = null,
) {
    val storageDateMillis get() = addedAtMillis ?: modifiedAtMillis
}

data class ProductReview(
    val appLabel: String,
    val fileName: String,
    val packageName: String,
    val format: String,
    val sizeBytes: Long?,
    val version: String? = null,
    val minSdk: Int? = null,
    val splitCount: Int = 0,
    val signerFingerprints: List<String> = emptyList(),
    val relation: ProductRelation = ProductRelation.Unknown,
    val problem: ProductProblem? = null,
    val assets: ProductAssets = ProductAssets.None,
    val icon: ImageBitmap? = null,
    val sourceLabel: String? = null,
)

data class ProductResult(
    val outcome: ProductOutcome,
    val appLabel: String? = null,
    val problem: ProductProblem? = null,
    val canRetry: Boolean = false,
    val canOpenApp: Boolean = false,
    val diagnostic: String? = null,
    val fileName: String? = null,
    val reviewFailure: Boolean = false,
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
)

enum class ProductPhase { Preparing, AwaitingConfirmation, Installing, PlacingAssets, StatusUnavailable }

enum class ProductAssets { None, Supported, Unsupported }

enum class ProductRelation { Update, New, Unknown }

enum class ProductOutcome { Installed, Partial, Failed, Canceled, Unknown }

enum class ProductTheme { System, Light, Dark }

enum class ProductLink { Privacy, Source, Support, Website }

enum class ProductProblem {
    Unreadable,
    SharedFileUnavailable,
    TemporaryRead,
    Invalid,
    Unsupported,
    AndroidRejected,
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
    RestrictedUpdate,
    Downgrade,
    LegacyBlocked,
    Permission,
    PlatformBlocked,
    AssetBlocked,
    Unknown,
}

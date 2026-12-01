package app.pwhs.universalinstaller.presentation.product

import android.content.ClipData
import android.content.ClipboardManager
import android.text.BidiFormatter
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductReviewContent(page: ProductPage.Review, onAction: (ProductAction) -> Unit) {
    val file = page.packageReview
    val appOnly = file.assets == ProductAssets.Unsupported
    var consent by rememberSaveable(file.packageName, file.fileName, file.version, file.sizeBytes) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(page.settingsReturnCount) {
        if (page.settingsReturnCount > 0) scroll.scrollTo(0)
    }

    ProductColumn(scroll) {
        ReviewIdentity(file)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val problem = file.problem
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                problem != null -> ReviewWarning(problem.title(), problem.detail(), error = true)
                appOnly -> {
                    ReviewWarning(R.string.product_assets_unsupported_title, R.string.decision_assets_detail)
                    if (!page.permissionNeeded) {
                        Row(
                            Modifier.fillMaxWidth().productFocusRing().toggleable(
                                value = consent, role = Role.Checkbox, onValueChange = { consent = it },
                            ).heightIn(min = 48.dp).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(checked = consent, onCheckedChange = null)
                            Text(stringResource(R.string.product_assets_consent), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                file.relation == ProductRelation.Update -> Text(
                    stringResource(R.string.product_update_known), style = MaterialTheme.typography.bodyLarge,
                )
            }

            if (problem == null) {
                if (file.assets == ProductAssets.Supported) ProductSupportingText(stringResource(R.string.product_assets_included))
                if (page.permissionJustGranted) {
                    Text(
                        stringResource(R.string.flow_permission_granted),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (page.permissionNeeded) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.decision_permission_title), style = MaterialTheme.typography.titleMedium)
                        ProductSupportingText(stringResource(R.string.flow_permission_explanation))
                    }
                } else ProductSupportingText(stringResource(R.string.flow_review_caution))
                val actionLabel = when {
                    page.permissionNeeded -> R.string.product_open_android_settings
                    appOnly && file.relation == ProductRelation.Update -> R.string.flow_update_without_data
                    appOnly && file.relation == ProductRelation.Unknown -> R.string.flow_continue_without_data
                    appOnly -> R.string.product_install_only
                    file.relation == ProductRelation.Update -> R.string.product_update_app
                    file.relation == ProductRelation.New -> R.string.product_install_app
                    else -> R.string.flow_continue_in_android
                }
                ProductButton(actionLabel, enabled = page.permissionNeeded || !appOnly || consent) {
                    if (page.permissionNeeded) onAction(ProductAction.OpenInstallSettings)
                    else onAction(if (appOnly) ProductAction.InstallWithoutData else ProductAction.Install)
                }
                if (appOnly) SecondaryAction(R.string.product_choose_again) { onAction(ProductAction.ChooseFile) }
            } else {
                ProductButton(R.string.product_choose_again) { onAction(ProductAction.ChooseFile) }
            }
        }

        Disclosure(R.string.flow_technical_details) { PackageDetails(file) }
    }
}

@Composable
private fun ReviewIdentity(file: ProductReview) {
    val colors = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale
    val bidi = BidiFormatter.getInstance(LocalConfiguration.current.locales[0])
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 68.dp + 168.dp * scale
            val content: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProductHeading(file.appLabel)
                    val format = if (file.format == "APK SET") stringResource(R.string.flow_apk_set) else file.format
                    val facts = listOfNotNull(
                        file.version?.let { stringResource(R.string.product_version, it) },
                        format, fileSize(file.sizeBytes),
                    ).joinToString(" · ") { bidi.unicodeWrap(it) }
                    Text(facts, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (narrow) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PackageIcon(file, 44.dp)
                    content()
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PackageIcon(file, 52.dp)
                    content()
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SelectionContainer { FileName(file.fileName) }
            file.sourceLabel?.let { source ->
                Text(stringResource(R.string.decision_source, bidi.unicodeWrap(source)),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PackageIcon(file: ProductReview, size: Dp) {
    if (file.icon == null) PackageMark(size, packageFileGlyph(file.format))
    else Image(file.icon, null, Modifier.size(size).clip(MaterialTheme.shapes.medium))
}

@Composable
private fun FileName(name: String, textAlign: TextAlign = TextAlign.Start) {
    Text(name, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = textAlign)
}

@Composable
private fun Disclosure(@StringRes label: Int, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.animateContentSize(tween(160))) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DisclosureButton(label, expanded, onToggle = { expanded = !expanded },
            labelStyle = MaterialTheme.typography.titleSmall, leading = {
                Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            })
        if (expanded) {
            Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
        }
    }
}

@Composable
private fun PackageDetails(file: ProductReview) {
    val context = LocalContext.current
    var copied by rememberSaveable(file.packageName, file.fileName) { mutableStateOf(false) }
    DetailField(R.string.product_package_id, file.packageName)
    val api = file.minSdk
    val version = api?.let { androidReleaseNames.getOrNull(it - 1) }
    val minimum = when {
        api == null -> stringResource(R.string.product_unknown_value)
        version != null -> stringResource(R.string.flow_android_version, version, api)
        else -> stringResource(R.string.flow_android_api, api)
    }
    DetailField(R.string.flow_minimum_android, minimum)
    if (file.splitCount > 0 || file.format == "APK SET") {
        val count = file.splitCount + 1
        DetailField(R.string.product_selected_parts, pluralStringResource(R.plurals.flow_apk_count, count, count))
    }
    val fingerprints = file.signerFingerprints
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.product_certificate_fingerprint), style = MaterialTheme.typography.labelLarge)
        if (fingerprints.isEmpty()) ProductSupportingText(stringResource(R.string.product_unknown_value))
        else {
            val clipboardLabel = stringResource(R.string.product_certificate_fingerprint)
            for (digest in fingerprints) {
                SelectionContainer {
                    Text(
                        digest.chunked(4).joinToString(" "),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                    )
                }
            }
            ProductSupportingText(stringResource(R.string.product_file_provided_identity))
            TextButton(modifier = Modifier.productFocusRing(), onClick = {
                context.getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                    clipboard.setPrimaryClip(ClipData.newPlainText(clipboardLabel, fingerprints.joinToString("\n")))
                    copied = true
                }
            }) {
                Text(stringResource(if (copied) R.string.flow_copied else R.string.flow_copy_fingerprint))
            }
        }
    }
}

// Android platform release names by API level. Unknown future levels keep their numeric API label.
private val androidReleaseNames = listOf(
    "1.0", "1.1", "1.5", "1.6", "2.0", "2.0.1", "2.1", "2.2", "2.3", "2.3.3", "3.0",
    "3.1", "3.2", "4.0", "4.0.3", "4.1", "4.2", "4.3", "4.4", "4.4W", "5.0", "5.1",
    "6.0", "7.0", "7.1", "8.0", "8.1", "9", "10", "11", "12", "12L", "13", "14", "15", "16", "17",
)

@Composable
private fun DetailField(@StringRes label: Int, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)) }
    }
}

@Composable
private fun ReviewWarning(@StringRes title: Int, @StringRes detail: Int, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (error) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, null, Modifier.size(20.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SecondaryAction(@StringRes label: Int, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().productFocusRing().heightIn(min = 48.dp)) { Text(stringResource(label)) }
}

// Keep short status pages balanced while allowing all content to scroll on a short display.
@Composable
private fun StatusColumn(spacing: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.widthIn(max = 480.dp).fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = spacing),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
            content = content,
        )
    }
}

@Composable
private fun StatusHeading(title: String, appLabel: String? = null, fileName: String? = null) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            title,
            Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
        )
        appLabel?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        fileName?.let { FileName(it, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun StatusDetail(@StringRes message: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(message), modifier.widthIn(max = 360.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
}

@Composable
internal fun ProductReading(fileName: String?, onAction: (ProductAction) -> Unit) {
    StatusColumn {
        PackageMark(56.dp)
        StatusHeading(stringResource(R.string.product_reading), fileName = fileName)
        LinearProgressIndicator(Modifier.widthIn(max = 240.dp).fillMaxWidth())
        SecondaryAction(R.string.product_cancel) { onAction(ProductAction.Cancel) }
    }
}

@Composable
internal fun ProductProgress(page: ProductPage.Progress, onAction: (ProductAction) -> Unit) {
    val waiting = page.phase == ProductPhase.AwaitingConfirmation || page.phase == ProductPhase.Installing
    val unresolved = page.phase == ProductPhase.StatusUnavailable
    val phase = when (page.phase) {
        ProductPhase.Preparing -> R.string.product_preparing
        ProductPhase.AwaitingConfirmation, ProductPhase.Installing -> R.string.flow_waiting
        ProductPhase.PlacingAssets -> R.string.product_placing_assets
        ProductPhase.StatusUnavailable -> R.string.product_status_unknown
    }
    var cancel by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = page.canCancel && !cancel) { cancel = true }
    StatusColumn {
        PackageMark(56.dp)
        StatusHeading(stringResource(phase), appLabel = page.appLabel)
        when {
            unresolved -> {
                val feedback = when {
                    page.rechecking -> R.string.flow_checking_status
                    page.recheckComplete -> R.string.flow_still_pending
                    else -> R.string.flow_active_unknown
                }
                StatusDetail(feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            waiting -> StatusDetail(if (page.canResume) R.string.flow_resume_prompt_detail else R.string.flow_waiting_detail)
            else -> {
                val fraction = page.progress?.takeIf { it.isFinite() && it in 0f..1f }
                val track = Modifier.widthIn(max = 240.dp).fillMaxWidth()
                if (fraction == null) LinearProgressIndicator(track)
                else LinearProgressIndicator(progress = { fraction }, modifier = track)
            }
        }
        if (page.canResume) {
            ProductButton(if (waiting) R.string.flow_reopen_prompt else R.string.product_check_status, enabled = !page.rechecking) {
                onAction(ProductAction.ResumeConfirmation)
            }
        }
        if (unresolved) SecondaryAction(R.string.flow_leave_installer) { onAction(ProductAction.LeaveInstaller) }
        if (page.canCancel) SecondaryAction(R.string.product_cancel_install) { cancel = true }
    }
    if (cancel && page.canCancel) {
        ProductConfirmDialog(
            title = R.string.flow_cancel_title,
            message = R.string.flow_cancel_detail,
            confirm = R.string.product_cancel_install,
            dismiss = R.string.flow_keep_installing,
            onDismiss = { cancel = false },
            onConfirm = {
                cancel = false
                onAction(ProductAction.Cancel)
            },
        )
    }
}

@Composable
internal fun ProductResultContent(result: ProductResult, onAction: (ProductAction) -> Unit) {
    val outcome = result.outcome
    val problem = result.problem ?: ProductProblem.Unknown
    StatusColumn(spacing = if (outcome == ProductOutcome.Failed) 16.dp else 24.dp) {
        if (outcome == ProductOutcome.Failed) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ResultIcon(outcome, size = 40.dp)
                ProductHeading(stringResource(problem.title()), announce = true)
                ProductSupportingText(stringResource(problem.detail()))
            }
        } else {
            ResultIcon(outcome)
            StatusHeading(stringResource(outcome.label()))
            when (outcome) {
                ProductOutcome.Partial -> StatusDetail(R.string.product_problem_assets_detail)
                ProductOutcome.Unknown -> StatusDetail(R.string.flow_terminal_unknown)
                else -> Unit
            }
        }
        if (result.appLabel != null || result.fileName != null) ReceiptIdentity(result)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (outcome) {
                ProductOutcome.Installed -> if (result.canOpenApp) {
                    ProductButton(R.string.product_open_app) { onAction(ProductAction.OpenInstalledApp) }
                    SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                } else ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                ProductOutcome.Partial -> {
                    ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                    SecondaryAction(R.string.product_choose_again) { onAction(ProductAction.ChooseFile) }
                }
                ProductOutcome.Canceled -> {
                    ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                    if (result.canRetry) SecondaryAction(R.string.flow_review_again) { onAction(ProductAction.Retry()) }
                }
                ProductOutcome.Unknown -> ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                ProductOutcome.Failed -> {
                    val chooseLabel = when (problem) {
                        ProductProblem.Unreadable -> R.string.flow_find_file
                        ProductProblem.SharedFileUnavailable -> R.string.product_choose_file
                        else -> R.string.product_choose_again
                    }
                    when (problem) {
                        ProductProblem.LegacyBlocked -> {
                            ProductButton(R.string.flow_security_settings) { onAction(ProductAction.OpenSecuritySettings) }
                            if (result.canRetry) SecondaryAction(R.string.flow_review_again) { onAction(ProductAction.Retry()) }
                            SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                        }
                        ProductProblem.PlatformBlocked -> {
                            ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                            SecondaryAction(chooseLabel) { onAction(ProductAction.ChooseFile) }
                        }
                        else -> {
                            if (result.canRetry) {
                                ProductButton(R.string.product_retry) { onAction(ProductAction.Retry()) }
                                SecondaryAction(chooseLabel) { onAction(ProductAction.ChooseFile) }
                            } else ProductButton(chooseLabel) { onAction(ProductAction.ChooseFile) }
                            SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                        }
                    }
                }
            }
        }
        if (!result.diagnostic.isNullOrBlank() && outcome != ProductOutcome.Canceled) {
            Disclosure(R.string.flow_technical_details) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.flow_diagnostic_code), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SelectionContainer {
                        Text(result.diagnostic,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
                    }
                }
                TextButton(onClick = { onAction(ProductAction.CopyDiagnostic) }, modifier = Modifier.productFocusRing()) { Text(stringResource(R.string.product_copy_diagnostic)) }
            }
        }
    }
}

@Composable
private fun ReceiptIdentity(result: ProductResult) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLow) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (LocalDensity.current.fontScale < 1.5f) PackageMark(40.dp)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                result.appLabel?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                result.fileName?.let { FileName(it) }
            }
        }
    }
}

@Composable
internal fun ResultIcon(outcome: ProductOutcome, size: Dp = 72.dp) {
    val colors = MaterialTheme.colorScheme
    val (icon, ink, paper) = when (outcome) {
        ProductOutcome.Installed -> Triple(Icons.Outlined.Check, colors.onTertiaryContainer, colors.tertiaryContainer)
        ProductOutcome.Partial -> Triple(Icons.Outlined.Warning, colors.onSecondaryContainer, colors.secondaryContainer)
        ProductOutcome.Failed -> Triple(Icons.Outlined.Warning, colors.onErrorContainer, colors.errorContainer)
        ProductOutcome.Canceled -> Triple(Icons.Outlined.Close, colors.onSurfaceVariant, colors.surfaceContainer)
        ProductOutcome.Unknown -> Triple(Icons.Outlined.Info, colors.onSurfaceVariant, colors.surfaceContainer)
    }
    Surface(color = paper, contentColor = ink, shape = CircleShape) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(size * 0.5f))
        }
    }
}

internal fun ProductOutcome.label(): Int = when (this) {
    ProductOutcome.Installed -> R.string.product_app_installed
    ProductOutcome.Partial -> R.string.product_partial
    ProductOutcome.Failed -> R.string.product_problem_unknown
    ProductOutcome.Canceled -> R.string.product_install_canceled
    ProductOutcome.Unknown -> R.string.product_status_unknown
}

internal fun ProductProblem.title(): Int = when (this) {
    ProductProblem.Unreadable -> R.string.product_problem_unreadable
    ProductProblem.SharedFileUnavailable -> R.string.flow_shared_unavailable
    ProductProblem.TemporaryRead -> R.string.flow_temporary_read
    ProductProblem.Invalid -> R.string.product_problem_invalid
    ProductProblem.Unsupported -> R.string.flow_unsupported
    ProductProblem.AndroidRejected -> R.string.flow_android_rejected
    ProductProblem.TestOnly -> R.string.flow_test_only
    ProductProblem.MismatchedSplits -> R.string.flow_mismatched_parts
    ProductProblem.MissingSplits -> R.string.product_problem_splits
    ProductProblem.Incompatible -> R.string.product_problem_abi
    ProductProblem.DeviceIncompatible -> R.string.flow_device_incompatible
    ProductProblem.MissingSystemLibrary -> R.string.flow_missing_library
    ProductProblem.AndroidVersion -> R.string.product_problem_android
    ProductProblem.Storage -> R.string.product_problem_storage
    ProductProblem.PackageTooLarge -> R.string.product_problem_large
    ProductProblem.Changed -> R.string.product_problem_changed
    ProductProblem.MixedSigners -> R.string.flow_mixed_signers
    ProductProblem.SignatureConflict -> R.string.product_problem_signer
    ProductProblem.PackageConflict -> R.string.product_problem_conflict
    ProductProblem.Downgrade -> R.string.flow_downgrade
    ProductProblem.RestrictedUpdate -> R.string.product_problem_restricted
    ProductProblem.Permission -> R.string.product_install_permission_title
    ProductProblem.LegacyBlocked, ProductProblem.PlatformBlocked -> R.string.product_problem_blocked
    ProductProblem.AssetBlocked -> R.string.product_problem_assets
    ProductProblem.Unknown -> R.string.product_problem_unknown
}

private fun ProductProblem.detail(): Int = when (this) {
    ProductProblem.Unreadable -> R.string.product_problem_unreadable_detail
    ProductProblem.SharedFileUnavailable -> R.string.flow_shared_unavailable_detail
    ProductProblem.TemporaryRead -> R.string.flow_temporary_read_detail
    ProductProblem.Invalid -> R.string.product_problem_invalid_detail
    ProductProblem.Unsupported -> R.string.flow_unsupported_detail
    ProductProblem.AndroidRejected -> R.string.flow_android_rejected_detail
    ProductProblem.TestOnly -> R.string.flow_test_only_detail
    ProductProblem.MismatchedSplits -> R.string.flow_mismatched_parts_detail
    ProductProblem.MissingSplits -> R.string.product_problem_splits_detail
    ProductProblem.Incompatible -> R.string.product_problem_abi_detail
    ProductProblem.DeviceIncompatible -> R.string.flow_device_incompatible_detail
    ProductProblem.MissingSystemLibrary -> R.string.flow_missing_library_detail
    ProductProblem.AndroidVersion -> R.string.product_problem_android_detail
    ProductProblem.Storage -> R.string.product_problem_storage_detail
    ProductProblem.PackageTooLarge -> R.string.product_problem_large_detail
    ProductProblem.Changed -> R.string.product_problem_changed_detail
    ProductProblem.MixedSigners -> R.string.flow_mixed_signers_detail
    ProductProblem.SignatureConflict -> R.string.product_problem_signer_detail
    ProductProblem.PackageConflict -> R.string.product_problem_conflict_detail
    ProductProblem.RestrictedUpdate -> R.string.product_problem_restricted_detail
    ProductProblem.Downgrade -> R.string.flow_downgrade_detail
    ProductProblem.Permission -> R.string.flow_permission_explanation
    ProductProblem.LegacyBlocked -> R.string.flow_legacy_blocked_detail
    ProductProblem.PlatformBlocked -> R.string.product_problem_blocked_detail
    ProductProblem.AssetBlocked -> R.string.product_problem_assets_detail
    ProductProblem.Unknown -> R.string.product_problem_unknown_detail
}

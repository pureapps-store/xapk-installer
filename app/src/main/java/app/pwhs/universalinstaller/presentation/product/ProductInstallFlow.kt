package app.pwhs.universalinstaller.presentation.product

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.graphics.drawable.AnimatedVectorDrawable
import android.os.Environment
import android.os.Build
import android.widget.ImageView
import app.pwhs.core.install.SdkCompatibilityIssue
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pwhs.universalinstaller.R
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val detailColumnSpacing = 16.dp
internal val compactResultIconSize = 34.dp
private const val DETAIL_VALUE_WEIGHT = 0.66f
private const val REVIEW_FACTS_FLING_SCALE = 0.7f

@Composable
internal fun ProductReviewContent(
    page: ProductPage.Review,
    onAction: (ProductAction) -> Unit,
    progress: ProductPage.Progress? = null,
    result: ProductResult? = null,
) {
    ProductColumn(maxWidth = Dp.Unspecified, horizontalPadding = 0.dp) {
        val installed = result?.outcome == ProductOutcome.Installed || result?.outcome == ProductOutcome.Partial
        ReviewIdentity(page.packageReview, installed)
        Column(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = productColumnMaxWidth).fillMaxWidth()
                .padding(horizontal = productColumnHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                progress?.phase == ProductPhase.StatusUnavailable -> ProductProgress(progress, onAction, inline = true)
                result != null -> ProductResultContent(result, onAction, inline = true)
                else -> ReviewActions(page, onAction, progress)
            }
            val folderEnabled = result == null && progress == null && !page.inspecting
            val folderButton: (@Composable () -> Unit)? = if (page.packageReview.canBrowseFileLocation) {
                {
                    IconButton(
                        onClick = { onAction(ProductAction.OpenFileLocation) },
                        modifier = Modifier.productFocusRing(CircleShape),
                        enabled = folderEnabled,
                        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(painterResource(R.drawable.library_folder), stringResource(R.string.flow_review_open_folder))
                    }
                }
            } else null
            val showCertificate = result?.reviewFailure != true && (!page.inspecting ||
                page.packageReview.signerFingerprints.isNotEmpty() &&
                !(page.packageReview.installedOnDevice && page.packageReview.installedFromPlayStore))
            PackageDetails(page.packageReview, folderButton, showCertificate = showCertificate, inspecting = page.inspecting)
        }
    }
}

@Composable
internal fun ReviewActions(
    page: ProductPage.Review,
    onAction: (ProductAction) -> Unit,
    progress: ProductPage.Progress?,
    initialBackFocus: FocusRequester? = null,
) {
    val file = page.packageReview
    val chooseAnotherFile = if (LocalConfiguration.current.isTvMode()) ProductAction.BrowseDirectory else ProductAction.ChooseFile
    val idle = progress == null && page.requestedAction == null
    val uninstallLabel = if (page.requestedAction == ProductAction.UninstallReviewedApp) {
        R.string.product_uninstalling
    } else R.string.library_uninstall
    val checkingPlayStoreArchive = page.inspecting && file.installedOnDevice && file.installedFromPlayStore &&
        page.requestedAction != ProductAction.Install
    val openOnly = file.installedOnly || checkingPlayStoreArchive
    val appOnly = file.assets == ProductAssets.Unsupported
    val installed = file.hasMatchingInstall || (page.inspecting && file.installedOnDevice)
    val preparingTvApk = LocalConfiguration.current.isTvMode() && file.format == "APK" &&
        page.inspecting && page.canQueueInstall && !page.unpackingBundle && !installed && idle
    val actionsReady = idle && (!page.inspecting || installed || preparingTvApk)
    var consent by rememberSaveable(file.packageName, file.fileName, file.version, file.sizeBytes) { mutableStateOf(false) }
    val problem = file.problem
    val progressLabel = when {
        page.inspecting && page.unpackingBundle && (!installed || page.requestedAction == ProductAction.Install) ->
            R.string.product_unpacking
        page.inspecting && page.requestedAction == ProductAction.Install &&
            (file.format == "APK" || file.format == "XAPK") -> R.string.product_reading_details
        (progress != null && !progress.confirmationDismissed) || page.requestedAction == ProductAction.Install ->
            R.string.product_installing
        page.inspecting && !installed && !preparingTvApk -> R.string.product_reading_details
        else -> null
    }
    val focusOpen = file.installedOnly || (LocalConfiguration.current.isTvMode() && installed && file.canOpenApp)
    val preferredReady = if (openOnly) focusOpen && file.canOpenApp && idle else problem == null && actionsReady &&
        (if (focusOpen) file.canOpenApp else (!appOnly || consent) && progressLabel == null)
    val primaryFocus = remember { FocusRequester() }
    val openFocus = remember { FocusRequester() }
    val preferredFocus = if (focusOpen) openFocus else primaryFocus
    val tvInstallInProgress = LocalConfiguration.current.isTvMode() && progressLabel != null &&
        (page.requestedAction == ProductAction.Install || progress != null)
    // The temporary Play Store inspection layout replaces its Open button when details are ready.
    var initialFocusApplied by remember(openOnly, focusOpen) { mutableStateOf(false) }
    var fallbackApplied by remember(openOnly, focusOpen) { mutableStateOf(false) }
    LaunchedEffect(initialBackFocus, preferredReady, openOnly, focusOpen, tvInstallInProgress) {
        if (tvInstallInProgress) {
            primaryFocus.requestFocus()
        } else if (initialBackFocus != null && !initialFocusApplied) {
            if (preferredReady) initialFocusApplied = preferredFocus.requestFocus()
            else if (!fallbackApplied) fallbackApplied = initialBackFocus.requestFocus()
        }
    }
    val primaryModifier = if (tvInstallInProgress || (initialBackFocus != null && !focusOpen)) {
        Modifier.focusRequester(primaryFocus)
    } else Modifier
    val openModifier = if (initialBackFocus != null && focusOpen) Modifier.focusRequester(openFocus) else Modifier
    if (openOnly) {
        if (file.systemApp && !file.canOpenApp) return
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!file.systemApp) {
                ReviewOutlinedAction(uninstallLabel, Modifier.weight(1f).fillMaxHeight(), enabled = idle) {
                    onAction(ProductAction.UninstallReviewedApp)
                }
            }
            if (file.canOpenApp) {
                ProductButton(R.string.flow_review_open_app, Modifier.weight(1f).fillMaxHeight().then(openModifier), enabled = idle) {
                    onAction(ProductAction.OpenReviewedApp)
                }
            }
        }
        return
    }
    val uninstall = { onAction(ProductAction.UninstallReviewedApp) }
    val open = { onAction(ProductAction.OpenReviewedApp) }.takeIf { file.canOpenApp }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            problem != null -> ReviewWarning(problem.title(), problem.detail(), error = problem != ProductProblem.PlaySelfUpdate)
            appOnly -> {
                ReviewWarning(R.string.product_assets_unsupported_title, R.string.decision_assets_detail)
                Row(
                    Modifier.fillMaxWidth().productFocusRing().toggleable(
                        value = consent, role = Role.Checkbox, onValueChange = { consent = it },
                        enabled = actionsReady && !page.inspecting,
                    ).heightIn(min = 48.dp).padding(horizontal = tvFocusContentInset(), vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = consent, onCheckedChange = null)
                    Text(stringResource(R.string.product_assets_consent), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (problem == null) {
            if (file.assets == ProductAssets.Supported) ProductSupportingText(stringResource(R.string.product_assets_included))
            val actionLabel = when {
                appOnly && installed -> R.string.flow_reinstall_without_data
                appOnly -> R.string.product_install_only
                installed -> R.string.product_reinstall_app
                else -> R.string.library_install
            }
            val primaryAction = if (appOnly) ProductAction.InstallWithoutData else ProductAction.Install
            ReviewActionButtons(
                actionLabel,
                reinstall = installed,
                enabled = actionsReady && (!appOnly || consent),
                secondaryEnabled = actionsReady,
                progressLabel = progressLabel,
                uninstallLabel = uninstallLabel,
                primaryModifier = primaryModifier,
                openModifier = openModifier,
                onPrimary = { onAction(primaryAction) },
                onUninstall = uninstall.takeIf { installed && !file.systemApp },
                onOpen = open.takeIf { installed },
            )
            if (appOnly) SecondaryAction(R.string.product_choose_again) { onAction(chooseAnotherFile) }
        } else if (problem != ProductProblem.PlaySelfUpdate) {
            ProductButton(R.string.product_choose_again) { onAction(chooseAnotherFile) }
        }
    }
}

@Composable
private fun ReviewActionButtons(
    @StringRes label: Int,
    reinstall: Boolean,
    enabled: Boolean,
    secondaryEnabled: Boolean,
    @StringRes progressLabel: Int?,
    @StringRes uninstallLabel: Int,
    primaryModifier: Modifier,
    openModifier: Modifier,
    onPrimary: () -> Unit,
    onUninstall: (() -> Unit)?,
    onOpen: (() -> Unit)?,
) {
    if (!reinstall) {
        ProductButton(label, modifier = primaryModifier, enabled = enabled, progressLabel = progressLabel, onClick = onPrimary)
        return
    }
    val installing = progressLabel != null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val longReinstall = label == R.string.flow_reinstall_without_data
        val minimumRowWidth = when {
            onOpen != null && onUninstall != null && longReinstall -> 460.dp
            onOpen != null && onUninstall != null -> 326.dp
            longReinstall -> 328.dp
            else -> 236.dp
        }
        val sideBySide = maxWidth >= minimumRowWidth * LocalDensity.current.fontScale
        val openInRow = onOpen.takeIf { sideBySide }
        val openAbove = onOpen.takeUnless { sideBySide }
        Column(
            modifier = if (openAbove != null) Modifier.height(IntrinsicSize.Min) else Modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (openAbove != null) {
                ProductButton(
                    R.string.flow_review_open_app, Modifier.weight(1f).then(openModifier), enabled = secondaryEnabled,
                    keepEnabledColors = installing, onClick = openAbove,
                )
            }
            if (sideBySide || onOpen != null) {
                val reinstallWeight = when {
                    !longReinstall -> 1f
                    openInRow != null -> 2f
                    else -> 1.5f
                }
                val rowHeight = if (openAbove != null) Modifier.weight(1f) else Modifier.height(IntrinsicSize.Min)
                Row(
                    modifier = Modifier.fillMaxWidth().then(rowHeight),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ReviewOutlinedAction(
                        label, Modifier.weight(reinstallWeight).fillMaxHeight().then(primaryModifier), enabled = enabled,
                        progressLabel = progressLabel, onClick = onPrimary,
                    )
                    if (onUninstall != null) {
                        ReviewOutlinedAction(
                            uninstallLabel, Modifier.weight(1f).fillMaxHeight(), enabled = secondaryEnabled,
                            keepEnabledColors = installing, onClick = onUninstall,
                        )
                    }
                    if (openInRow != null) {
                        ProductButton(
                            R.string.flow_review_open_app, Modifier.weight(1f).fillMaxHeight().then(openModifier), enabled = secondaryEnabled,
                            keepEnabledColors = installing, onClick = openInRow,
                        )
                    }
                }
            } else {
                ReviewOutlinedAction(label, modifier = primaryModifier, enabled = enabled, progressLabel = progressLabel, onClick = onPrimary)
                if (onUninstall != null) {
                    ReviewOutlinedAction(uninstallLabel, enabled = secondaryEnabled, keepEnabledColors = installing, onClick = onUninstall)
                }
            }
        }
    }
}

@Composable
private fun ReviewOutlinedAction(
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keepEnabledColors: Boolean = false,
    @StringRes progressLabel: Int? = null,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val colors = MaterialTheme.colorScheme
    val canClick = enabled && progressLabel == null
    val buttonColors = ButtonDefaults.outlinedButtonColors().let {
        when {
            progressLabel != null -> it.withInstallingColors()
            keepEnabledColors -> it.copy(disabledContentColor = it.contentColor)
            else -> it
        }
    }
    ProductOutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = productButtonMinHeight).productFocusRing(shape)
            .then(if (progressLabel != null && LocalConfiguration.current.isTvMode()) Modifier.focusable() else Modifier),
        enabled = canClick,
        shape = shape,
        border = BorderStroke(1.dp, if (canClick || keepEnabledColors) colors.outline else colors.outlineVariant),
        colors = buttonColors,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (progressLabel != null) {
            InstallingButtonContent(label, progressLabel)
        } else {
            Text(stringResource(label))
        }
    }
}

@Composable
internal fun ButtonColors.withInstallingColors(): ButtonColors = copy(
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
internal fun InstallingButtonContent(@StringRes label: Int, @StringRes progressLabel: Int) {
    val previewing = progressLabel == R.string.product_unpacking || progressLabel == R.string.product_reading_details
    Box(contentAlignment = Alignment.Center) {
        // Preserve the height of labels that wrap, such as Reinstall without extra data.
        Text(stringResource(label), Modifier.alpha(0f).clearAndSetSemantics {})
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (LocalConfiguration.current.isTvMode()) {
                TvInstallSpinner(LocalContentColor.current)
            } else {
                ProductAnimatedSpinner(size = 14.dp, strokeWidth = 2.dp, color = LocalContentColor.current)
            }
            Text(
                stringResource(progressLabel),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                maxLines = if (previewing) 1 else Int.MAX_VALUE,
                overflow = if (previewing) TextOverflow.Ellipsis else TextOverflow.Clip,
                autoSize = if (previewing) TextAutoSize.StepBased(
                    minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize,
                ) else null,
            )
        }
    }
}

@Composable
private fun TvInstallSpinner(color: Color) {
    AndroidView(
        factory = ::TvInstallSpinnerView,
        modifier = Modifier.size(14.dp).progressSemantics(),
        update = { it.drawable.setTint(color.toArgb()) },
    )
}

// A platform animated vector runs on RenderThread on hardware-accelerated TVs.
// Keep the same drawable across confirmation and installation recompositions.
private class TvInstallSpinnerView(context: Context) : ImageView(context) {
    private val spinner = context.getDrawable(R.drawable.tv_install_spinner) as AnimatedVectorDrawable

    init {
        setImageDrawable(spinner)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        if (Build.VERSION.SDK_INT >= 24) super.onVisibilityAggregated(isVisible)
        if (isVisible) spinner.start() else spinner.stop()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT < 24 && isShown) spinner.start()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (Build.VERSION.SDK_INT < 24 && drawable != null) {
            if (visibility == VISIBLE && isShown) spinner.start() else spinner.stop()
        }
    }

    override fun onDetachedFromWindow() {
        spinner.stop()
        super.onDetachedFromWindow()
    }
}

@Composable
private fun ReviewIdentity(file: ProductReview, installedAfterReview: Boolean) {
    val showFilename = file.fileName.isNotBlank() && file.format != "APK SET" &&
        !installedAfterReview && !file.installedOnDevice && file.relation != ProductRelation.Update &&
        file.problem != ProductProblem.SignatureConflict
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        val contentInset = productColumnHorizontalPadding + (maxWidth - productColumnMaxWidth).coerceAtLeast(0.dp) / 2
        val narrow = maxWidth - contentInset * 2 < 68.dp + 168.dp * scale
        val iconSize = if (narrow) 44.dp else 52.dp
        val headerModifier = Modifier.fillMaxWidth().padding(horizontal = contentInset)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (narrow) {
                Column(headerModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PackageIcon(file, iconSize)
                    ReviewTitle(file, showFilename)
                }
            } else {
                Row(headerModifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PackageIcon(file, iconSize)
                    ReviewTitle(file, showFilename)
                }
            }
            ReviewFacts(file, iconSize, contentInset)
            if (file.format == "APK SET" && file.fileName.isNotEmpty()) {
                SelectionContainer(Modifier.padding(horizontal = contentInset)) { FileName(file.fileName) }
            }
        }
    }
}

@Composable
private fun ReviewTitle(file: ProductReview, showFilename: Boolean) {
    val title = if (showFilename) file.fileName else file.appLabel
    var truncated by remember(title) { mutableStateOf(false) }
    var showFullName by rememberSaveable(title, showFilename) { mutableStateOf(false) }
    val titleAction = if (showFilename || truncated) {
        val label = if (showFilename) R.string.library_show_filename else R.string.flow_review_show_full_app_name
        Modifier.productFocusRing().clickable(role = Role.Button, onClickLabel = stringResource(label)) {
            showFullName = true
        }.padding(horizontal = tvFocusContentInset())
    } else Modifier
    val titleSize = if (showFilename) Modifier.heightIn(min = 48.dp).wrapContentHeight() else Modifier
    Text(
        title,
        modifier = titleAction.then(titleSize).semantics { heading() },
        style = MaterialTheme.typography.headlineMedium.copy(textDirection = TextDirection.Content),
        maxLines = 1,
        overflow = TextOverflow.MiddleEllipsis,
        onTextLayout = {
            // Older text engines can ellipsize the middle without setting the line flag.
            if (!showFilename) truncated = it.isLineEllipsized(0) ||
                it.multiParagraph.intrinsics.maxIntrinsicWidth > it.size.width
        },
    )
    if (showFullName) {
        val label = if (showFilename) R.string.product_file_name else R.string.flow_review_app_name
        FullTextDialog(label, title) { showFullName = false }
    }
}

@Composable
private fun ReviewFacts(file: ProductReview, iconSize: Dp, contentInset: Dp) {
    val colors = MaterialTheme.colorScheme
    val dividerColor = colors.outline.copy(alpha = 0.45f)
    val lightSurface = colors.surface.luminance() >= 0.5f
    val labelColor = if (lightSurface) Color(0xFFB1B1B3) else colors.onSurfaceVariant
    val valueColor = colors.packageMetadataColor
    var versionTruncated by remember(file.version) { mutableStateOf(false) }
    var showFullVersion by rememberSaveable(file.version) { mutableStateOf(false) }
    val date = file.addedAtMillis ?: file.modifiedAtMillis
    val dateLabel = when {
        file.addedAtMillis != null -> R.string.flow_review_date_added
        file.modifiedAtMillis != null -> R.string.flow_review_date_last_updated
        else -> R.string.flow_review_date
    }
    val dateFact = Triple(dateLabel, date?.let { localizedFileDate(it) }.orEmpty(), 1.12f)
    val isLastUpdated = dateLabel == R.string.flow_review_date_last_updated
    val installedSdk = file.installedMinSdk?.let { "%d".format((androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault()), it) }
    val firstInstalled = file.firstInstalledAtMillis?.let { localizedFileDate(it) }
    val facts = listOfNotNull(
        Triple(R.string.flow_review_version, file.version.orEmpty(), 0.75f),
        Triple(R.string.flow_review_size, file.sizeBytes?.let { fileSize(it) }.orEmpty(), 0.95f),
        Triple(R.string.flow_minimum_android, file.minSdk?.let { androidRequirement(it) }.orEmpty(), 1.18f),
        installedSdk?.let { Triple(R.string.flow_review_minimum_sdk, it, 1.14f) },
        dateFact.takeUnless { isLastUpdated },
        firstInstalled?.let { Triple(R.string.flow_review_first_installed, it, 1.24f) },
        dateFact.takeIf { isLastUpdated },
    )
    val scrollState = rememberScrollState()
    val platformFling = ScrollableDefaults.flingBehavior()
    val fling = remember(platformFling) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val remaining = with(platformFling) { performFling(initialVelocity * REVIEW_FACTS_FLING_SCALE) }
                return remaining / REVIEW_FACTS_FLING_SCALE
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        val dividerWidth = 1.dp
        val minimumColumnWidth = 84.dp * LocalDensity.current.fontScale
        val totalWidthRatio = facts.sumOf { it.third.toDouble() }.toFloat()
        val centeredWidth = maxWidth - contentInset * 2
        val fittedColumnWidth = (centeredWidth - dividerWidth * facts.lastIndex) / totalWidthRatio
        val needsScroll = fittedColumnWidth < minimumColumnWidth
        val columnWidth = if (!needsScroll) {
            fittedColumnWidth
        } else {
            // Show as many complete fields as space allows, plus half of the next field.
            var completeWidthRatio = facts.first().third
            var widthWithPartialField = minimumColumnWidth
            for (index in 1..facts.lastIndex) {
                val nextWidthRatio = facts[index].third
                val previewRatio = completeWidthRatio + nextWidthRatio / 2
                val dividers = dividerWidth * index
                if ((centeredWidth - dividers) / previewRatio < minimumColumnWidth) break
                widthWithPartialField = (maxWidth - contentInset - dividers) / previewRatio
                completeWidthRatio += nextWidthRatio
            }
            widthWithPartialField
        }
        val typography = MaterialTheme.typography
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scrollState, overscrollEffect = null, flingBehavior = fling)
                .padding(start = contentInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            facts.forEachIndexed { index, (label, value, widthRatio) ->
                if (index > 0) {
                    VerticalDivider(Modifier.height(26.dp), thickness = dividerWidth, color = dividerColor)
                }
                val isVersion = label == R.string.flow_review_version
                val fieldWidth = columnWidth * widthRatio
                val textModifier = if (isVersion) Modifier.widthIn(min = iconSize) else Modifier
                val fieldModifier = if (isVersion) {
                    Modifier.width(fieldWidth.coerceAtLeast(iconSize))
                        .padding(end = (fieldWidth - iconSize).coerceIn(0.dp, 6.dp))
                } else Modifier.widthIn(min = fieldWidth).padding(horizontal = 6.dp)
                val versionAction = if (isVersion && versionTruncated && file.version != null) {
                    Modifier.productFocusRing().clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.flow_review_show_full_version),
                    ) { showFullVersion = true }.padding(horizontal = tvFocusContentInset())
                } else Modifier
                Column(
                    modifier = fieldModifier.then(versionAction).semantics(mergeDescendants = true) {},
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (isVersion) Alignment.Start else Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(label), color = labelColor, style = typography.labelMedium,
                        modifier = textModifier, textAlign = TextAlign.Center, maxLines = 1,
                    )
                    Text(
                        value, color = valueColor, style = typography.titleSmall,
                        modifier = textModifier, textAlign = TextAlign.Center, maxLines = 1,
                        overflow = if (isVersion) TextOverflow.Ellipsis else TextOverflow.Clip,
                        onTextLayout = if (isVersion) { layout -> versionTruncated = layout.isLineEllipsized(0) } else null,
                    )
                }
            }
        }
    }
    if (showFullVersion && file.version != null) {
        FullTextDialog(R.string.flow_review_version, file.version) { showFullVersion = false }
    }
}

@Composable
internal fun PackageIcon(file: ProductReview, size: Dp) {
    if (file.icon == null) {
        val showBackground = when (file.format) {
            "APK", "XAPK", "APKM" -> false
            else -> true
        }
        PackageMark(size, packageFileGlyph(file.format), showBackground = showBackground)
    } else {
        Image(file.icon, null, Modifier.size(size).clip(MaterialTheme.shapes.medium))
    }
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
internal fun PackageDetails(
    file: ProductReview, folderButton: (@Composable () -> Unit)?, showCertificate: Boolean, inspecting: Boolean,
    tvReadingScroll: ScrollState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tv = LocalConfiguration.current.isTvMode()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth >= (if (tv) 220.dp else 300.dp) * LocalDensity.current.fontScale
        val widthPx = constraints.maxWidth
        Column {
            Text(
                stringResource(R.string.flow_technical_details),
                modifier = Modifier.padding(top = 18.dp, bottom = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            val appName = file.installedAppLabel ?: file.appLabel.takeIf { file.relation == ProductRelation.Update }
            if (appName != null) {
                if (tv && inline) DetailField(R.string.flow_review_app_name, appName, inline = true, naturalLabelWidth = true)
                else AdaptiveTechnicalField(R.string.flow_review_app_name, appName, widthPx, allowInline = inline)
            } else if (file.format != "APK SET" && file.fileName.isNotEmpty()) {
                AdaptiveTechnicalField(R.string.flow_review_file_name, file.fileName, widthPx, allowInline = inline)
            }
            file.installSource?.let { source ->
                DetailField(R.string.flow_review_install_source, stringResource(source.label), inline, naturalLabelWidth = tv)
            }
            if (file.format != "APK SET" && !file.installedOnly) {
                DetailField(
                    R.string.flow_review_file_location,
                    file.fileLocation ?: if (inspecting) "" else stringResource(R.string.flow_review_location_unavailable),
                    inline,
                    folderButton = folderButton,
                    naturalLabelWidth = tv,
                )
            }
            if (file.installedOnly || file.installedFromPlayStore) file.installedBaseApkPath?.let { path ->
                val label = if (file.installedOnly && file.installedFromPlayStore) R.string.flow_review_file_location
                    else R.string.flow_review_installed_apk_location
                val parentPreview = "/data/app".takeIf { path.startsWith("$it/") }
                DetailField(label, path, inline, parentPreview = parentPreview, naturalLabelWidth = tv)
            }
            val packageName = file.packageName
            if (packageName != null) AdaptiveTechnicalField(R.string.product_package_id, packageName, widthPx)
            if (showCertificate && !file.installedOnly) {
                TechnicalIdentifier(R.string.product_certificate_fingerprint, file.signerFingerprints)
            }
            if (packageName != null && file.installedPermissions != null) {
                HorizontalDivider(color = colors.outlineVariant)
                InstalledPermissions(packageName, file.installedPermissions, tvReadingScroll)
            }
        }
    }
}

@Composable
private fun AdaptiveTechnicalField(@StringRes label: Int, value: String, widthPx: Int, allowInline: Boolean = true) {
    val labelText = stringResource(label)
    val style = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val naturalLabelWidth = LocalConfiguration.current.isTvMode()
    val gap = with(LocalDensity.current) { (if (naturalLabelWidth) 8.dp else detailColumnSpacing).roundToPx() }
    val rowWidth = (widthPx - gap).coerceAtLeast(0)
    val valueWidth = if (naturalLabelWidth) {
        (rowWidth - measurer.measure(labelText, style, maxLines = 1, softWrap = false).size.width).coerceAtLeast(0)
    } else (rowWidth * DETAIL_VALUE_WEIGHT).roundToInt()

    fun fitsOnOneLine(text: String, width: Int): Boolean = !measurer.measure(
        text, style, maxLines = 1, constraints = Constraints(maxWidth = width),
    ).hasVisualOverflow

    if (fitsOnOneLine(labelText, rowWidth - valueWidth) && fitsOnOneLine(value, valueWidth)) {
        DetailField(label, value, inline = allowInline, naturalLabelWidth = naturalLabelWidth)
    } else {
        TechnicalIdentifier(label, listOf(value))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun TechnicalIdentifier(@StringRes label: Int, values: List<String>) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val isAppName = label == R.string.flow_review_app_name
    val valueStyle = if (isAppName) typography.bodyMedium.copy(textDirection = TextDirection.Content)
        else typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(label), color = colors.onSurfaceVariant, style = typography.bodyMedium)
        for (value in values) {
            SelectionContainer(Modifier.skipTvStaticTextFocus()) {
                Text(
                    value,
                    color = colors.onSurface,
                    style = valueStyle,
                    maxLines = if (isAppName) 1 else Int.MAX_VALUE,
                    overflow = if (isAppName) TextOverflow.MiddleEllipsis else TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun DetailField(
    @StringRes label: Int,
    value: String,
    inline: Boolean,
    folderButton: (@Composable () -> Unit)? = null,
    parentPreview: String? = null,
    naturalLabelWidth: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val labelContent: @Composable (Modifier) -> Unit = { modifier ->
        Text(stringResource(label), modifier, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    if (inline) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(if (naturalLabelWidth) 8.dp else detailColumnSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labelContent(if (naturalLabelWidth) Modifier else Modifier.weight(1f - DETAIL_VALUE_WEIGHT))
            DetailValue(label, value, TextAlign.End, Modifier.weight(if (naturalLabelWidth) 1f else DETAIL_VALUE_WEIGHT), folderButton, parentPreview)
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            labelContent(Modifier)
            DetailValue(label, value, TextAlign.Start, Modifier.fillMaxWidth(), folderButton, parentPreview)
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun DetailValue(
    @StringRes label: Int,
    value: String,
    alignment: TextAlign,
    modifier: Modifier,
    folderButton: (@Composable () -> Unit)?,
    parentPreview: String?,
) {
    if (label == R.string.flow_review_file_location || label == R.string.flow_review_installed_apk_location) {
        FileLocationValue(label, value, alignment, modifier, folderButton, parentPreview)
    } else {
        val compactTvValue = LocalConfiguration.current.isTvMode() && alignment == TextAlign.End &&
            (label == R.string.flow_review_app_name || label == R.string.flow_review_install_source)
        SelectableDetailValue(value, alignment, modifier.skipTvStaticTextFocus(), color = MaterialTheme.colorScheme.onSurface,
            singleLine = compactTvValue)
    }
}

@Composable
private fun Modifier.skipTvStaticTextFocus(): Modifier =
    if (LocalConfiguration.current.isTvMode()) focusProperties { canFocus = false } else this

@Composable
private fun SelectableDetailValue(
    value: String,
    alignment: TextAlign,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    singleLine: Boolean = false,
) {
    val style = MaterialTheme.typography.bodyMedium
    SelectionContainer(modifier) {
        Text(value, Modifier.fillMaxWidth(), color = color, style = style, textAlign = alignment,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) TextOverflow.MiddleEllipsis else TextOverflow.Clip,
            autoSize = if (singleLine) TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize) else null)
    }
}

@Suppress("DEPRECATION")
@Composable
private fun FileLocationValue(
    @StringRes label: Int,
    value: String,
    alignment: TextAlign,
    modifier: Modifier,
    folderButton: (@Composable () -> Unit)?,
    parentPreview: String?,
) {
    val primaryStoragePath = Environment.getExternalStorageDirectory().path
    val displayPath = if (value == primaryStoragePath || value.startsWith("$primaryStoragePath/")) {
        stringResource(R.string.flow_review_internal_storage) + value.removePrefix(primaryStoragePath)
    } else value
    val folders = displayPath.split('/').filter(String::isNotEmpty)
    val tv = LocalConfiguration.current.isTvMode()
    var showLocation by rememberSaveable(value) { mutableStateOf(false) }
    val hasLocation = folders.isNotEmpty()
    val showFullLocation = { showLocation = true }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasLocation) {
            BoxWithConstraints(
                Modifier.weight(1f).heightIn(min = 48.dp).productFocusRing().clickable(
                    onClickLabel = stringResource(R.string.flow_review_show_full_location),
                    role = Role.Button,
                    onClick = showFullLocation,
                ).padding(horizontal = tvFocusContentInset()),
                contentAlignment = Alignment.CenterStart,
            ) {
                val folder = folders.last()
                val folderStyle = MaterialTheme.typography.bodyMedium
                if (tv) {
                    val directPath = parentPreview?.let { "$it/$folder" }
                    val compactPath = if (parentPreview != null && value != directPath) "$parentPreview/.../$folder" else displayPath
                    Text(compactPath, Modifier.fillMaxWidth(), style = folderStyle, textAlign = alignment,
                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = folderStyle.fontSize))
                } else {
                    val measurer = rememberTextMeasurer()
                    val showParents = folders.size > 1 && !measurer.measure(
                        folder, folderStyle, maxLines = 1, constraints = Constraints(maxWidth = constraints.maxWidth),
                    ).hasVisualOverflow
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (showParents) {
                            Text(
                                parentPreview ?: folders.dropLast(1).joinToString(" › "), Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall, textAlign = alignment,
                                maxLines = 1, overflow = TextOverflow.StartEllipsis,
                            )
                        }
                        Text(
                            folder, Modifier.fillMaxWidth(), style = folderStyle, textAlign = alignment,
                            maxLines = if (showParents) 1 else 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            SelectableDetailValue(value, alignment, Modifier.weight(1f).skipTvStaticTextFocus())
        }
        folderButton?.invoke()
    }
    if (showLocation) {
        val clipboard = LocalClipboard.current
        val scope = rememberCoroutineScope()
        val locationLabel = stringResource(label)
        val doneFocus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { showLocation = false },
            title = { Text(locationLabel) },
            text = { SelectableDetailValue(value, TextAlign.Start, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                if (tv) {
                    LaunchedEffect(Unit) { doneFocus.requestFocus() }
                    TvDialogTextButton(R.string.product_done, onClick = { showLocation = false },
                        modifier = Modifier.focusRequester(doneFocus))
                } else {
                    LocationDialogButton(
                        R.string.flow_review_copy_path,
                        onClick = {
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(locationLabel, value)))
                                showLocation = false
                            }
                        },
                    )
                }
            },
            dismissButton = if (tv) null else {{
                LocationDialogButton(R.string.product_done) { showLocation = false }
            }},
        )
    }
}

@Composable
private fun LocationDialogButton(@StringRes label: Int, onClick: () -> Unit) {
    ProductTextButton(onClick = onClick, modifier = Modifier.productFocusRing()) {
        Text(stringResource(label))
    }
}

@Composable
private fun InstalledPermissions(packageName: String, permissions: List<InstalledPermission>, tvReadingScroll: ScrollState?) {
    val colors = MaterialTheme.colorScheme
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val granted = permissions.filter { it.granted == true }
    val count = remember(locale, granted.size) { NumberFormat.getIntegerInstance(locale).format(granted.size) }
    val permissionCount: @Composable () -> Unit = {
        Text(count, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    val tv = LocalConfiguration.current.isTvMode()
    if (granted.isEmpty() && !tv) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.flow_review_installed_permissions),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            Box(Modifier.weight(2f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    stringResource(if (permissions.isEmpty()) R.string.flow_review_no_permissions
                        else R.string.flow_review_no_granted_permissions),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End,
                )
            }
            permissionCount()
        }
        return
    }

    var expanded by rememberSaveable(packageName) { mutableStateOf(false) }
    var revealOnOpen by remember(packageName) { mutableStateOf(false) }
    val firstPermissions = remember(packageName) { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val expansion = Modifier.animateContentSize(tween(160)) { _, _ ->
        if (revealOnOpen) {
            revealOnOpen = false
            scope.launch { firstPermissions.bringIntoView() }
        }
    }
    Column(expansion) {
        DisclosureButton(
            R.string.flow_review_installed_permissions,
            expanded,
            onToggle = {
                expanded = !expanded
                revealOnOpen = expanded
            },
            modifier = Modifier.semantics { heading() }.then(
                if (expanded && tvReadingScroll != null) Modifier.tvReadingScrollKeys(tvReadingScroll, keepDownFocusAtEnd = true) else Modifier,
            ),
            labelStyle = MaterialTheme.typography.titleSmall,
            chevronAtStart = true,
            showPressHighlight = false,
            trailing = permissionCount,
        )
        if (!expanded) return@Column
        if (granted.isEmpty()) {
            Text(stringResource(R.string.flow_review_no_granted_permissions),
                Modifier.fillMaxWidth().bringIntoViewRequester(firstPermissions).padding(vertical = 10.dp),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Column(Modifier.bringIntoViewRequester(firstPermissions)) {
            for ((index, permission) in granted.take(2).withIndex()) {
                if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                InstalledPermissionRow(packageName, permission, locale)
            }
        }
        for (permission in granted.drop(2)) {
            HorizontalDivider(color = colors.outlineVariant)
            InstalledPermissionRow(packageName, permission, locale)
        }
    }
}

@Composable
private fun InstalledPermissionRow(packageName: String, permission: InstalledPermission, locale: Locale) {
    val grantedLabel = stringResource(R.string.flow_review_permission_granted)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResultIcon(
            ProductOutcome.Installed,
            modifier = Modifier.semantics { contentDescription = grantedLabel },
            size = compactResultIconSize,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PermissionHeading(packageName, permission, locale)
            Text(
                permission.name,
                color = MaterialTheme.colorScheme.packageMetadataColor,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.MiddleEllipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 12.sp),
            )
        }
    }
}

@Composable
private fun PermissionHeading(packageName: String, permission: InstalledPermission, locale: Locale) {
    val style = MaterialTheme.typography.bodyMedium
    val resource = permissionHeadingResource(packageName, permission.name)
    if (resource != null) {
        Text(stringResource(resource), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }

    val name = permission.name.substringAfterLast('.').replace('_', ' ').trim()
    val identifierLabel = if (name.any(Char::isLowerCase)) name else name.lowercase(locale)
    val compactLabel = identifierLabel.asPermissionHeading(locale).ifBlank { stringResource(R.string.flow_permission_fallback) }
    val reportedLabel = permission.label?.trim()?.asPermissionHeading(locale)?.takeIf(String::isNotEmpty)
    if (reportedLabel == null || reportedLabel == compactLabel) {
        Text(compactLabel, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val measurer = rememberTextMeasurer()
        val heading = remember(reportedLabel, compactLabel, style, width, measurer) {
            val reportedWidth = measurer.measure(reportedLabel, style, maxLines = 1, softWrap = false).size.width
            if (reportedWidth > width &&
                measurer.measure(compactLabel, style, maxLines = 1, softWrap = false).size.width < reportedWidth
            ) compactLabel else reportedLabel
        }
        Text(heading, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun String.asPermissionHeading(locale: Locale): String =
    replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

@StringRes
private fun permissionHeadingResource(packageName: String, permissionName: String): Int? = when (permissionName) {
    Manifest.permission.ACCESS_COARSE_LOCATION -> R.string.flow_permission_approximate_location
    Manifest.permission.ACCESS_FINE_LOCATION -> R.string.flow_permission_precise_location
    Manifest.permission.ACCESS_BACKGROUND_LOCATION -> R.string.flow_permission_background_location
    Manifest.permission.ACCESS_NETWORK_STATE -> R.string.flow_permission_network_status
    Manifest.permission.ACCESS_WIFI_STATE -> R.string.flow_permission_wifi_status
    Manifest.permission.INTERNET -> R.string.flow_permission_internet_access
    Manifest.permission.FOREGROUND_SERVICE -> R.string.flow_permission_foreground_service
    Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC -> R.string.flow_permission_foreground_data_sync
    Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK -> R.string.flow_permission_foreground_media
    Manifest.permission.FOREGROUND_SERVICE_LOCATION -> R.string.flow_permission_foreground_location
    Manifest.permission.FOREGROUND_SERVICE_CAMERA -> R.string.flow_permission_foreground_camera
    Manifest.permission.FOREGROUND_SERVICE_MICROPHONE -> R.string.flow_permission_foreground_microphone
    Manifest.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE -> R.string.flow_permission_connected_device_service
    Manifest.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION -> R.string.flow_permission_screen_capture_service
    Manifest.permission.BLUETOOTH_SCAN -> R.string.flow_permission_bluetooth_scan
    Manifest.permission.BLUETOOTH_CONNECT -> R.string.flow_permission_bluetooth_connect
    Manifest.permission.BLUETOOTH_ADVERTISE -> R.string.flow_permission_bluetooth_advertise
    Manifest.permission.NEARBY_WIFI_DEVICES -> R.string.flow_permission_nearby_wifi
    Manifest.permission.READ_PHONE_STATE -> R.string.flow_permission_phone_state
    Manifest.permission.READ_PHONE_NUMBERS -> R.string.flow_permission_phone_numbers
    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED -> R.string.flow_permission_selected_media
    Manifest.permission.SCHEDULE_EXACT_ALARM, Manifest.permission.USE_EXACT_ALARM -> R.string.flow_permission_exact_alarms
    Manifest.permission.REQUEST_INSTALL_PACKAGES -> R.string.flow_permission_request_install
    Manifest.permission.REQUEST_DELETE_PACKAGES -> R.string.flow_permission_request_removal
    "$packageName.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" -> R.string.flow_permission_private_receivers
    else -> null
}

@Composable
internal fun androidRequirement(api: Int): String {
    val version = androidReleaseNames.getOrNull(api - 1) ?: return stringResource(R.string.flow_android_api, api)
    return stringResource(R.string.flow_review_android_version, version)
}

// Android platform release names by API level. Unknown future levels keep their numeric API label.
private val androidReleaseNames = listOf(
    "1.0", "1.1", "1.5", "1.6", "2.0", "2.0.1", "2.1", "2.2", "2.3", "2.3.3", "3.0",
    "3.1", "3.2", "4.0", "4.0.3", "4.1", "4.2", "4.3", "4.4", "4.4W", "5.0", "5.1",
    "6.0", "7.0", "7.1", "8.0", "8.1", "9", "10", "11", "12", "12L", "13", "14", "15", "16", "17",
)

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
private fun SecondaryAction(@StringRes label: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ProductTextButton(onClick, modifier.fillMaxWidth().productFocusRing().heightIn(min = 48.dp)) { Text(stringResource(label)) }
}

// Keep short status pages balanced while allowing all content to scroll on a short display.
@Composable
private fun StatusColumn(spacing: Dp = 24.dp, inline: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (inline) {
        Column(
            Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalAlignment = Alignment.CenterHorizontally, content = content,
        )
        return
    }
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
internal fun ProductProgress(page: ProductPage.Progress, onAction: (ProductAction) -> Unit, inline: Boolean = false) {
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
    StatusColumn(spacing = if (inline) 8.dp else 24.dp, inline = inline) {
        if (inline) {
            Text(
                stringResource(phase), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
        } else {
            PackageMark(56.dp)
            StatusHeading(stringResource(phase), appLabel = page.appLabel)
        }
        when {
            unresolved -> {
                val feedback = when {
                    page.rechecking -> R.string.flow_checking_status
                    page.recheckComplete -> R.string.flow_still_pending
                    else -> R.string.flow_active_unknown
                }
                StatusDetail(feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            waiting -> if (!inline || page.canResume) {
                StatusDetail(if (page.canResume) R.string.flow_resume_prompt_detail else R.string.flow_waiting_detail)
            }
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
private fun androidVersionName(api: Int): String = androidReleaseNames.getOrNull(api - 1)?.let {
    stringResource(R.string.product_android_version_name, it)
} ?: stringResource(R.string.product_android_api_name, api)

@Composable
private fun abiDisplayName(abi: String): String = when (abi) {
    "arm64-v8a" -> stringResource(R.string.product_abi_arm64)
    "armeabi-v7a" -> stringResource(R.string.product_abi_arm32)
    "armeabi" -> stringResource(R.string.product_abi_arm_legacy)
    "x86" -> stringResource(R.string.product_abi_x86)
    "x86_64" -> stringResource(R.string.product_abi_x86_64)
    else -> abi
}

@Composable
internal fun CompatibilityMessage(result: ProductResult, inline: Boolean = false) {
    val message = if (result.problem == ProductProblem.Incompatible) {
        val required = result.abiIssue?.requiredAbis.orEmpty()
        val supported = result.abiIssue?.deviceAbis ?: Build.SUPPORTED_ABIS.toList()
        val requiredText = required.map { abiDisplayName(it) }.joinToString(", ")
        val supportedText = supported.map { abiDisplayName(it) }.joinToString(", ")
        when {
            required.any { it in supported } -> stringResource(R.string.product_abi_native_rejected, requiredText, supportedText)
            required.isNotEmpty() && supported.isNotEmpty() -> stringResource(
                R.string.product_abi_required, requiredText, supportedText)
            required.isNotEmpty() -> stringResource(R.string.product_abi_required_unknown_device, requiredText)
            supported.isNotEmpty() -> stringResource(R.string.product_abi_device_support, supportedText)
            else -> stringResource(R.string.product_problem_abi)
        }
    } else when (val issue = result.sdkIssue) {
        is SdkCompatibilityIssue.MinimumVersion -> stringResource(R.string.product_android_version_required,
            androidVersionName(issue.requiredSdk), androidVersionName(issue.deviceSdk))
        is SdkCompatibilityIssue.OutdatedTarget -> stringResource(R.string.product_android_target_outdated,
            androidVersionName(issue.targetSdk), androidVersionName(issue.deviceSdk), androidVersionName(issue.minimumTargetSdk))
        null -> stringResource(R.string.product_android_version_incompatible, androidVersionName(Build.VERSION.SDK_INT))
    }
    if (inline) {
        Text(message, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    } else StatusHeading(message)
}

@Composable
internal fun ProductResultContent(result: ProductResult, onAction: (ProductAction) -> Unit, inline: Boolean = false) {
    val outcome = result.outcome
    val problem = result.problem ?: ProductProblem.Unknown
    val tv = LocalConfiguration.current.isTvMode()
    if (tv && outcome == ProductOutcome.Failed && problem in setOf(ProductProblem.AndroidVersion, ProductProblem.Incompatible)) {
        StatusColumn(inline = inline) { CompatibilityMessage(result) }
        return
    }
    val chooseAnotherFile = if (tv) ProductAction.BrowseDirectory else ProductAction.ChooseFile
    StatusColumn(spacing = if (inline) 12.dp else if (outcome == ProductOutcome.Failed) 16.dp else 24.dp, inline = inline) {
        if (outcome == ProductOutcome.Failed) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!inline) ResultIcon(outcome, size = 40.dp)
                ProductHeading(stringResource(problem.title()), announce = true)
                ProductSupportingText(stringResource(problem.detail()))
            }
        } else {
            if (inline) {
                Text(
                    stringResource(outcome.label()), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                ResultIcon(outcome)
                StatusHeading(stringResource(outcome.label()))
            }
            when (outcome) {
                ProductOutcome.Partial -> StatusDetail(R.string.product_problem_assets_detail)
                ProductOutcome.Unknown -> StatusDetail(R.string.flow_terminal_unknown)
                else -> Unit
            }
        }
        if (!inline && (result.appLabel != null || result.fileName != null)) ReceiptIdentity(result)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (outcome) {
                ProductOutcome.Installed -> if (result.canOpenApp) {
                    ProductButton(R.string.product_open_app) { onAction(ProductAction.OpenInstalledApp) }
                    SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                } else ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                ProductOutcome.Partial -> {
                    ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                    SecondaryAction(R.string.product_choose_again) { onAction(chooseAnotherFile) }
                }
                ProductOutcome.Canceled -> {
                    ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                    if (result.canRetry) SecondaryAction(R.string.flow_review_again) { onAction(ProductAction.Retry()) }
                }
                ProductOutcome.Unknown, ProductOutcome.Uninstalled ->
                    ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                ProductOutcome.Failed -> {
                    val chooseLabel = when (problem) {
                        ProductProblem.Unreadable -> R.string.flow_find_file
                        ProductProblem.SharedFileUnavailable -> R.string.product_choose_file
                        else -> R.string.product_choose_again
                    }
                    val chooseAction = if (chooseLabel == R.string.product_choose_again) chooseAnotherFile else ProductAction.ChooseFile
                    when (problem) {
                        ProductProblem.LegacyBlocked -> {
                            ProductButton(R.string.flow_security_settings) { onAction(ProductAction.OpenSecuritySettings) }
                            if (result.canRetry) SecondaryAction(R.string.flow_review_again) { onAction(ProductAction.Retry()) }
                            SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                        }
                        ProductProblem.PlatformBlocked -> {
                            ProductButton(R.string.product_done) { onAction(ProductAction.Done) }
                            SecondaryAction(chooseLabel) { onAction(chooseAction) }
                        }
                        else -> {
                            if (result.canRetry) {
                                ProductButton(R.string.product_retry) { onAction(ProductAction.Retry()) }
                                SecondaryAction(chooseLabel) { onAction(chooseAction) }
                            } else ProductButton(chooseLabel) { onAction(chooseAction) }
                            SecondaryAction(R.string.product_done) { onAction(ProductAction.Done) }
                        }
                    }
                }
            }
        }
        if (!result.diagnostic.isNullOrBlank() && outcome != ProductOutcome.Canceled) {
            Disclosure(if (inline) R.string.flow_diagnostic_code else R.string.flow_technical_details) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.flow_diagnostic_code), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SelectionContainer {
                        Text(result.diagnostic,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
                    }
                }
                ProductTextButton(onClick = { onAction(ProductAction.CopyDiagnostic) }, modifier = Modifier.productFocusRing()) { Text(stringResource(R.string.product_copy_diagnostic)) }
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
internal fun ResultIcon(outcome: ProductOutcome, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val colors = MaterialTheme.colorScheme
    val (icon, ink, paper) = when (outcome) {
        ProductOutcome.Installed -> Triple(Icons.Outlined.Check, colors.onTertiaryContainer, colors.tertiaryContainer)
        ProductOutcome.Uninstalled -> Triple(Icons.Outlined.Delete, colors.onSurfaceVariant, colors.surfaceContainer)
        ProductOutcome.Partial -> Triple(Icons.Outlined.Warning, colors.onSecondaryContainer, colors.secondaryContainer)
        ProductOutcome.Failed -> Triple(Icons.Outlined.Warning, colors.onErrorContainer, colors.errorContainer)
        ProductOutcome.Canceled -> Triple(Icons.Outlined.Close, colors.onSurfaceVariant, colors.surfaceContainer)
        ProductOutcome.Unknown -> Triple(Icons.Outlined.Info, colors.onSurfaceVariant, colors.surfaceContainer)
    }
    Surface(modifier = modifier, color = paper, contentColor = ink, shape = CircleShape) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(size * 0.5f))
        }
    }
}

internal fun ProductOutcome.label(): Int = when (this) {
    ProductOutcome.Installed -> R.string.product_app_installed
    ProductOutcome.Uninstalled -> R.string.product_app_uninstalled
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
    ProductProblem.Downgrade -> R.string.product_problem_downgrade
    ProductProblem.InstallTimeout -> R.string.product_problem_install_timeout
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
    ProductProblem.PlaySelfUpdate -> R.string.product_problem_play_self_update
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
    ProductProblem.Downgrade -> R.string.product_problem_downgrade_detail
    ProductProblem.InstallTimeout -> R.string.product_problem_install_timeout_detail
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
    ProductProblem.PlaySelfUpdate -> R.string.product_problem_play_self_update_detail
    ProductProblem.Permission -> R.string.flow_permission_explanation
    ProductProblem.LegacyBlocked -> R.string.flow_legacy_blocked_detail
    ProductProblem.PlatformBlocked -> R.string.product_problem_blocked_detail
    ProductProblem.AssetBlocked -> R.string.product_problem_assets_detail
    ProductProblem.Unknown -> R.string.product_problem_unknown_detail
}

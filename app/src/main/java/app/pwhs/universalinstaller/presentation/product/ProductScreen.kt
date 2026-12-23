package app.pwhs.universalinstaller.presentation.product

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pwhs.core.presentation.adaptive.FoldablePosture
import app.pwhs.core.presentation.adaptive.LocalAdaptiveLayoutInfo
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.transfer.TransferPhase


private val activeTransferPhases = setOf(TransferPhase.Connecting, TransferPhase.Pending, TransferPhase.Moving)

/** A sleeping display stops the activity, which ends a transfer by design. Hold it awake only while one is under way. */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun ProductScreen(
    page: ProductPage,
    onAction: (ProductAction) -> Unit,
    modifier: Modifier = Modifier,
    finishingUninstall: Boolean = false,
    onCheckForUpdates: (() -> Unit)? = null,
) {
    KeepScreenOn(page is ProductPage.Transfer && page.wifi.phase in activeTransferPhases)
    val posture = LocalAdaptiveLayoutInfo.current.posture
    val density = LocalDensity.current
    val back = { onAction(ProductAction.Back) }
    val screen = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    val inputLock = if (page is ProductPage.Files && page.showsLoadingIndicator && !page.initialScanInProgress) {
        Modifier.blockAppsLoadingInput()
    } else Modifier
    if (androidx.compose.ui.platform.LocalConfiguration.current.isTvMode()) {
        ProductTvScreen(page, onAction, screen.then(inputLock), onCheckForUpdates) { tvAction ->
            ProductPageContent(page, back, tvAction, Modifier, true, onCheckForUpdates)
        }
        if (finishingUninstall) UninstallProgressDialog()
        return
    }
    BoxWithConstraints(screen.then(inputLock)) {
        var alignment = Alignment.TopStart
        val frame = when (posture) {
            is FoldablePosture.Book -> {
                val left = with(density) { posture.hingeBounds.left.toDp() }.coerceIn(0.dp, maxWidth)
                val right = (maxWidth - with(density) { posture.hingeBounds.right.toDp() }).coerceIn(0.dp, maxWidth)
                val useLeft = left >= right
                alignment = if (useLeft) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight
                Modifier.widthIn(max = if (useLeft) left else right)
            }
            is FoldablePosture.Tabletop -> Modifier.heightIn(
                max = with(density) { posture.hingeBounds.top.toDp() }.coerceIn(0.dp, maxHeight),
            )
            FoldablePosture.Normal -> Modifier
        }
        val wideNavigation = maxWidth >= 840.dp && density.fontScale < 1.5f && posture == FoldablePosture.Normal
        Box(Modifier.fillMaxSize(), contentAlignment = alignment) {
            ProductPageContent(page, back, onAction, frame, wideNavigation, onCheckForUpdates)
        }
    }
    if (finishingUninstall) UninstallProgressDialog()
}

@Composable
private fun Modifier.blockAppsLoadingInput(): Modifier {
    val loadingLabel = stringResource(R.string.device_access_loading)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }.onPreviewKeyEvent { true }.clearAndSetSemantics {
        contentDescription = loadingLabel
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        liveRegion = LiveRegionMode.Polite
    }
}

@Composable
private fun UninstallProgressDialog() {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                Modifier.padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductAnimatedSpinner()
                Text(
                    stringResource(R.string.product_finishing_uninstall),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun ProductPageContent(
    page: ProductPage,
    back: () -> Unit,
    onAction: (ProductAction) -> Unit,
    modifier: Modifier,
    wideNavigation: Boolean,
    onCheckForUpdates: (() -> Unit)?,
) {
    val tab = when (page) {
        is ProductPage.Home -> ProductTab.Home
        is ProductPage.Files -> page.tab
        is ProductPage.Transfer -> ProductTab.Transfer
        is ProductPage.History -> ProductTab.History
        else -> null
    }
    var searching by remember(tab, page is ProductPage.Picker) { mutableStateOf(false) }
    var showRating by rememberSaveable(page::class) { mutableStateOf(false) }
    // Only one Library tab can own the shared, saveable search session at a time.
    var librarySearchTab by rememberSaveable { mutableStateOf<ProductTab?>(null) }
    val librarySearch = rememberTextFieldState()
    LaunchedEffect(tab) {
        if (tab != null && librarySearchTab != tab && librarySearch.text.isBlank()) {
            librarySearchTab = null
        }
    }
    val typing = searching && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val tabBar: @Composable () -> Unit = {
        if (tab != null && !typing) ProductTabBar(tab, wideNavigation) { onAction(ProductAction.SelectTab(it)) }
    }
    val navigation: @Composable () -> Unit = { if (wideNavigation) tabBar() }
    val bottomBar: @Composable () -> Unit = { if (!wideNavigation) tabBar() }
    // Keep the unfiltered position through a details visit. A different main page starts fresh.
    val libraryList = if (page is ProductPage.Files || page is ProductPage.Review ||
        page is ProductPage.Progress || page is ProductPage.Result
    ) remember { androidx.compose.foundation.lazy.LazyListState() } else null
    val pageState = rememberSaveableStateHolder()
    var previousPickerKey by rememberSaveable { mutableStateOf<String?>(null) }
    when (page) {
        is ProductPage.Home -> ProductHome(
            onAction = onAction, onRate = { showRating = true }, modifier = modifier, recent = page.recent,
            feedback = page.feedback, storage = page.storage, navigation = navigation, bottomBar = bottomBar,
            instructionsDismissed = page.instructionsDismissed,
        )
        is ProductPage.Files -> pageState.SaveableStateProvider("library/${page.tab.name}") {
            ProductFiles(
                page, onAction, modifier, navigation, bottomBar,
                onSearchFocus = { searching = it },
                search = librarySearch,
                searchOpen = librarySearchTab == page.tab,
                listState = if (librarySearchTab == page.tab) remember { androidx.compose.foundation.lazy.LazyListState() }
                    else checkNotNull(libraryList),
                onSearchOpenChange = { open -> librarySearchTab = page.tab.takeIf { open } },
            )
        }
        is ProductPage.Picker -> {
            LaunchedEffect(page.sessionKey) {
                previousPickerKey?.takeIf { it != page.sessionKey }?.let { pageState.removeState("folder/$it") }
                previousPickerKey = page.sessionKey
            }
            pageState.SaveableStateProvider("folder/${page.sessionKey}") {
                ProductPackagePicker(
                    folder = page.folder,
                    breadcrumbs = page.breadcrumbs.ifEmpty { listOfNotNull(page.folder.label) },
                    modifier = modifier,
                    onCloseDirectory = { onAction(ProductAction.CloseDirectory) },
                    onBrowseDevice = { onAction(ProductAction.ChooseFile) },
                    onChooseFolder = { onAction(ProductAction.ChangeFolder) },
                    onFolderFile = { onAction(ProductAction.ChooseFolderFile(it)) },
                    onEnterDirectory = { onAction(ProductAction.EnterDirectory(it)) },
                    onOpenBreadcrumb = { onAction(ProductAction.OpenDirectoryBreadcrumb(it)) },
                    onRequestDeviceAccess = { onAction(ProductAction.RequestDeviceAccess) },
                    sharedStorage = page.sharedStorage,
                    locatedFileId = page.locatedFileId,
                    onRefreshFolder = { onAction(ProductAction.RefreshFolder) },
                )
            }
        }
        is ProductPage.Review, is ProductPage.Progress, is ProductPage.Result -> {
            val progress = page as? ProductPage.Progress
            val result = page as? ProductPage.Result
            val review = (page as? ProductPage.Review)
                ?: (progress?.review ?: result?.review)?.let { ProductPage.Review(it) }
            val reviewing = page is ProductPage.Review
            val headerReview = review?.packageReview?.takeUnless { it.systemApp }
            val showBack = progress == null || (review != null && progress.phase != ProductPhase.StatusUnavailable)
            ProductFrame(
                R.string.product_review, modifier, back.takeIf { showBack }, backEnabled = progress == null,
                actions = {
                    if (headerReview != null) {
                        if (!headerReview.packageName.isNullOrBlank()) {
                            ProductHeaderIconButton(
                                onClick = { onAction(ProductAction.ViewOnPlayStore) },
                                enabled = reviewing,
                            ) {
                                Icon(
                                    painterResource(R.drawable.product_play_store),
                                    contentDescription = stringResource(R.string.product_view_play_store),
                                    tint = Color.Unspecified,
                                )
                            }
                        }
                        val label = when {
                            headerReview.canSharePlayStoreLink -> R.string.product_share_play_store_link
                            headerReview.canShare -> R.string.product_share_original
                            else -> null
                        }
                        if (label != null) {
                            PackageShareButton(
                                stringResource(label),
                                enabled = reviewing || (headerReview.canShare && !headerReview.canSharePlayStoreLink &&
                                    result?.result?.reviewFailure == true),
                            ) {
                                onAction(ProductAction.ShareReviewedFile)
                            }
                        }
                    }
                },
            ) {
                when {
                    review != null -> ProductReviewContent(review, onAction, progress, result?.result)
                    progress != null -> ProductProgress(progress, onAction)
                    result != null -> ProductResultContent(result.result, onAction)
                }
            }
        }
        is ProductPage.Transfer -> {
            var transferHelp by rememberSaveable { mutableStateOf(false) }
            ProductFrame(
                R.string.product_send_to_tv, modifier, navigation = navigation, bottomBar = bottomBar,
                headingTab = ProductTab.Transfer, avoidKeyboard = true,
                actions = {
                    ProductHeaderIconButton(onClick = { transferHelp = true }) {
                        Icon(painterResource(R.drawable.product_transfer_help), stringResource(R.string.product_transfer_how))
                    }
                },
            ) { ProductSendToTv(page, onAction) }
            if (transferHelp) ProductTransferHelpDialog { transferHelp = false }
        }
        is ProductPage.History -> ProductFrame(
            R.string.family_tab_history, modifier, navigation = navigation, bottomBar = bottomBar,
            headingTab = ProductTab.History,
            actions = { HistoryMenu(page.entries.isNotEmpty(), onAction) },
        ) {
            ProductHistory(page.entries, onAction)
        }
        is ProductPage.Settings -> ProductFrame(R.string.product_settings, modifier, back) {
            pageState.SaveableStateProvider("settings") {
                ProductSettings(page, onAction, onRate = { showRating = true }, onCheckForUpdates = onCheckForUpdates)
            }
        }
        ProductPage.Help -> ProductFrame(R.string.product_help, modifier, back) { ProductHelp() }
        ProductPage.Licenses -> ProductLicenses(modifier, back)
        is ProductPage.Terms -> ProductLegalPage(
            page.uri, R.string.product_terms, R.string.product_terms_load_failed, modifier,
            onBack = { onAction(ProductAction.LeaveTermsForWebsite) },
            backDescription = R.string.product_terms_back,
        ) { onAction(ProductAction.OpenLegalLink(it)) }
        is ProductPage.Privacy -> ProductLegalPage(
            page.uri, R.string.product_privacy, R.string.product_privacy_load_failed, modifier, onBack = back,
        ) { onAction(ProductAction.OpenLegalLink(it)) }
    }
    if (showRating) {
        ProductRatingDialog(
            onDismiss = { showRating = false },
            onRateOnPlayStore = {
                showRating = false
                onAction(ProductAction.RateApp)
            },
        )
    }
}

internal val productHeaderActionIconSize = 21.dp

@Composable
internal fun ProductFrame(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    avoidKeyboard: Boolean = false,
    navigation: @Composable () -> Unit = {},
    headingTab: ProductTab? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    backEnabled: Boolean = true,
    @StringRes backDescription: Int = R.string.product_back,
    showHeaderDivider: Boolean = true,
    headerContent: (@Composable RowScope.() -> Unit)? = null,
    backModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val systemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = systemInsets,
        bottomBar = bottomBar,
        topBar = {
            Column(
                Modifier.fillMaxWidth().background(colors.background)
                    .windowInsetsPadding(systemInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth(), contentAlignment = Alignment.Center,
                ) {
                    val compact = maxWidth < 840.dp
                    val toolbarWidth = if (compact) 600.dp else 1080.dp
                    val titleText = stringResource(title)
                    Row(
                        Modifier.widthIn(max = toolbarWidth).fillMaxWidth()
                            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (headerContent != null) {
                            headerContent()
                        } else {
                            if (onBack != null) {
                                ProductHeaderIconButton(onClick = onBack, modifier = backModifier, enabled = backEnabled) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(backDescription))
                                }
                            }
                            Row(Modifier.weight(1f).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                headingTab?.let { ProductTabIcon(it, tint = colors.onPrimaryContainer, inHeading = true) }
                                Text(titleText, style = MaterialTheme.typography.titleLarge)
                            }
                            navigation()
                            actions()
                        }
                    }
                }
                if (showHeaderDivider) HorizontalDivider(color = colors.outlineVariant)
            }
        },
    ) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                .then(if (avoidKeyboard) Modifier.imePadding() else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) { content() }
    }
}

@Composable
private fun PackageShareButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    ProductHeaderIconButton(onClick, enabled = enabled) {
        Icon(Icons.Outlined.Share, label)
    }
}

@Composable
internal fun ProductColumn(
    scrollState: ScrollState = rememberScrollState(),
    maxWidth: Dp = productColumnMaxWidth,
    horizontalPadding: Dp = productColumnHorizontalPadding,
    showScrollbar: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth()
            .then(if (showScrollbar) Modifier.productScrollbar(scrollState) else Modifier)
            .verticalScroll(scrollState).padding(horizontal = horizontalPadding, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

internal val productColumnMaxWidth = 600.dp
internal val tvReadingColumnMaxWidth = 1080.dp
internal val productColumnHorizontalPadding = 20.dp

@Composable
internal fun ProductHeading(
    text: String, announce: Boolean = false, singleLine: Boolean = false,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
) {
    Text(
        text,
        style = if (singleLine) style.copy(lineHeight = TextUnit.Unspecified) else style,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
        autoSize = if (singleLine) TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize) else null,
        modifier = Modifier.semantics {
            heading()
            if (announce) liveRegion = LiveRegionMode.Polite
        },
    )
}

@Composable
internal fun ProductSupportingText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal val productButtonMinHeight = 52.dp

@Composable
internal fun ProductButton(
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    forward: Boolean = false,
    keepEnabledColors: Boolean = false,
    @StringRes progressLabel: Int? = null,
    onClick: () -> Unit,
) {
    val canClick = enabled && progressLabel == null
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (canClick && pressed) 6.dp else 12.dp,
        animationSpec = tween(if (pressed) 90 else 140),
        label = "Button corner",
    )
    val shape = RoundedCornerShape(corner)
    val buttonColors = if (destructive) ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError,
    ) else ButtonDefaults.buttonColors()
    val colors = when {
        progressLabel != null -> buttonColors.withInstallingColors()
        keepEnabledColors -> buttonColors.copy(
            disabledContainerColor = buttonColors.containerColor,
            disabledContentColor = buttonColors.contentColor,
        )
        else -> buttonColors
    }
    val focusColor = if (destructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
    val focusModifier = if (LocalConfiguration.current.isTvMode()) {
        Modifier.tvFilledButtonFocusRing(shape, buttonColors.containerColor)
    } else Modifier.productFocusRing(shape, focusColor)
    CompositionLocalProvider(LocalRippleConfiguration provides ProductFeedbackRipple) {
        Button(
            onClick, modifier = modifier.fillMaxWidth().heightIn(min = productButtonMinHeight)
                .then(focusModifier)
                .then(if (progressLabel != null && LocalConfiguration.current.isTvMode()) Modifier.focusable() else Modifier)
                .productPressFeedback(interactions, MaterialTheme.shapes.medium, Color.Black),
            shape = shape, enabled = canClick, colors = colors, interactionSource = interactions,
        ) {
            if (progressLabel != null) {
                InstallingButtonContent(label, progressLabel)
            } else {
                Text(stringResource(label))
                if (forward) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun ProductConfirmDialog(
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes confirm: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    @StringRes dismiss: Int = R.string.product_cancel,
    destructive: Boolean = false,
    titleIcon: Painter? = null,
    wideOnTv: Boolean = false,
) {
    val wideTv = wideOnTv && LocalConfiguration.current.isTvMode()
    val dialogWidth = if (wideTv) 720.dp else 448.dp
    val verticalMargin = if (wideTv) 24.dp else 8.dp
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = verticalMargin),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                Modifier.widthIn(max = dialogWidth).fillMaxWidth().heightIn(max = maxHeight),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (titleIcon == null) {
                        ProductHeading(stringResource(title))
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(titleIcon, contentDescription = null, modifier = Modifier.size(22.dp))
                            ProductHeading(stringResource(title), singleLine = true,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp))
                        }
                    }
                    Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
                    ProductButton(confirm, destructive = destructive, onClick = onConfirm)
                    ProductTextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).productFocusRing(),
                    ) { Text(stringResource(dismiss)) }
                }
            }
        }
    }
}

@Composable
internal fun ProductMark(size: Dp) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val image = painterResource(R.drawable.product_mark)
    if (dark) {
        Surface(shape = MaterialTheme.shapes.small, color = colorResource(R.color.product_launcher_background)) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Image(image, null, Modifier.size(size * 0.8f))
            }
        }
    } else {
        Image(image, null, Modifier.size(size))
    }
}

@Composable
internal fun PackageMark(size: Dp, @DrawableRes icon: Int = R.drawable.product_package, showBackground: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val background = if (showBackground) colors.primaryContainer else Color.Transparent
    Surface(shape = MaterialTheme.shapes.small, color = background, contentColor = if (showBackground) colors.onPrimaryContainer else colors.primary) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, modifier = Modifier.size(size * 0.60f))
        }
    }
}

@Composable
internal fun fileSize(bytes: Long?): String = bytes?.let { Formatter.formatFileSize(LocalContext.current, it) }
    ?: stringResource(R.string.product_unknown_value)

private val tvFocusContentSpacing = 10.dp

@Composable
internal fun tvFocusContentInset(existing: Dp = 0.dp): Dp =
    if (LocalConfiguration.current.isTvMode()) existing.coerceAtLeast(tvFocusContentSpacing) else existing

@Composable
internal fun PaddingValues.withTvFocusContentInsets(): PaddingValues {
    if (!LocalConfiguration.current.isTvMode()) return this
    val direction = LocalLayoutDirection.current
    return PaddingValues.Absolute(
        left = calculateLeftPadding(direction).coerceAtLeast(tvFocusContentSpacing),
        top = calculateTopPadding(),
        right = calculateRightPadding(direction).coerceAtLeast(tvFocusContentSpacing),
        bottom = calculateBottomPadding(),
    )
}

@Composable
internal fun Modifier.productFocusRing(
    shape: Shape = MaterialTheme.shapes.small,
    color: Color = MaterialTheme.colorScheme.primary,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, color, shape) else Modifier)
}

@Composable
internal fun Modifier.tvFilledButtonFocusRing(shape: Shape, color: Color): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }.drawWithContent {
        drawContent()
        if (focused) {
            val stroke = 2.dp.toPx()
            val outset = 2.dp.toPx() + stroke / 2f
            val outline = shape.createOutline(Size(size.width + outset * 2, size.height + outset * 2), layoutDirection, this)
            translate(-outset, -outset) {
                drawOutline(outline, color, style = Stroke(stroke))
            }
        }
    }
}

@Composable
private fun ProductTabBar(selected: ProductTab, wide: Boolean, onSelect: (ProductTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tabIndication = if (wide) LocalIndication.current else null
    Column(if (wide) Modifier.width(300.dp) else Modifier.fillMaxWidth().background(colors.background)) {
        if (!wide) HorizontalDivider(color = colors.outlineVariant)
        val systemPadding = if (wide) Modifier else Modifier.windowInsetsPadding(
            WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        )
        Row(Modifier.fillMaxWidth().then(systemPadding).selectableGroup()
            .padding(horizontal = 8.dp, vertical = if (wide) 0.dp else 4.dp)) {
            listOf(ProductTab.Home, ProductTab.Files, ProductTab.Transfer, ProductTab.History).forEach { tab ->
                val isLibrary = tab == ProductTab.Files
                val active = if (isLibrary) selected == ProductTab.Files || selected == ProductTab.Apks else tab == selected
                val label = stringResource(if (isLibrary) R.string.product_library else tab.title)
                val interactions = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).productFocusRing().selectable(
                        selected = active,
                        interactionSource = interactions,
                        indication = tabIndication,
                        role = Role.Tab,
                        onClick = {
                            // Opening Library directly starts on APKs; reselecting it keeps the current inner tab.
                            if (!active) onSelect(if (isLibrary) ProductTab.Apks else tab)
                        },
                    )
                        .heightIn(min = 48.dp).padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (!wide) {
                        val pressed by interactions.collectIsPressedAsState()
                        val base = if (active) colors.primaryContainer else Color.Transparent
                        val pillColor by animateColorAsState(
                            targetValue = if (pressed) colors.primary.copy(alpha = ProductPressedAlpha).compositeOver(base) else base,
                            animationSpec = tween(if (pressed) 60 else 140),
                            label = "Navigation press",
                        )
                        Surface(
                            shape = CircleShape,
                            color = pillColor,
                            contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        ) {
                            Box(Modifier.size(width = 48.dp, height = 26.dp), contentAlignment = Alignment.Center) {
                                ProductTabIcon(tab)
                            }
                        }
                    }
                    val labelStyle = if (active) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium
                    Text(label, style = labelStyle,
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant)
                    if (wide && active) Spacer(Modifier.padding(top = 3.dp).size(20.dp, 2.dp).background(colors.primary, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ProductTabIcon(tab: ProductTab, tint: Color = LocalContentColor.current, inHeading: Boolean = false) {
    // The vectors leave different padding around their outlines inside the shared 20 dp slot.
    val headingScale = when (tab) {
        ProductTab.Home -> 1.14f
        ProductTab.Apks -> 0.90f
        ProductTab.Files, ProductTab.History, ProductTab.Transfer -> 1f
    }
    val size = Modifier.size(20.dp).scale(if (inHeading) headingScale else 1f)
    when (tab) {
        ProductTab.Home -> Icon(Icons.Outlined.Home, null, size, tint = tint)
        ProductTab.Apks -> Icon(painterResource(packageFileGlyph("APK")), null, size, tint = tint)
        ProductTab.Files -> Icon(painterResource(R.drawable.library_books), null, size, tint = tint)
        ProductTab.Transfer -> Icon(painterResource(R.drawable.product_send_tv), null, size, tint = tint)
        ProductTab.History -> Icon(painterResource(R.drawable.library_history), null, size, tint = tint)
    }
}

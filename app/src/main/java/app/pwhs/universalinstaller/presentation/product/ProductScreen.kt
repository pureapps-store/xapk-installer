package app.pwhs.universalinstaller.presentation.product

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pwhs.core.presentation.adaptive.FoldablePosture
import app.pwhs.core.presentation.adaptive.LocalAdaptiveLayoutInfo
import app.pwhs.universalinstaller.R

@Composable
fun ProductScreen(
    page: ProductPage,
    onAction: (ProductAction) -> Unit,
    modifier: Modifier = Modifier,
    onWelcome: ((ProductAction) -> Unit)? = null,
    showDeviceAccess: Boolean = false,
) {
    val posture = LocalAdaptiveLayoutInfo.current.posture
    val density = LocalDensity.current
    val back = { onAction(ProductAction.Back) }
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
            ProductPageContent(page, back, onAction, frame, wideNavigation, onWelcome, showDeviceAccess)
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
    onWelcome: ((ProductAction) -> Unit)?,
    showDeviceAccess: Boolean,
) {
    val tab = when (page) {
        is ProductPage.Home -> ProductTab.Home
        is ProductPage.Files -> ProductTab.Files
        is ProductPage.History -> ProductTab.History
        else -> null
    }
    var searching by remember(tab, page is ProductPage.Picker) { mutableStateOf(false) }
    val typing = searching && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val tabBar: @Composable () -> Unit = {
        if (tab != null && !typing) ProductTabBar(tab, wideNavigation) { onAction(ProductAction.SelectTab(it)) }
    }
    val navigation: @Composable () -> Unit = { if (wideNavigation) tabBar() }
    val bottomBar: @Composable () -> Unit = { if (!wideNavigation) tabBar() }
    val pageState = rememberSaveableStateHolder()
    var previousPickerKey by rememberSaveable { mutableStateOf<String?>(null) }
    when (page) {
        is ProductPage.Home -> if (onWelcome != null) {
            pageState.SaveableStateProvider("welcome") {
                ProductWelcome(onWelcome, { onAction(ProductAction.ShowHelp) }, modifier, showDeviceAccess)
            }
        } else {
            pageState.SaveableStateProvider("home") {
                ProductHome(onAction = onAction, modifier = modifier, recent = page.recent, feedback = page.feedback,
                    navigation = navigation, bottomBar = bottomBar)
            }
        }
        is ProductPage.Files -> ProductFrame(R.string.product_apps, modifier,
            navigation = navigation, bottomBar = bottomBar, editingText = typing,
            headingTab = ProductTab.Files,
            actions = {
                if (page.deviceAccess == DeviceAccess.Ready || page.deviceAccess == DeviceAccess.Loading) {
                    IconButton(
                        onClick = { onAction(ProductAction.RefreshDeviceFiles) },
                        enabled = page.deviceAccess == DeviceAccess.Ready,
                        modifier = Modifier.productFocusRing(CircleShape),
                    ) {
                        Icon(Icons.Outlined.Refresh, stringResource(R.string.device_access_refresh))
                    }
                }
            },
        ) {
            pageState.SaveableStateProvider("files") { ProductFiles(page, onAction, onSearchFocus = { searching = it }) }
        }
        is ProductPage.Picker -> ProductFrame(R.string.refined_browse_folder, modifier, back, editingText = typing,
            compactTitle = { FolderHeading(page.folder, { onAction(ProductAction.ChangeFolder) }, { onAction(ProductAction.RefreshFolder) }) },
        ) {
            LaunchedEffect(page.sessionKey) {
                previousPickerKey?.takeIf { it != page.sessionKey }?.let { pageState.removeState("folder/$it") }
                previousPickerKey = page.sessionKey
            }
            pageState.SaveableStateProvider("folder/${page.sessionKey}") {
                ProductPackagePicker(
                    folder = page.folder,
                    onBrowseDevice = { onAction(ProductAction.ChooseFile) },
                    onChooseFolder = { onAction(ProductAction.ChangeFolder) },
                    onFolderFile = { onAction(ProductAction.ChooseFolderFile(it)) },
                    onRefreshFolder = { onAction(ProductAction.RefreshFolder) },
                    onSearchFocus = { searching = it },
                )
            }
        }
        is ProductPage.Reading -> ProductFrame(R.string.product_review, modifier, { onAction(ProductAction.Cancel) }) {
            ProductReading(page.fileName, onAction)
        }
        is ProductPage.Review -> ProductFrame(R.string.product_review, modifier, back) {
            ProductReviewContent(page, onAction)
        }
        is ProductPage.Progress -> ProductFrame(R.string.product_installation, modifier) {
            ProductProgress(page, onAction)
        }
        is ProductPage.Result -> ProductFrame(
            if (page.result.reviewFailure) R.string.product_review else R.string.product_installation, modifier, back,
        ) {
            ProductResultContent(page.result, onAction)
        }
        is ProductPage.History -> ProductFrame(
            R.string.product_history, modifier, navigation = navigation, bottomBar = bottomBar,
            headingTab = ProductTab.History,
            actions = { HistoryMenu(page.entries.isNotEmpty(), onAction) },
        ) {
            ProductHistory(page.entries, onAction)
        }
        is ProductPage.Settings -> ProductFrame(R.string.product_settings, modifier, back) {
            pageState.SaveableStateProvider("settings") { ProductSettings(page, onAction) }
        }
        ProductPage.Help -> ProductFrame(R.string.product_help, modifier, back) { ProductHelp() }
        ProductPage.Licenses -> ProductLicenses(modifier, back)
    }
}

@Composable
internal fun ProductFrame(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    brand: Boolean = false,
    editingText: Boolean = false,
    navigation: @Composable () -> Unit = {},
    headingTab: ProductTab? = null,
    compactTitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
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
                if (!editingText) BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val compact = maxWidth < 840.dp
                    val toolbarWidth = if (compact) 600.dp else 1080.dp
                    val markOnly = brand && maxWidth / LocalDensity.current.fontScale < 240.dp
                    val titleText = stringResource(title)
                    Row(
                        Modifier.widthIn(max = toolbarWidth).fillMaxWidth()
                            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.productFocusRing(CircleShape)) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.product_back))
                            }
                        }
                        if (brand) Box(Modifier.padding(start = 8.dp)
                            .then(if (markOnly) Modifier.semantics { contentDescription = titleText } else Modifier)) {
                            ProductMark(31.dp)
                        }
                        Box(Modifier.weight(1f).padding(start = 8.dp, end = if (compactTitle == null) 8.dp else 0.dp),
                            contentAlignment = Alignment.CenterStart) {
                            if (compactTitle != null && compact) compactTitle()
                            else if (!markOnly) Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                headingTab?.let { ProductTabIcon(it, tint = colors.onPrimaryContainer) }
                                Text(titleText, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        navigation()
                        actions()
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
        },
    ) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                .then(if (editingText) Modifier.imePadding() else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) { content() }
    }
}

@Composable
internal fun ProductHelpButton(onClick: () -> Unit) {
    TextButton(onClick, modifier = Modifier.productFocusRing().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.product_help))
    }
}

@Composable
internal fun ProductColumn(scrollState: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
            .verticalScroll(scrollState).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

@Composable
internal fun ProductHeading(text: String, announce: Boolean = false) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics {
        heading()
        if (announce) liveRegion = LiveRegionMode.Polite
    })
}

@Composable
internal fun ProductSupportingText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun ProductButton(
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    forward: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (enabled && pressed) 6.dp else 12.dp,
        animationSpec = tween(if (pressed) 90 else 140),
        label = "Button corner",
    )
    val shape = RoundedCornerShape(corner)
    val colors = if (destructive) ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError,
    ) else ButtonDefaults.buttonColors()
    Button(onClick, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
        .productFocusRing(shape, if (destructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary),
        shape = shape, enabled = enabled, colors = colors, interactionSource = interactions) {
        Text(stringResource(label))
        if (forward) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp))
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
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                Modifier.widthIn(max = 448.dp).fillMaxWidth().heightIn(max = maxHeight),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ProductHeading(stringResource(title))
                    Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
                    ProductButton(confirm, destructive = destructive, onClick = onConfirm)
                    TextButton(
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
internal fun PackageMark(size: Dp, @DrawableRes icon: Int = R.drawable.product_package) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.small, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, modifier = Modifier.size(size * 0.60f))
        }
    }
}

@Composable
internal fun fileSize(bytes: Long?): String = bytes?.let { Formatter.formatFileSize(LocalContext.current, it) }
    ?: stringResource(R.string.product_unknown_value)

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
private fun ProductTabBar(selected: ProductTab, wide: Boolean, onSelect: (ProductTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(if (wide) Modifier.width(300.dp) else Modifier.fillMaxWidth().background(colors.background)) {
        if (!wide) HorizontalDivider(color = colors.outlineVariant)
        val systemPadding = if (wide) Modifier else Modifier.windowInsetsPadding(
            WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        )
        Row(Modifier.fillMaxWidth().then(systemPadding).selectableGroup()
            .padding(horizontal = 8.dp, vertical = if (wide) 0.dp else 4.dp)) {
            ProductTab.entries.forEach { tab ->
                val active = tab == selected
                val label = stringResource(when (tab) {
                    ProductTab.Home -> R.string.family_tab_home
                    ProductTab.Files -> R.string.product_apps
                    ProductTab.History -> R.string.family_tab_history
                })
                Column(
                    Modifier.weight(1f).productFocusRing().selectable(active, role = Role.Tab) { onSelect(tab) }
                        .heightIn(min = 48.dp).padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (!wide) {
                        Surface(
                            shape = CircleShape,
                            color = if (active) colors.primaryContainer else Color.Transparent,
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
private fun ProductTabIcon(tab: ProductTab, tint: Color = LocalContentColor.current) {
    val size = Modifier.size(20.dp)
    when (tab) {
        ProductTab.Home -> Icon(Icons.Outlined.Home, null, size, tint = tint)
        ProductTab.Files -> Icon(painterResource(R.drawable.library_apps), null, size, tint = tint)
        ProductTab.History -> Icon(painterResource(R.drawable.library_history), null, size, tint = tint)
    }
}

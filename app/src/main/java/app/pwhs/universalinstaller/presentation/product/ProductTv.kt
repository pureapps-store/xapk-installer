package app.pwhs.universalinstaller.presentation.product

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import app.pwhs.core.install.isTelevisionDevice
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.transfer.TV_PORT
import app.pwhs.universalinstaller.transfer.TransferState
import app.pwhs.universalinstaller.transfer.TransferPhase
import app.pwhs.universalinstaller.transfer.deviceLabel
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Configuration.isTvMode() = uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION

internal fun Context.productLaunchIntent(packageName: String): Intent? =
    if (isTelevisionDevice()) {
        packageManager.getLeanbackLaunchIntentForPackage(packageName) ?: packageManager.getLaunchIntentForPackage(packageName)
    } else packageManager.getLaunchIntentForPackage(packageName)


private val tvShape = RoundedCornerShape(10.dp)
private val tvDarkBackground = Color(0xFF071B18)
private val tvDarkPanel = Color(0xFF102923)
private val tvDarkRail = Color(0xFF103127)
private val tvDarkAction = Color(0xFF087C42)
private val tvDarkFocus = Color(0xFFBCEFD1)

@Composable private fun tvBackground() = if (MaterialTheme.colorScheme.background.luminance() < .5f) tvDarkBackground else MaterialTheme.colorScheme.background
@Composable private fun tvPanel() = if (MaterialTheme.colorScheme.background.luminance() < .5f) tvDarkPanel else MaterialTheme.colorScheme.surfaceContainerLow
@Composable private fun tvRail() = if (MaterialTheme.colorScheme.background.luminance() < .5f) tvDarkRail else MaterialTheme.colorScheme.surfaceContainer
@Composable private fun tvFocus() = if (MaterialTheme.colorScheme.background.luminance() < .5f) tvDarkFocus else MaterialTheme.colorScheme.primary

internal class TvReturnFocus(initial: String?) {
    var pending by mutableStateOf(initial)
    var focused: String? = null
}

internal val LocalTvReturnFocus = compositionLocalOf<TvReturnFocus?> { null }

@Composable
internal fun Modifier.tvReturnFocus(id: String): Modifier {
    val memory = LocalTvReturnFocus.current ?: return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(memory, id, memory.pending) {
        if (memory.pending == id && requester.requestFocus()) memory.pending = null
    }
    return focusRequester(requester).onFocusChanged {
        if (it.isFocused) memory.focused = id
    }
}

private fun ProductPage.tvFocusKey(): String = when (this) {
    is ProductPage.Files -> "library/${tab.name}"
    is ProductPage.Picker -> "directory/${breadcrumbs.joinToString("/")}"
    is ProductPage.Review -> "review/${packageReview.fileName}"
    else -> javaClass.simpleName
}

@Composable
internal fun ProductTvScreen(
    page: ProductPage,
    onAction: (ProductAction) -> Unit,
    modifier: Modifier,
    onCheckForUpdates: (() -> Unit)?,
    fallback: @Composable ((ProductAction) -> Unit) -> Unit,
) {
    val pageKey = page.tvFocusKey()
    var showExitConfirmation by rememberSaveable(pageKey) { mutableStateOf(false) }
    var showFileAccessInstructions by rememberSaveable(pageKey) { mutableStateOf(false) }
    BackHandler(enabled = page.isTopLevel) { showExitConfirmation = true }
    if (showFileAccessInstructions) {
        TvFileAccessDialog(
            onDismiss = { showFileAccessInstructions = false },
            onConfirm = {
                showFileAccessInstructions = false
                onAction(ProductAction.RequestDeviceAccess)
            },
        )
    }
    val savedFocus = remember { mutableMapOf<String, String>() }
    val memory = remember(pageKey) { TvReturnFocus(savedFocus.remove(pageKey)) }
    val pageStates = rememberSaveableStateHolder()
    val trackedAction: (ProductAction) -> Unit = { action ->
        val opensPage = when (action) {
            ProductAction.SelectInstallerFromHome, ProductAction.BrowseDirectory,
            ProductAction.ShowHelp, ProductAction.ShowLicenses, ProductAction.ShowTerms,
            ProductAction.OpenFileLocation, is ProductAction.OpenFile, is ProductAction.Retry,
            is ProductAction.EnterDirectory, is ProductAction.ChooseFolderFile -> true
            is ProductAction.OpenLink -> action.link == ProductLink.Privacy
            is ProductAction.SelectTab -> page is ProductPage.Home
            else -> false
        }
        if (opensPage) {
            val sourceFocus = if (page is ProductPage.Files && action is ProductAction.OpenFile) {
                "library-file/${action.id}"
            } else memory.focused
            sourceFocus?.let { savedFocus[pageKey] = it }
        }
        if (page is ProductPage.Files && action is ProductAction.SelectTab && action.tab != page.tab) pageStates.removeState(pageKey)
        if (action == ProductAction.RequestDeviceAccess) showFileAccessInstructions = true
        else onAction(action)
    }
    val supported = page is ProductPage.Home || page is ProductPage.Files || page is ProductPage.History ||
        page is ProductPage.Settings || page is ProductPage.Review || page is ProductPage.Transfer ||
        (page is ProductPage.Progress && page.review != null) || (page is ProductPage.Result && page.review != null)
    if (!supported) {
        CompositionLocalProvider(LocalTvReturnFocus provides memory) { fallback(trackedAction) }
        return
    }
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var enterAfterNavigation by remember { mutableStateOf<Int?>(null) }
    val railFocus = remember { List(5) { FocusRequester() } }
    val homeEntryFocus = remember { FocusRequester() }
    val permissionEntryFocus = remember { FocusRequester() }
    val libraryEntryFocus = remember { FocusRequester() }
    val historyEntryFocus = remember { FocusRequester() }
    val receiveEntryFocus = remember { FocusRequester() }
    var focusInstallerPermission by remember { mutableStateOf(false) }
    var showRating by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page::class, focusInstallerPermission) {
        if (focusInstallerPermission && page !is ProductPage.Home) {
            if (page is ProductPage.Files && page.showPermissionSetup) permissionEntryFocus.requestFocus()
            focusInstallerPermission = false
        }
    }
    val railWidth by animateDpAsState(
        if (expanded) 190.dp else 66.dp,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "tvSidebar",
    )
    val current = when (page) {
        is ProductPage.Home -> 0
        is ProductPage.Files, is ProductPage.Review, is ProductPage.Progress, is ProductPage.Result -> 1
        is ProductPage.Transfer -> 2
        is ProductPage.History -> 3
        else -> 4
    }
    val navigationEnabled = !(page is ProductPage.Files && page.manualRefreshInProgress) &&
        page !is ProductPage.Progress &&
        (page !is ProductPage.Result || page.canNavigateTv) &&
        (page !is ProductPage.Review || (!page.inspecting && page.requestedAction == null))
    LaunchedEffect(current, enterAfterNavigation) {
        if (enterAfterNavigation == current) {
            enterAfterNavigation = null
            if (expanded) focusManager.moveFocus(FocusDirection.Right)
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalTvReturnFocus provides memory) {
        BoxWithConstraints(modifier.fillMaxSize().background(tvBackground()).safeDrawingPadding()) {
            val fullWidth = maxWidth
            // Content widths are calculated from the expanded rail, independently of its animation.
            val fixedWidth = (fullWidth - 190.dp - 52.dp).coerceAtLeast(420.dp)
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(railWidth).fillMaxHeight().clipToBounds().background(tvRail()).padding(8.dp)
                        .onFocusChanged { if (it.hasFocus) expanded = true }
                        .focusProperties { onEnter = { railFocus[current].requestFocus() } }
                        .focusGroup(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.height(72.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(50.dp), contentAlignment = Alignment.Center) { ProductMark(42.dp) }
                        TvRailLabel(expanded) {
                            Box(Modifier.width(124.dp).padding(end = 6.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.product_name).replace(" Installer", "\nInstaller"),
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 17.sp)
                            }
                        }
                    }
                    val labels = listOf(R.string.family_tab_home, R.string.tv_library, R.string.product_receive, R.string.family_tab_history, R.string.product_settings)
                    val actions = listOf(ProductAction.SelectTab(ProductTab.Home), ProductAction.SelectTab(ProductTab.Apks),
                        ProductAction.SelectTab(ProductTab.Transfer), ProductAction.SelectTab(ProductTab.History), ProductAction.ShowSettings)
                    labels.forEachIndexed { index, label ->
                        val name = stringResource(label)
                        TvTarget(Modifier.fillMaxWidth().focusRequester(railFocus[index])
                            .focusProperties {
                                if (index == 0 && page is ProductPage.Home) right = homeEntryFocus
                                if (index == 1 && page is ProductPage.Files) {
                                    right = if (page.showPermissionSetup) permissionEntryFocus else libraryEntryFocus
                                }
                                if (index == 2 && page is ProductPage.Transfer) right = receiveEntryFocus
                                if (index == 3 && page is ProductPage.History) {
                                    right = if (page.entries.isNotEmpty()) historyEntryFocus else FocusRequester.Cancel
                                }
                            },
                            selected = current == index, description = name,
                            enabled = navigationEnabled,
                            onFocus = {
                                expanded = true
                                if (enterAfterNavigation != index) enterAfterNavigation = null
                                if (navigationEnabled && current != index) {
                                    savedFocus.clear()
                                    pageStates.removeState(pageKey)
                                    onAction(actions[index])
                                }
                            },
                            onClick = {
                                if (expanded && current == index) {
                                    focusManager.moveFocus(FocusDirection.Right)
                                } else {
                                    if (expanded) enterAfterNavigation = index
                                    savedFocus.clear()
                                    pageStates.removeState(pageKey)
                                    onAction(actions[index])
                                }
                            }) {
                            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                                    when (index) {
                                        0 -> Icon(Icons.Outlined.Home, null, Modifier.size(26.dp))
                                        1 -> Icon(painterResource(R.drawable.library_books), null, Modifier.size(26.dp))
                                        2 -> Icon(painterResource(R.drawable.product_receive_tv), null, Modifier.size(26.dp))
                                        3 -> Icon(painterResource(R.drawable.library_history), null, Modifier.size(26.dp))
                                        else -> Icon(Icons.Outlined.Settings, null, Modifier.size(26.dp))
                                    }
                                }
                                TvRailLabel(expanded) {
                                    Text(name, Modifier.width(124.dp).padding(start = 10.dp), fontSize = 17.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 26.dp, vertical = 22.dp)
                    .onFocusChanged { if (it.hasFocus) expanded = false }.focusGroup()) {
                    key(page::class) {
                        when (page) {
                            is ProductPage.Home -> TvHome(page, fixedWidth, expanded, railFocus[0], homeEntryFocus) { action ->
                                focusInstallerPermission = action == ProductAction.SelectInstallerFromHome
                                trackedAction(action)
                            }
                            is ProductPage.Files -> pageStates.SaveableStateProvider(pageKey) { TvLibrary(page, fixedWidth, expanded, railFocus[1], permissionEntryFocus, libraryEntryFocus, trackedAction) }
                            is ProductPage.History -> pageStates.SaveableStateProvider(pageKey) { TvHistory(page, fixedWidth, historyEntryFocus, trackedAction) }
                            is ProductPage.Transfer -> TvReceive(page.wifi, receiveEntryFocus, trackedAction)
                            is ProductPage.Settings -> TvSettings(page, fixedWidth, railFocus[4], trackedAction, { showRating = true }, onCheckForUpdates)
                            is ProductPage.Review -> TvReview(page, fixedWidth, trackedAction)
                            is ProductPage.Progress -> page.review?.let { TvReview(ProductPage.Review(it), fixedWidth, onAction, progress = page) }
                            is ProductPage.Result -> page.review?.let { TvReview(ProductPage.Review(it), fixedWidth, onAction, result = page.result) }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
    if (showExitConfirmation) {
        TvExitConfirmation(
            onDismiss = { showExitConfirmation = false },
            onExit = {
                showExitConfirmation = false
                onAction(ProductAction.ExitApp)
            },
        )
    }
    if (showRating) ProductRatingDialog(onDismiss = { showRating = false }, onRateOnPlayStore = {
        showRating = false
        onAction(ProductAction.RateApp)
    })
}

@Composable
private fun TvFileAccessDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val confirmFocus = remember { FocusRequester() }
    val settingsAccess = Build.VERSION.SDK_INT >= 30
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = maxHeight),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.library_folder), null, Modifier.size(38.dp), tint = tvFocus())
                        Text(stringResource(R.string.device_access_grant), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                    }
                    Text(stringResource(if (settingsAccess) R.string.tv_file_access_intro else R.string.tv_file_access_legacy_intro),
                        style = MaterialTheme.typography.bodyLarge)
                    if (settingsAccess) {
                        val steps = listOf(R.string.tv_file_access_step_permissions,
                            R.string.tv_file_access_step_media, R.string.tv_file_access_step_allow)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            steps.forEachIndexed { index, step ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(28.dp).border(1.5.dp, tvFocus(), CircleShape), contentAlignment = Alignment.Center) {
                                        Text((index + 1).toString(), fontWeight = FontWeight.Bold, color = tvFocus())
                                    }
                                    Text(stringResource(step), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        Text(stringResource(R.string.tv_file_access_return), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvButton(R.string.product_cancel, Modifier.weight(1f), onClick = onDismiss)
                        TvButton(if (settingsAccess) R.string.tv_file_access_open_settings else R.string.tv_file_access_continue,
                            Modifier.weight(1f).focusRequester(confirmFocus), filled = true, onClick = onConfirm)
                    }
                    LaunchedEffect(Unit) { confirmFocus.requestFocus() }
                }
            }
        }
    }
}

@Composable
private fun TvExitConfirmation(onDismiss: () -> Unit, onExit: () -> Unit) {
    val cancelFocus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tv_exit_title)) },
        text = { Text(stringResource(R.string.tv_exit_message)) },
        dismissButton = {
            LaunchedEffect(Unit) { cancelFocus.requestFocus() }
            TvDialogTextButton(R.string.product_cancel, onClick = onDismiss, modifier = Modifier.focusRequester(cancelFocus))
        },
        confirmButton = {
            TvDialogTextButton(R.string.update_exit, onClick = onExit)
        },
    )
}

@Composable
private fun TvRailLabel(expanded: Boolean, content: @Composable () -> Unit) {
    // Measure at full width while the rail clips the reveal, so labels never wrap as it moves.
    AnimatedVisibility(
        visible = expanded,
        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
        enter = fadeIn(tween(durationMillis = 180, delayMillis = 65)),
        exit = fadeOut(tween(durationMillis = 100)),
    ) { content() }
}

@Composable
private fun TvTarget(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    filled: Boolean = false,
    outlined: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
    horizontalPadding: Dp = 10.dp,
    onFocus: () -> Unit = {},
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val fill = when {
        filled -> if (dark) tvDarkAction else colors.primary
        focused || selected -> colors.primaryContainer
        else -> Color.Transparent
    }
    val border = if (focused) tvFocus() else colors.outline.copy(alpha = if (outlined) .7f else 0f)
    val focusOutline = if (filled) Modifier.tvFilledButtonFocusRing(tvShape, tvFocus()) else Modifier
    val innerBorder = if (filled) Modifier else Modifier.border(if (focused) 2.dp else 1.dp, border, tvShape)
    Box(modifier.onFocusChanged {
        focused = it.isFocused
        if (focused) onFocus()
    }.then(focusOutline).clip(tvShape).background(fill).then(innerBorder)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = horizontalPadding, vertical = 3.dp),
        contentAlignment = Alignment.CenterStart) {
        CompositionLocalProvider(LocalContentColor provides if (filled) Color.White else colors.onSurface) { content() }
    }
}

@Composable
internal fun TvButton(@StringRes label: Int, modifier: Modifier = Modifier, filled: Boolean = false,
                     @DrawableRes icon: Int? = null, compact: Boolean = false, onClick: () -> Unit) {
    TvTarget(modifier, filled = filled, outlined = !filled,
        horizontalPadding = if (compact) 6.dp else 10.dp, onClick = onClick) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            icon?.let {
                Icon(painterResource(it), null, Modifier.size(if (compact) 20.dp else 23.dp))
                Spacer(Modifier.width(if (compact) 5.dp else 8.dp))
            }
            Text(stringResource(label),
                style = if (compact) MaterialTheme.typography.labelLarge.copy(lineHeight = TextUnit.Unspecified) else MaterialTheme.typography.titleMedium,
                autoSize = if (compact) TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp) else null,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun TvDialogTextButton(@StringRes label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TvTarget(modifier.heightIn(min = 48.dp), horizontalPadding = 14.dp, onClick = onClick) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun ProductHeaderIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit,
) {
    if (LocalConfiguration.current.isTvMode()) {
        TvTarget(modifier.size(48.dp), selected = selected, enabled = enabled, horizontalPadding = 0.dp, onClick = onClick) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val color = LocalContentColor.current
                CompositionLocalProvider(LocalContentColor provides if (enabled) color else color.copy(alpha = .38f)) {
                    content()
                }
            }
        }
    } else {
        IconButton(onClick, modifier.productFocusRing(CircleShape), enabled = enabled, colors = colors, content = content)
    }
}

@Composable
private fun TvCard(
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 18.dp,
    spacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier, shape = tvShape, color = tvPanel(), contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .45f))) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = verticalPadding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@Composable
private fun TvHeading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

@Composable
private fun TvFileIcon(file: ProductFile, size: Dp = 44.dp) {
    val icon = file.installedIcon ?: file.archiveIcon
    if (icon != null) Image(icon, null, Modifier.size(size).clip(tvShape))
    else Icon(painterResource(if (file.installedOnly) R.drawable.library_apps else packageFileGlyph(file.format)), null,
        Modifier.size(size), tint = tvFocus())
}

@Composable
private fun TvReceive(wifi: TransferState, entryFocus: FocusRequester, onAction: (ProductAction) -> Unit) {
    val phase = wifi.phase
    val idle = phase == TransferPhase.Ready || phase == TransferPhase.Starting
    val entry = Modifier.focusRequester(entryFocus)
    var restoreReceiverFocus by remember { mutableStateOf(false) }
    val reset = {
        restoreReceiverFocus = true
        onAction(ProductAction.ResetTransfer)
    }
    LaunchedEffect(phase) {
        // Decline and reset remove the focused button. Hand focus to the waiting row once,
        // without stealing focus from the sidebar during initial discovery.
        if (!idle || restoreReceiverFocus) entryFocus.requestFocus()
        restoreReceiverFocus = false
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvHeader(R.string.product_receive)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = if (idle) Alignment.TopCenter else Alignment.Center) {
            if (idle) {
                Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Top) {
                    val colors = MaterialTheme.colorScheme
                    val available = phase == TransferPhase.Ready && !wifi.discoveryFailed
                    Column(Modifier.weight(1.08f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(painterResource(R.drawable.product_receive_tv), null, Modifier.size(56.dp), tint = tvFocus())
                        Text(stringResource(phase.statusText(true)), style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.product_transfer_same_wifi_detail),
                            style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.wifi_phone_instruction),
                            style = MaterialTheme.typography.bodyLarge)
                        if (wifi.discoveryFailed) {
                            Text(stringResource(R.string.wifi_unavailable), style = MaterialTheme.typography.bodyMedium)
                        }
                        val receiverStatus = stringResource(R.string.wifi_receiver_status)
                        Row(entry.fillMaxWidth().heightIn(min = 50.dp)
                            .semantics { contentDescription = receiverStatus }.focusable(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProductAnimatedSpinner(size = 24.dp, color = tvFocus())
                            Text(stringResource(if (phase == TransferPhase.Starting)
                                R.string.wifi_preparing_receiver else R.string.wifi_waiting),
                                style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    Surface(Modifier.weight(1f), shape = tvShape,
                        color = colors.primaryContainer.copy(alpha = .42f),
                        contentColor = colors.onSurface,
                        border = BorderStroke(1.dp, tvFocus().copy(alpha = .32f))) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TransferTvAvatar(size = 100)
                            Text(deviceLabel, style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                                    if (available) Box(Modifier.size(10.dp).background(tvFocus(), CircleShape))
                                    else if (!wifi.discoveryFailed) ProductAnimatedSpinner(size = 18.dp)
                                }
                                Text(stringResource(if (available) R.string.wifi_available
                                    else if (wifi.discoveryFailed) R.string.wifi_manual
                                    else R.string.wifi_connecting),
                                    style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                            // Reserve the same space before and after discovery provides the address.
                            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                                Text(stringResource(R.string.wifi_address) + "  " + wifi.address.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                Text(stringResource(R.string.wifi_port) + "  " + TV_PORT,
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                TvCard(Modifier.fillMaxWidth(.8f).verticalScroll(rememberScrollState()), spacing = 14.dp) {
                    Text(stringResource(phase.statusText(true)), style = MaterialTheme.typography.headlineMedium)
                    if (wifi.name.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(packageFileGlyph(wifi.name.substringAfterLast('.').uppercase())), null,
                                Modifier.size(44.dp), tint = tvFocus())
                            Column(Modifier.weight(1f)) {
                                Text(wifi.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(fileSize(wifi.bytes) + " · " + wifi.sender, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    when (phase) {
                        TransferPhase.Pending -> {
                            Text(stringResource(R.string.wifi_approval))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvButton(R.string.wifi_decline, entry.weight(1f)) {
                                    restoreReceiverFocus = true
                                    onAction(ProductAction.AnswerTransfer(false))
                                }
                                TvButton(R.string.wifi_accept, Modifier.weight(1f), filled = true) { onAction(ProductAction.AnswerTransfer(true)) }
                            }
                        }
                        TransferPhase.Moving -> {
                            TransferProgress(wifi.percent)
                            TvButton(R.string.product_cancel, entry.fillMaxWidth(), onClick = reset)
                        }
                        TransferPhase.Complete -> {
                            Text(stringResource(if (android.os.Build.VERSION.SDK_INT >= 29) R.string.wifi_saved else R.string.wifi_saved_private))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvButton(R.string.wifi_again, Modifier.weight(1f), onClick = reset)
                                TvButton(R.string.wifi_review, entry.weight(1f), filled = true) { onAction(ProductAction.ReviewReceived) }
                            }
                        }
                        else -> TvButton(R.string.product_retry, entry.fillMaxWidth(), onClick = reset)
                    }
                }
            }
        }
    }

}

@Composable
private fun TvHome(page: ProductPage.Home, width: Dp, sidebarFocused: Boolean,
                   sidebarFocus: FocusRequester, homeEntryFocus: FocusRequester, onAction: (ProductAction) -> Unit) {
    val left = width * .47f
    val right = width * .50f
    val browseAppsFocus = remember { FocusRequester() }
    val installerGrantFocus = remember { FocusRequester() }
    val installerGrantVisible = page.storage.hasDeviceScan && page.storage.needsDeviceAccess && page.storage.installers == null
    val returnFocus = LocalTvReturnFocus.current
    val restoringFocus = remember { returnFocus?.pending != null }
    LaunchedEffect(Unit) { if (!sidebarFocused && !restoringFocus) homeEntryFocus.requestFocus() }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvHeader(R.string.family_tab_home)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.width(left).fillMaxHeight().padding(top = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(stringResource(R.string.tv_home_install_title), style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.home_install_subtitle), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(24.dp))
                    TvButton(R.string.tv_home_select_apk, Modifier.fillMaxWidth().focusRequester(homeEntryFocus).focusProperties { down = browseAppsFocus }.tvReturnFocus("home-select"), true, R.drawable.library_folder) {
                        onAction(ProductAction.SelectInstallerFromHome)
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton(R.string.home_browse_apps, Modifier.weight(1f).focusRequester(browseAppsFocus).tvReturnFocus("home-apps"), icon = R.drawable.library_apps, compact = true) {
                            onAction(ProductAction.SelectTab(ProductTab.Files))
                        }
                        TvButton(R.string.home_browse_directory, Modifier.weight(1f)
                            .focusProperties { if (installerGrantVisible) this.right = installerGrantFocus }
                            .tvReturnFocus("home-directory"), icon = R.drawable.library_folder, compact = true) {
                            onAction(ProductAction.BrowseDirectory)
                        }
                    }
                }
                TvCard(Modifier.width(right)) {
                    TvHeading(stringResource(R.string.home_storage))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (page.storage.hasDeviceScan || page.storage.installers != null) TvStorage(R.string.home_installer_downloads, page.storage.installers,
                            packageFileGlyph("APK"), Modifier.weight(1f), page.storage.needsDeviceAccess,
                            grantAccessModifier = Modifier.focusRequester(installerGrantFocus)) { onAction(ProductAction.SelectTab(ProductTab.Apks)) }
                        TvStorage(R.string.home_installed_files, page.storage.installed, R.drawable.library_apps, Modifier.weight(1f), false) {
                            onAction(ProductAction.SelectTab(ProductTab.Files))
                        }
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        page.storage.largestApp?.let { TvFileIcon(it, 34.dp) }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.home_largest_app), fontWeight = FontWeight.SemiBold)
                            Text(page.storage.largestApp?.appsDisplayName ?: "—", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(page.storage.largestApp?.sizeBytes?.let { fileSize(it) } ?: "—", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TvHeading(stringResource(if (page.storage.hasDeviceScan) R.string.product_recents else R.string.home_recent_selected_files))
                if (page.recent.isNotEmpty()) {
                    TvTarget(Modifier.tvReturnFocus("home-view-all"), onClick = { onAction(ProductAction.SelectTab(ProductTab.Apks)) }) {
                        Text(stringResource(R.string.tv_view_all), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (page.recent.isEmpty()) {
                when {
                    page.storage.needsDeviceAccess -> Column(
                        Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.home_downloads_allow_access), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TvButton(R.string.home_grant_access, Modifier.width(200.dp).focusProperties { this.left = sidebarFocus }.tvReturnFocus("home-grant")) {
                            onAction(ProductAction.SelectTab(ProductTab.Apks))
                        }
                    }
                    !page.storage.hasDeviceScan -> Text(stringResource(R.string.home_downloads_browse), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    page.storage.installers == null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Text(stringResource(R.string.home_storage_scanning), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> Text(stringResource(R.string.product_no_recents), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val recent = page.recent.take(3)
                    recent.forEach { file ->
                        TvTarget(Modifier.weight(1f).tvReturnFocus("home-recent/${file.id}"), outlined = true, onClick = { onAction(ProductAction.OpenFile(file.id)) }) {
                            Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvFileIcon(file, 32.dp)
                                Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            }
                        }
                    }
                    repeat(3 - recent.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TvStorage(@StringRes title: Int, summary: StorageSummary?, @DrawableRes icon: Int,
                      modifier: Modifier, needsAccess: Boolean, grantAccessModifier: Modifier = Modifier, onClick: () -> Unit) {
    val heading: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tvFocus())
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, maxLines = 2)
        }
    }
    if (needsAccess && summary == null) {
        Column(modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            heading()
            TvTarget(Modifier.widthIn(max = 140.dp).fillMaxWidth().heightIn(min = 38.dp)
                .then(grantAccessModifier).tvReturnFocus("home-storage/$title"),
                outlined = true, onClick = onClick) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.home_grant_access), style = MaterialTheme.typography.labelLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp))
                }
            }
        }
    } else {
        TvTarget(modifier.tvReturnFocus("home-storage/$title"), onClick = onClick) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                heading()
                if (summary == null) Text(stringResource(R.string.home_storage_scanning))
                else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(summary.count.toString(), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text(fileSize(summary.bytes), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvTool(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) {
    ProductHeaderIconButton(onClick = action, modifier = modifier, enabled = enabled) { Icon(icon, label) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TvLibrary(page: ProductPage.Files, width: Dp, sidebarFocused: Boolean,
                      sidebarFocus: FocusRequester, permissionEntryFocus: FocusRequester,
                      libraryEntryFocus: FocusRequester, onAction: (ProductAction) -> Unit) {
    val permissionHeaderFocus = remember { FocusRequester() }
    val installPermissionFocus = remember { FocusRequester() }
    val sidebarOwnsFocus by rememberUpdatedState(sidebarFocused)
    val sideBySidePermissions = page.deviceAccess != DeviceAccess.Unavailable && width >= 540.dp
    var previouslyNeededFileAccess by rememberSaveable(page.tab) { mutableStateOf(page.needsPermissions) }
    var previouslyAllowedInstallations by rememberSaveable(page.tab) { mutableStateOf(page.installAccessGranted) }
    LaunchedEffect(page.tab, page.showPermissionSetup, page.needsPermissions, page.installAccessGranted) {
        val permissionGranted = (previouslyNeededFileAccess && !page.needsPermissions) ||
            (!previouslyAllowedInstallations && page.installAccessGranted)
        previouslyNeededFileAccess = page.needsPermissions
        previouslyAllowedInstallations = page.installAccessGranted
        // The granted button loses focus when it becomes disabled. Enter the next enabled setup action.
        if (page.showPermissionSetup && permissionGranted && !sidebarOwnsFocus) permissionEntryFocus.requestFocus()
    }
    var searching by rememberSaveable(page.tab) { mutableStateOf(false) }
    val search = key(page.tab) { rememberTextFieldState() }
    val query = search.text.toString()
    var sortedBy by rememberSaveable(page.tab) { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable(page.tab) { mutableStateOf<String?>(null) }
    var reviewReturnIndex by rememberSaveable(page.tab) { mutableIntStateOf(0) }
    var reviewReturnOffset by rememberSaveable(page.tab) { mutableIntStateOf(0) }
    var pendingListReset by remember(page.tab) { mutableStateOf<FileTypeFilter?>(null) }
    val installed = page.tab == ProductTab.Files
    val waitingForLibrary = page.showsLoadingIndicator && !page.canBrowseEarlyOnTv
    val files = remember(page.files, page.typeFilter, query, sortedBy, installed, waitingForLibrary) {
        // A scan publishes filenames before their package and installed-version metadata is ready.
        val readyFiles = if (waitingForLibrary) emptyList() else page.files
        val filtered = readyFiles.filter {
            (installed || page.typeFilter.format == null || it.format == page.typeFilter.format) &&
            (query.isBlank() || it.name.contains(query, true) || it.appsDisplayName.contains(query, true) || (!installed && it.format.contains(query, true)))
        }
        when (sortedBy) {
            1 -> filtered.sortedBy { if (installed) it.appsDisplayName.lowercase() else it.name.lowercase() }
            2 -> filtered.sortedByDescending { it.sizeBytes ?: -1L }
            else -> filtered.sortedWith(newestPackageFirst)
        }
    }
    val chosen = files.firstOrNull { it.id == selectedId } ?: files.firstOrNull()
    val first = remember { FocusRequester() }
    val searchButtonFocus = remember { FocusRequester() }
    var restoreSearchFocus by remember(page.tab) { mutableStateOf(false) }
    var normalPreviewHeight by remember(page.tab) { mutableStateOf<Dp?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember(page.tab) { mutableStateOf(false) }
    val returnFocus = LocalTvReturnFocus.current
    // A newly opened Library is already reset. Only a new uninstall since this view
    // was saved should trigger the return-to-first-row behavior.
    var handledUninstalls by rememberSaveable(page.tab) { mutableIntStateOf(page.completedUninstalls) }
    val resetAfterUninstall = page.completedUninstalls != handledUninstalls
    val returningFile = returnFocus?.pending?.takeUnless { resetAfterUninstall }
        ?.takeIf { it.startsWith("library-file/") }?.removePrefix("library-file/")
    val restoredFile = remember(page.tab) { returningFile }
    val listState = remember(page.tab) {
        if (restoredFile != null) LazyListState(reviewReturnIndex, reviewReturnOffset) else LazyListState()
    }
    var preserveRestoredViewport by remember(page.tab) { mutableStateOf(restoredFile != null) }
    val normalBringIntoView = LocalBringIntoViewSpec.current
    // TV normally scrolls focused rows to a fixed position. Suppress that extra scroll on return.
    val listBringIntoView = remember(page.tab, normalBringIntoView) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                if (preserveRestoredViewport) super.calculateScrollDistance(offset, size, containerSize)
                else normalBringIntoView.calculateScrollDistance(offset, size, containerSize)
        }
    }
    val showSearch = searching && !page.showPermissionSetup && !waitingForLibrary
    val waitingForReturningFile = !installed && returningFile != null && page.loading &&
        files.none { it.id == returningFile }
    LaunchedEffect(waitingForLibrary, waitingForReturningFile, showSearch) {
        if (!showSearch && (waitingForReturningFile || (waitingForLibrary && !sidebarOwnsFocus))) {
            permissionHeaderFocus.requestFocus()
        }
    }
    val focusSearchOnEntry = remember(page.tab, showSearch) { returningFile == null && !resetAfterUninstall && !sidebarOwnsFocus }
    LaunchedEffect(resetAfterUninstall, showSearch, query, files, page.loading, page.showPermissionSetup) {
        if (resetAfterUninstall) {
            returnFocus?.pending = null
            preserveRestoredViewport = false
            if (showSearch || query.isNotBlank()) {
                keyboard?.hide()
                searching = false
                search.clearText()
            } else if (!page.loading && !page.showPermissionSetup) {
                selectedId = files.firstOrNull()?.id
                if (files.isNotEmpty()) {
                    listState.scrollToItem(0)
                    if (!sidebarOwnsFocus) first.requestFocus()
                } else if (!sidebarOwnsFocus) searchButtonFocus.requestFocus()
                handledUninstalls = page.completedUninstalls
            }
        }
    }
    fun resetListAfterOrdering(filter: FileTypeFilter = page.typeFilter) {
        preserveRestoredViewport = false
        selectedId = null
        listState.requestScrollToItem(0)
        pendingListReset = filter
        menu = false
    }
    fun closeSearch() {
        keyboard?.hide()
        restoreSearchFocus = true
        searching = false
        search.clearText()
    }
    BackHandler(enabled = showSearch && !menu) {
        if (imeVisible && query.isNotBlank()) keyboard?.hide() else closeSearch()
    }
    LaunchedEffect(showSearch, restoreSearchFocus) {
        if (!showSearch && restoreSearchFocus) {
            searchButtonFocus.requestFocus()
            restoreSearchFocus = false
        }
    }
    LaunchedEffect(query) {
        if (showSearch && returningFile == null) {
            preserveRestoredViewport = false
            selectedId = null
            listState.requestScrollToItem(0)
        }
    }
    LaunchedEffect(showSearch, imeVisible) {
        if (!showSearch) {
            imeWasVisible = false
        } else if (imeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            imeWasVisible = false
            if (query.isBlank()) closeSearch()
        }
    }
    LaunchedEffect(page.showPermissionSetup) {
        if (page.showPermissionSetup) {
            searching = false
            search.clearText()
        }
    }
    var handledRefreshes by rememberSaveable(page.tab) { mutableIntStateOf(page.completedDeviceRefreshes) }
    LaunchedEffect(page.completedDeviceRefreshes, page.loading) {
        if (!page.loading && handledRefreshes != page.completedDeviceRefreshes) {
            handledRefreshes = page.completedDeviceRefreshes
            preserveRestoredViewport = false
            returnFocus?.pending = null
            selectedId = files.firstOrNull()?.id
            if (files.isNotEmpty()) {
                listState.scrollToItem(0)
                if (!sidebarOwnsFocus) first.requestFocus()
            } else if (!sidebarOwnsFocus) searchButtonFocus.requestFocus()
        }
    }
    LaunchedEffect(page.tab, page.showPermissionSetup, files.isNotEmpty()) {
        if (!sidebarOwnsFocus && files.isNotEmpty() && !page.showPermissionSetup && !showSearch && !resetAfterUninstall && returningFile == null) first.requestFocus()
    }
    LaunchedEffect(returningFile, files, page.loading) {
        if (returningFile != null && !page.showPermissionSetup) {
            val index = files.indexOfFirst { it.id == returningFile }
            if (index >= 0) {
                selectedId = returningFile
                // The saved viewport may already contain this file. Only reposition if it moved out of view.
                val visibleKeys = snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }
                    .first { it.isNotEmpty() }
                if (returningFile !in visibleKeys) listState.scrollToItem(index)
            } else if (!page.loading) {
                returnFocus.pending = null
                preserveRestoredViewport = false
                if (files.isNotEmpty()) {
                    listState.scrollToItem(0)
                    first.requestFocus()
                }
            }
        }
    }
    LaunchedEffect(pendingListReset, page.typeFilter, menu, files, page.showPermissionSetup) {
        if (pendingListReset == page.typeFilter && !menu) {
            if (files.isNotEmpty() && !page.showPermissionSetup) {
                listState.scrollToItem(0)
                selectedId = files.first().id
                first.requestFocus()
            }
            pendingListReset = null
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showSearch) {
                PackageSearchHeader(search, AnalyticsScreen.FILES, requestFocus = focusSearchOnEntry,
                    labelResource = if (installed) R.string.library_search_by_name else R.string.picker_search,
                    // Back can arrive before the keyboard publishes its first visible inset.
                    focusModifier = Modifier.onPreInterceptKeyBeforeSoftKeyboard { event ->
                        if (event.key != Key.Back || search.text.isNotBlank()) false
                        else {
                            if (event.type == KeyEventType.KeyUp) closeSearch()
                            true
                        }
                    }.then(if (files.isEmpty()) Modifier.focusRequester(libraryEntryFocus) else Modifier),
                    onClose = ::closeSearch) {}
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (tab in listOf(ProductTab.Apks, ProductTab.Files)) {
                        val active = page.tab == tab
                        TvTarget(Modifier.widthIn(min = 72.dp).semantics { selected = active }
                            .then(if (tab == ProductTab.Apks) Modifier.focusRequester(permissionHeaderFocus) else Modifier)
                            .then(if (active && waitingForLibrary) Modifier.focusRequester(libraryEntryFocus) else Modifier)
                            .focusProperties { if (page.showPermissionSetup) down = permissionEntryFocus },
                            selected = active,
                            onClick = { if (!active) onAction(ProductAction.SelectTab(tab)) }) {
                            Box(Modifier.widthIn(min = 52.dp).height(38.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(tab.title), style = MaterialTheme.typography.titleMedium,
                                    color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (page.manualFileSelection && !page.showPermissionSetup) {
                    ProductHeaderIconButton(onClick = { onAction(ProductAction.ChooseFile) }, enabled = !page.loading) {
                        Icon(painterResource(R.drawable.library_folder), stringResource(R.string.product_choose_file))
                    }
                }
                ProductHeaderIconButton(
                    onClick = {
                        if (page.showPermissionSetup) permissionEntryFocus.requestFocus()
                        else {
                            searching = true
                            listState.requestScrollToItem(0)
                        }
                    },
                    modifier = Modifier.focusRequester(searchButtonFocus)
                        .then(if (files.isEmpty() && !waitingForLibrary) Modifier.focusRequester(libraryEntryFocus) else Modifier),
                    enabled = !waitingForLibrary,
                ) {
                    Icon(Icons.Outlined.Search, stringResource(R.string.library_search))
                }
                TvTool(Icons.Outlined.Refresh, stringResource(R.string.device_access_refresh), enabled = !waitingForLibrary) { onAction(ProductAction.RefreshDeviceFiles) }
                Box {
                    ProductHeaderIconButton(onClick = { menu = true }, enabled = !waitingForLibrary) {
                        Icon(painterResource(R.drawable.library_sort), stringResource(R.string.library_sort_files))
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        listOf(R.string.product_sort_recent, R.string.product_sort_name, R.string.product_sort_size).forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                sortedBy = index
                                resetListAfterOrdering()
                            })
                        }
                        if (!installed) {
                            HorizontalDivider()
                            FileTypeFilter.entries.filter { it.format == null || page.files.any { f -> f.format == it.format } }.forEach { type ->
                                DropdownMenuItem(text = { Text(type.format ?: stringResource(R.string.library_filter_all_files)) },
                                    onClick = {
                                        resetListAfterOrdering(type)
                                        onAction(ProductAction.SetFileTypeFilter(type))
                                    })
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        if (page.showPermissionSetup) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val permissionWidth = if (sideBySidePermissions) width.coerceAtMost(720.dp) else 420.dp
                Column(Modifier.widthIn(max = permissionWidth).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    AppsPermissions(
                        page, onAction,
                        entryButtonModifier = Modifier.focusRequester(permissionEntryFocus)
                            .focusProperties { up = permissionHeaderFocus },
                        actionButtonModifier = { action ->
                            val fileAction = action == ProductAction.RequestDeviceAccess
                            val installAction = action == ProductAction.RequestInstallAccess
                            val requester = if (installAction) Modifier.focusRequester(installPermissionFocus) else Modifier
                            requester.focusProperties {
                                left = if (sideBySidePermissions && installAction && page.needsPermissions) {
                                    permissionEntryFocus
                                } else sidebarFocus
                                right = if (sideBySidePermissions && fileAction && !page.installAccessGranted) installPermissionFocus else FocusRequester.Cancel
                                if (sideBySidePermissions && (fileAction || installAction)) up = permissionHeaderFocus
                            }
                        },
                        sideBySide = sideBySidePermissions,
                    )
                }
            }
        } else if (waitingForLibrary) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AppsRefreshIndicator(Modifier, initialScan = page.initialScanInProgress)
            }
        } else if (chosen == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    installed && page.installedAppsHidden -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.library_installed_apps_hidden),
                            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Text(stringResource(R.string.library_show_installed_apps_hint),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center)
                    }
                    page.loading -> ProductAnimatedSpinner()
                    page.manualFileSelection && query.isBlank() -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.library_no_recent_files))
                        TvButton(R.string.product_choose_file, Modifier.width(220.dp), filled = true) {
                            onAction(ProductAction.ChooseFile)
                        }
                    }
                    else -> Text(stringResource(if (query.isNotBlank()) R.string.product_no_matching_files else if (installed) R.string.library_no_installed_apps else R.string.library_no_recent_files))
                }
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                val metadata = rememberFileRowMetadata(dateFirst = true)
                CompositionLocalProvider(LocalBringIntoViewSpec provides listBringIntoView) {
                    LazyColumn(Modifier.width(width * .51f).fillMaxHeight(), state = listState,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        itemsIndexed(files, key = { _, file -> file.id }) { index, file ->
                            // Enter from the sidebar at the first visible row. A newly opened Library starts at index zero.
                            val atEntry by remember(listState, index, files.lastIndex) {
                                derivedStateOf { index == listState.firstVisibleItemIndex.coerceAtMost(files.lastIndex) }
                            }
                            TvTarget(Modifier.fillMaxWidth()
                                .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                                .then(if (atEntry) Modifier.focusRequester(libraryEntryFocus) else Modifier)
                                .tvReturnFocus("library-file/${file.id}"),
                                selected = chosen.id == file.id, onFocus = {
                                    if (file.id != restoredFile) preserveRestoredViewport = false
                                    selectedId = file.id
                                }, onClick = {
                                    reviewReturnIndex = listState.firstVisibleItemIndex
                                    reviewReturnOffset = listState.firstVisibleItemScrollOffset
                                    onAction(ProductAction.OpenFile(file.id))
                                }) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TvFileIcon(file)
                                    Column(Modifier.weight(1f)) {
                                        Text(if (installed) file.appsDisplayName else file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                        Text(metadata.text(file.sizeBytes, file.storageDateMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    val label = when {
                                        installed && file.systemApp -> R.string.library_system_app
                                        file.isOlderVersion -> R.string.library_older_version
                                        file.isNewerVersion -> R.string.library_newer_version
                                        !installed && file.matchesInstalledArchive -> R.string.library_installed_version
                                        else -> null
                                    }
                                    if (label != null) {
                                        if (label == R.string.library_system_app) {
                                            Text(stringResource(label), color = tvFocus(), style = MaterialTheme.typography.bodySmall)
                                        } else {
                                            val colors = MaterialTheme.colorScheme
                                            val isInstalled = label == R.string.library_installed_version
                                            val background = if (isInstalled) colors.primaryContainer else colors.secondaryContainer
                                            val content = if (isInstalled) colors.onPrimaryContainer else colors.onSecondaryContainer
                                            Surface(shape = CircleShape, color = background, contentColor = content,
                                                border = BorderStroke(1.dp, content.copy(alpha = .65f))) {
                                                Text(stringResource(label), Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                            val touchesSelection = file.id == chosen.id || files.getOrNull(index + 1)?.id == chosen.id
                            HorizontalDivider(Modifier.padding(start = 52.dp),
                                color = if (touchesSelection) Color.Transparent else DividerDefaults.color)
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                BoxWithConstraints(Modifier.width(width * .56f).clipToBounds()) {
                    SideEffect { if (!showSearch || normalPreviewHeight == null) normalPreviewHeight = maxHeight }
                    // A docked keyboard reduces the visible viewport. Keep the card's original
                    // layout height and clip the hidden portion instead of moving its bottom edge.
                    val cardHeight = minOf(550.dp, if (showSearch) normalPreviewHeight ?: maxHeight else maxHeight)
                    TvCard(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = showSearch)
                        .heightIn(max = cardHeight), verticalPadding = 14.dp) {
                        TvPreview(chosen, installed)
                    }
                }
            }
        }
    }
}

private data class TvInstalledFacts(val first: Long, val updated: Long, val permissions: Int)
@Suppress("DEPRECATION")
private fun Context.tvInstalledFacts(packageName: String): TvInstalledFacts? = runCatching {
    val info = packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
    TvInstalledFacts(info.firstInstallTime, info.lastUpdateTime,
        info.requestedPermissionsFlags?.count { it and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 } ?: 0)
}.getOrNull()

@Composable
private fun TvPreview(file: ProductFile, installed: Boolean) {
    val context = LocalContext.current
    val extra by produceState<TvInstalledFacts?>(null, file.packageName, installed) {
        value = if (installed) file.packageName?.let { withContext(Dispatchers.IO) { context.tvInstalledFacts(it) } } else null
    }
    val scroll = rememberScrollState()
    LaunchedEffect(file.id) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxWidth().productFocusRing().padding(4.dp)
            .productScrollbar(scroll).tvReadingScrollKeys(scroll)
            .focusProperties { canFocus = scroll.canScrollBackward || scroll.canScrollForward }
            .focusable().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvFileIcon(file)
            TvHeading(if (installed) file.appsDisplayName else file.name)
        }
        TvMetrics(file.version, file.sizeBytes, file.minSdk)
        file.packageName?.let { TvField(R.string.product_package_id, it) }
        if (installed) {
            file.reportedInstallSource?.let { TvField(R.string.flow_review_install_source, stringResource(it.label)) }
            extra?.let {
                TvField(R.string.flow_review_first_installed, localizedFileDate(it.first))
                TvField(R.string.flow_review_date_last_updated, localizedFileDate(it.updated))
            }
            file.minSdk?.let { TvField(R.string.flow_review_minimum_sdk, it.toString()) }
            extra?.let { TvField(R.string.flow_review_installed_permissions, it.permissions.toString()) }
        } else {
            (file.archiveDetails?.location ?: file.sourceLabel)?.let { TvField(R.string.flow_review_file_location, it) }
            file.storageDateMillis?.let { TvField(R.string.flow_review_date, localizedFileDate(it)) }
            file.archiveDetails?.signerFingerprints?.takeIf { it.isNotEmpty() }?.let {
                TvField(R.string.product_certificate_fingerprint, it.joinToString("\n"), stacked = true)
            }
        }
    }
}

@Composable
private fun TvMetrics(version: String?, bytes: Long?, minimum: Int?, itemSpacing: Dp = 8.dp, fileDate: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(itemSpacing)) {
        val metrics = listOf(
            stringResource(R.string.flow_review_version) to version.orEmpty(),
            stringResource(R.string.flow_review_size) to (bytes?.let { fileSize(it) } ?: ""),
            stringResource(R.string.flow_minimum_android) to (minimum?.let { androidRequirement(it) } ?: ""),
        ) + listOfNotNull(fileDate?.let { stringResource(R.string.flow_review_date) to it })
        metrics.forEach { (label, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun TvField(@StringRes label: Int, value: String, stacked: Boolean = false) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
    val labelText = stringResource(label)
    val style = MaterialTheme.typography.bodyMedium
    val gap = 8.dp
    val measurer = rememberTextMeasurer()
    val isFileLocation = label == R.string.flow_review_file_location
    val minPathSize = 13.sp
    val inlineValueStyle = if (isFileLocation) style.copy(fontSize = minPathSize) else style
    val pathAutoSize = if (isFileLocation) TextAutoSize.StepBased(minFontSize = minPathSize, maxFontSize = style.fontSize) else null
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        val availableWidth = constraints.maxWidth
        val gapPx = with(LocalDensity.current) { gap.roundToPx() }
        val inline = !stacked &&
            measurer.measure(labelText, style, maxLines = 1, softWrap = false).size.width +
            measurer.measure(value, inlineValueStyle, maxLines = 1, softWrap = false).size.width + gapPx <= availableWidth
        if (inline) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                Text(labelText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style, maxLines = 1)
                Text(value, Modifier.weight(1f), textAlign = TextAlign.End, style = style, maxLines = 1, autoSize = pathAutoSize)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(labelText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
                val fitsSingleLine = isFileLocation &&
                    measurer.measure(value, inlineValueStyle, maxLines = 1, softWrap = false).size.width <= availableWidth
                Text(value, style = style,
                    maxLines = if (fitsSingleLine) 1 else Int.MAX_VALUE,
                    autoSize = if (fitsSingleLine) pathAutoSize else null)
            }
        }
    }
}

@Composable
private fun TvHeader(
    @StringRes label: Int,
    back: (() -> Unit)? = null,
    backModifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            ProductHeaderIconButton(onClick = back, modifier = backModifier, enabled = backEnabled) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.product_back))
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        actions()
    }
    HorizontalDivider()
}

@Composable
private fun TvHistory(page: ProductPage.History, width: Dp, entryFocus: FocusRequester, onAction: (ProductAction) -> Unit) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = page.entries.firstOrNull { it.id == selectedId } ?: page.entries.firstOrNull()
    val listState = rememberLazyListState()
    val entryIds = remember(page.entries) { page.entries.mapTo(hashSetOf()) { it.id } }
    val firstVisibleEntryId by remember(page.entries, listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                (item.key as? String)?.takeIf(entryIds::contains)
            } ?: page.entries.firstOrNull()?.id
        }
    }
    val time = android.text.format.DateFormat.getTimeFormat(LocalContext.current)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvHeader(R.string.family_tab_history) { HistoryMenu(page.entries.isNotEmpty(), onAction) }
        if (chosen == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.library_no_history)) }
        else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
            LazyColumn(Modifier.width(width * .51f), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                page.entries.groupBy { DateFormat.getDateInstance().format(Date(it.endedAtMillis)) }.forEach { (_, entries) ->
                    item { TvHeading(localizedFileDate(entries.first().endedAtMillis)) }
                    items(entries, key = { it.id }) { entry ->
                        TvTarget(Modifier.fillMaxWidth().then(if (entry.id == firstVisibleEntryId) Modifier.focusRequester(entryFocus) else Modifier),
                            selected = entry.id == chosen.id, onFocus = { selectedId = entry.id }, onClick = { selectedId = entry.id }) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HistoryEntryIcon(entry)
                                Column(Modifier.weight(1f)) {
                                    Text(listOfNotNull(entry.appLabel, entry.version).joinToString(" "), fontWeight = FontWeight.SemiBold)
                                    Text(stringResource(entry.outcome.label()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(time.format(Date(entry.endedAtMillis)), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        HorizontalDivider(Modifier.padding(start = 48.dp))
                    }
                }
            }
            TvCard(Modifier.width(width * .46f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HistoryEntryIcon(chosen); TvHeading(chosen.appLabel)
                }
                Text(stringResource(chosen.outcome.label()), color = tvFocus(), fontWeight = FontWeight.Bold)
                chosen.version?.let { TvField(R.string.flow_review_version, it) }
                TvField(R.string.flow_review_date, localizedFileDate(chosen.endedAtMillis))
                TvField(R.string.tv_time, time.format(Date(chosen.endedAtMillis)))
                chosen.packageName?.let { TvField(R.string.product_package_id, it) }
                if (chosen.canRetry && chosen.outcome != ProductOutcome.Unknown) {
                    TvButton(if (chosen.outcome == ProductOutcome.Canceled) R.string.library_review_again else R.string.product_retry, Modifier.fillMaxWidth().tvReturnFocus("history-review/${chosen.id}")) {
                        onAction(ProductAction.Retry(chosen.id))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvSettings(page: ProductPage.Settings, width: Dp, sidebarFocus: FocusRequester,
                       onAction: (ProductAction) -> Unit,
                       onRate: () -> Unit, checkUpdates: (() -> Unit)?) {
    val systemThemeFocus = remember { FocusRequester() }
    val checkUpdatesFocus = remember { FocusRequester() }
    val moveToUpdates = if (checkUpdates != null) Modifier.focusProperties { right = checkUpdatesFocus } else Modifier
    var localData by rememberSaveable { mutableStateOf(false) }
    if (localData) LocalAppDataDialog { localData = false }
    // Only bring a focused setting into view when it is outside the visible area.
    val settingsBringIntoView = remember { object : BringIntoViewSpec {} }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TvHeader(R.string.product_settings)
        CompositionLocalProvider(LocalBringIntoViewSpec provides settingsBringIntoView) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.width(width * .51f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvHeading(stringResource(R.string.product_settings_appearance))
                    ThemeChoices(page.theme, systemChoiceModifier = Modifier.focusRequester(systemThemeFocus)) { onAction(ProductAction.SetTheme(it)) }
                    TvCard(Modifier.focusProperties { left = sidebarFocus }, verticalPadding = 14.dp, spacing = 6.dp) {
                        Column {
                            SettingsToggleRow(R.string.product_show_installed_apps, page.showInstalledApps) { onAction(ProductAction.SetShowInstalledApps(it)) }
                            SettingsToggleRow(R.string.product_show_system_apps, page.showSystemApps, modifier = moveToUpdates) { onAction(ProductAction.SetShowSystemApps(it)) }
                        }
                    }
                    TvHeading(stringResource(R.string.tv_help_feedback))
                    TvCard(Modifier.focusProperties { left = sidebarFocus }, verticalPadding = 14.dp, spacing = 6.dp) {
                        TvSetting(R.string.product_settings_rate, modifier = moveToUpdates, action = onRate)
                        TvSetting(R.string.product_help, dividerAfter = ProductLink.Support in page.links, modifier = moveToUpdates) { onAction(ProductAction.ShowHelp) }
                        if (ProductLink.Support in page.links) TvSetting(R.string.product_support, dividerAfter = false) { onAction(ProductAction.OpenLink(ProductLink.Support)) }
                    }
                }
                Column(Modifier.width(width * .46f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvHeading(stringResource(R.string.library_settings_about))
                    TvCard(Modifier.focusProperties { left = systemThemeFocus }, verticalPadding = 14.dp, spacing = 6.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ProductMark(44.dp)
                            Column {
                                Text(stringResource(R.string.product_name), fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.product_version, page.version), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        checkUpdates?.let {
                            TvSetting(R.string.update_check, modifier = Modifier.padding(top = 8.dp).focusRequester(checkUpdatesFocus), action = it)
                        }
                        TvSetting(R.string.product_open_source) { onAction(ProductAction.ShowLicenses) }
                        TvSetting(R.string.local_privacy_heading) { localData = true }
                        if (ProductLink.Privacy in page.links) TvSetting(R.string.product_privacy) { onAction(ProductAction.OpenLink(ProductLink.Privacy)) }
                        TvSetting(R.string.product_terms, dividerAfter = ProductLink.Source in page.links) { onAction(ProductAction.ShowTerms) }
                        if (ProductLink.Source in page.links) TvSetting(R.string.product_source, dividerAfter = false) { onAction(ProductAction.OpenLink(ProductLink.Source)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSetting(@StringRes label: Int, dividerAfter: Boolean = true, modifier: Modifier = Modifier, action: () -> Unit) {
    TvTarget(modifier.fillMaxWidth().tvReturnFocus("settings/$label"), onClick = action) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.weight(1f)); Text("›", fontSize = 20.sp)
        }
    }
    if (dividerAfter) HorizontalDivider()
}

@Composable
private fun TvReview(page: ProductPage.Review, width: Dp, onAction: (ProductAction) -> Unit,
                     progress: ProductPage.Progress? = null, result: ProductResult? = null) {
    val file = page.packageReview
    val backFocus = remember { FocusRequester() }
    val returnFocus = LocalTvReturnFocus.current
    val restoringFocus = remember { returnFocus?.pending != null }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvHeader(R.string.product_review, { onAction(ProductAction.Back) },
            backModifier = Modifier.focusRequester(backFocus), backEnabled = progress == null) {
            if (result == null && !file.systemApp && !file.packageName.isNullOrBlank()) {
                ProductHeaderIconButton(onClick = { onAction(ProductAction.ViewOnPlayStore) },
                    enabled = progress == null && page.requestedAction == null) {
                    Icon(painterResource(R.drawable.product_play_store), stringResource(R.string.product_view_play_store), tint = Color.Unspecified)
                }
            }
        }
        val compatibilityFailure = result?.takeIf {
            it.outcome == ProductOutcome.Failed && it.problem in setOf(ProductProblem.AndroidVersion, ProductProblem.Incompatible)
        }
        if (compatibilityFailure != null) LaunchedEffect(Unit) { backFocus.requestFocus() }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(52.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PackageIcon(file, 72.dp)
                    Text(if (file.installedOnDevice || file.fileName.isBlank()) file.appLabel else file.fileName,
                        Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.headlineMedium.fontSize),
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                TvMetrics(
                    file.version, file.sizeBytes, file.minSdk, itemSpacing = 16.dp,
                    fileDate = if (file.installedOnDevice) null else
                        (file.addedAtMillis ?: file.modifiedAtMillis)?.let { localizedFileDate(it) }.orEmpty(),
                )
                if (file.installedOnDevice) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        @Composable fun fact(label: Int, value: String) {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(label), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall)
                                Text(value, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                            }
                        }
                        fact(R.string.flow_review_minimum_sdk, file.installedMinSdk?.toString().orEmpty())
                        fact(R.string.flow_review_first_installed, file.firstInstalledAtMillis?.let { localizedFileDate(it) }.orEmpty())
                        fact(R.string.flow_review_date_last_updated, file.modifiedAtMillis?.let { localizedFileDate(it) }.orEmpty())
                    }
                }
                when {
                    progress?.phase == ProductPhase.StatusUnavailable -> ProductProgress(progress, onAction, inline = true)
                    compatibilityFailure != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val label = if (file.hasMatchingInstall || file.installedOnDevice) R.string.product_reinstall_app else R.string.library_install
                        ProductButton(label, enabled = false) {}
                        CompatibilityMessage(compatibilityFailure, inline = true)
                    }
                    result != null -> ProductResultContent(result, onAction, inline = true)
                    else -> ReviewActions(page, onAction, progress,
                        initialBackFocus = backFocus.takeIf { progress == null && result == null && !restoringFocus })
                }
            }
            TvCard(Modifier.width(width * .46f).heightIn(max = 560.dp)) {
                val detailsScroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                val scrollStep = with(LocalDensity.current) { 144.dp.toPx() }
                Column(Modifier.focusProperties {
                    onExit = {
                        if (requestedFocusDirection == FocusDirection.Up && detailsScroll.canScrollBackward) {
                            cancelFocusChange()
                            scope.launch { detailsScroll.animateScrollBy(-scrollStep, tween(150)) }
                        }
                    }
                }.focusGroup().verticalScroll(detailsScroll)) {
                    val folder: (@Composable () -> Unit)? = if (file.canBrowseFileLocation) {
                        {
                            ProductHeaderIconButton(
                                onClick = { onAction(ProductAction.OpenFileLocation) },
                                enabled = progress == null && page.requestedAction == null &&
                                    (result == null || result.reviewFailure),
                                modifier = Modifier.tvReturnFocus("review-location"),
                            ) {
                                Icon(painterResource(R.drawable.library_folder), stringResource(R.string.flow_review_open_folder))
                            }
                        }
                    } else null
                    PackageDetails(file, folder, showCertificate = result?.reviewFailure != true && (!page.inspecting || file.signerFingerprints.isNotEmpty()), inspecting = page.inspecting,
                        tvReadingScroll = detailsScroll)
                }
            }
        }
    }
}

package app.pwhs.universalinstaller.presentation.product

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProductSettings(
    page: ProductPage.Settings,
    onAction: (ProductAction) -> Unit,
    onRate: () -> Unit,
    onCheckForUpdates: (() -> Unit)?,
) {
    var showLocalPrivacy by rememberSaveable { mutableStateOf(false) }
    if (showLocalPrivacy) {
        LocalAppDataDialog { showLocalPrivacy = false }
    }
    ProductColumn(scrollState = remember { ScrollState(0) }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LibraryHeading(R.string.product_settings_appearance)
            ThemeChoices(page.theme) { onAction(ProductAction.SetTheme(it)) }
        }
        SettingsGroup(contentPadding = PaddingValues(0.dp)) {
            SettingsToggleRow(R.string.product_show_installed_apps, page.showInstalledApps) {
                onAction(ProductAction.SetShowInstalledApps(it))
            }
            HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SettingsToggleRow(R.string.product_show_system_apps, page.showSystemApps) {
                onAction(ProductAction.SetShowSystemApps(it))
            }
        }
        val hasSupport = ProductLink.Support in page.links
        SettingsGroup(contentPadding = PaddingValues(0.dp)) {
            LibraryActionRow(
                R.string.product_settings_rate,
                contentInsets = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp),
                leadingIcon = { Icon(painterResource(R.drawable.product_rate_star), null, Modifier.size(22.dp)) },
                onClick = onRate,
            )
            LibraryActionRow(
                R.string.product_settings_share,
                contentInsets = PaddingValues(horizontal = 12.dp),
                leadingIcon = { Icon(Icons.Outlined.Share, null, Modifier.size(22.dp)) },
            ) { onAction(ProductAction.ShareApp) }
            LibraryActionRow(
                R.string.product_help,
                contentInsets = PaddingValues(horizontal = 12.dp),
                leadingIcon = { Icon(Icons.Outlined.Info, null, Modifier.size(22.dp)) },
            ) { onAction(ProductAction.ShowHelp) }
            LibraryActionRow(
                R.string.product_settings_feedback, external = true,
                contentInsets = PaddingValues(start = 12.dp, end = 12.dp, bottom = if (hasSupport) 0.dp else 4.dp),
                leadingIcon = { Icon(Icons.Outlined.Email, null, Modifier.size(22.dp)) },
            ) { onAction(ProductAction.EmailFeedback) }
            if (hasSupport) {
                LibraryActionRow(
                    R.string.product_support, external = true,
                    contentInsets = PaddingValues(start = 12.dp, end = 12.dp, bottom = 4.dp),
                ) { onAction(ProductAction.OpenLink(ProductLink.Support)) }
            }
        }
        AnalyticsPreference()
        Column {
            LibraryHeading(R.string.library_settings_about)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductMark(38.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.product_name), style = MaterialTheme.typography.titleMedium)
                    ProductSupportingText(stringResource(R.string.product_version, page.version))
                }
            }
            if (onCheckForUpdates != null) {
                LibraryActionRow(R.string.update_check, onClick = onCheckForUpdates)
            }
            LibraryActionRow(R.string.product_open_source) { onAction(ProductAction.ShowLicenses) }
            LibraryActionRow(R.string.local_privacy_heading) { showLocalPrivacy = true }
            if (ProductLink.Privacy in page.links) {
                LibraryActionRow(R.string.product_privacy, external = true) { onAction(ProductAction.OpenLink(ProductLink.Privacy)) }
            }
            LibraryActionRow(R.string.product_terms) { onAction(ProductAction.ShowTerms) }
            if (ProductLink.Source in page.links) {
                LibraryActionRow(R.string.product_source, external = true) { onAction(ProductAction.OpenLink(ProductLink.Source)) }
            }
        }
    }
}

@Composable
internal fun LocalAppDataDialog(onDismiss: () -> Unit) {
    val tv = LocalConfiguration.current.isTvMode()
    val scroll = rememberScrollState()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = if (tv) Modifier.widthIn(max = 740.dp).fillMaxWidth(.95f) else Modifier,
        properties = DialogProperties(usePlatformDefaultWidth = !tv),
        icon = {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        title = { Text(stringResource(R.string.local_privacy_heading)) },
        text = {
            Column(
                Modifier.then(if (tv) Modifier.productScrollbar(scroll) else Modifier).verticalScroll(scroll).tvLicenseScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LocalAppDataSection(R.string.local_privacy_saved_heading, R.string.local_privacy_saved_detail)
                LocalAppDataSection(R.string.local_privacy_access_heading, R.string.local_privacy_access_detail)
                LocalAppDataSection(R.string.local_privacy_clear_heading, R.string.local_privacy_clear_detail)
            }
        },
        confirmButton = {
            if (tv) {
                TvDialogTextButton(R.string.product_done, onClick = onDismiss)
            } else {
                ProductTextButton(onClick = onDismiss, modifier = Modifier.productFocusRing()) {
                    Text(stringResource(R.string.product_done))
                }
            }
        },
    )
}

@Composable
private fun LocalAppDataSection(@StringRes title: Int, @StringRes detail: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(title), Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall,
        )
        Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun SettingsToggleRow(@StringRes label: Int, checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: (Boolean) -> Unit) {
    val rowSpacing = if (LocalConfiguration.current.isTvMode()) 0.dp else 4.dp
    Row(
        modifier.fillMaxWidth().productFocusRing()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = rowSpacing).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun AnalyticsPreference() {
    val analytics = ProductAnalytics.get(LocalContext.current)
    if (!analytics.available) return
    val enabled by analytics.enabled.collectAsStateWithLifecycle()
    AnalyticsChoice(enabled, analytics::setEnabled)
}

@Composable
internal fun AnalyticsChoice(enabled: Boolean, onConsent: (Boolean) -> Unit) {
    var disclose by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().productFocusRing()
            .toggleable(value = enabled, role = Role.Switch) { requested ->
                if (requested) disclose = true else onConsent(false)
            }
            .heightIn(min = 56.dp).padding(horizontal = tvFocusContentInset(), vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.analytics_label), style = MaterialTheme.typography.titleSmall)
            ProductSupportingText(stringResource(R.string.analytics_optional))
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
    if (disclose && !enabled) {
        AnalyticsConsentDialog(
            onKeepOff = { disclose = false },
            onAllow = { disclose = false; onConsent(true) },
        )
    }
}

@Composable
internal fun AnalyticsConsentDialog(onKeepOff: () -> Unit, onAllow: () -> Unit) {
    ProductConfirmDialog(
        title = R.string.analytics_dialog_title,
        message = R.string.analytics_disclosure,
        confirm = R.string.analytics_allow,
        dismiss = R.string.analytics_decline,
        onDismiss = onKeepOff,
        onConfirm = onAllow,
    )
}

@Composable
private fun SettingsGroup(
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

@Composable
internal fun ThemeChoices(current: ProductTheme, systemChoiceModifier: Modifier = Modifier, onSelect: (ProductTheme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = LocalDensity.current.fontScale >= 1.4f || maxWidth < 280.dp
        Surface(shape = MaterialTheme.shapes.small, color = colors.surfaceContainerLow) {
            if (stacked) {
                Column(Modifier.fillMaxWidth().selectableGroup().padding(4.dp)) {
                    ProductTheme.entries.forEach { theme ->
                        ThemeOption(theme, current, Modifier.fillMaxWidth().then(if (theme == ProductTheme.System) systemChoiceModifier else Modifier), onSelect)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp)) {
                    ProductTheme.entries.forEach { theme ->
                        ThemeOption(theme, current, Modifier.weight(1f).then(if (theme == ProductTheme.System) systemChoiceModifier else Modifier), onSelect)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOption(theme: ProductTheme, current: ProductTheme, modifier: Modifier, onSelect: (ProductTheme) -> Unit) {
    val selected = theme == current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = if (selected) colors.surface else colors.surfaceContainerLow,
        contentColor = if (selected) colors.primary else colors.onSurfaceVariant,
        border = if (selected) BorderStroke(1.dp, colors.outlineVariant) else null,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            Modifier.productFocusRing().selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(theme) })
                .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp))
            val label = when (theme) {
                ProductTheme.System -> R.string.library_theme_system
                ProductTheme.Light -> R.string.product_theme_light
                ProductTheme.Dark -> R.string.product_theme_dark
            }
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun LibraryActionRow(
    @StringRes label: Int,
    external: Boolean = false,
    showsArrow: Boolean = true,
    contentInsets: PaddingValues = PaddingValues(0.dp),
    leadingIcon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().productFocusRing().clickable(role = Role.Button, onClick = onClick)
            .padding(contentInsets.withTvFocusContentInsets()).heightIn(min = 56.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingIcon?.invoke()
        Text(stringResource(label), Modifier.weight(1f),
            style = if (leadingIcon != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
        if (external) {
            Icon(
                painterResource(R.drawable.library_external),
                stringResource(R.string.library_external_link),
                modifier = Modifier.size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (showsArrow) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun LibraryHeading(@StringRes label: Int) {
    Text(
        stringResource(label),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
    )
}

private enum class LicenseText(val title: Int, val raw: Int) {
    Gpl(R.string.library_license_gpl, R.raw.product_gpl),
    Apache(R.string.library_license_apache, R.raw.product_apache),
}

@Composable
internal fun ProductLicenses(modifier: Modifier, onBack: () -> Unit) {
    var document by rememberSaveable { mutableStateOf<LicenseText?>(null) }
    var lastLicense by rememberSaveable { mutableStateOf(LicenseText.Gpl) }
    val selected = document
    val overviewScroll = rememberScrollState()
    val tv = LocalConfiguration.current.isTvMode()
    val readingWidth = if (tv) tvReadingColumnMaxWidth else productColumnMaxWidth
    BackHandler(enabled = selected != null) { document = null }
    ProductFrame(selected?.title ?: R.string.product_open_source, modifier, { if (selected == null) onBack() else document = null }) {
        if (selected == null) {
            ProductColumn(scrollState = overviewScroll, maxWidth = readingWidth, showScrollbar = tv) {
                val gplFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { if (tv) gplFocus.requestFocus() }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LibraryHeading(R.string.library_license_texts)
                    SettingsGroup {
                        LicenseText.entries.forEach { license ->
                            LibraryActionRow(license.title,
                                modifier = if (tv && license == lastLicense) Modifier.focusRequester(gplFocus) else Modifier,
                            ) { lastLicense = license; document = license }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().tvLicenseScroll(overviewScroll),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LibraryHeading(R.string.library_license_components)
                    LicenseCredit(R.string.library_license_product_names, R.string.library_license_product)
                    LicenseCredit(R.string.library_license_ackpine, R.string.library_license_ackpine_detail)
                    LicenseCredit(R.string.library_license_android, R.string.library_license_android_detail)
                    LicenseCredit(R.string.library_license_kotlin, R.string.library_license_kotlin_detail)
                }
            }
        } else {
            val resources = LocalResources.current
            val paragraphs by produceState<List<String>?>(null, selected, resources) {
                value = withContext(Dispatchers.IO) {
                    try {
                        resources.openRawResource(selected.raw).bufferedReader().use { reader ->
                            reader.readText().trim().split(Regex("""\n\s*\n""")).map { paragraph ->
                                paragraph.lineSequence().joinToString(" ") { it.trim() }
                            }
                        }
                    } catch (_: IOException) {
                        emptyList()
                    }
                }
            }
            val documentScroll = rememberLazyListState()
            val documentFocus = remember { FocusRequester() }
            LaunchedEffect(selected) { if (tv) documentFocus.requestFocus() }
            LazyColumn(
                state = documentScroll,
                modifier = Modifier.widthIn(max = readingWidth).fillMaxWidth()
                    .then(if (tv) Modifier.focusRequester(documentFocus).productScrollbar(documentScroll) else Modifier)
                    .tvLicenseScroll(documentScroll),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val text = paragraphs
                if (text.isNullOrEmpty()) {
                    item { ProductSupportingText(stringResource(if (text == null) R.string.product_license_loading else R.string.product_license_missing)) }
                } else {
                    items(text) { paragraph ->
                        Text(paragraph, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.tvLicenseScroll(scroll: ScrollableState): Modifier {
    if (!LocalConfiguration.current.isTvMode()) return this
    return tvReadingScrollKeys(scroll).focusable()
}

@Composable
internal fun Modifier.tvReadingScrollKeys(scroll: ScrollableState, keepDownFocusAtEnd: Boolean = false): Modifier {
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 144.dp.toPx() }
    return onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val distance = when (event.key) {
            Key.DirectionDown -> if (scroll.canScrollForward) step else 0f
            Key.DirectionUp -> if (scroll.canScrollBackward) -step else 0f
            else -> 0f
        }
        if (distance == 0f) keepDownFocusAtEnd && event.key == Key.DirectionDown else {
            scope.launch { scroll.animateScrollBy(distance, tween(150)) }
            true
        }
    }
}

@Composable
private fun LicenseCredit(@StringRes name: Int, @StringRes detail: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(name), style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content))
        ProductSupportingText(stringResource(detail))
    }
}

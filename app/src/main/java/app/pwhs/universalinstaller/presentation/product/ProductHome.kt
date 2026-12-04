package app.pwhs.universalinstaller.presentation.product

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductHome(
    onAction: (ProductAction) -> Unit,
    onRate: () -> Unit,
    modifier: Modifier = Modifier,
    recent: List<ProductFile> = emptyList(),
    feedback: String? = null,
    storage: HomeStorage = HomeStorage(),
    navigation: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
) {
    ProductFrame(R.string.family_tab_home, modifier, headingTab = ProductTab.Home, navigation = navigation, bottomBar = bottomBar, actions = {
        HomeHeaderButton(painterResource(R.drawable.product_rate_star), R.string.product_rate_us, onRate)
        HomeHeaderButton(rememberVectorPainter(Icons.Outlined.Settings), R.string.product_settings) { onAction(ProductAction.ShowSettings) }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val sideBySide = maxWidth >= 350.dp * LocalDensity.current.fontScale
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                if (feedback != null) LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                HomeStorageOverview(storage, sideBySide) { onAction(ProductAction.SelectTab(ProductTab.Apks)) }
                HomeBrowseActions(onAction, sideBySide)
                RecentDownloads(recent, storage, onAction)
            }
        }
    }
}

@Composable
private fun HomeHeaderButton(icon: Painter, @StringRes label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.productFocusRing(CircleShape)) {
        Icon(icon, stringResource(label), Modifier.size(21.dp))
    }
}

@Composable
private fun HomeBrowseActions(onAction: (ProductAction) -> Unit, sideBySide: Boolean) {
    val browseApps: @Composable (Modifier) -> Unit = { modifier ->
        Button(
            { onAction(ProductAction.SelectTab(ProductTab.Files)) },
            modifier.heightIn(min = 52.dp).productFocusRing(),
            shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp),
        ) {
            HomeIcon(R.drawable.library_apps, tintPrimary = false)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_browse_apps))
        }
    }
    val browseDirectory: @Composable (Modifier) -> Unit = { modifier ->
        val colors = MaterialTheme.colorScheme
        OutlinedButton(
            { onAction(ProductAction.BrowseDirectory) },
            modifier.heightIn(min = 52.dp).productFocusRing(),
            shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.primary),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp),
        ) {
            HomeIcon(R.drawable.library_folder)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_browse_directory))
        }
    }
    if (sideBySide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            browseApps(Modifier.weight(1f))
            browseDirectory(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            browseApps(Modifier.fillMaxWidth())
            browseDirectory(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HomeStorageOverview(storage: HomeStorage, sideBySide: Boolean, onGrantAccess: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HomeSectionTitle(R.string.home_storage)
        val installed: @Composable (Modifier) -> Unit = { modifier ->
            StorageCard(R.string.home_installed_files, R.drawable.library_apps, storage.installed, modifier)
        }
        val installers: @Composable (Modifier) -> Unit = { modifier ->
            StorageCard(R.string.home_installer_downloads, R.drawable.library_package_apk_outline, storage.installers,
                modifier, onGrantAccess = onGrantAccess.takeIf { storage.needsDeviceAccess }, showScanSpinner = true)
        }
        if (sideBySide && storage.hasDeviceScan) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                installed(Modifier.weight(1f).fillMaxHeight())
                installers(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            installed(Modifier.fillMaxWidth())
            if (storage.hasDeviceScan) installers(Modifier.fillMaxWidth())
        }
        val largest = storage.largestApp
        HomeCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    val icon = largest?.installedIcon
                    if (icon != null) Image(icon, null, Modifier.fillMaxSize())
                    else if (storage.installed?.count == 0) HomeIcon(R.drawable.library_apps)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_largest_app), style = MaterialTheme.typography.titleSmall)
                    Text(largest?.name ?: "—", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                val size = largest?.sizeBytes
                Text(if (size == null) "—" else fileSize(size), maxLines = 1,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StorageCard(
    @StringRes title: Int, @DrawableRes icon: Int, summary: StorageSummary?,
    modifier: Modifier, onGrantAccess: (() -> Unit)? = null, showScanSpinner: Boolean = false,
) {
    HomeCard(modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeIcon(icon)
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            if (summary == null) {
                if (onGrantAccess != null) {
                    TextButton(onGrantAccess, modifier = Modifier.productFocusRing(),
                        contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(stringResource(R.string.home_grant_access))
                    }
                } else if (showScanSpinner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProductAnimatedSpinner(size = 16.dp, strokeWidth = 2.dp)
                        ProductSupportingText(stringResource(R.string.home_storage_scanning))
                    }
                } else ProductSupportingText(stringResource(R.string.home_storage_loading))
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.home_storage_count, summary.count), Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(fileSize(summary.bytes), Modifier.alignByBaseline().weight(1f, fill = false),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HomeCard(modifier: Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, color = colors.background, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant), content = content)
}

@Composable
private fun HomeIcon(@DrawableRes icon: Int, tintPrimary: Boolean = true) {
    Icon(painterResource(icon), null, Modifier.size(22.dp),
        tint = if (tintPrimary) MaterialTheme.colorScheme.primary else LocalContentColor.current)
}

@Composable
private fun HomeSectionTitle(@StringRes title: Int, modifier: Modifier = Modifier) {
    Text(stringResource(title), modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun RecentDownloads(files: List<ProductFile>, storage: HomeStorage, onAction: (ProductAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val metadata = rememberFileRowMetadata(dateFirst = true)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeSectionTitle(R.string.product_recents, Modifier.weight(1f))
            if (files.isNotEmpty()) {
                TextButton({ onAction(ProductAction.SelectTab(ProductTab.Apks)) }, modifier = Modifier.productFocusRing()) {
                    Text(stringResource(R.string.product_see_all_files))
                }
            }
        }
        if (files.isEmpty()) {
            when {
                storage.needsDeviceAccess -> Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.home_downloads_allow_access), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    OutlinedButton(
                        onClick = { onAction(ProductAction.SelectTab(ProductTab.Apks)) },
                        modifier = Modifier.productFocusRing(),
                    ) { Text(stringResource(R.string.home_grant_access)) }
                }
                !storage.hasDeviceScan -> ProductSupportingText(stringResource(R.string.home_downloads_browse))
                storage.installers != null -> ProductSupportingText(stringResource(R.string.product_no_recents))
            }
        }
        for (file in files) {
            Surface(onClick = { onAction(ProductAction.OpenFile(file.id)) },
                modifier = Modifier.fillMaxWidth().productFocusRing(), color = colors.background) {
                Row(Modifier.padding(vertical = 10.dp, horizontal = 4.dp).heightIn(min = 38.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(packageFileGlyph(file.format)), null, Modifier.size(34.dp), tint = colors.primary)
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        Text(metadata.text(file.sizeBytes, file.storageDateMillis),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

package app.pwhs.universalinstaller.presentation.product

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    instructionsDismissed: Boolean = false,
) {
    ProductFrame(R.string.family_tab_home, modifier, headingTab = ProductTab.Home, navigation = navigation, bottomBar = bottomBar, actions = {
        HomeHeaderButton(painterResource(R.drawable.product_rate_star), R.string.product_rate_us, onRate)
        HomeHeaderButton(rememberVectorPainter(Icons.Outlined.Settings), R.string.product_settings) { onAction(ProductAction.ShowSettings) }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // Keep the original phone-width breakpoint, independent of the decorative panel inset.
            val sideBySide = maxWidth >= 350.dp * LocalDensity.current.fontScale
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (feedback != null) LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                Column(Modifier.fillMaxWidth()) {
                    HomeInstallIntro { onAction(ProductAction.SelectInstallerFromHome) }
                    AnimatedVisibility(
                        visible = !instructionsDismissed,
                        enter = EnterTransition.None,
                        exit = shrinkVertically(animationSpec = tween(250), shrinkTowards = Alignment.Top) +
                            fadeOut(animationSpec = tween(200)),
                    ) {
                        Column {
                            Spacer(Modifier.height(16.dp))
                            HomeInstallSteps { onAction(ProductAction.DismissHomeInstructions) }
                        }
                    }
                }
                HomeStoragePanel(storage, sideBySide, onAction)
                RecentDownloads(recent, storage, onAction)
            }
        }
    }
}

@Composable
private fun HomeInstallIntro(onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HomeInstallIllustration()
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.home_install_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.home_install_subtitle), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
        ProductOutlinedButton(
            onClick = onSelect,
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 48.dp)
                .productFocusRing(MaterialTheme.shapes.medium),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, colors.primary),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.primaryContainer.copy(alpha = 0.6f),
                contentColor = colors.primary,
            ),
        ) {
            HomeIcon(R.drawable.library_folder)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.home_select_xapk), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HomeInstallIllustration() {
    Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.home_install_illustration),
            contentDescription = null,
            modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth().fillMaxHeight(),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun HomeInstallSteps(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HomeCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HomeSectionTitle(R.string.home_how_it_works, Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp).productFocusRing(CircleShape)) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.home_hide_instructions),
                        Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val arrowTint = colors.onSurfaceVariant.copy(alpha = 0.65f)
                HomeInstallStep(1, R.drawable.library_folder, R.string.home_step_select, Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = arrowTint)
                HomeInstallStep(2, R.drawable.library_install_review, R.string.home_step_review, Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = arrowTint)
                HomeInstallStep(3, R.drawable.library_install_confirm, R.string.home_step_install, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HomeInstallStep(number: Int, @DrawableRes icon: Int, @StringRes label: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(46.dp, 40.dp)) {
            Icon(
                painterResource(icon), null, Modifier.size(34.dp).align(Alignment.BottomCenter),
                tint = lerp(colors.onSurfaceVariant, colors.background, 0.45f),
            )
            Box(
                Modifier.align(Alignment.TopEnd).size(19.dp)
                    .background(colors.background, CircleShape).padding(1.dp)
                    .background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(number.toString(), fontSize = 11.sp, lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold, color = colors.onPrimary)
            }
        }
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomeHeaderButton(icon: Painter, @StringRes label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.productFocusRing(CircleShape)) {
        Icon(icon, stringResource(label), Modifier.size(productHeaderActionIconSize))
    }
}

@Composable
private fun HomeBrowseActions(onAction: (ProductAction) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeBrowseButton(
            R.string.home_browse_apps, R.drawable.library_apps, Modifier.weight(1f),
            onClick = { onAction(ProductAction.SelectTab(ProductTab.Files)) },
        )
        HomeBrowseButton(
            R.string.home_browse_directory, R.drawable.library_folder, Modifier.weight(1f),
            onClick = { onAction(ProductAction.BrowseDirectory) },
        )
    }
}

@Composable
private fun HomeBrowseButton(
    @StringRes label: Int, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelLarge
    ProductOutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp).productFocusRing(),
        shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.primary),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.primary)
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(label), style = labelStyle, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = labelStyle.fontSize),
        )
    }
}

@Composable
private fun HomeStoragePanel(storage: HomeStorage, sideBySide: Boolean, onAction: (ProductAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("home_storage_panel"),
        shape = MaterialTheme.shapes.large,
        color = lerp(colors.surfaceContainerLow, colors.primaryContainer, 0.18f),
        contentColor = colors.onSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HomeStorageOverview(
                storage, sideBySide,
                onOpenApps = { onAction(ProductAction.SelectTab(ProductTab.Files)) },
                onOpenApks = { onAction(ProductAction.SelectTab(ProductTab.Apks)) },
            )
            HomeBrowseActions(onAction)
        }
    }
}

@Composable
private fun HomeStorageOverview(
    storage: HomeStorage, sideBySide: Boolean, onOpenApps: () -> Unit, onOpenApks: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionTitle(R.string.home_storage)
        val installed: @Composable (Modifier) -> Unit = { modifier ->
            StorageCard(R.string.home_installed_files, R.drawable.library_apps, storage.installed, modifier,
                onClick = onOpenApps)
        }
        val installers: @Composable (Modifier) -> Unit = { modifier ->
            StorageCard(R.string.home_installer_downloads, packageFileGlyph("APK"), storage.installers,
                modifier, onClick = onOpenApks, needsAccess = storage.needsDeviceAccess, showScanSpinner = true)
        }
        val showInstallerCard = storage.hasDeviceScan || storage.installers != null
        if (sideBySide && showInstallerCard) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                installers(Modifier.weight(1f).fillMaxHeight())
                installed(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            if (showInstallerCard) installers(Modifier.fillMaxWidth())
            installed(Modifier.fillMaxWidth())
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
    modifier: Modifier, onClick: () -> Unit, needsAccess: Boolean = false, showScanSpinner: Boolean = false,
) {
    HomeCard(modifier, onClick = onClick) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeIcon(icon)
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            if (summary == null) {
                if (needsAccess) {
                    ProductTextButton(onClick, modifier = Modifier.productFocusRing(),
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
private fun HomeCard(modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val border = BorderStroke(1.dp, colors.outlineVariant)
    if (onClick == null) {
        Surface(modifier, color = colors.background, shape = shape, border = border, content = content)
    } else {
        ProductActionSurface(
            onClick = onClick,
            modifier = modifier.productFocusRing(shape).semantics { role = Role.Button },
            color = colors.background,
            shape = shape,
            border = border,
            content = content,
        )
    }
}

@Composable
private fun HomeIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
}

@Composable
private fun HomeSectionTitle(@StringRes title: Int, modifier: Modifier = Modifier) {
    Text(stringResource(title), modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun RecentDownloads(files: List<ProductFile>, storage: HomeStorage, onAction: (ProductAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val metadata = rememberFileRowMetadata(dateFirst = true)
    val rowPadding = 4.dp
    val iconSize = 34.dp
    val rowGap = 12.dp
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HomeSectionTitle(if (storage.hasDeviceScan) R.string.product_recents else R.string.home_recent_selected_files,
                Modifier.weight(1f))
            if (files.isNotEmpty()) {
                ProductTextButton({ onAction(ProductAction.SelectTab(ProductTab.Apks)) }, modifier = Modifier.productFocusRing()) {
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
                    ProductOutlinedButton(
                        onClick = { onAction(ProductAction.SelectTab(ProductTab.Apks)) },
                        modifier = Modifier.productFocusRing(),
                    ) { Text(stringResource(R.string.home_grant_access)) }
                }
                !storage.hasDeviceScan -> ProductSupportingText(stringResource(R.string.home_downloads_browse))
                storage.installers != null -> ProductSupportingText(stringResource(R.string.product_no_recents))
            }
        }
        for ((index, file) in files.withIndex()) {
            if (index > 0) {
                HorizontalDivider(Modifier.padding(start = rowPadding + iconSize + rowGap), color = colors.outlineVariant)
            }
            ProductActionSurface(onClick = { onAction(ProductAction.OpenFile(file.id)) },
                modifier = Modifier.fillMaxWidth().productFocusRing(), color = colors.background) {
                Row(Modifier.padding(vertical = 10.dp, horizontal = rowPadding).heightIn(min = 38.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    Icon(painterResource(packageFileGlyph(file.format)), null, Modifier.size(iconSize), tint = colors.primary)
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        Text(metadata.text(file.sizeBytes, file.storageDateMillis),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

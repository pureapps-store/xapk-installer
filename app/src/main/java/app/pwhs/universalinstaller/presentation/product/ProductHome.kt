package app.pwhs.universalinstaller.presentation.product

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductHome(
    onAction: (ProductAction) -> Unit,
    modifier: Modifier = Modifier,
    recent: List<ProductFile> = emptyList(),
    feedback: String? = null,
    navigation: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
) {
    ProductFrame(R.string.brand_wordmark, modifier, brand = true, navigation = navigation, bottomBar = bottomBar, actions = {
        ProductHelpButton { onAction(ProductAction.ShowHelp) }
        IconButton(onClick = { onAction(ProductAction.ShowSettings) }, modifier = Modifier.productFocusRing(CircleShape)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Settings, stringResource(R.string.product_settings), Modifier.size(21.dp))
                }
            }
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 840.dp
            val enlargedText = LocalDensity.current.fontScale >= 1.5f
            Column(
                Modifier.widthIn(max = if (wide) 1080.dp else 600.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = if (wide) 40.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (feedback != null) LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                        Column(Modifier.weight(1f)) { HomeEntry(onAction) }
                        Column(Modifier.weight(1f)) { RecentFiles(recent, onAction) }
                    }
                } else if (recent.isEmpty() || enlargedText) {
                    HomeEntry(onAction)
                    RecentFiles(recent, onAction)
                } else {
                    RecentFiles(recent, onAction)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FileEntryActions(onAction)
                }
            }
        }
    }
}

@Composable
private fun HomeEntry(onAction: (ProductAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ProductHeading(stringResource(R.string.product_home_title))
        FileEntryActions(onAction)
    }
}

@Composable
private fun RecentFiles(files: List<ProductFile>, onAction: (ProductAction) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.product_recents), Modifier.weight(1f).semantics { heading() },
                style = if (files.isEmpty() || LocalDensity.current.fontScale >= 1.5f) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
            if (files.isNotEmpty()) {
                TextButton(onClick = { onAction(ProductAction.ShowFiles) }, modifier = Modifier.productFocusRing()) {
                    Text(stringResource(R.string.product_see_all_files))
                }
            }
        }
        if (files.isEmpty()) {
            ProductSupportingText(stringResource(R.string.product_no_recents))
        } else {
            files.take(3).forEach { ProductFileRow(it, onAction, showDate = true) }
        }
    }
}

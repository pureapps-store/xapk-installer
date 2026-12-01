package app.pwhs.universalinstaller.presentation.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import kotlinx.coroutines.flow.drop
import java.text.Collator

@Composable
internal fun ProductPackagePicker(
    folder: PickerFolderState,
    onBrowseDevice: () -> Unit,
    onChooseFolder: () -> Unit,
    onFolderFile: (String) -> Unit,
    onRefreshFolder: () -> Unit,
    onSearchFocus: (Boolean) -> Unit = {},
) {
    val search = rememberTextFieldState()
    var focused by remember { mutableStateOf(false) }
    val compactSearch = focused && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val term = search.text.toString().trim()
    val locale = LocalConfiguration.current.locales[0]
    val allFiles = remember(folder.files, locale) {
        val names = Collator.getInstance(locale)
        folder.files.sortedWith(compareBy(names, PickerFolderFile::name).thenBy(PickerFolderFile::id))
    }
    val matches = remember(allFiles, term) { allFiles.filter { matchesPackageQuery(it.name, it.format, term) } }
    val list = rememberLazyListState()
    val smallInsets = if (compactSearch) 4.dp else 16.dp
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.widthIn(max = if (wide) 1080.dp else 600.dp).fillMaxSize()) {
            if (wide) {
                Column(Modifier.weight(.40f).padding(start = 20.dp, end = 24.dp, top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderHeading(folder, onChooseFolder, onRefreshFolder)
                    if (!folder.failed && !folder.loading) {
                        Text(pluralStringResource(R.plurals.folder_files_shown, allFiles.size, allFiles.size),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            LazyColumn(
                state = list, modifier = Modifier.weight(if (wide) .60f else 1f).fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = smallInsets),
            ) {
                item(key = "tools") {
                    if (allFiles.isNotEmpty() || term.isNotEmpty()) {
                        PackageSearch(search, AnalyticsScreen.FOLDER) {
                            focused = it
                            onSearchFocus(it)
                        }
                    }
                    if (term.isNotEmpty() && matches.isNotEmpty()) SearchCount(matches.size)
                }
                when {
                    folder.loading -> item(key = "loading") {
                        Column(Modifier.padding(vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            ProductSupportingText(stringResource(R.string.picker_loading))
                        }
                    }
                    folder.failed -> item(key = "failed") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.picker_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.titleMedium)
                            ProductSupportingText(stringResource(R.string.picker_failed_detail))
                            ProductButton(R.string.product_retry, onClick = onRefreshFolder)
                            TextButton(onChooseFolder, modifier = Modifier.productFocusRing()) { Text(stringResource(R.string.picker_switch_folder)) }
                        }
                    }
                    folder.incomplete -> item(key = "partial") {
                        val noMatch = term.isNotEmpty() && matches.isEmpty()
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(stringResource(if (noMatch) R.string.picker_partial_empty else R.string.picker_incomplete),
                                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onBrowseDevice, modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                    Text(stringResource(R.string.product_choose_file))
                                }
                            }
                        }
                    }
                    allFiles.isEmpty() -> item(key = "empty") {
                        LibraryEmptyState(R.drawable.library_empty_folder, R.string.picker_empty, R.string.picker_empty_detail) {
                            TextButton(onBrowseDevice, modifier = Modifier.productFocusRing()) {
                                Text(stringResource(R.string.product_choose_file))
                            }
                        }
                    }
                    matches.isEmpty() -> item(key = "no-match") { SearchCount(0) }
                }
                items(matches, key = PickerFolderFile::id) { file ->
                    PackageRow(
                        name = file.name, format = file.format, size = file.sizeBytes,
                        openLabel = stringResource(R.string.product_review_file), onOpen = { onFolderFile(file.id) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FolderHeading(folder: PickerFolderState, onChooseFolder: () -> Unit, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.3f
    val name = folder.label?.takeIf(String::isNotBlank) ?: stringResource(R.string.picker_folder_fallback)
    val action = stringResource(R.string.picker_folder_action, name)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(onClick = onChooseFolder, modifier = Modifier.weight(1f).productFocusRing().semantics { contentDescription = action },
            shape = MaterialTheme.shapes.small, color = Color.Transparent) {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!large) {
                    Surface(color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, shape = MaterialTheme.shapes.small) {
                        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.library_folder), null, Modifier.size(21.dp))
                        }
                    }
                }
                Text(name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
        }
        if (!folder.loading && !folder.failed) IconButton(onRefresh, modifier = Modifier.productFocusRing(CircleShape)) {
            Icon(Icons.Outlined.Refresh, stringResource(R.string.picker_refresh))
        }
    }
}

@Composable
internal fun PackageSearch(state: TextFieldState, screen: AnalyticsScreen, onSearchFocus: (Boolean) -> Unit) {
    val analytics = ProductAnalytics.get(LocalContext.current)
    LaunchedEffect(state, screen) {
        // Ignore an existing or restored search. Observe only the transition to an active search.
        snapshotFlow { state.text.isNotBlank() }.drop(1).collect { active ->
            if (active) analytics.track(AnalyticsEvent.SEARCH_USED, screen)
        }
    }
    val focus = LocalFocusManager.current
    val currentFocus by rememberUpdatedState(onSearchFocus)
    DisposableEffect(Unit) { onDispose { currentFocus(false) } }
    val label = stringResource(R.string.picker_search)
    val hint = if (LocalDensity.current.fontScale >= 1.3f) stringResource(R.string.library_search) else label
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).onFocusChanged { currentFocus(it.isFocused) }
            .semantics { contentDescription = label },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        shape = CircleShape, lineLimits = TextFieldLineLimits.SingleLine,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerLow, unfocusedContainerColor = colors.surfaceContainerLow,
            focusedBorderColor = colors.primary, unfocusedBorderColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, showKeyboardOnFocus = false),
        onKeyboardAction = { focus.clearFocus() },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = if (state.text.isEmpty()) null else {{
            IconButton(onClick = { state.clearText() }, modifier = Modifier.productFocusRing(CircleShape)) {
                Icon(Icons.Outlined.Clear, stringResource(R.string.library_clear_search))
            }
        }},
    )
}

@Composable
internal fun SearchCount(count: Int) {
    val message = if (count == 0) stringResource(R.string.product_no_matching_files)
        else pluralStringResource(R.plurals.library_matching_files, count, count)
    Text(message, Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val packageFormats = setOf("APK", "XAPK", "APKS", "APKM")

internal fun matchesPackageQuery(name: String, format: String, term: String): Boolean {
    val extension = term.removePrefix(".").uppercase()
    return if (extension in packageFormats) format.equals(extension, ignoreCase = true)
        else name.contains(term, ignoreCase = true) || format.contains(term, ignoreCase = true)
}

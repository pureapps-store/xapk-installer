package app.pwhs.universalinstaller.presentation.product

import android.text.BidiFormatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import java.text.Collator
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

private enum class FileSort(val label: Int) {
    Recent(R.string.product_sort_recent),
    Name(R.string.product_sort_name),
    Size(R.string.product_sort_size),
}

private enum class FileTypeFilter(val format: String?) {
    All(null),
    Apk("APK"),
    Xapk("XAPK"),
}

@Composable
internal fun LibraryFeedback(message: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.productFocusRing(CircleShape)) {
                Icon(Icons.Outlined.Clear, stringResource(R.string.library_dismiss))
            }
        }
    }
}

@Composable
internal fun ProductFiles(page: ProductPage.Files, onAction: (ProductAction) -> Unit, onSearchFocus: (Boolean) -> Unit = {}) {
    val files = page.files
    val analytics = ProductAnalytics.get(LocalContext.current)
    val search = rememberTextFieldState()
    val query = search.text.toString()
    var focused by remember { mutableStateOf(false) }
    val compactSearch = focused && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var sort by rememberSaveable { mutableStateOf(FileSort.Recent) }
    var filter by rememberSaveable { mutableStateOf(FileTypeFilter.All) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val visible = remember(files, query, filter, sort, locale) {
        val term = query.trim()
        val format = filter.format
        val matching = files.filter { file ->
            (format == null || file.format.equals(format, ignoreCase = true)) &&
                matchesPackageQuery(file.name, file.format, term)
        }
        when (sort) {
            FileSort.Recent -> matching.sortedByDescending(ProductFile::storageDateMillis)
            FileSort.Name -> {
                val collator = Collator.getInstance(locale)
                matching.sortedWith { a, b -> collator.compare(a.name, b.name) }
            }
            FileSort.Size -> matching.sortedByDescending { it.sizeBytes ?: -1L }
        }
    }
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp && files.isNotEmpty()
        val selected = visible.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()
        Row(Modifier.widthIn(max = if (wide) 1080.dp else 600.dp).fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = if (compactSearch) 4.dp else 16.dp),
            ) {
                page.feedback?.let { feedback ->
                    item(key = "feedback") {
                        Box(Modifier.padding(bottom = 16.dp)) {
                            LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                        }
                    }
                }
                if (!compactSearch && page.deviceAccess == DeviceAccess.NeedsPermission) {
                    item(key = "device-permission") { DeviceAccessPrompt(onAction) }
                }
                if (files.isEmpty() && page.deviceAccess != DeviceAccess.Loading) {
                    item(key = "empty") {
                        LibraryEmptyState(
                            R.drawable.library_empty_folder,
                            if (page.deviceAccess == DeviceAccess.Ready) R.string.device_access_empty else R.string.library_no_recent_files,
                            R.string.library_empty_files,
                        )
                    }
                } else if (files.isNotEmpty()) {
                    item(key = "tools") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                PackageSearch(search, AnalyticsScreen.FILES) {
                                    focused = it
                                    onSearchFocus(it)
                                }
                            }
                            if (!compactSearch) Box(Modifier.padding(start = 4.dp, bottom = 8.dp)) {
                                FileOptionsMenu(filter, sort, onFilter = { filter = it }, onSort = { selected ->
                                    if (selected != sort) analytics.track(AnalyticsEvent.SORT_CHANGED, AnalyticsScreen.FILES)
                                    sort = selected
                                })
                            }
                        }
                        if (query.isNotBlank() || filter != FileTypeFilter.All) SearchCount(visible.size)
                    }
                    items(visible, key = ProductFile::id) { file ->
                        ProductFileRow(file, onAction, showDate = true,
                            onClick = if (wide) ({ selectedId = file.id }) else null,
                            selected = wide && file.id == selected?.id,
                            inFilesPage = true,
                        )
                    }
                }
            }
            if (wide && selected != null) {
                VerticalDivider()
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    val showGlyph = LocalDensity.current.fontScale < 1.3f
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (showGlyph) FileGlyph(selected.format, installedIcon = selected.installedIcon)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(selected.name, style = MaterialTheme.typography.headlineMedium)
                                ProductSupportingText(fileMetadata(selected.format, selected.sizeBytes, fileStorageDate(selected), includeFormat = false))
                            }
                        }
                    }
                    if (!selected.available) ProductSupportingText(stringResource(R.string.product_file_unavailable))
                    ProductButton(if (selected.available) R.string.product_review_file else R.string.library_find_file) {
                        onAction(ProductAction.OpenFile(selected.id))
                    }
                    if (!selected.discovered) Column {
                        HorizontalDivider()
                        if (selected.available) {
                            LibraryActionRow(R.string.product_share_original) { onAction(ProductAction.ShareFile(selected.id)) }
                            LibraryActionRow(R.string.product_export_copy) { onAction(ProductAction.ExportFile(selected.id)) }
                        }
                        if (!selected.listedOnDevice) {
                            LibraryActionRow(R.string.product_remove_from_list, showsArrow = false) {
                                onAction(ProductAction.RemoveFile(selected.id))
                            }
                        }
                    }
                }
            } else if (wide) {
                // Keep the search field in place when the current filter has no matches.
                Spacer(Modifier.weight(1f))
            }
        }
        if (page.deviceAccess == DeviceAccess.Loading) {
            val loadingLabel = stringResource(R.string.device_access_loading)
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 2.dp,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(12.dp).size(32.dp).semantics {
                        contentDescription = loadingLabel
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
        }
    }
}

@Composable
private fun FileOptionsMenu(
    filter: FileTypeFilter,
    sort: FileSort,
    onFilter: (FileTypeFilter) -> Unit,
    onSort: (FileSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val allFiles = stringResource(R.string.library_filter_all_files)
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.productFocusRing(CircleShape)) {
            Icon(
                painterResource(R.drawable.library_sort),
                stringResource(R.string.library_file_options, filter.format ?: allFiles, stringResource(sort.label)),
            )
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            FileTypeFilter.entries.forEach { option ->
                FileOptionItem(option.format ?: allFiles, selected = option == filter) {
                    expanded = false
                    onFilter(option)
                }
            }
            HorizontalDivider()
            FileSort.entries.forEach { option ->
                FileOptionItem(stringResource(option.label), selected = option == sort) {
                    expanded = false
                    onSort(option)
                }
            }
        }
    }
}

@Composable
private fun FileOptionItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = if (selected) {{ Icon(Icons.Outlined.Check, null) }} else null,
        modifier = Modifier.productFocusRing().semantics { this.selected = selected },
        onClick = onClick,
    )
}

@DrawableRes
internal fun packageFileGlyph(format: String): Int = when (format) {
    "APK" -> R.drawable.library_package_apk
    "XAPK" -> R.drawable.library_package_xpk
    "APKS", "APKM", "APK SET" -> R.drawable.library_package_bundle
    else -> R.drawable.library_package_file
}

@Composable
private fun FileGlyph(format: String, selected: Boolean = false, installedIcon: ImageBitmap? = null) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        if (installedIcon != null) {
            Image(installedIcon, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Icon(painterResource(packageFileGlyph(format)), null, Modifier.size(32.dp, 36.dp), tint = colors.tertiary)
        }
        if (selected) {
            Icon(Icons.Outlined.Check, null,
                Modifier.align(Alignment.BottomEnd).size(18.dp).background(colors.primary, CircleShape).padding(2.dp),
                tint = colors.onPrimary)
        }
    }
}

@Composable
internal fun ProductFileRow(
    file: ProductFile,
    onAction: (ProductAction) -> Unit,
    showDate: Boolean,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    inFilesPage: Boolean = false,
) {
    val actionLabel = stringResource(if (file.available) R.string.product_review_file else R.string.library_find_file)
    PackageRow(
        name = file.name, format = file.format, size = file.sizeBytes, available = file.available,
        date = if (inFilesPage) fileStorageDate(file)
            else if (showDate && !file.discovered) shortSelectionDate(file.selectedAtMillis) else null,
        source = file.sourceLabel.takeUnless { inFilesPage },
        includeFormat = !inFilesPage,
        installedIcon = file.installedIcon,
        selected = if (onClick == null) null else selected,
        openLabel = actionLabel, onOpen = onClick ?: { onAction(ProductAction.OpenFile(file.id)) },
        trailingContent = when {
            inFilesPage -> {{ FileInstallButton(file, onAction) }}
            onClick == null && !file.discovered -> {{ showName -> FileMenu(file, onAction, showName) }}
            else -> null
        },
    )
}

/** Keep the prefix and distinguishing suffix readable. Accessibility services receive the complete filename. */
@Composable
internal fun PackageFilename(name: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val prefix = remember(name, style, constraints.maxWidth, measurer) {
            val layout = measurer.measure(name, style, maxLines = 2, constraints = Constraints(maxWidth = constraints.maxWidth))
            if (layout.hasVisualOverflow) name.substring(0, layout.getLineEnd(0, visibleEnd = true)).trimEnd() else null
        }
        if (prefix != null) {
            Column(Modifier.clearAndSetSemantics { text = AnnotatedString(name) }) {
                Text(prefix, style = style, maxLines = 1, softWrap = false)
                Text(name, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.StartEllipsis)
            }
        } else Text(name, style = style)
    }
}

@Composable
internal fun PackageRow(
    name: String, format: String, size: Long?, openLabel: String, onOpen: () -> Unit,
    available: Boolean = true, date: String? = null, source: String? = null, selected: Boolean? = null,
    includeFormat: Boolean = true, installedIcon: ImageBitmap? = null,
    trailingContent: (@Composable (showName: () -> Unit) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val showGlyph = LocalDensity.current.fontScale < 1.3f
    var showName by rememberSaveable(name) { mutableStateOf(false) }
    val preview = stringResource(R.string.library_show_filename)
    val metadata = fileMetadata(format, size, source ?: date, includeFormat)
    Row(
        Modifier.fillMaxWidth().then(if (selected == true) Modifier.background(colors.primaryContainer, MaterialTheme.shapes.small) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).productFocusRing().combinedClickable(
                role = if (selected == null) Role.Button else Role.RadioButton,
                onClickLabel = openLabel, onClick = onOpen, onLongClickLabel = preview, onLongClick = { showName = true },
            ).then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
                .heightIn(min = 76.dp).padding(horizontal = if (selected != null) 10.dp else 0.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showGlyph) FileGlyph(format, selected == true, installedIcon)
            else if (selected == true) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PackageFilename(name, Modifier.fillMaxWidth())
                Text(metadata, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (!available) Text(stringResource(R.string.product_file_unavailable),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            }
        }
        trailingContent?.invoke { showName = true }
    }
    if (showName) {
        AlertDialog(onDismissRequest = { showName = false }, modifier = Modifier.padding(horizontal = 12.dp),
            title = { Text(stringResource(R.string.product_file_name)) },
            text = { SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            } },
            confirmButton = { TextButton(onClick = { showName = false }, modifier = Modifier.productFocusRing()) {
                Text(stringResource(R.string.product_done))
            } })
    }
}

@Composable
private fun FileInstallButton(file: ProductFile, onAction: (ProductAction) -> Unit) {
    val label = when {
        !file.available -> R.string.library_find_file
        file.installed -> R.string.library_uninstall
        else -> R.string.library_install
    }
    TextButton(
        onClick = {
            onAction(when {
                !file.available -> ProductAction.OpenFile(file.id)
                file.installed -> ProductAction.UninstallFile(file.id)
                else -> ProductAction.InstallFile(file.id)
            })
        },
        modifier = Modifier.productFocusRing(),
    ) {
        Text(stringResource(label))
    }
}

@Composable
private fun FileMenu(
    file: ProductFile,
    onAction: (ProductAction) -> Unit,
    showName: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.productFocusRing(CircleShape)) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.product_file_actions, file.name))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(modifier = Modifier.productFocusRing(), text = { Text(stringResource(R.string.library_show_filename)) }, onClick = {
                expanded = false
                showName()
            })
            if (file.available && !file.discovered) {
                DropdownMenuItem(modifier = Modifier.productFocusRing(), text = { Text(stringResource(R.string.product_share_original)) }, onClick = {
                    expanded = false
                    onAction(ProductAction.ShareFile(file.id))
                })
                DropdownMenuItem(modifier = Modifier.productFocusRing(), text = { Text(stringResource(R.string.product_export_copy)) }, onClick = {
                    expanded = false
                    onAction(ProductAction.ExportFile(file.id))
                })
            }
            if (!file.discovered && !file.listedOnDevice) {
                DropdownMenuItem(modifier = Modifier.productFocusRing(), text = { Text(stringResource(R.string.product_remove_from_list)) }, onClick = {
                    expanded = false
                    onAction(ProductAction.RemoveFile(file.id))
                })
            }
        }
    }
}

@Composable
private fun shortSelectionDate(time: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(time, locale) { DateFormat.getDateInstance(DateFormat.SHORT, locale).format(Date(time)) }
}

@Composable
private fun fileStorageDate(file: ProductFile): String {
    val time = file.storageDateMillis ?: return stringResource(R.string.library_file_date_unknown)
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(time, locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(time)) }
    val label = if (file.addedAtMillis != null) R.string.library_file_date_added else R.string.library_file_date_modified
    return stringResource(label, date)
}

@Composable
private fun fileMetadata(format: String, bytes: Long?, detail: String?, includeFormat: Boolean): String {
    val bidi = BidiFormatter.getInstance()
    val size = bidi.unicodeWrap(bytes?.let { fileSize(it) } ?: stringResource(R.string.picker_size_unknown))
    if (!includeFormat) {
        return if (detail.isNullOrBlank()) size
        else stringResource(R.string.product_file_meta, size, bidi.unicodeWrap(detail))
    }
    val mark = bidi.unicodeWrap(if (format == "APK SET") stringResource(R.string.flow_apk_set) else format)
    if (detail.isNullOrBlank()) return stringResource(R.string.product_file_meta, mark, size)
    return stringResource(R.string.library_file_summary, mark, size, bidi.unicodeWrap(detail))
}

@Composable
internal fun HistoryMenu(hasEntries: Boolean, onAction: (ProductAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    if (!hasEntries) return
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.productFocusRing(CircleShape)) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.library_history_options))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(modifier = Modifier.productFocusRing(), text = { Text(stringResource(R.string.product_clear_history)) }, onClick = {
                expanded = false
                confirm = true
            })
        }
    }
    if (confirm) {
        ProductConfirmDialog(
            title = R.string.product_clear_history_title,
            message = R.string.product_clear_history_detail,
            confirm = R.string.product_clear_history,
            destructive = true,
            onDismiss = { confirm = false },
            onConfirm = {
                confirm = false
                onAction(ProductAction.ClearHistory)
            },
        )
    }
}

@Composable
internal fun ProductHistory(entries: List<ProductHistoryEntry>, onAction: (ProductAction) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = TimeZone.getDefault()
    val days = remember(entries, locale, zone) {
        val formatter = DateFormat.getDateInstance(DateFormat.LONG, locale).apply { timeZone = zone }
        entries.groupBy { formatter.format(Date(it.endedAtMillis)) }
    }
    val clock = android.text.format.DateFormat.getTimeFormat(LocalContext.current)
    val stackedTime = LocalDensity.current.fontScale >= 1.3f
    LazyColumn(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        if (entries.isEmpty()) {
            item { LibraryEmptyState(R.drawable.library_empty_history, R.string.library_no_installation_records, R.string.library_empty_history) }
        }
        days.forEach { (day, records) ->
            item(key = "day-$day") {
                Column(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(day, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    HorizontalDivider()
                }
            }
            items(records, key = ProductHistoryEntry::id) { entry ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ResultIcon(entry.outcome, size = 34.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val supporting = MaterialTheme.colorScheme.onSurfaceVariant
                        val time = clock.format(Date(entry.endedAtMillis))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(entry.appLabel, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (!stackedTime) Text(time, style = MaterialTheme.typography.bodySmall, color = supporting)
                        }
                        val source = entry.fileName ?: entry.version?.let { stringResource(R.string.product_version, it) }
                        source?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = supporting) }
                        Text(stringResource(entry.problem?.takeIf { entry.outcome == ProductOutcome.Failed }?.title() ?: entry.outcome.label()), modifier = Modifier.padding(top = 3.dp),
                            style = MaterialTheme.typography.labelLarge)
                        if (stackedTime) Text(time, style = MaterialTheme.typography.bodySmall, color = supporting)
                        if (entry.outcome == ProductOutcome.Failed && entry.problem == ProductProblem.LegacyBlocked) {
                            TextButton(onClick = { onAction(ProductAction.OpenHistorySecuritySettings(entry.id)) },
                                modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                Text(stringResource(R.string.flow_security_settings))
                            }
                        }
                        if (entry.canRetry && entry.outcome != ProductOutcome.Unknown) {
                            TextButton(onClick = { onAction(ProductAction.Retry(entry.id)) },
                                modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                Text(stringResource(if (entry.outcome == ProductOutcome.Canceled) R.string.library_review_again else R.string.product_retry))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LibraryEmptyState(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes description: Int,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val showArt = LocalDensity.current.fontScale < 1.5f
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (showArt) 28.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showArt) {
            Icon(painterResource(icon), null, Modifier.padding(bottom = 4.dp).size(68.dp, 54.dp), tint = colors.tertiary)
        }
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center)
        Text(stringResource(description), Modifier.widthIn(max = 320.dp), style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

package app.pwhs.universalinstaller.presentation.product

import android.content.Context
import android.text.BidiFormatter
import android.text.format.Formatter
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import java.text.Collator
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

private enum class AppsListContent { Empty, NoMatches, Package }

private val fileGlyphSize = 42.dp
private val fileRowGap = 12.dp
private val fileSelectionIconSize = 20.dp
private val fileActionGap = 8.dp
private val fileActionHorizontalPadding = 12.dp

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
internal fun ProductFiles(
    page: ProductPage.Files,
    onAction: (ProductAction) -> Unit,
    modifier: Modifier,
    navigation: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    onSearchFocus: (Boolean) -> Unit,
    search: TextFieldState,
    searchOpen: Boolean,
    onSearchOpenChange: (Boolean) -> Unit,
    listState: LazyListState,
) {
    var filtersOpen by remember { mutableStateOf(false) }
    var requestSearchFocus by remember { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(FileSort.Recent) }
    val archivesTab = page.tab == ProductTab.Apks
    val filter = page.typeFilter
    val optionsApplied = filter != FileTypeFilter.All || sort != FileSort.Recent
    val filterOptions = remember(page.files, archivesTab) {
        if (archivesTab) {
            val formats = page.files.asSequence().map { it.format.uppercase() }.toSet()
            FileTypeFilter.entries.filter { it.format == null || it.format in formats }
        } else emptyList()
    }
    val focus = LocalFocusManager.current
    val analytics = ProductAnalytics.get(LocalContext.current)
    val showSearch = searchOpen && !page.showPermissionSetup
    val hasFiles = page.files.isNotEmpty()

    LaunchedEffect(page.showsLoadingIndicator) {
        if (page.showsLoadingIndicator) {
            filtersOpen = false
            focus.clearFocus(force = true)
            listState.stopScroll(MutatePriority.PreventUserInput)
        }
    }

    fun closeSearch() {
        onSearchOpenChange(false)
        requestSearchFocus = false
        focus.clearFocus()
        search.clearText()
    }

    LaunchedEffect(showSearch, search, listState) {
        if (showSearch) {
            snapshotFlow { search.text.toString().trim() }.drop(1).collect {
                listState.requestScrollToItem(0)
            }
        }
    }

    ProductFrame(
        R.string.product_library, modifier, navigation = navigation, bottomBar = bottomBar,
        avoidKeyboard = !page.showPermissionSetup, headingTab = ProductTab.Files, showHeaderDivider = false,
        headerContent = if (showSearch) {{
            PackageSearchHeader(
                search, AnalyticsScreen.FILES,
                requestFocus = requestSearchFocus,
                labelResource = if (archivesTab) R.string.picker_search else R.string.library_search_by_name,
                onClose = ::closeSearch,
            ) { focused ->
                if (focused) requestSearchFocus = false
                onSearchFocus(focused)
            }
        }} else null,
        actions = {
            if (!page.showPermissionSetup) {
                if (page.manualFileSelection && hasFiles) {
                    ProductHeaderIconButton(onClick = { onAction(ProductAction.ChooseFile) }, enabled = !page.loading) {
                        Icon(painterResource(R.drawable.library_folder), stringResource(R.string.product_choose_file),
                            Modifier.size(productHeaderActionIconSize))
                    }
                }
                val defaultColors = IconButtonDefaults.iconButtonColors()
                val activeColors = defaultColors.copy(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                IconButton(
                    onClick = {
                        filtersOpen = false
                        // Starting a search here replaces the other tab's search and query.
                        search.clearText()
                        onSearchOpenChange(true)
                        requestSearchFocus = true
                        listState.requestScrollToItem(0)
                    },
                    enabled = !page.loading && hasFiles,
                    modifier = Modifier.productFocusRing(CircleShape).semantics { selected = false },
                ) {
                    Icon(Icons.Outlined.Search, stringResource(R.string.library_search), Modifier.size(productHeaderActionIconSize))
                }
                IconButton(
                    onClick = { onAction(ProductAction.RefreshDeviceFiles) },
                    enabled = !page.loading,
                    modifier = Modifier.productFocusRing(CircleShape),
                ) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.device_access_refresh), Modifier.size(productHeaderActionIconSize))
                }
                Box {
                    IconButton(
                        onClick = {
                            requestSearchFocus = false
                            focus.clearFocus()
                            filtersOpen = !filtersOpen
                        },
                        enabled = !page.loading && (hasFiles || optionsApplied),
                        colors = if (filtersOpen || optionsApplied) activeColors else defaultColors,
                        modifier = Modifier.productFocusRing(CircleShape).semantics { selected = filtersOpen || optionsApplied },
                    ) {
                        val sortLabel = stringResource(sort.label)
                        val description = if (archivesTab) stringResource(R.string.library_file_options,
                            filter.format ?: stringResource(R.string.library_filter_all_files), sortLabel)
                        else stringResource(R.string.library_app_sort_options, sortLabel)
                        Icon(painterResource(R.drawable.library_sort), description, Modifier.size(productHeaderActionIconSize))
                    }
                    FileOptionsMenu(
                        expanded = filtersOpen && !page.loading,
                        onDismiss = { filtersOpen = false },
                        options = filterOptions,
                        filter = filter,
                        sort = sort,
                        onFilter = {
                            onAction(ProductAction.SetFileTypeFilter(it))
                            listState.requestScrollToItem(0)
                        },
                        onSort = {
                            if (it != sort) analytics.track(AnalyticsEvent.SORT_CHANGED, AnalyticsScreen.FILES)
                            sort = it
                            listState.requestScrollToItem(0)
                        },
                    )
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            LibraryTabs(page.tab) { next ->
                focus.clearFocus(force = true)
                onSearchFocus(false)
                listState.requestScrollToItem(0)
                onAction(ProductAction.SelectTab(next))
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                if (page.showPermissionSetup) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        ProductColumn { AppsPermissions(page, onAction) }
                    }
                } else if (page.showsLoadingIndicator && page.initialScanInProgress) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppsRefreshIndicator(Modifier, initialScan = true)
                    }
                } else {
                    AppsFileList(
                        page, search = search, listState = listState, showSearch = showSearch, sort = sort, filter = filter,
                        onAction = { action ->
                            if (showSearch && action is ProductAction.OpenFile) focus.clearFocus()
                            onAction(action)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryTabs(selected: ProductTab, onSelect: (ProductTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = if (maxWidth >= 840.dp) 1080.dp else 600.dp
        Column(Modifier.widthIn(max = width).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                for (tab in listOf(ProductTab.Apks, ProductTab.Files)) {
                    val active = tab == selected
                    val tint = if (active) colors.primary else colors.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).productFocusRing().selectable(
                            selected = active, role = Role.Tab, onClick = { if (!active) onSelect(tab) },
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                painterResource(if (tab == ProductTab.Apks) packageFileGlyph("APK") else R.drawable.library_apps),
                                contentDescription = null, modifier = Modifier.size(24.dp), tint = tint,
                            )
                            Text(stringResource(tab.title), style = MaterialTheme.typography.titleMedium, color = tint)
                        }
                        Box(Modifier.fillMaxWidth().height(2.dp).background(
                            if (active) colors.primary else Color.Transparent,
                        ))
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@Composable
private fun AppsFileList(
    page: ProductPage.Files,
    onAction: (ProductAction) -> Unit,
    search: TextFieldState,
    listState: LazyListState,
    showSearch: Boolean,
    sort: FileSort,
    filter: FileTypeFilter,
) {
    val files = page.files
    val query = if (showSearch) search.text.toString() else ""
    val listInset = 16.dp
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletionTarget by remember { mutableStateOf<ProductFile?>(null) }
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val metadata = rememberFileRowMetadata(dateFirst = true)
    val actionLabelWidth = fileActionLabelWidth()
    val sorted = remember(files, sort, locale, page.tab) {
        val displayName: (ProductFile) -> String = if (page.tab == ProductTab.Apks) ProductFile::name else ProductFile::appsDisplayName
        when (sort) {
            FileSort.Recent -> {
                if (page.tab == ProductTab.Files) files.sortedByDescending(ProductFile::storageDateMillis)
                else files.sortedWith(newestPackageFirst)
            }
            FileSort.Name -> files.sortedWith(compareBy(Collator.getInstance(locale), displayName))
            FileSort.Size -> files.sortedByDescending { it.sizeBytes ?: -1L }
            FileSort.Type -> files.sortedWith(compareBy(ProductFile::format)
                .thenBy(Collator.getInstance(locale), displayName))
        }
    }
    val visible = remember(sorted, query, filter) {
        val term = query.trim()
        val format = filter.format
        if (term.isEmpty() && format == null) sorted else sorted.filter { file ->
            (format == null || file.format.equals(format, ignoreCase = true)) &&
                (term.isEmpty() || matchesPackageQuery(file.appsDisplayName, file.format, term) ||
                    matchesPackageQuery(file.name, file.format, term) ||
                    (file.installedOnly && file.packageName?.contains(term, ignoreCase = true) == true))
        }
    }
    val showEmptyLibrary = files.isEmpty() && !page.loading && filter == FileTypeFilter.All
    val showNoMatches = (query.isNotBlank() || filter != FileTypeFilter.All) &&
        visible.isEmpty() && !page.loading && !showEmptyLibrary
    val centerEmptyState = showEmptyLibrary || showNoMatches
    val emptyStateInset = if (centerEmptyState && !showSearch) listInset else 0.dp
    val firstFileId = visible.firstOrNull()?.id
    var previousFirstId by rememberSaveable { mutableStateOf<String?>(null) }
    if (previousFirstId != firstFileId) {
        // A scan can insert rows above the first item Compose would otherwise anchor.
        SideEffect {
            if (previousFirstId != null && firstFileId != null &&
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            ) listState.requestScrollToItem(0)
            previousFirstId = firstFileId
        }
    }
    var shownRefreshes by rememberSaveable { mutableIntStateOf(page.completedDeviceRefreshes) }
    LaunchedEffect(page.completedDeviceRefreshes) {
        if (page.completedDeviceRefreshes != shownRefreshes) {
            if (page.completedDeviceRefreshes != 0) listState.requestScrollToItem(0)
            shownRefreshes = page.completedDeviceRefreshes
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp && files.isNotEmpty()
        val selected = visible.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()
        val controlsWidth = if (wide && selected == null) 0.5f else 1f
        Row(Modifier.widthIn(max = if (wide) 1080.dp else 600.dp).fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                page.feedback?.let { feedback ->
                    Box(Modifier.fillMaxWidth(controlsWidth).padding(start = 20.dp, top = listInset, end = 20.dp)) {
                        LibraryFeedback(feedback) { onAction(ProductAction.DismissFeedback) }
                    }
                }
                LazyColumn(
                    state = listState,
                    userScrollEnabled = !page.showsLoadingIndicator,
                    modifier = Modifier.fillMaxWidth().weight(1f).productScrollbar(listState),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp, top = emptyStateInset,
                        bottom = if (centerEmptyState) emptyStateInset else listInset,
                    ),
                    verticalArrangement = if (centerEmptyState) Arrangement.Center else Arrangement.Top,
                    horizontalAlignment = if (centerEmptyState) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    if (showEmptyLibrary) {
                        item(key = "empty", contentType = AppsListContent.Empty) {
                            LibraryEmptyState(
                                R.drawable.library_empty_folder,
                                when {
                                    page.installedAppsHidden -> R.string.library_installed_apps_hidden
                                    page.tab == ProductTab.Files -> R.string.library_no_installed_apps
                                    page.deviceAccess == DeviceAccess.Ready -> R.string.device_access_empty
                                    else -> R.string.library_no_recent_files
                                },
                                when {
                                    page.installedAppsHidden -> R.string.library_show_installed_apps_hint
                                    page.tab == ProductTab.Files -> R.string.library_no_installed_apps_hint
                                    else -> R.string.library_empty_files
                                },
                                action = if (page.manualFileSelection) {{
                                    ProductButton(R.string.product_choose_file, Modifier.widthIn(max = 240.dp)) {
                                        onAction(ProductAction.ChooseFile)
                                    }
                                }} else null,
                            )
                        }
                    } else {
                        if (showNoMatches) {
                            item(key = "no-match", contentType = AppsListContent.NoMatches) { NoMatchingFiles() }
                        }
                        items(visible, key = ProductFile::id, contentType = { AppsListContent.Package }) { file ->
                            ProductFileRow(file, onAction, showDate = true,
                                onClick = if (wide) ({ selectedId = file.id }) else null,
                                selected = wide && file.id == selected?.id,
                                actionLabelWidth = actionLabelWidth,
                                archivesTab = page.tab == ProductTab.Apks,
                                dividerEndInset = 0.dp,
                                formattedMetadata = metadata.text(file.sizeBytes, file.storageDateMillis),
                                onDelete = if (file.available && !file.installedOnly) ({ deletionTarget = file }) else null,
                            )
                        }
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
                            if (showGlyph) {
                                val icon = if (page.tab == ProductTab.Apks) selected.archivesTabIcon
                                    else selected.installedIcon
                                FileGlyph(selected.format, installedIcon = icon)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(selected.appsDisplayName, style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    metadata.text(selected.sizeBytes, selected.storageDateMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.packageMetadataColor,
                                )
                            }
                        }
                    }
                    if (!selected.available) ProductSupportingText(stringResource(R.string.product_file_unavailable))
                    val actionLabel = when {
                        selected.installedOnly -> R.string.product_review
                        selected.available -> R.string.product_review_file
                        else -> R.string.library_find_file
                    }
                    ProductButton(actionLabel) {
                        onAction(ProductAction.OpenFile(selected.id))
                    }
                    val canExport = selected.canShare && !selected.discovered
                    val canRemove = !selected.discovered && !selected.installedOnly && !selected.listedOnDevice
                    if (canExport || canRemove) Column {
                        HorizontalDivider()
                        if (canExport) {
                            LibraryActionRow(R.string.product_export_copy) { onAction(ProductAction.ExportFile(selected.id)) }
                        }
                        if (canRemove) {
                            LibraryActionRow(R.string.product_remove_from_list, showsArrow = false) {
                                onAction(ProductAction.RemoveFile(selected.id))
                            }
                        }
                    }
                }
            }
        }
        if (page.showsLoadingIndicator) {
            AppsRefreshIndicator(Modifier.align(Alignment.Center), initialScan = false)
        }
    }
    deletionTarget?.takeUnless { page.showsLoadingIndicator }?.let { file ->
        val name = BidiFormatter.getInstance(locale).unicodeWrap(file.name)
        val dismiss = { deletionTarget = null }
        AlertDialog(
            onDismissRequest = dismiss,
            title = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Delete, contentDescription = null,
                        modifier = Modifier.size(24.dp).testTag("package_delete_dialog_icon"),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(stringResource(R.string.library_delete_file_title), Modifier.semantics { heading() })
                }
            },
            text = { Text(stringResource(R.string.library_delete_file_detail, name)) },
            dismissButton = {
                ProductTextButton(onClick = dismiss) { Text(stringResource(R.string.product_cancel)) }
            },
            confirmButton = {
                ProductTextButton(
                    onClick = {
                        dismiss()
                        onAction(ProductAction.DeleteFile(file.id, file.sizeBytes, file.modifiedAtMillis))
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.library_delete_file_confirm)) }
            },
        )
    }
}

@Composable
internal fun Modifier.productScrollbar(scroll: ScrollableState): Modifier {
    val scrolling = scroll.isScrollInProgress
    val opacity = animateFloatAsState(
        targetValue = if (scrolling) 1f else 0f,
        animationSpec = if (scrolling) snap() else tween(durationMillis = 180, delayMillis = 450),
        label = "Vertical scrollbar",
    )
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    return drawWithCache {
        val inset = 4.dp.toPx()
        val trackHeight = size.height - 2 * inset
        val thumbWidth = 3.dp.toPx()
        val minThumbHeight = 24.dp.toPx().coerceAtMost(trackHeight)
        val left = if (layoutDirection == LayoutDirection.Rtl) inset else size.width - inset - thumbWidth
        val corners = CornerRadius(thumbWidth / 2)
        onDrawWithContent {
            drawContent()
            val alpha = opacity.value
            if (alpha == 0f || trackHeight <= 0f) return@onDrawWithContent
            // Compose versions supporting Lollipop expose scroll position directly.
            val (content, viewport, offset) = when (scroll) {
                is ScrollState -> Triple(
                    scroll.maxValue.toLong() + scroll.viewportSize,
                    scroll.viewportSize, scroll.value.toLong(),
                )
                is LazyListState -> {
                    val info = scroll.layoutInfo
                    val visible = info.visibleItemsInfo
                    if (visible.isEmpty()) return@onDrawWithContent
                    val average = visible.map { it.size }.average() + info.mainAxisItemSpacing
                    Triple((average * info.totalItemsCount).toLong(),
                        info.viewportEndOffset - info.viewportStartOffset,
                        (average * scroll.firstVisibleItemIndex + scroll.firstVisibleItemScrollOffset).toLong())
                }
                else -> return@onDrawWithContent
            }
            if (viewport <= 0 || content <= viewport || content >= Int.MAX_VALUE) return@onDrawWithContent
            val thumbHeight = (trackHeight * (viewport.toFloat() / content)).coerceIn(minThumbHeight, trackHeight)
            val position = when {
                !scroll.canScrollBackward -> 0f
                !scroll.canScrollForward -> 1f
                else -> (offset.toFloat() / (content - viewport)).coerceIn(0f, 1f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(left, inset + (trackHeight - thumbHeight) * position),
                size = Size(thumbWidth, thumbHeight),
                cornerRadius = corners,
                alpha = alpha * 0.65f,
            )
        }
    }
}

@Composable
internal fun AppsPermissions(
    page: ProductPage.Files,
    onAction: (ProductAction) -> Unit,
    entryButtonModifier: Modifier = Modifier,
    actionButtonModifier: (ProductAction) -> Modifier = { Modifier },
    sideBySide: Boolean = false,
) {
    val showFileAccess = page.deviceAccess != DeviceAccess.Unavailable
    val filesDescription = stringResource(R.string.device_access_explanation)
    val installDescription = stringResource(R.string.install_access_explanation)
    val cardPadding = 16.dp
    val checkGap = 12.dp
    val fileAccess: @Composable (Modifier) -> Unit = { modifier ->
        AppsPermissionOption(
            R.string.device_access_title, filesDescription, R.string.device_access_grant,
            cardPadding, checkGap, granted = !page.needsPermissions, modifier = modifier,
            buttonModifier = actionButtonModifier(ProductAction.RequestDeviceAccess)
                .then(if (page.needsPermissions) entryButtonModifier else Modifier),
            onGrant = { onAction(ProductAction.RequestDeviceAccess) },
        )
    }
    val installAccess: @Composable (Modifier) -> Unit = { modifier ->
        AppsPermissionOption(
            R.string.install_access_title, installDescription, R.string.install_access_grant,
            cardPadding, checkGap, granted = page.installAccessGranted, modifier = modifier,
            buttonModifier = actionButtonModifier(ProductAction.RequestInstallAccess)
                .then(if (!page.needsPermissions && !page.installAccessGranted) entryButtonModifier else Modifier),
            onGrant = { onAction(ProductAction.RequestInstallAccess) },
        )
    }
    val footerSpacing = if (sideBySide) 24.dp else 0.dp
    Column(Modifier.fillMaxWidth().padding(bottom = footerSpacing), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ProductHeading(stringResource(R.string.apps_permissions_title))
        if (sideBySide && showFileAccess) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                fileAccess(Modifier.weight(1f).fillMaxHeight())
                installAccess(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            if (showFileAccess) fileAccess(Modifier)
            installAccess(Modifier)
        }
        Column(Modifier.fillMaxWidth().padding(top = footerSpacing), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val steps = if (showFileAccess) listOf(!page.needsPermissions, page.installAccessGranted)
                else listOf(page.installAccessGranted)
            AppsPermissionStepper(steps)
            val showLabel = if (page.tab == ProductTab.Apks) R.string.apps_show_apks else R.string.apps_show_apps
            val showButtonModifier = if (sideBySide) Modifier.align(Alignment.CenterHorizontally).widthIn(max = 300.dp) else Modifier
            ProductButton(showLabel, modifier = showButtonModifier.then(actionButtonModifier(ProductAction.ShowAppsAfterPermissions))
                .then(if (page.permissionsGranted) entryButtonModifier else Modifier),
                enabled = page.permissionsGranted) {
                onAction(ProductAction.ShowAppsAfterPermissions)
            }
        }
    }
}

@Composable
private fun AppsPermissionStepper(steps: List<Boolean>) {
    val colors = MaterialTheme.colorScheme
    val completed = steps.count { it }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            steps.forEachIndexed { index, granted ->
                if (index > 0) {
                    HorizontalDivider(
                        Modifier.size(width = 40.dp, height = 1.dp),
                        color = if (granted && steps[index - 1]) colors.primary else colors.outlineVariant,
                    )
                }
                Surface(
                    Modifier.size(26.dp),
                    shape = CircleShape,
                    color = if (granted) colors.primary else colors.surface,
                    contentColor = if (granted) colors.onPrimary else colors.onSurfaceVariant,
                    border = if (granted) null else BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (granted) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        } else {
                            Text(
                                stringResource(R.string.apps_permission_step_number, index + 1),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.apps_permission_progress, completed, steps.size),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun AppsPermissionOption(
    @StringRes title: Int,
    description: String,
    @StringRes button: Int,
    cardPadding: Dp,
    checkGap: Dp,
    granted: Boolean,
    modifier: Modifier,
    buttonModifier: Modifier,
    onGrant: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier.padding(horizontal = cardPadding, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(checkGap)) {
                if (granted) {
                    val grantedLabel = stringResource(R.string.flow_review_permission_granted)
                    ResultIcon(
                        ProductOutcome.Installed,
                        modifier = Modifier.semantics { contentDescription = grantedLabel },
                        size = compactResultIconSize,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    val descriptionStyle = MaterialTheme.typography.bodyMedium
                    Text(
                        description, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        color = colors.onSurfaceVariant, style = descriptionStyle,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = descriptionStyle.fontSize),
                    )
                }
            }
            if (LocalConfiguration.current.isTvMode() && !granted) {
                TvButton(button, buttonModifier.fillMaxWidth(), filled = true, onClick = onGrant)
            } else {
                ProductButton(
                    label = if (granted) R.string.apps_permission_allowed else button,
                    modifier = buttonModifier,
                    enabled = !granted,
                    onClick = onGrant,
                )
            }
        }
    }
}

@Composable
internal fun AppsRefreshIndicator(modifier: Modifier, initialScan: Boolean) {
    if (initialScan) {
        val scanningLabel = stringResource(R.string.device_access_scanning)
        Surface(
            modifier.padding(horizontal = 20.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 2.dp,
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProductAnimatedSpinner(Modifier.semantics {
                    contentDescription = scanningLabel
                    liveRegion = LiveRegionMode.Polite
                })
                Text(
                    scanningLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }
    val loadingLabel = stringResource(R.string.device_access_loading)
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
        ProductAnimatedSpinner(Modifier.padding(12.dp).semantics {
            contentDescription = loadingLabel
            liveRegion = LiveRegionMode.Polite
        })
    }
}

@Composable
internal fun ProductAnimatedSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
    color: Color = ProgressIndicatorDefaults.circularColor,
) {
    val rotation = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // Keep progress feedback moving even when Android disables transition animations.
        val rotationPeriodNanos = 700_000_000L
        val startNanos = withInfiniteAnimationFrameNanos { it }
        while (true) {
            withInfiniteAnimationFrameNanos { frameNanos ->
                val cycleNanos = (frameNanos - startNanos) % rotationPeriodNanos
                rotation.floatValue = 360f * cycleNanos / rotationPeriodNanos
            }
        }
    }
    Canvas(modifier.size(size).progressSemantics()) {
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        val diameter = this.size.minDimension - stroke.width
        val radius = diameter / 2f
        drawArc(
            color = color, startAngle = rotation.floatValue - 90f, sweepAngle = 108f, useCenter = false,
            topLeft = center - Offset(radius, radius), size = Size(diameter, diameter), style = stroke,
        )
    }
}

@DrawableRes
internal fun packageFileGlyph(format: String): Int = when (format) {
    "APK" -> R.drawable.library_package_apk
    "XAPK" -> R.drawable.library_package_xpk
    "APKM" -> R.drawable.library_package_apkm
    "APKS", "APK SET" -> R.drawable.library_package_apks
    "APK+" -> R.drawable.library_package_plus
    else -> R.drawable.library_package_file
}

@Composable
private fun FileGlyph(format: String, selected: Boolean = false, installedIcon: ImageBitmap? = null) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(fileGlyphSize), contentAlignment = Alignment.Center) {
        if (installedIcon != null) {
            Image(installedIcon, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Icon(painterResource(packageFileGlyph(format)), null, Modifier.size(32.dp, 36.dp), tint = colors.primary)
        }
        if (selected) {
            Icon(Icons.Outlined.Check, null,
                Modifier.align(Alignment.BottomEnd).size(18.dp).background(colors.primary, CircleShape).padding(2.dp),
                tint = colors.onPrimary)
        }
    }
}

internal val ProductFile.matchesInstalledArchive: Boolean
    get() = available && !installedOnly &&
        (isInstalledVersion || (versionCode != null && versionCode == installedVersionCode))

private val ProductFile.archivesTabIcon: ImageBitmap?
    get() = when (format) {
        "APK" -> archiveIcon
        "XAPK" -> installedIcon.takeIf { matchesInstalledArchive }
        else -> null
    }

@Composable
internal fun ProductFileRow(
    file: ProductFile,
    onAction: (ProductAction) -> Unit,
    showDate: Boolean,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    actionLabelWidth: Dp? = null,
    archivesTab: Boolean = false,
    dividerEndInset: Dp? = null,
    formattedMetadata: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    val inFilesPage = actionLabelWidth != null
    val showFileAction = inFilesPage && !file.isInstalledVersion && (!archivesTab || !file.available)
    val showInstalledIdentity = !archivesTab && file.showsInstalledIdentity
    val colors = MaterialTheme.colorScheme
    val actionLabel = stringResource(when {
        file.installedOnly -> R.string.product_review
        file.available -> R.string.product_review_file
        else -> R.string.library_find_file
    })
    var menuOpen by remember { mutableStateOf(false) }
    Column {
        PackageRow(
            name = file.name, format = file.format, size = file.sizeBytes, available = file.available,
            title = if (inFilesPage && showInstalledIdentity) file.appsDisplayName else file.name,
            date = if (!inFilesPage && showDate && !file.discovered) localizedFileDate(file.selectedAtMillis, DateFormat.SHORT) else null,
            source = file.sourceLabel.takeUnless { inFilesPage },
            includeFormat = !inFilesPage,
            metadataColor = if (inFilesPage) colors.packageMetadataColor else colors.onSurfaceVariant,
            newSinceRefresh = inFilesPage && file.newSinceRefresh,
            systemApp = inFilesPage && !archivesTab && file.systemApp,
            versionBadge = when {
                !inFilesPage -> null
                file.isOlderVersion -> R.string.library_older_version
                file.isNewerVersion -> R.string.library_newer_version
                archivesTab && file.matchesInstalledArchive -> R.string.library_installed_version
                else -> null
            },
            installedIcon = if (archivesTab) file.archivesTabIcon
                else file.installedIcon.takeIf { showInstalledIdentity },
            singleLineFilename = inFilesPage && !showInstalledIdentity,
            appLabel = inFilesPage && showInstalledIdentity,
            formattedMetadata = formattedMetadata,
            selected = if (onClick == null) null else selected,
            openLabel = actionLabel, onOpen = onClick ?: { onAction(ProductAction.OpenFile(file.id)) },
            showFilenamePreview = !inFilesPage && !file.installedOnly,
            onLongPress = if (onDelete != null) ({ menuOpen = true }) else null,
            trailingGap = if (showFileAction) fileActionGap else 0.dp,
            badgeAreaWidth = actionLabelWidth?.takeIf { archivesTab && !showFileAction }?.let { labelWidth ->
                labelWidth + fileActionHorizontalPadding * 2 + fileActionGap - fileRowGap
            },
            dividerEndInset = dividerEndInset,
            trailingContent = when {
                actionLabelWidth != null -> if (showFileAction) {{ FileInstallButton(file, actionLabelWidth, onAction) }} else null
                onClick == null && !file.discovered -> {{ showName -> FileMenu(file, onAction, showName) }}
                else -> null
            },
        )
        if (onDelete != null) {
            DestructiveActionMenu(menuOpen, { menuOpen = false }, R.string.library_delete_file, onDelete)
        }
    }
}

@Composable
private fun DestructiveActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    @StringRes label: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val background = if (pressed) colors.onSurface.copy(alpha = ProductPressedAlpha).compositeOver(colors.surface)
        else colors.surface
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        // Put feedback outside the menu's built-in padding so it covers the whole card.
        modifier = Modifier.widthIn(min = 164.dp, max = 220.dp)
            .productFocusRing(shape)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = expanded,
                role = Role.Button,
                onClick = {
                    onDismiss()
                    onClick()
                },
            ),
        offset = DpOffset(8.dp, 4.dp),
        shape = shape,
        containerColor = background,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Delete, contentDescription = null,
                modifier = Modifier.size(22.dp).testTag("destructive_menu_icon"),
                tint = colors.error,
            )
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = colors.error)
        }
    }
}

/** Keep the prefix and distinguishing suffix readable. Accessibility services receive the complete filename. */
@Composable
internal fun PackageFilename(name: String, modifier: Modifier = Modifier, singleLine: Boolean = false, appLabel: Boolean = false) {
    val style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content)
    if (singleLine || appLabel) {
        Text(name, modifier, style = style, maxLines = if (singleLine) 1 else 2,
            overflow = if (singleLine) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis)
        return
    }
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
    singleLineFilename: Boolean = false,
    appLabel: Boolean = false,
    formattedMetadata: String? = null,
    metadataColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    newSinceRefresh: Boolean = false,
    systemApp: Boolean = false,
    @StringRes versionBadge: Int? = null,
    showFilenamePreview: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    trailingGap: Dp = 0.dp,
    badgeAreaWidth: Dp? = null,
    dividerEndInset: Dp? = null,
    title: String = name,
    trailingContent: (@Composable (showName: () -> Unit) -> Unit)? = null,
    focusModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val showGlyph = LocalDensity.current.fontScale < 1.3f
    val contentInset = tvFocusContentInset(if (selected != null) 10.dp else 0.dp)
    val showName = if (showFilenamePreview) rememberSaveable(name) { mutableStateOf(false) } else null
    val showFileName = { showName?.value = true }
    val role = if (selected == null) Role.Button else Role.RadioButton
    val rowAction = when {
        onLongPress != null -> Modifier.combinedClickable(
            role = role, onClickLabel = openLabel, onClick = onOpen,
            onLongClickLabel = stringResource(R.string.library_delete_file), onLongClick = onLongPress,
        )
        showFilenamePreview -> Modifier.combinedClickable(
            role = role, onClickLabel = openLabel, onClick = onOpen,
            onLongClickLabel = stringResource(R.string.library_show_filename), onLongClick = showFileName,
        )
        else -> Modifier.ignoreLongPress().clickable(role = role, onClickLabel = openLabel, onClick = onOpen)
    }
    val metadata = formattedMetadata ?: fileMetadata(format, size, source ?: date, includeFormat)
    Row(
        Modifier.fillMaxWidth().then(if (selected == true) Modifier.background(colors.primaryContainer, MaterialTheme.shapes.small) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).then(focusModifier).productFocusRing().then(rowAction)
                .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
                .heightIn(min = 76.dp)
                .padding(start = contentInset, end = contentInset + trailingGap, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(fileRowGap),
        ) {
            if (showGlyph) FileGlyph(format, selected == true, installedIcon)
            else if (selected == true) Icon(Icons.Outlined.Check, null, Modifier.size(fileSelectionIconSize), tint = colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PackageFilename(title, Modifier.fillMaxWidth(), singleLine = singleLineFilename, appLabel = appLabel)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(metadata, Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall, color = metadataColor)
                    if (newSinceRefresh) {
                        FileRowBadge(R.string.library_new_file, colors.primaryContainer, colors.onPrimaryContainer)
                    }
                }
                if (!available) Text(stringResource(R.string.product_file_unavailable),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            }
            if (versionBadge != null || systemApp || badgeAreaWidth != null) {
                Column(
                    modifier = if (badgeAreaWidth != null) Modifier.widthIn(min = badgeAreaWidth) else Modifier.widthIn(max = 112.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (versionBadge == R.string.library_installed_version) {
                        FileRowBadge(versionBadge, colors.primaryContainer, colors.onPrimaryContainer)
                    } else if (versionBadge != null) {
                        FileRowBadge(versionBadge, colors.secondaryContainer, colors.onSecondaryContainer)
                    }
                    if (systemApp) FileRowBadge(R.string.library_system_app, colors.secondaryContainer, colors.onSecondaryContainer)
                }
            }
        }
        trailingContent?.invoke(showFileName)
    }
    if (dividerEndInset != null) {
        val leadingSpace = when {
            showGlyph -> fileGlyphSize + fileRowGap
            selected == true -> fileSelectionIconSize + fileRowGap
            else -> 0.dp
        }
        PackageListDivider(Modifier.padding(start = contentInset + leadingSpace, end = dividerEndInset))
    }
    if (showName?.value == true) FullTextDialog(R.string.product_file_name, name) { showName.value = false }
}

@Composable
private fun PackageListDivider(modifier: Modifier) {
    HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)
}

private fun Modifier.ignoreLongPress() = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial)
        var change = down
        while (change.pressed) {
            change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                ?: return@awaitEachGesture
        }
        // Ignore only the release after a hold so scrolling and accessible clicks still work.
        if (change.changedToUp() && change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) {
            change.consume()
        }
    }
}

@Composable
private fun FileRowBadge(@StringRes label: Int, background: Color, content: Color) {
    Surface(shape = CircleShape, color = background, contentColor = content) {
        Text(
            stringResource(label), Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun FullTextDialog(@StringRes title: Int, value: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(horizontal = 12.dp),
        title = { Text(stringResource(title)) },
        text = {
            SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(value, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurface)
            }
        },
        confirmButton = {
            ProductTextButton(onClick = onDismiss, modifier = Modifier.productFocusRing()) {
                Text(stringResource(R.string.product_done))
            }
        },
    )
}

@Composable
private fun fileActionLabelWidth(): Dp {
    val install = stringResource(R.string.library_install)
    val findFile = stringResource(R.string.library_find_file)
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(install, findFile, style, measurer, density) {
        val installWidth = measurer.measure(install, style, maxLines = 1).size.width
        val findFileWidth = measurer.measure(findFile, style, maxLines = 1).size.width
        with(density) { maxOf(installWidth, findFileWidth).toDp() }
    }
}

@Composable
private fun FileInstallButton(file: ProductFile, actionLabelWidth: Dp, onAction: (ProductAction) -> Unit) {
    val label = if (file.available) R.string.library_install else R.string.library_find_file
    ProductTextButton(
        onClick = { onAction(if (file.available) ProductAction.InstallFile(file.id) else ProductAction.OpenFile(file.id)) },
        modifier = Modifier.productFocusRing(),
        contentPadding = PaddingValues(horizontal = fileActionHorizontalPadding, vertical = 8.dp),
    ) {
        Text(stringResource(label), Modifier.widthIn(min = actionLabelWidth), textAlign = TextAlign.Center)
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
internal fun localizedFileDate(time: Long, style: Int = DateFormat.MEDIUM): String {
    val formatter = rememberRelativeDateFormatter(style)
    return remember(time, formatter) { formatter.format(time) }
}

@Composable
private fun rememberRelativeDateFormatter(style: Int): RelativeDateFormatter {
    val context = LocalContext.current
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val zone = TimeZone.getDefault()
    val today = Calendar.getInstance(zone, locale)
    return remember(context, style, locale, zone, today.get(Calendar.YEAR), today.get(Calendar.DAY_OF_YEAR)) {
        RelativeDateFormatter(context, style, locale, zone, today)
    }
}

@Composable
internal fun rememberFileRowMetadata(dateFirst: Boolean = false): FileRowMetadata {
    val context = LocalContext.current
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val timeZone = TimeZone.getDefault()
    val use24Hour = android.text.format.DateFormat.is24HourFormat(context)
    val dateFormatter = rememberRelativeDateFormatter(DateFormat.MEDIUM)
    return remember(context, locale, timeZone, use24Hour, dateFirst, dateFormatter) {
        FileRowMetadata(context, locale, timeZone, dateFirst, dateFormatter::format)
    }
}

internal class FileRowMetadata(
    private val context: Context,
    locale: Locale,
    timeZone: TimeZone,
    private val dateFirst: Boolean,
    private val formatDate: (Long) -> String,
) {
    private val timeFormat = android.text.format.DateFormat.getTimeFormat(context).apply {
        this.timeZone = timeZone
    }
    private val bidi = BidiFormatter.getInstance(locale)
    private val rows = LruCache<Pair<Long?, Long?>, String>(256)

    fun text(bytes: Long?, dateMillis: Long?): String {
        val key = bytes to dateMillis
        rows.get(key)?.let { return it }
        val size = bidi.unicodeWrap(bytes?.let { Formatter.formatFileSize(context, it) }
            ?: context.getString(R.string.picker_size_unknown))
        val date = dateMillis?.let {
            context.getString(R.string.library_file_timestamp, formatDate(it), timeFormat.format(Date(it)))
        } ?: context.getString(R.string.library_file_date_unknown)
        val timestamp = bidi.unicodeWrap(date)
        val metadata = if (dateFirst) context.getString(R.string.product_file_meta, timestamp, size)
            else context.getString(R.string.product_file_meta, size, timestamp)
        rows.put(key, metadata)
        return metadata
    }
}

private class RelativeDateFormatter(
    private val context: Context,
    style: Int,
    locale: Locale,
    zone: TimeZone,
    private val today: Calendar,
) {
    private val calendar = Calendar.getInstance(zone, locale)
    private val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    private val dateFormat = DateFormat.getDateInstance(style, locale).apply { timeZone = zone }

    fun format(time: Long): String {
        calendar.timeInMillis = time
        return when {
            calendar.sameDate(today) -> context.getString(R.string.home_download_today)
            calendar.sameDate(yesterday) -> context.getString(R.string.home_download_yesterday)
            else -> dateFormat.format(Date(time))
        }
    }

    private fun Calendar.sameDate(other: Calendar) =
        get(Calendar.YEAR) == other.get(Calendar.YEAR) && get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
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
        ProductHeaderIconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.library_history_options))
        }
        DestructiveActionMenu(expanded, { expanded = false }, R.string.product_clear_history) {
            confirm = true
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
    val formatter = rememberRelativeDateFormatter(DateFormat.LONG)
    val days = remember(entries, formatter) {
        entries.groupBy { formatter.format(it.endedAtMillis) }
    }
    val clock = android.text.format.DateFormat.getTimeFormat(LocalContext.current)
    val stackedTime = LocalDensity.current.fontScale >= 1.3f
    LazyColumn(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = if (entries.isEmpty()) Arrangement.Center else Arrangement.Top,
    ) {
        if (entries.isEmpty()) {
            item { LibraryEmptyState(R.drawable.library_empty_history, R.string.library_no_history, R.string.library_empty_history) }
        }
        days.forEach { (day, records) ->
            item(key = "day-$day") {
                Column(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(day, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    HorizontalDivider()
                }
            }
            itemsIndexed(records, key = { _, entry -> entry.id }) { index, entry ->
                val reviewAgain = entry.canRetry && entry.outcome == ProductOutcome.Canceled
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp, bottom = if (reviewAgain) 8.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(fileRowGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryEntryIcon(entry)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val supporting = MaterialTheme.colorScheme.onSurfaceVariant
                        val time = clock.format(Date(entry.endedAtMillis))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val versionStyle = MaterialTheme.typography.bodySmall.toSpanStyle().copy(color = supporting)
                            Text(
                                buildAnnotatedString {
                                    append(entry.appLabel)
                                    entry.version?.takeIf { it.isNotBlank() }?.let { version ->
                                        append(' ')
                                        withStyle(versionStyle) { append(version) }
                                    }
                                },
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (!stackedTime) Text(time, style = MaterialTheme.typography.bodySmall, color = supporting)
                        }
                        Text(stringResource(entry.problem?.takeIf { entry.outcome == ProductOutcome.Failed }?.title() ?: entry.outcome.label()), modifier = Modifier.padding(top = 3.dp),
                            style = MaterialTheme.typography.labelLarge)
                        if (stackedTime) Text(time, Modifier.align(Alignment.End),
                            style = MaterialTheme.typography.bodySmall, color = supporting)
                        if (entry.outcome == ProductOutcome.Failed && entry.problem == ProductProblem.LegacyBlocked) {
                            ProductTextButton(onClick = { onAction(ProductAction.OpenHistorySecuritySettings(entry.id)) },
                                modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                Text(stringResource(R.string.flow_security_settings))
                            }
                        }
                        if (entry.canRetry && entry.outcome != ProductOutcome.Unknown) {
                            ProductTextButton(onClick = { onAction(ProductAction.Retry(entry.id)) },
                                modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                Text(stringResource(if (entry.outcome == ProductOutcome.Canceled) R.string.library_review_again else R.string.product_retry))
                            }
                        }
                    }
                }
                if (index < records.lastIndex) {
                    PackageListDivider(Modifier.padding(start = compactResultIconSize + fileRowGap))
                }
            }
        }
    }
}

@Composable
internal fun HistoryEntryIcon(entry: ProductHistoryEntry) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, entry.iconPng, entry.packageName) {
        value = withContext(Dispatchers.IO) { loadHistoryIcon(context, entry.iconPng, entry.packageName) }
    }
    val logo = icon
    if (logo == null) {
        ResultIcon(entry.outcome, size = compactResultIconSize)
    } else {
        Image(logo, null, Modifier.size(compactResultIconSize).clip(MaterialTheme.shapes.small))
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

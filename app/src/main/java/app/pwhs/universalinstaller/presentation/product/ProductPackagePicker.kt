package app.pwhs.universalinstaller.presentation.product

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pwhs.core.install.packageFileFormats
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import java.text.Collator

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProductPackagePicker(
    folder: PickerFolderState,
    breadcrumbs: List<String>,
    modifier: Modifier,
    onCloseDirectory: () -> Unit,
    onBrowseDevice: () -> Unit,
    onChooseFolder: () -> Unit,
    onFolderFile: (String) -> Unit,
    onRefreshFolder: () -> Unit,
    onEnterDirectory: (String) -> Unit = {},
    onOpenBreadcrumb: (Int) -> Unit = {},
    onRequestDeviceAccess: () -> Unit = {},
    sharedStorage: Boolean = false,
    locatedFileId: String? = null,
) {
    val search = rememberTextFieldState()
    val breadcrumbOffset = if (sharedStorage) 1 else 0
    val visibleBreadcrumbs = breadcrumbs.drop(breadcrumbOffset)
    var filter by rememberSaveable { mutableStateOf(FileTypeFilter.All) }
    var sort by remember { mutableStateOf(FileSort.Recent) }
    var filtersOpen by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var requestSearchFocus by remember { mutableStateOf(false) }
    val showSearch = searchOpen && !folder.needsDeviceAccess && !folder.failed
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible
    val tv = LocalConfiguration.current.isTvMode()
    val searchIconFocus = remember { FocusRequester() }
    var restoreSearchFocus by remember { mutableStateOf(false) }
    fun closeSearch() {
        keyboard?.hide()
        focus.clearFocus()
        search.clearText()
        requestSearchFocus = false
        restoreSearchFocus = tv
        searchOpen = false
    }
    val hostView = LocalView.current
    BackHandler(enabled = showSearch) {
        // On TV, a second Back can precede recomposition after IME dismissal.
        val visibleNow = if (tv) ViewCompat.getRootWindowInsets(hostView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) ?: imeVisible else imeVisible
        if (visibleNow) keyboard?.hide() else closeSearch()
    }
    LaunchedEffect(showSearch, restoreSearchFocus) {
        if (!showSearch && restoreSearchFocus) {
            if (!folder.needsDeviceAccess && !folder.failed) searchIconFocus.requestFocus()
            restoreSearchFocus = false
        }
    }
    var focused by remember { mutableStateOf(false) }
    val compactSearch = focused && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val term = if (showSearch) search.text.toString().trim() else ""
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val allFiles = remember(folder.files, locale, sort) {
        val names = Collator.getInstance(locale)
        val byName = compareBy(names, PickerFolderFile::name).thenBy(PickerFolderFile::id)
        val order = when (sort) {
            FileSort.Recent -> compareByDescending(PickerFolderFile::dateMillis).then(byName)
            FileSort.Name -> byName
            FileSort.Size -> compareByDescending(PickerFolderFile::sizeBytes).then(byName)
            FileSort.Type -> compareBy(PickerFolderFile::format).then(byName)
        }
        folder.files.sortedWith(order)
    }
    val options = remember(folder.files) {
        val formats = folder.files.mapTo(mutableSetOf(), PickerFolderFile::format)
        FileTypeFilter.entries.filter { it.format == null || it.format in formats }
    }
    val matches = remember(allFiles, term, filter) {
        allFiles.filter { (filter.format == null || it.format == filter.format) && matchesPackageQuery(it.name, it.format, term) }
    }
    val list = remember { LazyListState() }
    val directories = remember(folder.directories, term, locale) {
        val nameOrder = compareBy(Collator.getInstance(locale), PickerDirectory::name).thenBy(PickerDirectory::id)
        folder.directories.filter { it.name.contains(term, ignoreCase = true) }
            .sortedWith(compareByDescending<PickerDirectory> { it.summary?.packageCount ?: 0 }
                .then(nameOrder))
    }
    val returnFocus = LocalTvReturnFocus.current
    val returningId = returnFocus?.pending
    var initialFocusHandled by remember(returnFocus) {
        mutableStateOf(returningId != null || locatedFileId != null)
    }
    val firstRowFocusId = directories.firstOrNull()?.let { "directory/${it.id}" }
        ?: matches.firstOrNull()?.let { "picker-file/${it.id}" }
    LaunchedEffect(returnFocus, folder.loading, folder.needsDeviceAccess, folder.failed, firstRowFocusId, searchOpen) {
        if (returnFocus != null && !initialFocusHandled && !folder.loading && !folder.needsDeviceAccess && !folder.failed) {
            initialFocusHandled = true
            if (!searchOpen && returnFocus.pending == null && firstRowFocusId != null) {
                returnFocus.pending = firstRowFocusId
            }
        }
    }
    LaunchedEffect(returningId, directories, matches, folder.loading) {
        if (returningId != null && !folder.loading) {
            val directoryIndex = directories.indexOfFirst { returningId == "directory/${it.id}" }
            val fileIndex = matches.indexOfFirst { returningId == "picker-file/${it.id}" }
            val index = when {
                directoryIndex >= 0 -> directoryIndex
                fileIndex >= 0 -> directories.size + fileIndex + if (folder.incomplete) 1 else 0
                else -> -1
            }
            if (index >= 0) {
                snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > index }
                list.scrollToItem(index)
            }
        }
    }
    val showEmptyFolder = allFiles.isEmpty() && folder.directories.isEmpty() &&
        !folder.needsDeviceAccess && !folder.loading && !folder.failed && !folder.incomplete
    var scrolledToLocatedFile by remember(locatedFileId) { mutableStateOf(false) }
    val locatedIndex = if (locatedFileId == null || folder.loading || folder.failed || folder.needsDeviceAccess) {
        -1
    } else {
        matches.indexOfFirst { it.id == locatedFileId }.let { index ->
            if (index < 0) index else directories.size + index + if (folder.incomplete) 1 else 0
        }
    }
    LaunchedEffect(locatedFileId, locatedIndex) {
        if (!scrolledToLocatedFile && locatedIndex >= 0) {
            snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > locatedIndex }
            list.scrollToItem(locatedIndex)
            scrolledToLocatedFile = true
        }
    }
    val metadata = rememberFileRowMetadata()
    val smallInsets = if (compactSearch) 4.dp else 16.dp
    val tvPermission = tv && folder.needsDeviceAccess
    val permissionFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    ProductFrame(
        R.string.picker_directory_title, modifier, onBack = onCloseDirectory, avoidKeyboard = compactSearch,
        backModifier = if (tvPermission) Modifier.focusRequester(backFocus).focusProperties { down = permissionFocus } else Modifier,
        headerContent = if (showSearch) {{
            PackageSearchHeader(
                search, AnalyticsScreen.FOLDER,
                requestFocus = requestSearchFocus,
                onClose = ::closeSearch,
            ) {
                if (it) requestSearchFocus = false
                focused = it
            }
        }} else null,
        actions = {
            if (!sharedStorage) {
                ProductHeaderIconButton(onChooseFolder) {
                    Icon(painterResource(R.drawable.library_folder), stringResource(R.string.picker_switch_folder), Modifier.size(productHeaderActionIconSize))
                }
            }
            if (!folder.failed && !folder.needsDeviceAccess) {
                ProductHeaderIconButton(onRefreshFolder, enabled = !folder.loading) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.picker_refresh), Modifier.size(productHeaderActionIconSize))
                }
                val colors = MaterialTheme.colorScheme
                ProductHeaderIconButton(
                    onClick = {
                        requestSearchFocus = true
                        list.requestScrollToItem(0)
                        searchOpen = true
                    },
                    modifier = Modifier.focusRequester(searchIconFocus),
                ) {
                    Icon(Icons.Outlined.Search, stringResource(R.string.picker_toggle_search), Modifier.size(productHeaderActionIconSize))
                }
                Box {
                    val optionsApplied = filter != FileTypeFilter.All || sort != FileSort.Recent
                    ProductHeaderIconButton(
                        onClick = {
                            focus.clearFocus()
                            filtersOpen = true
                        },
                        enabled = !folder.loading && (allFiles.isNotEmpty() || optionsApplied),
                        selected = optionsApplied || filtersOpen,
                        colors = if (optionsApplied || filtersOpen) IconButtonDefaults.iconButtonColors(
                            containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                        ) else IconButtonDefaults.iconButtonColors(),
                        modifier = Modifier.semantics { selected = optionsApplied || filtersOpen },
                    ) {
                        Icon(painterResource(R.drawable.library_sort), stringResource(R.string.picker_filter_files), Modifier.size(productHeaderActionIconSize))
                    }
                    FileOptionsMenu(
                        expanded = filtersOpen && !folder.loading,
                        onDismiss = { filtersOpen = false },
                        options = options,
                        filter = filter,
                        sort = sort,
                        onFilter = {
                            filter = it
                            list.requestScrollToItem(0)
                        },
                        onSort = {
                            sort = it
                            list.requestScrollToItem(0)
                        },
                    )
                }
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (folder.needsDeviceAccess) {
                LaunchedEffect(tvPermission) { if (tvPermission) permissionFocus.requestFocus() }
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 440.dp).fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.picker_files_access_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(if (tvPermission) R.string.picker_tv_files_access_detail else R.string.picker_files_access_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                    if (tvPermission) {
                        TvButton(R.string.picker_files_access_action,
                            Modifier.widthIn(max = 280.dp).fillMaxWidth().focusRequester(permissionFocus)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    up = backFocus
                                    down = FocusRequester.Cancel
                                },
                            onClick = onRequestDeviceAccess)
                    } else {
                        ProductButton(R.string.picker_files_access_action, Modifier.widthIn(max = 280.dp),
                            onClick = onRequestDeviceAccess)
                    }
                }
                return@BoxWithConstraints
            }
            val wide = maxWidth >= 840.dp
            val showFileCount = wide && !tv
            Row(Modifier.widthIn(max = if (wide || tv) 1080.dp else 600.dp).fillMaxSize()) {
                if (showFileCount) {
                    Column(Modifier.weight(.40f).padding(start = 20.dp, end = 24.dp, top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!folder.failed && !folder.loading) {
                            Text(pluralStringResource(R.plurals.folder_files_shown, allFiles.size, allFiles.size),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Column(Modifier.weight(if (showFileCount) .60f else 1f).fillMaxHeight()) {
                    if (visibleBreadcrumbs.isNotEmpty() && !folder.needsDeviceAccess) {
                        FolderBreadcrumbs(
                            segments = visibleBreadcrumbs,
                            onOpen = {
                                focus.clearFocus()
                                onOpenBreadcrumb(it + breadcrumbOffset)
                            },
                            modifier = Modifier.padding(horizontal = 20.dp),
                            showHome = sharedStorage,
                        )
                    }
                    LazyColumn(
                        state = list, modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = smallInsets),
                        verticalArrangement = if (showEmptyFolder) Arrangement.Center else Arrangement.Top,
                    ) {
                        if (!folder.loading && !folder.failed && !folder.needsDeviceAccess) {
                            items(directories, key = { "directory/${it.id}" }) { directory ->
                                val summary = directory.summary
                                val formats = summary?.formats.orEmpty()
                                val colors = MaterialTheme.colorScheme
                                ProductActionSurface(onClick = { onEnterDirectory(directory.id) },
                                    modifier = Modifier.fillMaxWidth().tvReturnFocus("directory/${directory.id}").productFocusRing(),
                                    color = Color.Transparent) {
                                    Column {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = tvFocusContentInset(), vertical = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(painterResource(R.drawable.library_folder), null, Modifier.size(24.dp),
                                                tint = MaterialTheme.colorScheme.primary)
                                            Text(
                                                directory.name,
                                                Modifier.weight(1f),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (summary?.packageCount == 0) colors.outline else colors.onSurface,
                                            )
                                            if (formats.isEmpty()) {
                                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            } else {
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    for (format in formats) {
                                                        Icon(painterResource(packageFileGlyph(format)), format, Modifier.size(19.dp, 22.dp),
                                                            tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                        when {
                            folder.loading -> Unit
                            folder.failed -> item(key = "failed") {
                                Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.picker_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                        style = MaterialTheme.typography.titleMedium)
                                    ProductSupportingText(stringResource(R.string.picker_failed_detail))
                                    ProductButton(R.string.product_retry, onClick = onRefreshFolder)
                                    ProductTextButton(onChooseFolder, modifier = Modifier.productFocusRing()) {
                                        Text(stringResource(if (sharedStorage) R.string.picker_storage_locations else R.string.picker_switch_folder))
                                    }
                                }
                            }
                            folder.incomplete -> item(key = "partial") {
                                val noMatch = (term.isNotEmpty() || filter != FileTypeFilter.All) &&
                                    matches.isEmpty() && directories.isEmpty()
                                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                        Text(stringResource(if (noMatch) R.string.picker_partial_empty else R.string.picker_incomplete),
                                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        ProductTextButton(onBrowseDevice, modifier = Modifier.productFocusRing(), contentPadding = PaddingValues(horizontal = 0.dp)) {
                                            Text(stringResource(R.string.product_choose_file))
                                        }
                                    }
                                }
                            }
                            showEmptyFolder -> item(key = "empty") {
                                LibraryEmptyState(R.drawable.library_empty_folder, R.string.picker_empty, R.string.picker_empty_detail)
                            }
                            matches.isEmpty() && directories.isEmpty() -> item(key = "no-match") { NoMatchingFiles() }
                        }
                        if (!folder.loading && !folder.failed && !folder.needsDeviceAccess) {
                            items(matches, key = PickerFolderFile::id) { file ->
                                val isLocatedFile = file.id == locatedFileId
                                val colors = MaterialTheme.colorScheme
                                val description = if (isLocatedFile) stringResource(R.string.picker_located_file) else null
                                Surface(
                                    modifier = if (description == null) Modifier else Modifier.semantics {
                                        stateDescription = description
                                    },
                                    color = if (isLocatedFile) colors.primaryContainer else Color.Transparent,
                                    contentColor = colors.onSurface,
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    PackageRow(
                                        name = file.name, format = file.format, size = file.sizeBytes,
                                        formattedMetadata = metadata.text(file.sizeBytes, file.dateMillis),
                                        openLabel = stringResource(R.string.product_review_file), onOpen = { onFolderFile(file.id) },
                                        focusModifier = Modifier.tvReturnFocus("picker-file/${file.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderBreadcrumbs(
    segments: List<String>, onOpen: (Int) -> Unit, modifier: Modifier = Modifier, showHome: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(segments, scroll.maxValue) {
        if (scroll.maxValue != Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
    }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        segments.forEachIndexed { index, name ->
            if (index > 0) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
            }
            val isCurrent = index == segments.lastIndex
            val color = if (isCurrent) colors.onSurface else colors.primary
            Row(
                modifier = Modifier.productFocusRing()
                    .clickable(role = Role.Button) { onOpen(index) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = tvFocusContentInset(6.dp)),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (index == 0 && showHome) Icon(Icons.Outlined.Home, null, Modifier.size(14.dp), tint = color)
                Text(name, Modifier.widthIn(max = 150.dp), style = MaterialTheme.typography.labelSmall,
                    color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun RowScope.PackageSearchHeader(
    state: TextFieldState,
    screen: AnalyticsScreen,
    requestFocus: Boolean,
    @StringRes labelResource: Int = R.string.picker_search,
    focusModifier: Modifier = Modifier,
    onClose: () -> Unit,
    onSearchFocus: (Boolean) -> Unit,
) {
    val analytics = ProductAnalytics.get(LocalContext.current)
    LaunchedEffect(state, screen) {
        // Ignore an existing or restored search. Observe only the transition to an active search.
        snapshotFlow { state.text.isNotBlank() }.drop(1).collect { active ->
            if (active) analytics.track(AnalyticsEvent.SEARCH_USED, screen)
        }
    }
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) focusRequester.requestFocus()
    }
    val currentFocus by rememberUpdatedState(onSearchFocus)
    DisposableEffect(Unit) { onDispose { currentFocus(false) } }
    val label = stringResource(labelResource)
    val hint = if (labelResource == R.string.picker_search && LocalDensity.current.fontScale >= 1.3f) {
        stringResource(R.string.library_search)
    } else label
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyLarge
    val fieldHeight = maxOf(50.dp, with(LocalDensity.current) { textStyle.lineHeight.toDp() } + 20.dp)
    val field = Modifier.weight(1f).heightIn(max = fieldHeight).then(focusModifier).focusRequester(focusRequester)
        .onFocusChanged { currentFocus(it.isFocused) }
        .semantics { contentDescription = label }
    val placeholder: @Composable () -> Unit = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val palette = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceContainerLow, unfocusedContainerColor = colors.surfaceContainerLow,
        focusedBorderColor = colors.primary, unfocusedBorderColor = Color.Transparent,
    )
    val options = KeyboardOptions(imeAction = ImeAction.Search, showKeyboardOnFocus = true)
    val back: @Composable () -> Unit = {
        ProductHeaderIconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.library_close_search))
        }
    }
    val clear: (@Composable () -> Unit)? = if (state.text.isEmpty()) null else {{
        ProductHeaderIconButton(onClick = { state.clearText() }) {
            Icon(Icons.Outlined.Clear, stringResource(R.string.library_clear_search))
        }
    }}
    if (android.os.Build.VERSION.SDK_INT < 26 && screen == AnalyticsScreen.FILES && !LocalConfiguration.current.isTvMode()) {
        // Legacy Compose IMEs can resume a detached state-based editor after a tab switch.
        // Keep composing spans locally and the durable query/selection in the shared state.
        var input by remember(state) { mutableStateOf(TextFieldValue(state.text.toString(), state.selection)) }
        OutlinedTextField(
            value = input.takeIf { it.text == state.text.toString() } ?: TextFieldValue(state.text.toString(), state.selection),
            onValueChange = { next ->
                input = next
                state.edit {
                    replace(0, length, next.text)
                    selection = next.selection
                }
            },
            modifier = field, singleLine = true, textStyle = textStyle, placeholder = placeholder,
            shape = CircleShape, colors = palette, leadingIcon = back, trailingIcon = clear,
            keyboardOptions = options, keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
    } else {
        OutlinedTextField(
            state = state, modifier = field, lineLimits = TextFieldLineLimits.SingleLine, textStyle = textStyle,
            contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 10.dp, bottom = 10.dp),
            placeholder = placeholder, shape = CircleShape, colors = palette, leadingIcon = back, trailingIcon = clear,
            keyboardOptions = options, onKeyboardAction = { focus.clearFocus() },
        )
    }
}

@Composable
internal fun NoMatchingFiles() {
    Text(stringResource(R.string.product_no_matching_files),
        Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal fun matchesPackageQuery(name: String, format: String, term: String): Boolean {
    val extension = term.removePrefix(".").uppercase()
    return if (extension in packageFileFormats) format.equals(extension, ignoreCase = true)
        else name.contains(term, ignoreCase = true) || format.contains(term, ignoreCase = true)
}

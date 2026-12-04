package app.pwhs.universalinstaller.presentation.product

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

internal enum class FileSort(val label: Int) {
    Recent(R.string.product_sort_recent),
    Name(R.string.product_sort_name),
    Size(R.string.product_sort_size),
    Type(R.string.library_file_type),
}

private enum class MenuSection { Main, Type, Sort }

@Composable
internal fun FileOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    options: List<FileTypeFilter>,
    filter: FileTypeFilter,
    sort: FileSort,
    onFilter: (FileTypeFilter) -> Unit,
    onSort: (FileSort) -> Unit,
) {
    val showFileTypes = options.isNotEmpty()
    var section by remember(expanded, showFileTypes) {
        mutableStateOf(if (showFileTypes) MenuSection.Main else MenuSection.Sort)
    }
    val colors = MaterialTheme.colorScheme
    val fileType = stringResource(R.string.library_file_type)
    val sortTitle = stringResource(R.string.library_sort_files)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 200.dp),
        offset = DpOffset(0.dp, 4.dp),
        shape = RoundedCornerShape(20.dp),
        containerColor = colors.surfaceContainerLow,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (section == MenuSection.Main) {
            DropdownMenuItem(
                text = { Text(fileType) },
                leadingIcon = { Icon(painterResource(R.drawable.library_package_file), null, Modifier.size(22.dp)) },
                trailingIcon = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp)) },
                modifier = Modifier.productFocusRing(),
                onClick = { section = MenuSection.Type },
            )
            DropdownMenuItem(
                text = { Text(sortTitle) },
                leadingIcon = { Icon(painterResource(R.drawable.library_sort), null, Modifier.size(22.dp)) },
                trailingIcon = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp)) },
                modifier = Modifier.productFocusRing(),
                onClick = { section = MenuSection.Sort },
            )
        } else {
            if (showFileTypes) {
                DropdownMenuItem(
                    text = { Text(if (section == MenuSection.Type) fileType else sortTitle, style = MaterialTheme.typography.titleSmall) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.product_back)) },
                    modifier = Modifier.productFocusRing(),
                    onClick = { section = MenuSection.Main },
                )
                HorizontalDivider(color = colors.outlineVariant)
            }
            if (section == MenuSection.Type) {
                for (option in options) {
                    FileOptionItem(option.format ?: stringResource(R.string.library_filter_all_files), option == filter) {
                        onFilter(option)
                        onDismiss()
                    }
                }
            } else {
                for (option in FileSort.entries.filter { showFileTypes || it != FileSort.Type }) {
                    FileOptionItem(stringResource(option.label), option == sort) {
                        onSort(option)
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun FileOptionItem(label: String, isSelected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = if (isSelected) {{ Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary) }} else null,
        modifier = Modifier.productFocusRing().semantics { selected = isSelected },
        onClick = onClick,
    )
}

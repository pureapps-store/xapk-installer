package app.pwhs.universalinstaller.presentation.product

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.updates.UpdateDecision
import app.pwhs.universalinstaller.updates.UpdateNotice

@Composable
internal fun ProductUpdateDialog(
    notice: UpdateNotice,
    onPlayStore: () -> Unit,
    onHelp: () -> Unit,
    onLater: () -> Unit,
    onExit: () -> Unit,
    showArtifactSize: Boolean = true,
) {
    val manifest = notice.manifest
    val unsupported = notice.decision == UpdateDecision.Unsupported
    AlertDialog(
        onDismissRequest = { if (!notice.required) onLater() },
        properties = DialogProperties(
            dismissOnBackPress = !notice.required,
            dismissOnClickOutside = !notice.required,
        ),
        icon = { ProductMark(40.dp) },
        title = {
            Text(stringResource(if (notice.required) R.string.update_required else R.string.update_available))
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val message = when {
                    unsupported -> stringResource(R.string.update_unsupported)
                    notice.required -> stringResource(R.string.update_required_detail)
                    else -> manifest.notes ?: stringResource(R.string.update_available_detail)
                }
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (!notice.required && showArtifactSize) {
                    Text(
                        stringResource(
                            R.string.update_release_size, manifest.version,
                            Formatter.formatShortFileSize(LocalContext.current, manifest.artifact.sizeBytes),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!unsupported) ProductButton(R.string.update_google_play, onClick = onPlayStore)
                if (notice.required) {
                    RequiredUpdateActions(onHelp = onHelp, onExit = onExit)
                } else {
                    TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            }
        },
    )
}

@Composable
private fun RequiredUpdateActions(onHelp: () -> Unit, onExit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductOutlinedButton(
            onClick = onHelp,
            modifier = Modifier.weight(3f).fillMaxHeight().heightIn(min = 48.dp).productFocusRing(shape),
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ),
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.8f)),
            contentPadding = padding,
        ) {
            Icon(Icons.Outlined.Email, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.update_contact_support), textAlign = TextAlign.Center)
        }
        ProductOutlinedButton(
            onClick = onExit,
            modifier = Modifier.weight(2f).fillMaxHeight().heightIn(min = 48.dp).productFocusRing(shape),
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurfaceVariant),
            border = BorderStroke(1.dp, colors.outline),
            contentPadding = padding,
        ) {
            Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.update_exit), textAlign = TextAlign.Center)
        }
    }
}

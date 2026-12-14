package app.pwhs.universalinstaller.presentation.product

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductRatingDialog(onDismiss: () -> Unit, onRateOnPlayStore: () -> Unit) {
    var score by rememberSaveable { mutableIntStateOf(0) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(max = maxHeight),
                color = colors.surface, shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ProductMark(48.dp)
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.TopEnd).productFocusRing(CircleShape),
                        ) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.product_rating_close))
                        }
                    }
                    val titleStyle = MaterialTheme.typography.titleLarge.copy(lineHeight = TextUnit.Unspecified)
                    Text(
                        stringResource(if (submitted) R.string.product_rating_thanks else R.string.product_rate_title),
                        modifier = Modifier.fillMaxWidth().semantics { heading() },
                        textAlign = TextAlign.Center, style = titleStyle, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = titleStyle.fontSize),
                    )
                    if (!submitted) {
                        Text(
                            stringResource(R.string.product_rating_question),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
                        )
                        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (value in 1..5) {
                                val label = pluralStringResource(R.plurals.product_rating_star_count, value, value)
                                Box(
                                    Modifier.weight(1f).heightIn(min = 48.dp).productFocusRing(CircleShape)
                                        .selectable(selected = value == score, role = Role.RadioButton, onClick = { score = value })
                                        .semantics { contentDescription = label },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painterResource(if (value <= score) R.drawable.product_rating_star_filled else R.drawable.product_rate_star),
                                        contentDescription = null, modifier = Modifier.size(32.dp), tint = colors.primary,
                                    )
                                }
                            }
                        }
                        Text(
                            stringResource(R.string.product_rating_help), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        )
                        ProductButton(R.string.product_rating_submit, enabled = score in 1..5) {
                            // Private, device-local feedback until a feedback service is configured.
                            // Never pre-screen or redirect users based on their rating.
                            context.getSharedPreferences("product_rating", Context.MODE_PRIVATE)
                                .edit().putInt("last_score", score).apply()
                            submitted = true
                        }
                    } else {
                        Text(
                            stringResource(R.string.product_rating_local_confirmation),
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        ProductButton(R.string.product_done, onClick = onDismiss)
                        TextButton(
                            onClick = onRateOnPlayStore,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).productFocusRing(),
                        ) {
                            Text(stringResource(R.string.product_rating_play_store))
                        }
                    }
                }
            }
        }
    }
}

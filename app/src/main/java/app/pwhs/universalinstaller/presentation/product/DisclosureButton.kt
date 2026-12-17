package app.pwhs.universalinstaller.presentation.product

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

@Composable
internal fun DisclosureButton(
    @StringRes label: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    labelStyle: TextStyle = MaterialTheme.typography.titleMedium,
    leading: (@Composable () -> Unit)? = null,
    chevronAtStart: Boolean = false,
    showPressHighlight: Boolean = true,
    horizontalPadding: Dp = 0.dp,
    trailing: (@Composable () -> Unit)? = null,
) {
    val state = stringResource(if (expanded) R.string.flow_expanded else R.string.flow_collapsed)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !showPressHighlight) 0.82f else 1f,
        animationSpec = tween(if (pressed) 60 else 140),
        label = "Disclosure press",
    )
    val angle = animateFloatAsState(if (expanded) 180f else 0f, tween(160), label = "Disclosure chevron")
    val chevron: @Composable () -> Unit = {
        Icon(
            Icons.Outlined.KeyboardArrowDown, null,
            Modifier.size(20.dp).graphicsLayer {
                rotationZ = angle.value
                scaleX = pressScale
                scaleY = pressScale
            },
            tint = if (expanded || pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(
        modifier.fillMaxWidth().productFocusRing().clickable(
            interactionSource = interactions,
            indication = if (showPressHighlight) LocalIndication.current else null,
            role = Role.Button,
            onClick = onToggle,
        ).semantics { stateDescription = state }.heightIn(min = 56.dp)
            .padding(horizontal = tvFocusContentInset(horizontalPadding), vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chevronAtStart) chevron()
        leading?.invoke()
        Text(stringResource(label), Modifier.weight(1f), style = labelStyle)
        if (!chevronAtStart) chevron()
        trailing?.invoke()
    }
}

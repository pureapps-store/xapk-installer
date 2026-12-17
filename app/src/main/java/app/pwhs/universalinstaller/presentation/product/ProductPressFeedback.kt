package app.pwhs.universalinstaller.presentation.product

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

internal const val ProductPressedAlpha = 0.20f

internal fun productRippleConfiguration(pressedAlpha: Float): RippleConfiguration {
    val defaults = RippleDefaults.RippleAlpha
    return RippleConfiguration(
        rippleAlpha = RippleAlpha(
            pressedAlpha = pressedAlpha,
            focusedAlpha = defaults.focusedAlpha,
            draggedAlpha = defaults.draggedAlpha,
            hoveredAlpha = defaults.hoveredAlpha,
        ),
    )
}

internal val ProductFeedbackRipple = productRippleConfiguration(pressedAlpha = 0f)

internal data class ProductPressIndication(
    private val color: Color,
    private val shape: Shape,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        ProductPressNode(interactionSource, color, shape)
}

private class ProductPressNode(
    private val interactions: InteractionSource,
    private val color: Color,
    private val shape: Shape,
) : Modifier.Node(), DrawModifierNode {
    private val opacity = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            opacity.snapTo(0f)
            interactions.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
                when (event) {
                    is PressInteraction.Press -> opacity.snapTo(ProductPressedAlpha)
                    is PressInteraction.Release -> {
                        // A quick tap may emit press and release before the next frame.
                        opacity.snapTo(ProductPressedAlpha)
                        delay(60)
                        opacity.animateTo(0f, tween(140))
                    }
                    is PressInteraction.Cancel -> opacity.snapTo(0f)
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha = opacity.value
        if (alpha > 0f) drawOutline(shape.createOutline(size, layoutDirection, this), color, alpha = alpha)
    }
}

internal fun Modifier.productPressFeedback(interactions: InteractionSource, shape: Shape, color: Color): Modifier =
    indication(interactions, ProductPressIndication(color, shape))

@Composable
internal fun ProductTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val shape = ButtonDefaults.textShape
    CompositionLocalProvider(LocalRippleConfiguration provides ProductFeedbackRipple) {
        TextButton(
            onClick, modifier.productPressFeedback(interactions, shape, colors.contentColor),
            enabled = enabled, colors = colors, contentPadding = contentPadding.withTvFocusContentInsets(),
            interactionSource = interactions, content = content,
        )
    }
}

@Composable
internal fun ProductOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalRippleConfiguration provides ProductFeedbackRipple) {
        OutlinedButton(
            onClick, modifier.productPressFeedback(interactions, shape, colors.contentColor),
            enabled = enabled, shape = shape, colors = colors, border = border, contentPadding = contentPadding.withTvFocusContentInsets(),
            interactionSource = interactions, content = content,
        )
    }
}

@Composable
internal fun ProductActionSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val feedback = MaterialTheme.colorScheme.primary
    CompositionLocalProvider(LocalRippleConfiguration provides ProductFeedbackRipple) {
        Surface(
            onClick, modifier.productPressFeedback(interactions, shape, feedback),
            shape = shape, color = color, contentColor = contentColorFor(color), border = border,
            interactionSource = interactions, content = content,
        )
    }
}

package app.pwhs.universalinstaller.presentation.product

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val startupEasing = CubicBezierEasing(0.2f, 0.75f, 0.24f, 1f)

@Composable
internal fun ProductStartup(
    onAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier,
    platformSplashReleased: Boolean = true,
) {
    val currentOnAnimationFinished by rememberUpdatedState(onAnimationFinished)
    val splashReleased by rememberUpdatedState(platformSplashReleased)
    val windowInfo = LocalWindowInfo.current
    val outlineAlpha = remember { Animatable(0.25f) }
    val outlineScale = remember { Animatable(0.68f) }
    val tileProgress = remember { Animatable(0f) }
    val tileAlpha = remember { Animatable(0f) }

    LaunchedEffect(windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        // Android can skip the platform splash for some launches. Let the app proceed in that case.
        withTimeoutOrNull(350L) { snapshotFlow { splashReleased }.first { it } }
        withFrameNanos { }
        coroutineScope {
            launch { outlineAlpha.animateTo(1f, tween(300, easing = startupEasing)) }
            launch {
                outlineScale.animateTo(1f, keyframes {
                    durationMillis = 620
                    0.68f at 0 using startupEasing
                    1.10f at 350 using startupEasing
                    1f at 620
                })
            }
            launch { tileAlpha.animateTo(1f, tween(170, delayMillis = 340, easing = startupEasing)) }
            launch {
                tileProgress.animateTo(1f, keyframes {
                    durationMillis = 1_250
                    0f at 490 using startupEasing
                    1.10f at 930 using startupEasing
                    1f at 1_070
                    1f at 1_250
                })
            }
        }
        currentOnAnimationFinished()
    }

    val outline = remember { PathParser().parsePathString(outlinePath).toPath() }
    val tile = remember { PathParser().parsePathString(tilePath).toPath() }
    val logoSize = dimensionResource(R.dimen.product_startup_logo_size)
    val colors = MaterialTheme.colorScheme
    val outlineColor = if (colors.background.luminance() < 0.5f) colors.onBackground else Color(0xFF1D2429)

    Column(
        modifier.fillMaxSize().background(colors.background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(logoSize).testTag("startup-logo"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(logoSize * 0.75f)) {
                scale(size.width / 128f, size.height / 128f, pivot = Offset.Zero) {
                    val outlineSize = outlineScale.value
                    val outlineCenter = Offset(64f, 64f)
                    rotate((outlineSize - 1f) * 38f, pivot = outlineCenter) {
                        scale(outlineSize, pivot = outlineCenter) {
                            drawPath(outline, outlineColor, alpha = outlineAlpha.value)
                        }
                    }

                    val remaining = 1f - tileProgress.value
                    val tileCenter = Offset(98f, 30f)
                    translate(left = remaining * 38f, top = remaining * -24f) {
                        rotate(remaining * 24f, pivot = tileCenter) {
                            scale(1f - remaining * 0.24f, pivot = tileCenter) {
                                drawPath(tile, Color(0xFF3CB46E), alpha = tileAlpha.value)
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.product_name),
            color = colors.onBackground,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
    }
}

// The startup animation uses the same two paths as the launcher foreground.
private const val outlinePath =
    "M64 12H50C46.2 12 29.1 12 20.55 20.55C12 29.1 12 46.2 12 50V78C12 81.8 12 98.9 20.55 107.45" +
        "C29.1 116 46.2 116 50 116H78C81.8 116 98.9 116 107.45 107.45C116 98.9 116 81.8 116 78V64" +
        "H91V83C91 83.8 91 87.4 89.2 89.2C87.4 91 83.8 91 83 91H45C44.2 91 40.6 91 38.8 89.2" +
        "C37 87.4 37 83.8 37 83V45C37 44.2 37 40.6 38.8 38.8C40.6 37 44.2 37 45 37H64Z"
private const val tilePath =
    "M80 12H92C94.4 12 105.2 12 110.6 17.4C116 22.8 116 33.6 116 36V48H88C87.2 48 83.6 48 81.8 46.2" +
        "C80 44.4 80 40.8 80 40Z"

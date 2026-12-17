package app.pwhs.universalinstaller.presentation.product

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductStartup(modifier: Modifier = Modifier) {
    val outline = remember { PathParser().parsePathString(outlinePath).toPath() }
    val tile = remember { PathParser().parsePathString(tilePath).toPath().apply { fillType = PathFillType.EvenOdd } }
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
                    drawPath(outline, outlineColor)
                    drawPath(tile, Color(0xFF3CB46E))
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

// Match the shapes used by the launcher foreground.
private const val outlinePath =
    "M64 12H50C46.2 12 29.1 12 20.55 20.55C12 29.1 12 46.2 12 50V78C12 81.8 12 98.9 20.55 107.45" +
        "C29.1 116 46.2 116 50 116H78C81.8 116 98.9 116 107.45 107.45C116 98.9 116 81.8 116 78V64" +
        "H91V83C91 83.8 91 87.4 89.2 89.2C87.4 91 83.8 91 83 91H45C44.2 91 40.6 91 38.8 89.2" +
        "C37 87.4 37 83.8 37 83V45C37 44.2 37 40.6 38.8 38.8C40.6 37 44.2 37 45 37H64Z"
private const val tilePath =
    "M80 12H92C94.4 12 105.2 12 110.6 17.4C116 22.8 116 33.6 116 36V48H88C87.2 48 83.6 48 81.8 46.2" +
        "C80 44.4 80 40.8 80 40Z " +
        "M96 19Q96 17.5 97.5 17.5H99Q100.5 17.5 100.5 19V26.8H104.5Q105.2 26.8 104.7 27.4L98.8 33.5Q98.2 34.1 97.6 33.5L91.7 27.4Q91.2 26.8 91.9 26.8H96Z " +
        "M87 35Q87 33.4 88.6 33.4H89.1Q90.7 33.4 90.7 35V37H105.7V35Q105.7 33.4 107.3 33.4H107.8Q109.4 33.4 109.4 35V37.2Q109.4 40.7 105.9 40.7H90.5Q87 40.7 87 37.2Z"

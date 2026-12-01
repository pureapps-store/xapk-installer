package app.pwhs.universalinstaller.presentation.product

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pwhs.universalinstaller.R

@Composable
internal fun ProductWelcome(
    onContinue: (ProductAction) -> Unit,
    onHelp: () -> Unit,
    modifier: Modifier = Modifier,
    showDeviceAccess: Boolean = false,
) {
    ProductFrame(R.string.brand_wordmark, modifier, brand = true, actions = {
        TextButton(onClick = { onContinue(ProductAction.ShowFiles) }, modifier = Modifier.productFocusRing()) {
            Text(stringResource(R.string.product_apps))
        }
        ProductHelpButton(onHelp)
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val fontScale = LocalDensity.current.fontScale
            val wide = maxWidth >= 840.dp && fontScale < 1.5f
            val showArt = fontScale < 1.5f && maxWidth / fontScale >= 300.dp &&
                maxHeight >= (if (wide) 320.dp else 510.dp) * fontScale
            val artHeight = (maxHeight * 0.32f).coerceIn(160.dp, 244.dp)
            Column(
                Modifier.align(if (wide && showArt) Alignment.Center else Alignment.TopCenter)
                    .widthIn(max = if (wide && showArt) 1080.dp else 600.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = if (wide) 44.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (wide && showArt) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                        WelcomeIntro(onContinue, showDeviceAccess, Modifier.weight(1f))
                        WelcomeIllustration(Modifier.weight(1f).aspectRatio(1.55f))
                    }
                } else {
                    if (showArt) WelcomeIllustration(Modifier.fillMaxWidth().height(artHeight))
                    WelcomeIntro(onContinue, showDeviceAccess)
                }
            }
        }
    }
}

@Composable
private fun WelcomeIntro(onAction: (ProductAction) -> Unit, showDeviceAccess: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.refined_welcome), modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 41.sp))
        Text(stringResource(R.string.refined_intro), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        if (showDeviceAccess) DeviceAccessPrompt(onAction)
        FileEntryActions(onAction)
        AnalyticsPreference()
    }
}

@Composable
internal fun DeviceAccessPrompt(onAction: (ProductAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ProductSupportingText(stringResource(R.string.device_access_explanation))
        TextButton(onClick = { onAction(ProductAction.RequestDeviceAccess) }, modifier = Modifier.productFocusRing()) {
            Text(stringResource(R.string.device_access_grant))
        }
    }
}

@Composable
private fun WelcomeIllustration(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val paper = if (colors.surface.luminance() < 0.5f) {
        lerp(colors.primaryContainer, colors.onPrimaryContainer, 0.19f)
    } else {
        lerp(colors.surface, colors.primaryContainer, 0.52f)
    }
    var presented by rememberSaveable { mutableStateOf(false) }
    val settle = remember { Animatable(if (presented) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!presented) {
            presented = true
            settle.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
    }
    Box(modifier.background(paper, MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.welcome_folder), contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(12.dp).graphicsLayer {
                translationY = 6.dp.toPx() * (1f - settle.value)
            },
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
internal fun FileEntryActions(onAction: (ProductAction) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ProductButton(R.string.product_choose_file, forward = true) { onAction(ProductAction.ChooseFile) }
        TextButton(onClick = { onAction(ProductAction.ChooseFolder) },
            modifier = Modifier.productFocusRing().heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.library_folder), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.refined_browse_folder))
        }
    }
}

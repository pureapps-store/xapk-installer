package app.pwhs.universalinstaller.presentation.product

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

internal val ColorScheme.packageMetadataColor: Color
    get() = if (surface.luminance() >= 0.5f) Color(0xFF8E8E92) else onSurface

// Allows a white label to retain contrast under Material's lighter press and focus layers.
private val LightPrimary = Color(0xFF206E42)

private val Light = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2F5EA),
    onPrimaryContainer = Color(0xFF185C36),
    inversePrimary = Color(0xFF83D9A4),
    secondary = Color(0xFF4C6253),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEECC),
    onSecondaryContainer = Color(0xFF694000),
    tertiary = Color(0xFF20613F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD7F4E4),
    onTertiaryContainer = Color(0xFF275C43),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111111),
    surface = Color.White,
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEEEEEE),
    onSurfaceVariant = Color(0xFF555555),
    surfaceTint = LightPrimary,
    inverseSurface = Color(0xFF292E2B),
    inverseOnSurface = Color(0xFFEFF3EF),
    outline = Color(0xFF76767C),
    outlineVariant = Color(0xFFEEEEEE),
    surfaceDim = Color(0xFFD1D1D1),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEEEEEE),
    surfaceContainerHighest = Color(0xFFE4E4E7),
    error = Color(0xFFAD292E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE7E6),
    onErrorContainer = Color(0xFF7B1B1E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF83D9A4),
    onPrimary = Color(0xFF073822),
    primaryContainer = Color(0xFF1B3A2B),
    onPrimaryContainer = Color(0xFFC8EBD5),
    inversePrimary = LightPrimary,
    secondary = Color(0xFFB4CEBC),
    onSecondary = Color(0xFF293E31),
    secondaryContainer = Color(0xFF452B0C),
    onSecondaryContainer = Color(0xFFFFD592),
    tertiary = Color(0xFFB1EFCB),
    onTertiary = Color(0xFF133924),
    tertiaryContainer = Color(0xFF163727),
    onTertiaryContainer = Color(0xFFB1EFCB),
    background = Color(0xFF101114),
    onBackground = Color(0xFFF1F2F5),
    surface = Color(0xFF1B1D23),
    onSurface = Color(0xFFF1F2F5),
    surfaceVariant = Color(0xFF353945),
    onSurfaceVariant = Color(0xFFACB0BC),
    surfaceTint = Color(0xFF83D9A4),
    inverseSurface = Color(0xFFE1EBE3),
    inverseOnSurface = Color(0xFF292E2B),
    outline = Color(0xFF959AA6),
    outlineVariant = Color(0xFF353945),
    surfaceDim = Color(0xFF101114),
    surfaceBright = Color(0xFF30333B),
    surfaceContainerLowest = Color(0xFF0E0F11),
    surfaceContainerLow = Color(0xFF16181B),
    surfaceContainer = Color(0xFF1B1D23),
    surfaceContainerHigh = Color(0xFF252831),
    surfaceContainerHighest = Color(0xFF30333B),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5B0F15),
    errorContainer = Color(0xFF4D1820),
    onErrorContainer = Color(0xFFFFDAD5),
)

private val ProductShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val NativeTypography = Typography()
private val ProductTypography = NativeTypography.copy(
    displaySmall = NativeTypography.displaySmall.copy(fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-1.1).sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content),
    headlineLarge = NativeTypography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.42).sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content),
    headlineMedium = NativeTypography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.42).sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content),
    titleLarge = NativeTypography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = (-0.35).sp, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
    titleMedium = NativeTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
    titleSmall = NativeTypography.titleSmall.copy(textDirection = TextDirection.Content),
    bodyLarge = NativeTypography.bodyLarge.copy(lineHeight = 24.sp, letterSpacing = 0.sp, textDirection = TextDirection.Content),
    bodyMedium = NativeTypography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp, textDirection = TextDirection.Content),
    bodySmall = NativeTypography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp, textDirection = TextDirection.Content),
    labelLarge = NativeTypography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, textDirection = TextDirection.Content),
)

internal fun productColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) Dark else Light

private val ButtonRipple = productRippleConfiguration(ProductPressedAlpha)

@Composable
fun PureAppsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = productColorScheme(darkTheme),
        shapes = ProductShapes,
        typography = ProductTypography,
    ) {
        CompositionLocalProvider(
            LocalIndication provides ProductPressIndication(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
            LocalRippleConfiguration provides ButtonRipple,
            content = content,
        )
    }
}

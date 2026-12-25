package app.cellarion.scan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cellarion.scan.R

// Blue and orange, printed on top of each other: the wine in your hand, and the one you had before. Text has a contrast
// of at least 4.5 to 1. ThemeTest measures it.
internal val Blue = Color(0xFF2E4BE0)
internal val Orange = Color(0xFFFF7A59)
internal val Ink = Color(0xFF111111)

/** Where blue lies over the orange, and over itself. */
internal val Overprint = Color(0xE01A2A92)

/** Orange is only for the one thing to press. It is called tertiary because of the names Material has. */
internal val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Blue,
    onPrimaryContainer = Color.White,
    secondary = Ink,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE5FF),
    onSecondaryContainer = Ink,
    tertiary = Orange,
    onTertiary = Ink,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9EBF3),
    onSurfaceVariant = Color(0xFF4A4A52),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF4F5FA),
    surfaceContainerHigh = Color(0xFFF4F5FA),
    surfaceContainerHighest = Color(0xFFE9EBF3),
    outline = Ink,
    outlineVariant = Color(0xFFC9CCDA),
    error = Color(0xFFB3150A),
    onError = Color.White,
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFA9B7FF),
    onPrimary = Color(0xFF0B1550),
    primaryContainer = Blue,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFF3F4F8),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF262E57),
    onSecondaryContainer = Color.White,
    tertiary = Orange,
    onTertiary = Ink,
    background = Color(0xFF0F1116),
    onBackground = Color(0xFFF3F4F8),
    surface = Color(0xFF0F1116),
    onSurface = Color(0xFFF3F4F8),
    surfaceVariant = Color(0xFF2A2D38),
    onSurfaceVariant = Color(0xFFBDC1CF),
    surfaceContainerLowest = Color(0xFF0B0C10),
    surfaceContainerLow = Color(0xFF16181F),
    surfaceContainer = Color(0xFF1B1E27),
    surfaceContainerHigh = Color(0xFF232631),
    surfaceContainerHighest = Color(0xFF2A2D38),
    outline = Color(0xFFF3F4F8),
    outlineVariant = Color(0xFF454957),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF680100),
)

/** For everything that stands on the blue ground. The same on a light and on a dark phone. */
internal val OnBlueColors = DarkColors.copy(
    primary = Color.White,
    onPrimary = Blue,
    background = Blue,
    onBackground = Color.White,
    surface = Blue,
    onSurface = Color.White,
    onSurfaceVariant = Color.White,
    surfaceContainerLow = Blue,
    surfaceContainer = Blue,
    outline = Color.White,
    outlineVariant = Color.White,
    error = Color.White,
    onError = Blue,
)

@OptIn(ExperimentalTextApi::class)
private fun familjen(weight: FontWeight) = Font(
    R.font.familjen_grotesk, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Letters that this font does not have, like those of Greek or Georgian, are the ones of the phone. */
private val Familjen = FontFamily(
    familjen(FontWeight.Normal), familjen(FontWeight.Medium), familjen(FontWeight.Bold),
)

private fun letters(size: Int, line: Int, weight: FontWeight, spacing: TextUnit = 0.sp) = TextStyle(
    fontFamily = Familjen, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing,
)

private val Words = Typography(
    displayLarge = letters(96, 88, FontWeight.Bold, (-2.5).sp),
    displayMedium = letters(56, 58, FontWeight.Bold, (-1.5).sp),
    displaySmall = letters(44, 46, FontWeight.Bold, (-1).sp),
    headlineLarge = letters(36, 40, FontWeight.Bold, (-0.5).sp),
    headlineMedium = letters(32, 36, FontWeight.Bold, (-0.5).sp),
    headlineSmall = letters(26, 30, FontWeight.Bold),
    titleLarge = letters(22, 26, FontWeight.Medium),
    titleMedium = letters(18, 24, FontWeight.Medium),
    titleSmall = letters(16, 22, FontWeight.Medium),
    bodyLarge = letters(17, 23, FontWeight.Normal),
    bodyMedium = letters(15, 20, FontWeight.Normal),
    bodySmall = letters(14, 18, FontWeight.Normal),
    labelLarge = letters(17, 22, FontWeight.Bold),
    labelMedium = letters(14, 18, FontWeight.Medium),
    labelSmall = letters(13, 16, FontWeight.Medium),
)

private val Corners = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(6.dp),
)

@Composable
fun DejaBuTheme(isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(if (isDark) DarkColors else LightColors, Corners, Words, content)
}

/** White words, white lines and the same orange button, for what stands on blue. */
@Composable
fun OnBlue(content: @Composable () -> Unit) {
    MaterialTheme(OnBlueColors) { CompositionLocalProvider(LocalContentColor provides Color.White, content) }
}

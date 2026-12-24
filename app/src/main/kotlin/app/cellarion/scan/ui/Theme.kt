package app.cellarion.scan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/** The colour of red wine on warm paper. Text has a contrast of at least 4.5 to 1: ThemeTest measures it. */
internal val LightColors = lightColorScheme(
    primary = Color(0xFF7A2B3A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF7DDDD),
    onPrimaryContainer = Color(0xFF43101B),
    secondary = Color(0xFF6F5556),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1DFDC),
    onSecondaryContainer = Color(0xFF2B1718),
    tertiary = Color(0xFF6F5556),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBF9),
    onBackground = Color(0xFF221918),
    surface = Color(0xFFFFFBF9),
    onSurface = Color(0xFF221918),
    surfaceVariant = Color(0xFFF3E8E5),
    onSurfaceVariant = Color(0xFF574645),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF2EF),
    surfaceContainer = Color(0xFFF6EDEA),
    surfaceContainerHigh = Color(0xFFF2E8E5),
    surfaceContainerHighest = Color(0xFFEDE2DF),
    outline = Color(0xFF857271),
    outlineVariant = Color(0xFFDACAC7),
    error = Color(0xFF9C1C12),
    onError = Color(0xFFFFFFFF),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFF3B5BC),
    onPrimary = Color(0xFF4B1320),
    primaryContainer = Color(0xFF622231),
    onPrimaryContainer = Color(0xFFFFDADC),
    secondary = Color(0xFFDDBFBE),
    onSecondary = Color(0xFF3F2A2B),
    secondaryContainer = Color(0xFF4C3738),
    onSecondaryContainer = Color(0xFFF9DDDC),
    tertiary = Color(0xFFDDBFBE),
    onTertiary = Color(0xFF3F2A2B),
    background = Color(0xFF181211),
    onBackground = Color(0xFFEDE0DE),
    surface = Color(0xFF181211),
    onSurface = Color(0xFFEDE0DE),
    surfaceVariant = Color(0xFF3A2F2E),
    onSurfaceVariant = Color(0xFFD5C3C1),
    surfaceContainerLowest = Color(0xFF120D0C),
    surfaceContainerLow = Color(0xFF211A19),
    surfaceContainer = Color(0xFF251D1C),
    surfaceContainerHigh = Color(0xFF302726),
    surfaceContainerHighest = Color(0xFF3B3130),
    outline = Color(0xFF9E8C8A),
    outlineVariant = Color(0xFF524443),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF680100),
)

/** Large words are set like the title of a book, or a label. Everything else is in the plain letters of the phone. */
private val WithSerifTitles = Typography().run {
    fun TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
    copy(
        displaySmall = displaySmall.serif(),
        headlineMedium = headlineMedium.serif(),
        headlineSmall = headlineSmall.serif(),
        titleLarge = titleLarge.serif(),
    )
}

@Composable
fun DejaBuTheme(isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(if (isDark) DarkColors else LightColors, typography = WithSerifTitles, content = content)
}

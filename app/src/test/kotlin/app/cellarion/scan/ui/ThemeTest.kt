package app.cellarion.scan.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/** Text that everybody can read: at least 4.5 to 1, the number of WCAG AA. */
class ThemeTest {
    @Test
    fun `every text can be read on its ground, in light and in dark`() {
        for ((theme, colors) in mapOf("light" to LightColors, "dark" to DarkColors)) {
            for ((pair, contrast) in contrasts(colors)) {
                assertTrue(contrast >= 4.5, "$theme: $pair is only %.1f to 1".format(contrast))
            }
        }
    }

    private fun contrasts(colors: ColorScheme): Map<String, Double> = with(colors) {
        val grounds = mapOf("surface" to surface, "container" to surfaceContainer, "sheet" to surfaceContainerLow)
        val texts = mapOf("text" to onSurface, "small text" to onSurfaceVariant, "primary" to primary, "error" to error)
        grounds.flatMap { (groundName, ground) ->
            texts.map { (textName, text) -> "$textName on $groundName" to contrast(text, ground) }
        }.toMap() + mapOf(
            "text on a button" to contrast(onPrimary, primary),
            "text on the likeliest wine" to contrast(onPrimaryContainer, primaryContainer),
            "text on a chosen chip" to contrast(onSecondaryContainer, secondaryContainer),
        )
    }

    private fun contrast(one: Color, other: Color): Double {
        val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
        return (light + 0.05) / (dark + 0.05)
    }
}

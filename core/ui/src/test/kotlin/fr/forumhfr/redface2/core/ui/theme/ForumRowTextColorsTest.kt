package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #1824 — a faded row stays readable, and stays apart from an unread one, in every scheme the app
 * builds. The Android system colours (dynamic colour) take another path and are not covered.
 */
class ForumRowTextColorsTest {

    @Test
    fun `every style keeps both texts legible and faded titles distinct in every scheme`() {
        for ((name, scheme) in selectableSchemes) {
            for (style in ForumRowTextStyle.entries) {
                val faded = forumRowTextColors(true, scheme, style)
                val plain = forumRowTextColors(false, scheme, style)
                val surface = scheme.surface
                for ((state, colors) in listOf("faded" to faded, "plain" to plain)) {
                    val title = contrastRatio(colors.title.compositeOver(surface), surface)
                    val metadata = contrastRatio(colors.metadata.compositeOver(surface), surface)
                    assertTrue("$name $style $state title $title", title >= MIN_TEXT_CONTRAST)
                    assertTrue("$name $style $state metadata $metadata", metadata >= MIN_TEXT_CONTRAST)
                }
                val gap = contrastRatio(faded.title.compositeOver(surface), plain.title.compositeOver(surface))
                assertTrue("$name $style read/unread $gap", gap >= MIN_STATE_CONTRAST)
            }
        }
    }

    @Test
    fun `standard keeps the original roles and fixed opacities`() = selectableSchemes.forEach { (name, scheme) ->
        val dark = scheme.surface.luminance() < 0.5f
        assertEquals(
            name,
            ForumRowTextColors(title = scheme.onSurface, metadata = scheme.onSurfaceVariant),
            forumRowTextColors(false, scheme, ForumRowTextStyle.STANDARD),
        )
        assertEquals(
            name,
            ForumRowTextColors(
                title = scheme.onSurface.copy(alpha = if (dark) 0.53f else 0.63f),
                metadata = scheme.onSurfaceVariant.copy(alpha = if (dark) 0.62f else 0.80f),
            ),
            forumRowTextColors(true, scheme, ForumRowTextStyle.STANDARD),
        )
    }

    @Test
    fun `new styles use the least opacity reaching each target including unfaded metadata`() {
        for ((name, scheme) in selectableSchemes) {
            val surface = scheme.surface
            val dark = surface.luminance() < 0.5f
            val title = if (dark) Color.White else scheme.onSurface
            for (style in listOf(ForumRowTextStyle.PROMINENT_TITLES, ForumRowTextStyle.REDFACE1)) {
                val plain = forumRowTextColors(false, scheme, style)
                val faded = forumRowTextColors(true, scheme, style)
                assertEquals("$name $style", title, plain.title)
                assertEquals("$name $style", title, faded.title.copy(alpha = 1f))
                assertEquals("$name $style", scheme.onSurfaceVariant, plain.metadata.copy(alpha = 1f))
                assertEquals("$name $style", scheme.onSurfaceVariant, faded.metadata.copy(alpha = 1f))
                assertTarget("$name $style metadata", plain.metadata, surface, if (dark) 7f else 6f)
                assertTarget("$name $style faded title", faded.title, surface, 4.75f)
                assertTarget("$name $style faded metadata", faded.metadata, surface, 4.6f)
            }
        }
    }

    @Test
    fun `unreachable contrast keeps full opacity`() {
        assertEquals(1f, opacityForContrast(Color.LightGray, Color.White, 7f), 0f)
    }

    private fun assertTarget(name: String, color: Color, surface: Color, target: Float) {
        val ratio = contrastRatio(color.compositeOver(surface), surface)
        if (color.alpha < 1f) assertTrue("$name $ratio", ratio in target..(target + 0.3f))
        val lower = color.copy(alpha = color.alpha - 1f / 255)
        assertTrue("$name could be dimmer", contrastRatio(lower.compositeOver(surface), surface) < target)
    }

    /** WCAG 2.x contrast ratio from the relative luminance of the two colours. */
    private fun contrastRatio(first: Color, second: Color): Float {
        val l1 = first.luminance()
        val l2 = second.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5f

        /** The tinted dark scheme sits at 3.00: a floor at 3 would only test the rounding. */
        const val MIN_STATE_CONTRAST = 2.9f

        val customAccents = listOf(
            0x000000, 0xFFFFFF, 0xFFFF00, 0x00FFFF, 0xFF00FF, 0x00FF00, 0x0000FF, 0xFF0000, 0x808080,
        ).map(ThemeAccent::Custom)

        val selectableSchemes: List<Pair<String, ColorScheme>> = (
            AccentPreset.entries.map(ThemeAccent::Preset) + customAccents
            ).flatMap { accent ->
            LightSurfaceTone.entries.map { tone ->
                "$accent light $tone" to buildRedfaceColorScheme(
                    RedfaceColorSchemeOptions(accent = accent, darkTheme = false, lightSurfaceTone = tone),
                )
            } + listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED).map { tone ->
                "$accent dark $tone" to buildRedfaceColorScheme(
                    RedfaceColorSchemeOptions(accent = accent, darkTheme = true, darkSurfaceTone = tone),
                )
            }
        }
    }
}

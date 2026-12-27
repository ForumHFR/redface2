package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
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
    fun `the texts of a read row stay readable in every scheme`() = assertEveryScheme(MIN_TEXT_CONTRAST) { scheme ->
        val read = forumRowTextColors(faded = true, scheme = scheme)
        listOf(
            "title" to contrastRatio(read.title.compositeOver(scheme.surface), scheme.surface),
            "metadata" to contrastRatio(read.metadata.compositeOver(scheme.surface), scheme.surface),
        )
    }

    @Test
    fun `a read title is told from an unread one in every scheme`() = assertEveryScheme(MIN_STATE_CONTRAST) { scheme ->
        val read = forumRowTextColors(faded = true, scheme = scheme).title.compositeOver(scheme.surface)
        val unread = forumRowTextColors(faded = false, scheme = scheme).title
        listOf("read/unread title" to contrastRatio(read, unread))
    }

    @Test
    fun `a row that is not faded keeps the plain roles`() = selectableSchemes.forEach { (name, scheme) ->
        assertEquals(
            name,
            ForumRowTextColors(title = scheme.onSurface, metadata = scheme.onSurfaceVariant),
            forumRowTextColors(faded = false, scheme = scheme),
        )
    }

    private fun assertEveryScheme(minimum: Float, ratios: (ColorScheme) -> List<Pair<String, Float>>) {
        val failures = selectableSchemes.flatMap { (name, scheme) ->
            ratios(scheme).filter { (_, ratio) -> ratio < minimum }.map { (what, ratio) -> "$name / $what: $ratio" }
        }
        assertTrue("contrast below $minimum:\n${failures.joinToString("\n")}", failures.isEmpty())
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
            } + DarkSurfaceTone.entries.map { tone ->
                "$accent dark $tone" to buildRedfaceColorScheme(
                    RedfaceColorSchemeOptions(accent = accent, darkTheme = true, darkSurfaceTone = tone),
                )
            }
        }
    }
}

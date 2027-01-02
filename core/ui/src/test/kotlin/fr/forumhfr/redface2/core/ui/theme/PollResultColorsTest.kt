package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #1399 — the filled part of a poll bar must be told from its track, and the three kinds of rows from
 * each other, in every scheme the user can pick: each accent, each surface tone, and the seasonal look.
 */
class PollResultColorsTest {

    @Test
    fun `the fill of an option stands out from its track in every scheme`() {
        val failures = selectableSchemes.flatMap { (name, scheme) ->
            listOf(PollResultRole.LEADING, PollResultRole.REGULAR).mapNotNull { role ->
                val colors = pollResultColors(role, scheme)
                val ratio = contrastRatio(colors.fill, colors.track)
                "$name / $role: $ratio".takeIf { ratio < MIN_GRAPHIC_CONTRAST }
            }
        }

        assertTrue("contrast below $MIN_GRAPHIC_CONTRAST:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun `leading, regular and blank fills stay distinct in every scheme`() {
        val failures = selectableSchemes.flatMap { (name, scheme) ->
            val fills = PollResultRole.entries.map { role -> role to pollResultColors(role, scheme).fill }
            fills.flatMapIndexed { index, (roleA, a) ->
                fills.drop(index + 1).mapNotNull { (roleB, b) ->
                    val distance = rgbDistance(a, b)
                    "$name / $roleA vs $roleB: $distance".takeIf { distance < MIN_FILL_DISTANCE }
                }
            }
        }

        assertTrue("fills closer than $MIN_FILL_DISTANCE:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    /** WCAG 2.x contrast ratio from the relative luminance of the two colours. */
    private fun contrastRatio(first: Color, second: Color): Float {
        val l1 = first.luminance()
        val l2 = second.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }

    private fun rgbDistance(first: Color, second: Color): Float {
        val red = first.red - second.red
        val green = first.green - second.green
        val blue = first.blue - second.blue
        return sqrt(red * red + green * green + blue * blue)
    }

    private companion object {
        /** WCAG 2.x minimum for graphical objects (1.4.11). */
        const val MIN_GRAPHIC_CONTRAST = 3f

        /** Same floor as the lag pills: still distinct in hue when two fills share a luminance. */
        const val MIN_FILL_DISTANCE = 0.10f

        /** Extreme custom accents, plus the slate of the tertiary role itself. */
        val customAccents = listOf(0x000000, 0xFFFFFF, 0xFFFF00, 0x56616C).map(ThemeAccent::Custom)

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
        } + SeasonalDye.entries.map { dye ->
            val accent = when (dye.look) {
                SeasonalLook.CHRISTMAS -> AccentPreset.ROUGE_REDFACE1
                SeasonalLook.NEW_YEAR -> AccentPreset.BLUE
            }
            val base = RedfaceColorSchemeOptions(accent = ThemeAccent.Preset(accent), darkTheme = dye.dark)
            "seasonal $dye" to buildRedfaceColorScheme(base).dyed(dye)
        }
    }
}

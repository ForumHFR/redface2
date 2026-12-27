package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #221 — pure-JVM guard on [creatorSheenStops]: the gold sheen gradient must always produce strictly
 * increasing colour stops, including at the band's extremities where a naive build duplicates an
 * endpoint (`travel = 0` puts the band's right edge exactly on `0f`; `travel = 1` puts its left edge
 * exactly on `1f`). `Brush.linearGradient` rejects out-of-order or duplicate stops, so this invariant is
 * what keeps the animation from crashing mid-sweep.
 */
class CreatorHighlightTest {

    private val base = Color(0xFF8F5600)
    private val highlight = Color(0xFFFFC233)

    @Test
    fun `stops are strictly increasing across the whole sweep`() {
        // 101 evenly-spaced samples so the loop lands EXACTLY on both extremities (travel=0f at i=0,
        // travel=1f at i=100) — those are the degenerate cases (band edge on 0f / 1f) the strict
        // (0, 1) guards must keep from duplicating an endpoint.
        (0..SAMPLES).forEach { i ->
            val travel = i.toFloat() / SAMPLES
            val stops = creatorSheenStops(travel, base, highlight)
            for (j in 1 until stops.size) {
                assertTrue(
                    "stops not strictly increasing at travel=$travel: ${stops.map { it.first }}",
                    stops[j].first > stops[j - 1].first,
                )
            }
        }
    }

    @Test
    fun `the gradient always spans the full 0f to 1f range`() {
        listOf(0f, 0.1f, 0.5f, 0.9f, 1f).forEach { travel ->
            val stops = creatorSheenStops(travel, base, highlight)
            assertEquals("first stop at travel=$travel", 0f, stops.first().first)
            assertEquals("last stop at travel=$travel", 1f, stops.last().first)
        }
    }

    @Test
    fun `mid-sweep carries a highlight band, extremities rest on base gold`() {
        // At travel=0.5 the band centre sits in the middle of the text, so the highlight colour is present.
        assertTrue(creatorSheenStops(0.5f, base, highlight).any { it.second == highlight })
        // At the extremities the band has slid off the text: only base gold remains.
        assertTrue(creatorSheenStops(0f, base, highlight).all { it.second == base })
        assertTrue(creatorSheenStops(1f, base, highlight).all { it.second == base })
    }

    @Test
    fun `without motion both metals read as text on any background, gradient included`() {
        anyBackground().forEach { background ->
            PseudoSheen.entries.forEach { sheen ->
                val worst = pseudoSheenColors(sheen, background).sweep().minOf { contrastRatio(it, background) }
                assertTrue("$sheen on $background: $worst", worst >= MIN_TEXT_CONTRAST)
            }
        }
    }

    @Test
    fun `in motion the base reads as text and the glint never vanishes, on any background`() {
        anyBackground().forEach { background ->
            PseudoSheen.entries.forEach { sheen ->
                val metal = movingSheenColors(sheen, background)
                val base = contrastRatio(metal.base, background)
                assertTrue("$sheen base on $background: $base", base >= MIN_TEXT_CONTRAST)
                val worst = metal.sweep().minOf { contrastRatio(it, background) }
                assertTrue("$sheen glint on $background: $worst", worst >= MIN_GLINT_CONTRAST)
            }
        }
    }

    @Test
    fun `in motion the glint stands out on the light headers of the app`() {
        listOf(Color.White, Color(0xFFFFDAD9), Color(0xFFFFDBD2)).forEach { background ->
            PseudoSheen.entries.forEach { sheen ->
                val metal = movingSheenColors(sheen, background)
                val gap = contrastRatio(metal.base, metal.highlight)
                assertTrue("$sheen on $background: $gap", gap >= MIN_LIGHT_GLINT_GAP)
            }
        }
    }

    @Test
    fun `on a dark background the metal is the same with and without motion`() {
        PseudoSheen.entries.forEach { sheen ->
            assertEquals(pseudoSheenColors(sheen, Color.Black), movingSheenColors(sheen, Color.Black))
        }
    }

    private fun anyBackground(): List<Color> {
        val levels = (0..RGB_STEPS).map { it.toFloat() / RGB_STEPS }
        return levels.flatMap { red ->
            levels.flatMap { green -> levels.map { blue -> Color(red, green, blue) } }
        }
    }

    /** Shades painted between both ends: a gradient mixes the sRGB components. */
    private fun PseudoSheenColors.sweep(): List<Color> = (0..SWEEP_STEPS).map { step ->
        val t = step.toFloat() / SWEEP_STEPS
        fun mix(from: Float, to: Float) = from + (to - from) * t
        Color(mix(base.red, highlight.red), mix(base.green, highlight.green), mix(base.blue, highlight.blue))
    }

    @Test
    fun `the sweep stays visible wherever the background leaves room for it`() {
        val pink = Color(0xFFFFB3B1) // vivid header of the dark rose theme, where both golds met
        listOf(pink, Color(0xFF1B6B3F), Color(0xFFDDE8B0), Color.White, Color.Black).forEach { background ->
            PseudoSheen.entries.forEach { sheen ->
                listOf(pseudoSheenColors(sheen, background), movingSheenColors(sheen, background)).forEach { metal ->
                    val gap = contrastRatio(metal.base, metal.highlight)
                    assertTrue("$sheen on $background: $gap", gap >= MIN_SWEEP_CONTRAST)
                }
            }
        }
    }

    @Test
    fun `a readable metal keeps its own colours`() {
        val gold = pseudoSheenColors(PseudoSheen.GOLD, Color.Black)

        assertEquals(Color(0xFFD4AF37), gold.base)
        assertEquals(Color(0xFFFFE9A8), gold.highlight)
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val light = maxOf(first.luminance(), second.luminance())
        val dark = minOf(first.luminance(), second.luminance())
        return (light + LUMINANCE_OFFSET) / (dark + LUMINANCE_OFFSET)
    }

    private companion object {
        const val SAMPLES = 100
        const val RGB_STEPS = 8
        const val SWEEP_STEPS = 8
        const val MIN_TEXT_CONTRAST = 4.5f
        const val MIN_SWEEP_CONTRAST = 1.3f
        const val MIN_GLINT_CONTRAST = 1.2f
        const val MIN_LIGHT_GLINT_GAP = 3f
        const val LUMINANCE_OFFSET = 0.05f
    }
}

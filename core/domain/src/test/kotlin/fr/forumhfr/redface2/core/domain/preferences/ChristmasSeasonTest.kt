package fr.forumhfr.redface2.core.domain.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChristmasSeasonTest {

    private val chosen = ThemeColorPreferences(
        accent = ThemeAccent.Preset(AccentPreset.BLUE),
        darkSurfaceTone = DarkSurfaceTone.AMOLED,
        dynamicColorEnabled = true,
        christmasSweater = true,
    )

    @Test
    fun `the season runs from December 21st to January 6th included`() {
        assertFalse(isChristmasSeason(LocalDate.of(2026, 12, 20)))
        assertTrue(isChristmasSeason(LocalDate.of(2026, 12, 21)))
        assertTrue(isChristmasSeason(LocalDate.of(2026, 12, 31)))
        assertTrue(isChristmasSeason(LocalDate.of(2027, 1, 6)))
        assertFalse(isChristmasSeason(LocalDate.of(2027, 1, 7)))
    }

    @Test
    fun `in season the sweater forces the red accent and keeps the surface tones`() {
        val rendered = chosen.forSeason(LocalDate.of(2026, 12, 24))

        assertEquals(ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1), rendered.accent)
        assertFalse(rendered.dynamicColorEnabled)
        assertEquals(DarkSurfaceTone.AMOLED, rendered.darkSurfaceTone)
    }

    @Test
    fun `out of season the stored colours are rendered untouched`() {
        val date = LocalDate.of(2027, 1, 7)

        assertFalse(chosen.christmasSweaterActive(date))
        assertEquals(chosen, chosen.forSeason(date))
    }

    @Test
    fun `without a choice it comes by itself from December 24th to 26th only`() {
        val untouched = chosen.copy(christmasSweater = null)
        val activeDays = (21..31).filter { untouched.christmasSweaterActive(LocalDate.of(2026, 12, it)) }

        assertEquals(listOf(24, 25, 26), activeDays)
        assertFalse(untouched.christmasSweaterActive(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `switched off, nothing changes in season`() {
        val plain = chosen.copy(christmasSweater = false)

        assertEquals(plain, plain.forSeason(LocalDate.of(2026, 12, 24)))
    }
}

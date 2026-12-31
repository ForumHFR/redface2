package fr.forumhfr.redface2.core.domain.preferences

import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook.CHRISTMAS
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook.NEW_YEAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

        assertNull(chosen.seasonalLook(date))
        assertEquals(chosen, chosen.forSeason(date))
    }

    @Test
    fun `without a choice it comes by itself from December 24th to 26th only`() {
        val untouched = chosen.copy(christmasSweater = null)

        val sweaterDays = seasonDays.filter { untouched.seasonalLook(it) == CHRISTMAS }
        assertEquals(listOf(24, 25, 26), sweaterDays.map { it.dayOfMonth })
    }

    @Test
    fun `switched off, nothing changes in season`() {
        val plain = chosen.copy(christmasSweater = false)

        assertEquals(plain, plain.forSeason(LocalDate.of(2026, 12, 24)))
    }

    @Test
    fun `New Year comes by itself for two days`() {
        val untouched = chosen.copy(christmasSweater = null)

        assertEquals(listOf(NewYearEve, NewYearDay), seasonDays.filter { untouched.seasonalLook(it) == NEW_YEAR })
        assertNull(untouched.seasonalLook(NewYearEve.minusDays(1)))
        assertNull(untouched.seasonalLook(NewYearDay.plusDays(1)))
    }

    @Test
    fun `New Year takes over from the chosen sweater, which comes back afterwards`() {
        val looks = List(4) { chosen.seasonalLook(NewYearEve.plusDays(it - 1L)) }

        assertEquals(listOf(CHRISTMAS, NEW_YEAR, NEW_YEAR, CHRISTMAS), looks)
        assertEquals(ThemeAccent.Preset(AccentPreset.BLUE), chosen.forSeason(NewYearDay).accent)
        assertEquals(ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1), chosen.forSeason(NewYearDay.plusDays(1)).accent)
    }

    @Test
    fun `a refused sweater refuses New Year too`() {
        val plain = chosen.copy(christmasSweater = false)

        assertTrue(seasonDays.all { plain.seasonalLook(it) == null && plain.forSeason(it) == plain })
    }

    @Test
    fun `the fireworks have their day, and it is not December 31st`() {
        assertEquals(listOf(NewYearDay), seasonDays.filter(::isNewYearDay))
    }

    private companion object {
        val NewYearEve: LocalDate = LocalDate.of(2026, 12, 31)
        val NewYearDay: LocalDate = LocalDate.of(2027, 1, 1)
        val seasonDays: List<LocalDate> = List(20) { LocalDate.of(2026, 12, 19).plusDays(it.toLong()) }
    }
}

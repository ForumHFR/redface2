package fr.forumhfr.redface2.core.domain.preferences

import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

private const val LAST_JANUARY_DAY = 6
private val ForumZone: ZoneId = ZoneId.of("Europe/Paris")

/** Today on the forum's clock, so the seasonal look ends at the same time for everyone. */
fun forumToday(): LocalDate = LocalDate.now(ForumZone)

/** The « pull moche » look exists from December 1st to January 6th, both included. */
fun isChristmasSeason(date: LocalDate): Boolean =
    date.month == Month.DECEMBER || (date.month == Month.JANUARY && date.dayOfMonth <= LAST_JANUARY_DAY)

/** Opt-in AND in season: out of season the stored choice has no visible effect. */
fun ThemeColorPreferences.christmasSweaterActive(today: LocalDate): Boolean =
    christmasSweater && isChristmasSeason(today)

/**
 * Colours actually rendered. The sweater forces the Redface red accent and leaves the stored accent,
 * system colours and surface tones untouched, so they come back by themselves after the season.
 */
fun ThemeColorPreferences.forSeason(today: LocalDate): ThemeColorPreferences =
    if (christmasSweaterActive(today)) {
        copy(accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1), dynamicColorEnabled = false)
    } else {
        this
    }

package fr.forumhfr.redface2.core.domain.preferences

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

private const val FIRST_DECEMBER_DAY = 21
private const val LAST_JANUARY_DAY = 6
private val AutomaticDecemberDays = 24..26
private val ForumZone: ZoneId = ZoneId.of("Europe/Paris")

/** Today on the forum's clock, so the seasonal look ends at the same time for everyone. */
fun forumToday(): LocalDate = LocalDate.now(ForumZone)

/** Emits the day of [clock], then each following day at its midnight. */
fun forumDays(clock: Clock): Flow<LocalDate> = flow {
    while (true) {
        val now = clock.instant().atZone(clock.zone)
        val day = now.toLocalDate()
        emit(day)
        val midnight = day.plusDays(1).atStartOfDay(clock.zone)
        delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
    }
}

/** The « pull moche » look exists from December 21st to January 6th, both included. */
fun isChristmasSeason(date: LocalDate): Boolean =
    (date.month == Month.DECEMBER && date.dayOfMonth >= FIRST_DECEMBER_DAY) ||
        (date.month == Month.JANUARY && date.dayOfMonth <= LAST_JANUARY_DAY)

/**
 * In season, the user's own choice wins. Without one, the look comes by itself from December 24th to
 * 26th. Out of season nothing is shown, whatever is stored.
 */
fun ThemeColorPreferences.christmasSweaterActive(today: LocalDate): Boolean =
    isChristmasSeason(today) &&
        (christmasSweater ?: (today.month == Month.DECEMBER && today.dayOfMonth in AutomaticDecemberDays))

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

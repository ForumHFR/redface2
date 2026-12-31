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
private const val NEW_YEAR_EVE = 31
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

/** Seasonal looks are offered from December 21st to January 6th, both included. */
fun isChristmasSeason(date: LocalDate): Boolean =
    (date.month == Month.DECEMBER && date.dayOfMonth >= FIRST_DECEMBER_DAY) ||
        (date.month == Month.JANUARY && date.dayOfMonth <= LAST_JANUARY_DAY)

/**
 * In season, the user's own choice wins. Without one, the look comes by itself from December 24th to
 * 26th. Out of season nothing is shown, whatever is stored.
 */
private fun ThemeColorPreferences.christmasSweaterActive(today: LocalDate): Boolean =
    isChristmasSeason(today) &&
        (christmasSweater ?: (today.month == Month.DECEMBER && today.dayOfMonth in AutomaticDecemberDays))

/** An occasion that dresses the app up for a few days. One at a time: the shortest wins. */
enum class SeasonalLook { CHRISTMAS, NEW_YEAR }

/** December 31st and January 1st. */
fun isNewYear(date: LocalDate): Boolean =
    (date.month == Month.DECEMBER && date.dayOfMonth == NEW_YEAR_EVE) || isNewYearDay(date)

/** The day of the fireworks. On December 31st only the top bar moves before the very last second. */
fun isNewYearDay(date: LocalDate): Boolean = date.month == Month.JANUARY && date.dayOfMonth == 1

/**
 * The look of [today], if any. New Year comes by itself and takes over from the sweater for two days; a
 * recorded refusal covers every occasion.
 */
fun ThemeColorPreferences.seasonalLook(today: LocalDate): SeasonalLook? = when {
    isNewYear(today) -> SeasonalLook.NEW_YEAR.takeIf { christmasSweater != false }
    christmasSweaterActive(today) -> SeasonalLook.CHRISTMAS
    else -> null
}

/**
 * Colours actually rendered. A look sets its own accent and leaves the stored accent, system colours
 * and surface tones untouched, so they come back by themselves after the season.
 */
fun ThemeColorPreferences.forSeason(today: LocalDate): ThemeColorPreferences =
    when (seasonalLook(today)) {
        SeasonalLook.CHRISTMAS -> withAccent(AccentPreset.ROUGE_REDFACE1)
        SeasonalLook.NEW_YEAR -> withAccent(AccentPreset.BLUE)
        null -> this
    }

private fun ThemeColorPreferences.withAccent(preset: AccentPreset): ThemeColorPreferences =
    copy(accent = ThemeAccent.Preset(preset), dynamicColorEnabled = false)

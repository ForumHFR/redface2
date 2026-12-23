package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import java.time.Clock
import java.time.Instant
import java.time.Year
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PostDateZone: ZoneId = ZoneId.of("Europe/Paris")
private val CurrentYearFormatter = postDateFormatter("dd/MM HH'h'mm:ss")
private val CurrentYearShortFormatter = postDateFormatter("dd/MM HH'h'mm")
private val OtherYearFormatter = postDateFormatter("dd/MM/yy HH'h'mm")
private val CurrentYearDayFormatter = postDateFormatter("dd/MM")
private val OtherYearDayFormatter = postDateFormatter("dd/MM/yy")
private val FullFormatter = postDateFormatter("dd/MM/yyyy HH:mm:ss")

/** Clock that decides which year a post header leaves out. Tests pin it to keep their dates stable. */
val LocalPostDateClock = staticCompositionLocalOf<Clock> { Clock.systemUTC() }

/**
 * The date line of a post header. When the header lacks room, [short] drops the seconds and [day] the
 * time. [full] is what accessibility services read once something is left out.
 */
@Immutable
data class PostHeaderDate(
    val text: String,
    val short: String = text,
    val day: String = short,
    val full: String = text,
)

/** Current year: `29/12 12h12:12`. Any other year: `29/12/25 12h12`. */
internal fun postHeaderDate(date: Instant, now: Instant): PostHeaderDate {
    val full = FullFormatter.format(date)
    if (Year.from(date.atZone(PostDateZone)) != Year.from(now.atZone(PostDateZone))) {
        return PostHeaderDate(OtherYearFormatter.format(date), day = OtherYearDayFormatter.format(date), full = full)
    }
    return PostHeaderDate(
        text = CurrentYearFormatter.format(date),
        short = CurrentYearShortFormatter.format(date),
        day = CurrentYearDayFormatter.format(date),
        full = full,
    )
}

@Composable
fun rememberPostHeaderDate(date: Instant): PostHeaderDate {
    val clock = LocalPostDateClock.current
    return remember(date, clock) { postHeaderDate(date, clock.instant()) }
}

private fun postDateFormatter(pattern: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(pattern, Locale.FRANCE).withZone(PostDateZone)

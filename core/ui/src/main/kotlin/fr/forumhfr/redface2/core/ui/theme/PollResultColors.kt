package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Kind of row in the results of a poll. */
enum class PollResultRole { LEADING, REGULAR, BLANK }

/** Colours of a poll result row: the filled part of its bar, the bar's track, and the texts above. */
data class PollResultColors(
    val fill: Color,
    val track: Color,
    val content: Color,
)

/**
 * #1399 — role → colours of a poll result row in the current scheme.
 *
 * The fills take solid accent roles. The `*Container` roles share the tone of `surfaceVariant`, so on
 * that track they only differed by hue and the bars could not be read.
 */
@Composable
fun pollResultColors(role: PollResultRole): PollResultColors = pollResultColors(role, MaterialTheme.colorScheme)

/** Pure mapping, extracted for JVM coverage against every scheme the user can pick. */
internal fun pollResultColors(role: PollResultRole, scheme: ColorScheme): PollResultColors = when (role) {
    PollResultRole.LEADING ->
        PollResultColors(fill = scheme.primary, track = scheme.surfaceVariant, content = scheme.onSurface)
    PollResultRole.REGULAR ->
        PollResultColors(fill = scheme.tertiary, track = scheme.surfaceVariant, content = scheme.onSurfaceVariant)
    PollResultRole.BLANK ->
        PollResultColors(fill = scheme.outline, track = scheme.surfaceVariant, content = scheme.onSurfaceVariant)
}

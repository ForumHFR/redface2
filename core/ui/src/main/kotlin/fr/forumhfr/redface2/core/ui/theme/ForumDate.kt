package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.domain.preferences.forumDays
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** The forum's current date, refreshed at midnight and whenever the app comes back to the front. */
@Composable
fun rememberForumToday(clock: Clock = Clock.system(ZoneId.of("Europe/Paris"))): LocalDate {
    val days = remember { forumDays(clock) }
    val today by days.collectAsStateWithLifecycle(initialValue = LocalDate.now(clock))
    return today
}

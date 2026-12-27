package fr.forumhfr.redface2.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import java.time.Instant

/**
 * Read marks of the private-message inbox. In memory only: they are private metadata, purged on every
 * session change by [RedfaceApp] and never saved, but they survive an activity recreation.
 */
internal class PrivateMessageReadState : ViewModel() {
    var readDates by mutableStateOf(emptyMap<Int, Instant>())
    var multiRecipient by mutableStateOf(emptySet<Int>())
    var unreadOnOpen by mutableStateOf(emptySet<Int>())
    var openDates by mutableStateOf(emptyMap<Int, Instant>())
    var lastReconciledGeneration by mutableIntStateOf(0)
}

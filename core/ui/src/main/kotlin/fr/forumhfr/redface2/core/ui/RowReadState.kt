package fr.forumhfr.redface2.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.forumhfr.redface2.core.model.Flag

/**
 * What the reader has seen of a forum-list row (#1824). Read rows are the marked ones, so « not known
 * as unread » is not enough to call a row read: [UNKNOWN] must neither look nor sound read.
 */
enum class RowReadState { UNREAD, READ, UNKNOWN }

/**
 * Read state of a drapeau, shared by the list and the swipe preview. It is [RowReadState.UNKNOWN] for
 * a Super topic the server never returned, and for a moved favorite whose cached position is stale,
 * unless that favorite is already known as unread.
 */
fun Flag.rowReadState(): RowReadState = when {
    !resolvedFromServer -> RowReadState.UNKNOWN
    hasUnread -> RowReadState.UNREAD
    isPositionStale -> RowReadState.UNKNOWN
    else -> RowReadState.READ
}

/** What TalkBack says of the state, or `null` when there is nothing true to say. */
@Composable
internal fun RowReadState.spokenState(): String? = when (this) {
    RowReadState.UNREAD -> stringResource(R.string.row_state_unread)
    RowReadState.READ -> stringResource(R.string.row_state_read)
    RowReadState.UNKNOWN -> null
}

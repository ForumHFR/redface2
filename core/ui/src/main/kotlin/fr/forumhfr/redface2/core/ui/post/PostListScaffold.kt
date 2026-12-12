package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import fr.forumhfr.redface2.core.ui.list.LazyListScrollbar

/**
 * #300/#351 — the post-list overlay shared by the topic page and the private-message thread page: a
 * scrollable [LazyColumn] with the auto-hiding [LazyListScrollbar] riding its right edge, OUTSIDE the
 * scrolled element so the scrollbar stays put while the list (and any swipe-follow translation on it)
 * moves.
 *
 * Deliberately thin (ADR-013 — share the components, not the screens):
 *  - [contentPadding] and [verticalArrangement] have **no defaults**: the two screens use different
 *    feature-owned geometries (both mode-switched: `TopicListLayout.kt`, and the MP's
 *    `ThreadListLayout.kt` since #1046/#1050), so forcing every call-site to pass them keeps c1
 *    from silently changing either screen's spacing.
 *  - Each reader owns its swipe and pull-to-refresh gestures and moves the whole scaffold.
 *  - [page] isolates lazy item state such as selection. Only folds survive a page round trip,
 *    in a separate reader-wide store shared with the passive neighbour.
 *  - [showScrollbar] lets both readers place their single scrollbar outside the moving panes.
 *    Both hosts use [LazyListScrollbar], which observes the user's visibility preference.
 *  - [onScrollbarDragStateChanged] exposes the fast-scroll producer to feature-owned position
 *    persistence. It stays true through the final programmatic seek's idle frame, so that seek is
 *    never mistaken for a user list-scroll settle.
 */
@Composable
@Suppress("LongParameterList") // Shared list host: state, geometry, modifiers and behavior hooks.
fun PostListScaffold(
    listState: LazyListState,
    contentPadding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    page: Int = 1,
    showScrollbar: Boolean = true,
    // #182/#1040 — either reader's magnifier suspends native list scrolling while zoomed (the
    // vertical axis is then driven programmatically via dispatchRawDelta).
    userScrollEnabled: Boolean = true,
    onScrollbarDragStateChanged: (Boolean) -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        val folds = LocalPostFolds.current ?: rememberSaveable(saver = PostFolds.Saver) { PostFolds() }
        CompositionLocalProvider(LocalPostFolds provides folds, LocalFoldPath provides page.toString()) {
            key(page) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(listModifier),
                    contentPadding = contentPadding,
                    verticalArrangement = verticalArrangement,
                    userScrollEnabled = userScrollEnabled,
                    content = content,
                )
            }
        }
        if (showScrollbar) {
            LazyListScrollbar(
                listState = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
                onDragStateChanged = onScrollbarDragStateChanged,
            )
        }
    }
}

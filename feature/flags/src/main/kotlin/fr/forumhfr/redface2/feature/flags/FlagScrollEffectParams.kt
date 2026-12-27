package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.model.FlagType

internal data class FlagScrollEffectParams(
    val selectedTab: FlagTab,
    val renderedTab: FlagTab,
    val tabUnreadFilter: Pair<FlagTab, Boolean>,
    val recallListToTop: Boolean,
    val returningTab: FlagTab?,
)

/**
 * #546 — after a tab switch or an opt-in topic return, the cache may be visible before new rows arrive.
 * Forget the previous first key before the new data is measured, only if the reader is still at
 * rest at the top. A late refresh must not cancel a drag or move a reader who has scrolled away.
 */
@Composable
internal fun KeepFlagLandingAtTop(body: FlagsBodyState, list: LazyListState?) {
    // Track the actual body switch, including a picker selection before measurement. A route
    // mount alone does not count as a switch.
    var previousTab by remember { mutableStateOf(body.selectedTab) }
    val switched = remember(body.selectedTab) { previousTab != body.selectedTab }
    SideEffect { previousTab = body.selectedTab }
    val keepAtTop = switched || body.keepTopicReturnAtTop
    if (!keepAtTop || list == null || body.searchQuery.isNotBlank()) return

    val first = body.firstRowKey() ?: return
    var previous by remember(list) { mutableStateOf(first) }
    SideEffect {
        if (previous != first && !list.isScrollInProgress && !list.canScrollBackward) {
            list.requestScrollToItem(0)
        }
        previous = first
    }
}

private fun FlagsBodyState.firstRowKey(): Any? {
    if (selectedTab == FlagTab.Dt) {
        return (dtListState as? DtListUiState.Content)?.items?.firstOrNull()?.threadId
    }
    return when (val content = (flagsState as? FlagsListUiState.Success)?.content) {
        is FlagsContent.Flat -> content.rows.firstOrNull()?.let { it.cat to it.topicId }
        is FlagsContent.Grouped -> content.sections.firstOrNull()?.catId
        null -> null
    }
}

/**
 * #603 audit fix — drives the per-tab scroll effects (filter-flip reset #385 + landing recall #546)
 * for the RENDERED tab's own list. #742: during a tab switch the selected tab can advance before
 * its list payload arrives, so effects wait until [FlagScrollEffectParams.selectedTab] and
 * [FlagScrollEffectParams.renderedTab] match before touching a [LazyListState]. Keying these effects
 * on the tab's own list (forTab) rather than forType(flagType) stops DT/Super (both flagType==null →
 * cyan) from recalling the hidden Cyan list and eroding the per-tab scroll preservation (#695).
 * Extracted from FlagsRoute so its null-guard / branches stay off the cyclomatic budget (detekt
 * limit 15).
 */
@Composable
internal fun FlagScrollEffects(
    params: FlagScrollEffectParams,
    listState: LazyListState?,
    onRecallConsumed: () -> Unit,
) {
    val ready = params.selectedTab == params.renderedTab
    // Saved along with the list positions: Réglages can change a filter while the lists are away.
    val seenFilters = rememberSaveable { hashMapOf<FlagType, Boolean>() }
    if (ready && listState != null && params.tabUnreadFilter.first == params.renderedTab) {
        FilterFlipScrollResetEffect(params.tabUnreadFilter, seenFilters, listState)
    }
    // Consume a reversal's one-shot recall even if the payload lags behind the spring.
    // Waiting for it could replay the recall after the returning reader has been unlocked.
    if (params.selectedTab == params.returningTab || (ready && listState == null)) {
        LaunchedEffect(params.recallListToTop) {
            if (params.recallListToTop) onRecallConsumed()
        }
    } else if (ready && listState != null) {
        RecallListToTopEffect(recall = params.recallListToTop, listState = listState, onConsumed = onRecallConsumed)
    }
}

/** Reset the origin's list on commit and let it follow prepends while it stays at the top. */
@Composable
internal fun rememberTopicReturnTab(
    viewModel: FlagsViewModel,
    isCurrentRoute: Boolean,
    account: String?,
    listStates: FlagTabListStates,
): FlagTab? {
    if (!isCurrentRoute) return null
    val recall by viewModel.topicReturnRecall.collectAsStateWithLifecycle()
    val origin = recall?.takeIf { it.account == account }
    var returnedTab by remember(viewModel, account) { mutableStateOf<FlagTab?>(null) }
    if (origin != null) {
        SideEffect {
            listStates.forTab(origin.tab)?.requestScrollToItem(0)
            returnedTab = origin.tab
            viewModel.consumeTopicReturnRecall(origin)
        }
    }
    return origin?.tab ?: returnedTab
}

/**
 * #385 — « +lus » left the first re-appearing topics hidden above the viewport: the list state
 * anchors on the first VISIBLE item's key, so rows inserted above it (read topics re-shown)
 * require a manual scroll up to be discovered. Reset the hoisted [listState] to the top when the
 * « non-lus uniquement » filter flips ON THE SAME TAB — the user just asked for a different topic
 * set, show it from the start. Tab switches keep the current behaviour (no reset).
 *
 * [tabUnreadFilter] is the ViewModel's ATOMIC (tab, unreadOnly) pair — each filter value is
 * pinned to the tab that produced it (`flatMapLatest`), so a tab switch can never be observed as
 * « new tab + stale filter » then « new tab + real filter », which this effect would misread as a
 * same-tab flip and reset the scroll on every switch (Codex review on PR #421).
 *
 * [seenFilters] holds the filter each list was last shown with, so a flip made in Réglages counts
 * too when the list comes back (#1827).
 */
@Composable
private fun FilterFlipScrollResetEffect(
    tabUnreadFilter: Pair<FlagTab, Boolean>,
    seenFilters: MutableMap<FlagType, Boolean>,
    listState: LazyListState,
) {
    LaunchedEffect(tabUnreadFilter) {
        val (tab, unreadOnly) = tabUnreadFilter
        val type = tab.flagType ?: return@LaunchedEffect
        val previous = seenFilters.put(type, unreadOnly)
        if (previous != null && previous != unreadOnly) {
            // #603 — pin the top across a few frames (NOT a single scrollToItem(0)): the « +lus » flip
            // re-inserts read topics ABOVE the key-anchored visible item (#385), and the re-filtered list
            // lands a frame after this effect runs (StateFlow → combine). A single, one-frame-late
            // scrollToItem(0) let those re-inserted rows flash UNDER the translucent overlaid top bar
            // before snapping home (« ça sursaute, une partie de la liste passe derrière la top bar »,
            // XaTriX). Re-asserting requestScrollToItem(0) per remeasure pins index 0 whichever frame the
            // new list arrives on — same robust path as the #546 tab-switch recall (Codex-confirmed).
            listState.pinFirstItemAcrossFrames()
        }
    }
}

// #603 — pin the first item to the top, re-asserting across [RECALL_TO_TOP_FRAMES] remeasures. Uses
// requestScrollToItem (not scrollToItem): it instructs the NEXT remeasure to ignore the key-based
// position restoration and place index 0 first, so it wins even when the list data lands a frame later
// (repository SharedFlow → combine/flatMapLatest). The top contentPadding is still honoured by layout —
// this is about timing + the key anchor, not the padding. Shared by the « +lus » filter flip
// (FilterFlipScrollResetEffect) and the #546 landing recall (RecallListToTopEffect).
private suspend fun LazyListState.pinFirstItemAcrossFrames() {
    repeat(RECALL_TO_TOP_FRAMES) {
        requestScrollToItem(0)
        withFrameNanos { }
    }
}

// #546 — number of consecutive frames over which the « recall to top » scroll is re-asserted after a
// landing auto-refresh. requestScrollToItem is per-remeasure and not durable, while the refreshed list
// can land a frame or two after the signal (repository SharedFlow → combine/flatMapLatest), so a small
// window covers the prepend whichever frame it arrives on. Three is generous for an in-memory emission
// and the loop always terminates, so the one-shot signal is always consumed (no rotation replay).
private const val RECALL_TO_TOP_FRAMES = 3

/**
 * #546 — recall the list to the top after a LANDING auto-refresh (app open / tab switch / resume): the
 * refresh prepends freshly-surfaced flags and a held scroll position would leave them off-screen
 * (« faut scroller vers le haut », tinc/Lt Ripley). Driven by a one-shot [recall] signal (consumed via
 * [onConsumed] once handled) rather than a replayable counter, so a rotation / route recreation does not
 * replay a stale scroll. Topic returns use [KeepFlagLandingAtTop] for late prepends.
 * Extracted off FlagsRoute to keep the screen under the detekt cyclomatic-complexity threshold.
 */
@Composable
private fun RecallListToTopEffect(recall: Boolean, listState: LazyListState, onConsumed: () -> Unit) {
    LaunchedEffect(recall) {
        if (recall) {
            // #546 — when the refresh prepends freshly-surfaced flags the old top row stays anchored and
            // the new rows sit above the viewport; pinFirstItemAcrossFrames re-asserts requestScrollToItem(0)
            // so the top wins whichever frame the new list lands on. Bounded so a no-change landing still
            // disarms the signal. Codex review #546.
            listState.pinFirstItemAcrossFrames()
            onConsumed()
        }
    }
}

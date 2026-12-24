package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

internal const val TOPIC_RESUME_MARKER_KEY = "topic-resume-marker"

internal fun LazyListState.firstVisibleItemKey(): Any? =
    layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex }?.key

/** A leading resume marker has its own row, so Compose can preserve the keyed post's offset. */
internal fun LazyListState.readingAnchor(placement: TopicPlacement): TopicScrollAnchor {
    val key = firstVisibleItemKey()
    val onMarker = key == TOPIC_RESUME_MARKER_KEY
    val postId = if (onMarker) placement.entryReadMarker?.targetId else key as? Int
    val posts = (placement.mode as? TopicUiState.Mode.Loaded)?.topic?.posts
    val markerIndex = placement.entryReadMarker?.takeIf { it.beforePost }?.targetId?.let { posts?.itemIndex(it) }
    val logicalIndex = if (markerIndex != null && firstVisibleItemIndex > markerIndex) {
        firstVisibleItemIndex - 1
    } else {
        firstVisibleItemIndex
    }
    val index = postId?.let { posts?.itemIndex(it) } ?: logicalIndex
    return TopicScrollAnchor(index, if (onMarker) 0 else firstVisibleItemScrollOffset, postId)
}

/** The same landing id may span a cache miss for the cited post and a different network list. */
internal data class TopicPlacement(
    val page: Int,
    val landingId: Long?,
    val mode: TopicUiState.Mode,
    val entryReadMarker: TopicUiState.EntryReadMarker?,
)

/** A step can use the measured rows of the exact same landing even if revalidation overtook
 * the spring. Post jumps still require the exact content in which the post was found.
 */
private fun TopicPlacement.matches(expected: TopicPlacement, pageStep: Boolean): Boolean {
    if (this == expected) return true
    val sameStep = pageStep && landingId != null && landingId == expected.landingId
    return sameStep && page == expected.page && (mode as? TopicUiState.Mode.Loaded)?.topic?.page == page
}

internal fun TopicUiState.placement(): TopicPlacement {
    val id = when (val phase = landing) {
        is TopicUiState.Landing.Pending -> phase.id
        is TopicUiState.Landing.Applied -> phase.id
        TopicUiState.Landing.None -> null
    }
    return TopicPlacement(request.page, id, mode, entryReadMarker)
}

/**
 * #895 étape 4 (PR 2, gate r1) — tracks the page the shared `LazyListState` is actually ALIGNED
 * with : content AND scroll position both belong to [alignedPage].
 *
 * With the in-VM page engine, a switch swaps the list CONTENT (state update — instantaneous on an
 * LRU snapshot) before its landing effect moves the scroll POSITION. Inside that window the list
 * shows the new page's content at the OLD page's offset, and the canonical page already points to
 * the new page — so a late fling settle (or the screen's disposal save) would record the OLD
 * page's coordinates under the NEW page. The alignment marker closes that window :
 *
 *  - [onLandingApplied] is called ONLY once a landing (entry restore, `ScrollToAnchor` /
 *    `ScrollToEndOfPage` / `ScrollToTop` / `ScrollToPost`) has been applied for a page — from
 *    that point the position genuinely describes that page ;
 *  - [synchronizeLanding] closes the gate for an observable pending landing and restores an
 *    acknowledged landing when this composition-local marker is recreated ;
 *  - [shouldPersist] gates every position persist (scroll-settle report, disposal save, tap-time
 *    departure anchors) : nothing is recorded while the list is not aligned with the CURRENT
 *    canonical page. A skipped persist just falls back to the engine's previous anchor for that
 *    page — never a corrupted one.
 *
 * Only placement drives composition. Persistence is still checked synchronously at departure.
 */
internal class TopicListAlignment {

    var placed by mutableStateOf<TopicPlacement?>(null)

    // The frame actually drawn can be older than the VM during a drag or a return spring.
    var displayed: TopicUiState? = null

    /** Capture only the active list, synchronously before switchToPage takes ownership. */
    fun selectPage(model: TopicViewModel, list: LazyListState, target: Int) {
        val current = model.state.value
        val frame = displayed
        val loaded = frame?.mode as? TopicUiState.Mode.Loaded
        val anchor = frame?.takeIf {
            loaded?.topic?.page == current.request.page && shouldPersist(current)
        }?.let { list.readingAnchor(it.placement()) }
        model.switchToPage(target, anchor)
    }

    /** The VM can emit a RAM hit at UP while the only real list still draws the departure page. */
    suspend fun awaitPage(model: TopicViewModel, page: Int, pageStep: Boolean = false): TopicUiState.Mode.Loaded? {
        // A producer can publish again while first() tears down its collectors. Always use
        // the exact state that passed the placement check, including after waking up.
        val updates = model.state.combine(snapshotFlow { placed }) { state, marker -> state to marker }
        while (true) {
            val state = model.state.value
            val marker = placed
            if (state.request.page != page || state.mode is TopicUiState.Mode.Error) return null
            if (state.mode is TopicUiState.Mode.Loaded && marker?.matches(state.placement(), pageStep) == true) {
                return marker.mode as? TopicUiState.Mode.Loaded
            }
            updates.first { (next, placement) -> next != state || placement != marker }
        }
    }

    /** A pager step may use the swipe's measured rows. Other landings wait for the current placement. */
    suspend fun applyPosition(model: TopicViewModel, list: LazyListState, effect: TopicEffect.PagePosition) {
        val pending = model.state.value.landing as? TopicUiState.Landing.Pending
        val loaded = awaitPage(model, effect.page, pageStep = pending?.pageStep == true) ?: return
        if (!model.ownsLanding(effect)) return
        val posts = loaded.topic.posts
        effect.position(posts.size)?.resolve(posts)?.let { list.scrollToItem(it.index, it.offset) }
        acknowledge(model, list, effect, effect.page)
    }

    fun acknowledge(model: TopicViewModel, list: LazyListState, effect: TopicEffect, page: Int) {
        if (model.ownsLanding(effect)) {
            onLandingApplied(page)
            val placement = placed ?: model.state.value.placement()
            model.onLandingApplied(effect, list.readingAnchor(placement))
        }
    }

    /** Save aligned coordinates after scrolling or after a fresh representation is placed. */
    suspend fun reportReadingPosition(model: TopicViewModel, list: LazyListState) {
        var wasScrolling = false
        var previousPlacement: TopicPlacement? = null
        snapshotFlow { list.isScrollInProgress to placed }.collect { (scrolling, placement) ->
            val settled = wasScrolling && !scrolling
            wasScrolling = scrolling
            val current = model.state.value
            val measured = placement?.takeIf { it == current.placement() } ?: return@collect
            val replaced = previousPlacement?.isReplacedBy(measured) == true
            previousPlacement = measured
            val idleUpdate = !scrolling && (settled || replaced)
            if (idleUpdate && shouldPersist(current)) {
                model.reportPageAnchor(list.readingAnchor(measured))
            }
        }
    }

    /** Check the live owner too, before SideEffect catches up with a rapid A → B → A. */
    fun shouldPersist(state: TopicUiState): Boolean {
        val loaded = state.mode as? TopicUiState.Mode.Loaded ?: return false
        val canonical = !loaded.fromSearch && state.request.page == loaded.topic.page
        return state.landing !is TopicUiState.Landing.Pending && shouldPersist(state.request.page, canonical)
    }

    /** Page the list content + position currently describe, or `null` before the first landing. */
    var alignedPage: Int? = null
        private set

    /** A landing for [page] was applied to the list — content and position now agree on it. */
    fun onLandingApplied(page: Int) {
        alignedPage = page
    }

    /**
     * #1300 — synchronize this composition-local marker with the ViewModel handshake. A pending
     * landing closes persistence (including a same-page re-landing); an applied one restores the
     * marker after a remount without replaying its scroll.
     */
    fun synchronizeLanding(
        landing: TopicUiState.Landing,
        canonicalPage: Int,
        isLoaded: Boolean,
    ) {
        when (landing) {
            is TopicUiState.Landing.Pending -> {
                if (landing.page == canonicalPage) alignedPage = null
            }
            is TopicUiState.Landing.Applied -> {
                if (isLoaded && landing.page == canonicalPage) alignedPage = canonicalPage
            }
            TopicUiState.Landing.None -> Unit
        }
    }

    /**
     * `true` when a position read from the list can be persisted for [canonicalPage] : the page
     * is loaded AND the list is aligned with it (no pending landing of a fresher switch).
     */
    fun shouldPersist(canonicalPage: Int, isLoaded: Boolean): Boolean =
        isLoaded && alignedPage == canonicalPage
}

private fun TopicPlacement.isReplacedBy(next: TopicPlacement): Boolean =
    page == next.page && landingId == next.landingId && this != next

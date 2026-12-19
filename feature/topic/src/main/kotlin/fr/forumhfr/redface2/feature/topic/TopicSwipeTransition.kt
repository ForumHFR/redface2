package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.forumhfr.redface2.core.ui.list.LazyListScrollbar
import fr.forumhfr.redface2.core.ui.motion.rememberScreenAnimationsEnabled
import fr.forumhfr.redface2.core.ui.pager.CaughtPane
import fr.forumhfr.redface2.core.ui.pager.HorizontalScrollClaim
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipePaneTransition
import fr.forumhfr.redface2.core.ui.pager.SwipePanes
import fr.forumhfr.redface2.core.ui.pager.SwipePreview
import fr.forumhfr.redface2.core.ui.pager.rememberSwipeArrival
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import fr.forumhfr.redface2.core.ui.pager.swipeLanding
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import fr.forumhfr.redface2.core.ui.post.NeighbourMediaPage
import fr.forumhfr.redface2.core.ui.post.PostFoldSession
import fr.forumhfr.redface2.core.ui.post.PostMediaDiskCachePolicy
import fr.forumhfr.redface2.core.ui.post.WarmNeighbourMedia
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

internal data class TopicSwipeFrame(
    val state: TopicUiState,
    val left: TopicPagePreview?,
    val right: TopicPagePreview?,
) {
    fun side(forward: Boolean): TopicPagePreview? = if (forward) right else left
}

internal data class TopicFlight(
    val target: Int,
    val coverPage: Int,
    val forward: Boolean,
    val arrived: Boolean,
    val previousLandingId: Long?,
) {
    // At full travel (or scale zero) the frame clock can beat the StateFlow collector. A change
    // of landing id also admits an HFR correction back onto the very same page.
    fun acceptedBy(state: TopicUiState): Boolean =
        state.request.page == target || state.placement().landingId != previousLandingId ||
            (state.mode as? TopicUiState.Mode.Loaded)?.fromSearch == true

    /** A superseding command changes the destination behind the already visible pane. */
    fun displayedPage(frame: TopicSwipeFrame, state: TopicUiState): Int = when {
        !arrived || !acceptedBy(state) -> coverPage
        coverPage != target && frame.side(forward)?.page == coverPage -> coverPage
        else -> state.request.page
    }
}

internal data class TopicSwipeHint(val page: Int, val forward: Boolean, val armed: Boolean)

@Composable
internal fun rememberTopicSwipeTransition(
    owner: Any = Unit,
    animated: Boolean = rememberScreenAnimationsEnabled(),
): TopicSwipeTransition {
    val density = LocalDensity.current
    return key(owner, animated, density) {
        val scope = rememberCoroutineScope()
        remember { TopicSwipeTransition(animated, density.density, scope) }
    }
}

/** Page selection and placement are independent of the lifetime of the pointer detector. */
internal class TopicSwipeTransition(
    animated: Boolean,
    density: Float,
    scope: CoroutineScope,
) : SwipePaneTransition<TopicSwipeFrame, TopicFlight, TopicSwipeHint>(animated, density, scope) {
    val horizontalChild = HorizontalScrollClaim()
    var zoom: TopicZoomState? = null

    override fun targetsReader(reader: TopicSwipeFrame, journey: TopicFlight): Boolean =
        reader.state.pagerPage == journey.target

    /** At scale zero the current pane stays centred and its static cover is placed directly. */
    fun drawOffset(journey: TopicFlight?): Float = when {
        animated || journey == null -> offset
        journey.forward -> -width.toFloat()
        else -> width.toFloat()
    }

    fun capturePage(page: Int) {
        capture()
        val frame = frozen ?: return
        if (frame.state.pagerPage != page && caught != null) {
            // A whole second drag can fit before composition catches up with select().
            val loading = frame.state.copy(
                request = frame.state.request.copy(page = page),
                mode = TopicUiState.Mode.Loading,
                returnPage = frame.state.request.page,
            )
            frozen = TopicSwipeFrame(loading, null, null)
        }
    }

    fun fillMissing(frame: TopicSwipeFrame) {
        val captured = frozen ?: return
        if (flight != null || captured.state.request != frame.state.request) return
        frozen = captured.copy(left = captured.left ?: frame.left, right = captured.right ?: frame.right)
    }

    fun follow(dx: Float, target: Int?) {
        if (animated) {
            drag(dx, target != null)
        } else {
            val threshold = swipeCommitDistancePx(width.toFloat(), MIN_COMMIT_DISTANCE.value * density)
            hint = target?.takeIf { dx != 0f }?.let { TopicSwipeHint(it, dx < 0f, abs(dx) >= threshold) }
        }
    }

    /** switchToPage ignores the canonical page even when a search occurrence shows another page.
     * Never create a flight for that no-op. After an accepted step the collector may still show
     * the old occurrence, but the selected page already owns both neighbours.
     */
    fun canSelect(source: Int, target: Int): Boolean {
        val state = presented?.state ?: return true
        val occurrence = (state.mode as? TopicUiState.Mode.Loaded)?.fromSearch == true
        return !occurrence || state.pagerPage != source || target != state.request.page
    }

    fun commit(source: Int, target: Int, velocity: Float, select: (Int) -> Unit) {
        if (target < 1 || !canSelect(source, target)) return
        // No pane to slide onto the page already on screen. A search view can still leave for its normal page.
        if (source == target) return select(target)
        // A picker/FAB can supersede an accepted swipe. Continue from the exact current x,
        // including a partially returned or already centred pane. Never flash the outgoing list.
        val forward = flight?.forward ?: (target > source)
        val exit = if (forward) -width.toFloat() else width.toFloat()
        val previousId = presented?.state?.placement()?.landingId
        // Keep a visible preview. A reader returning in flight travels in its own strip, so its
        // page must not replace the picker's cover when a subsequent catch is cancelled. A caught
        // reader springing back after a cancelled drag keeps its visible neighbour as before.
        val visible = if (forward) offset < 0f else offset > 0f
        val returning = flight != null && returningReader != null
        val cover = if (visible && !returning) flight?.coverPage ?: frozen?.side(forward)?.page else null
        val journey = TopicFlight(target, cover ?: target, forward, arrived = false, previousId)
        zoom?.cancelJobs()
        travel(journey, journey.copy(arrived = true), exit, velocity) { select(target) }
    }
}

/** Refresh a side on a new source, projection or cache row, not on every landing acknowledgement. */
@Composable
private fun TopicUiState.neighbour(forward: Boolean, peek: (Int) -> TopicPagePreview?): TopicPagePreview? {
    val page = swipeTargetPage(pagerPage, pagerLastPage, forward)
    if (page == null || (mode as? TopicUiState.Mode.Loaded)?.fromSearch == true) return null
    // A cold or grace page still has neighbours: an immediate reverse needs its departure anchor.
    return remember(
        request, mode, sessionGeneration, previewEpoch, previewRevision, isAuthenticated,
        cachedNeighbours[page], page, peek,
    ) {
        try {
            peek(page)?.takeIf { it.page == page }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
            null
        }
    }
}

internal fun canRevealTarget(state: TopicUiState, placed: TopicPlacement?): Boolean {
    if (placed != state.placement()) return false
    val aligned = when (val landing = state.landing) {
        is TopicUiState.Landing.Applied -> landing.page == state.request.page
        is TopicUiState.Landing.Pending -> false
        TopicUiState.Landing.None -> true
    }
    return when (val mode = state.mode) {
        is TopicUiState.Mode.Error -> true
        TopicUiState.Mode.Loading -> false
        // Readable content is uncovered at once, stale cache included. A later HFR correction
        // of the page arms its own landing, as it does after a button or the picker.
        is TopicUiState.Mode.Loaded -> aligned && (mode.fromSearch || mode.topic.page == state.request.page)
    }
}

private fun TopicUiState.hideReaderForFlag(): Boolean {
    val loaded = mode as? TopicUiState.Mode.Loaded
    val pending = landing as? TopicUiState.Landing.Pending
    if (loaded == null || pending == null) return false
    val onLandingPage = pending.page == request.page && loaded.topic.page == pending.page
    return pending.flagRead && onLandingPage && (loaded.provisional || pending.flagEffectReady)
}

private fun TopicUiState.swipeEnabled(
    motion: TopicSwipeTransition,
    lifecycle: Lifecycle,
    zoom: TopicZoomState,
): Boolean {
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
        zoom.zoomed || zoom.isListPositionMutationInProgress
    ) return false
    val pending = landing as? TopicUiState.Landing.Pending
    // A cold failure can uncover the retry screen between DOWN and capture.
    return if (motion.flight != null || motion.caught != null || returnPage != null) {
        pending == null || pending.pageStep
    } else {
        pending == null && (mode as? TopicUiState.Mode.Loaded)?.topic?.page == pagerPage
    }
}

private fun TopicSwipeFrame.preview(
    forward: Boolean,
    page: Int,
    pollManualExpanded: Boolean?,
    multiQuoteSelection: List<Int>,
): SwipePreview = SwipePreview(page) {
    val preview = side(forward)?.takeIf { it.page == page }
    if (preview != null) {
        TopicPreviewPane(preview, state, pollManualExpanded, multiQuoteSelection)
    } else {
        TopicLoadingSkeleton(page = page)
    }
}

@Composable
private fun TopicHandoff(
    state: TopicUiState,
    motion: TopicSwipeTransition,
    frame: TopicSwipeFrame,
    alignment: TopicListAlignment,
) {
    val journey = motion.flight ?: return
    val accepted = journey.acceptedBy(state)
    val ready = journey.arrived && accepted && canRevealTarget(state, alignment.placed)
    LaunchedEffect(motion, journey, accepted, ready, state.request.page) {
        if (journey.arrived && !accepted) {
            // switchToPage takes ownership synchronously. A rejected command must not strand
            // the latch. A slow load already has its own pending id and never takes this path.
            repeat(2) { withFrameNanos { } }
            if (motion.flight === journey) motion.reset()
        } else if (ready) {
            val skeleton = frame.side(journey.forward)?.page != journey.displayedPage(frame, state)
            motion.reveal(journey, skeleton && state.mode is TopicUiState.Mode.Loaded)
        }
    }
}

@Composable
private fun topicArrival(
    motion: TopicSwipeTransition,
    frame: TopicSwipeFrame,
    state: TopicUiState,
    covered: Boolean,
): TopicUiState {
    val journey = motion.flight
    val destination = if (covered) state else motion.readerFrame(frame).state
    // A post jump or submit can supersede the step before the first covered composition.
    // Such a landing needs the live rows even when it targets the very same page.
    val step = (destination.landing as? TopicUiState.Landing.Pending)?.pageStep == true
    val incoming = journey?.let { frame.side(it.forward) }?.takeIf {
        step && it.page == journey.target && it.page == destination.request.page
    }
    val first = rememberSwipeArrival(
        motion, destination.request.page to destination.placement().landingId, covered, incoming,
    )
    return if (first != null && (destination.mode as? TopicUiState.Mode.Loaded)?.fromSearch == false) {
        destination.copy(mode = first.loaded)
    } else {
        destination
    }
}

private fun TopicUiState.holdsDeparture(): Boolean =
    returnPage != null && mode is TopicUiState.Mode.Loaded && mode.topic.page != request.page

@Suppress("LongParameterList") // The single interactive body and its screen-owned dependencies.
@Composable
internal fun TopicSwipeHost(
    motion: TopicSwipeTransition,
    state: TopicUiState,
    list: LazyListState,
    alignment: TopicListAlignment,
    peek: (Int) -> TopicPagePreview?,
    select: (Int) -> Unit,
    pollManualExpanded: Boolean? = null,
    multiQuoteSelection: List<Int> = emptyList(),
    content: @Composable (TopicUiState, TopicZoomState) -> Unit,
) {
    val left = state.neighbour(false, peek)
    val right = state.neighbour(true, peek)
    val live = remember(state, left, right) { TopicSwipeFrame(state, left, right) }
    if (!motion.locked) WarmTopicMedia(live)
    val frame = motion.frozen ?: live
    // A cold slot can become available while the pointer is down. Keep an already visible page
    // stable, including across UP when the ViewModel immediately moves on to the next pair.
    SideEffect { motion.fillMissing(live) }
    val journey = motion.flight
    val covered = journey?.arrived == true && journey.acceptedBy(state)
    val active = topicArrival(motion, frame, state, covered)
    val held = { pane: CaughtPane<TopicSwipeFrame, TopicFlight> ->
        pane.frame.preview(pane.landing.forward, pane.landing.target, pollManualExpanded, multiQuoteSelection)
    }
    val zoom = rememberTopicZoomState(state.request.cat to state.request.post, rememberCoroutineScope())
    SideEffect {
        motion.zoom = zoom
        motion.presented = live
        alignment.displayed = active.takeIf { covered || motion.caught == null }
    }
    val loaded = active.mode as? TopicUiState.Mode.Loaded
    val hideReader = active.hideReaderForFlag()
    val locked = motion.locked || hideReader
    val page = active.request.page
    val grace = active.holdsDeparture()
    DisposableEffect(zoom, state.pagerPage) {
        onDispose { zoom.cancelJobs() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    TopicHandoff(if (covered) active else state, motion, frame, alignment)
    PostFoldSession(Triple(state.request.cat, state.request.post, state.sessionGeneration)) {
        Box(Modifier.fillMaxSize()) {
            SwipePanes(
                horizontalChild = motion.horizontalChild,
                // Keep placement and list measurement active while the flag landing owns the screen.
                modifier = Modifier.drawWithContent { if (!hideReader) drawContent() }
                    .swipeLanding(motion, list.takeIf { loaded != null })
                    .topicMagnifier(
                        zoom, list,
                        enabled = { loaded != null && !grace && !locked },
                        paneOffset = { motion.offset },
                    )
                    .topicPageSwipe(
                        motion, state.pagerPage, state.pagerLastPage,
                        enabled = { state.swipeEnabled(motion, lifecycle, zoom) },
                        onOpenPage = select,
                    ),
                offsetPx = { motion.drawOffset(journey) },
                locked = locked,
                covered = covered,
                previewAlpha = { motion.alpha },
                readerId = loaded?.topic?.page,
                departure = motion.departure(held),
                caught = motion.centre(held),
                preview = { forward ->
                    val target = journey?.takeIf { it.forward == forward }?.displayedPage(frame, state)
                        ?: swipeTargetPage(frame.state.pagerPage, frame.state.pagerLastPage, forward)
                    target?.let { frame.preview(forward, it, pollManualExpanded, multiQuoteSelection) }
                },
            ) {
                // The grace hold is still the outgoing page. It must never become the destination.
                if (grace) {
                    TopicLoadingSkeleton(page = page)
                } else {
                    content(active, zoom)
                    PlacementMarker(active.placement(), alignment)
                }
            }
            TopicReaderOverlay(list, hideReader, loaded != null, motion.frozen != null)
            motion.hint?.let { ReducedSwipeLabel(it) }
        }
    }
}

@Composable
private fun BoxScope.TopicReaderOverlay(list: LazyListState, hideReader: Boolean, loaded: Boolean, frozen: Boolean) {
    if (hideReader) {
        TopicLoadingSkeleton()
    } else if (loaded && !frozen) {
        LazyListScrollbar(list, Modifier.align(Alignment.CenterEnd))
    }
}

/** A fresh sibling is placed in the same layout pass as this generation of the real list. */
@Composable
private fun BoxScope.PlacementMarker(placement: TopicPlacement, alignment: TopicListAlignment) {
    // Compose hashes group keys. Keep the full post tree out of that hot path.
    key(remember(placement) { Any() }) {
        DisposableEffect(placement) {
            onDispose { if (alignment.placed == placement) alignment.placed = null }
        }
        Box(Modifier.matchParentSize().onGloballyPositioned { alignment.placed = placement })
    }
}

@Composable
private fun BoxScope.ReducedSwipeLabel(hint: TopicSwipeHint) {
    val label = stringResource(R.string.topic_swipe_page, hint.page)
    val border = if (hint.armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier.align(BiasAlignment(0f, -0.24f)).semantics { hideFromAccessibility() },
        shape = CircleShape,
        border = BorderStroke(2.dp, border),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(if (hint.forward) "$label ›" else "‹ $label", Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

@Composable
private fun WarmTopicMedia(live: TopicSwipeFrame) {
    val state = live.state
    if (!state.search.isActive && (state.mode as? TopicUiState.Mode.Loaded)?.fromSearch == false) {
        WarmNeighbourMedia(
            owner = Triple(state.request, state.sessionGeneration, state.previewEpoch),
            previous = remember(live.left) {
                live.left?.let {
                    NeighbourMediaPage(
                        it.loaded.displayTopic.posts,
                        firstPostIndex = it.position.index - 1,
                        hiddenNumreponses = it.loaded.hiddenNumreponses,
                        blockedQuoteAuthors = it.loaded.blockedQuoteAuthors,
                    )
                }
            },
            next = remember(live.right) {
                live.right?.let {
                    NeighbourMediaPage(
                        it.loaded.displayTopic.posts,
                        firstPostIndex = it.position.index - 1,
                        hiddenNumreponses = it.loaded.hiddenNumreponses,
                        blockedQuoteAuthors = it.loaded.blockedQuoteAuthors,
                    )
                }
            },
            listPadding = topicListContentPadding(state.fullWidthPosts),
            showSignatures = state.showSignatures,
            policy = PostMediaDiskCachePolicy.ENABLED,
        )
    }
}

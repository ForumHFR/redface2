package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.forumhfr.redface2.core.model.write.QuoteSelection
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
import fr.forumhfr.redface2.core.ui.zoom.PinchZoomState
import fr.forumhfr.redface2.core.ui.zoom.pinchZoom
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope

internal class ThreadFlight(
    val target: Int,
    val forward: Boolean,
    val arrived: Boolean,
    val coverPage: Int = target,
) {
    var heldPreview: ThreadPagePreview? = null
}

private val PrivateMessageThreadUiState.zoomPage: Int
    get() = pendingPage ?: (mode as? PrivateMessageThreadUiState.Mode.Content)?.thread?.page ?: page

private fun PrivateMessageThreadUiState.neighbour(forward: Boolean) =
    swipeTargetPage(pendingPage ?: page, totalPages, forward)

internal data class ThreadSwipeHint(val page: Int, val armed: Boolean)

@Composable
internal fun rememberThreadSwipeTransition(
    owner: Any,
    animated: Boolean = rememberScreenAnimationsEnabled(),
): ThreadSwipeTransition {
    val density = LocalDensity.current
    return key(owner, density, animated) {
        val scope = rememberCoroutineScope()
        remember { ThreadSwipeTransition(animated, density.density, scope) }
    }
}

internal class ThreadSwipeTransition(
    animated: Boolean,
    density: Float,
    scope: CoroutineScope,
) : SwipePaneTransition<PrivateMessageThreadUiState, ThreadFlight, ThreadSwipeHint>(animated, density, scope) {
    val horizontalChild = HorizontalScrollClaim()
    var zoom: PinchZoomState? = null

    // A second capture can precede the first composition after UP. Keep both drawn slots.
    private var leftPreview: ThreadPagePreview? = null
    private var rightPreview: ThreadPagePreview? = null

    override fun targetsReader(reader: PrivateMessageThreadUiState, journey: ThreadFlight): Boolean =
        reader.page == journey.target

    fun present(state: PrivateMessageThreadUiState, left: ThreadPagePreview?, right: ThreadPagePreview?) {
        presented = state
        leftPreview = left
        rightPreview = right
    }

    fun capturePage(current: PrivateMessageThreadUiState) {
        val interrupted = flight
        if (interrupted != null) presented = current
        capture()
        if (interrupted != null) {
            caught?.landing?.heldPreview = if (interrupted.forward) rightPreview else leftPreview
        }
    }

    fun follow(dx: Float, target: Int?) {
        if (animated) {
            drag(dx, target != null)
        } else {
            val threshold = swipeCommitDistancePx(width.toFloat(), MIN_COMMIT_DISTANCE.value * density)
            hint = target?.takeIf { dx != 0f }?.let { ThreadSwipeHint(it, abs(dx) >= threshold) }
        }
    }

    /** Keep an already visible cover when a page button or the picker replaces the destination. */
    fun commit(target: Int, forward: Boolean, velocity: Float, select: (Int) -> Unit) {
        val side = flight?.forward ?: forward
        val exit = if (side) -width.toFloat() else width.toFloat()
        val arrived = !animated || offset == exit
        // Preserve the pane already in view until the end of travel. At rest a distant
        // replacement needs its own numbered skeleton, never another page's RAM projection.
        val visible = if (side) offset < 0f else offset > 0f
        val crossing = if (visible && !arrived) flight?.coverPage ?: frozen?.neighbour(side) else null
        val journey = ThreadFlight(target, side, false, crossing ?: target)
        zoom?.cancelJobs()
        travel(journey, ThreadFlight(target, side, true), exit, velocity) { select(target) }
    }

    /** At scale zero place the static cover directly, without moving the active pane. */
    fun drawOffset(journey: ThreadFlight?): Float = when {
        animated || journey == null -> offset
        journey.forward -> -width.toFloat()
        else -> width.toFloat()
    }
}

internal enum class ThreadReleaseResult { WAIT, REVEAL, RETURN }

// Full travel can beat the collector. Keep the cover until a target or correction owns the list.
private fun ThreadFlight.awaitingSelection(
    source: PrivateMessageThreadUiState,
    state: PrivateMessageThreadUiState,
): Boolean = state.pendingPage == target ||
    (state.page != target && state.placement() == source.placement() && state.pageLanding == null)

/** Only a first emission is needed. A server correction can even land back on the source page. */
internal fun resolveThreadReleaseResult(
    journey: ThreadFlight,
    source: PrivateMessageThreadUiState,
    state: PrivateMessageThreadUiState,
    alignment: PrivateMessageListAlignment,
): ThreadReleaseResult = when {
    !journey.arrived -> ThreadReleaseResult.WAIT
    state.pendingPage == journey.target -> ThreadReleaseResult.WAIT
    journey.awaitingSelection(source, state) -> ThreadReleaseResult.RETURN
    alignment.placed != state.placement() -> ThreadReleaseResult.WAIT
    // A cross-page quote missing in cache still owns its later scroll. Never obscure readable cache.
    state.pageLanding is PrivateMessagePageLanding.CitedMessage && state.isRefreshing -> ThreadReleaseResult.REVEAL
    state.pageLanding != null || alignment.alignedPage != state.page -> ThreadReleaseResult.WAIT
    else -> ThreadReleaseResult.REVEAL
}

@Composable
private fun ThreadHandoff(
    motion: ThreadSwipeTransition,
    state: PrivateMessageThreadUiState,
    alignment: PrivateMessageListAlignment,
    callbacks: PrivateMessageThreadCallbacks,
    incoming: ThreadPagePreview?,
) {
    val journey = motion.flight ?: return
    val source = motion.frozen ?: return
    val skeleton = incoming == null || journey.coverPage != source.neighbour(journey.forward)
    val result = resolveThreadReleaseResult(journey, source, state, alignment)
    LaunchedEffect(motion, journey, result) {
        when (result) {
            ThreadReleaseResult.WAIT -> Unit
            ThreadReleaseResult.REVEAL -> motion.reveal(journey, skeleton)
            ThreadReleaseResult.RETURN -> {
                // A full-width or reduced-motion UP may precede the collector by a frame.
                withFrameNanos {}
                val live = callbacks.liveState?.invoke() ?: state
                if (resolveThreadReleaseResult(journey, source, live, alignment) == ThreadReleaseResult.RETURN) {
                    motion.returnToSource(journey)
                }
            }
        }
    }
}

@Composable
private fun threadArrival(
    motion: ThreadSwipeTransition,
    destination: PrivateMessageThreadUiState,
    incoming: ThreadPagePreview?,
): PrivateMessageThreadUiState {
    val journey = motion.flight
    // A full-width release may still show the departure page until the first cache emission.
    val covered = journey?.arrived == true && destination.page == journey.target
    val first = rememberSwipeArrival(
        motion, destination.placement(), covered,
        incoming?.takeIf { it.content.thread.page == destination.page },
    )
    // Keep checking the slot during the first uncovered frame as well, even after the host
    // starts observing the next pair of neighbours.
    // An account or session change also recreates `motion`, which drops `first`; any other
    // revocation (eviction, revalidation) is collected on the next frame.
    return if (first != null && first.isCurrent.collectAsState().value) {
        destination.copy(mode = first.content)
    } else {
        destination
    }
}

private fun PrivateMessageThreadUiState.acceptsSwipe(
    displayed: PrivateMessageThreadUiState,
    motion: ThreadSwipeTransition,
    session: PrivateMessageReaderSession,
    zoom: PinchZoomState,
): Boolean {
    val revalidating = stepGeneration == pageGeneration && placement() == displayed.placement() && pendingPage == null
    return when {
        mode !is PrivateMessageThreadUiState.Mode.Content -> false
        pageLanding is PrivateMessagePageLanding.CitedMessage -> false
        // Placement and a restore/top scroll belong to the interrupted selection.
        motion.flight != null || motion.caught != null ->
            !zoom.zoomed && !zoom.isListPositionMutationInProgress && !session.isScrollbarDragging()
        else -> (revalidating || acceptsPageInputFrom(displayed)) &&
            !hasCompetingThreadListProducer(this, session, zoom)
    }
}

/**
 * Keep observing the incoming RAM slot. Once the selection is collected, the opposite slot
 * can prepare the next page in that direction. Key by page so a catch that immediately exposes
 * it needs neither an intermediate skeleton nor a third subscription.
 */
@Composable
private fun threadPreviews(
    motion: ThreadSwipeTransition,
    source: PrivateMessageThreadUiState,
    state: PrivateMessageThreadUiState,
    callbacks: PrivateMessageThreadCallbacks,
): Pair<ThreadPagePreview?, ThreadPagePreview?> {
    val flight = motion.flight
    val moving = flight?.takeIf {
        it.target == (state.pendingPage ?: state.page) && it.target == source.neighbour(it.forward)
    }
    val leftPage = source.neighbour(false)
    val rightPage = source.neighbour(true)
    val pages = if (moving != null) {
        listOfNotNull(moving.target, state.neighbour(moving.forward))
    } else {
        listOfNotNull(leftPage, rightPage)
    }
    var left: ThreadPagePreview? = null
    var right: ThreadPagePreview? = null
    for (page in pages) {
        key(page) {
            val ahead = page != leftPage && page != rightPage
            val owner = if (ahead) state else source
            val preview = prepareThreadPreview(motion, owner, page, callbacks.observePagePreview)
            if (page == leftPage) left = preview
            if (page == rightPage) right = preview
        }
    }
    return left to right
}

@Suppress("LongParameterList") // The one reader, its producers and screen-owned coordination.
@Composable
internal fun ThreadSwipeHost(
    motion: ThreadSwipeTransition,
    state: PrivateMessageThreadUiState,
    callbacks: PrivateMessageThreadCallbacks,
    session: PrivateMessageReaderSession,
    zoom: PinchZoomState,
    select: (Int) -> Unit,
    multiQuoteSelections: List<QuoteSelection>,
    content: @Composable (PrivateMessageThreadUiState) -> Unit,
) {
    val source = motion.frozen ?: state
    val journey = motion.flight
    val covered = journey?.arrived == true && !journey.awaitingSelection(source, state)
    val destination = if (covered) state else motion.readerFrame(source)
    val alignment = session.alignment
    val (left, right) = threadPreviews(motion, source, state, callbacks)
    if (!motion.locked) WarmThreadMedia(state, source, left, right)
    val held = { pane: CaughtPane<PrivateMessageThreadUiState, ThreadFlight> ->
        threadPreview(pane.landing.target, pane.frame, pane.landing.heldPreview, multiQuoteSelections, callbacks)
    }
    val incoming = journey?.incomingPreview(left, right)
    val visibleLeft = if (journey?.forward == false) incoming else left
    val visibleRight = if (journey?.forward == true) incoming else right
    SideEffect {
        motion.zoom = zoom
        motion.present(state, visibleLeft, visibleRight)
    }
    val active = threadArrival(motion, destination, incoming)
    DisposableEffect(zoom, state.zoomPage) {
        onDispose { zoom.cancelJobs() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    ThreadHandoff(motion, state, alignment, callbacks, incoming)
    PostFoldSession(Triple(state.request.threadId, state.connectedPseudo, state.sessionGeneration)) {
        Box(Modifier.fillMaxSize()) {
            SwipePanes(
                horizontalChild = motion.horizontalChild,
                modifier = Modifier.swipeLanding(motion, session.listState).pinchZoom(
                    zoom, session.listState,
                    enabled = { !motion.locked },
                    paneOffset = { motion.offset },
                ).threadPageSwipe(
                    motion, state,
                    enabled = {
                        val live = callbacks.liveState?.invoke() ?: state
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                            live.acceptsSwipe(state, motion, session, zoom)
                    },
                    onOpenPage = select,
                    liveState = callbacks.liveState,
                ),
                offsetPx = { motion.drawOffset(journey) },
                locked = motion.locked,
                covered = covered,
                previewAlpha = { motion.alpha },
                readerId = active.page,
                departure = motion.departure(held),
                caught = motion.centre(held),
                preview = { forward ->
                    val flight = journey?.takeIf { it.forward == forward }
                    val page = flight?.coverPage ?: source.neighbour(forward)
                    val slot = if (forward) visibleRight else visibleLeft
                    page?.let { threadPreview(it, source, slot, multiQuoteSelections, callbacks) }
                },
            ) {
                content(active)
                PlacementMarker(active.placement(), alignment)
            }
            if (motion.frozen == null) {
                LazyListScrollbar(
                    session.listState, Modifier.align(Alignment.CenterEnd), session.onScrollbarDragStateChanged,
                )
            }
            motion.hint?.let { ReducedSwipeLabel(it, source) }
        }
    }
}

// A cancelled drag restores the previous journey while the neighbour subscriptions restart.
// Retain its exact RAM projection only as long as that slot is still valid.
@Composable
private fun ThreadFlight.incomingPreview(left: ThreadPagePreview?, right: ThreadPagePreview?): ThreadPagePreview? {
    val held = heldPreview ?: return if (forward) right else left
    val current = key(held.isCurrent) { held.isCurrent.collectAsState().value }
    return held.takeIf { current } ?: if (forward) right else left
}

private fun threadPreview(
    page: Int,
    source: PrivateMessageThreadUiState,
    preview: ThreadPagePreview?,
    multiQuoteSelections: List<QuoteSelection>,
    callbacks: PrivateMessageThreadCallbacks,
): SwipePreview = SwipePreview(page) {
    ThreadPreviewPane(
        page, source, preview?.takeIf { it.content.thread.page == page }, multiQuoteSelections,
        showQuote = callbacks.onQuote != null,
        linkQuotes = callbacks.onGoToCitedPost != null,
        showEdit = callbacks.onEdit != null,
    )
}

/** A sibling placed in the same layout pass as this generation of the real LazyColumn. */
@Composable
private fun BoxScope.PlacementMarker(placement: ThreadPlacement, alignment: PrivateMessageListAlignment) {
    key(placement) {
        DisposableEffect(placement, alignment) {
            onDispose { if (alignment.placed == placement) alignment.placed = null }
        }
        Box(Modifier.matchParentSize().onGloballyPositioned { alignment.placed = placement })
    }
}

@Composable
private fun BoxScope.ReducedSwipeLabel(hint: ThreadSwipeHint, state: PrivateMessageThreadUiState) {
    val label = stringResource(R.string.messages_pager_position, hint.page, state.totalPages)
    val border = if (hint.armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier.align(BiasAlignment(0f, -0.24f)).semantics { hideFromAccessibility() },
        shape = CircleShape,
        border = BorderStroke(2.dp, border),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(
            if (hint.page > state.page) "$label ›" else "‹ $label",
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun WarmThreadMedia(
    state: PrivateMessageThreadUiState,
    source: PrivateMessageThreadUiState,
    left: ThreadPagePreview?,
    right: ThreadPagePreview?,
) {
    val sameAccount = state.connectedPseudo != null && source.connectedPseudo == state.connectedPseudo
    val current = sameAccount && source.sessionGeneration == state.sessionGeneration
    if (current && source.page == state.page && state.pendingPage == null) {
        WarmNeighbourMedia(
            owner = Triple(state.request.threadId, state.connectedPseudo to state.sessionGeneration, state.page),
            previous = left?.let {
                NeighbourMediaPage(
                    it.content.thread.messages, it.isCurrent, it.position.index,
                    it.content.hiddenNumreponses, it.content.blockedQuoteAuthors,
                )
            },
            next = right?.let {
                NeighbourMediaPage(
                    it.content.thread.messages, it.isCurrent, it.position.index,
                    it.content.hiddenNumreponses, it.content.blockedQuoteAuthors,
                )
            },
            listPadding = threadListContentPadding(state.fullWidthPosts),
            showSignatures = state.showSignatures,
            policy = PostMediaDiskCachePolicy.DISABLED,
        )
    }
}

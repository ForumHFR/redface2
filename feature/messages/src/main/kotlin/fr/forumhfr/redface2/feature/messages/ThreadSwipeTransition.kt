package fr.forumhfr.redface2.feature.messages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import fr.forumhfr.redface2.core.ui.pager.HorizontalScrollClaim
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipePanes
import fr.forumhfr.redface2.core.ui.pager.SwipeReadingPreview
import fr.forumhfr.redface2.core.ui.pager.animatePaneOffset
import fr.forumhfr.redface2.core.ui.pager.paneOffset
import fr.forumhfr.redface2.core.ui.pager.rememberSwipeArrival
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import fr.forumhfr.redface2.core.ui.post.NeighbourMediaPage
import fr.forumhfr.redface2.core.ui.post.PostFoldSession
import fr.forumhfr.redface2.core.ui.post.PostMediaDiskCachePolicy
import fr.forumhfr.redface2.core.ui.post.WarmNeighbourMedia
import fr.forumhfr.redface2.core.ui.zoom.PinchZoomState
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ThreadFlight(
    val target: Int,
    val forward: Boolean,
    val arrived: Boolean,
    val coverPage: Int = target,
)

private fun PrivateMessageThreadUiState.neighbour(forward: Boolean) =
    swipeTargetPage(page, totalPages, forward)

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

/** The screen owns both springs. A detector restart at UP cannot revoke the selection. */
internal class ThreadSwipeTransition(
    val animated: Boolean,
    private val density: Float,
    private val scope: CoroutineScope,
) {
    val horizontalChild = HorizontalScrollClaim()
    var presented: PrivateMessageThreadUiState? = null
    var frozen by mutableStateOf<PrivateMessageThreadUiState?>(null)
        private set
    var flight by mutableStateOf<ThreadFlight?>(null)
        private set
    var hint by mutableStateOf<ThreadSwipeHint?>(null)
        private set
    var width by mutableIntStateOf(0)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(1f)
        private set
    private var spring: Job? = null

    fun resize(px: Int) {
        if (width != px) {
            reset()
            width = px
        }
    }

    fun capture() {
        spring?.cancel()
        if (frozen == null) frozen = presented
    }

    fun follow(dx: Float, target: Int?) {
        if (animated) {
            offset = paneOffset(dx, width.toFloat(), density, target != null)
        } else {
            val threshold = swipeCommitDistancePx(width.toFloat(), MIN_COMMIT_DISTANCE.value * density)
            hint = target?.takeIf { dx != 0f }?.let { ThreadSwipeHint(it, abs(dx) >= threshold) }
        }
    }

    fun cancelDrag() {
        if (flight != null) return
        if (!animated) return reset()
        spring = scope.launch {
            animatePaneOffset(offset, 0f, density, 0f) { offset = it }
            frozen = null
        }
    }

    /** Keep an already visible cover when a page button or the picker replaces the destination. */
    fun commit(target: Int, forward: Boolean, velocity: Float, select: (Int) -> Unit) {
        capture()
        val side = flight?.forward ?: forward
        val exit = if (side) -width.toFloat() else width.toFloat()
        val arrived = !animated || offset == exit
        // Preserve the pane already in view until the end of travel. At rest a distant
        // replacement needs its own numbered skeleton, never another page's RAM projection.
        val visible = if (side) offset < 0f else offset > 0f
        val crossing = if (visible && !arrived) flight?.coverPage ?: frozen?.neighbour(side) else null
        flight = ThreadFlight(target, side, arrived, crossing ?: target)
        hint = null
        select(target)
        if (!arrived) {
            spring = scope.launch {
                animatePaneOffset(offset, exit, density, velocity) { offset = it }
                flight = ThreadFlight(target, side, true)
            }
        }
    }

    /** At scale zero place the static cover directly, without moving the active pane. */
    fun drawOffset(journey: ThreadFlight?): Float = when {
        animated || journey == null -> offset
        journey.forward -> -width.toFloat()
        else -> width.toFloat()
    }

    suspend fun reveal(journey: ThreadFlight, skeleton: Boolean) {
        if (animated && skeleton) {
            Animatable(alpha).animateTo(0f, tween(90, easing = LinearEasing)) {
                if (flight === journey) alpha = value
            }
        }
        if (flight === journey) reset()
    }

    fun returnToSource(journey: ThreadFlight) {
        if (flight !== journey) return
        flight = null
        cancelDrag()
    }

    private fun reset() {
        spring?.cancel()
        frozen = null
        flight = null
        hint = null
        offset = 0f
        alpha = 1f
    }
}

internal enum class ThreadReleaseResult { WAIT, REVEAL, RETURN }

/** Only a first emission is needed. A server correction can even land back on the source page. */
internal fun resolveThreadReleaseResult(
    journey: ThreadFlight,
    source: PrivateMessageThreadUiState,
    state: PrivateMessageThreadUiState,
    alignment: PrivateMessageListAlignment,
): ThreadReleaseResult = when {
    !journey.arrived -> ThreadReleaseResult.WAIT
    state.pendingPage == journey.target -> ThreadReleaseResult.WAIT
    state.page == source.page && state.pageGeneration == source.pageGeneration && state.pageLanding == null ->
        ThreadReleaseResult.RETURN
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
    val covered = journey?.arrived == true
    val destination = if (covered) state else source
    val alignment = session.alignment
    SideEffect { motion.presented = destination }
    val left = prepareThreadPreview(motion, source, false, callbacks.observePagePreview)
    val right = prepareThreadPreview(motion, source, true, callbacks.observePagePreview)
    WarmThreadMedia(state, source, left, right)
    val incoming = if (journey?.forward == true) right else left
    val active = threadArrival(motion, destination, incoming)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    ThreadHandoff(motion, state, alignment, callbacks, incoming)
    PostFoldSession(Triple(state.request.threadId, state.connectedPseudo, state.sessionGeneration)) {
        Box(Modifier.fillMaxSize()) {
            SwipePanes(
                horizontalChild = motion.horizontalChild,
                modifier = Modifier.threadPageSwipe(
                    motion, state,
                    enabled = {
                        val live = callbacks.liveState?.invoke() ?: state
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                            live.acceptsPageInputFrom(state) && !hasCompetingThreadListProducer(live, session, zoom)
                    },
                    onOpenPage = select,
                ),
                offsetPx = { motion.drawOffset(journey) },
                locked = journey != null,
                covered = covered,
                previewAlpha = { motion.alpha },
                preview = { forward ->
                    SwipeReadingPreview(forward, { motion.drawOffset(journey) }) {
                        val adjacent = source.neighbour(forward)
                        val page = journey?.takeIf { it.forward == forward }?.coverPage ?: adjacent
                        if (page != null) {
                            ThreadPreviewPane(
                                page, source, (if (forward) right else left)?.takeIf { page == adjacent },
                                multiQuoteSelections, callbacks.onQuote != null, callbacks.onGoToCitedPost != null,
                            )
                        }
                    }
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
            owner = Triple(state.request.threadId, state.sessionGeneration, state.page),
            previous = left?.let { NeighbourMediaPage(it.content.thread.messages, it.isCurrent) },
            next = right?.let { NeighbourMediaPage(it.content.thread.messages, it.isCurrent) },
            showSignatures = state.showSignatures,
            policy = PostMediaDiskCachePolicy.DISABLED,
        )
    }
}

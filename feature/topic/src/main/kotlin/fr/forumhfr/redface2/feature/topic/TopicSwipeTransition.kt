package fr.forumhfr.redface2.feature.topic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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

/** Owned by the screen, outside both pointerInput(currentPage) and the replaceable body. */
internal class TopicSwipeTransition(
    val animated: Boolean,
    private val density: Float,
    private val scope: CoroutineScope,
) {
    val horizontalChild = HorizontalScrollClaim()
    var presented: TopicSwipeFrame? = null
    var frozen by mutableStateOf<TopicSwipeFrame?>(null)
        private set
    var flight by mutableStateOf<TopicFlight?>(null)
        private set
    var hint by mutableStateOf<TopicSwipeHint?>(null)
        private set
    var width by mutableIntStateOf(0)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(1f)
        private set
    private var spring: Job? = null

    /** At scale zero the current pane stays centred and its static cover is placed directly. */
    fun drawOffset(journey: TopicFlight?): Float = when {
        animated || journey == null -> offset
        journey.forward -> -width.toFloat()
        else -> width.toFloat()
    }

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

    fun fillMissing(frame: TopicSwipeFrame) {
        val captured = frozen ?: return
        frozen = captured.copy(left = captured.left ?: frame.left, right = captured.right ?: frame.right)
    }

    fun follow(dx: Float, target: Int?) {
        if (animated) {
            offset = paneOffset(dx, width.toFloat(), density, target != null)
        } else {
            val threshold = swipeCommitDistancePx(width.toFloat(), MIN_COMMIT_DISTANCE.value * density)
            hint = target?.takeIf { dx != 0f }?.let { TopicSwipeHint(it, dx < 0f, abs(dx) >= threshold) }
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

    fun commit(source: Int, target: Int, velocity: Float, select: (Int) -> Unit) {
        if (target < 1) return
        // No pane to slide onto the page already on screen. A search view still leaves for its
        // normal page; the ViewModel ignores a command aimed at the canonical page.
        if (source == target) return select(target)
        capture()
        // A picker/FAB can supersede an accepted swipe. Continue from the exact current x,
        // including a partially returned or already centred pane. Never flash the outgoing list.
        val forward = flight?.forward ?: (target > source)
        val exit = if (forward) -width.toFloat() else width.toFloat()
        val previousId = presented?.state?.placement()?.landingId
        // Keep the content already crossing the viewport, including an interrupted return.
        val visible = if (forward) offset < 0f else offset > 0f
        val cover = if (visible) flight?.coverPage ?: frozen?.side(forward)?.page else null
        val journey = TopicFlight(target, cover ?: target, forward, !animated || offset == exit, previousId)
        flight = journey
        hint = null
        alpha = 1f
        select(target)
        if (!journey.arrived) {
            spring = scope.launch {
                animatePaneOffset(offset, exit, density, velocity) { offset = it }
                flight = journey.copy(arrived = true)
            }
        }
    }

    suspend fun reveal(journey: TopicFlight, fade: Boolean) {
        if (animated && fade) {
            Animatable(1f).animateTo(0f, tween(90, easing = LinearEasing)) {
                if (flight === journey) alpha = value
            }
        }
        if (flight === journey) reset()
    }

    fun reset() {
        spring?.cancel()
        offset = 0f
        alpha = 1f
        hint = null
        frozen = null
        flight = null
    }
}

/** Both inputs are already in memory. An invalid slot cannot prevent a selection. */
private fun TopicUiState.neighbour(forward: Boolean, peek: (Int) -> TopicPagePreview?): TopicPagePreview? {
    val page = (mode as? TopicUiState.Mode.Loaded)?.takeUnless { it.fromSearch }?.topic?.let {
        swipeTargetPage(it.page, it.totalPages, forward)
    } ?: return null
    return try {
        peek(page)?.takeIf { it.page == page }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
        null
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

private fun TopicUiState.swipeEnabled(source: Int, lifecycle: Lifecycle, zoom: TopicZoomState): Boolean {
    val loaded = mode as? TopicUiState.Mode.Loaded ?: return false
    return lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
        !zoom.zoomed && !zoom.isListPositionMutationInProgress &&
        loaded.topic.page == source && pagerPage == source &&
        landing !is TopicUiState.Landing.Pending
}

@Composable
@Suppress("LongParameterList") // The captured frame, live destination and list presentation.
private fun TopicNeighbour(
    frame: TopicSwipeFrame,
    motion: TopicSwipeTransition,
    forward: Boolean,
    state: TopicUiState,
    pollManualExpanded: Boolean?,
    multiQuoteSelection: List<Int>,
) {
    val source = (frame.state.mode as? TopicUiState.Mode.Loaded)?.topic
    val incoming = motion.flight?.takeIf { forward == it.forward }
    val target = incoming?.displayedPage(frame, state)
        ?: source?.let { swipeTargetPage(it.page, it.totalPages, forward) }
        ?: return
    val preview = frame.side(forward)?.takeIf { it.page == target }
    when {
        preview != null -> TopicPreviewPane(preview, frame.state, pollManualExpanded, multiQuoteSelection)
        motion.animated || incoming != null -> TopicLoadingSkeleton(page = target)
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
): TopicUiState {
    val journey = motion.flight
    val covered = journey?.arrived == true && journey.acceptedBy(state)
    val destination = if (covered) state else frame.state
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
    val live = remember(state, peek) {
        TopicSwipeFrame(state, state.neighbour(false, peek), state.neighbour(true, peek))
    }
    WarmTopicMedia(live)
    val frame = motion.frozen ?: live
    // A cold slot can become available while the pointer is down. Keep an already visible page
    // stable, including across UP when the ViewModel immediately moves on to the next pair.
    SideEffect {
        if (motion.frozen != null && motion.flight == null && frame.state.request == state.request) {
            motion.fillMissing(live)
        }
    }
    val journey = motion.flight
    val covered = journey?.arrived == true
    val active = topicArrival(motion, frame, state)
    SideEffect {
        motion.presented = live
        alignment.displayed = active
    }
    val loaded = active.mode as? TopicUiState.Mode.Loaded
    val page = active.request.page
    val source = active.pagerPage
    // Keyed on the page on screen: a search occurrence never inherits the zoom of its source page.
    val zoom = rememberTopicZoomState(Triple(active.request.cat, active.request.post, source), rememberCoroutineScope())
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val total = (state.mode as? TopicUiState.Mode.Loaded)?.topic?.totalPages ?: 0
    TopicHandoff(if (covered) active else state, motion, frame, alignment)
    PostFoldSession(Triple(state.request.cat, state.request.post, state.sessionGeneration)) {
        Box(Modifier.fillMaxSize()) {
            SwipePanes(
                horizontalChild = motion.horizontalChild,
                modifier = Modifier.topicPageSwipe(
                    motion, source, total,
                    enabled = { state.swipeEnabled(source, lifecycle, zoom) },
                    onOpenPage = select,
                ),
                offsetPx = { motion.drawOffset(journey) },
                locked = journey != null,
                covered = covered,
                previewAlpha = { motion.alpha },
                preview = { forward ->
                    SwipeReadingPreview(forward, { motion.drawOffset(journey) }) {
                        TopicNeighbour(frame, motion, forward, state, pollManualExpanded, multiQuoteSelection)
                    }
                },
            ) {
                // The grace hold is still the outgoing page. It must never become the destination.
                if (loaded != null && active.returnPage != null && loaded.topic.page != page) {
                    TopicLoadingSkeleton(page = page)
                } else {
                    content(active, zoom)
                    PlacementMarker(active.placement(), alignment)
                }
            }
            if (loaded != null && motion.frozen == null) {
                LazyListScrollbar(list, Modifier.align(Alignment.CenterEnd))
            }
            motion.hint?.let { ReducedSwipeLabel(it) }
        }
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
            previous = remember(live.left) { live.left?.let { NeighbourMediaPage(it.loaded.displayTopic.posts) } },
            next = remember(live.right) { live.right?.let { NeighbourMediaPage(it.loaded.displayTopic.posts) } },
            showSignatures = state.showSignatures,
            policy = PostMediaDiskCachePolicy.ENABLED,
        )
    }
}

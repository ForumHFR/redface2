package fr.forumhfr.redface2.feature.flags

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import fr.forumhfr.redface2.core.ui.motion.rememberScreenAnimationsEnabled
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipePanes
import fr.forumhfr.redface2.core.ui.pager.animatePaneOffset
import fr.forumhfr.redface2.core.ui.pager.paneOffset
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

internal data class FlagSwipeFrame(
    val body: FlagsBodyState,
    val left: FlagTabPreview,
    val right: FlagTabPreview,
    // A replacement may carry the incoming preview past the centre without ever mounting its list.
    val middle: FlagTabPreview? = null,
) {
    val centerTab: FlagTab get() = middle?.tab ?: body.selectedTab

    fun side(forward: Boolean): FlagTabPreview = if (forward) right else left

    fun previewFor(target: FlagTab, forward: Boolean): FlagTabPreview = when {
        middle?.tab == target -> middle
        body.selectedTab == target -> resolveFlagPreview(target, body.flagsState, body.dtListState)
        else -> side(forward).takeIf { it.tab == target } ?: FlagTabPreview(target)
    }

    fun withSide(forward: Boolean, preview: FlagTabPreview): FlagSwipeFrame =
        if (forward) copy(right = preview) else copy(left = preview)
}

internal data class FlagFlight(
    val preview: FlagTabPreview,
    val source: FlagTab,
    val returnsToOrigin: Boolean,
    val arrived: Boolean = false,
)

internal data class FlagSwipeHint(val tab: FlagTab, val forward: Boolean, val armed: Boolean)

/** Lives above both the pointer detector and the replaceable list. A new owner cancels its own scope. */
@Composable
internal fun rememberFlagsSwipeTransition(
    account: String,
    withDt: Boolean,
    animated: Boolean = rememberScreenAnimationsEnabled(),
): FlagsSwipeTransition {
    val density = LocalDensity.current.density
    return key(account, withDt, animated, density) {
        val scope = rememberCoroutineScope()
        remember { FlagsSwipeTransition(account, withDt, animated, density, scope) }
    }
}

internal class FlagsSwipeTransition(
    val account: String,
    val withDt: Boolean,
    val animated: Boolean,
    private val density: Float,
    private val scope: CoroutineScope,
) {
    val tabs = flagTabs(withDt)
    var presented: FlagSwipeFrame? = null
    var frozen by mutableStateOf<FlagSwipeFrame?>(null)
        private set
    var flight by mutableStateOf<FlagFlight?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(1f)
        private set
    var hint by mutableStateOf<FlagSwipeHint?>(null)
        private set
    private var dragOrigin = 0f
    private var width = 0
    private var spring: Job? = null

    fun resize(value: Int) {
        if (width != value) {
            reset()
            width = value
        }
    }

    fun renderedTab(payload: FlagTab): FlagTab =
        if (flight?.arrived == false) checkNotNull(frozen).body.selectedTab else payload

    fun canStart(source: FlagTab): Boolean =
        width > 0 && source in tabs && presented?.body?.selectedTab == source && flight == null

    fun capture() {
        spring?.cancel()
        // A second drag can interrupt the return spring before deferred data is safe to show.
        dragOrigin = offset
        if (frozen == null) frozen = presented
    }

    fun follow(dx: Float, widthPx: Float) {
        if (animated) {
            offset = paneOffset(dragOrigin + dx, widthPx, density, hasTarget = true)
        } else {
            val forward = dx < 0f
            val threshold = swipeCommitDistancePx(widthPx, MIN_COMMIT_DISTANCE.value * density)
            hint = frozen?.side(forward)?.takeIf { dx != 0f }?.let {
                FlagSwipeHint(it.tab, forward, abs(dx) >= threshold)
            }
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

    fun tap(source: FlagTab, target: FlagTab, select: (FlagTab) -> Unit) {
        if (target !in tabs) return
        // A re-tap belongs to the selected tab's filter, even during travel.
        if (source == target) return select(target)
        if (flight?.arrived == true) reset()
        if (flight != null || canStart(source)) {
            commit(target, swipeForward = null, velocity = 0f, select = select)
        } else {
            reset()
            select(target)
        }
    }

    fun commit(target: FlagTab, swipeForward: Boolean?, velocity: Float, select: (FlagTab) -> Unit) {
        spring?.cancel()
        val frame = checkNotNull(frozen ?: presented)
        val source = flight?.preview?.tab ?: frame.body.selectedTab
        val forward = flagsTabSlideForward(tabs.indexOf(source), tabs.indexOf(target), swipeForward)
        val side = frame.side(forward)
        val preview = frame.previewFor(target, forward)
        val exit = if (forward) -width.toFloat() else width.toFloat()
        val returning = target == frame.centerTab
        // Never replace a visible pane with the new choice. Keep both positions until the old
        // source is entirely outside the viewport, then reuse its slot in the same spring.
        val through = !returning && offset * exit > 0f && side.tab != target
        val destination = when {
            returning -> 0f
            through -> 2f * exit
            else -> exit
        }
        val journey = FlagFlight(
            preview = preview,
            source = source,
            // The centre may already be a preview on a two-width trip. Only the original body
            // owns the scroll position that was visible when the first flight started.
            returnsToOrigin = target == frame.body.selectedTab,
            arrived = !animated || offset == destination,
        )
        hint = null
        frozen = if (through || returning) frame else frame.withSide(forward, preview)
        flight = journey
        select(target)
        if (journey.arrived) return
        val onward = if (through) frame.copy(middle = side).withSide(forward, preview) else null
        spring = scope.launch {
            travel(destination, velocity, onward)
            flight = journey.copy(arrived = true)
        }
    }

    private suspend fun travel(destination: Float, velocity: Float, onward: FlagSwipeFrame?) {
        // On a two-width trip the incoming pane becomes the centre slot at the halfway point.
        // Shift its origin by exactly one width so its screen position and velocity are continuous.
        val boundary = destination / 2f
        animatePaneOffset(offset, destination, density, velocity) { x ->
            if (onward != null && abs(x) >= abs(boundary)) {
                frozen = onward
                offset = x - boundary
            } else {
                offset = x
            }
        }
    }

    suspend fun reveal(landing: FlagFlight, fade: Boolean) {
        if (fade && animated) {
            Animatable(1f).animateTo(0f, tween(90, easing = LinearEasing)) {
                if (flight === landing) alpha = value
            }
        }
        if (flight === landing) reset()
    }

    fun reset() {
        spring?.cancel()
        offset = 0f
        alpha = 1f
        hint = null
        flight = null
        frozen = null
    }
}

/** Observe each physical neighbour only at rest, starting on separate frames after the first layout. */
@Composable
private fun preparedPreview(
    motion: FlagsSwipeTransition,
    source: FlagTab,
    forward: Boolean,
    actions: AuthenticatedActions,
): FlagTabPreview {
    val target = motion.tabs.neighbour(source, forward) ?: source
    var preview by remember(motion, target) { mutableStateOf(FlagTabPreview(target)) }
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(actions)
    LaunchedEffect(motion, target, owner) {
        if (!motion.animated || target == source) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val idle = snapshotFlow { motion.frozen == null }
            idle.first { it }
            repeat(if (forward) 1 else 2) { withFrameNanos { } }
            idle.first { it }
            // Keep the subscription across cancelled swipes. Reopening it could reread Room on
            // every return. Conflate ordinary updates while the previously drawn pair is frozen.
            flow { emitAll(latest.observePreview(motion.account, target)) }.catch { cause ->
                // A failed neighbour read must not cancel the active screen or its other preview.
                if (cause is CancellationException || cause !is Exception) throw cause
                emit(FlagTabPreview(target))
            }.collectLatest { result ->
                idle.first { it }
                preview = result
            }
        }
    }
    return preview
}

@Composable
internal fun FlagsSwipeHost(
    motion: FlagsSwipeTransition,
    state: FlagsBodyState,
    actions: AuthenticatedActions,
    listStates: FlagTabListStates,
    content: @Composable (FlagsBodyState) -> Unit,
) {
    val live = rememberUpdatedState(
        FlagSwipeFrame(
            state,
            preparedPreview(motion, state.selectedTab, false, actions),
            preparedPreview(motion, state.selectedTab, true, actions),
        ),
    )
    // Freezing the already applied frame changes no composable input. Subsequent ordinary updates
    // are deferred until release. Account and tab topology changes replace the motion immediately.
    val frame = remember(motion) {
        derivedStateOf(structuralEqualityPolicy()) { motion.frozen ?: live.value }
    }.value
    val flight = motion.flight
    val covered = flight?.arrived == true && state.selectedTab == flight.preview.tab
    val active = if (covered) state else frame.body
    val list = listStates.forTab(active.selectedTab)
    key(motion) { KeepFlagLandingAtTop(active, list) }
    SideEffect { motion.presented = live.value }
    LaunchedEffect(motion, state.selectedTab, flight) {
        // A competing selection, or a rejected selection once travel ends, must not strand a latch.
        val journey = flight ?: return@LaunchedEffect
        val superseded = state.selectedTab != journey.source
        if (state.selectedTab != journey.preview.tab && (journey.arrived || superseded)) {
            motion.reset()
        }
    }
    SwipePanes(
        modifier = Modifier.onSizeChanged { motion.resize(it.width) }
            .flagsTabSwipe(motion, state.selectedTab, actions),
        offsetPx = { motion.offset },
        locked = flight != null,
        covered = covered,
        previewAlpha = { motion.alpha },
        preview = { forward ->
            if (motion.animated) {
                FlagPreviewPane(frame.side(forward), frame.body.categoryBandStyle, frame.body.funnyEmptyState)
            }
        },
    ) {
        if (frame.middle != null && !covered) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                FlagPreviewPane(frame.middle, frame.body.categoryBandStyle, frame.body.funnyEmptyState)
            }
        } else {
            key(active.selectedTab) {
                FlagLanding(motion, active, list, flight?.takeIf { covered }) {
                    content(active)
                }
            }
        }
    }
}

/** A fresh placed node acknowledges this tab, including listless states. Never wait for network. */
@Composable
private fun FlagLanding(
    motion: FlagsSwipeTransition,
    active: FlagsBodyState,
    list: LazyListState?,
    landing: FlagFlight?,
    content: @Composable () -> Unit,
) {
    var placed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { placed = true }) {
        content()
        DelayedFlagPreview(motion, active, landing)
        motion.hint?.let { ReducedSwipeLabel(it) }
    }
    if (landing == null) return
    val hasList = if (active.selectedTab == FlagTab.Dt) {
        active.dtListState is DtListUiState.Content
    } else {
        active.flagsState is FlagsListUiState.Success
    }
    val arrivedCold = remember(motion) { active.awaitingContent() }
    LaunchedEffect(motion, landing, hasList) {
        snapshotFlow { placed }.first { it }
        val recall = !landing.returnsToOrigin && active.searchQuery.isBlank()
        if (recall && hasList && list != null) {
            // #106 normally already requested the top. Check the actual layout, since a pending
            // request can report index zero before the saved scroll position has been remeasured.
            val first = list.layoutInfo.visibleItemsInfo.firstOrNull()
            if (first?.index != 0 || first.offset != 0) list.scrollToItem(0)
        }
        motion.reveal(landing, !arrivedCold && landing.preview.skeleton && hasList)
    }
}

/** Fixed feedback for zero animation scale. Only the direction and threshold change the label. */
@Composable
private fun BoxScope.ReducedSwipeLabel(hint: FlagSwipeHint) {
    val tab = stringResource(if (hint.tab == FlagTab.Red) R.string.flags_tab_read_only else flagTabLabel(hint.tab))
    val border = if (hint.armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier.align(BiasAlignment(0f, -0.24f)).semantics { hideFromAccessibility() },
        shape = CircleShape,
        border = BorderStroke(2.dp, border),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(if (hint.forward) "$tab ›" else "‹ $tab", Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

private fun FlagsBodyState.awaitingContent(): Boolean = when (selectedTab) {
    FlagTab.Dt -> dtListState == DtListUiState.Loading
    else -> restBlock == null && (flagsState == null || flagsState == FlagsListUiState.Loading)
}

/**
 * If travel wins the race, keep the same visual over the real loading body after unlock. The
 * destination can immediately be left by swipe. A subsequent refresh cannot recreate this cover.
 */
@Composable
private fun DelayedFlagPreview(motion: FlagsSwipeTransition, body: FlagsBodyState, landing: FlagFlight?) {
    val loading = body.awaitingContent()
    var pending by remember(motion) { mutableStateOf(landing?.preview?.takeIf { loading }) }
    val preview = pending ?: return
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(loading) {
        if (!loading) {
            if (motion.animated && preview.skeleton) {
                snapshotFlow { motion.frozen == null }.collectLatest { idle ->
                    if (idle) {
                        opacity.animateTo(0f, tween(90, easing = LinearEasing))
                        pending = null
                    }
                }
            } else {
                pending = null
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = opacity.value }
            .background(MaterialTheme.colorScheme.surface)
            .focusProperties { canFocus = false }
            .clearAndSetSemantics { hideFromAccessibility() },
    ) {
        FlagPreviewPane(preview, body.categoryBandStyle, body.funnyEmptyState)
    }
}

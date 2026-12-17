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
import fr.forumhfr.redface2.core.ui.pager.CaughtPane
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipePaneTransition
import fr.forumhfr.redface2.core.ui.pager.SwipePanes
import fr.forumhfr.redface2.core.ui.pager.SwipePreview
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import fr.forumhfr.redface2.core.ui.pager.swipeLanding
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

internal data class FlagSwipeFrame(
    val body: FlagsBodyState,
    val left: FlagTabPreview,
    val right: FlagTabPreview,
) {
    fun side(forward: Boolean): FlagTabPreview = if (forward) right else left
}

internal data class FlagFlight(val preview: FlagTabPreview, val forward: Boolean, val arrived: Boolean = false)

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
    animated: Boolean,
    density: Float,
    scope: CoroutineScope,
) : SwipePaneTransition<FlagSwipeFrame, FlagFlight, FlagSwipeHint>(animated, density, scope) {
    val tabs = flagTabs(withDt)

    override fun targetsReader(reader: FlagSwipeFrame, journey: FlagFlight): Boolean =
        reader.body.selectedTab == journey.preview.tab

    val returningTab: FlagTab? get() = returningReader?.body?.selectedTab

    fun renderedTab(payload: FlagTab): FlagTab =
        if (flight?.arrived == false) checkNotNull(frozen).body.selectedTab else payload

    fun canStart(source: FlagTab): Boolean =
        width > 0 && source in tabs && (presented?.body?.selectedTab == source ||
            flight?.preview?.tab == source || caught?.landing?.preview?.tab == source)

    fun captureTab(tab: FlagTab) {
        capture()
        val frame = frozen ?: return
        if (frame.body.selectedTab != tab) {
            // The picker already owns this tab even if its first payload has not been composed.
            frozen = FlagSwipeFrame(
                frame.body.copy(selectedTab = tab, flagsState = null),
                FlagTabPreview(checkNotNull(tabs.neighbour(tab, false))),
                FlagTabPreview(checkNotNull(tabs.neighbour(tab, true))),
            )
        }
        // The entire reverse gesture can precede composition of the selected tab. The last
        // displayed body is already filtered and belongs to this account and tab topology.
        val previous = caught?.frame?.body ?: return
        val preview = resolveFlagPreview(previous.selectedTab, previous.flagsState, previous.dtListState)
        fillMissing(preview.copy(hideReadActive = previous.hideReadActive))
    }

    /** A late projection can fill an empty neighbour once, never replace visible rows. */
    fun fillMissing(preview: FlagTabPreview) {
        val frame = frozen ?: return
        if (flight != null || caught == null || preview.skeleton) return
        when {
            frame.left.tab == preview.tab && frame.left.skeleton -> frozen = frame.copy(left = preview)
            frame.right.tab == preview.tab && frame.right.skeleton -> frozen = frame.copy(right = preview)
        }
    }

    fun follow(dx: Float, widthPx: Float) {
        if (animated) {
            drag(dx, hasTarget = true)
        } else {
            val forward = dx < 0f
            val threshold = swipeCommitDistancePx(widthPx, MIN_COMMIT_DISTANCE.value * density)
            hint = frozen?.side(forward)?.takeIf { dx != 0f }?.let {
                FlagSwipeHint(it.tab, forward, abs(dx) >= threshold)
            }
        }
    }

    fun tap(source: FlagTab, target: FlagTab, select: (FlagTab) -> Unit) {
        if (target !in tabs) return
        // The picker already reflects the selected tab during travel. A re-tap belongs to its
        // filter. A different choice supersedes either spring and starts from the selected body.
        if (source == target) return select(target)
        reset()
        if (canStart(source)) {
            commit(target, swipeForward = null, velocity = 0f, select = select)
        } else {
            select(target)
        }
    }

    fun commit(target: FlagTab, swipeForward: Boolean?, velocity: Float, select: (FlagTab) -> Unit) {
        val frame = checkNotNull(frozen ?: presented)
        val forward = flagsTabSlideForward(tabs.indexOf(frame.body.selectedTab), tabs.indexOf(target), swipeForward)
        val preview = frame.side(forward).takeIf { it.tab == target } ?: FlagTabPreview(target)
        val exit = if (forward) -width.toFloat() else width.toFloat()
        val journey = FlagFlight(preview, forward)
        travel(journey, journey.copy(arrived = true), exit, velocity) { select(target) }
    }
}

/** Prepare the selected tab’s neighbours during travel. A drag retains its captured pair. */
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
            val available = snapshotFlow {
                val slot = motion.frozen?.side(forward)
                slot == null || motion.flight != null ||
                    (motion.caught != null && slot.tab == target && slot.skeleton)
            }
            available.first { it }
            repeat(if (forward) 1 else 2) { withFrameNanos { } }
            available.first { it }
            // Keep the subscription across cancelled swipes. Reopening it could reread Room on
            // every return. Conflate ordinary updates while the previously drawn pair is frozen.
            flow { emitAll(latest.observePreview(motion.account, target)) }.catch { cause ->
                // A failed neighbour read must not cancel the active screen or its other preview.
                if (cause is CancellationException || cause !is Exception) throw cause
                emit(FlagTabPreview(target))
            }.collectLatest { result ->
                available.first { it }
                preview = result
                motion.fillMissing(result)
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
    // Keep the latest selected body available to the picker even while a swipe draws its frozen pair.
    SideEffect {
        motion.presented = live.value
    }
    val flight = motion.flight
    val covered = flight?.arrived == true && state.selectedTab == flight.preview.tab
    val held = { pane: CaughtPane<FlagSwipeFrame, FlagFlight> -> pane.frame.body.preview(pane.landing.preview) }
    // A reversal can return to the exact same rows in a newly collected state instance.
    val body = if (covered) state else motion.readerFrame(frame).body
    val active = remember(body) { body }
    val list = listStates.forTab(active.selectedTab)
    key(motion) { KeepFlagLandingAtTop(active, list) }
    LaunchedEffect(motion, state.selectedTab, flight) {
        // A competing selection, or a rejected selection once travel ends, must not strand a latch.
        val journey = flight ?: return@LaunchedEffect
        val superseded = state.selectedTab != frame.body.selectedTab
        if (state.selectedTab != journey.preview.tab && (journey.arrived || superseded)) {
            // At full width or zero scale the collector may still have the old selected tab.
            if (!superseded) repeat(2) { withFrameNanos { } }
            if (motion.flight === journey) motion.reset()
        }
    }
    Box(Modifier.fillMaxSize()) {
        SwipePanes(
            modifier = Modifier.swipeLanding(motion, list).onSizeChanged { motion.resize(it.width) }
                .flagsTabSwipe(motion, state.selectedTab, actions),
            offsetPx = { motion.offset },
            locked = motion.locked,
            covered = covered,
            previewAlpha = { motion.alpha },
            readerId = active.selectedTab,
            departure = motion.departure(held),
            caught = motion.centre(held),
            preview = { forward ->
                val preview = flight?.takeIf { it.forward == forward }?.preview ?: frame.side(forward)
                frame.body.preview(preview)
            },
        ) {
            key(active.selectedTab) {
                FlagLanding(motion, active, list, flight?.takeIf { covered }) { content(active) }
            }
        }
        motion.hint?.let { ReducedSwipeLabel(it) }
    }
}

private fun FlagsBodyState.preview(preview: FlagTabPreview): SwipePreview = SwipePreview(preview.tab) {
    FlagPreviewPane(preview, categoryBandStyle, funnyEmptyState)
}

/**
 * A fresh placed node acknowledges this tab, including listless states. Never wait for network.
 * A real switch recalls the top (#106). When a reversal lands directly on the mounted list,
 * both this placement check and the route's [FlagScrollEffects] preserve its reading position.
 */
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
    }
    if (landing == null) return
    val hasList = if (active.selectedTab == FlagTab.Dt) {
        active.dtListState is DtListUiState.Content
    } else {
        active.flagsState is FlagsListUiState.Success
    }
    val arrivedCold = remember(motion) { active.awaitingContent() }
    val recallTop = active.searchQuery.isBlank() && motion.returningTab != active.selectedTab
    LaunchedEffect(motion, landing, hasList) {
        snapshotFlow { placed }.first { it }
        if (recallTop && hasList && list != null) {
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
                    } else {
                        // A catch of this delayed cover follows the same opaque rule as travel.
                        opacity.snapTo(1f)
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

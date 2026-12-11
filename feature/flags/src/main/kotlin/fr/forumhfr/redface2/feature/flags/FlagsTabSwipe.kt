package fr.forumhfr.redface2.feature.flags

import android.view.MotionEvent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.pager.FLING_VELOCITY_THRESHOLD
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipeReleaseVelocity
import fr.forumhfr.redface2.core.ui.pager.inStartGestureDeadZone
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDirection
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import kotlin.math.abs
import kotlin.math.sign

/** Physical order, shared by preparation, capture and the picker transition. */
internal fun flagTabs(withDt: Boolean): List<FlagTab> = buildList {
    add(FlagTab.Cyan)
    add(FlagTab.Red)
    add(FlagTab.Favorite)
    if (withDt) add(FlagTab.Dt)
    add(FlagTab.Super)
}

internal fun swipeTargetIndex(currentIndex: Int, tabCount: Int, forward: Boolean): Int? {
    if (tabCount <= 1 || currentIndex !in 0 until tabCount) return null
    return (currentIndex + (if (forward) 1 else -1) + tabCount) % tabCount
}

internal fun List<FlagTab>.neighbour(source: FlagTab, forward: Boolean): FlagTab? =
    swipeTargetIndex(indexOf(source), size, forward)?.let { get(it) }

internal fun flagsTabSlideForward(fromIndex: Int, toIndex: Int, swipeForward: Boolean?): Boolean =
    swipeForward ?: (toIndex > fromIndex)

private class SwipeInput(
    val motion: FlagsSwipeTransition,
    val source: FlagTab,
    val actions: AuthenticatedActions,
    val insets: WindowInsets,
    val layout: LayoutDirection,
    val haptics: HapticFeedback,
) {
    fun valid(): Boolean = motion.canStart(source) && actions.isCurrentTab(motion.account, source, motion.withDt)
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
internal fun Modifier.flagsTabSwipe(
    motion: FlagsSwipeTransition,
    source: FlagTab,
    actions: AuthenticatedActions,
): Modifier {
    val live = rememberUpdatedState(
        SwipeInput(
            motion, source, actions, WindowInsets.systemGestures,
            LocalLayoutDirection.current, LocalHapticFeedback.current,
        ),
    )
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            val excluded = inStartGestureDeadZone(
                down.position.x,
                width,
                input.insets.getLeft(this, input.layout),
                input.insets.getRight(this, input.layout),
            )
            if (!excluded && input.valid() && currentEvent.primary(down.id) != null) {
                val drag = FlagDrag(down, width, density, 8.dp.toPx())
                trackSwipe(live, input, drag)
            }
        }
    }
}

private class FlagDrag(
    val down: PointerInputChange,
    val width: Int,
    val density: Float,
    val slop: Float,
) {
    val velocity = SwipeReleaseVelocity().apply { add(down) }
    var signedSlop = 0f
    val captured get() = signedSlop != 0f

    fun releaseDistance(up: PointerInputChange): Float? {
        val delta = up.position - down.position
        if (captured) return delta.x - signedSlop
        val horizontal = abs(delta.x) > slop && abs(delta.x) >= abs(delta.y)
        return if (!up.isConsumed && horizontal) delta.x - delta.x.sign * slop else null
    }
}

private suspend fun AwaitPointerEventScope.trackSwipe(live: State<SwipeInput>, input: SwipeInput, drag: FlagDrag) {
    val motion = input.motion
    var committed = false
    var tracking = true
    try {
        while (tracking) {
            // A real UP can carry the first decisive displacement. Claim it before a row treats
            // the sequence as a tap. MOVE still gives descendants priority on Main and Final.
            val initial = awaitPointerEvent(PointerEventPass.Initial)
            val event = if (initial.primary(drag.down.id)?.changedToUpIgnoreConsumed() == true) {
                initial
            } else {
                awaitPointerEvent()
            }
            val change = event.primary(drag.down.id)
            val latest = live.value
            when {
                change == null || !canTrack(latest, input, drag) -> tracking = false
                change.changedToUpIgnoreConsumed() -> {
                    tracking = false
                    committed = event.realRelease(change) && release(latest, drag, change)
                }
                else -> tracking = trackMovement(motion, drag, change)
            }
        }
    } finally {
        if (drag.captured && !committed) motion.cancelDrag()
    }
}

@Suppress("ReturnCount") // Independent cancellation gates before consumption and capture.
private suspend fun AwaitPointerEventScope.trackMovement(
    motion: FlagsSwipeTransition,
    drag: FlagDrag,
    change: PointerInputChange,
): Boolean {
    if (!change.pressed || change.isConsumed) return false
    if (!drag.captured) {
        val delta = change.position - drag.down.position
        if (abs(delta.y) > drag.slop && abs(delta.y) > abs(delta.x)) return false
        // Main runs after descendants. Check Final too, including the actual slop crossing.
        val final = awaitPointerEvent(PointerEventPass.Final).primary(change.id)
        if (final == null || final.isConsumed) return false
        if (abs(delta.x) > drag.slop) {
            drag.signedSlop = delta.x.sign * drag.slop
            motion.capture()
        }
    }
    if (drag.captured) {
        val dx = change.position.x - drag.down.position.x - drag.signedSlop
        motion.follow(dx, drag.width.toFloat())
        if (change.position.x != change.previousPosition.x) change.consume()
    }
    drag.velocity.add(change)
    return true
}

private fun AwaitPointerEventScope.canTrack(latest: SwipeInput, start: SwipeInput, drag: FlagDrag): Boolean =
    latest.motion === start.motion && latest.source == start.source && latest.valid() &&
        size.width == drag.width && density == drag.density

private fun AwaitPointerEventScope.release(input: SwipeInput, drag: FlagDrag, up: PointerInputChange): Boolean {
    // UP can carry the first decisive movement. Evaluate the whole batch before capturing or
    // consuming it on Initial: a short, slow release still belongs to the row on Main.
    val dx = drag.releaseDistance(up) ?: return false
    drag.velocity.add(up)
    val speed = drag.velocity.releaseVelocityX(up.uptimeMillis)
    val forward = swipeCommitDirection(
        dx,
        speed,
        swipeCommitDistancePx(drag.width.toFloat(), MIN_COMMIT_DISTANCE.toPx()),
        FLING_VELOCITY_THRESHOLD.toPx(),
    )
    val target = forward?.let { input.motion.tabs.neighbour(input.source, it) }
    if (target != null) {
        if (!drag.captured) input.motion.capture()
        input.motion.follow(dx, drag.width.toFloat())
        up.consume()
        input.motion.commit(target, forward, speed, input.actions.onSelectTab)
        input.haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    return target != null
}

@OptIn(ExperimentalComposeUiApi::class)
private fun PointerEvent.primary(id: PointerId): PointerInputChange? {
    if (motionEvent?.actionMasked == MotionEvent.ACTION_CANCEL || changes.any { it.id != id && it.pressed }) {
        return null
    }
    return changes.firstOrNull { it.id == id }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun PointerEvent.realRelease(change: PointerInputChange): Boolean =
    motionEvent?.actionMasked?.let { it == MotionEvent.ACTION_UP } ?: !change.isConsumed

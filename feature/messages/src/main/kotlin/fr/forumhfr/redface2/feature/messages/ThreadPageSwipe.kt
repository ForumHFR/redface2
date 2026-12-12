package fr.forumhfr.redface2.feature.messages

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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.pager.FLING_VELOCITY_THRESHOLD
import fr.forumhfr.redface2.core.ui.pager.MIN_COMMIT_DISTANCE
import fr.forumhfr.redface2.core.ui.pager.SwipeReleaseVelocity
import fr.forumhfr.redface2.core.ui.pager.confirmPageSwipe
import fr.forumhfr.redface2.core.ui.pager.inStartGestureDeadZone
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDirection
import fr.forumhfr.redface2.core.ui.pager.swipeCommitDistancePx
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import kotlin.math.abs
import kotlin.math.sign

/** A synchronous command or session change can beat the next composition (including A -> B -> A). */
internal fun PrivateMessageThreadUiState.acceptsPageInputFrom(displayed: PrivateMessageThreadUiState): Boolean =
    connectedPseudo == displayed.connectedPseudo && sessionGeneration == displayed.sessionGeneration &&
        page == displayed.page && pageGeneration == displayed.pageGeneration && totalPages == displayed.totalPages &&
        !isRefreshing && pendingPage == null && mode is PrivateMessageThreadUiState.Mode.Content

private class SwipeInput(
    val motion: ThreadSwipeTransition,
    val source: Int,
    val totalPages: Int,
    val enabled: () -> Boolean,
    val onOpenPage: (Int) -> Unit,
    val excluded: Density.(Float, Int) -> Boolean,
) {
    fun valid(): Boolean = enabled() && motion.flight == null
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
internal fun Modifier.threadPageSwipe(
    motion: ThreadSwipeTransition,
    state: PrivateMessageThreadUiState,
    enabled: () -> Boolean,
    onOpenPage: (Int) -> Unit,
    insets: WindowInsets = WindowInsets.systemGestures,
): Modifier {
    val layout = LocalLayoutDirection.current
    val haptics = LocalHapticFeedback.current
    val live = rememberUpdatedState(
        SwipeInput(
            motion, state.page, state.totalPages, { !state.isRefreshing && enabled() },
            onOpenPage = { page ->
                onOpenPage(page)
                haptics.confirmPageSwipe()
            },
            excluded = { x, width ->
                inStartGestureDeadZone(x, width, insets.getLeft(this, layout), insets.getRight(this, layout))
            },
        ),
    )
    return onSizeChanged { motion.resize(it.width) }.pointerInput(motion, state.placement(), state.isRefreshing) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            if (width <= 0 || input.excluded(this, down.position.x, width)) return@awaitEachGesture
            if (input.valid() && currentEvent.primary(down.id) != null) {
                val drag = ThreadDrag(down, width, density, 8.dp.toPx())
                trackSwipe(live, input, drag)
            }
        }
    }
}

private class ThreadDrag(
    val down: PointerInputChange,
    val width: Int,
    val density: Float,
    val slop: Float,
) {
    val velocity = SwipeReleaseVelocity().apply { add(down) }
    var signedSlop = 0f
    val captured get() = signedSlop != 0f
}

private suspend fun AwaitPointerEventScope.trackSwipe(live: State<SwipeInput>, input: SwipeInput, drag: ThreadDrag) {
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
                else -> tracking = trackMovement(latest, drag, change)
            }
        }
    } finally {
        if (drag.captured && !committed) motion.cancelDrag()
    }
}

@Suppress("ReturnCount") // Independent cancellation gates before consumption and capture.
private suspend fun AwaitPointerEventScope.trackMovement(
    input: SwipeInput,
    drag: ThreadDrag,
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
            input.motion.capture()
        }
    }
    if (drag.captured) {
        drag.velocity.add(change)
        val dx = change.position.x - drag.down.position.x - drag.signedSlop
        val target = swipeTargetPage(input.source, input.totalPages, dx < 0f)
        input.motion.follow(dx, target)
        if (change.position.x != change.previousPosition.x) change.consume()
    } else {
        drag.velocity.add(change)
    }
    return true
}

private fun AwaitPointerEventScope.canTrack(latest: SwipeInput, start: SwipeInput, drag: ThreadDrag): Boolean =
    latest.motion === start.motion && latest.source == start.source && latest.valid() &&
        size.width == drag.width && density == drag.density

private fun AwaitPointerEventScope.release(input: SwipeInput, drag: ThreadDrag, up: PointerInputChange): Boolean {
    val delta = up.position - drag.down.position
    val crossed = abs(delta.x) > drag.slop && abs(delta.y) <= abs(delta.x)
    if (!drag.captured && (up.isConsumed || !crossed)) return false

    // Inspect the complete UP batch in Initial, before a descendant treats it as a click. A
    // sub-threshold last jump must neither steal that click nor interrupt an existing return.
    drag.velocity.add(up)
    val dx = delta.x - if (drag.captured) drag.signedSlop else delta.x.sign * drag.slop
    val speed = drag.velocity.releaseVelocityX(up.uptimeMillis)
    val forward = swipeCommitDirection(
        dx,
        speed,
        swipeCommitDistancePx(drag.width.toFloat(), MIN_COMMIT_DISTANCE.toPx()),
        FLING_VELOCITY_THRESHOLD.toPx(),
    )
    val target = forward?.let { swipeTargetPage(input.source, input.totalPages, it) }
    if (drag.captured || target != null) {
        if (!drag.captured) input.motion.capture()
        input.motion.follow(dx, swipeTargetPage(input.source, input.totalPages, dx < 0f))
    }
    if (target != null) {
        up.consume()
        input.motion.commit(target, forward, speed, input.onOpenPage)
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

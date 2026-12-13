package fr.forumhfr.redface2.core.ui.pager

import android.view.MotionEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

private const val VERTICAL_TOLERANCE = 1.25f

private class PageDrag(val down: PointerInputChange, val slop: Float) {
    val velocity = SwipeReleaseVelocity().apply { add(down) }
    var vertical: PointerInputChange? = null
    var signedSlop = 0f
    val captured get() = signedSlop != 0f

    fun horizontal(delta: Offset): Boolean =
        maxOf(abs(delta.x), abs(delta.y)) > slop && abs(delta.y) <= abs(delta.x) * VERTICAL_TOLERANCE

    // Allow one slop of wobble around the capture angle before yielding the rest of the gesture.
    fun turnedVertical(delta: Offset): Boolean = abs(delta.y) > abs(delta.x) * VERTICAL_TOLERANCE + slop

    fun held(change: PointerInputChange, timeout: Long): Boolean =
        !captured && change.uptimeMillis - down.uptimeMillis >= timeout

    fun start(delta: Offset) {
        signedSlop = delta.x.sign * minOf(slop, abs(delta.x))
    }
}

/**
 * Capture before a diagonal MOVE can start the vertical list. Yield a clear vertical turn to the
 * list and check the final angle again on UP, including a turn in the last batch. Purely horizontal
 * movement gives children first refusal on Main. Only an accepted [commit] consumes UP.
 */
@Suppress("LongParameterList") // Independent reader-owned motion and selection hooks.
suspend fun AwaitPointerEventScope.trackPageDrag(
    down: PointerInputChange,
    valid: () -> Boolean,
    capture: () -> Unit,
    follow: (Float) -> Unit,
    cancel: () -> Unit,
    commit: (forward: Boolean, speed: Float) -> Boolean,
    child: HorizontalScrollClaim? = null,
    scrollCoveredList: CoveredListScroll? = null,
) {
    if (child?.pointer == down.id || currentEvent.primary(down.id) == null) return
    val drag = PageDrag(down, 8.dp.toPx())
    val width = size.width
    val initialDensity = density
    var committed = false
    try {
        var tracking = true
        while (tracking) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.primary(down.id)
            val validOwner = valid() && size.width == width && density == initialDensity
            when {
                change == null || !validOwner -> tracking = false
                drag.held(change, viewConfiguration.longPressTimeoutMillis) -> tracking = false
                change.changedToUpIgnoreConsumed() -> {
                    tracking = false
                    committed = event.realRelease(change) && releasePageDrag(drag, change, capture, follow, commit)
                }
                else -> tracking = trackMovement(drag, change, capture, follow)
            }
        }
    } finally {
        if (drag.captured && !committed) cancel()
    }
    // A turn after capture also springs back before the list takes over.
    scrollCovered(drag, scrollCoveredList)
}

@Suppress("ReturnCount") // A consumed event, a child claim and a vertical crossing independently end tracking.
private suspend fun AwaitPointerEventScope.trackMovement(
    drag: PageDrag,
    change: PointerInputChange,
    capture: () -> Unit,
    follow: (Float) -> Unit,
): Boolean {
    if (!change.pressed || change.isConsumed) return false
    val delta = change.position - drag.down.position
    if (drag.captured && drag.turnedVertical(delta)) {
        drag.vertical = change
        return false
    }
    if (!drag.captured && abs(delta.y) <= drag.slop) {
        val final = awaitPointerEvent(PointerEventPass.Final).primary(change.id)
        if (final == null || final.isConsumed) return false
        if (abs(delta.x) <= drag.slop) {
            drag.velocity.add(change)
            return true
        }
    }
    if (!drag.captured) {
        if (!drag.horizontal(delta)) {
            drag.vertical = change
            return false
        }
        drag.start(delta)
        capture()
    }
    drag.velocity.add(change)
    follow(delta.x - drag.signedSlop)
    change.consume()
    return true
}

// DOWN hit the input shield, so the real list cannot pick this pointer up even after reveal.
// Only this path needs a bridge. At rest leave native scrolling, nested scroll and fling alone.
private suspend fun AwaitPointerEventScope.scrollCovered(
    drag: PageDrag,
    scroll: CoveredListScroll?,
) {
    val first = drag.vertical ?: return
    if (scroll == null) return
    val start = drag.down.position.y
    var previous = start + (first.position.y - start).sign * drag.slop
    val tracker = VelocityTracker().apply { addPointerInputChange(drag.down) }
    var change = first
    var speed = 0f
    try {
        while (change.pressed && !change.isConsumed) {
            tracker.addPointerInputChange(change)
            scroll.drag(previous - change.position.y)
            previous = change.position.y
            change.consume()
            val event = awaitPointerEvent(PointerEventPass.Initial)
            change = event.primary(first.id) ?: break
            if (change.changedToUpIgnoreConsumed() && event.realRelease(change)) {
                tracker.addPointerInputChange(change)
                val limit = viewConfiguration.maximumFlingVelocity
                speed = -tracker.calculateVelocity().y.coerceIn(-limit, limit)
            }
        }
    } finally {
        // Cancellation, transfer to a second finger and disposal must never launch a fling.
        scroll.end(speed)
    }
}

private fun AwaitPointerEventScope.releasePageDrag(
    drag: PageDrag,
    up: PointerInputChange,
    capture: () -> Unit,
    follow: (Float) -> Unit,
    commit: (Boolean, Float) -> Boolean,
): Boolean {
    val delta = up.position - drag.down.position
    if (!drag.horizontal(delta) || (!drag.captured && up.isConsumed)) return false
    drag.velocity.add(up)
    val dx = delta.x - if (drag.captured) drag.signedSlop else delta.x.sign * drag.slop
    val speed = drag.velocity.releaseVelocityX(up.uptimeMillis)
    val forward = swipeCommitDirection(
        dx,
        speed,
        swipeCommitDistancePx(size.width.toFloat(), MIN_COMMIT_DISTANCE.toPx()),
        FLING_VELOCITY_THRESHOLD.toPx(),
        flingEligible = abs(delta.x) >= MIN_FLING_DISTANCE.toPx(),
    )
    if (drag.captured) follow(dx)
    if (forward != null && !drag.captured) {
        drag.start(delta)
        capture()
        follow(dx)
    }
    val accepted = forward != null && commit(forward, speed)
    if (accepted) up.consume()
    return accepted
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

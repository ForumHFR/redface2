package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize

/**
 * Keeps clicks on post controls immediate when their labels are outside text selection.
 * The inner pointer modifier sees unclaimed events before clickable on the Main pass. Consuming
 * only the repeated up cancels its click while leaving child links and text selection in control.
 * Use [postControlLabelHitTarget] on a frame's label row when it shares the frame with selectable text.
 */
internal fun Modifier.postControlClickable(
    tapState: PostControlTapState,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = clickable(onClickLabel = onClickLabel, onClick = onClick).pointerInput(tapState) {
    tapState.detectTaps(this)
}

/**
 * Gives labels inside a clickable frame a direct pointer hit. `DisableSelection` only removes
 * their own selection handlers, so nearby selectable text can otherwise reach into the label
 * row through its minimum touch target. The frame still handles clicks and their semantics.
 */
internal fun Modifier.postControlLabelHitTarget(): Modifier = then(PostControlLabelElement)

private data object PostControlLabelElement : ModifierNodeElement<PostControlLabelNode>() {
    override fun create() = PostControlLabelNode()

    override fun update(node: PostControlLabelNode) = Unit
}

private class PostControlLabelNode : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit

    override fun onCancelPointerInput() = Unit
}

/** The movable post body keeps this state when resetting selection detaches the pointer handler. */
@Composable
internal fun rememberPostControlTapState(): PostControlTapState = remember { PostControlTapState() }

internal class PostControlTapState {
    private var previousTap: ObservedTap? = null

    suspend fun detectTaps(scope: PointerInputScope) = scope.awaitEachGesture {
        val down = awaitFirstDown()
        val firstTap = previousTap
        previousTap = null
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        val isRepeatedTap = firstTap?.matches(
            uptimeMillis = down.uptimeMillis,
            position = down.position,
            doubleTapTimeoutMillis = viewConfiguration.doubleTapTimeoutMillis,
            touchSlop = viewConfiguration.touchSlop,
        ) == true
        if (isRepeatedTap) {
            up.consume()
        } else {
            previousTap = ObservedTap(up.uptimeMillis, down.position)
        }
    }
}

/**
 * Observes selection-release gestures on a reading list without consuming descendants' events.
 * A single-pointer press that reaches the long-press timeout, or the second down of a double-tap,
 * calls [onSelectionPlausible], allowing the host to mark text selection as plausible. A later
 * plain tap calls [onTap]; the host decides whether that armed state warrants recreating its
 * visible selection owners (#1391).
 *
 * A tap is strictly an up before the timeout, without touch slop or a second pressed pointer. The
 * timeout is evaluated on the up event too, so an up exactly on the boundary is never a tap.
 */
fun Modifier.releasePostSelectionOnTap(
    onSelectionPlausible: () -> Unit,
    onTap: () -> Unit,
): Modifier = pointerInput(onSelectionPlausible, onTap) {
    var lastTap: ObservedTap? = null
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial,
        )
        val startsDoubleTap = lastTap?.matches(
            uptimeMillis = down.uptimeMillis,
            position = down.position,
            doubleTapTimeoutMillis = viewConfiguration.doubleTapTimeoutMillis,
            touchSlop = viewConfiguration.touchSlop,
        ) == true
        if (startsDoubleTap) onSelectionPlausible()
        var isTap = true
        var isTracking = true
        var longPressReported = false
        while (isTracking) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                isTap = false
                isTracking = false
            } else {
                if (event.changes.any { it.id != down.id && it.pressed }) isTap = false
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) isTap = false
                val timedOut = change.uptimeMillis - down.uptimeMillis >=
                    viewConfiguration.longPressTimeoutMillis
                if (isTap && timedOut && !longPressReported) {
                    longPressReported = true
                    onSelectionPlausible()
                }
                if (timedOut) isTap = false
                if (change.changedToUpIgnoreConsumed()) {
                    if (isTap) {
                        // Keep the validated tap's down event, as foundation's ClicksCounter does.
                        lastTap = ObservedTap(down.uptimeMillis, down.position)
                        // This up completes the selection gesture itself; only a later plain tap
                        // may release the selection owner armed by its second down.
                        if (!startsDoubleTap) onTap()
                    }
                    isTracking = false
                }
            }
        }
    }
}

private data class ObservedTap(
    val uptimeMillis: Long,
    val position: Offset,
) {
    fun matches(
        uptimeMillis: Long,
        position: Offset,
        doubleTapTimeoutMillis: Long,
        touchSlop: Float,
    ): Boolean {
        val elapsed = uptimeMillis - this.uptimeMillis
        return elapsed in 0L until doubleTapTimeoutMillis &&
            (position - this.position).getDistance() <= touchSlop
    }
}

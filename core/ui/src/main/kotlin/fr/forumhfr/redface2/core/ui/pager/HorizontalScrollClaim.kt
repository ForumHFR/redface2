package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput

/** A wide descendant sees DOWN before its parent on Main. Reserve only that pointer, without
 * consuming anything: vertical scrolling, selection and taps inside it must still work. */
class HorizontalScrollClaim {
    internal var pointer: PointerId? = null
}

internal val LocalHorizontalScrollClaim = staticCompositionLocalOf<HorizontalScrollClaim?> { null }

@Composable
internal fun Modifier.reserveHorizontalScroll(state: ScrollState): Modifier {
    val claim = LocalHorizontalScrollClaim.current ?: return this
    return pointerInput(claim, state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (state.maxValue > 0) {
                claim.pointer = down.id
                try {
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                } finally {
                    claim.pointer = null
                }
            }
        }
    }
}

package fr.forumhfr.redface2.core.ui.pager

import android.os.SystemClock
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_RELEASE_AGE_MS = 300L

/** Route only gestures that started on the shield through the viewport's nested scroll parents. */
@Composable
fun Modifier.swipeLanding(motion: SwipePaneTransition<*, *, *>, list: LazyListState?): Modifier {
    val fling = ScrollableDefaults.flingBehavior()
    SideEffect {
        motion.landingList = list
        motion.fling = fling
    }
    return nestedScroll(PaneConnection, motion.dispatcher)
}

private object PaneConnection : NestedScrollConnection

/**
 * One destination, including a finger still down when the shield leaves. Accumulate only until
 * alignment. A real list scroll then owns the drag through release, so the existing scroll-stop
 * observers see the final reading position even for a slow drag without a fling.
 */
class CoveredListScroll internal constructor(
    private val scope: CoroutineScope,
    private val dispatcher: NestedScrollDispatcher,
) {
    private var list: LazyListState? = null
    private var fling: FlingBehavior? = null
    private var job: Job? = null
    private var pending = 0f
    private var release: Float? = null
    private var releasedAt = 0L
    private var uncovered = false

    internal fun drag(delta: Float) {
        pending += delta
        release = null
        startIfReady()
    }

    internal fun end(velocity: Float) {
        releasedAt = SystemClock.uptimeMillis()
        release = velocity
    }

    internal fun align(target: LazyListState?, behavior: FlingBehavior?) {
        list = target
        fling = behavior
        startIfReady()
    }

    internal fun uncover() {
        // Preserve the distance on a cold landing, but never replay a long-finished throw.
        if (release != null && SystemClock.uptimeMillis() - releasedAt > MAX_RELEASE_AGE_MS) release = 0f
        uncovered = true
    }

    internal fun detach() {
        job?.cancel()
        list = null
        pending = 0f
        release = 0f
    }

    private fun startIfReady() {
        val target = list ?: return
        if (pending == 0f || job?.isActive == true) return
        // Drain before the very first translucent frame. During the fade the finger keeps
        // driving the list. Do not start a fling behind a cover that may still be caught.
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            target.scroll {
                drain()
                do {
                    withFrameNanos { drain() }
                } while (!uncovered || release == null)
                val velocity = release ?: return@scroll
                flingList(velocity)
            }
        }
    }

    private fun ScrollScope.drain() {
        val delta = pending
        pending = 0f
        if (delta != 0f) scrollNested(delta, NestedScrollSource.UserInput)
    }

    private suspend fun ScrollScope.flingList(velocity: Float) {
        val available = Velocity(0f, -velocity)
        val remaining = available - dispatcher.dispatchPreFling(available)
        val nested = object : ScrollScope {
            override fun scrollBy(pixels: Float) = this@flingList.scrollNested(pixels, NestedScrollSource.SideEffect)
        }
        // Even a stationary release must let enterAlways finish snapping its app bar.
        val behavior = fling
        val unused = if (behavior == null || remaining.y == 0f) {
            remaining
        } else {
            Velocity(0f, -with(behavior) { nested.performFling(-remaining.y) })
        }
        dispatcher.dispatchPostFling(remaining - unused, unused)
    }

    private fun ScrollScope.scrollNested(delta: Float, source: NestedScrollSource): Float {
        // Nested scroll uses finger coordinates, a non-reversed LazyColumn uses list coordinates.
        val available = Offset(0f, -delta)
        val before = dispatcher.dispatchPreScroll(available, source)
        val remaining = available - before
        val consumed = Offset(0f, -scrollBy(-remaining.y))
        val after = dispatcher.dispatchPostScroll(consumed, remaining - consumed, source)
        return -(before + consumed + after).y
    }
}

package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The incoming pane of the last selection becomes the centre of the next drag. */
class CaughtPane<F, J>(val frame: F, val landing: J, val alpha: Float)

/**
 * The selection belongs to the reader. Here we only transfer the visible pane between gestures.
 * Keep one interrupted landing until the new gesture commits or returns to rest. No queue of
 * commands, and no completion callback can select a page.
 */
abstract class SwipePaneTransition<F : Any, J : Any, H : Any>(
    val animated: Boolean,
    protected val density: Float,
    private val scope: CoroutineScope,
) {
    var presented: F? = null
    var landingList: LazyListState? = null
    var frozen by mutableStateOf<F?>(null)
        protected set
    var flight by mutableStateOf<J?>(null)
        private set
    var caught by mutableStateOf<CaughtPane<F, J>?>(null)
        private set
    var hint by mutableStateOf<H?>(null)
        protected set
    var width by mutableIntStateOf(0)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(1f)
        private set
    private var spring: Job? = null
    private var landing: J? = null
    private var exit = 0f
    private var origin = 0f
    private var scroll = 0f

    fun resize(px: Int) {
        if (width != px) {
            reset()
            width = px
        }
    }

    /** Called only on horizontal capture. DOWN, taps and vertical gestures leave travel alone. */
    fun capture() {
        spring?.cancel()
        if (flight != null) {
            // The old incoming layer is at x - exit, including while its skeleton is fading.
            // Rebase the drawing only. The new gesture's distance and velocity start from scratch.
            caught = CaughtPane(checkNotNull(frozen), checkNotNull(landing), alpha)
            frozen = presented
            flight = null
            alpha = 1f
            if (animated) offset -= exit
        } else if (frozen == null) {
            frozen = presented
        }
        origin = offset
    }

    protected fun drag(dx: Float, hasTarget: Boolean) {
        // At an end page the leftover travel still belongs to the previous neighbour.
        // Apply wall resistance only once the finger actually crosses the centre.
        val x = origin + dx
        offset = paneOffset(x, width.toFloat(), density, hasTarget || x * dx <= 0f)
    }

    protected fun travel(journey: J, arrival: J, destination: Float, velocity: Float, select: () -> Unit) {
        spring?.cancel()
        if (frozen == null) frozen = presented
        hint = null
        alpha = 1f
        scroll = 0f
        exit = destination
        landing = arrival
        val arrived = !animated || offset == exit
        flight = if (arrived) arrival else journey
        select()
        if (!arrived) {
            spring = scope.launch {
                animatePaneOffset(offset, destination, density, velocity) { offset = it }
                flight = arrival
            }
        }
    }

    fun cancelDrag() {
        if (flight != null) return
        hint = null
        spring = scope.launch {
            if (animated) animatePaneOffset(offset, 0f, density, 0f) { offset = it }
            val previous = caught
            frozen = previous?.frame
            flight = previous?.landing
            alpha = previous?.alpha ?: 1f
            offset = if (previous != null && animated) exit else 0f
            caught = null
        }
    }

    /** A cold MP miss has no new content. Return to the last real list, never a skipped cover. */
    fun returnToSource(journey: J) {
        if (flight !== journey) return
        if (caught != null) frozen = presented
        caught = null
        flight = null
        scroll = 0f
        cancelDrag()
    }

    /** The input shield protects links during travel. Replay vertical travel after alignment. */
    fun coveredScroll(): ((Float) -> Unit)? = if (flight == null && caught == null) null else { delta ->
        if (flight != null || caught != null) scroll += delta else landingList?.dispatchRawDelta(delta)
    }

    suspend fun reveal(journey: J, fade: Boolean) {
        if (animated && fade) {
            Animatable(alpha).animateTo(0f, tween(90, easing = LinearEasing)) {
                if (flight === journey) alpha = value
            }
        }
        if (flight === journey) {
            if (scroll != 0f) landingList?.dispatchRawDelta(scroll)
            reset()
        }
    }

    fun reset() {
        spring?.cancel()
        offset = 0f
        alpha = 1f
        scroll = 0f
        hint = null
        frozen = null
        flight = null
        landing = null
        caught = null
    }
}

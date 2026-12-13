package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The incoming pane of the last selection becomes the centre of the next drag. */
class CaughtPane<F, J>(val frame: F, val landing: J, internal val reader: F? = null)

/** The visible strip is either the mounted reader or the preview caught one gesture earlier. */
private class Departure<F, J>(val forward: Boolean, source: F, outgoing: CaughtPane<F, J>?) {
    val reader = if (outgoing == null) source else outgoing.reader
    val pane = outgoing?.takeIf { reader == null }
}

/**
 * The selection belongs to the reader. Here we only transfer the visible pane between gestures.
 * Keep one interrupted landing until the new gesture commits or returns to rest. No queue of
 * commands, and no completion callback can select a page.
 */
open class SwipePaneTransition<F : Any, J : Any, H : Any>(
    val animated: Boolean,
    protected val density: Float,
    private val scope: CoroutineScope,
) {
    var presented: F? = null
    internal var landingList: LazyListState? = null
    internal var fling: FlingBehavior? = null
    internal val dispatcher = NestedScrollDispatcher()
    var frozen by mutableStateOf<F?>(null)
        protected set
    var flight by mutableStateOf<J?>(null)
        private set
    var caught by mutableStateOf<CaughtPane<F, J>?>(null)
        private set
    /** The input shield covers both the travelling pane and an interrupted handoff. */
    val locked: Boolean get() = flight != null || caught != null
    var hint by mutableStateOf<H?>(null)
        protected set
    var width by mutableIntStateOf(0)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(1f)
        private set
    private var strip by mutableStateOf<Departure<F, J>?>(null)
    private var spring: Job? = null
    private var landing: J? = null
    private var exit = 0f
    private var origin = 0f
    private var scroll: CoveredListScroll? = null

    /**
     * Until the seam leaves the viewport, keep the same reader or the preceding caught pane.
     * Only the last two visible panes survive, even after several successive interruptions.
     */
    fun departure(preview: (CaughtPane<F, J>) -> SwipePreview): SwipeDeparture? =
        strip?.let { SwipeDeparture(it.forward, it.pane?.let(preview)) }

    /** Catching a return moves the reader itself to the centre, with no projection over it. */
    fun centre(preview: (CaughtPane<F, J>) -> SwipePreview): SwipePreview? =
        caught?.takeIf { it.reader == null }?.let(preview)

    fun readerFrame(source: F): F = strip?.reader ?: caught?.reader ?: source

    /** A picker can keep the same direction and visible strip while changing the destination. */
    protected open fun targetsReader(reader: F, journey: J): Boolean = false

    /** The reader stays the destination through the last spring frame and until reveal. */
    protected val returningReader: F?
        get() {
            val journey = flight ?: return caught?.reader
            val side = strip ?: return null
            return side.reader?.takeIf { side.forward == (exit < 0f) && targetsReader(it, journey) }
        }

    fun resize(px: Int) {
        if (width != px) {
            reset()
            width = px
        }
    }

    /** Called only on horizontal capture. DOWN, taps and vertical gestures leave travel alone. */
    fun capture() {
        spring?.cancel()
        scroll?.detach()
        if (flight != null) {
            // The old incoming layer is at x - exit. Restore its opaque cover on capture:
            // a translucent skeleton would expose a different list as the new drag progresses.
            // A catch during a fade no longer has an outgoing strip.
            val source = checkNotNull(frozen)
            val moving = animated && flight !== landing
            val incoming = returningReader
            strip = if (moving) Departure(exit > 0f, source, caught) else null
            caught = CaughtPane(source, checkNotNull(landing), incoming)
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
        // A reversal can widen the strip. Keep the mounted rows until the seam disappears.
        if (x * origin <= 0f) strip = null
        offset = paneOffset(x, width.toFloat(), density, hasTarget || x * dx <= 0f)
    }

    protected fun travel(journey: J, arrival: J, destination: Float, velocity: Float, select: () -> Unit) {
        spring?.cancel()
        if (frozen == null) frozen = presented
        hint = null
        alpha = 1f
        scroll?.detach()
        scroll = CoveredListScroll(scope, dispatcher)
        // A gesture returning to a passive pane needs its current projection. The reader
        // already owns its rows and anchor. A superseding command has no new drag origin.
        if (flight == null && strip?.pane != null && widenedStrip(destination)) strip = null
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

    private fun widenedStrip(destination: Float): Boolean =
        destination * origin > 0f && (offset - origin) * origin > 0f

    fun cancelDrag() {
        if (flight != null) return
        hint = null
        spring = scope.launch {
            if (animated) animatePaneOffset(offset, 0f, density, 0f) { offset = it }
            val previous = caught
            frozen = previous?.frame
            flight = previous?.landing
            alpha = 1f
            offset = if (previous != null && animated) exit else 0f
            // Restore the interrupted landing in its original coordinates, including the
            // reader that was crossing the viewport when the cancelled drag caught it.
            strip = previous?.reader?.let { Departure(exit < 0f, it, null) }
            caught = null
        }
    }

    /** A cold MP miss has no new content. Return to the last real list, never a skipped cover. */
    fun returnToSource(journey: J) {
        if (flight !== journey) return
        if (caught != null) frozen = presented
        strip = null
        caught = null
        flight = null
        scroll?.detach()
        scroll = null
        cancelDrag()
    }

    /** A pointer that hit the shield keeps its destination even after reveal. */
    fun coveredScroll(): CoveredListScroll? = scroll.takeIf { locked }

    suspend fun reveal(journey: J, fade: Boolean) {
        if (flight !== journey) return
        val bridge = scroll
        try {
            bridge?.align(landingList, fling)
            if (animated && fade) {
                Animatable(alpha).animateTo(0f, tween(90, easing = LinearEasing)) {
                    if (flight === journey) alpha = value
                }
            }
            if (flight === journey) {
                clearPanes()
                bridge?.uncover()
            }
        } finally {
            // The handoff effect can restart for a different placement of the same journey.
            // Its scroll runs in the reader scope and must not wait forever for uncover().
            if (flight === journey) bridge?.detach()
        }
    }

    fun reset() {
        scroll?.detach()
        scroll = null
        clearPanes()
    }

    private fun clearPanes() {
        spring?.cancel()
        offset = 0f
        alpha = 1f
        hint = null
        frozen = null
        flight = null
        landing = null
        strip = null
        caught = null
    }
}

package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerInputChange

/**
 * One horizontal least-squares estimator per gesture. Feed the original pointer from DOWN through
 * the real UP in untranslated coordinates. Unchanged positions do not extend a fling through a hold.
 */
class SwipeReleaseVelocity {
    private data class Sample(val time: Long, val x: Float)

    private val samples = ArrayDeque<Sample>()

    /** Includes batched moves, even when the last batch arrives with UP. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun add(change: PointerInputChange) {
        change.historical.forEach { add(it.uptimeMillis, it.position.x) }
        add(change.uptimeMillis, change.position.x)
    }

    internal fun add(time: Long, x: Float) {
        val previous = samples.lastOrNull()
        if (previous != null && (previous.x == x || time < previous.time)) return
        samples.addLast(Sample(time, x))
        while (time - samples.first().time > 100) samples.removeFirst()
    }

    /** Signed px/s over the last 100 ms of motion, zero after more than 40 ms at rest. */
    fun releaseVelocityX(upTimeMillis: Long): Float {
        val last = samples.lastOrNull()
        if (last == null || upTimeMillis - last.time > 40) return 0f
        val meanTime = samples.sumOf { (it.time - last.time).toDouble() } / samples.size
        val meanX = samples.sumOf { it.x.toDouble() } / samples.size
        var numerator = 0.0
        var denominator = 0.0
        for (sample in samples) {
            val t = (sample.time - last.time) - meanTime
            numerator += (sample.x - meanX) * t
            denominator += t * t
        }
        return if (denominator == 0.0) 0f else (1000 * numerator / denominator).toFloat()
    }
}

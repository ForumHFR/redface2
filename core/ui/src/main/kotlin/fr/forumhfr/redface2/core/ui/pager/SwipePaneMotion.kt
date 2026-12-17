package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

// Shared by the three surfaces. Distances are in dp, speed in dp/s.
internal val SwipePaneGap = 0.dp
private const val WALL_FRICTION = 0.25f
private const val WALL_LIMIT = 16f
private const val RETURN_STIFFNESS = 700f
private const val COMMIT_STIFFNESS = 400f
private const val MAX_SPRING_SPEED = 2000f

/** Draw offset in pixels for a signed, post-slop drag. The host resolves the physical neighbour. */
fun paneOffset(dx: Float, widthPx: Float, density: Float, hasTarget: Boolean): Float {
    val limit = if (hasTarget) widthPx else WALL_LIMIT * density
    return (if (hasTarget) dx else dx * WALL_FRICTION).coerceIn(-limit, limit)
}

internal data class PaneTranslations(val left: Float, val current: Float, val right: Float)

/** At full travel the incoming pane must always cover the viewport exactly. */
internal fun paneTranslations(x: Float, widthPx: Float, gapPx: Float = 0f): PaneTranslations {
    val gap = if (gapPx == 0f || widthPx <= 0f) 0f else gapPx * (1f - abs(x) / widthPx).coerceIn(0f, 1f)
    val distance = widthPx + gap
    return PaneTranslations(x - distance, x, x + distance)
}

internal data class SpringStep(val displacement: Float, val velocity: Float)

/** Exact critically damped unit-mass step. Stop on crossing the destination even after a fast fling. */
internal fun criticalSpringStep(state: SpringStep, stiffness: Float, seconds: Float): SpringStep {
    val dt = seconds.coerceIn(0f, 0.05f)
    val omega = sqrt(stiffness)
    val decay = exp(-omega * dt)
    val momentum = state.velocity + omega * state.displacement
    val next = (state.displacement + momentum * dt) * decay
    return if (next * state.displacement <= 0f) {
        SpringStep(0f, 0f)
    } else {
        SpringStep(next, (state.velocity - omega * momentum * dt) * decay)
    }
}

/**
 * Animate a viewport in pixels on the caller's frame clock. A return to zero starts at rest.
 * Travel to either edge uses the signed release speed (px/s), clamped only for integration.
 * The caller owns cancellation, reduced motion and content handoff.
 */
suspend fun animatePaneOffset(
    fromPx: Float,
    toPx: Float,
    density: Float,
    velocityX: Float,
    onFrame: (Float) -> Unit,
) {
    val returning = toPx == 0f
    val stiffness = if (returning) RETURN_STIFFNESS else COMMIT_STIFFNESS
    val limit = MAX_SPRING_SPEED * density
    val speed = if (returning) 0f else velocityX.coerceIn(-limit, limit)
    var step = SpringStep(fromPx - toPx, speed)
    var lastFrame: Long? = null
    while (step.displacement != 0f &&
        (abs(step.displacement) >= 0.1f * density || abs(step.velocity) >= 5f * density)
    ) {
        withFrameNanos { now ->
            val seconds = lastFrame?.let { (now - it) / 1e9f } ?: (1f / 60)
            lastFrame = now
            step = criticalSpringStep(step, stiffness, seconds)
            onFrame(toPx + step.displacement)
        }
    }
    onFrame(toPx)
}

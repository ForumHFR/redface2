package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// ADR-018 §1 — shared decisions and feedback. Readers own input, selection and handoff.
fun HapticFeedback.confirmPageSwipe() = performHapticFeedback(HapticFeedbackType.Confirm)

/**
 * #752 — start (edge-gesture) dead zone: `true` when a gesture's DOWN lands inside the system's
 * left/right gesture bands ([leftInsetPx] / [rightInsetPx], from `WindowInsets.systemGestures`).
 * A custom horizontal swipe must not START there: on a real edge the system back gesture wins
 * anyway, and a finger-width miss just inside the band used to fire a surprise tab/page change
 * (beta feedback by Stylken). Distinct from the existing « swipe dead-zone » wording, which
 * denotes the nav-transition collapse (cf. `topicPageSwipe`). Pure → unit-tested without Compose.
 *
 * Edges are clamped to `0..widthPx` (and right ≥ left) so aberrant insets — split-screen or
 * foldable postures reporting bands wider than the window — degrade to a full dead zone at worst
 * instead of an inverted predicate.
 */
fun inStartGestureDeadZone(x: Float, widthPx: Int, leftInsetPx: Int, rightInsetPx: Int): Boolean {
    val leftEdge = leftInsetPx.coerceIn(0, widthPx)
    val rightEdge = (widthPx - rightInsetPx).coerceIn(leftEdge, widthPx)
    return x < leftEdge || x > rightEdge
}

/**
 * Target page of a horizontal swipe (#282), or `null` when the gesture is blocked by an edge.
 * [forward] = true → next page, false → previous page. Pure → unit-tested without Compose.
 *
 * Bounds the result to `1..totalPages` — the same range as the pager's `canGoNext`/`canGoPrevious`.
 * Step from the selected page, even while the preceding selection is still travelling or loading.
 * A search occurrence uses the page of the displayed result.
 */
fun swipeTargetPage(currentPage: Int, totalPages: Int, forward: Boolean): Int? =
    if (forward) {
        (currentPage + 1).takeIf { it <= totalPages }
    } else {
        (currentPage - 1).takeIf { it >= 1 }
    }

/**
 * Direction a finished horizontal drag committed to, or `null` for a no-op (drag too small AND too
 * slow). `true` = next page (leftward drag), `false` = previous page (rightward). Pure → unit-tested
 * without a gesture clock. Edge clamping is the caller's job (via [swipeTargetPage]).
 *
 * Commit when the drag crossed EITHER the distance ([commitDistancePx]) or the fling velocity
 * ([flingThresholdPx]) threshold with sufficient raw travel ([flingEligible], before slop).
 * Direction priority is **distance first, then velocity**: once the
 * drag has travelled past [commitDistancePx], a reverse flick must not flip the selected page.
 * Velocity decides ONLY for a short gesture that never crossed the distance threshold (a quick flick
 * that lifts on the wrong side of its start still goes the way it was thrown). A near-zero orientation
 * never picks an unstable sign. Negative = leftward drag = next page (geometric, deliberately not
 * `LayoutDirection`-aware — the forum content is LTR French).
 */
fun swipeCommitDirection(
    totalDx: Float,
    velocityX: Float,
    commitDistancePx: Float,
    flingThresholdPx: Float,
    flingEligible: Boolean = true,
): Boolean? {
    val committedByDistance = abs(totalDx) >= commitDistancePx
    val committedByFling = flingEligible && abs(velocityX) >= flingThresholdPx
    val orientation = when {
        committedByDistance -> totalDx
        committedByFling -> velocityX
        else -> return null
    }
    return if (orientation == 0f) null else orientation < 0f
}

/** Shared distance threshold for release and the static reduced-motion indicator. */
fun swipeCommitDistancePx(widthPx: Float, minCommitPx: Float): Float =
    maxOf(minCommitPx, widthPx * COMMIT_FRACTION)

// Commit thresholds: a swipe changes page only past a clear intent, never on the bare touch slop.
// Public because each consumer's gesture resolves them against its own layout/density.
private const val COMMIT_FRACTION = 0.20f
val MIN_COMMIT_DISTANCE = 72.dp
val FLING_VELOCITY_THRESHOLD = 400.dp
val MIN_FLING_DISTANCE = 24.dp

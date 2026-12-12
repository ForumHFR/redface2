package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.HistoricalChange
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipePaneMotionTest {
    @Test
    fun `both seams stay exactly one width apart through reversal and full travel`() {
        for (dx in listOf(-500f, -300f, -80.25f, 0f, 12.5f, 300f, 500f)) {
            val x = paneOffset(dx, widthPx = 300f, density = 2f, hasTarget = true)
            val panes = paneTranslations(x, 300f)
            assertEquals(dx.coerceIn(-300f, 300f), panes.current, 0f)
            assertEquals(300f, panes.current - panes.left, 0f)
            assertEquals(300f, panes.right - panes.current, 0f)
        }
    }

    @Test
    fun `the wall resists from the first pixel and stops at sixteen dp`() {
        assertEquals(-10f, paneOffset(-40f, 300f, 2f, false), 0f)
        assertEquals(32f, paneOffset(500f, 300f, 2f, false), 0f)
    }

    @Test
    fun `critical spring uses a nominal first frame and caps stalls at fifty milliseconds`() {
        val start = SpringStep(100f, 0f)
        val first = criticalSpringStep(start, 400f, 1f / 60)
        assertEquals(95.5375f, first.displacement, 0.001f)
        assertEquals(-477.6875f, first.velocity, 0.001f)
        assertEquals(criticalSpringStep(start, 700f, 0.05f), criticalSpringStep(start, 700f, 1f))
        assertEquals(SpringStep(0f, 0f), criticalSpringStep(SpringStep(1f, -1000f), 400f, 0.016f))
        assertTrue(criticalSpringStep(SpringStep(-100f, -500f), 400f, 0.01f).displacement < -100f)
    }

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun `release includes batched history and final up position and ignores old samples`() {
        val tracker = SwipeReleaseVelocity()
        tracker.add(0, 1000f)
        tracker.add(100, 0f)
        // Deliberately off-centre: dropping this history sample would yield 2,000 px/s.
        tracker.add(
            PointerInputChange(
                id = PointerId(0),
                uptimeMillis = 150L,
                position = Offset(100f, 0f),
                pressed = false,
                previousUptimeMillis = 100L,
                previousPosition = Offset.Zero,
                previousPressed = true,
                isInitiallyConsumed = false,
            ).copy(historical = listOf(HistoricalChange(110L, Offset(25f, 0f)))),
        )
        assertEquals(1964.2857f, tracker.releaseVelocityX(150), 0.01f)
        tracker.add(190, 100f)
        assertEquals(1964.2857f, tracker.releaseVelocityX(190), 0.01f)
        assertEquals(0f, tracker.releaseVelocityX(191), 0f)
    }

    @Test
    fun `commit uses the unbounded release and distance wins a counter flick`() {
        val threshold = swipeCommitDistancePx(500f, MIN_COMMIT_DISTANCE.value)
        val fling = FLING_VELOCITY_THRESHOLD.value
        assertEquals(24f, MIN_FLING_DISTANCE.value, 0f)
        assertEquals(null, swipeCommitDirection(15f, -1500f, threshold, fling, flingEligible = false))
        assertEquals(100f, threshold, 0f)
        assertEquals(72f, swipeCommitDistancePx(300f, MIN_COMMIT_DISTANCE.value), 0f)
        assertEquals(null, swipeCommitDirection(99f, -399f, threshold, fling))
        assertEquals(true, swipeCommitDirection(99f, -400f, threshold, fling))
        assertEquals(false, swipeCommitDirection(100f, -5000f, threshold, fling))
    }
}

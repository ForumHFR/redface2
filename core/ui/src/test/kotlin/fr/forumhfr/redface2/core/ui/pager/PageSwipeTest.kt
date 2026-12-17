package fr.forumhfr.redface2.core.ui.pager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSwipeTest {

    // --- swipeTargetPage : bornes ---

    @Test
    fun `forward swipe from a middle page targets the next page`() {
        assertEquals(3, swipeTargetPage(currentPage = 2, totalPages = 5, forward = true))
    }

    @Test
    fun `forward swipe from the last page is blocked`() {
        assertNull(swipeTargetPage(currentPage = 5, totalPages = 5, forward = true))
    }

    @Test
    fun `backward swipe from a middle page targets the previous page`() {
        assertEquals(1, swipeTargetPage(currentPage = 2, totalPages = 5, forward = false))
    }

    @Test
    fun `backward swipe from the first page is blocked`() {
        assertNull(swipeTargetPage(currentPage = 1, totalPages = 5, forward = false))
    }

    @Test
    fun `single-page topic blocks both directions`() {
        assertNull(swipeTargetPage(currentPage = 1, totalPages = 1, forward = true))
        assertNull(swipeTargetPage(currentPage = 1, totalPages = 1, forward = false))
    }

    // --- swipeCommitDirection : seuils de commit + direction ---

    private val commitDistance = 200f
    private val flingThreshold = 900f

    @Test
    fun `no commit when both distance and velocity stay under their thresholds`() {
        assertNull(swipeCommitDirection(totalDx = 50f, velocityX = 100f, commitDistance, flingThreshold))
    }

    @Test
    fun `distance commit leftward is forward`() {
        assertEquals(true, swipeCommitDirection(totalDx = -250f, velocityX = 0f, commitDistance, flingThreshold))
    }

    @Test
    fun `distance commit rightward is backward`() {
        assertEquals(false, swipeCommitDirection(totalDx = 250f, velocityX = 0f, commitDistance, flingThreshold))
    }

    @Test
    fun `a fling decides direction over a small reversed displacement`() {
        // Thrown left (forward) but the finger lifted slightly to the right of its start (totalDx > 0,
        // under the distance threshold). The fling velocity carried the commit, so direction follows it.
        assertEquals(true, swipeCommitDirection(totalDx = 30f, velocityX = -1500f, commitDistance, flingThreshold))
    }

    @Test
    fun `a rightward fling is backward`() {
        assertEquals(false, swipeCommitDirection(totalDx = -30f, velocityX = 1500f, commitDistance, flingThreshold))
    }

    @Test
    fun `an armed leftward distance wins over a contradictory rightward fling`() {
        assertEquals(true, swipeCommitDirection(totalDx = -250f, velocityX = 1500f, commitDistance, flingThreshold))
    }

    @Test
    fun `an armed rightward distance wins over a contradictory leftward fling`() {
        // Symmetric: dragged firmly right past the commit distance, finger flicked back leftward.
        assertEquals(false, swipeCommitDirection(totalDx = 250f, velocityX = -1500f, commitDistance, flingThreshold))
    }

    @Test
    fun `a degenerate zero orientation is a no-op`() {
        assertNull(swipeCommitDirection(totalDx = 0f, velocityX = 0f, commitDistancePx = 0f, flingThresholdPx = 0f))
    }

    // --- swipeCommitDistancePx : seuil partagé geste/indice ---

    @Test
    fun `commit distance falls back to the minimum on a narrow page`() {
        assertEquals(72f, swipeCommitDistancePx(widthPx = 100f, minCommitPx = 72f), TOLERANCE)
    }

    @Test
    fun `commit distance follows the width fraction on a wide page`() {
        // 1000 * 0.20 = 200 > 72 → the fraction wins.
        assertEquals(200f, swipeCommitDistancePx(widthPx = 1000f, minCommitPx = 72f), TOLERANCE)
    }

    // --- #752 start (edge-gesture) dead-zone contract ---
    // A custom horizontal swipe never STARTS inside the system's left/right gesture bands: the real
    // edge belongs to the system back gesture, and a near-miss just inside used to fire a surprise
    // tab/page change (Stylken). The predicate is the shared gate of both gesture sites.

    @Test
    fun `a down inside either gesture band is in the dead zone`() {
        assertTrue(inStartGestureDeadZone(x = 10f, widthPx = 1080, leftInsetPx = 30, rightInsetPx = 30))
        assertTrue(inStartGestureDeadZone(x = 1070f, widthPx = 1080, leftInsetPx = 30, rightInsetPx = 30))
    }

    @Test
    fun `a down between the bands starts the gesture`() {
        assertFalse(inStartGestureDeadZone(x = 540f, widthPx = 1080, leftInsetPx = 30, rightInsetPx = 30))
        // Boundary: exactly ON the inset edge is outside the band (strict comparisons).
        assertFalse(inStartGestureDeadZone(x = 30f, widthPx = 1080, leftInsetPx = 30, rightInsetPx = 30))
        assertFalse(inStartGestureDeadZone(x = 1050f, widthPx = 1080, leftInsetPx = 30, rightInsetPx = 30))
    }

    @Test
    fun `zero insets - three-button nav - never dead-zones`() {
        assertFalse(inStartGestureDeadZone(x = 0f, widthPx = 1080, leftInsetPx = 0, rightInsetPx = 0))
        assertFalse(inStartGestureDeadZone(x = 1080f, widthPx = 1080, leftInsetPx = 0, rightInsetPx = 0))
    }

    @Test
    fun `aberrant insets clamp to the window instead of inverting the predicate`() {
        // Negative insets (bogus provider) behave like zero insets.
        assertFalse(inStartGestureDeadZone(x = 0f, widthPx = 1080, leftInsetPx = -50, rightInsetPx = -50))
        // A band wider than the window degrades to a full dead zone, never a partial inversion.
        assertTrue(inStartGestureDeadZone(x = 540f, widthPx = 1080, leftInsetPx = 0, rightInsetPx = 2000))
        assertTrue(inStartGestureDeadZone(x = 540f, widthPx = 1080, leftInsetPx = 2000, rightInsetPx = 0))
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}

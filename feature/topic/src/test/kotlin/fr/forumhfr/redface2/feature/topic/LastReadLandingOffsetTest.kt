package fr.forumhfr.redface2.feature.topic

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #1137 — pure JVM coverage of [lastReadLandingOffset], the alignment decision of a flag-tap
 * landing (last-read post + « Dernier message lu » marker). The `LazyListState` snap that applies
 * the offset and the per-frame re-decision inside `reanchorWhileMediaSettles` are not JVM-testable ;
 * the contract they rely on is pinned here : the first unread post gets at least half the screen, and
 * unmeasured or absurd geometry never moves the list.
 */
class LastReadLandingOffsetTest {

    private val viewport = 1800
    private val marker = 72

    @Test
    fun `a post that fits in the upper half lands on its top`() {
        assertEquals(0, offset(itemHeight = 400))
        assertEquals(0, offset(itemHeight = viewport / 2 + marker))
    }

    @Test
    fun `a taller post brings the marker to mid-screen`() {
        // Nearly a full screen: the first unread post used to start at the very bottom.
        val itemHeight = 1700
        assertEquals(viewport / 2, itemHeight - marker - offset(itemHeight))
    }

    @Test
    fun `a post of several screens leaves its end above the marker`() {
        val itemHeight = 3 * viewport
        assertEquals(viewport / 2, itemHeight - marker - offset(itemHeight))
    }

    @Test
    fun `growing past the half never jumps`() {
        assertEquals(1, offset(itemHeight = viewport / 2 + marker + 1))
    }

    @Test
    fun `the offset follows the item as it grows between two frames`() {
        // Cold cache : the post inflates by one decoded image ; the re-anchor loop re-decides and
        // the goal moves by the same amount — a frozen first-frame offset would let the marker drift.
        assertEquals(480, offset(itemHeight = 2000 + 480) - offset(itemHeight = 2000))
    }

    @Test
    fun `an unmeasured or absurd marker height counts as zero`() {
        assertEquals(1100, lastReadLandingOffset(itemHeight = 2000, viewportHeight = viewport, markerHeight = 0))
        assertEquals(1100, lastReadLandingOffset(itemHeight = 2000, viewportHeight = viewport, markerHeight = -5))
    }

    @Test
    fun `a marker at least as tall as its item never yields a negative offset`() {
        assertEquals(0, lastReadLandingOffset(itemHeight = 2000, viewportHeight = viewport, markerHeight = 2000))
        assertEquals(0, lastReadLandingOffset(itemHeight = 2000, viewportHeight = viewport, markerHeight = 5000))
    }

    @Test
    fun `an unmeasured item never moves the list`() {
        assertEquals(0, lastReadLandingOffset(itemHeight = 0, viewportHeight = viewport, markerHeight = marker))
        assertEquals(0, lastReadLandingOffset(itemHeight = -1, viewportHeight = viewport, markerHeight = marker))
    }

    @Test
    fun `an unmeasured viewport never moves the list`() {
        assertEquals(0, lastReadLandingOffset(itemHeight = 2000, viewportHeight = 0, markerHeight = marker))
        assertEquals(0, lastReadLandingOffset(itemHeight = 2000, viewportHeight = -1, markerHeight = marker))
    }

    private fun offset(itemHeight: Int) =
        lastReadLandingOffset(itemHeight = itemHeight, viewportHeight = viewport, markerHeight = marker)
}

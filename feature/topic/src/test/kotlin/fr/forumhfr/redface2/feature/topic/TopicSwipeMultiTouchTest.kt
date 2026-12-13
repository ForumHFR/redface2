package fr.forumhfr.redface2.feature.topic

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.pager.SwipePanes
import fr.forumhfr.redface2.core.ui.post.PostRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #936 — multi-touch hardening of [topicPageSwipe], the first TESTED slice of the #182 magnifier:
 * a second pointer landing during an UNCOMMITTED drag must cancel the swipe into the existing
 * spring-back (no navigation, no residual translation) — even past the commit distance (armed is
 * not committed), reading the raw pointer topology BEFORE consumption so the outcome never depends
 * on another detector's pass order. These tests run WITHOUT the magnifier in the tree on purpose:
 * with it, its Initial-pass consumption alone would cancel the drag and the test would stay green
 * without proving anything about the swipe's own defense.
 *
 * Geometry: box 360dp wide at xxhdpi. Commit distance = max(width×0.20, 72dp) = 72dp+; total
 * drags of 600px (~200dp) are safely past both slop and the commit distance.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopicSwipeMultiTouchTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var motion: TopicSwipeTransition
    private lateinit var view: View
    private var taps = 0

    private fun setSwipeContent(onOpenPage: (Int) -> Unit) {
        compose.setContent {
            view = LocalView.current
            motion = rememberTopicSwipeTransition(animated = true)
            Box(
                Modifier
                    .size(360.dp, 600.dp)
                    .testTag("page")
                    .topicPageSwipe(motion, 5, 10, { true }, onOpenPage)
                    .clickable { taps++ },
            )
        }
    }

    @Test
    fun `a 30 degree arc beats a vertical list on the slop crossing`() = replayArc(0.577f, horizontal = true)

    @Test
    fun `a 45 degree arc beats a vertical list on the slop crossing`() = replayArc(1f, horizontal = true)

    @Test
    fun `a slightly steeper thumb arc still captures`() = replayArc(1.15f, horizontal = true)

    @Test
    fun `70 degrees stays vertical even with enough horizontal travel to change pages`() =
        replayArc(2.75f, horizontal = false)

    private fun setScrollablePage(pages: MutableList<Int>): LazyListState {
        val list = LazyListState()
        compose.setContent {
            motion = rememberTopicSwipeTransition(animated = true)
            Box(Modifier.size(360.dp, 600.dp).testTag("page").topicPageSwipe(motion, 5, 10, { true }, pages::add)) {
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    items(30) { Box(Modifier.height(100.dp)) }
                }
            }
        }
        return list
    }

    private fun replayArc(slope: Float, horizontal: Boolean) {
        val pages = mutableListOf<Int>()
        val list = setScrollablePage(pages)
        compose.onNodeWithTag("page").performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(-20.dp.toPx(), -20.dp.toPx() * slope), delayMillis = 30) }
            up()
        }
        compose.waitForIdle()
        assertEquals(if (horizontal) listOf(6) else emptyList(), pages)
        assertEquals(horizontal, !list.canScrollBackward)
    }

    @Test
    fun `a diagonal hook followed by fast vertical scrolling returns the drag to the list`() {
        val pages = mutableListOf<Int>()
        val list = setScrollablePage(pages)
        val page = compose.onNodeWithTag("page")
        page.performTouchInput {
            down(center)
            moveBy(Offset(-9.dp.toPx(), -10.dp.toPx()), delayMillis = 16)
        }
        compose.runOnIdle { assertTrue(motion.offset < 0f) }
        page.performTouchInput {
            // Over 24 dp and 400 dp/s on X alone, but most of the travel is vertical.
            repeat(4) { moveBy(Offset(-8.dp.toPx(), -48.dp.toPx()), delayMillis = 16) }
            up()
        }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(0f, motion.offset, 0f)
        assertTrue(list.canScrollBackward)
    }

    @Test
    fun `a short fling must still satisfy the capture angle at release`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(pages::add)
        val page = compose.onNodeWithTag("page")
        page.performTouchInput {
            down(center)
            moveBy(Offset(-10.dp.toPx(), -10.dp.toPx()), delayMillis = 20)
            // 30 dp at 500 dp/s on X. Just outside the angle but still within the drag tolerance.
            repeat(2) { moveBy(Offset(-10.dp.toPx(), -15.dp.toPx()), delayMillis = 20) }
        }
        compose.runOnIdle { assertTrue(motion.offset < 0f) }
        page.performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(0f, motion.offset, 0f)
    }

    @Test
    fun `a vertical turn first seen on UP defeats even the distance threshold`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(pages::add)
        compose.runOnIdle { releaseAfterSmallMove(100f, firstMoveDp = 12f, upHeightDp = 200f) }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(0f, motion.offset, 0f)
    }

    @Test
    fun `30 dp at 500 dp per second changes page`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(pages::add)
        compose.onNodeWithTag("page").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(-10.dp.toPx(), 0f), delayMillis = 20) }
            up()
        }
        assertEquals(listOf(6), pages)
    }

    @Test
    fun `a very fast 18 dp move does not change page`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(pages::add)
        compose.onNodeWithTag("page").performTouchInput {
            down(center)
            moveBy(Offset(-18.dp.toPx(), 0f), delayMillis = 12)
            up()
        }
        assertTrue(pages.isEmpty())
    }

    @Test
    fun `horizontal scrolling of wide fixed code stays with the child`() {
        val pages = mutableListOf<Int>()
        compose.setContent {
            motion = rememberTopicSwipeTransition(animated = true)
            RedfaceTheme {
                SwipePanes(
                    modifier = Modifier.size(360.dp, 600.dp).topicPageSwipe(motion, 5, 10, { true }, pages::add),
                    offsetPx = { 0f },
                    locked = false,
                    covered = false,
                    horizontalChild = motion.horizontalChild,
                    preview = { null },
                ) {
                    val code = PostContent(listOf(PostBlock.Fixed("0123456789".repeat(30))))
                    PostRenderer(code, Modifier.testTag("code"))
                }
            }
        }
        compose.onNodeWithTag("code").performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(-20.dp.toPx(), -12.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
        val axis = SemanticsProperties.HorizontalScrollAxisRange
        val code = compose.onNode(SemanticsMatcher.keyIsDefined(axis), useUnmergedTree = true)
        assertTrue(code.fetchSemanticsNode().config[axis].value() > 0f)
        assertTrue(pages.isEmpty())
        assertEquals(0f, motion.offset, 0f)
    }

    @Test
    fun `a short jump on UP remains a tap`() {
        val pages = mutableListOf<Int>()
        setSwipeContent { pages += it }
        compose.runOnIdle { releaseAfterSmallMove(distanceDp = 12f) }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(1, taps)
        assertEquals(0f, motion.offset, 0f)
    }

    @Test
    fun `UP alone crosses distance and selects exactly once before the spring`() {
        val pages = mutableListOf<Int>()
        setSwipeContent { pages += it }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            releaseAfterSmallMove(distanceDp = 120f)
            assertEquals(listOf(6), pages)
            assertEquals(0, taps)
            releaseAfterSmallMove(distanceDp = 120f)
            assertEquals(listOf(6), pages)
        }
    }

    @Test
    fun `only the UP history distinguishes a short fling from a hold`() {
        val pages = mutableListOf<Int>()
        setSwipeContent { pages += it }
        compose.runOnIdle { releaseAfterSmallMove(distanceDp = 40f) }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        compose.runOnIdle { releaseAfterSmallMove(distanceDp = 40f, historyDp = 10f) }
        compose.waitForIdle()
        assertEquals(listOf(6), pages)
    }

    private fun assertAtRest() {
        assertNull(motion.flight)
        assertNull(motion.caught)
        assertNull(motion.frozen)
        assertEquals(0f, motion.offset, 0f)
    }

    @Test
    fun `cancel after capture never selects a page`() {
        val pages = mutableListOf<Int>()
        setSwipeContent { pages += it }
        compose.onNodeWithTag("page").performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
            cancel()
        }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertAtRest()
    }

    @Test
    fun `a second pointer during an uncommitted drag cancels without navigating`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            // Past slop AND past the commit distance: the swipe is ARMED — still cancellable.
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
        }
        // Post-slop PROOF (gate Sol): the drag must be visibly engaged BEFORE the second finger,
        // otherwise this test could pass without any swipe ever existing.
        compose.runOnIdle {
            assertTrue(
                "the drag must be engaged before the cancellation is tested",
                motion.offset < -100f,
            )
        }
        compose.onNodeWithTag("page").performTouchInput {
            down(1, center + Offset(0f, 150f))
            up(0)
            up(1)
        }
        compose.waitForIdle()

        assertNull("a cancelled swipe must never navigate", opened)
        assertAtRest()
    }

    @Test
    fun `the primary up racing the secondary down still cancels`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
            // Adjacent events with no move in between — the closest the test API gets to the
            // same-frame race. Structural guarantee: the topology branch runs FIRST, so even a
            // single event carrying both changes resolves to MULTI_TOUCH (armed ≠ committed).
            down(1, center + Offset(0f, 150f))
            up(0)
            up(1)
        }
        compose.waitForIdle()

        assertNull("no transfer: the armed swipe must cancel, not commit", opened)
        assertAtRest()
    }

    @Test
    fun `vertical movement past slop does not feed the swipe`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            repeat(3) { moveBy(0, Offset(-30f, 0f)) } // past slop, under the commit distance
        }
        val engaged = motion.offset
        compose.onNodeWithTag("page").performTouchInput {
            // Still inside the capture angle, pure vertical travel cannot increase the offset.
            moveBy(0, Offset(0f, 80f))
        }
        compose.runOnIdle {
            assertEquals(
                "vertical deltas must not move the swipe offset",
                engaged,
                motion.offset,
                0.5f,
            )
        }
        compose.onNodeWithTag("page").performTouchInput {
            repeat(4) { moveBy(0, Offset(0f, 80f)) }
        }
        compose.waitForIdle()
        assertEquals("a clear vertical turn releases the pane before UP", 0f, motion.offset, 0f)
        compose.onNodeWithTag("page").performTouchInput { up(0) }
        compose.waitForIdle()
        assertNull("under the commit distance, release must not navigate", opened)
    }

    @Test
    fun `a committed swipe still navigates when a pointer lands during the slide-out`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
            up(0) // commit and selection precede the spring
        }
        compose.onNodeWithTag("page").performTouchInput {
            // Lands inside the slide-out window: the committed latch must ignore it.
            down(1, center)
            up(1)
        }
        compose.waitForIdle()

        assertEquals("the committed navigation must fire exactly once", 6, opened)
    }

    @Test
    fun `a single-finger commit still navigates`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()

        assertEquals("regression: the plain swipe must keep navigating", 6, opened)
    }

    @Test
    fun `a second pointer before slop leaves everything at rest`() {
        var opened: Int? = null
        setSwipeContent { opened = it }

        compose.onNodeWithTag("page").performTouchInput {
            down(0, center)
            moveBy(0, Offset(-4f, 0f)) // under slop: no swipe exists yet (#936 scope boundary)
            down(1, center + Offset(0f, 150f))
            up(0)
            up(1)
        }
        compose.waitForIdle()

        assertNull(opened)
        assertEquals(0f, motion.offset, 0.5f)
    }

    // TouchInjectionScope.up reuses the last MOVE position. Supply a real batched Android UP.
    private fun releaseAfterSmallMove(
        distanceDp: Float,
        historyDp: Float? = null,
        firstMoveDp: Float = 2f,
        upHeightDp: Float = 0f,
    ) {
        val down = SystemClock.uptimeMillis()
        val x = view.width / 2f
        val y = view.height / 2f
        val density = view.resources.displayMetrics.density
        fun send(time: Long, action: Int, distance: Float, batchUp: Boolean = false) {
            val eventY = if (action == MotionEvent.ACTION_UP) y - upHeightDp * density else y
            val event = MotionEvent.obtain(down, down + time, action, x - distance * density, eventY, 0)
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                if (batchUp) {
                    event.addBatch(down + 150L, x - distanceDp * density, y, 1f, 1f, 0)
                    event.action = MotionEvent.ACTION_UP
                    assertEquals(1, event.historySize)
                }
                view.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
        send(0L, MotionEvent.ACTION_DOWN, 0f)
        send(20L, MotionEvent.ACTION_MOVE, firstMoveDp)
        if (historyDp == null) {
            send(150L, MotionEvent.ACTION_UP, distanceDp)
        } else {
            send(130L, MotionEvent.ACTION_MOVE, historyDp, batchUp = true)
        }
    }
}

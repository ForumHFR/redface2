package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoveredListScrollTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a horizontal capture discards vertical distance queued before alignment`() {
        val list = LazyListState()
        lateinit var scope: CoroutineScope
        lateinit var motion: TestTransition
        compose.setContent {
            scope = rememberCoroutineScope()
            motion = remember { TestTransition(scope) }
            LazyColumn(Modifier.swipeLanding(motion, list), state = list) {
                items(20) { Box(Modifier.height(200.dp)) }
            }
        }
        compose.runOnIdle {
            motion.arrive()
            requireNotNull(motion.coveredScroll()).drag(60f)
            motion.capture()
            motion.cancelDrag()
        }
        compose.runOnIdle {
            val bridge = requireNotNull(motion.coveredScroll())
            bridge.drag(20f)
            bridge.end(0f)
            scope.launch { motion.reveal(Unit, fade = false) }
        }
        compose.runOnIdle { assertEquals(20, list.firstVisibleItemScrollOffset) }
    }

    @Test
    fun `cancelling reveal detaches the scrolling job even if the same flight is still current`() {
        val list = LazyListState()
        lateinit var scope: CoroutineScope
        lateinit var motion: TestTransition
        compose.setContent {
            scope = rememberCoroutineScope()
            motion = remember { TestTransition(scope) }
            LazyColumn(Modifier.swipeLanding(motion, list), state = list) {
                items(20) { Box(Modifier.height(200.dp)) }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val reveal = compose.runOnIdle {
            motion.arrive()
            requireNotNull(motion.coveredScroll()).drag(60f)
            scope.launch { motion.reveal(Unit, fade = true) }
        }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle {
            assertTrue(list.isScrollInProgress)
            reveal.cancel()
        }
        compose.mainClock.advanceTimeBy(48)
        assertTrue(motion.locked)
        assertFalse(list.isScrollInProgress)
    }

    private class TestTransition(scope: CoroutineScope) : SwipePaneTransition<Unit, Unit, Unit>(true, 1f, scope) {
        fun arrive() {
            presented = Unit
            travel(Unit, Unit, 0f, 0f) {}
        }
    }
}

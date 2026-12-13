package fr.forumhfr.redface2.feature.messages

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.zoom.PinchZoomState
import fr.forumhfr.redface2.core.ui.zoom.rememberPinchZoomState
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercise the MP detector without a magnifier that could mask a multi-touch regression. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThreadPageSwipeTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var motion: ThreadSwipeTransition
    private lateinit var view: View
    private var taps = 0

    @Test
    fun `a 30 dp flick at 500 dp per second selects the next neighbour`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(onSelectPage = pages::add)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(-10.dp.toPx(), 0f), delayMillis = 20) }
            up()
        }
        assertEquals(listOf(3), pages)
    }

    @Test
    fun `a diagonal hook followed by a vertical fling does not select a page`() {
        val pages = mutableListOf<Int>()
        val list = LazyListState()
        setSwipeContent(onSelectPage = pages::add, list = list)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-9.dp.toPx(), -10.dp.toPx()), delayMillis = 16)
            repeat(4) { moveBy(Offset(-8.dp.toPx(), -48.dp.toPx()), delayMillis = 16) }
            up()
        }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(0f, motion.offset, 0f)
        assertNull(motion.flight)
        assertTrue(list.canScrollBackward)
        assertEquals(0, taps)
    }

    @Test
    fun `UP alone may select but a short jump preserves the child tap`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(onSelectPage = pages::add)
        compose.runOnIdle { releaseAfterSmallMove(12f) }
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        assertEquals(1, taps)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            releaseAfterSmallMove(120f)
            assertEquals(listOf(3), pages)
            assertEquals(1, taps)
            releaseAfterSmallMove(120f)
            assertEquals(listOf(3), pages)
        }
    }

    @Test
    fun `a short fling requires the final batch on UP`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(onSelectPage = pages::add)
        compose.runOnIdle { releaseAfterSmallMove(40f) }
        assertTrue(pages.isEmpty())
        compose.runOnIdle { releaseAfterSmallMove(40f, historyDp = 10f) }
        assertEquals(listOf(3), pages)
    }

    @Test
    fun `cancelling the second drag releases both private panes after handoff`() {
        val page = mutableStateOf(loadedState(false))
        val alignment = PrivateMessageListAlignment().apply { onLandingApplied(PAGE) }
        val session = PrivateMessageReaderSession(LazyListState(), alignment, { false }, {})
        val selected = mutableListOf<Int>()
        val select = { target: Int ->
            selected += target
            val content = page.value.mode as PrivateMessageThreadUiState.Mode.Content
            val updated = content.copy(thread = content.thread.copy(page = target))
            page.value = page.value.copy(page = target, mode = updated)
            alignment.onLandingApplied(target)
        }
        compose.setContent {
            motion = rememberThreadSwipeTransition(Unit, animated = true)
            val state = page.value
            val zoom = rememberPinchZoomState(state.page, rememberCoroutineScope())
            Box(Modifier.size(360.dp, 600.dp).testTag(PAGE_TAG)) {
                ThreadSwipeHost(motion, state, swipeCallbacks(select), session, zoom, select, emptyList()) {
                    LazyColumn(state = session.listState) { item { Box(Modifier.height(100.dp)) } }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        swipeLeft()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
        }
        assertTrue(motion.caught != null)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(3), selected)
        assertAtRest()
    }

    @Test
    fun `cancel and refresh both return the captured pane to rest`() {
        val refreshing = mutableStateOf(false)
        val pages = mutableListOf<Int>()
        setSwipeContent(isRefreshing = refreshing, onSelectPage = pages::add)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
            cancel()
        }
        compose.waitForIdle()
        assertAtRest()
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
        }
        compose.runOnIdle {
            assertTrue(motion.offset < -200f)
            refreshing.value = true
        }
        compose.waitForIdle()
        assertAtRest()
        compose.onNodeWithTag(PAGE_TAG).performTouchInput { up() }
        assertTrue(pages.isEmpty())
    }

    @Test
    fun `reduced motion gives a static hint and an immediate selection`() {
        val pages = mutableListOf<Int>()
        setSwipeContent(onSelectPage = pages::add, animated = false)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
        }
        assertEquals(ThreadSwipeHint(3, true), motion.hint)
        assertEquals(0f, motion.offset, 0f)
        compose.onNodeWithTag(PAGE_TAG).performTouchInput { up() }
        assertEquals(listOf(3), pages)
        assertTrue(motion.flight?.arrived == true)
        assertEquals(0f, motion.offset, 0f)
        assertNull(motion.hint)
    }

    @Test
    fun `outward swipes are inert on the first and last pages`() {
        val currentPage = mutableStateOf(1)
        val selectedPages = mutableListOf<Int>()
        setSwipeContent(
            currentPage = currentPage,
            isRefreshing = mutableStateOf(false),
            onSelectPage = selectedPages::add,
        )

        swipeRight()
        assertEquals(emptyList<Int>(), selectedPages)

        compose.runOnIdle { currentPage.value = 5 }
        compose.waitForIdle()
        swipeLeft()

        assertEquals(emptyList<Int>(), selectedPages)
    }

    @Test
    fun `the loading gate is read again after refresh settles`() {
        val isRefreshing = mutableStateOf(true)
        val selectedPages = mutableListOf<Int>()
        setSwipeContent(
            currentPage = mutableStateOf(2),
            isRefreshing = isRefreshing,
            onSelectPage = selectedPages::add,
        )

        swipeLeft()
        assertEquals("swipe must be inert while loading", emptyList<Int>(), selectedPages)

        compose.runOnIdle { isRefreshing.value = false }
        compose.waitForIdle()
        swipeLeft()

        assertEquals("the same composition must re-arm", listOf(3), selectedPages)
    }

    @Test
    fun `a second pointer cancels an armed MP swipe without selecting`() {
        var selected: Int? = null
        setSwipeContent(
            currentPage = mutableStateOf(2),
            isRefreshing = mutableStateOf(false),
            onSelectPage = { selected = it },
        )

        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
        }
        compose.runOnIdle {
            assertTrue(
                "the primary drag must be armed before cancellation",
                motion.offset < -300f,
            )
        }
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(1, center + Offset(0f, 150f))
            up(0)
            up(1)
        }
        compose.waitForIdle()

        assertNull(selected)
        assertAtRest()
    }

    @Test
    fun `a competing producer starting during drag cancels before commit`() {
        val gestureBlocked = mutableStateOf(false)
        var selected: Int? = null
        setSwipeContent(
            currentPage = mutableStateOf(2),
            isRefreshing = mutableStateOf(false),
            gestureBlocked = gestureBlocked,
            onSelectPage = { selected = it },
        )

        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
        }
        compose.runOnIdle {
            assertTrue(
                "the swipe must be armed before the producer starts",
                motion.offset < -300f,
            )
            gestureBlocked.value = true
        }
        compose.onNodeWithTag(PAGE_TAG).performTouchInput { up(0) }
        compose.waitForIdle()

        assertNull(selected)
        assertAtRest()
    }

    @Test
    fun `a down in the system gesture band never starts the MP swipe`() {
        val selectedPages = mutableListOf<Int>()
        setSwipeContent(
            currentPage = mutableStateOf(2),
            isRefreshing = mutableStateOf(false),
            leftGestureInsetPx = 120,
            onSelectPage = selectedPages::add,
        )

        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(0, Offset(60f, center.y))
            repeat(10) { moveBy(0, Offset(-60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()
        assertEquals(emptyList<Int>(), selectedPages)

        swipeLeft()
        assertEquals("a later down outside the band must remain available", listOf(3), selectedPages)
    }

    @Test
    fun `an aligned idle list has no competing producer`() {
        assertFalse(hasCompetingProducer())
    }

    @Test
    fun `zoomed content alone is a competing producer`() {
        assertTrue(
            hasCompetingProducer(
                ProducerScenario(zoom = ZoomProducer(zoomed = true)),
            ),
        )
    }

    @Test
    fun `a zoom list mutation alone is a competing producer`() {
        assertTrue(
            hasCompetingProducer(
                ProducerScenario(zoom = ZoomProducer(mutatingListPosition = true)),
            ),
        )
    }

    @Test
    fun `a scrollbar drag alone is a competing producer`() {
        assertTrue(hasCompetingProducer(ProducerScenario(scrollbarDragging = true)))
    }

    @Test
    fun `a native scroll alone is a competing producer`() {
        assertTrue(hasCompetingProducer(ProducerScenario(nativeScrollInProgress = true)))
    }

    @Test
    fun `a pending page landing alone is a competing producer`() {
        assertTrue(hasCompetingProducer(ProducerScenario(pageLandingPending = true)))
    }

    @Test
    fun `the alignment window alone is a competing producer`() {
        assertTrue(hasCompetingProducer(ProducerScenario(alignmentWindowOpen = true)))
    }

    @Test
    fun `thread content passes its pending landing gate through the production modifier`() {
        val pendingLanding = mutableStateOf<PrivateMessagePageLanding?>(
            PrivateMessagePageLanding.Top(
                generation = 1,
                account = "xaat",
                page = PAGE,
            ),
        )
        val selectedPages = mutableListOf<Int>()
        compose.setContent {
            val state = loadedState(pageLandingPending = false).copy(
                pageLanding = pendingLanding.value,
                connectedPseudo = "xaat",
            )
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PrivateMessageThreadContent(
                    state = state,
                    isMultiRecipientHint = false,
                    callbacks = swipeCallbacks(selectedPages::add),
                )
            }
        }

        swipeThreadReaderLeft()
        assertEquals("the real pending landing gate must block the gesture", emptyList<Int>(), selectedPages)

        compose.runOnIdle { pendingLanding.value = null }
        compose.waitForIdle()
        swipeThreadReaderLeft()
        assertEquals("the same production wiring must re-arm after landing", listOf(3), selectedPages)
    }

    @Suppress("LongParameterList") // Independent input gates and the system inset for the detector.
    private fun setSwipeContent(
        onSelectPage: (Int) -> Unit,
        currentPage: State<Int> = mutableStateOf(PAGE),
        isRefreshing: State<Boolean> = mutableStateOf(false),
        gestureBlocked: State<Boolean> = mutableStateOf(false),
        leftGestureInsetPx: Int = 0,
        animated: Boolean = true,
        list: LazyListState? = null,
    ) {
        compose.setContent {
            view = LocalView.current
            motion = rememberThreadSwipeTransition(Unit, animated)
            val state = loadedState(false).copy(page = currentPage.value, isRefreshing = isRefreshing.value)
            Box(
                Modifier.size(360.dp, 600.dp).testTag(PAGE_TAG)
                    .threadPageSwipe(
                        motion, state, { !gestureBlocked.value }, onSelectPage,
                        insets = WindowInsets(left = leftGestureInsetPx),
                    )
                    .clickable { taps++ },
            ) {
                if (list != null) {
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        items(30) { Box(Modifier.height(100.dp)) }
                    }
                }
            }
        }
    }

    private fun hasCompetingProducer(
        scenario: ProducerScenario = ProducerScenario(),
    ): Boolean {
        val alignment = PrivateMessageListAlignment().apply {
            if (!scenario.alignmentWindowOpen) onLandingApplied(PAGE)
        }
        val listState = mockk<LazyListState> {
            every { isScrollInProgress } returns scenario.nativeScrollInProgress
        }
        val zoomState = mockk<PinchZoomState> {
            every { zoomed } returns scenario.zoom.zoomed
            every { isListPositionMutationInProgress } returns scenario.zoom.mutatingListPosition
        }
        return hasCompetingThreadListProducer(
            state = loadedState(pageLandingPending = scenario.pageLandingPending),
            session = PrivateMessageReaderSession(
                listState = listState,
                alignment = alignment,
                isScrollbarDragging = { scenario.scrollbarDragging },
                onScrollbarDragStateChanged = {},
            ),
            zoomState = zoomState,
        )
    }

    private fun loadedState(pageLandingPending: Boolean): PrivateMessageThreadUiState {
        val initial = PrivateMessageThreadUiState.initial(
            PrivateMessageThreadRequest(threadId = THREAD_ID, page = PAGE),
        )
        return initial.copy(
            mode = PrivateMessageThreadUiState.Mode.Content(
                thread = PrivateMessageThread(
                    threadId = THREAD_ID,
                    subject = "Sujet",
                    correspondent = "Correspondant",
                    messages = emptyList(),
                    page = PAGE,
                    totalPages = 5,
                ),
                source = PrivateMessageThreadPage.Source.NETWORK,
            ),
            totalPages = 5,
            pageLanding = if (pageLandingPending) {
                PrivateMessagePageLanding.Top(
                    generation = 1,
                    account = "xaat",
                    page = PAGE,
                )
            } else {
                null
            },
        )
    }

    private fun swipeCallbacks(onSelectPage: (Int) -> Unit) = PrivateMessageThreadCallbacks(
        onBack = {},
        onReply = {},
        onRetry = {},
        onRefresh = {},
        onSelectPage = { page, _ -> onSelectPage(page) },
        onOpenRoster = {},
        onDismissRoster = {},
        onRetryRoster = {},
        onManageRecipients = {},
    )

    // TouchInjectionScope.up reuses the last MOVE position. Supply a real batched Android UP.
    private fun releaseAfterSmallMove(distanceDp: Float, historyDp: Float? = null) {
        val down = SystemClock.uptimeMillis()
        val x = view.width / 2f
        val y = view.height / 2f
        val density = view.resources.displayMetrics.density
        fun send(time: Long, action: Int, distance: Float, batchUp: Boolean = false) {
            val event = MotionEvent.obtain(down, down + time, action, x - distance * density, y, 0)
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
        send(20L, MotionEvent.ACTION_MOVE, 2f)
        if (historyDp == null) {
            send(150L, MotionEvent.ACTION_UP, distanceDp)
        } else {
            send(130L, MotionEvent.ACTION_MOVE, historyDp, batchUp = true)
        }
    }

    private fun assertAtRest() {
        assertNull(motion.flight)
        assertNull(motion.caught)
        assertNull(motion.frozen)
        assertEquals(0f, motion.offset, 0f)
    }

    private fun swipeLeft() {
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(0, center)
            repeat(8) { moveBy(0, Offset(-60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()
    }

    private fun swipeRight() {
        compose.onNodeWithTag(PAGE_TAG).performTouchInput {
            down(0, center)
            repeat(8) { moveBy(0, Offset(60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()
    }

    private fun swipeThreadReaderLeft() {
        compose.onNodeWithTag(PRIVATE_MESSAGE_THREAD_READER_TAG).performTouchInput {
            down(0, center)
            repeat(8) { moveBy(0, Offset(-60f, 0f)) }
            up(0)
        }
        compose.waitForIdle()
    }

    private companion object {
        const val PAGE_TAG = "private_thread_page_swipe"
        const val THREAD_ID = 42
        const val PAGE = 2
    }

    private data class ProducerScenario(
        val zoom: ZoomProducer = ZoomProducer(),
        val scrollbarDragging: Boolean = false,
        val nativeScrollInProgress: Boolean = false,
        val pageLandingPending: Boolean = false,
        val alignmentWindowOpen: Boolean = false,
    )

    private data class ZoomProducer(
        val zoomed: Boolean = false,
        val mutatingListPosition: Boolean = false,
    )
}

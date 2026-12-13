package fr.forumhfr.redface2.feature.flags

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlagsRouteSuperTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `composition budget for one warm swipe`() = checkCompositions(Catch.NONE)

    @Test
    fun `composition budget when catching and advancing`() = checkCompositions(Catch.ADVANCE)

    @Test
    fun `composition budget when cancelling a catch`() = checkCompositions(Catch.CANCEL)

    @Test
    fun `composition budget for a third gesture over two previews`() = checkCompositions(Catch.THIRD)

    @Test
    fun `composition budget for a reverse catch and cancellation`() = checkCompositions(Catch.REVERSE)

    @Test
    fun `composition budget for a short catch and reverse fling`() = checkCompositions(Catch.FLING)

    @Test
    fun `composition budget for a reverse catch and commit back to the reader`() = checkCompositions(Catch.BACK)

    @Test
    fun `composition budget when catching a reverse fling`() = checkCompositions(Catch.RECATCH)

    @Test
    fun `composition budget when catching a direct landing before reveal`() = checkCompositions(Catch.DIRECT)

    @Test
    fun `composition budget when cancelling a catch during the landing fade`() = checkCompositions(Catch.FADE)

    @Test
    fun `composition budget at full width before selection is collected`() = checkCompositions(Catch.FULL)

    @Test
    fun `composition budget at zero scale before selection is collected`() = checkCompositions(Catch.REDUCED)

    private enum class Catch {
        NONE, ADVANCE, CANCEL, THIRD, REVERSE, BACK, FLING, RECATCH, DIRECT, FADE, FULL, REDUCED,
    }

    // Count executions of the real composable bodies, including remounts at a different call site.
    @OptIn(InternalComposeTracingApi::class)
    private fun checkCompositions(scenario: Catch) {
        val reduced = scenario == Catch.REDUCED
        val late = reduced || scenario == Catch.FULL
        val compose = composeTestRule
        val host = mountSwipe(animated = !reduced) { _, tab ->
            flowOf(if (scenario == Catch.FADE) FlagTabPreview(tab) else resolveFlagPreview(tab, loaded("Preview")))
        }
        val original = host.current.value
        val motion = host.motion
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        var previews = 0
        var lists = 0
        val phases = mutableListOf<Pair<Int, Int>>()
        fun sample() {
            compose.waitForIdle()
            phases += previews to lists
        }
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventEnd() = Unit
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (info.contains(".FlagPreviewPane (")) previews++
                if (info.contains(".FlagListBody (")) lists++
            }
        })
        try {
            compose.runOnIdle {
                motion.captureTab(FlagTab.Super)
                motion.follow(-400f, motion.width.toFloat())
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(32)
            compose.runOnIdle { motion.commit(FlagTab.Cyan, true, 0f, host::select) }
            captureDuringSelection(scenario, motion, ::sample)
            if (scenario in listOf(Catch.ADVANCE, Catch.CANCEL, Catch.THIRD)) {
                compose.runOnIdle { motion.follow(-700f, motion.width.toFloat()) }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(80)
                sample()
                compose.runOnIdle {
                    if (scenario == Catch.CANCEL) motion.cancelDrag()
                    else motion.commit(FlagTab.Red, true, 0f, host::select)
                }
            }
            if (late) {
                // UP wins the race against the collector by exactly one composition.
                var pending: FlagTab? = null
                compose.runOnIdle { motion.commit(FlagTab.Red, true, 0f) { pending = it } }
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
                sample()
                compose.runOnIdle { host.select(requireNotNull(pending)) }
            } else if (scenario in listOf(Catch.BACK, Catch.FLING, Catch.RECATCH, Catch.DIRECT)) {
                host.next = requireNotNull(original.flagsState)
                checkReturn(scenario, host, ::sample)
            } else if (scenario in listOf(Catch.REVERSE, Catch.FADE)) {
                compose.runOnIdle { motion.cancelDrag() }
            }
            if (scenario == Catch.THIRD) {
                compose.mainClock.advanceTimeBy(64)
                compose.runOnIdle {
                    motion.captureTab(FlagTab.Red)
                    motion.follow(-1f, motion.width.toFloat())
                    assertTrue(motion.offset > 0f)
                }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(80)
                sample()
                compose.runOnIdle { motion.cancelDrag() }
            }
            compose.mainClock.advanceTimeBy(1200)
            sample()
        } finally {
            Composer.setTracer(null)
        }
        assertEquals(scenario.target(), host.current.value.selectedTab)
        assertFalse(motion.locked)
        assertEquals(scenario.expectedCompositions(), phases)
    }

    private fun checkReturn(
        scenario: Catch,
        host: SwipeHost,
        sample: () -> Unit,
    ) {
        val compose = composeTestRule
        val motion = host.motion
        val velocity = if (scenario == Catch.BACK) 0f else 1500f
        compose.runOnIdle { motion.commit(FlagTab.Super, false, velocity, host::select) }
        if (scenario == Catch.FLING) return
        if (scenario == Catch.DIRECT) {
            repeat(60) { if (motion.flight?.arrived == false) compose.mainClock.advanceTimeByFrame() }
            assertTrue(motion.flight?.arrived == true)
            sample()
        } else {
            compose.mainClock.advanceTimeBy(64)
            assertTrue(motion.offset > 0f && motion.offset < motion.width)
            sample()
            if (scenario == Catch.BACK) return
        }
        compose.runOnIdle {
            motion.captureTab(FlagTab.Super)
            // At rest isolate the centre. Any further drag would expose a new neighbour.
            if (scenario != Catch.DIRECT) {
                motion.follow(-1f, motion.width.toFloat())
                assertTrue(motion.offset < 0f)
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        sample()
        compose.runOnIdle { motion.cancelDrag() }
    }

    private fun captureDuringSelection(scenario: Catch, motion: FlagsSwipeTransition, sample: () -> Unit) {
        val compose = composeTestRule
        if (scenario == Catch.FADE) {
            repeat(60) { if (motion.alpha == 1f) compose.mainClock.advanceTimeByFrame() }
            assertTrue(motion.alpha in 0.01f..0.99f)
        } else if (scenario != Catch.REDUCED) {
            compose.mainClock.advanceTimeBy(64)
        }
        sample()
        if (scenario != Catch.NONE) {
            compose.runOnIdle {
                motion.captureTab(FlagTab.Cyan)
                val dx = when (scenario) {
                    Catch.REVERSE -> 100f
                    Catch.BACK -> motion.width * 0.25f
                    Catch.FLING, Catch.RECATCH, Catch.DIRECT -> -80f
                    Catch.FULL, Catch.REDUCED -> -2f * motion.width
                    else -> -1f
                }
                motion.follow(dx, motion.width.toFloat())
                if (scenario !in listOf(Catch.FULL, Catch.REDUCED, Catch.FADE)) {
                    assertTrue(motion.offset > 0f)
                }
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(80)
            sample()
        }
    }

    private fun Catch.target() = when (this) {
        Catch.BACK, Catch.FLING, Catch.RECATCH, Catch.DIRECT -> FlagTab.Super
        Catch.ADVANCE, Catch.THIRD, Catch.FULL, Catch.REDUCED -> FlagTab.Red
        else -> FlagTab.Cyan
    }

    private fun Catch.expectedCompositions(): List<Pair<Int, Int>> {
        val source = 0
        val landed = 1
        return when (this) {
            Catch.NONE -> listOf(1 to source, 1 to landed)
            Catch.ADVANCE, Catch.CANCEL -> listOf(1 to source, 1 to source, 2 to source, 2 to landed)
            Catch.THIRD -> listOf(1 to source, 1 to source, 2 to source, 2 to source, 2 to landed)
            Catch.REVERSE -> listOf(1 to source, 1 to source, 1 to landed)
            Catch.BACK -> List(4) { 1 to source }
            Catch.RECATCH, Catch.DIRECT -> List(5) { 1 to source }
            Catch.FLING -> listOf(1 to source, 1 to source, 1 to source)
            Catch.FADE -> listOf(1 to landed, 2 to landed, 2 to landed)
            Catch.FULL -> listOf(1 to source, 2 to source, 2 to source, 2 to landed)
            Catch.REDUCED -> listOf(0 to source, 1 to source, 1 to source, 1 to landed)
        }
    }

    @Test
    fun `a 30 dp flick at 500 dp per second selects the next neighbour`() {
        val host = mountSwipe()
        composeTestRule.onRoot().performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(-10.dp.toPx(), 0f), delayMillis = 20) }
            up()
        }
        assertEquals(listOf(FlagTab.Cyan), host.selected)
    }

    @Test
    fun `a diagonal hook followed by a vertical fling leaves the tab in place`() {
        val host = mountSwipe()
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(flagsState = rowsFrom(1)) }
        composeTestRule.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-9.dp.toPx(), -10.dp.toPx()), delayMillis = 16)
            repeat(4) { moveBy(Offset(-8.dp.toPx(), -48.dp.toPx()), delayMillis = 16) }
            up()
        }
        settle()
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())
        assertAtRest(host)
        assertTrue(host.lists.superFavorite.canScrollBackward)
    }

    @Test
    fun `Super body pull-to-refresh calls refresh action`() {
        var refreshCalls = 0
        mountSuperFlagList(
            content = FlagsContent.Flat(listOf(row(topicId = 1, cat = 23, title = "Android"))),
            onRefresh = { refreshCalls++ },
        )

        composeTestRule.onNodeWithTag(FLAGS_LIST_TEST_TAG).performTouchInput { swipeDown() }

        composeTestRule.waitUntil(timeoutMillis = 1_000) { refreshCalls == 1 }
        assertEquals(1, refreshCalls)
    }

    @Test
    fun `Super grouped state renders category headers`() {
        mountSuperFlagList(
            content = FlagsContent.Grouped(
                listOf(
                    section(23, "Technologies Mobiles", row(title = "Android")),
                    section(10, "Programmation", row(cat = 10, title = "Kotlin")),
                ),
            ),
            categoryBandStyle = CategoryBandStyle.SOFT,
        )

        composeTestRule.onNodeWithText("Technologies Mobiles").assertExists()
        composeTestRule.onNodeWithText("Programmation").assertExists()
    }

    @Test
    fun `Super hide-read keeps fully-read grouped sections visible`() {
        mountSuperFlagList(
            content = FlagsContent.Grouped(
                listOf(
                    section(10, "Programmation", row(cat = 10, title = "Kotlin", hasUnread = false)),
                ),
            ),
            hideReadActive = true,
            // SOFT keeps the label case (MINIMAL uppercases it), so the header text is matchable.
            categoryBandStyle = CategoryBandStyle.SOFT,
        )

        composeTestRule.onNodeWithText("Programmation").assertExists()
        composeTestRule.onNodeWithText("Kotlin").assertExists()
        composeTestRule.onNodeWithText("Aucune catégorie avec un message non lu").assertDoesNotExist()
    }

    @Test
    fun `Super empty grouped hide-read state renders the no-unread placeholder`() {
        mountSuperFlagList(
            content = FlagsContent.Grouped(emptyList()),
            hideReadActive = true,
        )

        composeTestRule.onNodeWithText("Aucune catégorie avec un message non lu").assertExists()
    }

    @Test
    fun `Super empty state renders the Super placeholder`() {
        mountSuperFlagList(content = FlagsContent.Flat(emptyList()))

        composeTestRule.onNodeWithText("Aucun super favori").assertExists()
        composeTestRule.onNodeWithText("Les sujets marqués « Super favori » apparaissent ici.").assertExists()
    }

    @Test
    fun `Switching account drops the outgoing Super pane on the first frame`() {
        val host = mountSwipe { account, tab ->
            flowOf(resolveFlagPreview(tab, loaded("$account private preview")))
        }
        val alice = host.current.value
        val bob = alice.copy(account = "bob", selectedTab = FlagTab.Cyan, flagsState = loaded("Bob title"))
        composeTestRule.runOnIdle { host.current.value = bob }
        settle()
        val bobAlone = pixels()
        composeTestRule.runOnIdle { host.current.value = alice }
        settle()
        composeTestRule.onNodeWithText("Alice private title").assertExists()
        val aliceAlone = pixels()
        composeTestRule.mainClock.autoAdvance = false
        // Expose Alice's cached Cyan preview alongside Super with an already captured drag.
        // Both panes are hidden from semantics during travel, so compare the first Bob frame.
        beginSwipe()
        composeTestRule.onRoot().performTouchInput { up(0) }
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        val travelling = pixels()
        assertFalse(aliceAlone.sameAs(travelling))
        assertFalse(bobAlone.sameAs(travelling))
        assertTrue(host.motion.offset < 0f)

        composeTestRule.runOnIdle { host.current.value = bob }
        composeTestRule.mainClock.advanceTimeByFrame()
        assertTrue("No outgoing pixels may survive the account switch", bobAlone.sameAs(pixels()))
        composeTestRule.onNodeWithText("Bob title").assertExists()
        composeTestRule.onNodeWithText("Alice private title").assertDoesNotExist()
        assertNull(host.motion.frozen)
        assertEquals(0f, host.motion.offset, 0f)
    }

    @Test
    fun `a real UP can cross slop and distance after the last MOVE stayed below slop`() {
        val host = mountSwipe()
        composeTestRule.runOnIdle { host.releaseAfterSmallMove(distanceDp = 120f) }
        settle()
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(listOf(HapticFeedbackType.Confirm), host.haptics)
    }

    @Test
    fun `a short fling needs both the history and final position of the same UP`() {
        val host = mountSwipe()
        // DOWN and MOVE have aged out. Only the UP batch moves 30 dp in 20 ms (1500 dp/s).
        // Dropping either sample leaves zero velocity and only 32 dp of post-slop travel.
        composeTestRule.runOnIdle { host.releaseAfterSmallMove(distanceDp = 40f, historyDp = 10f) }
        settle()
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(listOf(HapticFeedbackType.Confirm), host.haptics)
    }

    @Test
    fun `an UP past slop without enough distance or speed leaves the row click intact`() {
        val host = mountSwipe()
        val rowY = composeTestRule.onNodeWithText("Alice private title").fetchSemanticsNode().boundsInRoot.center.y
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnIdle { host.releaseAfterSmallMove(distanceDp = 40f, y = rowY) }
        assertAtRest(host)
        settle()
        assertEquals(listOf("Alice private title"), host.opened)
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())
    }

    @Test
    fun `prepared neighbours stay inert through reversal and second finger cancellation`() {
        val host = mountSwipe()
        assertEquals(setOf(FlagTab.Favorite, FlagTab.Cyan), host.observed.toSet())
        composeTestRule.onNodeWithText("Preview").assertDoesNotExist()
        beginSwipe()
        val captured = host.motion.frozen
        assertTrue(host.motion.offset < -100f)
        assertTrue(captured?.right?.flags != null)
        composeTestRule.runOnIdle {
            host.current.value = host.current.value.copy(flagsState = loaded("Updated while dragging"))
        }
        composeTestRule.onNodeWithText("Alice private title").assertExists()
        composeTestRule.onNodeWithText("Updated while dragging").assertDoesNotExist()
        composeTestRule.onRoot().performTouchInput { moveBy(0, Offset(740f, 0f)) }
        assertTrue(host.motion.offset > 0f)
        assertTrue(captured === host.motion.frozen)
        composeTestRule.onRoot().performTouchInput {
            down(1, center + Offset(0f, 100f))
            up(0)
            up(1)
        }
        settle()
        assertAtRest(host)
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())
        assertEquals(0, host.refreshes)
        assertEquals(2, host.observed.size)
        composeTestRule.onNodeWithText("Updated while dragging").assertExists()
    }

    @Test
    fun `recapturing a returning pane keeps its frame and displacement until rest`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        beginSwipe()
        val first = host.motion.frozen
        composeTestRule.onRoot().performTouchInput { cancel() }
        composeTestRule.runOnIdle {
            host.current.value = host.current.value.copy(flagsState = loaded("Deferred"))
        }
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        val returning = host.motion.offset
        assertTrue(returning < 0f)
        composeTestRule.onRoot().performTouchInput {
            down(0, center)
            moveBy(0, Offset(-30f, 0f))
        }
        assertTrue(first === host.motion.frozen)
        // The injection itself can advance the spring one frame before crossing slop.
        val resumed = host.motion.offset
        assertTrue(resumed < -30f)
        composeTestRule.onRoot().performTouchInput { moveBy(0, Offset(-30f, 0f)) }
        assertEquals(resumed - 30f, host.motion.offset, 0.1f)
        composeTestRule.onNodeWithText("Deferred").assertDoesNotExist()
        composeTestRule.onRoot().performTouchInput { cancel() }
        settle()
        assertAtRest(host)
        composeTestRule.onNodeWithText("Deferred").assertExists()
    }

    @Test
    fun `cancel after crossing the threshold returns silently and leaves vertical pull usable`() {
        val host = mountSwipe()
        beginSwipe()
        assertTrue(host.motion.offset < -100f)
        composeTestRule.onRoot().performTouchInput { cancel() }
        settle()
        assertAtRest(host)
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())

        composeTestRule.onNodeWithTag(FLAGS_LIST_TEST_TAG).performTouchInput { swipeDown() }
        composeTestRule.waitUntil(timeoutMillis = 1_000) { host.refreshes == 1 }
        assertTrue(host.selected.isEmpty())
    }

    @Test
    fun `returning to the mounted tab preserves its position through both landing effects`() {
        val host = mountScrolledTabs()
        val list = host.lists.superFavorite
        composeTestRule.mainClock.autoAdvance = false
        swipePane()
        composeTestRule.mainClock.advanceTimeBy(64)
        assertTrue(host.motion.flight?.arrived == false)
        swipePane(back = true)
        composeTestRule.mainClock.advanceTimeBy(64)
        assertEquals(listOf(FlagTab.Cyan, FlagTab.Super), host.selected)
        assertEquals(8 to 11, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
        settle()
        assertAtRest(host)
        assertFalse(host.recall.value)
        assertEquals(8 to 11, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
    }

    @Test
    fun `an effective swipe to a previously scrolled tab still recalls the top`() {
        val host = mountScrolledTabs()
        val list = host.lists.cyan
        swipePane()
        settle()
        assertAtRest(host)
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertFalse(host.recall.value)
        assertEquals(0 to 0, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
    }

    private fun mountScrolledTabs(): SwipeHost {
        val host = mountSwipe(withScrollEffects = true)
        host.next = rowsFrom(1)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(flagsState = host.next) }
        composeTestRule.runOnIdle {
            host.lists.superFavorite.requestScrollToItem(8, 11)
            host.lists.cyan.requestScrollToItem(6, 7)
        }
        composeTestRule.waitForIdle()
        assertEquals(8, host.lists.superFavorite.firstVisibleItemIndex)
        assertEquals(6, host.lists.cyan.firstVisibleItemIndex)
        return host
    }

    @Test
    fun `a revisited list reaches the top before the cover is removed`() {
        val host = mountSwipe()
        host.next = FlagsListUiState.Success(FlagsContent.Flat((1..50).map { row(it, title = "Flag $it") }))
        composeTestRule.runOnIdle { host.tap(FlagTab.Cyan) }
        settle()
        composeTestRule.runOnIdle { host.lists.cyan.requestScrollToItem(8, 11) }
        composeTestRule.waitForIdle()
        assertEquals(8, host.lists.cyan.firstVisibleItemIndex)
        composeTestRule.runOnIdle { host.tap(FlagTab.Super) }
        settle()
        composeTestRule.runOnIdle { host.tap(FlagTab.Cyan) }
        settle()
        assertNull(host.motion.flight)
        assertEquals(0, host.lists.cyan.firstVisibleItemIndex)
        assertEquals(0, host.lists.cyan.firstVisibleItemScrollOffset)
        composeTestRule.onNodeWithText("Flag 1").assertExists()
    }

    @Test
    fun `a direct picker switch before measurement keeps a late prepend at the top`() {
        val host = mountSwipe()
        host.next = rowsFrom(2)
        composeTestRule.runOnIdle {
            host.motion.resize(0)
            host.tap(FlagTab.Red)
            assertNull(host.motion.flight)
            host.motion.resize(host.view.width)
        }
        settle()
        val list = host.lists.red
        assertEquals("23-2", list.layoutInfo.visibleItemsInfo.first().key)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(flagsState = rowsFrom(1)) }
        composeTestRule.waitForIdle()
        assertEquals("23-1", list.layoutInfo.visibleItemsInfo.first().key)
        assertFalse(list.canScrollBackward)
    }

    @Test
    fun `a late DT scan prepends above cached conversations only while the reader is at the top`() {
        fun conversationsFrom(start: Int) = DtListUiState.Content(
            (start..45).map { DtListItem.StorageOnly(it, 1, null) },
        )
        val host = mountSwipe(withDt = true)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(dtListState = conversationsFrom(3)) }
        composeTestRule.runOnIdle { host.tap(FlagTab.Dt) }
        settle()
        val list = host.lists.dt
        assertNull(host.current.value.flagsState)
        assertEquals(3, list.layoutInfo.visibleItemsInfo.first().key)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(dtListState = conversationsFrom(2)) }
        composeTestRule.waitForIdle()
        assertEquals(2, list.layoutInfo.visibleItemsInfo.first().key)
        assertFalse(list.canScrollBackward)

        composeTestRule.runOnIdle { list.requestScrollToItem(8, 11) }
        composeTestRule.waitForIdle()
        val anchor = list.layoutInfo.visibleItemsInfo.first().key
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(dtListState = conversationsFrom(1)) }
        composeTestRule.waitForIdle()
        assertEquals(anchor, list.layoutInfo.visibleItemsInfo.first().key)
        assertEquals(11, list.firstVisibleItemScrollOffset)
    }

    @Test
    fun `a late prepend on Lu keeps the new first row visible until the reader scrolls`() {
        val host = mountSwipe()
        host.next = rowsFrom(3)
        composeTestRule.runOnIdle { host.tap(FlagTab.Red) }
        settle()
        assertNull(host.motion.flight)
        val list = host.lists.red
        assertEquals("23-3", list.layoutInfo.visibleItemsInfo.first().key)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(flagsState = rowsFrom(2)) }
        composeTestRule.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex)
        assertEquals("23-2", list.layoutInfo.visibleItemsInfo.first().key)

        composeTestRule.runOnIdle { list.requestScrollToItem(8, 11) }
        composeTestRule.waitForIdle()
        val anchor = list.layoutInfo.visibleItemsInfo.first().key
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(flagsState = rowsFrom(1)) }
        composeTestRule.waitForIdle()
        assertEquals(anchor, list.layoutInfo.visibleItemsInfo.first().key)
        assertEquals(11, list.firstVisibleItemScrollOffset)
    }

    @Test
    fun `a failed neighbour cache read leaves the current list usable and a labelled skeleton`() {
        val host = mountSwipe { _, tab ->
            if (tab == FlagTab.Red) flow { throw IllegalStateException("Room read failed") }
            else flowOf(resolveFlagPreview(tab, loaded("Preview")))
        }
        composeTestRule.runOnIdle { host.tap(FlagTab.Cyan) }
        settle()
        assertTrue(FlagTab.Red in host.observed)
        composeTestRule.onNodeWithText("Destination").assertExists()
        beginSwipe()
        assertEquals(FlagTabPreview(FlagTab.Red), host.motion.frozen?.right)
        assertTrue(host.motion.frozen?.left?.flags != null)
        composeTestRule.onRoot().performTouchInput { cancel() }
        settle()
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(0, host.refreshes)
        composeTestRule.onNodeWithText("Destination").assertExists()
    }

    @Test
    fun `empty Super and DT without unread keep the same pixels across handoff`() =
        checkEmptyHandoff(funny = false)

    @Test
    fun `funny empty Super and DT keep the smiley pixels across handoff`() =
        checkEmptyHandoff(funny = true)

    private fun checkEmptyHandoff(funny: Boolean) {
        val empty = FlagsListUiState.Success(FlagsContent.Flat(emptyList()))
        val host = mountSwipe(withDt = true) { _, tab ->
            flowOf(resolveFlagPreview(tab, empty, DtListUiState.NoUnread))
        }
        host.next = empty
        composeTestRule.runOnIdle {
            host.current.value = host.current.value.copy(
                selectedTab = FlagTab.Cyan,
                dtListState = DtListUiState.NoUnread,
                funnyEmptyState = funny,
            )
        }
        settle()
        val moved = mutableListOf<FlagTab>()
        for (target in listOf(FlagTab.Super, FlagTab.Dt)) {
            composeTestRule.runOnIdle {
                val width = host.view.width.toFloat()
                host.motion.capture()
                host.motion.follow(width, width)
            }
            assertEquals(target, host.motion.frozen?.left?.tab)
            val before = pixels()
            composeTestRule.runOnIdle { host.motion.commit(target, false, 0f, host::select) }
            settle()
            assertNull(host.motion.flight)
            assertEquals(target, host.current.value.selectedTab)
            if (funny) {
                val title = if (target == FlagTab.Super) "Aucun super favori" else "Aucune conversation non lue"
                val top = composeTestRule.onNodeWithText(title).fetchSemanticsNode().boundsInRoot.top
                val y = (top - 40 * host.view.resources.displayMetrics.density).toInt()
                val background = before.getPixel(0, y)
                val hasInk = (0 until before.width).any { before.getPixel(it, y) != background }
                assertTrue("Missing smiley on $target", hasInk)
            }
            if (!before.sameAs(pixels())) moved += target
        }
        assertTrue("Empty states moved during handoff on $moved", moved.isEmpty())
    }

    @Test
    fun `each UP commits once when a second swipe follows a cache hit by one frame`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        beginSwipe()
        composeTestRule.onRoot().performTouchInput { up(0) }
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(FlagTab.Super, host.motion.frozen?.body?.selectedTab)
        host.next = loaded("Second destination")
        beginSwipe()
        assertEquals(FlagTab.Cyan, host.motion.frozen?.body?.selectedTab)
        composeTestRule.onRoot().performTouchInput { up(0) }
        settle()
        assertEquals(listOf(FlagTab.Cyan, FlagTab.Red), host.selected)
        assertEquals(List(2) { HapticFeedbackType.Confirm }, host.haptics)
        assertNull(host.motion.flight)
        composeTestRule.onNodeWithText("Second destination").assertIsDisplayed()
    }

    @Test
    fun `hiding DT mid drag cancels instead of retargeting the new neighbour`() {
        val host = mountSwipe(withDt = true)
        composeTestRule.onRoot().performTouchInput {
            down(0, center)
            repeat(6) { moveBy(0, Offset(60f, 0f)) }
        }
        assertEquals(FlagTab.Dt, host.motion.frozen?.left?.tab)
        composeTestRule.runOnIdle { host.current.value = host.current.value.copy(showDtTab = false) }
        composeTestRule.onRoot().performTouchInput { up(0) }
        settle()
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())
        assertAtRest(host)
    }

    @Test
    fun `distant tap travels from rest and re-tap never starts a flight`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnIdle {
            host.tap(FlagTab.Super)
            assertNull(host.motion.flight)
            host.tap(FlagTab.Red)
            assertEquals(FlagTabPreview(FlagTab.Red), host.motion.flight?.preview)
            assertEquals(0f, host.motion.offset, 0f)
        }
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        assertTrue(host.motion.offset > 0f)
        settle()
        assertEquals(listOf(FlagTab.Super, FlagTab.Red), host.selected)
        composeTestRule.onNodeWithText("Destination").assertExists()
    }

    @Test
    fun `the picker forwards a filter re-tap then replaces an unfinished flight`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnIdle { host.tap(FlagTab.Red) }
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        val flight = host.motion.flight
        assertTrue(flight?.arrived == false)
        composeTestRule.runOnIdle {
            host.tap(FlagTab.Red)
            assertEquals(listOf(FlagTab.Red, FlagTab.Red), host.selected)
            assertTrue(flight === host.motion.flight)
            host.next = loaded("New choice")
            host.tap(FlagTab.Favorite)
            assertEquals(FlagTab.Favorite, host.motion.flight?.preview?.tab)
            assertEquals(0f, host.motion.offset, 0f)
        }
        settle()
        assertEquals(listOf(FlagTab.Red, FlagTab.Red, FlagTab.Favorite), host.selected)
        assertNull(host.motion.flight)
        composeTestRule.onNodeWithText("New choice").assertExists()
    }

    @Test
    fun `a picker tap interrupts the return spring after cancellation`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        beginSwipe()
        composeTestRule.onRoot().performTouchInput { cancel() }
        composeTestRule.mainClock.advanceTimeByFrame()
        assertTrue(host.motion.offset < 0f)
        composeTestRule.runOnIdle { host.tap(FlagTab.Red) }
        assertEquals(listOf(FlagTab.Red), host.selected)
        settle()
        assertNull(host.motion.flight)
        assertNull(host.motion.frozen)
        composeTestRule.onNodeWithText("Destination").assertExists()
    }

    @Test
    fun `zero scale shows a fixed target and changes its border at the threshold without translation`() {
        val host = mountSwipe(animated = false)
        composeTestRule.onRoot().performTouchInput {
            down(0, center)
            moveBy(0, Offset(-120f, 0f))
        }
        composeTestRule.onNodeWithText("Mes sujets ›").assertExists()
        val unarmed = pixels()
        composeTestRule.onRoot().performTouchInput { moveBy(0, Offset(-240f, 0f)) }
        composeTestRule.onNodeWithText("Mes sujets ›").assertExists()
        assertFalse("The fixed indicator must signal the threshold", unarmed.sameAs(pixels()))
        assertEquals(0f, host.motion.offset, 0f)
        composeTestRule.onRoot().performTouchInput { up(0) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Mes sujets ›").assertDoesNotExist()
        assertTrue(host.observed.isEmpty())
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(0f, host.motion.offset, 0f)
        composeTestRule.onNodeWithText("Destination").assertExists()
    }

    @Test
    fun `zero scale tracks reversal and clears its label on cancellation`() {
        val host = mountSwipe(animated = false)
        beginSwipe()
        composeTestRule.onNodeWithText("Mes sujets ›").assertExists()
        composeTestRule.onRoot().performTouchInput { moveBy(0, Offset(720f, 0f)) }
        composeTestRule.onNodeWithText("‹ Favoris").assertExists()
        composeTestRule.onRoot().performTouchInput { cancel() }
        composeTestRule.onNodeWithText("‹ Favoris").assertDoesNotExist()
        assertTrue(host.selected.isEmpty())
        assertTrue(host.haptics.isEmpty())
        assertAtRest(host)
    }

    private fun swipePane(back: Boolean = false) {
        composeTestRule.onRoot().performTouchInput {
            val step = width * if (back) 0.1f else -0.1f
            down(center - Offset(3 * step, 0f))
            repeat(6) { moveBy(Offset(step, 0f), delayMillis = 16) }
            up()
        }
    }

    @Test
    fun `second swipe forward after 150 ms`() = replayPair(150, back = false)

    @Test
    fun `second swipe back after 150 ms`() = replayPair(150, back = true)

    @Test
    fun `second swipe forward after 300 ms`() = replayPair(300, back = false)

    @Test
    fun `second swipe back after 300 ms`() = replayPair(300, back = true)

    @Test
    fun `second swipe forward after 500 ms`() = replayPair(500, back = false)

    @Test
    fun `second swipe back after 500 ms`() = replayPair(500, back = true)

    private fun replayPair(interval: Long, back: Boolean) {
        val host = mountSwipe()
        host.next = FlagsListUiState.Loading
        composeTestRule.mainClock.autoAdvance = false
        swipePane()
        composeTestRule.mainClock.advanceTimeBy(interval, ignoreFrameDuration = true)
        host.next = loaded("Last")
        swipePane(back)
        settle()
        val target = if (back) FlagTab.Super else FlagTab.Red
        assertEquals(listOf(FlagTab.Cyan, target), host.selected)
        assertEquals(List(2) { HapticFeedbackType.Confirm }, host.haptics)
        assertNull(host.motion.flight)
        composeTestRule.onNodeWithText("Last").assertIsDisplayed()
    }

    @Test
    fun `catch before composition reuses the departed tab and fills only the missing neighbour`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnIdle {
            host.motion.commit(FlagTab.Cyan, true, 0f, host::select)
            host.motion.captureTab(FlagTab.Cyan)
            val frame = requireNotNull(host.motion.frozen)
            assertEquals(FlagTab.Super, frame.left.tab)
            assertEquals(loaded("Alice private title").content, frame.left.flags)
            assertTrue(frame.right.skeleton)
        }
        composeTestRule.mainClock.advanceTimeBy(150)
        val frame = requireNotNull(host.motion.frozen)
        assertEquals(loaded("Alice private title").content, frame.left.flags)
        assertEquals(FlagTab.Red, frame.right.tab)
        assertEquals(loaded("Preview").content, frame.right.flags)
        composeTestRule.runOnIdle { host.motion.cancelDrag() }
        settle()
        assertAtRest(host)
    }

    @Test
    fun `a second swipe refuses a tab the live owner no longer accepts`() {
        val host = mountSwipe()
        composeTestRule.mainClock.autoAdvance = false
        swipePane()
        composeTestRule.mainClock.advanceTimeBy(64)
        host.currentTab = false
        swipePane()
        settle()
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(listOf(HapticFeedbackType.Confirm), host.haptics)
        assertAtRest(host)
    }

    private fun assertAtRest(host: SwipeHost) {
        assertNull(host.motion.flight)
        assertNull(host.motion.caught)
        assertNull(host.motion.frozen)
        assertEquals(0f, host.motion.offset, 0f)
    }

    @Test
    fun `second swipe can cancel without losing the first selection or repeating haptics`() {
        val host = mountSwipe()
        host.next = loaded("Selected")
        composeTestRule.mainClock.autoAdvance = false
        swipePane()
        composeTestRule.mainClock.advanceTimeBy(80)
        beginSwipe()
        assertNull(host.motion.flight)
        composeTestRule.onRoot().performTouchInput { cancel() }
        settle()
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertEquals(listOf(HapticFeedbackType.Confirm), host.haptics)
        assertAtRest(host)
        composeTestRule.onNodeWithText("Selected").assertIsDisplayed()
    }

    @Test
    fun `a tap leaves travel alone and a vertical drag scrolls the landing list`() {
        val host = mountSwipe()
        host.next = rowsFrom(1)
        composeTestRule.mainClock.autoAdvance = false
        swipePane()
        composeTestRule.mainClock.advanceTimeBy(80)
        composeTestRule.onRoot().performTouchInput {
            down(center)
            up()
        }
        assertTrue(host.motion.flight?.arrived == false)
        composeTestRule.onRoot().performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -80f)) }
            up()
        }
        settle()
        assertTrue(host.opened.isEmpty())
        assertEquals(listOf(FlagTab.Cyan), host.selected)
        assertTrue(host.lists.cyan.canScrollBackward)
    }

    @Test
    fun `waiting for a cold tab does not block the next swipe`() {
        val host = mountSwipe()
        host.next = FlagsListUiState.Loading
        composeTestRule.runOnIdle { host.tap(FlagTab.Red) }
        settle()
        assertNull(host.motion.flight)
        host.next = loaded("Favorite content")
        beginSwipe()
        composeTestRule.onRoot().performTouchInput { up(0) }
        settle()
        assertEquals(listOf(FlagTab.Red, FlagTab.Favorite), host.selected)
        composeTestRule.onNodeWithText("Favorite content").assertExists()
    }

    @Test
    fun `delayed failure has retry and an outgoing swipe lands on the correct empty tab`() {
        val host = mountSwipe()
        host.next = FlagsListUiState.Loading
        composeTestRule.runOnIdle { host.tap(FlagTab.Cyan) }
        settle()
        assertNull(host.motion.flight)
        composeTestRule.runOnIdle {
            host.current.value = host.current.value.copy(flagsState = FlagsListUiState.Failure(IllegalStateException()))
        }
        composeTestRule.onNodeWithText("Réessayer").performClick()
        assertEquals(1, host.refreshes)
        host.next = FlagsListUiState.Success(FlagsContent.Flat(emptyList()))
        beginSwipe()
        composeTestRule.onRoot().performTouchInput { up(0) }
        settle()
        assertEquals(listOf(FlagTab.Cyan, FlagTab.Red), host.selected)
        composeTestRule.onNodeWithText("Aucun sujet lu").assertExists()
    }

    private fun pixels() = composeTestRule.onRoot().captureToImage().asAndroidBitmap()

    private fun beginSwipe() {
        composeTestRule.onRoot().performTouchInput {
            down(0, center)
            repeat(6) { moveBy(0, Offset(-60f, 0f)) }
        }
    }

    private fun settle() {
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.waitForIdle()
    }

    private fun rowsFrom(start: Int) = FlagsListUiState.Success(
        FlagsContent.Flat((start..45).map { row(it, title = "Flag $it") }),
    )

    private fun loaded(title: String) = FlagsListUiState.Success(FlagsContent.Flat(listOf(row(title = title))))

    private inner class SwipeHost(withDt: Boolean) : HapticFeedback {
        val current = mutableStateOf(
            superBodyState(loaded("Alice private title").content, false, CategoryBandStyle.MINIMAL)
                .copy(account = "alice", showDtTab = withDt),
        )
        lateinit var motion: FlagsSwipeTransition
        lateinit var lists: FlagTabListStates
        lateinit var view: View
        val selected = mutableListOf<FlagTab>()
        val observed = mutableListOf<FlagTab>()
        val opened = mutableListOf<String>()
        val haptics = mutableListOf<HapticFeedbackType>()
        val recall = mutableStateOf(false)
        var refreshes = 0
        var currentTab = true
        var next: FlagsListUiState = loaded("Destination")

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            haptics += hapticFeedbackType
        }

        fun tap(tab: FlagTab) = motion.tap(current.value.selectedTab, tab, ::select)

        // TouchInjectionScope.up uses the last MOVE position. Dispatch a real Android UP so
        // Compose itself builds PointerInputChange.historical and the detector sees one batch.
        fun releaseAfterSmallMove(distanceDp: Float, historyDp: Float? = null, y: Float = view.height / 2f) {
            val down = SystemClock.uptimeMillis()
            val x = view.width / 2f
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

        fun select(tab: FlagTab) {
            selected += tab
            if (current.value.selectedTab != tab) {
                recall.value = true
                current.value = current.value.copy(
                    selectedTab = tab,
                    flagsState = next.takeUnless { tab == FlagTab.Dt },
                )
            }
        }
    }

    private fun mountSwipe(
        withDt: Boolean = false,
        animated: Boolean = true,
        withScrollEffects: Boolean = false,
        preview: (String, FlagTab) -> Flow<FlagTabPreview> = { _, tab ->
            flowOf(resolveFlagPreview(tab, loaded("Preview")))
        },
    ): SwipeHost {
        val host = SwipeHost(withDt)
        val callbacks = actions { host.refreshes++ }.copy(
            onSelectTab = host::select,
            isCurrentTab = { _, _, _ -> host.currentTab },
            onOpenFlag = { host.opened += it.title },
            observePreview = { account, tab ->
                host.observed += tab
                preview(account, tab)
            },
        )
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                val state = host.current.value
                host.view = LocalView.current
                host.motion = rememberFlagsSwipeTransition(state.account, state.showDtTab, animated)
                host.lists = rememberFlagTabListStates()
                if (withScrollEffects) {
                    val tab = state.selectedTab
                    val rendered = host.motion.renderedTab(tab)
                    FlagScrollEffects(
                        FlagScrollEffectParams(
                            selectedTab = tab,
                            renderedTab = rendered,
                            tabUnreadFilter = tab to false,
                            recallListToTop = host.recall.value,
                            returningTab = host.motion.returningTab,
                        ),
                        host.lists.forTab(rendered),
                        onRecallConsumed = { host.recall.value = false },
                    )
                }
                CompositionLocalProvider(LocalHapticFeedback provides host) {
                    AuthenticatedBody(state, callbacks, host.lists, {}, host.motion)
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(100)
        composeTestRule.waitForIdle()
        return host
    }

    private fun mountSuperFlagList(
        content: FlagsContent,
        hideReadActive: Boolean = false,
        categoryBandStyle: CategoryBandStyle = CategoryBandStyle.MINIMAL,
        onRefresh: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                FlagListBody(
                    state = superBodyState(
                        content = content,
                        hideReadActive = hideReadActive,
                        categoryBandStyle = categoryBandStyle,
                    ),
                    actions = actions(onRefresh = onRefresh),
                    listState = rememberLazyListState(),
                    manualRefresh = false,
                    onManualRefresh = {},
                    rowActionsEnabled = ::flagRowActionsEnabled,
                    rowClickEnabled = ::flagRowClickEnabled,
                )
            }
        }
    }

    private fun superBodyState(
        content: FlagsContent,
        hideReadActive: Boolean,
        categoryBandStyle: CategoryBandStyle,
    ): FlagsBodyState = FlagsBodyState(
        selectedTab = FlagTab.Super,
        flagsState = FlagsListUiState.Success(content),
        cyanShowsRead = false,
        isRefreshing = false,
        removeFlagState = RemoveFlagState.Idle,
        showDtTab = false,
        dtListState = DtListUiState.Loading,
        dtShowsRead = false,
        dtIsRefreshing = false,
        categoryBandStyle = categoryBandStyle,
        funnyEmptyState = false,
        hideReadActive = hideReadActive,
    )

    private fun actions(onRefresh: () -> Unit): AuthenticatedActions = AuthenticatedActions(
        onSelectTab = {},
        onOpenFlag = {},
        onRefresh = onRefresh,
        onLoginRequested = {},
        onLongPressFlag = {},
        onOpenCategory = {},
    )

    private fun section(
        catId: Int,
        catName: String,
        vararg rows: FlagRowUiModel,
    ): FlagCategorySection = FlagCategorySection(catId = catId, catName = catName, topics = rows.toList())

    private fun row(
        topicId: Int = 1,
        cat: Int = 23,
        title: String,
        hasUnread: Boolean = true,
    ): FlagRowUiModel = Flag(
        cat = cat,
        subcat = null,
        topicId = topicId,
        title = title,
        totalPages = 1,
        replyCount = 0,
        type = FlagType.FAVORITE,
        hasUnread = hasUnread,
        lastReadPage = 1,
        lastPostReadId = null,
        firstPostAuthor = "",
        lastReplyAuthor = "",
        lastReplyAt = "",
    ).toFlagRowUiModel(MarkerStyle.STRIPE)
}

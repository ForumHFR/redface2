package fr.forumhfr.redface2.feature.flags

import android.graphics.Bitmap
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
class FlagsRoutePickerTest {
    @get:Rule val compose = createComposeRule()

    private val selected = MutableStateFlow<FlagTab>(FlagTab.Cyan)
    private val payload = MutableStateFlow(FlagsTabListUiState(FlagTab.Cyan, FlagsListUiState.Loading, "alice"))
    private val settings = MutableStateFlow(FlagsViewSettings())
    private val conversations = MutableStateFlow(snapshot(2))
    private val topicReturn = MutableStateFlow<FlagTopicReturn.Origin?>(null)

    @Test
    fun `the route picker travels to DT and keeps the first result of a late scan below the bar`() {
        val vm = routeViewModel()
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _, _ -> }, onLoginRequested = {}, viewModel = vm) }
        }

        compose.onNode(hasContentDescription("Onglet : Mes sujets") and !hasText("Cyan")).performClick()
        compose.onNodeWithText("DT").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("DT").performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        verify(exactly = 1) { vm.selectTab(FlagTab.Dt) }
        compose.onNode(hasContentDescription("Onglet : DT") and !hasText("DT")).assertExists()
        // The picker already reflects the choice, but the live list must wait for the flight.
        conversation(2).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        val top = conversation(2).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { conversations.value = snapshot(1) }
        assertEquals(top, conversation(1).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 0f)
    }

    @Test
    fun `the route applies the selected text style and unread weight to flags and DT conversations`() {
        settings.value = FlagsViewSettings(
            textStyle = ForumRowTextStyle.PROMINENT_TITLES,
            unreadTitles = UnreadTitleWeight.MEDIUM,
        )
        payload.value = flagSnapshot(1)
        val message = PrivateMessageSummary(
            threadId = 2,
            correspondent = "",
            subject = "Conversation 2",
            date = Instant.EPOCH,
            hasUnread = true,
            isMultiRecipient = true,
        )
        val item = DtListItem.InboxBacked(message, resumePage = null)
        conversations.value = DtSnapshot("alice", DtListUiState.Content(listOf(item)))
        val vm = routeViewModel()
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _, _ -> }, onLoginRequested = {}, viewModel = vm) }
        }

        assertUnreadTitle("Topic 1")
        compose.onNode(hasContentDescription("Onglet : Mes sujets") and !hasText("Cyan")).performClick()
        compose.onNodeWithText("DT").performClick()
        assertUnreadTitle(message.subject)
    }

    private fun assertUnreadTitle(title: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        // DT replaces the visible texts with a single description in the merged tree.
        compose.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val style = layouts.single().layoutInput.style
        assertEquals(title, 15.sp, style.fontSize)
        assertEquals(title, FontWeight.Medium, style.fontWeight)
    }

    @Test
    fun `a DT conversation records its origin and scrolls to the top on a committed return`() {
        selected.value = FlagTab.Dt
        payload.value = FlagsTabListUiState(FlagTab.Dt, null, "alice")
        val vm = routeViewModel()
        val isCurrentRoute = mutableStateOf(true)
        val origin = FlagTopicReturn.Origin("alice", FlagTab.Dt)
        every { vm.consumeTopicReturnRecall(origin) } answers { topicReturn.value = null }
        compose.setContent {
            RedfaceTheme {
                FlagsRoute(
                    onOpenFlag = { _, _, _ -> },
                    onOpenMultiMp = { threadId, _, _, _ ->
                        verify(exactly = 1) { vm.onFlagOpened() }
                        assertEquals(22, threadId)
                        isCurrentRoute.value = false
                    },
                    onLoginRequested = {},
                    isCurrentRoute = isCurrentRoute.value,
                    viewModel = vm,
                )
            }
        }

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(20)
        conversation(22).assertIsDisplayed().performClick()
        compose.runOnIdle { topicReturn.value = origin }

        conversation(22).assertIsDisplayed()
        verify(exactly = 0) { vm.consumeTopicReturnRecall(any()) }

        compose.runOnIdle { isCurrentRoute.value = true }

        conversation(2).assertIsDisplayed()
        verify(exactly = 1) { vm.consumeTopicReturnRecall(origin) }
    }

    @Test
    fun `a late refresh after a topic return preserves the visible row once the reader scrolls`() {
        payload.value = flagSnapshot(3)
        val vm = routeViewModel()
        val origin = FlagTopicReturn.Origin("alice", FlagTab.Cyan)
        every { vm.consumeTopicReturnRecall(origin) } answers { topicReturn.value = null }
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _, _ -> }, onLoginRequested = {}, viewModel = vm) }
        }

        compose.runOnIdle { topicReturn.value = origin }
        val top = compose.onNodeWithText("Topic 3").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { payload.value = flagSnapshot(2) }
        val first = compose.onNodeWithText("Topic 2").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertEquals(top, first, 0f)

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(20)
        val anchor = compose.onNodeWithText("Topic 22").assertIsDisplayed()
        val beforeRefresh = anchor.fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { payload.value = flagSnapshot(1) }

        assertEquals(beforeRefresh, anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 0f)
    }

    // #738 — the fade under the bar is a draw-time change: it must not re-run the bar nor the list.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the bar fade recomposes neither the bar nor the rows`() {
        val bodies = listOf(".FlagsTopBar (", ".FlagListBody (", ".ForumListRowContent (")
        payload.value = flagSnapshot(1)
        val vm = routeViewModel()
        val mounted = countCompositions(bodies) {
            compose.setContent {
                RedfaceTheme { FlagsRoute(onOpenFlag = { _, _, _ -> }, onLoginRequested = {}, viewModel = vm) }
            }
            compose.waitForIdle()
        }
        assertAllSeen(mounted)
        compose.mainClock.autoAdvance = false

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToIndex(20)
        // The scroll flips the elevation once: that composition starts the fade and is expected.
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        val before = topOfScreen()
        val counts = countCompositions(bodies) {
            repeat(FADE_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        }

        assertFalse("the fade must be running while compositions are counted", before.sameAs(topOfScreen()))
        assertEquals(bodies.associateWith { 0 }, counts)
    }

    // #738 — once the puck is out, following the finger only moves its layer.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `dragging the pull puck does not recompose it at each step`() {
        val bodies = listOf(".FlagsPullIndicator (", ".RedfacePullPuck (", ".RedfaceFace (")
        payload.value = flagSnapshot(1)
        val vm = routeViewModel()
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _, _ -> }, onLoginRequested = {}, viewModel = vm) }
        }
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val pulledOut = countCompositions(bodies) {
            list.performTouchInput {
                down(center)
                repeat(3) { moveBy(Offset(0f, 30f)) }
            }
            compose.waitForIdle()
        }
        assertAllSeen(pulledOut)

        val before = topOfScreen()
        val counts = countCompositions(bodies) {
            repeat(PULL_STEPS) {
                list.performTouchInput { moveBy(Offset(0f, 12f)) }
                compose.waitForIdle()
            }
        }
        val after = topOfScreen()
        list.performTouchInput { cancel() }

        assertFalse("the puck must follow the finger while compositions are counted", before.sameAs(after))
        assertEquals(bodies.associateWith { 0 }, counts)
    }

    /** The tracer does report these bodies when they run, so a later zero is a real zero. */
    private fun assertAllSeen(counts: Map<String, Int>) =
        assertTrue("bodies never traced: $counts", counts.values.all { it > 0 })

    /** The strip that holds the bar and the puck. */
    private fun topOfScreen(): Bitmap {
        val screen = compose.onRoot().captureToImage().asAndroidBitmap()
        return Bitmap.createBitmap(screen, 0, 0, screen.width, screen.height / 4)
    }

    /** Counts how many times each composable body whose trace name contains a key of [names] runs. */
    @OptIn(InternalComposeTracingApi::class)
    private fun countCompositions(names: List<String>, block: () -> Unit): Map<String, Int> {
        val counts = names.associateWith { 0 }.toMutableMap()
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventEnd() = Unit
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                names.filter { it in info }.forEach { counts[it] = counts.getValue(it) + 1 }
            }
        })
        try {
            block()
        } finally {
            Composer.setTracer(null)
        }
        return counts
    }

    private fun conversation(id: Int) = compose.onNodeWithContentDescription("Conversation #$id.", substring = true)

    private fun snapshot(first: Int) = DtSnapshot(
        "alice",
        DtListUiState.Content((first..45).map { DtListItem.StorageOnly(it, 1, null) }),
    )

    private fun flagSnapshot(first: Int): FlagsTabListUiState {
        val rows = (first..45).map { id ->
            Flag(
                cat = 23,
                subcat = null,
                topicId = id,
                title = "Topic $id",
                totalPages = 1,
                replyCount = 0,
                type = FlagType.CYAN,
                hasUnread = true,
                lastReadPage = 1,
                lastPostReadId = null,
                firstPostAuthor = "",
                lastReplyAuthor = "",
                lastReplyAt = "",
            ).toFlagRowUiModel(MarkerStyle.STRIPE)
        }
        return FlagsTabListUiState(FlagTab.Cyan, FlagsListUiState.Success(FlagsContent.Flat(rows)), "alice")
    }

    private fun routeViewModel() = mockk<FlagsViewModel>(relaxUnitFun = true) {
        every { authState } returns MutableStateFlow(AuthState.Authenticated("Alice"))
        every { selectedTab } returns selected
        every { flagsTabState } returns payload
        every { flagsAutoRefresh } returns flowOf(false)
        every { userProxyEnabled } returns flowOf(false)
        every { restBlock } returns MutableStateFlow(null)
        every { isRefreshing } returns MutableStateFlow(false)
        every { removeFlagState } returns MutableStateFlow(RemoveFlagState.Idle)
        every { removeFlagEvent } returns MutableStateFlow(null)
        every { flagsViewSettings } returns settings
        every { avatarAppearance } returns MutableStateFlow(AvatarAppearance())
        every { flagsPerTabOverride } returns MutableStateFlow(false)
        every { superFavorites } returns MutableStateFlow(null)
        every { cyanShowsReadShortcut } returns MutableStateFlow(false)
        every { redShowsReadShortcut } returns MutableStateFlow(false)
        every { favoriteShowsReadShortcut } returns MutableStateFlow(false)
        every { showDtTab } returns MutableStateFlow(true)
        every { funnyEmptyState } returns MutableStateFlow(false)
        every { dtDisplaySnapshot } returns conversations
        every { dtIsRefreshing } returns MutableStateFlow(false)
        every { dtShowsRead } returns MutableStateFlow(false)
        every { refreshWarning } returns MutableStateFlow(null)
        every { tabUnreadFilter } returns MutableStateFlow(FlagTab.Cyan to true)
        every { recallListToTop } returns MutableStateFlow(false)
        every { topicReturnRecall } returns topicReturn
        every { isCurrentTab("alice", any(), true) } answers { secondArg<FlagTab>() == selected.value }
        every { observeFlagPreview(any(), any()) } answers { flowOf(FlagTabPreview(secondArg())) }
        every { selectTab(any()) } answers {
            selected.value = firstArg()
            payload.value = FlagsTabListUiState(selected.value, null, "alice")
        }
    }

    private companion object {
        /** Shorter than the fade itself, so every sampled frame is an animated one. */
        const val FADE_FRAMES = 6
        const val PULL_STEPS = 5
    }
}

package fr.forumhfr.redface2.feature.flags

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
class FlagsRoutePickerTest {
    @get:Rule val compose = createComposeRule()

    private val selected = MutableStateFlow<FlagTab>(FlagTab.Cyan)
    private val payload = MutableStateFlow(FlagsTabListUiState(FlagTab.Cyan, FlagsListUiState.Loading, "alice"))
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
        every { flagsViewSettings } returns MutableStateFlow(FlagsViewSettings())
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
}

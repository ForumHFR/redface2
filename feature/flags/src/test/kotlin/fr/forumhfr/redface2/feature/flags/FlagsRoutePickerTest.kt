package fr.forumhfr.redface2.feature.flags

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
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
import org.junit.Assert.assertTrue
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
    private val recall = MutableStateFlow(false)

    @Test
    fun `returning to Cyan before Lu lands keeps the scrolled row during and after the spring`() {
        val rows = (1..45).map { id ->
            Flag(
                cat = 23, subcat = null, topicId = id, title = "Flag $id", totalPages = 1, replyCount = 0,
                type = FlagType.CYAN, hasUnread = true, lastReadPage = 1, lastPostReadId = null,
                firstPostAuthor = "", lastReplyAuthor = "", lastReplyAt = "",
            ).toFlagRowUiModel(MarkerStyle.STRIPE)
        }
        payload.value = FlagsTabListUiState(FlagTab.Cyan, FlagsListUiState.Success(FlagsContent.Flat(rows)), "alice")
        val vm = routeViewModel()
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _ -> }, onLoginRequested = {}, viewModel = vm) }
        }
        val list = compose.onNodeWithTag(FLAGS_LIST_TEST_TAG)
        list.performScrollToIndex(8).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        // Keep the live range while the moving pane hides its semantics.
        val range = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val before = range.value()
        assertTrue(before > 0f)
        compose.onNode(hasContentDescription("Onglet : Mes sujets") and !hasText("Cyan")).performClick()
        compose.onNodeWithText("Lu").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Lu").performClick()
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        compose.onNode(hasContentDescription("Onglet : Lu") and !hasText("Lurk")).performClick()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("Mes sujets").performClick()
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(FlagTab.Cyan, selected.value)
        list.assertDoesNotExist()
        assertEquals(before, range.value(), 0f)
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(before, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
        assertEquals(false, recall.value)
    }

    @Test
    fun `the route picker travels to DT and keeps the first result of a late scan below the bar`() {
        val vm = routeViewModel()
        compose.setContent {
            RedfaceTheme { FlagsRoute(onOpenFlag = { _, _ -> }, onLoginRequested = {}, viewModel = vm) }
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

    private fun conversation(id: Int) = compose.onNodeWithContentDescription("Conversation #$id.", substring = true)

    private fun snapshot(first: Int) = DtSnapshot(
        "alice",
        DtListUiState.Content((first..45).map { DtListItem.StorageOnly(it, 1, null) }),
    )

    private fun routeViewModel(cyan: FlagsTabListUiState = payload.value) = mockk<FlagsViewModel>(relaxUnitFun = true) {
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
        every { recallListToTop } returns recall
        every { consumeRecallListToTop() } answers { recall.value = false }
        every { observeFlagPreview(any(), any()) } answers { flowOf(FlagTabPreview(secondArg())) }
        every { selectTab(any()) } answers {
            selected.value = firstArg()
            payload.value = if (selected.value == FlagTab.Cyan) {
                cyan
            } else {
                FlagsTabListUiState(selected.value, null, "alice")
            }
            recall.value = true
        }
    }
}

package fr.forumhfr.redface2.feature.flags

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.model.AuthState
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
        every { observeFlagPreview(any(), any()) } answers { flowOf(FlagTabPreview(secondArg())) }
        every { selectTab(any()) } answers {
            selected.value = firstArg()
            payload.value = FlagsTabListUiState(selected.value, null, "alice")
        }
    }
}

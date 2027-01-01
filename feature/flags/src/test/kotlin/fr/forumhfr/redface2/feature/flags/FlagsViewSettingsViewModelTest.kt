package fr.forumhfr.redface2.feature.flags

import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.model.FlagType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlagsViewSettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val perTab = MutableStateFlow(false)
    private val preferences = mockk<UserPreferencesRepository>(relaxed = true) {
        every { observeFlagsPerTabOverride() } returns perTab
        every { observeAvatarAppearance() } returns flowOf(AvatarAppearance())
        every { observeFlagsViewSettings(any()) } answers {
            flowOf(FlagsViewSettings(unreadOnly = firstArg<FlagType>() == FlagType.CYAN))
        }
        coEvery { setFlagsPerTabOverride(any()) } answers { perTab.value = firstArg() }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `grouping writes the common value while the tabs share it`() = runTest(dispatcher) {
        val viewModel = shownViewModel()

        viewModel.onScreen().onGroupByCategoryChange(false)
        viewModel.onScreen().onHideReadCategoriesChange(true)

        coVerify(exactly = 1) { preferences.setFlagsGroupByCategory(false) }
        coVerify(exactly = 1) { preferences.setFlagsHideReadCategories(true) }
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategoryForType(any(), any()) }
        coVerify(exactly = 0) { preferences.setFlagsHideReadCategoriesForType(any(), any()) }
    }

    @Test
    fun `grouping writes the picked tab once the tabs differ`() = runTest(dispatcher) {
        perTab.value = true
        val viewModel = shownViewModel()

        viewModel.selectTab(FlagTab.Favorite)
        viewModel.onScreen().onGroupByCategoryChange(false)
        viewModel.onScreen().onHideReadCategoriesChange(true)

        coVerify(exactly = 1) { preferences.setFlagsGroupByCategoryForType(FlagType.FAVORITE, false) }
        coVerify(exactly = 1) { preferences.setFlagsHideReadCategoriesForType(FlagType.FAVORITE, true) }
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategory(any()) }
        coVerify(exactly = 0) { preferences.setFlagsHideReadCategories(any()) }
    }

    @Test
    fun `a grouping tap waits for the per-tab switch tapped just before`() = runTest(dispatcher) {
        val stored = CompletableDeferred<Unit>()
        coEvery { preferences.setFlagsPerTabOverride(true) } coAnswers {
            stored.await()
            perTab.value = true
        }
        val viewModel = shownViewModel()

        viewModel.onScreen().onPerTabOverrideChange(true)
        viewModel.onScreen().onGroupByCategoryChange(false)
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategory(any()) }
        stored.complete(Unit)

        coVerify(exactly = 1) { preferences.setFlagsGroupByCategoryForType(FlagType.CYAN, false) }
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategory(any()) }
    }

    @Test
    fun `taps are written in their order whatever the threads do`() = runTest(dispatcher) {
        val lastFirst = LastFirstDispatcher()
        val viewModel = shownViewModel(CoroutineScope(lastFirst))
        val gate = CompletableDeferred<Unit>()
        coEvery { preferences.setFlagsMarkerBorder(true) } coAnswers { gate.await() }

        viewModel.onScreen().onMarkerBorderChange(true)
        viewModel.onScreen().onPerTabOverrideChange(true)
        viewModel.onScreen().onGroupByCategoryChange(false)
        gate.complete(Unit)
        lastFirst.runAll()

        coVerifyOrder {
            preferences.setFlagsMarkerBorder(true)
            preferences.setFlagsPerTabOverride(true)
            preferences.setFlagsGroupByCategoryForType(FlagType.CYAN, false)
        }
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategory(any()) }
    }

    @Test
    fun `a grouping tapped before the per-tab switch failed is not written to every tab`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        coEvery { preferences.setFlagsPerTabOverride(true) } coAnswers {
            gate.await()
            throw IOException("disk full")
        }
        val viewModel = shownViewModel()

        viewModel.onScreen().onPerTabOverrideChange(true)
        viewModel.onScreen().onGroupByCategoryChange(false)
        gate.complete(Unit)

        coVerify(exactly = 0) { preferences.setFlagsGroupByCategory(any()) }
        coVerify(exactly = 0) { preferences.setFlagsGroupByCategoryForType(any(), any()) }
        assertTrue(viewModel.state.value.saveFailed)

        viewModel.onScreen().onGroupByCategoryChange(false)
        coVerify(exactly = 1) { preferences.setFlagsGroupByCategory(false) }
        assertFalse(viewModel.state.value.saveFailed)
    }

    @Test
    fun `a tap sets the tab on screen while the picked one is still being read`() = runTest(dispatcher) {
        every { preferences.observeFlagsViewSettings(FlagType.FAVORITE) } returns flow { awaitCancellation() }
        val viewModel = shownViewModel()

        viewModel.selectTab(FlagTab.Favorite)
        assertEquals(FlagTab.Cyan, viewModel.state.value.values?.tab)
        viewModel.onScreen().onUnreadOnlyChange(false)

        coVerify(exactly = 1) { preferences.setFlagsUnreadOnlyForType(FlagType.CYAN, false) }
        coVerify(exactly = 0) { preferences.setFlagsUnreadOnlyForType(FlagType.FAVORITE, any()) }
    }

    @Test
    fun `a write keeps the tab shown when it was tapped`() = runTest(dispatcher) {
        val stored = CompletableDeferred<Unit>()
        coEvery { preferences.setFlagsUnreadTitles(UnreadTitleWeight.MEDIUM) } coAnswers { stored.await() }
        val viewModel = shownViewModel()
        viewModel.selectTab(FlagTab.Red)
        val onScreen = viewModel.onScreen()

        onScreen.onUnreadTitlesChange(UnreadTitleWeight.MEDIUM)
        onScreen.onUnreadOnlyChange(true)
        viewModel.selectTab(FlagTab.Favorite)
        stored.complete(Unit)

        coVerify(exactly = 1) { preferences.setFlagsUnreadOnlyForType(FlagType.RED, true) }
        coVerify(exactly = 0) { preferences.setFlagsUnreadOnlyForType(FlagType.FAVORITE, any()) }
    }

    @Test
    fun `the values follow the picked tab and keep the global text choices`() = runTest(dispatcher) {
        perTab.value = true
        val stored = FlagsViewSettings(
            textStyle = ForumRowTextStyle.REDFACE1,
            unreadTitles = UnreadTitleWeight.MEDIUM,
        )
        every { preferences.observeFlagsViewSettings(any()) } answers {
            flowOf(stored.copy(unreadOnly = firstArg<FlagType>() == FlagType.CYAN))
        }
        val viewModel = shownViewModel()
        assertEquals(FlagTab.Cyan, viewModel.state.value.values?.tab)
        assertEquals(true, viewModel.state.value.values?.settings?.unreadOnly)

        viewModel.selectTab(FlagTab.Red)

        assertEquals(FlagTab.Red, viewModel.state.value.values?.tab)
        assertEquals(stored, viewModel.state.value.values?.settings)
    }

    @Test
    fun `nothing is shown before the stored values are read`() = runTest(dispatcher) {
        every { preferences.observeFlagsViewSettings(any()) } returns emptyFlow()

        assertNull(shownViewModel().state.value.values)
    }

    @Test
    fun `a failed write is reported until one succeeds`() = runTest(dispatcher) {
        coEvery { preferences.setFlagsMarkerBorder(true) } throws IOException("disk full")
        val viewModel = shownViewModel()

        viewModel.onScreen().onMarkerBorderChange(true)
        assertTrue(viewModel.state.value.saveFailed)

        viewModel.onScreen().onSingleLineTitleChange(true)
        assertFalse(viewModel.state.value.saveFailed)
    }

    @Test
    fun `each control writes its own preference`() = runTest(dispatcher) {
        val actions = shownViewModel().actionsFor(FlagTab.Cyan)

        actions.onMarkerStyleChange(MarkerStyle.DOT)
        actions.onMarkerBorderChange(true)
        actions.onSingleLineTitleChange(true)
        actions.onTextStyleChange(ForumRowTextStyle.REDFACE1)
        actions.onUnreadTitlesChange(UnreadTitleWeight.MEDIUM)
        actions.onCategoryBandStyleChange(CategoryBandStyle.SOFT)
        actions.onPlusLusIndicatorStyleChange(PlusLusIndicatorStyle.Eye)
        actions.onGlyphStyleChange(FlagGlyphStyle.Dot)
        actions.onShowLoadingBarChange(false)
        actions.onAvatarBorderChange(true)

        coVerify(exactly = 1) {
            preferences.setFlagsMarkerStyle(MarkerStyle.DOT)
            preferences.setFlagsMarkerBorder(true)
            preferences.setFlagsSingleLineTitle(true)
            preferences.setFlagsTextStyle(ForumRowTextStyle.REDFACE1)
            preferences.setFlagsUnreadTitles(UnreadTitleWeight.MEDIUM)
            preferences.setFlagsCategoryBandStyle(CategoryBandStyle.SOFT)
            preferences.setFlagsPlusLusIndicatorStyle(PlusLusIndicatorStyle.Eye)
            preferences.setFlagsGlyphStyle(FlagGlyphStyle.Dot)
            preferences.setFlagsShowLoadingBar(false)
            preferences.setAvatarBorder(true)
        }
    }

    /** The state is only computed while a screen collects it. */
    private fun TestScope.shownViewModel(
        writes: CoroutineScope = CoroutineScope(dispatcher),
    ): FlagsViewSettingsViewModel = FlagsViewSettingsViewModel(preferences, writes).also { viewModel ->
        backgroundScope.launch { viewModel.state.collect {} }
    }

    /** What the page builds for the tab it renders. */
    private fun FlagsViewSettingsViewModel.onScreen(): FlagsViewSettingsActions =
        actionsFor(checkNotNull(state.value.values).tab)

    /** Runs what was dispatched last first, the worst a thread pool may do. */
    private class LastFirstDispatcher : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.addLast(block)
        }

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeLast().run()
        }
    }
}

package fr.forumhfr.redface2.feature.flags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.auth.LoginError
import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshDiagnostics
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshTrigger
import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.flags.FlagLookup
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCadence
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshClock
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCategory
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshIssue
import fr.forumhfr.redface2.core.domain.flags.FlagsResult
import fr.forumhfr.redface2.core.domain.flags.FlagCategoryCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionRecorder
import fr.forumhfr.redface2.core.domain.stats.NetworkTrigger
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.domain.forum.FlagFilterBucket
import fr.forumhfr.redface2.core.domain.forum.ForumRepository
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.domain.messages.MessagesRepository
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.mpstorage.MpStorageRepository
import fr.forumhfr.redface2.core.domain.preferences.AppLauncherIcon
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostImageCorners
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.domain.preferences.SmileyPickerDecoration
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.ProxyConfig
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.domain.preferences.StartScreenPreference
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteRepository
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteSnapshot
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteTopic
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.preferences.matches
import fr.forumhfr.redface2.core.domain.upload.UploadProviderId
import fr.forumhfr.redface2.core.model.editor.EditorImageInsert
import fr.forumhfr.redface2.core.model.editor.EditorPreviewKey
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.model.editor.EditorShortcut
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Category
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.SubCategory
import fr.forumhfr.redface2.core.model.TopicListPage
import fr.forumhfr.redface2.core.model.messages.PrivateMessageListPage
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.model.mpstorage.MpStorageDocument
import fr.forumhfr.redface2.core.model.mpstorage.MpStorageFlagEntry
import fr.forumhfr.redface2.core.model.mpstorage.MpStorageResult
import fr.forumhfr.redface2.core.model.mpstorage.MpStorageWriteResult
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
class FlagsViewModelTest {

    private val start = Instant.parse("2026-06-11T12:00:00Z")
    private val fixedClock = SteppingClock(start)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `tab resubscriptions keep stale or partial snapshots behind the auto refresh preference - 984`() = runTest {
        for (incomplete in listOf(false, true)) {
            for (enabled in listOf(false, true)) {
                val snapshot = incompleteSuccess().copy(
                    issue = if (incomplete) incompleteSuccess().issue else null,
                    cachedAt = fixedClock.instant().minusSeconds(if (incomplete) 0 else 120),
                    refreshStatus = if (incomplete) FlagRefreshStatus.PARTIAL else FlagRefreshStatus.COMPLETE,
                )
                val flags = FakeFlagRepository().apply {
                    observationResults = mapOf(FlagType.CYAN to snapshot, FlagType.RED to snapshot)
                    refreshResults = observationResults
                }
                val prefs = FakeUserPreferencesRepository().apply { flagsAutoRefresh.value = enabled }
                val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags,
                    FakeForumRepository(), prefs)
                advanceUntilIdle()
                vm.maybeAutoRefresh()
                advanceUntilIdle()
                vm.selectTab(FlagTab.Red)
                advanceUntilIdle()
                vm.maybeAutoRefresh()
                advanceUntilIdle()
                vm.selectTab(FlagTab.Cyan)
                advanceUntilIdle()
                val beforeLanding = flags.refreshCalls
                vm.maybeAutoRefresh()
                advanceUntilIdle()
                assertEquals(if (enabled) listOf(FlagType.CYAN, FlagType.RED) else emptyList<FlagType>(), beforeLanding)
                assertEquals(beforeLanding, flags.refreshCalls)
            }
        }
    }

    @Test
    fun `coverage and failed status survive unread filtering of every retained row - 984`() = runTest {
        val flags = FakeFlagRepository()
        val at = Instant.parse("2026-05-03T12:00:00Z")
        val issue = FlagRefreshIssue(stickyCategories = listOf(FlagRefreshCategory(13, "Discussions")))
        val coverage = FlagCoverage(listOf(FlagCategoryCoverage(13, FlagSource.BUCKET, at, at,
            FlagFailureKind.NETWORK)))
        flags.observationResults = mapOf(FlagType.CYAN to FlagsResult.Success(
            listOf(stubFlag(1, FlagType.CYAN).copy(hasUnread = false)), coverage = coverage,
            refreshStatus = FlagRefreshStatus.FAILED, cachedAt = at,
            issue = issue,
        ))
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        advanceUntilIdle()
        val displayed = vm.flagsState.value as FlagsListUiState.Success
        assertTrue(flatTopics(displayed).isEmpty())
        assertEquals(coverage, displayed.coverage)
        assertEquals(FlagRefreshStatus.FAILED, displayed.refreshStatus)
        assertEquals(at, displayed.cachedAt)
        assertEquals(issue, displayed.refreshIssue)
        vm.refreshWarning.value?.let(vm::consumeRefreshWarning)
        assertEquals(issue, (vm.flagsState.value as FlagsListUiState.Success).refreshIssue)
    }

    @Test
    fun `incomplete observation warns once while fresh content and filters keep working - 984`() = runTest {
        val flags = FakeFlagRepository()
        val result = incompleteSuccess()
        flags.observationResults = mapOf(FlagType.CYAN to result)
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        advanceUntilIdle()
        assertEquals(1, flatTopics(vm.flagsState.value as FlagsListUiState.Success).single().topicId)
        val warning = requireNotNull(vm.refreshWarning.value)
        assertEquals(result.issue, warning.issue)
        vm.consumeRefreshWarning(warning)
        flags.emit(FlagType.CYAN, result)
        flags.emit(FlagType.CYAN, result.copy(flags = result.flags.map { it.copy(isFavorite = true) }))
        vm.setFlagsUnreadOnly(false)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        flags.emit(FlagType.CYAN, incompleteSuccess())
        advanceUntilIdle()
        assertEquals("a later fetch with the same cause must warn again", result.issue,
            requireNotNull(vm.refreshWarning.value).issue)
    }

    @Test
    fun `explicit incomplete refresh emits one warning and retry refreshes its displayed tab - 984`() = runTest {
        val flags = FakeFlagRepository().apply { refreshResults = mapOf(FlagType.CYAN to incompleteSuccess()) }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
        val warning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Cyan, warning.tab)
        assertEquals(listOf(FlagType.CYAN), warning.retryTypes)
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        assertNull("Cyan's warning must wait for Cyan", vm.refreshWarning.value)
        flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(emptyList()))
        vm.retryRefreshWarning(warning)
        advanceUntilIdle()
        assertEquals("a stale action must not refresh a hidden tab", listOf(FlagType.CYAN), flags.refreshCalls)
        vm.selectTab(FlagTab.Cyan)
        advanceUntilIdle()
        assertTrue(vm.refreshWarning.value === warning)
        vm.consumeRefreshWarning(warning)
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.retryRefreshWarning(warning)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
        assertNull(vm.refreshWarning.value)
        vm.selectTab(FlagTab.Red)
        vm.selectTab(FlagTab.Cyan)
        advanceUntilIdle()
        assertNull("an observer replay must not repeat the handled warning", vm.refreshWarning.value)
    }

    @Test
    fun `complete observation and refresh never warn - 984`() = runTest {
        val flags = FakeFlagRepository()
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `pagination issue reaches the warning - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(emptyList(),
                FlagRefreshIssue(paginationTruncated = true)))
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        advanceUntilIdle()
        assertTrue(requireNotNull(vm.refreshWarning.value).issue.paginationTruncated)
    }

    @Test
    fun `Super continues Cyan Red Favorite and emits a single batch warning - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(
                FlagType.CYAN to incompleteSuccess(),
                FlagType.RED to FlagsResult.Success(listOf(stubFlag(2, FlagType.RED))),
                FlagType.FAVORITE to FlagsResult.Success(listOf(stubFlag(3, FlagType.FAVORITE))),
            )
            refreshGate = CompletableDeferred()
        }
        val superFavorite = FakeSuperFavoriteRepository(initial = (1..3).mapTo(linkedSetOf()) {
            SuperFavoriteTopic(cat = 1, topicId = it, title = "Old $it", subcat = null)
        })
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository(),
            superFavorite = superFavorite)
        vm.refreshWarning.test {
            assertNull(awaitItem())
            vm.selectTab(FlagTab.Super)
            vm.refresh()
            advanceUntilIdle()
            assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
            expectNoEvents()
            flags.refreshGate?.complete(Unit)
            advanceUntilIdle()
            val order = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE)
            assertEquals(order, flags.refreshCalls)
            assertEquals(listOf("Topic 1", "Topic 2", "Topic 3"),
                flatTopics(vm.flagsState.value as FlagsListUiState.Success).map { it.title })
            assertFalse(vm.isRefreshing.value)
            val warning = requireNotNull(awaitItem())
            assertEquals(order, warning.retryTypes)
            assertEquals(listOf(FlagRefreshCategory(13, "Programmation")), warning.issue.stickyCategories)
            expectNoEvents()
            vm.consumeRefreshWarning(warning)
            assertNull(awaitItem())
            vm.selectTab(FlagTab.Cyan)
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `incomplete refresh cannot warn a new account or offer its old retry - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(FlagType.CYAN to incompleteSuccess())
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("old"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())
        vm.refresh()
        advanceUntilIdle()
        val oldWarning = requireNotNull(vm.refreshWarning.value)
        flags.refreshGate = CompletableDeferred()
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.isRefreshing.value)
        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
        auth.emit(AuthState.Authenticated("new"))
        advanceUntilIdle()
        flags.refreshGate?.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        vm.retryRefreshWarning(oldWarning)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
    }

    @Test
    fun `wall clock jumps do not rearm the automatic refresh window`() = runTest {
        val flags = FakeFlagRepository()
        val clock = SteppingClock(fixedClock.instant())
        val elapsed = mockk<FlagRefreshClock> {
            every { nowNanos() } answers { testScheduler.currentTime * 1_000_000L }
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"))
        val vm = viewModelWithClock(auth, flags, clock, cadence = FlagRefreshCadence(elapsed))
        vm.maybeAutoRefresh()
        advanceUntilIdle()

        clock.now = clock.now.plusSeconds(86_400)
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        assertEquals(1, flags.refreshCalls.size)

        clock.now = clock.now.minusSeconds(172_800)
        advanceTimeBy(119_000)
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        assertEquals(1, flags.refreshCalls.size)

        advanceTimeBy(1_000)
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
    }

    @Test
    fun `incomplete auto refresh keeps the two minute throttle for landings and resume - 984`() = runTest {
        val flags = FakeFlagRepository().apply { refreshResults = mapOf(FlagType.CYAN to incompleteSuccess()) }
        val clock = SteppingClock(fixedClock.instant())
        val vm = viewModelWithClock(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, clock)
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        vm.maybeAutoRefresh()
        vm.maybeAutoRefresh(FlagRefreshTrigger.RESUME)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        clock.now = clock.now.plusSeconds(119)
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        clock.now = clock.now.plusSeconds(1)
        vm.maybeAutoRefresh(FlagRefreshTrigger.RESUME)
        advanceUntilIdle()
        vm.maybeAutoRefresh()
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
    }

    @Test
    fun `a late Cyan warning waits off Red and DT without losing another tab warning - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(FlagType.CYAN to incompleteSuccess())
            refreshGate = CompletableDeferred()
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        vm.selectTab(FlagTab.Red)
        flags.refreshGate?.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        flags.emit(FlagType.RED, FlagsResult.Success(emptyList(), FlagRefreshIssue(paginationTruncated = true)))
        advanceUntilIdle()
        val redWarning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Red, redWarning.tab)
        vm.selectTab(FlagTab.Dt)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        vm.selectTab(FlagTab.Cyan)
        advanceUntilIdle()
        val cyanWarning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Cyan, cyanWarning.tab)
        assertEquals(listOf(FlagType.CYAN), cyanWarning.retryTypes)
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        assertTrue("Cyan must not replace Red's pending warning", vm.refreshWarning.value === redWarning)
    }

    @Test
    fun `a late Super warning waits for Super and retries its original batch - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(FlagType.CYAN to incompleteSuccess())
            refreshGate = CompletableDeferred()
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        vm.selectTab(FlagTab.Dt)
        flags.refreshGate?.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        val warning = requireNotNull(vm.refreshWarning.value)
        val order = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE)
        assertEquals(FlagTab.Super, warning.tab)
        assertEquals(order, warning.retryTypes)
        flags.refreshResults = order.associateWith { FlagsResult.Success(emptyList()) }
        vm.consumeRefreshWarning(warning)
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.retryRefreshWarning(warning)
        advanceUntilIdle()
        assertEquals(order + order, flags.refreshCalls)
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `a complete refresh clears an unconsumed incomplete warning - 984`() = runTest {
        val flags = FakeFlagRepository().apply { refreshResults = mapOf(FlagType.CYAN to incompleteSuccess()) }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.refreshWarning.value != null)
        flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(emptyList()))
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `a complete observation clears an unconsumed warning without waiting for its snackbar - 984`() = runTest {
        val flags = FakeFlagRepository()
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        flags.emit(FlagType.CYAN, incompleteSuccess())
        advanceUntilIdle()
        assertTrue(vm.refreshWarning.value != null)
        flags.emit(FlagType.CYAN, FlagsResult.Success(emptyList()))
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `a complete type removes only its own causes from a pending Super warning - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = mapOf(
                FlagType.CYAN to incompleteSuccess(),
                FlagType.RED to FlagsResult.Success(emptyList(), FlagRefreshIssue(paginationTruncated = true)),
            )
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        advanceUntilIdle()
        assertTrue(requireNotNull(vm.refreshWarning.value).issue.stickyCategories.isNotEmpty())
        vm.selectTab(FlagTab.Cyan)
        flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(emptyList()))
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.refresh()
        advanceUntilIdle()
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        val remaining = requireNotNull(vm.refreshWarning.value)
        assertTrue(remaining.issue.stickyCategories.isEmpty())
        assertTrue(remaining.issue.paginationTruncated)
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), remaining.retryTypes)
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        flags.emit(FlagType.RED, FlagsResult.Success(emptyList()))
        advanceUntilIdle()
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `queued manual refreshes keep each warning attached to its requesting view - 984`() = runTest {
        val flags = FakeFlagRepository().apply {
            refreshResults = FlagType.entries.associateWith {
                FlagsResult.Success(emptyList(), FlagRefreshIssue(paginationTruncated = true))
            }
            refreshGate = CompletableDeferred()
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        vm.selectTab(FlagTab.Red)
        vm.refresh()
        vm.selectTab(FlagTab.Favorite)
        vm.refresh()
        vm.selectTab(FlagTab.Super)
        vm.refresh() // Cyan is in flight, Red and Favorite are queued: attach all three to Super.
        flags.refreshGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), flags.refreshCalls)
        val superWarning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Super, superWarning.tab)
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), superWarning.retryTypes)
        vm.selectTab(FlagTab.Favorite)
        advanceUntilIdle()
        val favoriteWarning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Favorite, favoriteWarning.tab)
        assertEquals(listOf(FlagType.FAVORITE), favoriteWarning.retryTypes)
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        val redWarning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Red, redWarning.tab)
        assertEquals(listOf(FlagType.RED), redWarning.retryTypes)
        vm.selectTab(FlagTab.Cyan)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN), requireNotNull(vm.refreshWarning.value).retryTypes)
    }

    @Test
    fun `a Super pull joins in flight Cyan and aggregates both partial results before retry - 984`() = runTest {
        val cyanGate = CompletableDeferred<Unit>()
        val redGate = CompletableDeferred<Unit>()
        val flags = FakeFlagRepository().apply {
            refreshGate = cyanGate
            refreshResults = mapOf(
                FlagType.CYAN to incompleteSuccess(),
                FlagType.RED to FlagsResult.Success(emptyList(), FlagRefreshIssue(paginationTruncated = true)),
            )
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.maybeAutoRefresh()
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        flags.refreshGate = redGate
        cyanGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
        assertNull("Super waits for the entire joined request", vm.refreshWarning.value)
        redGate.complete(Unit)
        advanceUntilIdle()
        val types = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE)
        assertEquals("joining must not fetch Cyan again", types, flags.refreshCalls)
        assertFalse(vm.isRefreshing.value)
        val warning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Super, warning.tab)
        assertEquals(listOf(FlagRefreshCategory(13, "Programmation")), warning.issue.stickyCategories)
        assertTrue(warning.issue.paginationTruncated)
        assertEquals(types, warning.retryTypes)
        flags.refreshResults = types.associateWith { FlagsResult.Success(emptyList()) }
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.retryRefreshWarning(warning)
        advanceUntilIdle()
        assertEquals(types + types, flags.refreshCalls)
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `a Super pull warns and retries when only the already running Cyan is partial - 984`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val flags = FakeFlagRepository().apply {
            refreshGate = gate
            refreshResults = mapOf(FlagType.CYAN to incompleteSuccess())
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        gate.complete(Unit)
        advanceUntilIdle()
        val types = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE)
        assertEquals(types, flags.refreshCalls)
        val warning = requireNotNull(vm.refreshWarning.value)
        assertEquals(FlagTab.Super, warning.tab)
        assertEquals(listOf(FlagRefreshCategory(13, "Programmation")), warning.issue.stickyCategories)
        assertFalse(warning.issue.paginationTruncated)
        assertEquals(types, warning.retryTypes)
        flags.refreshResults = types.associateWith { FlagsResult.Success(emptyList()) }
        vm.consumeRefreshWarning(warning)
        fixedClock.now = fixedClock.now.plusSeconds(30)
        vm.retryRefreshWarning(warning)
        advanceUntilIdle()
        assertEquals(types + types, flags.refreshCalls)
        assertNull(vm.refreshWarning.value)
    }

    @Test
    fun `a complete Cyan observation during the queue cannot reappear in the Super aggregate - 984`() = runTest {
        val cyanGate = CompletableDeferred<Unit>()
        val redGate = CompletableDeferred<Unit>()
        val flags = FakeFlagRepository().apply {
            refreshGate = cyanGate
            refreshResults = mapOf(FlagType.CYAN to incompleteSuccess())
        }
        val vm = viewModel(FakeAuthRepository(AuthState.Authenticated("xaat")), flags, FakeForumRepository())
        vm.refresh()
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        flags.refreshGate = redGate
        cyanGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
        vm.selectTab(FlagTab.Cyan)
        advanceUntilIdle()
        flags.emit(FlagType.CYAN, FlagsResult.Success(emptyList()))
        advanceUntilIdle()
        redGate.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), flags.refreshCalls)
    }

    @Test
    fun `the first cache purge drops private snapshots and keeps configured server responses - 984`() = runTest {
        val flags = FakeFlagRepository()
        val old = stubFlag(1, FlagType.CYAN)
        val fresh = stubFlag(2, FlagType.CYAN)
        flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(old)))
        flags.cachedFlags = listOf(old)
        flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(listOf(fresh)))
        flags.clearSessionCache()
        assertEquals(1, flags.clearSessionCacheCallCount)
        assertTrue(flags.cachedFlags.isEmpty())
        flags.observe(FlagType.CYAN).test {
            expectNoEvents()
            flags.refresh(FlagType.CYAN)
            assertEquals(FlagsResult.Success(listOf(fresh)), awaitItem())
            assertEquals(listOf(fresh), flags.cachedFlags)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun incompleteSuccess(): FlagsResult.Success = FlagsResult.Success(
        listOf(stubFlag(1, FlagType.CYAN)),
        FlagRefreshIssue(stickyCategories = listOf(FlagRefreshCategory(13, "Programmation"))),
    )

    @Test
    fun `flagsState stays null while user is anonymous`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Anonymous, flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        // Anonymous must NOT subscribe to categories (no spurious public fetch, cf. §5).
        assertEquals(0, forum.observeCategoriesSubscriptions)
    }

    @Test
    fun `flagsState mirrors the current tab when authenticated`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            // Initial value (null) before stateIn fires.
            awaitItem()
            // FakeFlagRepository emits Loading then Success(emptyList) on subscribe.
            flags.emit(FlagType.CYAN, FlagsResult.Loading)
            assertEquals(FlagsListUiState.Loading, awaitItem())
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(1, flatTopics(success).single().topicId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flagsState keeps the list during a refresh instead of blanking to Loading (#225)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null before stateIn fires
            // Cold load: the first Loading passes through so the screen shows its initial spinner.
            flags.emit(FlagType.CYAN, FlagsResult.Loading)
            assertEquals(FlagsListUiState.Loading, awaitItem())
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            assertEquals(1, flatTopics(awaitItem() as FlagsListUiState.Success).single().topicId)

            // A swipe refresh re-broadcasts Loading: it must be SUPPRESSED so the list stays
            // anchored under the PullToRefreshBox indicator (no second centered spinner, #225).
            flags.emit(FlagType.CYAN, FlagsResult.Loading)
            // The next *visible* state is the refreshed Success — the intermediate Loading
            // never surfaces (otherwise awaitItem() here would return Loading and fail the cast).
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(2, FlagType.CYAN))))
            assertEquals(2, flatTopics(awaitItem() as FlagsListUiState.Success).single().topicId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `selectTab switches the flagsState source`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null

            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            val cyan = awaitItem() as FlagsListUiState.Success
            assertEquals(FlagType.CYAN, flatTopics(cyan).single().type)

            vm.selectTab(FlagTab.Red)
            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED))))
            val red = awaitItem() as FlagsListUiState.Success
            assertEquals(FlagType.RED, flatTopics(red).single().type)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flagsTabState never pairs a new tab with previous tab content (#742)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsTabState.test {
            val initial = awaitItem()
            assertEquals(FlagTab.Cyan, initial.tab)
            assertNull(initial.flagsState)

            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            val cyan = awaitItem()
            assertEquals(FlagTab.Cyan, cyan.tab)
            assertEquals(listOf(1), flatTopics(cyan.flagsState as FlagsListUiState.Success).map { it.topicId })

            vm.selectTab(FlagTab.Red)
            expectNoEvents()

            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED))))
            val red = awaitItem()
            assertEquals(FlagTab.Red, red.tab)
            assertEquals(listOf(2), flatTopics(red.flagsState as FlagsListUiState.Success).map { it.topicId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an empty cache flow reports failure on the selected tab instead of keeping the source`() = runTest {
        val flags = FakeFlagRepository().apply { emptyObservationType = FlagType.RED }
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flags)
        val vm = viewModel(auth, flags, FakeForumRepository())
        flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        assertEquals(FlagTab.Red, vm.flagsTabState.value.tab)
        assertTrue(vm.flagsTabState.value.flagsState is FlagsListUiState.Failure)
    }

    @Test
    fun `passive flags use the target filters and leave warnings and network to selection`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 2))
        val prefs = FakeUserPreferencesRepository(groupByCategory = false, perTabOverride = true)
        prefs.setFlagsGroupByCategoryForType(FlagType.RED, true)
        prefs.setFlagsHideReadCategoriesForType(FlagType.RED, true)
        prefs.setFlagsUnreadOnlyForType(FlagType.RED, true)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flags)
        val vm = viewModel(auth, flags, forum, prefs)
        val unread = stubFlag(2, FlagType.RED).copy(subcat = 5)
        val read = stubFlag(3, FlagType.RED).copy(cat = 2, hasUnread = false)
        val result = incompleteSuccess().copy(flags = listOf(unread, read))
        flags.emit(FlagType.RED, result)

        val preview = vm.observeFlagPreview("xaat", FlagTab.Red).first()
        val sections = (preview.flags as FlagsContent.Grouped).sections
        assertEquals(listOf(unread), sections.single().topics.map { it.flag })
        assertEquals(FlagTab.Cyan, vm.selectedTab.value)
        assertFalse(vm.recallListToTop.value)
        assertNull(vm.refreshWarning.value)
        assertTrue(flags.refreshCalls.isEmpty())
        assertEquals(0, forum.observeActiveCategoriesSubscriptions)
        assertEquals(0, forum.refreshCategoriesCalls)
        assertTrue(forum.refreshSubcategoriesCalls.isEmpty())

        // Replace the issue before the first active subscription. A passive publication would
        // otherwise survive in the hidden tab and surface when selecting it.
        flags.emit(FlagType.RED, FlagsResult.Loading)
        vm.selectTab(FlagTab.Red)
        advanceUntilIdle()
        assertNull(vm.refreshWarning.value)
        flags.emit(FlagType.RED, result)
        advanceUntilIdle()
        assertEquals(FlagTab.Red, vm.refreshWarning.value?.tab)
    }

    @Test
    fun `Super preview resolves local snapshots without an active observation or a refresh`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flags)
        val vm = viewModel(
            auth, flags, FakeForumRepository(), FakeUserPreferencesRepository(groupByCategory = false),
            superFavorite = FakeSuperFavoriteRepository(setOf(SuperFavoriteTopic(23, 5, "Pinned", null))),
        )
        val preview = vm.observeFlagPreview("xaat", FlagTab.Super).first()
        assertEquals("Pinned", (preview.flags as FlagsContent.Flat).rows.single().title)
        assertTrue(flags.findFlagCalls.isEmpty())
        assertTrue(flags.refreshCalls.isEmpty())
        assertEquals(setOf(FlagType.CYAN), flags.cacheObservations.toSet())
        assertEquals(FlagTab.Cyan, vm.selectedTab.value)
    }

    @Test
    fun `selectTab to a different tab recalls the list to the top (#106)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        assertFalse("no recall before any tab change", vm.recallListToTop.value)

        vm.selectTab(FlagTab.Red) // real transition (tap or swipe commit both route here)
        assertTrue("a real tab switch recalls the list to the top", vm.recallListToTop.value)

        vm.consumeRecallListToTop()
        assertFalse(vm.recallListToTop.value)

        // #751 — the re-tap flips Red's filter now, but it is a FILTER action, not a tab
        // transition: it must still never raise the recall (FilterFlipScrollResetEffect owns
        // the scroll on a flip).
        vm.selectTab(FlagTab.Red)
        assertFalse("re-tapping the already-selected tab must not recall", vm.recallListToTop.value)
    }

    @Test
    fun `a switch recalls once even if revalidation completes after the reader starts scrolling`() = runTest {
        val flags = FakeFlagRepository().apply { refreshGate = CompletableDeferred() }
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flags)
        val vm = viewModel(auth, flags, FakeForumRepository())
        vm.selectTab(FlagTab.Red)
        vm.onRouteLanding()
        assertTrue(vm.recallListToTop.value)
        assertEquals(listOf(FlagType.RED), flags.refreshCalls)
        vm.consumeRecallListToTop()
        flags.refreshGate?.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.isRefreshing.value)
        assertFalse(vm.recallListToTop.value)
    }

    @Test
    fun `refresh forwards to the repository for the current tab`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.selectTab(FlagTab.Favorite)
        vm.refresh()

        assertEquals(listOf(FlagType.FAVORITE), flags.refreshCalls)
        // The catalogue is refreshed by the read path, never by the flags screen (cf. §5).
        assertEquals(0, forum.refreshCategoriesCalls)
    }

    @Test
    fun `refresh toggles isRefreshing around the round-trip`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        assertEquals(false, vm.isRefreshing.value)
        vm.refresh()
        // FakeFlagRepository.refresh returns immediately, so by the time the launched
        // coroutine settles isRefreshing is back to false (UnconfinedTestDispatcher runs
        // it eagerly). The contract pinned here: it must end at false, never stuck true.
        assertEquals(false, vm.isRefreshing.value)
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        assertEquals("pull-to-refresh must never refresh the categories catalogue", 0, forum.refreshCategoriesCalls)
    }

    @Test
    fun `refresh ignores a second pull while the same tab is already refreshing`() = runTest {
        val diagnostics = DiagnosticsLog()
        val flags = FakeFlagRepository()
        val firstGate = CompletableDeferred<Unit>()
        flags.refreshGate = firstGate
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum, diagnostics = diagnostics)

        vm.refresh()
        assertTrue(vm.isRefreshing.value)
        vm.refresh()
        assertEquals(1, diagnostics.entries.value.count { it.message.contains("trigger=pull") &&
            it.message.contains("ignored=reentrance") })

        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        firstGate.complete(Unit)
        // A pull on a type already in flight is deduplicated away, not replayed.
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun `a manual pull on another tab waits for the running refresh`() = runTest {
        val flags = FakeFlagRepository()
        val cyanGate = CompletableDeferred<Unit>()
        val redGate = CompletableDeferred<Unit>()
        flags.refreshGate = cyanGate
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.refresh()
        vm.selectTab(FlagTab.Red)
        vm.refresh()

        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        assertTrue(vm.isRefreshing.value)
        flags.refreshGate = redGate
        cyanGate.complete(Unit)
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
        assertTrue("the shared indicator stays raised while Red is running", vm.isRefreshing.value)
        redGate.complete(Unit)
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun `two super pulls during Cyan give one decision per type per gesture`() = runTest {
        val flags = FakeFlagRepository()
        val cyanGate = CompletableDeferred<Unit>()
        val superGate = CompletableDeferred<Unit>()
        flags.refreshGate = cyanGate
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val actions = mutableMapOf<Pair<NetworkAction, NetworkTrigger>, Long>()
        val vm = viewModel(
            auth, flags, FakeForumRepository(),
            networkActions = NetworkActionRecorder { action, trigger, count ->
                actions.merge(action to trigger, count, Long::plus)
            },
        )

        vm.refresh()
        vm.selectTab(FlagTab.Super)
        vm.refresh()
        assertEquals(1L, actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.PULL])
        vm.refresh()
        assertEquals(4L, actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.PULL])
        assertEquals(1L, actions[NetworkAction.FLAG_REFRESH_ADMITTED to NetworkTrigger.PULL])

        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        flags.refreshGate = superGate
        cyanGate.complete(Unit)
        // CYAN was covered by the running batch: only the uncovered backing types are replayed.
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
        assertTrue(vm.isRefreshing.value)
        superGate.complete(Unit)
        assertEquals(
            listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE),
            flags.refreshCalls,
        )
        assertFalse(vm.isRefreshing.value)
        assertEquals(3L, actions[NetworkAction.FLAG_PULL to NetworkTrigger.NONE])
        assertEquals(3L, actions[NetworkAction.FLAG_REFRESH_ADMITTED to NetworkTrigger.PULL])
        assertEquals(4L, actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.PULL])
    }

    @Test
    fun `maybeAutoRefresh raises isRefreshing for the round-trip then clears it`() = runTest {
        // #603 — isRefreshing is the SINGLE loading cue (it drives the top bar; the PullToRefreshBox
        // circular indicator is hidden via indicator = {}). An auto-refresh must raise it during the
        // round-trip and clear it after, exactly like a manual refresh.
        val flags = FakeFlagRepository()
        flags.refreshGate = kotlinx.coroutines.CompletableDeferred()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.maybeAutoRefresh()
        // Suspended at the gate: the loading cue (top bar) is up.
        assertEquals(true, vm.isRefreshing.value)

        flags.refreshGate!!.complete(Unit)
        assertEquals(false, vm.isRefreshing.value)
    }

    @Test
    fun `refresh on the Super tab refreshes backing lists in order and ignores reentrant pulls`() = runTest {
        val flags = FakeFlagRepository()
        flags.refreshGate = CompletableDeferred()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val actions = mutableMapOf<Pair<NetworkAction, NetworkTrigger>, Long>()
        val recorder = NetworkActionRecorder { action, trigger, count ->
            actions.merge(action to trigger, count, Long::plus)
        }
        val vm = viewModel(auth, flags, forum, networkActions = recorder)
        advanceUntilIdle()
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        // A passive subscription supplies cached names without requesting the catalogue.
        assertEquals(2, forum.observeCategoriesSubscriptions)
        assertEquals(0, forum.observeActiveCategoriesSubscriptions)
        assertEquals("opening Super must not refresh the categories catalogue", 0, forum.refreshCategoriesCalls)
        vm.isRefreshing.test {
            assertFalse(awaitItem())

            vm.refresh()
            assertTrue(awaitItem())
            assertEquals(1L, actions[NetworkAction.FLAG_PULL to NetworkTrigger.NONE])
            assertEquals(3L, actions[NetworkAction.FLAG_REFRESH_ADMITTED to NetworkTrigger.PULL])
            vm.refresh()

            expectNoEvents()
            assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)

            flags.refreshGate!!.complete(Unit)
            assertFalse(awaitItem())
            assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), flags.refreshCalls)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, forum.observeCategoriesSubscriptions)
        assertEquals(0, forum.observeActiveCategoriesSubscriptions)
        assertEquals(0, forum.refreshCategoriesCalls)
        assertEquals(2L, actions[NetworkAction.FLAG_PULL to NetworkTrigger.NONE])
        assertEquals(3L, actions[NetworkAction.FLAG_REFRESH_ADMITTED to NetworkTrigger.PULL])
        assertEquals(3L, actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.PULL])
    }

    @Test
    fun `re-tapping the already selected Cyan tab toggles its unread-only filter`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        // CYAN defaults to unreadOnly = true (« +lus » off); re-tapping it flips it off, then on.
        assertEquals(true, vm.flagsViewSettings.value.unreadOnly)
        vm.selectTab(FlagTab.Cyan)
        assertEquals(false, vm.flagsViewSettings.value.unreadOnly)
        vm.selectTab(FlagTab.Cyan)
        assertEquals(true, vm.flagsViewSettings.value.unreadOnly)
        // Re-tap must not switch the selected tab or trigger a refetch.
        assertEquals(FlagTab.Cyan, vm.selectedTab.value)
        assertTrue("re-tap must not refetch", flags.refreshCalls.isEmpty())
    }

    @Test
    fun `selecting Cyan from another tab does not toggle the filter`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.selectTab(FlagTab.Red)
        // RED defaults to unreadOnly = false (show all).
        assertEquals(false, vm.flagsViewSettings.value.unreadOnly)

        // First tap on Cyan from RED selects it WITHOUT toggling — CYAN keeps its default (true),
        // it is not flipped off as a re-tap would do.
        vm.selectTab(FlagTab.Cyan)
        assertEquals(FlagTab.Cyan, vm.selectedTab.value)
        assertEquals(true, vm.flagsViewSettings.value.unreadOnly)
    }

    @Test
    fun `re-tapping the already selected Favorite tab toggles its unread-only filter`() = runTest {
        // #751 (thibw) — the « +lus » shortcut used to no-op outside Cyan/DT.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.selectTab(FlagTab.Favorite)
        // FAVORITE defaults to unreadOnly = false (show all); the first re-tap flips it on.
        assertEquals(false, vm.flagsViewSettings.value.unreadOnly)
        vm.selectTab(FlagTab.Favorite)
        assertEquals(true, vm.flagsViewSettings.value.unreadOnly)
        vm.selectTab(FlagTab.Favorite)
        assertEquals(false, vm.flagsViewSettings.value.unreadOnly)
        assertEquals(FlagTab.Favorite, vm.selectedTab.value)
        assertTrue("re-tap must not refetch", flags.refreshCalls.isEmpty())
    }

    @Test
    fun `flipping Favorite does not clobber Cyan's pending flip`() = runTest {
        // #751 — the optimistic shim is a per-type map: a Favorite write gated in flight must not
        // erase a concurrent Cyan pending value (the old CYAN-only shim guaranteed this by never
        // touching other types; the map must keep that isolation).
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository()
        prefs.blockUnreadOnlySetUntil = kotlinx.coroutines.CompletableDeferred()
        val vm = viewModel(auth, flags, forum, prefs)

        vm.selectTab(FlagTab.Cyan) // re-tap: CYAN true → pending false, write gated
        assertEquals(false, vm.cyanUnreadOnly.value)

        vm.selectTab(FlagTab.Favorite) // real transition
        vm.selectTab(FlagTab.Favorite) // re-tap: FAVORITE false → pending true, write gated
        assertEquals(true, vm.favoriteUnreadOnly.value)
        assertEquals("Cyan's optimistic flip must survive the Favorite write", false, vm.cyanUnreadOnly.value)

        prefs.blockUnreadOnlySetUntil!!.complete(Unit)
        assertEquals(false, vm.cyanUnreadOnly.value)
        assertEquals(true, vm.favoriteUnreadOnly.value)
    }

    @Test
    fun `rapid double re-tap on Favorite flips twice via the optimistic value`() = runTest {
        // #751 gate (Codex) — same-type equivalent of the Cyan shim test below: two rapid re-taps
        // on Favorite before either write persists must net back to the start (false → true →
        // false), proving the second tap read the optimistic map value, not the lagging store.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository()
        val vm = viewModel(auth, flags, forum, prefs)

        vm.selectTab(FlagTab.Favorite) // real transition
        prefs.blockUnreadOnlySetUntil = kotlinx.coroutines.CompletableDeferred()

        vm.selectTab(FlagTab.Favorite) // re-tap: false → write(true) gated, pending = true
        vm.selectTab(FlagTab.Favorite) // re-tap: reads optimistic true → write(false) gated
        prefs.blockUnreadOnlySetUntil!!.complete(Unit) // release both gated writes (FIFO)

        assertEquals(
            "two rapid re-taps must net back to the start, not lose the second flip",
            false,
            vm.flagsViewSettings.value.unreadOnly,
        )
    }

    @Test
    fun `rapid double re-tap on Cyan flips twice via the optimistic value`() = runTest {
        // #317 review (cf. #309 shim): a re-tap reads the RESOLVED settings (an async DataStore
        // flow). Without the optimistic [pendingCyanUnreadOnly], a second rapid re-tap before the first
        // write commits would read the SAME lagging value and lose the toggle. Gate the write so
        // both re-taps fire before either persists, then prove the value still ends at its start
        // (true → false → true) — i.e. the second tap flipped from the optimistic `false`.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository() // CYAN default unreadOnly = true
        prefs.blockUnreadOnlySetUntil = kotlinx.coroutines.CompletableDeferred()
        val vm = viewModel(auth, flags, forum, prefs)

        vm.selectTab(FlagTab.Cyan) // re-tap: true → write(false) gated, pending = false
        vm.selectTab(FlagTab.Cyan) // re-tap: reads optimistic false → write(true) gated, pending = true
        prefs.blockUnreadOnlySetUntil!!.complete(Unit) // release both gated writes (FIFO)

        assertEquals(
            "two rapid re-taps must net back to the start, not lose the second flip",
            true,
            vm.flagsViewSettings.value.unreadOnly,
        )
    }

    @Test
    fun `funnyEmptyState reflects the persisted preference`() = runTest {
        // #662 — the opt-in smiley empty state surfaces through an eager StateFlow; default is sober.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)

        val sober = viewModel(auth, flags, forum, FakeUserPreferencesRepository())
        assertFalse("default empty state is sober", sober.funnyEmptyState.value)

        val funny = viewModel(auth, flags, forum, FakeUserPreferencesRepository(funnyEmptyState = true))
        assertTrue("opt-in surfaces the funny empty state", funny.funnyEmptyState.value)
    }

    @Test
    fun `an in-flight RED write never clobbers the CYAN re-tap shim`() = runTest {
        // #317 Codex review: the optimistic shim is CYAN-scoped, so a concurrent (or late-completing)
        // RED/FAVORITE write must never touch — let alone clear — CYAN's pending flip. Gate ONLY the
        // RED write so it stays in flight while CYAN is re-tapped, then release it and assert CYAN
        // kept its flip.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository() // CYAN default unreadOnly = true
        prefs.blockUnreadOnlySetForType = FlagType.RED
        prefs.blockUnreadOnlySetUntil = kotlinx.coroutines.CompletableDeferred()
        val vm = viewModel(auth, flags, forum, prefs)

        vm.selectTab(FlagTab.Red)
        vm.setFlagsUnreadOnly(false) // RED write goes in flight (gated), must not touch the CYAN shim

        vm.selectTab(FlagTab.Cyan) // select CYAN (first tap from RED)
        vm.selectTab(FlagTab.Cyan) // re-tap CYAN → flips true → false via its own shim
        assertEquals("CYAN re-tap flips regardless of the in-flight RED write", false, vm.cyanUnreadOnly.value)

        prefs.blockUnreadOnlySetUntil!!.complete(Unit) // late RED completion
        assertEquals("late RED completion must not disturb CYAN's value", false, vm.cyanUnreadOnly.value)
    }

    // Round-2 review (PR #207): the `logout clears the private flags cache before resetting
    // auth state` test moved to `AppAccountViewModelTest`. `FlagsViewModel.logout()` is gone —
    // the global account menu (#198) now drives the logout from `AppAccountViewModel` which
    // owns the canonical `clearSessionCache → authRepository.logout` ordering.

    @Test
    fun `flagsState propagates SessionExpiredException cause to drive the reconnect CTA`() = runTest {
        // FlagsRoute renders the reconnect CTA branch when `current.cause is SessionExpiredException`.
        // A future refactor that drops the `cause` field on FlagsListUiState.Failure (e.g. flattening
        // it to a `String message`) would silently break that detection. This test pins the
        // contract: the SessionExpiredException must traverse the repository → ViewModel →
        // exposed state without being unwrapped.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val expired = SessionExpiredException("https://forum.hardware.fr/login.php")

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Failure(expired))
            val failure = awaitItem() as FlagsListUiState.Failure
            assertTrue(
                "expected SessionExpiredException to traverse the stack — got ${failure.cause::class.simpleName}",
                failure.cause is SessionExpiredException,
            )
            // #324 non-régression CTA : la session expirée doit rester classée Other (jamais
            // Network/ServerDown) pour que la branche session de FlagsRoute garde la priorité.
            assertEquals(HfrErrorKind.Other, classifyHfrError(failure.cause))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flagsState propagates an HfrServerException cause so the route can render the outage`() = runTest {
        // #324 — the drapeaux REST fetch (HfrApiClient) raises HfrServerException on a 5xx.
        // FlagsRoute classifies `Failure.cause` at render time, so the typed exception must
        // traverse repository → ViewModel → exposed state un-wrapped, like SessionExpired.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val outage = HfrServerException(code = 500, url = "https://forum.hardware.fr/webservices/rest_api.php")

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Failure(outage))
            val failure = awaitItem() as FlagsListUiState.Failure
            assertEquals(HfrErrorKind.ServerDown, classifyHfrError(failure.cause))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `CYAN tab hides read participated topics by default before grouping`() = runTest {
        // #154: « Mes sujets » should not pollute the actionable view with topics the user
        // already finished reading. The filter is applied at the ViewModel layer (not in
        // the repository) so toggling the preference reactively re-emits the filtered list
        // without re-fetching. #179: the filter happens BEFORE the category grouping, so a
        // category whose every cyan is read becomes an empty section.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null

            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.CYAN).copy(cat = 1),
                        stubFlag(2, FlagType.CYAN).copy(hasUnread = false, cat = 1),
                        stubFlag(3, FlagType.CYAN).copy(cat = 10),
                    ),
                ),
            )

            val filtered = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "expected only hasUnread=true topics under default CYAN filter",
                listOf(1, 3),
                flatTopics(filtered).map { it.topicId },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a stale flag stays visible in an unread-only category without an unread marker`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)
        val stale = stubFlag(1, FlagType.CYAN).copy(hasUnread = false, isPositionStale = true)
        val read = stubFlag(2, FlagType.CYAN).copy(cat = 10, hasUnread = false)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stale, read)))
            val row = sections(awaitItem() as FlagsListUiState.Success).single().topics.single()
            assertEquals(stale, row.flag)
            assertFalse(row.hasUnread)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsUnreadOnly false reveals read CYAN topics without refetch`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null

            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.CYAN),
                        stubFlag(2, FlagType.CYAN).copy(hasUnread = false),
                    ),
                ),
            )
            // CYAN defaults to unreadOnly = true, so the read topic (2) is filtered out at first.
            assertEquals(listOf(1), flatTopics(awaitItem() as FlagsListUiState.Success).map { it.topicId })

            vm.setFlagsUnreadOnly(false)
            // No new refresh() call — the toggle alone must re-emit the unfiltered list because
            // flagsState combines the source flow with the resolved unreadOnly value.
            val full = awaitItem() as FlagsListUiState.Success
            assertEquals(listOf(1, 2), flatTopics(full).map { it.topicId })
            assertTrue("toggle must not trigger a network refresh", flags.refreshCalls.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `RED and FAVORITE show every topic by default (unread-only off)`() = runTest {
        // #317: unreadOnly is type-aware — RED and FAVORITE default to false (show all), unlike
        // CYAN. With no toggle set, both list read and unread topics.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null

            vm.selectTab(FlagTab.Red)
            flags.emit(
                FlagType.RED,
                FlagsResult.Success(
                    listOf(
                        stubFlag(10, FlagType.RED),
                        stubFlag(11, FlagType.RED).copy(hasUnread = false),
                    ),
                ),
            )
            val red = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "RED defaults to show all (unreadOnly false)",
                listOf(10, 11),
                flatTopics(red).map { it.topicId },
            )

            vm.selectTab(FlagTab.Favorite)
            flags.emit(
                FlagType.FAVORITE,
                FlagsResult.Success(
                    listOf(
                        stubFlag(20, FlagType.FAVORITE).copy(hasUnread = false),
                        stubFlag(21, FlagType.FAVORITE),
                    ),
                ),
            )
            val favorite = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "FAVORITE defaults to show all (unreadOnly false)",
                listOf(20, 21),
                flatTopics(favorite).map { it.topicId },
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsUnreadOnly true filters RED to unread topics only`() = runTest {
        // #317: the filter now generalises to every type — toggling unreadOnly on RED keeps only
        // the topics with an unread post, per the selected tab's own value.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null

            vm.selectTab(FlagTab.Red)
            flags.emit(
                FlagType.RED,
                FlagsResult.Success(
                    listOf(
                        stubFlag(10, FlagType.RED),
                        stubFlag(11, FlagType.RED).copy(hasUnread = false),
                    ),
                ),
            )
            assertEquals(
                "RED shows all before the toggle",
                listOf(10, 11),
                flatTopics(awaitItem() as FlagsListUiState.Success).map { it.topicId },
            )

            vm.setFlagsUnreadOnly(true) // RED is selected → flips RED's per-type value.
            val filtered = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "RED now keeps only the unread topic, without a refetch",
                listOf(10),
                flatTopics(filtered).map { it.topicId },
            )
            assertTrue("toggle must not trigger a network refresh", flags.refreshCalls.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sections reflect the canonical order emitted by the forum repository`() = runTest {
        // #179: the grouped sections follow the categories order, not the flags arrival order.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10, 13))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(100, FlagType.CYAN).copy(cat = 13),
                        stubFlag(200, FlagType.CYAN).copy(cat = 1),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(listOf(1, 10, 13), sections(success).map { it.catId })
            assertEquals(listOf(200), sections(success).first { it.catId == 1 }.topics.map { it.topicId })
            assertTrue(sections(success).first { it.catId == 10 }.topics.isEmpty())
            assertEquals(listOf(100), sections(success).first { it.catId == 13 }.topics.map { it.topicId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flags arriving before categories render immediately with the hard-coded fallback order`() = runTest {
        // 10bis: cold start where Success(flags) lands before observeCategories emits — the
        // fallback order must drive the sections so no flag is lost, then the real order applies.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false) // hold categories back
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            // observeCategories has emitted nothing yet → fallback order is used.
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            val onFallback = awaitItem() as FlagsListUiState.Success
            assertEquals("fallback exposes the 19 hard-coded categories", 19, sections(onFallback).size)
            assertEquals(listOf(1), flatTopics(onFallback).map { it.topicId })

            // Real catalogue arrives with a narrower set → sections re-derive, flag kept.
            forum.emitCategories(ForumResult.Success(categories(listOf(1, 10))))
            val onReal = awaitItem() as FlagsListUiState.Success
            assertEquals(listOf(1, 10), sections(onReal).map { it.catId })
            assertEquals(listOf(1), flatTopics(onReal).map { it.topicId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `categories Loading and Failure fall back to the hard-coded order without losing flags`() = runTest {
        // 11 + 11ter: a Loading/Failure on the categories side must NOT turn a flags Success
        // into a Failure screen — the fallback order is used and the flags still render.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            forum.emitCategories(ForumResult.Loading)
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(7, FlagType.CYAN).copy(cat = 1))))
            val onLoading = awaitItem() as FlagsListUiState.Success
            assertEquals(19, sections(onLoading).size)
            assertEquals(listOf(7), flatTopics(onLoading).map { it.topicId })

            // A Failure on the categories side must NOT turn the screen into a Failure. Because
            // both Loading and Failure map to the SAME fallback Success state, stateIn dedupes
            // the identical value — so we change the FLAGS too, proving the new distinct state
            // is still a Success (fallback order, flag kept) and never a Failure.
            forum.emitCategories(ForumResult.Failure(IllegalStateException("categories down")))
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(8, FlagType.CYAN).copy(cat = 1))))
            val onFailure = awaitItem() as FlagsListUiState.Success
            assertEquals(19, sections(onFailure).size)
            assertEquals(listOf(8), flatTopics(onFailure).map { it.topicId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an empty categories Success falls back to the hard-coded order, never a blank body`() = runTest {
        // Guards the double-empty edge: zero flags AND a Success carrying an empty catalogue must
        // NOT collapse to zero sections (a fully blank body). An empty Success is treated as
        // « no catalogue yet » → FALLBACK_CATEGORY_ORDER drives the 19 known sections.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            forum.emitCategories(ForumResult.Success(emptyList()))
            // Double-empty: no flags + empty catalogue Success.
            flags.emit(FlagType.CYAN, FlagsResult.Success(emptyList()))
            val onEmptyCatalogue = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "empty Success catalogue must use the 19-category fallback, not zero sections",
                19,
                sections(onEmptyCatalogue).size,
            )
            assertTrue(
                "every fallback section is empty when there are no flags",
                sections(onEmptyCatalogue).all { it.topics.isEmpty() },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `categories are observed once for the authenticated tab and never refreshed`() = runTest {
        // 11bis: exactly one categories subscription for the active authenticated tab, and the
        // flags screen never calls refreshCategories (the read path / 24h cache owns that).
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            awaitItem()
            assertEquals("one categories subscription for the active tab", 1, forum.observeCategoriesSubscriptions)

            vm.refresh()
            assertEquals(0, forum.refreshCategoriesCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching authenticated pseudo drops the previous private list`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN))))
            awaitItem()

            auth.emit(AuthState.Authenticated("other"))

            assertNull(awaitItem())
            assertEquals(1, flags.clearSessionCacheCallCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `requestRemoveFlag moves to Confirming and confirm runs through to Success`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val flag = stubFlag(1, FlagType.CYAN)

        vm.removeFlagState.test {
            assertEquals(RemoveFlagState.Idle, awaitItem())

            vm.requestRemoveFlag(flag)
            assertEquals(RemoveFlagState.Confirming(flag, "xaat"), awaitItem())

            // Gate the repository so the Removing state is observable before it resolves.
            flags.removeFlagResult = kotlinx.coroutines.CompletableDeferred()
            vm.confirmRemoveFlag()
            assertEquals(RemoveFlagState.Removing(flag, "xaat"), awaitItem())

            flags.removeFlagResult.complete(Result.success(Unit))
            assertEquals(RemoveFlagState.Idle, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(listOf(flag), flags.removeFlagCalls)
        assertEquals(RemoveFlagEvent.Success(flag.title, "xaat"), vm.removeFlagEvent.value)
    }

    @Test
    fun `changing account closes flag confirmation and discards the old sheet action`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("Alice"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())
        val flag = stubFlag(1, FlagType.CYAN)
        vm.requestRemoveFlag(flag, "alice")
        val aliceConfirmation = vm.removeFlagState.value as RemoveFlagState.Confirming
        assertEquals(RemoveFlagState.Confirming(flag, "alice"), aliceConfirmation)

        auth.emit(AuthState.Authenticated("Bob"))
        advanceUntilIdle()
        assertEquals(RemoveFlagState.Idle, vm.removeFlagState.value)
        vm.confirmRemoveFlag(aliceConfirmation)
        vm.requestRemoveFlag(flag, "alice")
        vm.confirmRemoveFlag()
        advanceUntilIdle()

        assertEquals(0, flags.removeFlagCalls.size)
        assertNull(vm.removeFlagEvent.value)
    }

    @Test
    fun `removing a fallback super favorite only unpins locally`() = runTest {
        val flags = FakeFlagRepository()
        val fallback = stubFlag(42, FlagType.FAVORITE).copy(
            cat = 23,
            resolvedFromServer = false,
        )
        val stored = SuperFavoriteTopic(
            cat = fallback.cat,
            topicId = fallback.topicId,
            title = fallback.title,
            subcat = fallback.subcat,
        )
        val superFavorite = FakeSuperFavoriteRepository(setOf(stored))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository(), superFavorite = superFavorite)

        vm.requestRemoveFlag(fallback)
        advanceUntilIdle()

        assertEquals(
            "fallback removal must never open the server confirmation",
            RemoveFlagState.Idle,
            vm.removeFlagState.value,
        )
        assertTrue("fallback removal must never call delflag", flags.removeFlagCalls.isEmpty())
        assertFalse(superFavorite.currentTopics.any { it.matches(fallback) })
    }

    @Test
    fun `a confirmed flag removal outlives the ViewModel destroyed mid-request (#1144)`() = runTest {
        // Since #1083 the delflag GET is genuinely cancellable, so leaving the Drapeaux screen right
        // after confirming used to cut the socket with nothing to tell the user. The removal now runs
        // on the process-lifetime scope: destroying the ViewModel must not abort it.
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum, externalScope = appScope)
        val flag = stubFlag(1, FlagType.CYAN)

        flags.removeFlagResult = CompletableDeferred()
        vm.requestRemoveFlag(flag)
        vm.confirmRemoveFlag()
        advanceUntilIdle()
        assertEquals("the delflag GET is in flight", listOf(flag), flags.removeFlagCalls)
        assertTrue("and has not landed yet", flags.removeFlagCompletions.isEmpty())

        // `ViewModelStore.clear()` is the path the framework takes when the screen leaves for good:
        // it cancels `viewModelScope` and calls `onCleared()`.
        destroyViewModel(vm)
        advanceUntilIdle()

        flags.removeFlagResult.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(
            "the removal the user confirmed must still reach HFR after the screen is gone",
            listOf(flag),
            flags.removeFlagCompletions,
        )
    }

    /**
     * #1144 — destroys [target] exactly as the framework does on screen leave: `ViewModelStore.clear()`
     * is the public entry point that cancels `viewModelScope` and calls `onCleared()`.
     */
    private fun destroyViewModel(target: ViewModel) {
        val store = ViewModelStore()
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = target as T
            },
        ).get(target::class.java)
        store.clear()
    }

    @Test
    fun `cancelRemoveFlag returns to Idle without calling the repository`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)

        vm.requestRemoveFlag(stubFlag(1, FlagType.CYAN))
        vm.cancelRemoveFlag()

        assertEquals(RemoveFlagState.Idle, vm.removeFlagState.value)
        assertTrue("cancel must not call removeFlag", flags.removeFlagCalls.isEmpty())
    }

    @Test
    fun `confirmRemoveFlag failure emits a Failure event`() = runTest {
        val flags = FakeFlagRepository()
        flags.removeFlagResult = kotlinx.coroutines.CompletableDeferred(
            Result.failure(IllegalStateException("delflag refused")),
        )
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val flag = stubFlag(2, FlagType.FAVORITE)

        vm.requestRemoveFlag(flag)
        vm.confirmRemoveFlag()

        assertEquals(RemoveFlagState.Idle, vm.removeFlagState.value)
        assertEquals(RemoveFlagEvent.Failure(flag.title, "xaat"), vm.removeFlagEvent.value)
    }

    @Test
    fun `requestRemoveFlag is ignored while a removal is in flight`() = runTest {
        val flags = FakeFlagRepository()
        flags.removeFlagResult = kotlinx.coroutines.CompletableDeferred()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val firstFlag = stubFlag(1, FlagType.CYAN)

        vm.requestRemoveFlag(firstFlag)
        vm.confirmRemoveFlag() // -> Removing, suspended on the deferred

        // A second request while in flight must be a no-op (anti double-tap).
        vm.requestRemoveFlag(stubFlag(2, FlagType.CYAN))
        assertEquals(RemoveFlagState.Removing(firstFlag, "xaat"), vm.removeFlagState.value)

        flags.removeFlagResult.complete(Result.success(Unit))
    }

    @Test
    fun `consumeRemoveFlagEvent clears the one-shot event`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val flag = stubFlag(3, FlagType.RED)

        vm.requestRemoveFlag(flag)
        vm.confirmRemoveFlag()
        assertEquals(RemoveFlagEvent.Success(flag.title, "xaat"), vm.removeFlagEvent.value)

        vm.consumeRemoveFlagEvent()
        assertNull(vm.removeFlagEvent.value)
    }

    @Test
    fun `flat view preference yields a flat content preserving repository order`() = runTest {
        // #179 follow-up: the legacy flat view must keep the repository order (last reply desc),
        // NOT the category-grouped order — proven here with flags arriving cat 13 then cat 1.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 13))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(100, FlagType.CYAN).copy(cat = 13),
                        stubFlag(200, FlagType.CYAN).copy(cat = 1),
                    ),
                ),
            )
            val flat = (awaitItem() as FlagsListUiState.Success).content as FlagsContent.Flat
            assertEquals(listOf(100, 200), flat.rows.map { it.topicId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggling group-by-category pref switches content shape without a refetch`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            assertTrue((awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped)

            prefs.setGroupBy(false)
            assertTrue((awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat)
            assertTrue("a view-mode toggle must never trigger a network refresh", flags.refreshCalls.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hide-read with unread-only on RED drops categories without an unread flag`() = runTest {
        // Unread-only view on RED (explicit opt-in, off by default): the #317 filter removes the
        // read flag first, so its category (10) groups empty and hide-read drops it — keeping only
        // the one with an actionable unread. The read-showing RED default is pinned by the #825
        // regression test below.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            vm.selectTab(FlagTab.Red)
            vm.setFlagsUnreadOnly(true)
            flags.emit(
                FlagType.RED,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.RED).copy(cat = 1),
                        stubFlag(2, FlagType.RED).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(listOf(1), sections(success).map { it.catId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cyan +lus override keeps a fully-read category visible under hide-read`() = runTest {
        // The tension the user flagged: « +lus » (unreadOnly off → show read participated topics)
        // must win over « masquer les catégories sans non-lu » so the read cyans stay reachable.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            vm.setFlagsUnreadOnly(false)
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.CYAN).copy(cat = 1),
                        stubFlag(2, FlagType.CYAN).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "with +lus on, a category holding only a read cyan must survive hide-read",
                listOf(1, 10),
                sections(success).map { it.catId },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cyan without +lus under hide-read shows only categories with an unread cyan`() = runTest {
        // Without « +lus », the #154 filter removes the read cyan first, so its category becomes
        // empty and hide-read drops it — leaving only the category with an actionable unread.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.CYAN).copy(cat = 1),
                        stubFlag(2, FlagType.CYAN).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(listOf(1), sections(success).map { it.catId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `red default read-showing view keeps fully-read categories under hide-read (#825)`() = runTest {
        // #825 regression: RED shows read topics by default (« Lu (+lus) », unreadOnly off). The
        // CYAN-only override used to leak the literal hide-read filter onto this view — once every
        // red flag was read, every section was dropped and the body collapsed to empty. The « +lus »
        // override applies to every read-showing view: only truly empty categories are dropped.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            vm.selectTab(FlagTab.Red)
            flags.emit(
                FlagType.RED,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.RED).copy(hasUnread = false, cat = 1),
                        stubFlag(2, FlagType.RED).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "all-read categories must stay visible when RED shows read topics",
                listOf(1, 10),
                sections(success).map { it.catId },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `favorite default read-showing view keeps fully-read categories under hide-read (#825)`() = runTest {
        // #825 twin on FAVORITE: same read-showing default as RED, same override.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            vm.selectTab(FlagTab.Favorite)
            flags.emit(
                FlagType.FAVORITE,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.FAVORITE).copy(hasUnread = false, cat = 1),
                        stubFlag(2, FlagType.FAVORITE).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val success = awaitItem() as FlagsListUiState.Success
            assertEquals(
                "all-read categories must stay visible when FAVORITE shows read topics",
                listOf(1, 10),
                sections(success).map { it.catId },
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hide-read with no unread flag collapses the grouped sections to empty`() = runTest {
        // Codex review: when hide-read is on and NO category has a VISIBLE flag (here CYAN
        // all-read with its default unread-only filter on, so the #317 filter empties the list),
        // the grouped content must be Grouped(emptyList()). The screen renders a placeholder for
        // this state so the body never blanks (anti #229 regression); this test pins the state
        // contract the screen relies on. (Moved off RED by #825: its read-showing default no
        // longer collapses — the collapse now only happens in unread-only views.)
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1, 10))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(hideReadCategories = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(
                    listOf(
                        stubFlag(1, FlagType.CYAN).copy(hasUnread = false, cat = 1),
                        stubFlag(2, FlagType.CYAN).copy(hasUnread = false, cat = 10),
                    ),
                ),
            )
            val grouped = (awaitItem() as FlagsListUiState.Success).content as FlagsContent.Grouped
            assertTrue(
                "no unread flag survives CYAN's unread-only filter → zero sections",
                grouped.sections.isEmpty(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `per-tab override resolves a per-type flat view while another tab stays grouped`() = runTest {
        // #309: with the override on, each tab reads its own settings. Here CYAN is customised flat
        // while RED keeps the global grouped default — the resolution must be tab-scoped.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true, perTabOverride = true)
        val vm = viewModel(auth, flags, forum, prefs)
        prefs.setFlagsGroupByCategoryForType(FlagType.CYAN, false)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            assertTrue(
                "CYAN's per-type override is flat",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat,
            )

            vm.selectTab(FlagTab.Red)
            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED).copy(cat = 1))))
            assertTrue(
                "RED has no override → falls back to the global grouped default",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsGroupByCategory writes the global scope when the override is off`() = runTest {
        // Override off: the bottom-sheet write must hit the GLOBAL key, so every tab flips, not
        // just the one currently selected.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            assertTrue((awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped)

            vm.setFlagsGroupByCategory(false)
            assertTrue(
                "CYAN flips to flat after the global write",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat,
            )

            vm.selectTab(FlagTab.Red)
            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED).copy(cat = 1))))
            assertTrue(
                "RED is flat too → the write landed on the global key, not a per-type one",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsGroupByCategory writes the per-type scope when the override is on`() = runTest {
        // Override on: the write must hit only the SELECTED tab's per-type key, leaving the others
        // (and the global default) untouched.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true, perTabOverride = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            assertTrue((awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped)

            vm.setFlagsGroupByCategory(false) // CYAN selected → CYAN per-type only.
            assertTrue(
                "CYAN flips to flat via its per-type key",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat,
            )

            vm.selectTab(FlagTab.Red)
            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED).copy(cat = 1))))
            assertTrue(
                "RED stays grouped → the write did NOT touch the global default",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flagsViewSettings tracks the resolved settings of the selected tab`() = runTest {
        // The bottom sheet reads flagsViewSettings to render its switches; under the override it
        // must follow the selected tab's resolution.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true, perTabOverride = true)
        val vm = viewModel(auth, flags, forum, prefs)
        prefs.setFlagsGroupByCategoryForType(FlagType.RED, false)

        vm.flagsViewSettings.test {
            assertTrue("CYAN resolves to the global grouped default", awaitItem().groupByCategory)
            vm.selectTab(FlagTab.Red)
            assertFalse("RED resolves to its per-type flat override", awaitItem().groupByCategory)
            vm.selectTab(FlagTab.Cyan)
            assertTrue("back on CYAN, grouped again", awaitItem().groupByCategory)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `DT and Super keep the GLOBAL appearance prefs instead of resetting to the defaults (#603 audit)`() =
        runTest {
            // #603 audit regression — DT and Super carry no real FlagType, so the OLD resolution built a
            // bare FlagsViewSettings(group, hide) and let every GLOBAL appearance field fall back to its
            // data-class default. A user who picked glyph = Dot (#603/#665) and turned the loading bar OFF
            // (#728) then saw the flag glyph and the bar reappear the moment they landed on DT/Super. The
            // fix resolves the appearance fields via observeFlagsViewSettings(CYAN) and only overwrites the
            // group/hide pair + an inert unreadOnly. This pins that the globals (here: flagGlyphStyle,
            // showLoadingBar, textStyle and unreadTitles) survive, while group/hide mirror the globals and
            // unreadOnly is false.
            val flags = FakeFlagRepository()
            val forum = FakeForumRepository(catIds = listOf(1))
            val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
            // Non-default globals: glyph = Dot, loading bar OFF, flat (group off), hide-read ON.
            val prefs = FakeUserPreferencesRepository(
                groupByCategory = false,
                hideReadCategories = true,
                flagGlyphStyle = FlagGlyphStyle.Dot,
                showLoadingBar = false,
            )
            val vm = viewModel(auth, flags, forum, prefs)
            vm.setFlagsTextStyle(ForumRowTextStyle.PROMINENT_TITLES)
            vm.setFlagsUnreadTitles(UnreadTitleWeight.MEDIUM)

            // Read the RESOLVED current value after the scheduler settles rather than awaiting
            // separate Turbine emissions: DT and Super (both flagType == null) resolve to an
            // IDENTICAL FlagsViewSettings, which the StateFlow conflates — so a per-tab awaitItem for
            // Super would never arrive. The .value read is deterministic and conflation-proof.
            advanceUntilIdle()
            val cyan = vm.flagsViewSettings.value
            assertEquals(FlagGlyphStyle.Dot, cyan.flagGlyphStyle)
            assertEquals(false, cyan.showLoadingBar)
            assertEquals(ForumRowTextStyle.PROMINENT_TITLES, cyan.textStyle)
            assertEquals(UnreadTitleWeight.MEDIUM, cyan.unreadTitles)

            vm.selectTab(FlagTab.Dt)
            advanceUntilIdle()
            val dt = vm.flagsViewSettings.value
            assertEquals("DT must keep glyph = Dot, not reset to Flag", FlagGlyphStyle.Dot, dt.flagGlyphStyle)
            assertEquals("DT must keep the loading bar OFF, not reappear", false, dt.showLoadingBar)
            assertEquals(ForumRowTextStyle.PROMINENT_TITLES, dt.textStyle)
            assertEquals(UnreadTitleWeight.MEDIUM, dt.unreadTitles)
            assertFalse("DT mirrors the global flat layout", dt.groupByCategory)
            assertTrue("DT mirrors the global hide-read", dt.hideReadCategories)
            assertFalse("DT carries an inert unreadOnly (no list to filter)", dt.unreadOnly)

            vm.selectTab(FlagTab.Super)
            advanceUntilIdle()
            val sup = vm.flagsViewSettings.value
            assertEquals("Super must keep glyph = Dot", FlagGlyphStyle.Dot, sup.flagGlyphStyle)
            assertEquals("Super must keep the loading bar OFF", false, sup.showLoadingBar)
            assertEquals(ForumRowTextStyle.PROMINENT_TITLES, sup.textStyle)
            assertEquals(UnreadTitleWeight.MEDIUM, sup.unreadTitles)
            assertFalse("Super mirrors the global flat layout", sup.groupByCategory)
            assertTrue("Super mirrors the global hide-read", sup.hideReadCategories)
            assertFalse("Super carries an inert unreadOnly", sup.unreadOnly)
        }

    @Test
    fun `setFlagsHideReadCategories writes the global scope when the override is off`() = runTest {
        // hide-read routing mirror of the group-by tests; asserted via flagsViewSettings.value since
        // the cross-tab value is identical (global), which a StateFlow would dedup out of a turbine.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository()
        val vm = viewModel(auth, flags, forum, prefs)

        assertFalse(vm.flagsViewSettings.value.hideReadCategories)
        vm.setFlagsHideReadCategories(true)
        assertTrue("CYAN reflects the write", vm.flagsViewSettings.value.hideReadCategories)
        vm.selectTab(FlagTab.Red)
        assertTrue(
            "RED is on too → the write landed on the global key",
            vm.flagsViewSettings.value.hideReadCategories,
        )
    }

    @Test
    fun `setFlagsHideReadCategories writes the per-type scope when the override is on`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(perTabOverride = true)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.setFlagsHideReadCategories(true) // CYAN selected
        assertTrue("CYAN per-type hide-read on", vm.flagsViewSettings.value.hideReadCategories)
        vm.selectTab(FlagTab.Red)
        assertFalse(
            "RED untouched → global false; the write did not leak across tabs",
            vm.flagsViewSettings.value.hideReadCategories,
        )
    }

    @Test
    fun `toggle routing uses the optimistic master value before the override write persists`() = runTest {
        // #309 Codex review: routing must honour the just-flipped master even while its DataStore
        // write is still in flight. Gate the persisted master write so `perTab` never updates, then
        // assert the group write went to the PER-TYPE key (driven by the optimistic value), not the
        // global one. (Resolution/display catches up once the master persists; routing must not.)
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository() // persisted override OFF
        prefs.blockPerTabOverrideSetUntil = kotlinx.coroutines.CompletableDeferred()
        val vm = viewModel(auth, flags, forum, prefs)

        vm.setFlagsPerTabOverride(true) // optimistic ON; persisted write GATED (never commits here)
        vm.setFlagsGroupByCategory(false)

        assertTrue(
            "the group write must hit the per-type key via the optimistic master",
            prefs.lastGroupByWriteWasPerType == true,
        )
    }

    @Test
    fun `flipping the override then a toggle in sequence routes per-type`() = runTest {
        // Regression guard for the write-routing fix: the toggle write must honour the master value
        // the user just flipped (read from flagsPerTabOverride.value, consistent with the rendered
        // switch), so it routes per-type and leaves the global default (other tabs) untouched.
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(catIds = listOf(1))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = true) // override OFF initially
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem() // initial null
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 1))))
            assertTrue((awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped)

            vm.setFlagsPerTabOverride(true) // flip master…
            vm.setFlagsGroupByCategory(false) // …then immediately flip group on CYAN
            assertTrue(
                "CYAN flips to flat via its per-type key",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Flat,
            )

            vm.selectTab(FlagTab.Red)
            flags.emit(FlagType.RED, FlagsResult.Success(listOf(stubFlag(2, FlagType.RED).copy(cat = 1))))
            assertTrue(
                "RED stays grouped → the toggle honoured the just-flipped master and wrote per-type",
                (awaitItem() as FlagsListUiState.Success).content is FlagsContent.Grouped,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Builds the ViewModel with a default (grouped-on, hide-read-off) [FakeUserPreferencesRepository]
     * so the existing tests keep asserting on the grouped sections. Tests that exercise the flat
     * view or the hide-read filter pass an explicit [prefs].
     */
    // #378 — auto-refresh on landing: pref gate, auth gate, throttle window.

    @Test
    fun `maybeAutoRefresh refreshes the current tab when authenticated`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.maybeAutoRefresh()

        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
    }

    @Test
    fun `maybeAutoRefresh recalls the list to the top on a landing refresh (#546)`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.maybeAutoRefresh()
        assertTrue(vm.recallListToTop.value)

        // One-shot: consuming it disarms the signal so a recomposition / rotation cannot replay the
        // scroll with no fresh refresh behind it (Codex review #546).
        vm.consumeRecallListToTop()
        assertFalse(vm.recallListToTop.value)
    }

    @Test
    fun `a return-from-topic auto-refresh does not recall the list to the top (#546)`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val initial = clock.instant()
        val cadence = FlagRefreshCadence(FlagRefreshClock { Duration.between(initial, clock.instant()).toNanos() })
        val vm = viewModelWithClock(auth, flags, clock, cadence = cadence)

        vm.maybeAutoRefresh() // landing refresh → raises the signal
        vm.consumeRecallListToTop() // screen scrolled and consumed it
        clock.now = clock.now.plusSeconds(10)
        vm.onFlagOpened()
        vm.onRouteClosed()
        cadence.recordTopicRead("XaT", cadence.beginTopicRead())
        vm.onRouteOpened()
        vm.onRouteLanding()
        vm.onRouteResume()

        assertEquals(listOf(FlagType.CYAN, FlagType.CYAN), flags.refreshCalls)
        assertFalse(vm.recallListToTop.value)
    }

    @Test
    fun `maybeAutoRefresh honours the Settings opt-out`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository()
        prefs.flagsAutoRefresh.value = false
        val vm = viewModel(auth, flags, FakeForumRepository(), prefs)

        vm.maybeAutoRefresh()

        assertEquals(emptyList<FlagType>(), flags.refreshCalls)
    }

    @Test
    fun `maybeAutoRefresh is a no-op while anonymous`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Anonymous, flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.maybeAutoRefresh()

        assertEquals(emptyList<FlagType>(), flags.refreshCalls)
    }

    @Test
    fun `maybeAutoRefresh throttles rapid landings then allows after the window`() = runTest {
        val diagnostics = DiagnosticsLog()
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock, diagnostics)

        vm.maybeAutoRefresh()
        vm.maybeAutoRefresh() // immediate re-landing (back-and-forth) — throttled
        assertEquals(1, flags.refreshCalls.size)
        assertEquals(1, diagnostics.entries.value.count { it.message.contains("ignored=throttle") })

        clock.now = clock.now.plusSeconds(121) // past the two-minute window
        vm.maybeAutoRefresh()
        assertEquals(2, flags.refreshCalls.size)
    }

    @Test
    fun `the next Favorites landing reloads an invalidated inventory within two minutes`() = runTest {
        for (autoRefresh in listOf(true, false)) {
            val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
            val initial = clock.instant()
            val cadence = FlagRefreshCadence(FlagRefreshClock { Duration.between(initial, clock.instant()).toNanos() })
            val prefs = FakeUserPreferencesRepository()
            val flags = FakeFlagRepository().apply {
                refreshResults = mapOf(FlagType.FAVORITE to FlagsResult.Success(emptyList()))
            }
            val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
            val vm = viewModelWithClock(auth, flags, clock, cadence = cadence, prefs = prefs)
            vm.selectTab(FlagTab.Favorite)
            vm.onRouteLanding()
            assertEquals(listOf(FlagType.FAVORITE), flags.refreshCalls)

            prefs.flagsAutoRefresh.value = autoRefresh
            vm.onRouteClosed()
            clock.now = clock.now.plusSeconds(10)
            cadence.invalidateFavoriteWindow("xat")
            flags.emit(FlagType.FAVORITE, FlagsResult.NotLoaded)
            assertEquals(listOf(FlagType.FAVORITE), flags.refreshCalls)

            vm.onRouteOpened()
            vm.onRouteLanding()
            vm.onRouteResume()
            assertEquals(listOf(FlagType.FAVORITE, FlagType.FAVORITE), flags.refreshCalls)
        }
    }

    // #743 (styx42) — the throttle window is PER TAB (per FlagType), no longer shared across tabs,
    // and a landing that meets another tab's in-flight refresh is replayed instead of dropped.

    @Test
    fun `the throttle is per tab, landing on another tab inside the window still fetches it (#743)`() = runTest {
        // Bug report: relaunching the app refreshed the open tab, but switching tab right away showed
        // the new tab's cache — the single shared window swallowed its landing.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh() // Cyan lands at t0 and arms ITS window
        clock.now = clock.now.plusSeconds(2)
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh() // the screen's LaunchedEffect(selectedTab) re-fires on the switch

        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
    }

    @Test
    fun `each tab keeps its own throttle window (#743)`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh() // Cyan @ t0
        clock.now = clock.now.plusSeconds(2)
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh() // Red @ t0+2
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)

        clock.now = clock.now.plusSeconds(3) // t0+5 — back on Cyan, inside Cyan's own window
        vm.selectTab(FlagTab.Cyan)
        vm.maybeAutoRefresh()
        assertEquals(
            "Cyan's window (armed at t0) is still open",
            listOf(FlagType.CYAN, FlagType.RED),
            flags.refreshCalls,
        )

        clock.now = clock.now.plusSeconds(116) // t0+121 — Cyan’s window elapsed, Red’s (t0+2) has not
        vm.maybeAutoRefresh()
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.CYAN), flags.refreshCalls)
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh()
        assertEquals(
            "Red's window runs until t0+122",
            listOf(FlagType.CYAN, FlagType.RED, FlagType.CYAN),
            flags.refreshCalls,
        )

        clock.now = clock.now.plusSeconds(2) // t0+123 — Red's window elapsed too
        vm.maybeAutoRefresh()
        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.CYAN, FlagType.RED), flags.refreshCalls)
    }

    @Test
    fun `a manual refresh still runs within the automatic window (#743)`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh() // Cyan @ t0
        clock.now = clock.now.plusSeconds(2)
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh() // Red @ t0+2, arms Red's window
        vm.refresh() // Red is still inside the auto window.

        assertEquals(listOf(FlagType.CYAN, FlagType.RED, FlagType.RED), flags.refreshCalls)
    }

    @Test
    fun `a landing on another tab during an in-flight refresh is replayed once it settles (#743)`() = runTest {
        // Second half of the report: switching tab WHILE the first tab's fan-out is still running.
        // Refreshes stay sequential (a concurrent per-type refresh would degrade the older one through
        // the repository's sweep generation), so the Red landing waits for Cyan, then runs.
        val flags = FakeFlagRepository()
        flags.refreshGate = CompletableDeferred()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh() // Cyan landing, suspended at the gate
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh() // meets the in-flight refresh: no concurrent fan-out…
        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
        assertTrue(vm.isRefreshing.value)

        flags.refreshGate!!.complete(Unit) // …Cyan settles → the Red landing is replayed
        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
        assertFalse(vm.isRefreshing.value)
    }

    @Test
    fun `only the latest deferred landing is replayed (#743)`() = runTest {
        val flags = FakeFlagRepository()
        flags.refreshGate = CompletableDeferred()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val actions = mutableMapOf<Pair<NetworkAction, NetworkTrigger>, Long>()
        val recorder = NetworkActionRecorder { action, trigger, count ->
            actions.merge(action to trigger, count, Long::plus)
        }
        val vm = viewModel(auth, flags, FakeForumRepository(), networkActions = recorder)

        vm.maybeAutoRefresh() // Cyan, gated
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh(FlagRefreshTrigger.RESUME) // deferred: Red…
        assertNull(actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.RESUME])
        vm.selectTab(FlagTab.Favorite)
        vm.maybeAutoRefresh() // …superseded by Favori, the tab actually on screen when Cyan settles

        flags.refreshGate!!.complete(Unit)
        assertEquals(listOf(FlagType.CYAN, FlagType.FAVORITE), flags.refreshCalls)
        assertEquals(1L, actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.RESUME])
        assertEquals(1L, actions[NetworkAction.FLAG_REFRESH_ADMITTED to NetworkTrigger.TAB])
        assertNull(actions[NetworkAction.FLAG_REFRESH_IGNORED to NetworkTrigger.TAB])
    }

    @Test
    fun `a same-tab landing during an in-flight refresh stays a no-op (#743 non-regression)`() = runTest {
        // ON_RESUME + LaunchedEffect(selectedTab) double fire on the same tab: still ONE fan-out, and
        // nothing is replayed once it settles (the running refresh already covers that tab).
        val flags = FakeFlagRepository()
        flags.refreshGate = CompletableDeferred()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh()
        vm.maybeAutoRefresh()
        flags.refreshGate!!.complete(Unit)

        assertEquals(listOf(FlagType.CYAN), flags.refreshCalls)
    }

    @Test
    fun `a pull on the deferred tab supersedes its replay (#743)`() = runTest {
        // The user switches to Red during Cyan's fan-out and pulls right away: that pull IS Red's
        // fetch — the deferred landing must not add a third fan-out once Cyan settles.
        val flags = FakeFlagRepository()
        flags.refreshGate = CompletableDeferred()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val clock = SteppingClock(Instant.parse("2026-06-11T12:00:00Z"))
        val vm = viewModelWithClock(auth, flags, clock)

        vm.maybeAutoRefresh() // Cyan, gated
        vm.selectTab(FlagTab.Red)
        vm.maybeAutoRefresh() // deferred behind Cyan
        vm.refresh() // manual pull on Red (gated too)
        flags.refreshGate!!.complete(Unit)

        assertEquals(listOf(FlagType.CYAN, FlagType.RED), flags.refreshCalls)
    }

    @Test
    fun `tabUnreadFilter pairs each filter value with the tab that produced it`() = runTest {
        // #385/#421 — a tab switch must never be observable as « new tab + previous tab's
        // filter »: each emission carries the tab its unreadOnly value was resolved FOR.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("XaT"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.tabUnreadFilter.test {
            // Initial: Cyan with its type-aware default (unread-only ON).
            assertEquals(FlagTab.Cyan to true, awaitItem())
            vm.selectTab(FlagTab.Red)
            // The RED emission carries RED's own resolved default (false) — atomically.
            assertEquals(FlagTab.Red to false, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened unions inbox MultiMP rows with orphan MPStorage entries`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(
                    stubSummary(threadId = 10, isMultiRecipient = true, lastPage = 3),
                    stubSummary(threadId = 20, isMultiRecipient = false), // 1:1 MP → filtered out
                    stubSummary(threadId = 30, isMultiRecipient = true),
                ),
            ),
        )
        val mpStorage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(
                    MpStorageFlagEntry(threadId = 10, page = 7, numreponse = null, uri = null),
                    // Orphan: a known DT conversation absent from inbox page 1 → StorageOnly row.
                    MpStorageFlagEntry(threadId = 99, page = 2, numreponse = 555, uri = null),
                ),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            // Inbox MultiMP rows first (1:1 MP 20 dropped), then orphan MPStorage entries.
            assertEquals(listOf(10, 30, 99), content.items.map { it.threadId })
            // Thread 10 has an mpFlags entry → its resume page joins; 30 has none → null badge.
            assertEquals(7, content.items.first { it.threadId == 10 }.resumePage)
            assertNull(content.items.first { it.threadId == 30 }.resumePage)
            // The two inbox rows are InboxBacked, the orphan is StorageOnly carrying its resume page.
            assertTrue(content.items.first { it.threadId == 10 } is DtListItem.InboxBacked)
            val orphan = content.items.first { it.threadId == 99 } as DtListItem.StorageOnly
            assertEquals(2, orphan.resumePage)
            assertEquals(555, orphan.numreponse)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened renders the list without badges when MPStorage is NotFound`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        val mpStorage = FakeMpStorageRepository(result = MpStorageResult.NotFound)
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            assertEquals(listOf(10), content.items.map { it.threadId })
            assertNull("NotFound storage → no resume badge", content.items.single().resumePage)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened keeps the list when MPStorage read throws (best-effort)`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        // The MPStorage scan FAILS — it must never fail the conversation list.
        val mpStorage = FakeMpStorageRepository(thrown = IllegalStateException("storage scan down"))
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            assertEquals(listOf(10), content.items.map { it.threadId })
            assertNull("a failed storage read degrades to no badge", content.items.single().resumePage)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened surfaces Empty only when inbox has no MultiMP AND MPStorage has no entry`() = runTest {
        // True-empty: no inbox MultiMP and the default fake returns NotFound (no orphan) → Empty.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(stubSummary(threadId = 20, isMultiRecipient = false)),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            assertEquals(DtListUiState.Empty, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened is Content (not Empty) when inbox has no MultiMP but MPStorage has an entry`() = runTest {
        // Regression on the removed `conversations.isEmpty()` early-return: a page-1 box without any
        // MultiMP but with a known DT entry must still render that orphan (#6), never Empty.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(stubSummary(threadId = 20, isMultiRecipient = false)), // 1:1 only
            ),
        )
        val mpStorage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(MpStorageFlagEntry(threadId = 99, page = 2, numreponse = null, uri = null)),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            assertEquals(listOf(99), content.items.map { it.threadId })
            assertTrue(content.items.single() is DtListItem.StorageOnly)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened dedups a threadId present in both inbox and MPStorage to a single InboxBacked row`() =
        runTest {
            // A threadId in BOTH sources appears once, as InboxBacked (never doubled as StorageOnly),
            // carrying the joined resume badge — and the LazyColumn key (threadId) stays unique.
            val flags = FakeFlagRepository()
            val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
            val messages = FakeMessagesRepository(
                inboxResult = Result.success(
                    inboxPage(stubSummary(threadId = 10, isMultiRecipient = true)),
                ),
            )
            val mpStorage = FakeMpStorageRepository(
                result = MpStorageResult.Found(
                    mpDoc(MpStorageFlagEntry(threadId = 10, page = 4, numreponse = null, uri = null)),
                ),
            )
            val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

            vm.dtListState.test {
                assertEquals(DtListUiState.Loading, awaitItem())
                vm.onDtTabOpened()
                val content = awaitItem() as DtListUiState.Content
                assertEquals(listOf(10), content.items.map { it.threadId })
                val row = content.items.single()
                assertTrue(row is DtListItem.InboxBacked)
                assertEquals(4, row.resumePage)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `onDtTabOpened orders inbox rows first then orphans in mpFlags list order`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(
                    stubSummary(threadId = 10, isMultiRecipient = true),
                    stubSummary(threadId = 30, isMultiRecipient = true),
                ),
            ),
        )
        // mpFlags carries one inbox-backed (10) and two orphans (88, 99) in this list order.
        val mpStorage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(
                    MpStorageFlagEntry(threadId = 10, page = 1, numreponse = null, uri = null),
                    MpStorageFlagEntry(threadId = 88, page = 5, numreponse = null, uri = null),
                    MpStorageFlagEntry(threadId = 99, page = 2, numreponse = null, uri = null),
                ),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            // Inbox order (10, 30) first, then orphans in mpFlags.list order (88, 99).
            assertEquals(listOf(10, 30, 88, 99), content.items.map { it.threadId })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onDtTabOpened surfaces Error when the inbox load fails`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val expired = SessionExpiredException("https://forum.hardware.fr/login.php")
        val messages = FakeMessagesRepository(inboxResult = Result.failure(expired))
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val error = awaitItem() as DtListUiState.Error
            assertTrue(error.cause is SessionExpiredException)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `DT preview never scans and discards a previous account even before the next scan`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("Alice"), flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(stubSummary(10, true, hasUnread = true), stubSummary(11, true)),
            ),
        )
        val storage = FakeMpStorageRepository(result = MpStorageResult.NotFound)
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = storage)
        assertTrue(vm.observeFlagPreview("alice", FlagTab.Dt).first().skeleton)
        assertEquals(0, messages.getListCalls)
        assertEquals(0, storage.fetchCalls)
        vm.onDtTabOpened()
        val previous = vm.dtDisplaySnapshot.value
        val preview = vm.observeFlagPreview("alice", FlagTab.Dt).first()
        assertEquals(listOf(10), (preview.dt as DtListUiState.Content).items.map { it.threadId })
        assertEquals(DtListUiState.Loading, previous.forAccount("bob"))
        auth.emit(AuthState.Authenticated("Bob"))
        assertTrue(vm.observeFlagPreview("bob", FlagTab.Dt).first().skeleton)
        assertEquals(1, messages.getListCalls)
        assertEquals(1, storage.fetchCalls)
    }

    @Test
    fun `onDtTabOpened reuses the list it has just loaded`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        val mpStorage = FakeMpStorageRepository(result = MpStorageResult.NotFound)
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.onDtTabOpened()
        vm.onDtTabOpened() // re-selecting DT must NOT re-scan (the MPStorage scan is expensive)

        assertEquals("only one inbox scan", 1, messages.getListCalls)
        assertEquals("only one MPStorage scan", 1, mpStorage.fetchCalls)
    }

    @Test
    fun `coming back to DT reads the list again once the window has passed, without blanking it`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(10, isMultiRecipient = true, hasUnread = true))),
        )
        val storage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(MpStorageFlagEntry(threadId = 99, page = 2, numreponse = 555, uri = null)),
            ),
        )
        var now = Duration.ZERO
        val vm = viewModel(
            auth, flags, FakeForumRepository(), messages = messages, mpStorage = storage,
            refreshClock = FlagRefreshClock { now.toNanos() },
        )
        vm.onDtTabOpened()
        val loaded = vm.dtListState.value
        messages.inboxResult = Result.success(
            inboxPage(stubSummary(10, isMultiRecipient = true), stubSummary(11, isMultiRecipient = true)),
        )

        now = Duration.ofSeconds(119)
        vm.onDtTabOpened()
        assertEquals("inside the window the list is reused", 1, messages.getListCalls)

        now = Duration.ofMinutes(2)
        val gate = CompletableDeferred<Unit>()
        messages.blockInboxUntil = gate
        vm.onDtTabOpened()
        vm.onDtTabOpened()
        assertEquals("one read per arrival past the window", 2, messages.getListCalls)
        assertEquals("the rows stay on screen meanwhile", loaded, vm.dtListState.value)
        gate.complete(Unit)
        assertEquals(listOf(10, 11, 99), (vm.dtListState.value as DtListUiState.Content).items.map { it.threadId })
        assertEquals("finding the MPStorage document can cost 50 pages: once is enough", 1, storage.fetchCalls)
        vm.refreshDt()
        assertEquals("a pull reads it again", 2, storage.fetchCalls)
    }

    @Test
    fun `coming back to DT never restarts a load still running`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        val gate = CompletableDeferred<Unit>()
        messages.blockInboxUntil = gate
        var now = Duration.ZERO
        val vm = viewModel(
            auth, flags, FakeForumRepository(), messages = messages,
            refreshClock = FlagRefreshClock { now.toNanos() },
        )
        vm.onDtTabOpened()

        now = Duration.ofMinutes(3)
        vm.onDtTabOpened()
        assertEquals(1, messages.getListCalls)

        gate.complete(Unit)
        assertTrue(vm.dtListState.value is DtListUiState.Content)
    }

    @Test
    fun `a failed read on return keeps the DT list`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        var now = Duration.ZERO
        val vm = viewModel(
            auth, flags, FakeForumRepository(), messages = messages,
            refreshClock = FlagRefreshClock { now.toNanos() },
        )
        vm.onDtTabOpened()
        val loaded = vm.dtListState.value

        messages.inboxResult = Result.failure(IllegalStateException("net"))
        now = Duration.ofMinutes(2)
        vm.onDtTabOpened()

        assertEquals(2, messages.getListCalls)
        assertEquals(loaded, vm.dtListState.value)
        vm.refreshDt()
        assertTrue("a pull still reports the failure", vm.dtListState.value is DtListUiState.Error)
    }

    @Test
    fun `a pull takes over a DT read already running on return`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        var now = Duration.ZERO
        val vm = viewModel(
            auth, flags, FakeForumRepository(), messages = messages,
            refreshClock = FlagRefreshClock { now.toNanos() },
        )
        vm.onDtTabOpened()
        now = Duration.ofMinutes(2)
        val gate = CompletableDeferred<Unit>()
        messages.blockInboxUntil = gate
        messages.inboxResult = Result.failure(IllegalStateException("net"))
        vm.onDtTabOpened()
        assertFalse("a read on return shows nothing", vm.dtIsRefreshing.value)

        vm.refreshDt()
        assertTrue("the pull keeps its indicator", vm.dtIsRefreshing.value)
        gate.complete(Unit)

        assertFalse(vm.dtIsRefreshing.value)
        assertTrue("the pull keeps its error", vm.dtListState.value is DtListUiState.Error)
    }

    @Test
    fun `an account switch during a DT read on return drops its result`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        val storage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(MpStorageFlagEntry(threadId = 99, page = 2, numreponse = 555, uri = null)),
            ),
        )
        var now = Duration.ZERO
        val vm = viewModel(
            auth, flags, FakeForumRepository(), messages = messages, mpStorage = storage,
            refreshClock = FlagRefreshClock { now.toNanos() },
        )
        vm.onDtTabOpened()
        now = Duration.ofMinutes(2)
        val gate = CompletableDeferred<Unit>()
        messages.blockInboxUntil = gate
        vm.onDtTabOpened()

        auth.emit(AuthState.Authenticated("other"))
        gate.complete(Unit)
        assertEquals(DtListUiState.Loading, vm.dtListState.value)

        messages.inboxResult = Result.success(inboxPage(stubSummary(threadId = 20, isMultiRecipient = true)))
        storage.result = MpStorageResult.NotFound
        vm.onDtTabOpened()
        assertEquals(listOf(20), (vm.dtListState.value as DtListUiState.Content).items.map { it.threadId })
    }

    @Test
    fun `refreshDt re-runs the scan even after a successful load`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.onDtTabOpened()
        vm.refreshDt()

        assertEquals("explicit refresh bypasses the reuse guard", 2, messages.getListCalls)
    }

    @Test
    fun `a failed inbox load can be retried via onDtTabOpened`() = runTest {
        // The inbox is the list's only hard source: an Error resets the guard so a retry re-runs.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(inboxResult = Result.failure(IllegalStateException("net")))
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.onDtTabOpened()
        advanceUntilIdle()
        assertTrue(vm.dtListState.value is DtListUiState.Error)

        messages.inboxResult =
            Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true)))
        vm.onDtTabOpened() // guard was reset by the failure → retry re-runs
        advanceUntilIdle()
        val content = vm.dtListState.value as DtListUiState.Content
        assertEquals(listOf(10), content.items.map { it.threadId })
        assertEquals(2, messages.getListCalls)
    }

    @Test
    fun `switching authenticated pseudo resets the DT list back to Loading`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        // flagsState is an Eagerly stateIn, so clearFlagsCacheIfSessionChanged already observes the
        // auth emissions without an explicit collector here.
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            assertTrue(awaitItem() is DtListUiState.Content)

            auth.emit(AuthState.Authenticated("other")) // account switch must drop the list
            assertEquals(DtListUiState.Loading, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a DT fetch in flight when the account switches never publishes the previous account's list`() = runTest {
        // #6 Codex review (BLOCKING — stale write): a loadDt mid-flight when resetDtState fires (logout
        // / account switch) must NOT republish the previous account's MultiMP into the new session.
        // resetDtState cancels the fetch and bumps the generation, so the in-flight load is dropped and
        // the state stays at the post-switch Loading.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
        )
        messages.blockInboxUntil = kotlinx.coroutines.CompletableDeferred()
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened() // fetch starts but suspends on the gated inbox load (in flight)

            auth.emit(AuthState.Authenticated("other")) // account switch → resetDtState cancels it
            // resetDtState republishes Loading; the value is identical to the seed so the StateFlow
            // dedupes it — no new emission, the state is still Loading.

            messages.blockInboxUntil!!.complete(Unit) // release the now-cancelled previous-account load
            advanceUntilIdle()

            // The stale (xaat) list must never surface: the only state remains Loading.
            assertEquals(DtListUiState.Loading, vm.dtListState.value)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `two rapid refreshDt are latest-wins so the stale earlier result never overwrites the recent one`() =
        runTest {
            // #6 Codex review (concurrent refreshDt): a second refreshDt cancels the first's job and
            // out-generations it, so an earlier in-flight scan can never overwrite the newer result.
            val flags = FakeFlagRepository()
            val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
            val messages = FakeMessagesRepository(
                inboxResult = Result.success(inboxPage(stubSummary(threadId = 10, isMultiRecipient = true))),
            )
            messages.blockInboxUntil = kotlinx.coroutines.CompletableDeferred()
            val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

            vm.refreshDt() // first scan, suspended on the gated inbox load (would yield thread 10)
            messages.inboxResult =
                Result.success(inboxPage(stubSummary(threadId = 99, isMultiRecipient = true)))
            vm.refreshDt() // second scan cancels the first and out-generations it

            messages.blockInboxUntil!!.complete(Unit) // release both; the cancelled first must not win
            advanceUntilIdle()

            val content = vm.dtListState.value as DtListUiState.Content
            assertEquals(
                "the latest refreshDt wins; the cancelled earlier scan's result is dropped",
                listOf(99),
                content.items.map { it.threadId },
            )
        }

    @Test
    fun `the DT list only scans inbox page 1 even when the inbox spans multiple pages`() = runTest {
        // #6 MVP scope: a multi-page sweep is deliberately DEFERRED (it would multiply the cost of the
        // expensive MPStorage scan). Even with totalPages > 1, only page 1 (the most recent
        // conversations) is read, and the list reflects only that page — documented behaviour, the
        // empty-state copy assumes « recent page » semantics.
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                PrivateMessageListPage(
                    page = 1,
                    totalPages = 4, // the inbox spans several pages…
                    items = listOf(stubSummary(threadId = 10, isMultiRecipient = true)),
                ),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtListState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            val content = awaitItem() as DtListUiState.Content
            // …yet only page 1 is reflected; no further page is scanned (multi-page deferred).
            assertEquals(listOf(10), content.items.map { it.threadId })
            assertEquals("only inbox page 1 is ever requested", listOf(1), messages.requestedPages)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // #546 directive XaTriX — DT « non-lus par défaut » + re-tap toggle (« +lus ») + pull-to-refresh.

    @Test
    fun `dtUnreadOnly defaults to true`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        assertTrue("DT opens on the unread subset by default", vm.dtUnreadOnly.value)
    }

    @Test
    fun `re-tapping the already selected DT tab toggles its unread-only filter`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.selectTab(FlagTab.Dt) // first tap from Cyan: just select, no toggle
        assertEquals(FlagTab.Dt, vm.selectedTab.value)
        assertTrue("a plain selection must not toggle the filter", vm.dtUnreadOnly.value)
        // That first tap was a real Cyan→DT switch, which legitimately raised the « recall to top »
        // signal (#106/#546). Consume it so the assertion below proves the RE-TAPS don't raise it.
        vm.consumeRecallListToTop()

        vm.selectTab(FlagTab.Dt) // re-tap: true → false (« +lus » shown)
        assertFalse(vm.dtUnreadOnly.value)
        vm.selectTab(FlagTab.Dt) // re-tap: false → true
        assertTrue(vm.dtUnreadOnly.value)
        // The re-tap must not move the selected tab nor recall the list to the top (like Cyan).
        assertEquals(FlagTab.Dt, vm.selectedTab.value)
        assertFalse("DT re-tap must not recall the list to the top", vm.recallListToTop.value)
    }

    @Test
    fun `selecting DT from another tab does not toggle the filter`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        vm.selectTab(FlagTab.Red)
        vm.selectTab(FlagTab.Dt) // first tap onto DT: selects, keeps the default unread-only
        assertEquals(FlagTab.Dt, vm.selectedTab.value)
        assertTrue(vm.dtUnreadOnly.value)
    }

    @Test
    fun `dtShowsRead mirrors DT selected and unread filter off`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, FakeForumRepository())

        assertFalse("Cyan selected, no suffix", vm.dtShowsRead.value)
        vm.selectTab(FlagTab.Dt)
        assertFalse("DT selected but unread-only on → no « +lus »", vm.dtShowsRead.value)
        vm.selectTab(FlagTab.Dt) // re-tap → +lus
        assertTrue("DT selected with read shown → « +lus »", vm.dtShowsRead.value)
    }

    @Test
    fun `dtDisplayState keeps only unread inbox rows by default and excludes orphans and read rows`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(
                    stubSummary(threadId = 10, isMultiRecipient = true, hasUnread = true),
                    stubSummary(threadId = 20, isMultiRecipient = true, hasUnread = false),
                ),
            ),
        )
        // An orphan storage-only entry (state unknown) must be excluded by the unread filter.
        val mpStorage = FakeMpStorageRepository(
            result = MpStorageResult.Found(
                mpDoc(MpStorageFlagEntry(threadId = 99, page = 2, numreponse = null, uri = null)),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages, mpStorage = mpStorage)

        vm.onDtTabOpened()
        advanceUntilIdle()
        // Default unread-only keeps only the unread inbox row (10); the read row (20) and the
        // storage-only orphan (99, read state unknown) are excluded.
        assertEquals(
            listOf(10),
            (vm.dtDisplayState.value as DtListUiState.Content).items.map { it.threadId },
        )
        // The raw union still carries all three (10 + 20 + orphan 99).
        assertEquals(
            listOf(10, 20, 99),
            (vm.dtListState.value as DtListUiState.Content).items.map { it.threadId },
        )

        // Reveal « +lus »: switch onto DT (a plain selection, no toggle) then re-tap to turn the
        // unread filter OFF — the full union is then displayed.
        vm.selectTab(FlagTab.Dt)
        vm.selectTab(FlagTab.Dt)
        advanceUntilIdle()
        assertFalse(vm.dtUnreadOnly.value)
        assertEquals(
            listOf(10, 20, 99),
            (vm.dtDisplayState.value as DtListUiState.Content).items.map { it.threadId },
        )
    }

    @Test
    fun `dtDisplayState is NoUnread when the union is non-empty but nothing is unread`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(stubSummary(threadId = 10, isMultiRecipient = true, hasUnread = false)),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtDisplayState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            // Union is non-empty (one read conversation) but the unread filter hides it → NoUnread,
            // distinct from Empty (which means no conversation at all).
            assertEquals(DtListUiState.NoUnread, awaitItem())
            assertTrue("the raw union still holds the read conversation", vm.dtListState.value is DtListUiState.Content)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `dtDisplayState stays Empty (not NoUnread) when there is no conversation at all`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(inboxPage(stubSummary(threadId = 20, isMultiRecipient = false))),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.dtDisplayState.test {
            assertEquals(DtListUiState.Loading, awaitItem())
            vm.onDtTabOpened()
            assertEquals(DtListUiState.Empty, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refreshDt toggles dtIsRefreshing around the round-trip without blanking the content to Loading`() =
        runTest {
            val flags = FakeFlagRepository()
            val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
            val messages = FakeMessagesRepository(
                inboxResult = Result.success(
                    inboxPage(stubSummary(threadId = 10, isMultiRecipient = true, hasUnread = true)),
                ),
            )
            messages.blockInboxUntil = kotlinx.coroutines.CompletableDeferred()
            val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

            // Cold open first (ungated), so there is content to keep during the refresh.
            messages.blockInboxUntil!!.complete(Unit)
            vm.onDtTabOpened()
            assertTrue(vm.dtListState.value is DtListUiState.Content)

            // Now gate the refresh round-trip so the in-flight indicator is observable.
            messages.blockInboxUntil = kotlinx.coroutines.CompletableDeferred()
            vm.refreshDt()
            assertTrue("dtIsRefreshing rises during the refresh", vm.dtIsRefreshing.value)
            assertTrue(
                "the content must NOT blank to Loading during a refresh (#225 pattern)",
                vm.dtListState.value is DtListUiState.Content,
            )

            messages.blockInboxUntil!!.complete(Unit)
            advanceUntilIdle()
            assertFalse("dtIsRefreshing falls after the round-trip", vm.dtIsRefreshing.value)
            assertTrue(vm.dtListState.value is DtListUiState.Content)
        }

    @Test
    fun `account switch keeps the DT unread filter but clears the refresh indicator`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val messages = FakeMessagesRepository(
            inboxResult = Result.success(
                inboxPage(stubSummary(threadId = 10, isMultiRecipient = true, hasUnread = true)),
            ),
        )
        val vm = viewModel(auth, flags, FakeForumRepository(), messages = messages)

        vm.selectTab(FlagTab.Dt)
        vm.selectTab(FlagTab.Dt) // re-tap → +lus (unread filter off)
        assertFalse(vm.dtUnreadOnly.value)

        auth.emit(AuthState.Authenticated("other")) // account switch → resetDtState

        assertEquals(DtListUiState.Loading, vm.dtListState.value)
        assertFalse("the refresh indicator is reset on account switch", vm.dtIsRefreshing.value)
        assertFalse("the « +lus » display preference survives the account switch", vm.dtUnreadOnly.value)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Badge regression (beta) — DT row unread-on-open reported to the host
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `dtRowWasUnread reports the inbox-backed conversation unread state for the badge`() {
        // The DT-open handler never fed unreadOnOpenThreadIds, so the MP badge never decremented when a
        // MultiMP was read via the DT tab. dtRowWasUnread is the value DtRow now passes to onOpenMultiMp;
        // for an inbox-backed row it MUST mirror the conversation's live hasUnread (like onOpenThread).
        val unread = DtListItem.InboxBacked(
            conversation = stubSummary(threadId = 1, isMultiRecipient = true, hasUnread = true),
            resumePage = null,
        )
        val read = DtListItem.InboxBacked(
            conversation = stubSummary(threadId = 2, isMultiRecipient = true, hasUnread = false),
            resumePage = 3,
        )
        assertTrue("an unread inbox-backed DT row must report wasUnread = true", dtRowWasUnread(unread))
        assertFalse("a read inbox-backed DT row must report wasUnread = false", dtRowWasUnread(read))
    }

    @Test
    fun `dtRowWasUnread reports false for a storage-only orphan whose read state is unknown`() {
        // An orphan off inbox PAGE 1 has no known read/unread state, so the badge must never be
        // speculatively decremented for it: wasUnread = false.
        val orphan = DtListItem.StorageOnly(threadId = 9, resumePage = 4, numreponse = null)
        assertFalse("a storage-only DT row must report wasUnread = false", dtRowWasUnread(orphan))
    }

    private fun stubSummary(
        threadId: Int,
        isMultiRecipient: Boolean,
        hasUnread: Boolean = false,
        lastPage: Int = 1,
    ): PrivateMessageSummary = PrivateMessageSummary(
        threadId = threadId,
        correspondent = if (isMultiRecipient) "" else "someone",
        subject = "Conversation $threadId",
        date = Instant.parse("2026-06-18T12:00:00Z"),
        hasUnread = hasUnread,
        isMultiRecipient = isMultiRecipient,
        lastPage = lastPage,
    )

    private fun inboxPage(vararg items: PrivateMessageSummary): PrivateMessageListPage =
        PrivateMessageListPage(page = 1, totalPages = 1, items = items.toList())

    private fun mpDoc(vararg entries: MpStorageFlagEntry): MpStorageDocument =
        MpStorageDocument(sourceName = "DTCloud", mpFlags = entries.toList(), rawEnvelope = "{}")

    /** Mutable [Clock] for the #378 throttle tests — `now` is advanced by hand. */
    private class SteppingClock(start: Instant) : Clock() {
        var now: Instant = start
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    @Test
    fun `toggleSuperFavorite adds then removes the topic in the local store`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(auth, flags, forum)
        val flag = stubFlag(42, FlagType.CYAN)

        vm.toggleSuperFavorite(flag)
        advanceUntilIdle()
        assertTrue(vm.superFavorites.value?.topics.orEmpty().any { it.matches(flag) })

        vm.toggleSuperFavorite(flag)
        advanceUntilIdle()
        assertFalse(vm.superFavorites.value?.topics.orEmpty().any { it.matches(flag) })
    }

    @Test
    fun `Super never displays Alice pins while Bob read is suspended`() = runTest {
        val flags = FakeFlagRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("Alice"), flagRepository = flags)
        val alice = SuperFavoriteTopic(23, 1, "Alice private title", null)
        val bob = SuperFavoriteTopic(23, 2, "Bob private title", null)
        val bobReadStarted = CompletableDeferred<Unit>()
        val releaseBobRead = CompletableDeferred<Unit>()
        val favorites = mockk<SuperFavoriteRepository> {
            every { observeSuperFavorites() } returns flow {
                emit(SuperFavoriteSnapshot("alice", setOf(alice)))
                auth.observeAuthState().first { it == AuthState.Authenticated("Bob") }
                bobReadStarted.complete(Unit)
                releaseBobRead.await()
                emit(SuperFavoriteSnapshot("bob", setOf(bob)))
            }
        }
        val vm = viewModel(auth, flags, FakeForumRepository(), superFavorite = favorites)
        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()
        val aliceState = vm.flagsTabState.value.forAccount("alice")?.flagsState as FlagsListUiState.Success
        assertEquals(listOf(alice.title), flatTopics(aliceState).map { it.title })

        val observed = mutableListOf<FlagsTabListUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.flagsTabState.collect { observed += it }
        }
        auth.emit(AuthState.Authenticated("Bob"))
        runCurrent()
        assertTrue(bobReadStarted.isCompleted)
        assertNull(vm.flagsTabState.value.forAccount("bob")?.flagsState)

        releaseBobRead.complete(Unit)
        runCurrent()
        val bobRenders = observed.mapNotNull { it.forAccount("bob") }
        val firstBob = bobRenders.first().flagsState as FlagsListUiState.Success
        assertEquals(listOf(bob.title), flatTopics(firstBob).map { it.title })
        assertEquals(FlagTab.Super, vm.flagsTabState.value.tab)
    }

    @Test
    fun `Super tab enriches live flags and keeps stable snapshot fallbacks (#737)`() = runTest {
        val flags = FakeFlagRepository()
        val liveExact = stubFlag(2, FlagType.CYAN).copy(cat = 23, title = "Live exact")
        val cachedLegacy = stubFlag(3, FlagType.RED).copy(cat = 10, title = "Cached legacy")
        val favorites = setOf(
            SuperFavoriteTopic(cat = null, topicId = 99, title = null, subcat = null),
            SuperFavoriteTopic(cat = 23, topicId = 4, title = "Snapshot only", subcat = 550),
            SuperFavoriteTopic(cat = null, topicId = 3, title = null, subcat = null),
            SuperFavoriteTopic(cat = 23, topicId = 2, title = "Old title", subcat = null),
        )
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(
            auth,
            flags,
            forum,
            // Flat content: these tests inspect rows, not the default category sections.
            prefs = FakeUserPreferencesRepository(groupByCategory = false),
            superFavorite = FakeSuperFavoriteRepository(favorites),
        )
        flags.cachedFlags = listOf(liveExact, cachedLegacy)

        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()

        val success = vm.flagsTabState.value.flagsState as FlagsListUiState.Success
        val rows = (success.content as FlagsContent.Flat).rows
        assertEquals(FlagTab.Super, vm.flagsTabState.value.tab)
        assertEquals(listOf("Live exact", "Snapshot only", "Cached legacy", "Sujet #99"), rows.map { it.title })
        assertTrue(flags.findFlagCalls.isEmpty())
        assertEquals(listOf(23 to 2, 23 to 4), flags.findCachedFlagByKeyCalls)
        assertEquals(listOf(3, 99), flags.findCachedFlagCalls)
    }

    @Test
    fun `Super tab drops a legacy orphan when an exact keyed favorite exists (#737)`() = runTest {
        val favorite = SuperFavoriteTopic(cat = 23, topicId = 42, title = "Exact", subcat = null)
        val legacyDuplicate = SuperFavoriteTopic(cat = null, topicId = 42, title = null, subcat = null)
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val vm = viewModel(
            auth,
            flags,
            forum,
            // Flat content: these tests inspect rows, not the default category sections.
            prefs = FakeUserPreferencesRepository(groupByCategory = false),
            superFavorite = FakeSuperFavoriteRepository(setOf(legacyDuplicate, favorite)),
        )

        vm.selectTab(FlagTab.Super)
        advanceUntilIdle()

        val success = vm.flagsTabState.value.flagsState as FlagsListUiState.Success
        val rows = (success.content as FlagsContent.Flat).rows
        assertEquals(listOf(42), rows.map { it.topicId })
        assertEquals("Exact", rows.single().title)
    }

    @Test
    fun `flag rows resolve subcategory names from visible cached categories without refreshing (#741)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        forum.seedCachedSubcategories(23, listOf(SubCategory(id = 550, name = "Android", parentCategoryId = 23)))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem()
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 23, subcat = 550))),
            )
            val success = awaitItem() as FlagsListUiState.Success
            val row = ((success.content as FlagsContent.Flat).rows).single()
            assertEquals("Android", row.subcatName)
            assertEquals(listOf(23), forum.observeCachedSubcategoriesCalls)
            assertTrue(forum.refreshSubcategoriesCalls.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `subcategory names reuse the cache and refresh only on an admitted arrival`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)
        val rowFlag = stubFlag(1, FlagType.CYAN).copy(cat = 23, subcat = 550)

        vm.flagsState.test {
            awaitItem()
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(rowFlag)))
            val cold = awaitItem() as FlagsListUiState.Success
            assertNull((cold.content as FlagsContent.Flat).rows.single().subcatName)
            assertTrue(forum.refreshSubcategoriesCalls.isEmpty())
            flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(listOf(rowFlag)))
            vm.onRouteLanding()
            assertEquals(listOf(23), forum.refreshSubcategoriesCalls)

            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(rowFlag.copy(title = "Topic 1 bis"))))
            awaitItem()
            assertEquals(listOf(23), forum.refreshSubcategoriesCalls)

            forum.seedCachedSubcategories(23, listOf(SubCategory(id = 550, name = "Android", parentCategoryId = 23)))
            val warmed = awaitItem() as FlagsListUiState.Success
            assertEquals("Android", (warmed.content as FlagsContent.Flat).rows.single().subcatName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flag rows without subcat do not subscribe to subcategory caches (#741)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem()
            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 23))))
            val success = awaitItem() as FlagsListUiState.Success
            val row = (success.content as FlagsContent.Flat).rows.single()
            assertNull(row.subcatName)
            assertTrue(forum.observeCachedSubcategoriesCalls.isEmpty())
            assertTrue(forum.refreshSubcategoriesCalls.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `flag rows keep a null subcategory name when the visible cat cache is cold (#741)`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)

        vm.flagsState.test {
            awaitItem()
            flags.emit(
                FlagType.CYAN,
                FlagsResult.Success(listOf(stubFlag(1, FlagType.CYAN).copy(cat = 23, subcat = 550))),
            )
            val success = awaitItem() as FlagsListUiState.Success
            val row = (success.content as FlagsContent.Flat).rows.single()
            assertNull(row.subcatName)
            assertEquals(listOf(23), forum.observeCachedSubcategoriesCalls)
            assertTrue(forum.refreshSubcategoriesCalls.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed subcategory fetch can be retried on the next eligible arrival`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository(autoEmit = false)
        forum.refreshSubcategoriesResult = ForumResult.Failure(IllegalStateException("network down"))
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val prefs = FakeUserPreferencesRepository(groupByCategory = false)
        val vm = viewModel(auth, flags, forum, prefs)
        val rowFlag = stubFlag(1, FlagType.CYAN).copy(cat = 23, subcat = 550)
        flags.refreshResults = mapOf(FlagType.CYAN to FlagsResult.Success(listOf(rowFlag)))

        vm.flagsState.test {
            awaitItem()
            vm.onRouteLanding()
            awaitItem()
            assertEquals(listOf(23), forum.refreshSubcategoriesCalls)

            flags.emit(FlagType.CYAN, FlagsResult.Success(listOf(rowFlag.copy(title = "Topic changed"))))
            awaitItem()
            assertEquals(listOf(23), forum.refreshSubcategoriesCalls)

            fixedClock.now = fixedClock.now.plusSeconds(121)
            vm.onRouteOpened(fromTabSwitch = true)
            vm.onRouteLanding()
            assertEquals(listOf(23, 23), forum.refreshSubcategoriesCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggleSuperFavorite before hydration uses the repository current value`() = runTest {
        val flags = FakeFlagRepository()
        val forum = FakeForumRepository()
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"), flagRepository = flags)
        val flag = stubFlag(42, FlagType.CYAN)
        val storedFavorite = SuperFavoriteTopic(
            cat = flag.cat,
            topicId = flag.topicId,
            title = flag.title,
            subcat = flag.subcat,
        )
        val superFavorite = FakeSuperFavoriteRepository(
            initial = setOf(storedFavorite),
            observedInitial = emptySet(),
        )
        val vm = viewModel(auth, flags, forum, superFavorite = superFavorite)

        assertFalse(vm.superFavorites.value?.topics.orEmpty().any { it.matches(flag) })
        vm.toggleSuperFavorite(flag)
        advanceUntilIdle()

        assertFalse(superFavorite.currentTopics.any { it.matches(flag) })
        assertFalse(vm.superFavorites.value?.topics.orEmpty().any { it.matches(flag) })
    }

    @Suppress("LongParameterList") // test fake-builder: each repo fake is an independent collaborator
    private fun viewModel(
        auth: FakeAuthRepository,
        flags: FakeFlagRepository,
        forum: FakeForumRepository,
        prefs: FakeUserPreferencesRepository = FakeUserPreferencesRepository(),
        messages: FakeMessagesRepository = FakeMessagesRepository(),
        mpStorage: FakeMpStorageRepository = FakeMpStorageRepository(),
        superFavorite: SuperFavoriteRepository = FakeSuperFavoriteRepository(),
        // #1144 — stands in for the @ApplicationScope singleton; never cancelled by the tests, like
        // the process-lifetime scope it mirrors.
        externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher()),
        diagnostics: DiagnosticsLog = DiagnosticsLog(),
        networkActions: NetworkActionRecorder = NetworkActionRecorder.None,
        refreshClock: FlagRefreshClock = FlagRefreshClock { Duration.between(start, fixedClock.instant()).toNanos() },
    ): FlagsViewModel =
        FlagsViewModel(
            authRepository = auth,
            flagRepository = flags,
            forumRepository = forum,
            userPreferencesRepository = prefs,
            superFavoriteRepository = superFavorite,
            superFavoriteListMapper = SuperFavoriteListMapper(flags, forum, prefs),
            messagesRepository = messages,
            mpStorageRepository = mpStorage,
            refreshCadence = FlagRefreshCadence(refreshClock),
            flagTopicReturn = FlagTopicReturn(),
            externalScope = externalScope,
            refreshDiagnostics = FlagRefreshDiagnostics(diagnostics, networkActions = networkActions),
            networkActions = networkActions,
        ).also { it.onRouteOpened() }

    /** Builds a ViewModel with a custom [clock] for the #378 throttle tests; everything else is a
     * fresh default fake. */
    @Suppress("LongParameterList") // Every collaborator but the first three has a default.
    private fun viewModelWithClock(
        auth: FakeAuthRepository,
        flags: FakeFlagRepository,
        clock: Clock,
        diagnostics: DiagnosticsLog = DiagnosticsLog(),
        cadence: FlagRefreshCadence? = null,
        prefs: FakeUserPreferencesRepository = FakeUserPreferencesRepository(),
    ): FlagsViewModel {
        val forum = FakeForumRepository()
        val initial = clock.instant()
        return FlagsViewModel(
            authRepository = auth,
            flagRepository = flags,
            forumRepository = forum,
            userPreferencesRepository = prefs,
            superFavoriteRepository = FakeSuperFavoriteRepository(),
            superFavoriteListMapper = SuperFavoriteListMapper(flags, forum, prefs),
            messagesRepository = FakeMessagesRepository(),
            mpStorageRepository = FakeMpStorageRepository(),
            refreshCadence = cadence ?: FlagRefreshCadence(FlagRefreshClock {
                Duration.between(initial, clock.instant()).toNanos()
            }),
            flagTopicReturn = FlagTopicReturn(),
            externalScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher()),
            refreshDiagnostics = FlagRefreshDiagnostics(diagnostics),
        ).also { it.onRouteOpened() }
    }

    /** In-memory [SuperFavoriteRepository] (#603 PR5) — the local super-favorite set. */
    private class FakeSuperFavoriteRepository(
        initial: Set<SuperFavoriteTopic> = emptySet(),
        observedInitial: Set<SuperFavoriteTopic> = initial,
    ) : SuperFavoriteRepository {
        private var storedTopics: Set<SuperFavoriteTopic> = initial
        private val topics = MutableStateFlow(observedInitial)
        val currentTopics: Set<SuperFavoriteTopic> get() = storedTopics
        override fun observeSuperFavorites(): Flow<SuperFavoriteSnapshot> =
            topics.map { SuperFavoriteSnapshot("xaat", it) }

        override suspend fun setSuperFavorite(flag: Flag, enabled: Boolean, expectedAccount: String?) {
            val withoutFlag = storedTopics.filterNot { it.matches(flag) }.toSet()
            storedTopics = if (enabled) {
                withoutFlag + SuperFavoriteTopic(
                    cat = flag.cat,
                    topicId = flag.topicId,
                    title = flag.title,
                    subcat = flag.subcat,
                )
            } else {
                withoutFlag
            }
            topics.value = storedTopics
        }

        override suspend fun toggleSuperFavorite(flag: Flag, expectedAccount: String?) {
            val withoutFlag = storedTopics.filterNot { it.matches(flag) }.toSet()
            storedTopics = if (withoutFlag.size == storedTopics.size) {
                withoutFlag + SuperFavoriteTopic(
                    cat = flag.cat,
                    topicId = flag.topicId,
                    title = flag.title,
                    subcat = flag.subcat,
                )
            } else {
                withoutFlag
            }
            topics.value = storedTopics
        }
    }

    /** Flattens whatever content shape into the topics order for assertions on flag content. */
    private fun flatTopics(state: FlagsListUiState.Success): List<Flag> =
        when (val content = state.content) {
            is FlagsContent.Grouped -> content.sections.flatMap { section -> section.topics.map { it.flag } }
            is FlagsContent.Flat -> content.rows.map { it.flag }
        }

    /** Extracts the grouped sections, failing the cast if the content was flat (test misuse). */
    private fun sections(state: FlagsListUiState.Success): List<FlagCategorySection> =
        (state.content as FlagsContent.Grouped).sections

    private fun categories(ids: List<Int>): List<Category> =
        ids.map { Category(id = it, name = "Cat $it", forceSubcat = false, subcategoryCount = 0) }

    private fun stubFlag(
        topicId: Int,
        type: FlagType,
    ): Flag = Flag(
        cat = 1,
        subcat = null,
        topicId = topicId,
        title = "Topic $topicId",
        totalPages = 1,
        replyCount = 0,
        type = type,
        hasUnread = true,
        lastReadPage = 1,
        lastPostReadId = null,
        firstPostAuthor = "",
        lastReplyAuthor = "",
        lastReplyAt = "",
    )

    private class FakeAuthRepository(
        initial: AuthState,
        private val flagRepository: FakeFlagRepository? = null,
    ) : AuthRepository {
        private val state = MutableStateFlow(initial)
        var logoutCalled: Boolean = false
            private set

        /**
         * Snapshot of [FakeFlagRepository.clearSessionCacheCallCount] taken at the moment
         * this fake's [logout] runs. The contract pinned by `logout clears the private
         * flags cache before resetting auth state` is: the ViewModel must have called
         * `clearSessionCache()` *before* delegating to `AuthRepository.logout()`. If the
         * order is ever flipped, this number stays at its pre-logout baseline and the
         * test fails.
         */
        var cacheClearsObservedBeforeLogout: Int = 0
            private set

        override fun observeAuthState(): Flow<AuthState> = state.asStateFlow()
        override suspend fun login(pseudo: String, password: String) =
            Result.failure<AuthState.Authenticated>(LoginError.Unknown("not used"))

        override suspend fun logout() {
            cacheClearsObservedBeforeLogout = flagRepository?.clearSessionCacheCallCount ?: 0
            logoutCalled = true
            state.value = AuthState.Anonymous
        }

        fun emit(next: AuthState) {
            val previous = (state.value as? AuthState.Authenticated)?.pseudo?.lowercase()
            val current = (next as? AuthState.Authenticated)?.pseudo?.lowercase()
            if (previous != null && previous != current) flagRepository?.clearSessionCache()
            state.value = next
        }
    }

    private class FakeFlagRepository : FlagRepository {
        private val perType: Map<FlagType, MutableSharedFlow<FlagsResult>> = FlagType.entries
            .associateWith { MutableSharedFlow(replay = 1, extraBufferCapacity = 4) }
        private val cacheUpdates = MutableSharedFlow<FlagType>(extraBufferCapacity = 8)
        var refreshCalls: List<FlagType> = emptyList()
            private set
        var clearSessionCacheCallCount: Int = 0
            private set
        var removeFlagCalls: List<Flag> = emptyList()
            private set
        var findFlagResults: Map<Pair<Int, Int>, Flag?> = emptyMap()
        var cachedFlags: List<Flag> = emptyList()
        var findFlagCalls: List<Pair<Int, Int>> = emptyList()
            private set
        var findCachedFlagCalls: List<Int> = emptyList()
            private set
        var findCachedFlagByKeyCalls: List<Pair<Int, Int>> = emptyList()
            private set

        /**
         * Result the next [removeFlag] call returns. A [CompletableDeferred] lets a test gate
         * the suspension so it can assert the intermediate [RemoveFlagState.Removing] before the
         * call resolves.
         */
        var removeFlagResult: kotlinx.coroutines.CompletableDeferred<Result<Unit>> =
            kotlinx.coroutines.CompletableDeferred(Result.success(Unit))

        // Configured server responses survive cache purges; private cached snapshots never do.
        var observationResults: Map<FlagType, FlagsResult> = emptyMap()

        var emptyObservationType: FlagType? = null
        val cacheObservations = mutableListOf<FlagType>()

        override fun observe(type: FlagType): Flow<FlagsResult> = observeCached(type)

        override fun observeCached(type: FlagType): Flow<FlagsResult> = flow {
            cacheObservations += type
            if (type == emptyObservationType) return@flow
            if (perType.getValue(type).replayCache.isEmpty()) {
                observationResults[type]?.let { this@FakeFlagRepository.emit(type, it) }
            }
            emitAll(perType.getValue(type).asSharedFlow())
        }

        override fun observeCacheUpdates(types: Set<FlagType>): Flow<FlagType> =
            cacheUpdates.asSharedFlow().filter { it in types }

        /**
         * Optional gate to suspend a [refresh] round-trip so a test can assert the intermediate
         * `isRefreshing` state before the call resolves. Null = the refresh returns immediately (the
         * default for every test that doesn't need the gate).
         */
        var refreshGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var refreshResults: Map<FlagType, FlagsResult> = emptyMap()
        private var sessionGeneration = 0

        override suspend fun refresh(type: FlagType, expectedAccount: String?): FlagsResult {
            refreshCalls = refreshCalls + type
            val session = sessionGeneration
            val result = refreshResults[type] ?: FlagsResult.Success(emptyList())
            refreshGate?.await()
            // Configured outcomes model both channels; keep legacy no-emission tests unchanged.
            if (session == sessionGeneration && type in refreshResults) {
                if (result is FlagsResult.Success) {
                    cachedFlags = cachedFlags.filterNot { it.type == type } + result.flags
                }
                perType.getValue(type).emit(result)
            }
            cacheUpdates.emit(type)
            return result
        }

        override fun clearSessionCache() {
            clearSessionCacheCallCount += 1
            sessionGeneration++
            perType.values.forEach { it.resetReplayCache() }
            cachedFlags = emptyList()
        }

        override suspend fun addFlag(
            context: FlagAddContext,
            expectedAccount: String,
            allowMove: Boolean,
            allowMarkUnread: Boolean,
        ): Result<Unit> {
            // #986 — not exercised by the Drapeaux-view tests (posting a favourite is a topic-screen
            // action); present to satisfy the interface.
            return Result.success(Unit)
        }

        override suspend fun resolveFavorite(cat: Int, topicId: Int): Result<Boolean> =
            error("FlagsViewModel must not resolve a topic favourite")

        /**
         * #1144 — flags whose removal ran PAST [removeFlagResult], i.e. actually reached HFR.
         * [removeFlagCalls] is recorded BEFORE the suspension, so it counts aborted requests too;
         * only this list proves a removal was not cut off with the ViewModel.
         */
        var removeFlagCompletions: List<Flag> = emptyList()
            private set

        override suspend fun removeFlag(flag: Flag, expectedAccount: String): Result<Unit> {
            removeFlagCalls = removeFlagCalls + flag
            val result = removeFlagResult.await()
            removeFlagCompletions = removeFlagCompletions + flag
            return result
        }

        override suspend fun findFlag(cat: Int, topicId: Int): FlagLookup {
            findFlagCalls = findFlagCalls + (cat to topicId)
            return findFlagResults[cat to topicId]?.let(FlagLookup::Found) ?: FlagLookup.Absent
        }

        override suspend fun findCachedFlag(topicId: Int): Flag? {
            findCachedFlagCalls = findCachedFlagCalls + topicId
            return cachedFlags.firstOrNull { it.topicId == topicId }
        }

        override suspend fun findCachedFlag(cat: Int, topicId: Int): Flag? {
            findCachedFlagByKeyCalls = findCachedFlagByKeyCalls + (cat to topicId)
            return cachedFlags.firstOrNull { it.cat == cat && it.topicId == topicId }
        }

        suspend fun emit(type: FlagType, result: FlagsResult) {
            perType.getValue(type).emit(result)
        }
    }

    /**
     * Fake [ForumRepository] for the grouped-flags tests. Exposes subscription / refresh
     * counters so a test can assert the ViewModel does NOT trigger a spurious public
     * categories fetch (Anonymous / Super) and NEVER calls [refreshCategories] (cf. §5).
     *
     * When [autoEmit] is true the categories flow replays a [ForumResult.Success] built from
     * [catIds] on every subscription (mirrors the warm 24h memory cache). When false, the test
     * drives emissions explicitly via [emitCategories] to exercise the cold-start ordering.
     */
    private class FakeForumRepository(
        private val catIds: List<Int> = emptyList(),
        private val autoEmit: Boolean = true,
    ) : ForumRepository {
        private val categoriesFlow = MutableSharedFlow<ForumResult<List<Category>>>(
            replay = 1,
            extraBufferCapacity = 8,
        )
        private val cachedSubcategoryResults = mutableMapOf<Int, ForumResult<List<SubCategory>>?>()
        private val cachedSubcategoryFlows = mutableMapOf<Int, MutableSharedFlow<ForumResult<List<SubCategory>>?>>()

        var observeCategoriesSubscriptions: Int = 0
            private set
        var observeActiveCategoriesSubscriptions: Int = 0
            private set
        var refreshCategoriesCalls: Int = 0
            private set
        var observeCachedSubcategoriesCalls: List<Int> = emptyList()
            private set
        var refreshSubcategoriesCalls: List<Int> = emptyList()
            private set
        var refreshSubcategoriesResult: ForumResult<List<SubCategory>>? = null

        init {
            if (autoEmit) {
                val cats = catIds.map {
                    Category(id = it, name = "Cat $it", forceSubcat = false, subcategoryCount = 0)
                }
                categoriesFlow.tryEmit(ForumResult.Success(cats))
            }
        }

        suspend fun emitCategories(result: ForumResult<List<Category>>) {
            categoriesFlow.emit(result)
        }

        fun seedCachedSubcategories(cat: Int, subcategories: List<SubCategory>) {
            val result = ForumResult.Success(subcategories)
            cachedSubcategoryResults[cat] = result
            subcategoryFlow(cat).tryEmit(result)
        }

        override fun observeCategories(): Flow<ForumResult<List<Category>>> =
            categoriesFlow.asSharedFlow().onSubscription { observeActiveCategoriesSubscriptions += 1 }

        override fun observeCachedCategories(): Flow<ForumResult<List<Category>>?> =
            categoriesFlow.asSharedFlow().onSubscription { observeCategoriesSubscriptions += 1 }

        override suspend fun getCategories(forceRefreshIfStale: Boolean): ForumResult<List<Category>> =
            categoriesFlow.replayCache.lastOrNull { it !is ForumResult.Loading }
                ?: ForumResult.Success(emptyList())

        override suspend fun refreshCategories() {
            refreshCategoriesCalls += 1
        }

        override fun observeSubcategories(cat: Int): Flow<ForumResult<List<SubCategory>>> =
            MutableSharedFlow<ForumResult<List<SubCategory>>>(replay = 1).asSharedFlow()

        override fun observeCachedSubcategories(cat: Int): Flow<ForumResult<List<SubCategory>>?> = flow {
            observeCachedSubcategoriesCalls = observeCachedSubcategoriesCalls + cat
            emit(cachedSubcategoryResults[cat])
            emitAll(subcategoryFlow(cat).asSharedFlow())
        }

        override suspend fun refreshMissingSubcategories(cats: List<Int>) {
            cats.filterNot { cachedSubcategoryResults[it] is ForumResult.Success }.forEach { refreshSubcategories(it) }
        }

        override suspend fun refreshSubcategories(cat: Int) {
            refreshSubcategoriesCalls = refreshSubcategoriesCalls + cat
            refreshSubcategoriesResult?.let { subcategoryFlow(cat).emit(it) }
        }

        override fun observeTopicList(
            cat: Int,
            subcat: Int?,
            page: Int,
        ): Flow<ForumResult<TopicListPage>> =
            MutableSharedFlow<ForumResult<TopicListPage>>(replay = 1).asSharedFlow()

        override suspend fun refreshTopicList(cat: Int, subcat: Int?, page: Int, silent: Boolean) = Unit

        override suspend fun prefetchTopicList(cat: Int, subcat: Int?, page: Int) = Unit

        // #455 — not exercised by FlagsViewModel (the Drapeaux tab uses FlagRepository).
        override suspend fun getFlagFilteredTopics(
            cat: Int,
            subcat: Int?,
            bucket: FlagFilterBucket,
        ): ForumResult<TopicListPage> = ForumResult.Failure(UnsupportedOperationException())

        private fun subcategoryFlow(cat: Int): MutableSharedFlow<ForumResult<List<SubCategory>>?> =
            cachedSubcategoryFlows.getOrPut(cat) {
                MutableSharedFlow(replay = 1, extraBufferCapacity = 8)
            }
    }

    /**
     * Fake [UserPreferencesRepository] modelling the Drapeaux view preferences the ViewModel reads:
     * the global group-by-category / hide-read pair, the #309 per-tab override master switch, the
     * per-type layout overrides, and the #317 per-type « non-lus uniquement » value — as writable
     * hot flows. [observeFlagsViewSettings] resolves them the same way the real DataStore impl does
     * (layout: override off → global; on → per-type value, else global fallback; unreadOnly: ALWAYS
     * per-type with a type-aware default — CYAN true, RED/FAVORITE false). The proxy and topic-cache
     * members are stubbed at their defaults (untouched here).
     */
    private class FakeUserPreferencesRepository(
        groupByCategory: Boolean = true,
        hideReadCategories: Boolean = false,
        perTabOverride: Boolean = false,
        funnyEmptyState: Boolean = false,
        // #603 audit — GLOBAL appearance fields configurable so a test can prove they survive the
        // DT/Super resolution path (tab.flagType == null). They are surfaced verbatim by
        // observeFlagsViewSettings on every type, mirroring the real DataStore impl.
        flagGlyphStyle: FlagGlyphStyle = FlagGlyphStyle.Flag,
        showLoadingBar: Boolean = true,
    ) : UserPreferencesRepository {
        override fun observeEditorPreviewPositions(): Flow<Map<EditorPreviewKey, Float>> =
            MutableStateFlow(emptyMap())

        override suspend fun setEditorPreviewPosition(key: EditorPreviewKey, sourceDp: Float) = Unit

        private val groupBy = MutableStateFlow(groupByCategory)
        private val hideRead = MutableStateFlow(hideReadCategories)
        private val perTab = MutableStateFlow(perTabOverride)
        private val funnyEmpty = MutableStateFlow(funnyEmptyState)
        private val glyphStyle = MutableStateFlow(flagGlyphStyle)
        private val loadingBar = MutableStateFlow(showLoadingBar)
        private val textStyle = MutableStateFlow(ForumRowTextStyle.STANDARD)
        private val unreadTitles = MutableStateFlow(UnreadTitleWeight.NORMAL)
        private val perTypeGroup: Map<FlagType, MutableStateFlow<Boolean?>> =
            FlagType.entries.associateWith { MutableStateFlow<Boolean?>(null) }
        private val perTypeHide: Map<FlagType, MutableStateFlow<Boolean?>> =
            FlagType.entries.associateWith { MutableStateFlow<Boolean?>(null) }
        // #317 — per-type « non-lus uniquement », null = unset → type-aware default applied at read.
        private val perTypeUnread: Map<FlagType, MutableStateFlow<Boolean?>> =
            FlagType.entries.associateWith { MutableStateFlow<Boolean?>(null) }
        // #603 PR6 — GLOBAL marker shape (not per-type), surfaced through observeFlagsViewSettings.
        private val markerStyle = MutableStateFlow(MarkerStyle.STRIPE)

        /** When set, holds the persisted master write so a test can prove routing uses the
         * OPTIMISTIC value (the persisted `perTab` never updates while gated). */
        var blockPerTabOverrideSetUntil: kotlinx.coroutines.CompletableDeferred<Unit>? = null

        /** Records whether the most recent group-by write hit the per-type key (`true`) or the
         * global key (`false`) — lets a test assert the routing decision directly. */
        var lastGroupByWriteWasPerType: Boolean? = null
            private set

        override fun observeProxyConfig(): Flow<ProxyConfig> = MutableStateFlow(ProxyConfig())
        override suspend fun saveProxyConfig(config: ProxyConfig) = Unit
        override fun readProxyConfigForNetworkBootstrap(): ProxyConfig = ProxyConfig()
        override fun observeIgnoreTopicCache(): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setIgnoreTopicCache(enabled: Boolean) = Unit

        override fun observeFlagsGroupByCategory(): Flow<Boolean> = groupBy
        override suspend fun setFlagsGroupByCategory(enabled: Boolean) {
            groupBy.value = enabled
            lastGroupByWriteWasPerType = false
        }

        override fun observeFlagsHideReadCategories(): Flow<Boolean> = hideRead
        override suspend fun setFlagsHideReadCategories(enabled: Boolean) {
            hideRead.value = enabled
        }

        override fun observeFlagsPerTabOverride(): Flow<Boolean> = perTab
        override suspend fun setFlagsPerTabOverride(enabled: Boolean) {
            blockPerTabOverrideSetUntil?.await()
            perTab.value = enabled
        }

        override fun observeFlagsViewSettings(type: FlagType): Flow<FlagsViewSettings> {
            // Layout resolution (#309), then fold in the always-per-type unreadOnly (#317). Nested
            // combine because the typed `combine` overload tops out at 5 sources.
            val layout = combine(
                groupBy,
                hideRead,
                perTab,
                perTypeGroup.getValue(type),
                perTypeHide.getValue(type),
            ) { global, globalHide, override, typeGroup, typeHide ->
                if (override) {
                    (typeGroup ?: global) to (typeHide ?: globalHide)
                } else {
                    global to globalHide
                }
            }
            // #603 audit — fold in the GLOBAL appearance fields the DT/Super path must preserve.
            val appearance = combine(
                markerStyle,
                glyphStyle,
                loadingBar,
                textStyle,
                unreadTitles,
            ) { marker, glyph, bar, style, weight ->
                FlagsViewSettings(
                    markerStyle = marker,
                    flagGlyphStyle = glyph,
                    showLoadingBar = bar,
                    textStyle = style,
                    unreadTitles = weight,
                )
            }
            return combine(
                layout,
                perTypeUnread.getValue(type),
                appearance,
            ) { (group, hide), unread, globals ->
                globals.copy(
                    groupByCategory = group,
                    hideReadCategories = hide,
                    unreadOnly = unread ?: defaultUnreadOnly(type),
                )
            }
        }

        // Mirrors DataStoreUserPreferencesRepository.defaultUnreadOnly (CYAN actionable by default).
        private fun defaultUnreadOnly(type: FlagType): Boolean = type == FlagType.CYAN

        override suspend fun setFlagsGroupByCategoryForType(type: FlagType, enabled: Boolean) {
            perTypeGroup.getValue(type).value = enabled
            lastGroupByWriteWasPerType = true
        }

        override suspend fun setFlagsHideReadCategoriesForType(type: FlagType, enabled: Boolean) {
            perTypeHide.getValue(type).value = enabled
        }

        /** When set, gates the unreadOnly write so a test can prove the re-tap uses the OPTIMISTIC
         * value while the DataStore round-trip is still in flight. [blockUnreadOnlySetForType] scopes
         * the gate to one type (null = gate every type). */
        var blockUnreadOnlySetUntil: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var blockUnreadOnlySetForType: FlagType? = null

        override suspend fun setFlagsUnreadOnlyForType(type: FlagType, enabled: Boolean) {
            if (blockUnreadOnlySetForType == null || blockUnreadOnlySetForType == type) {
                blockUnreadOnlySetUntil?.await()
            }
            perTypeUnread.getValue(type).value = enabled
        }

        override suspend fun setFlagsMarkerStyle(style: MarkerStyle) {
            markerStyle.value = style
        }

        override suspend fun setFlagsSingleLineTitle(enabled: Boolean) = Unit
        override suspend fun setFlagsCategoryBandStyle(style: CategoryBandStyle) = Unit
        override suspend fun setFlagsMarkerBorder(enabled: Boolean) = Unit
        override suspend fun setFlagsTextStyle(style: ForumRowTextStyle) {
            textStyle.value = style
        }
        override suspend fun setFlagsUnreadTitles(weight: UnreadTitleWeight) {
            unreadTitles.value = weight
        }
        override suspend fun setFlagsShowLoadingBar(enabled: Boolean) {
            loadingBar.value = enabled
        }
        override fun observeAvatarAppearance(): Flow<AvatarAppearance> = MutableStateFlow(AvatarAppearance())
        override suspend fun setAvatarBorder(enabled: Boolean) = Unit
        override suspend fun setFlagsPlusLusIndicatorStyle(style: PlusLusIndicatorStyle) = Unit
        override suspend fun setFlagsGlyphStyle(style: FlagGlyphStyle) {
            glyphStyle.value = style
        }

        // #286 — theme prefs are irrelevant to FlagsViewModel; stubbed at their defaults.
        override fun observeThemeMode(): Flow<ThemeMode> = MutableStateFlow(ThemeMode.SYSTEM)

        override suspend fun setThemeMode(mode: ThemeMode) = Unit

        override fun observeThemeColorPreferences(): Flow<ThemeColorPreferences> =
            MutableStateFlow(ThemeColorPreferences())

        override suspend fun setThemeColorPreferences(preferences: ThemeColorPreferences) = Unit

        override fun observeTopicTopBarAutoHide(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setTopicTopBarAutoHide(enabled: Boolean) = Unit

        override fun observeTopicPageFabs(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setTopicPageFabs(enabled: Boolean) = Unit

        override fun observeMpUnreadBadge(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setMpUnreadBadge(enabled: Boolean) = Unit

        override fun observeTopicPollsExpanded(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setTopicPollsExpanded(enabled: Boolean) = Unit

        override fun observeTopicUnansweredPollsExpanded(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setTopicUnansweredPollsExpanded(enabled: Boolean) = Unit

        override fun observeTopicSignatures(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setTopicSignatures(enabled: Boolean) = Unit

        override fun observeFoldLongQuotes(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setFoldLongQuotes(enabled: Boolean) = Unit

        override fun observeTopicFullWidthPosts(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setTopicFullWidthPosts(enabled: Boolean) = Unit

        override fun observePostActions(): Flow<PostActionPreferences> =
            MutableStateFlow(PostActionPreferences())

        override suspend fun setPostActionPlacement(placement: PostActionPlacement) = Unit

        override suspend fun setPostActionFormat(format: PostActionFormat) = Unit

        override suspend fun setQuotesReplaceReply(enabled: Boolean) = Unit

        override fun observeTopicEgoQuoteEnabled(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setTopicEgoQuoteEnabled(enabled: Boolean) = Unit

        override fun observeTopicEgoPostEnabled(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setTopicEgoPostEnabled(enabled: Boolean) = Unit

        override fun observeShowScrollbar(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setShowScrollbar(enabled: Boolean) = Unit

        override fun observeNavBarLabels(): Flow<Boolean> = MutableStateFlow(true)

        override fun observeFlagsScrollTopOnTopicReturn(): Flow<Boolean> = flowOf(false)

        override suspend fun setFlagsScrollTopOnTopicReturn(enabled: Boolean) = Unit

        override fun observeFunnyEmptyState(): Flow<Boolean> = funnyEmpty
        override suspend fun setFunnyEmptyState(enabled: Boolean) {
            funnyEmpty.value = enabled
        }

        override suspend fun setNavBarLabels(enabled: Boolean) = Unit

        override fun observeStartScreen(): Flow<StartScreenPreference> =
            MutableStateFlow(StartScreenPreference())

        override suspend fun setStartScreen(preference: StartScreenPreference) = Unit

        // #459 — upload provider / imgur Client-ID are irrelevant to FlagsViewModel; default stubs.
        override fun observeUploadProvider(): Flow<UploadProviderId> =
            MutableStateFlow(UploadProviderId.DIBERIE)

        override suspend fun setUploadProvider(provider: UploadProviderId) = Unit

        override fun observeImgurClientId(): Flow<String> = MutableStateFlow("")

        override suspend fun setImgurClientId(clientId: String) = Unit

        override fun observeEditorImageInsert(): Flow<EditorImageInsert> =
            MutableStateFlow(EditorImageInsert.REDUCED)

        override suspend fun setEditorImageInsert(mode: EditorImageInsert) = Unit

        // #312 — confirm-before-posting is irrelevant to FlagsViewModel; stubbed at its default.
        override fun observeConfirmBeforePosting(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setConfirmBeforePosting(enabled: Boolean) = Unit

        // #805 — quote rendering is irrelevant to FlagsViewModel; stubbed at its default.
        override fun observeQuoteCardsEnabled(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setQuoteCardsEnabled(enabled: Boolean) = Unit

        // #806 — writing surface is irrelevant to FlagsViewModel; stubbed at its default.
        override fun observeWritingSurfacePreset(): Flow<WritingSurfacePreset> =
            MutableStateFlow(WritingSurfacePreset.SHEET)

        override suspend fun setWritingSurfacePreset(preset: WritingSurfacePreset) = Unit

        // #1128 — keep interface fakes aligned with the shared image-selector preference.
        private val imagePickerMode = MutableStateFlow(ImagePickerMode.DEFAULT)

        override fun observeImagePickerMode(): Flow<ImagePickerMode> = imagePickerMode

        override fun observeEditorShortcut(): Flow<EditorShortcut> = MutableStateFlow(EditorShortcut.NONE)

        override suspend fun setEditorShortcut(shortcut: EditorShortcut) = Unit

        override suspend fun setImagePickerMode(mode: ImagePickerMode) {
            imagePickerMode.value = mode
        }

        override fun observeShowDtSection(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setShowDtSection(enabled: Boolean) = Unit

        override fun observeSyncPrivateMessagesWriteEnabled(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setSyncPrivateMessagesWriteEnabled(enabled: Boolean) = Unit

        // #378 — writable so the auto-refresh tests can flip the opt-out.
        val flagsAutoRefresh = MutableStateFlow(true)

        override fun observeFlagsAutoRefresh(): Flow<Boolean> = flagsAutoRefresh

        override suspend fun setFlagsAutoRefresh(enabled: Boolean) {
            flagsAutoRefresh.value = enabled
        }

        fun setGroupBy(value: Boolean) {
            groupBy.value = value
        }

        fun setHideRead(value: Boolean) {
            hideRead.value = value
        }

        fun setPerTabOverride(value: Boolean) {
            perTab.value = value
        }

        // #287 — reading display presets are irrelevant to FlagsViewModel; stubbed at defaults.
        override fun observeDisplayDensity(): Flow<DisplayDensity> = MutableStateFlow(DisplayDensity.COMFORT)

        override suspend fun setDisplayDensity(density: DisplayDensity) = Unit

        override fun observeFontScale(): Flow<FontScalePreference> = MutableStateFlow(FontScalePreference.M)

        override suspend fun setFontScale(scale: FontScalePreference) = Unit

        override fun observePostLineSpacing() = MutableStateFlow(PostLineSpacing.NORMAL)

        override suspend fun setPostLineSpacing(spacing: PostLineSpacing) = Unit

        override fun observeAppLauncherIcon(): Flow<AppLauncherIcon> =
            MutableStateFlow(AppLauncherIcon.CLASSIC)

        override suspend fun setAppLauncherIcon(icon: AppLauncherIcon) = Unit

        private val neighbourImagePreload = MutableStateFlow(NeighbourImagePreload.DEFAULT)

        override fun observeNeighbourImagePreload() = neighbourImagePreload

        override suspend fun setNeighbourImagePreload(mode: NeighbourImagePreload) {
            neighbourImagePreload.value = mode
        }

        override fun observePostImageMaxWidth(): Flow<PostImageMaxWidth> =
            MutableStateFlow(PostImageMaxWidth.DEFAULT)

        override suspend fun setPostImageMaxWidth(width: PostImageMaxWidth) = Unit

        override fun observePostImageCorners(): Flow<PostImageCorners> =
            MutableStateFlow(PostImageCorners.DEFAULT)

        override suspend fun setPostImageCorners(corners: PostImageCorners) = Unit

        // #989 — délimiteur du picker : non exercé ici, présent pour satisfaire l'interface.
        override fun observeSmileyPickerDecoration(): Flow<SmileyPickerDecoration> =
            flowOf(SmileyPickerDecoration.NONE)

        override suspend fun setSmileyPickerDecoration(decoration: SmileyPickerDecoration) = Unit

        override fun observeDebugBoundsOverlay(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setDebugBoundsOverlay(enabled: Boolean) = Unit

        override fun observeHideSystemNavBar(): Flow<Boolean> = MutableStateFlow(false)

        override suspend fun setHideSystemNavBar(enabled: Boolean) = Unit

        override fun observeImmersiveBackButton(): Flow<Boolean> = MutableStateFlow(true)

        override suspend fun setImmersiveBackButton(enabled: Boolean) = Unit

        override fun observeImmersiveNavBarReveal(): Flow<ImmersiveNavBarReveal> =
            MutableStateFlow(ImmersiveNavBarReveal.MANUAL)

        override suspend fun setImmersiveNavBarReveal(mode: ImmersiveNavBarReveal) = Unit
        override fun observeAlwaysAskLinkApp(): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setAlwaysAskLinkApp(enabled: Boolean) = Unit

        // #1132 — Forum flag-filter preference is irrelevant to FlagsViewModel; default ALL stub.
        private val menusCollapsed = MutableStateFlow(false)
        private val stickyCollapsed = MutableStateFlow(false)

        override fun observeForumCategoryMenusCollapsed(): Flow<Boolean> = menusCollapsed
        override suspend fun setForumCategoryMenusCollapsed(collapsed: Boolean) {
            menusCollapsed.value = collapsed
        }

        override fun observeForumCategoryStickyTopicsCollapsed(): Flow<Boolean> = stickyCollapsed
        override suspend fun setForumCategoryStickyTopicsCollapsed(collapsed: Boolean) {
            stickyCollapsed.value = collapsed
        }

        override fun observeForumCategoryFlagFilter(): Flow<CategoryFlagFilter> =
            MutableStateFlow(CategoryFlagFilter.ALL)

        override suspend fun setForumCategoryFlagFilter(filter: CategoryFlagFilter) = Unit
    }

    /**
     * Fake [MessagesRepository] for the #6 DT tab tests. Only [getPrivateMessageList] is exercised
     * by FlagsViewModel (the DT list source) ; [inboxResult] lets a test seed the inbox page or
     * make the load throw. The unread-count / thread members are stubbed at no-op defaults.
     */
    private class FakeMessagesRepository(
        var inboxResult: Result<PrivateMessageListPage> =
            Result.success(PrivateMessageListPage(page = 1, totalPages = 1, items = emptyList())),
    ) : MessagesRepository {
        var getListCalls: Int = 0
            private set

        /** Records the `page` argument of each [getPrivateMessageList] call (DT must only read page 1). */
        var requestedPages: List<Int> = emptyList()
            private set

        /** When set, gates [getPrivateMessageList] so a test can hold the inbox load in flight (e.g.
         * to fire an account switch and prove the stale result never publishes). */
        var blockInboxUntil: kotlinx.coroutines.CompletableDeferred<Unit>? = null

        override fun observeUnreadMpCount(): Flow<Int?> = MutableStateFlow(null)
        override fun requestUnreadRefresh() = Unit
        override fun markThreadRead(threadId: Int) = Unit
        override suspend fun prefetchPrivateMessageThread(threadId: Int, page: Int) = Unit

        override suspend fun getPrivateMessageList(page: Int): PrivateMessageListPage {
            getListCalls += 1
            requestedPages = requestedPages + page
            blockInboxUntil?.await()
            return inboxResult.getOrThrow()
        }

        override fun getPrivateMessageThread(
            threadId: Int,
            page: Int,
            fallbackCorrespondent: String?,
        ): Flow<PrivateMessageThreadPage> =
            flowOf(
                PrivateMessageThreadPage(
                    thread = PrivateMessageThread(
                        threadId = threadId,
                        subject = "",
                        correspondent = "",
                        messages = emptyList(),
                        page = page,
                        totalPages = 1,
                    ),
                    source = PrivateMessageThreadPage.Source.NETWORK,
                ),
            )
    }

    /**
     * Fake [MpStorageRepository] for the #6 DT tests. [result] seeds the lookup outcome (or a thrown
     * error via [thrown]) so a test can prove the best-effort join tolerates NotFound / Unreadable /
     * a transport failure — the list must still render in every case.
     */
    private class FakeMpStorageRepository(
        var result: MpStorageResult = MpStorageResult.NotFound,
        var thrown: Throwable? = null,
    ) : MpStorageRepository {
        var fetchCalls: Int = 0
            private set

        override suspend fun fetchStorage(): MpStorageResult {
            fetchCalls += 1
            thrown?.let { throw it }
            return result
        }

        // The DT tab only READS MPStorage; the write path (#6, opt-in OFF) is never exercised here, so the
        // fake stubs the write entry points. The default opt-in OFF maps to DisabledByPreference.
        override suspend fun writeBackFlag(entry: MpStorageFlagEntry): MpStorageWriteResult =
            MpStorageWriteResult.DisabledByPreference

        override suspend fun writeBackFlagIfPresent(
            entry: MpStorageFlagEntry,
            expectedPseudo: String,
        ): MpStorageWriteResult =
            MpStorageWriteResult.DisabledByPreference

        override suspend fun previewWriteBackFlag(
            entry: MpStorageFlagEntry,
        ): fr.forumhfr.redface2.core.domain.mpstorage.MpStorageWritePreview =
            fr.forumhfr.redface2.core.domain.mpstorage.MpStorageWritePreview.TargetNotFound
    }
}

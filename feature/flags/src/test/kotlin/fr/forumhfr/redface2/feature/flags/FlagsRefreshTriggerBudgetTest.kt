package fr.forumhfr.redface2.feature.flags

import androidx.lifecycle.viewModelScope
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshDiagnostics
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshTrace
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshTrigger
import fr.forumhfr.redface2.core.domain.error.HfrRestAvailability
import fr.forumhfr.redface2.core.domain.error.HfrRestBlock
import fr.forumhfr.redface2.core.domain.flags.FlagCategoryCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagCoverage
import fr.forumhfr.redface2.core.domain.flags.FlagLookup
import fr.forumhfr.redface2.core.domain.flags.FlagPullBatch
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCadence
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshClock
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshIssue
import fr.forumhfr.redface2.core.domain.flags.FlagsResult
import fr.forumhfr.redface2.core.domain.forum.ForumRepository
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.ProxyConfig
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteRepository
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteSnapshot
import fr.forumhfr.redface2.core.domain.preferences.SuperFavoriteTopic
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionRecorder
import fr.forumhfr.redface2.core.domain.stats.NetworkTrigger
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Category
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.SubCategory
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Repository calls per action. Each row after startup excludes the setup calls.
 * On a first visit, the passive cache subscription settles before the route landing.
 *
 * | Scenario | Explicit refresh types before → after | Cold observe fetch types before → after |
 * | --- | --- | --- |
 * | Cold start on CYAN (landing + resume) | CYAN → CYAN | CYAN → 0 |
 * | First RED visit, then first FAVORITE visit | RED, FAVORITE → RED, FAVORITE | RED, FAVORITE → 0 |
 * | Return from a CYAN topic at 10 s | CYAN → CYAN | 0 → 0 |
 * | Return from a CYAN topic during its pull | One CYAN inventory shared with the pull | 0 → 0 |
 * | Return from a topic on Super or DT | 0 → 0 | 0 → 0 |
 * | Resume after 10 s / 20 s | 0 / CYAN → 0 / 0 | 0 → 0 |
 * | Resume at 30 s / 90 s / 130 s | CYAN / CYAN / CYAN → 0 / 0 / CYAN | 0 → 0 |
 * | CYAN pull | CYAN → CYAN | 0 → 0 |
 * | Super pull | CYAN, RED, FAVORITE → same types in one sweep batch (120 → 80 REST calls) | 0 → 0 |
 * | Super pull joining in-flight CYAN | CYAN, RED, FAVORITE → same types in one sweep batch (120 → 80) | 0 → 0 |
 * | Two CYAN pulls 1 s apart | CYAN, CYAN | 0 → 0 |
 * | Pull or Retry during an HFR pause | 0 | 0 → 0 |
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FlagsRefreshTriggerBudgetTest {
    @Test
    fun `cold CYAN start runs one inventory even with the resume effect`() = runTest {
        scenario {
            assertNull(flagsState())

            landAndResume()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN)
        }
    }

    @Test
    fun `first RED and FAVORITE visits each run one inventory inside the CYAN window`() = runTest {
        scenario {
            startOnCyan()

            visit(FlagTab.Red)
            assertCalls(refreshes = listOf(FlagType.RED))
            assertPinned(FlagTab.Red, FlagType.RED)

            visit(FlagTab.Favorite)
            assertCalls(refreshes = listOf(FlagType.FAVORITE))
            assertPinned(FlagTab.Favorite, FlagType.FAVORITE)
        }
    }

    @Test
    fun `adding a favourite leaves the selected and recently visited tabs inside their refresh window`() = runTest {
        scenario {
            startOnCyan()
            visit(FlagTab.Red)
            assertCalls(refreshes = listOf(FlagType.RED))
            visit(FlagTab.Cyan)
            assertCalls()
            advance(10_000)

            val context = FlagAddContext(CATEGORY_ID, 1, PINNED_TOPIC_ID, 4, 40_580, 2)
            assertTrue(flags.addFlag(context, "xat", allowMove = false).isSuccess)
            settle()
            assertNull(displayedRow().flag.lastPostReadId)
            assertEquals(context.numreponse, displayedRow().flag.favoriteResumePostId)
            assertEquals(context.page, displayedRow().flag.lastReadPage)
            assertCalls()

            visit(FlagTab.Red)
            assertNull(displayedRow().flag.lastPostReadId)
            assertEquals(context.numreponse, displayedRow().flag.favoriteResumePostId)
            assertEquals(context.page, displayedRow().flag.lastReadPage)
            assertCalls()

            resumeAfter(111_000)
            assertCalls(refreshes = listOf(FlagType.RED))
        }
    }

    @Test
    fun recreatedFlagsKeepsCacheAndCadence() = runTest {
        for (elapsed in listOf(10_000L, 121_000L)) {
            scenario {
                startOnCyan()
                advance(elapsed)

                recreateViaTab()
                assertPinned(FlagTab.Cyan, FlagType.CYAN)
                assertTrue(firstRender("xat") is FlagsListUiState.Success)
                assertFalse(rendered.any { it.flagsState == FlagsListUiState.Loading })
                assertCalls()

                landAndResume()
                if (elapsed == 10_000L) {
                    assertCalls()
                    pull()
                    assertCalls(refreshes = listOf(FlagType.CYAN))
                } else {
                    assertEquals(FlagRefreshTrigger.TAB, flags.refreshTriggers.last())
                    assertCalls(refreshes = listOf(FlagType.CYAN))
                    assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2)
                }
            }
        }
    }

    @Test
    fun accountSwitchWhileFlagsAbsentClearsCache() = runTest {
        scenario {
            startOnCyan()
            advance(10_000)

            val loadNewAccount = CompletableDeferred<Unit>()
            recreateViaTab {
                flags.cachedReadGate = loadNewAccount
                auth.value = AuthState.Authenticated("Other")
            }

            assertNull(flagsState())
            assertFalse(rendered.any { it.flagsState is FlagsListUiState.Success })
            assertCalls()
            loadNewAccount.complete(Unit)
            settle()
            assertNull(firstRender("other"))
            flags.serverReadPage = 7
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, readPage = 7)
            assertEquals(listOf("other"), rendered.filter { it.flagsState is FlagsListUiState.Success }
                .map { it.account }.distinct())
        }
    }

    @Test
    fun `cold failure or interruption is the first render after remount inside the window`() = runTest {
        for (interrupted in listOf(false, true)) {
            scenario {
                if (interrupted) {
                    holdNextRefresh()
                } else {
                    flags.failure = FlagsResult.Failure(IllegalStateException("Inventory failed"))
                }
                landAndResume()
                assertCalls(refreshes = listOf(FlagType.CYAN))

                advance(10_000)
                recreateViaTab()
                val cause = (firstRender("xat") as FlagsListUiState.Failure).cause
                assertEquals(if (interrupted) "Inventory interrupted" else "Inventory failed", cause.message)
                landAndResume()
                assertTrue(flagsState() is FlagsListUiState.Failure)
                assertFalse(rendered.any { it.flagsState == FlagsListUiState.Loading })
                assertCalls()
            }
        }
    }

    @Test
    fun `return from Cyan topic via Forum keeps one inventory across ViewModel recreation`() = runTest {
        scenario {
            startOnCyan()
            leaveForTopic(stale = true, coldCatalogue = false)
            recreateViaTab { advance(10_000) }
            assertCalls()

            landAndResume()

            assertEquals(FlagRefreshTrigger.RETURN_FROM_TOPIC, flags.refreshTriggers.last())
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2, readPage = 5)
        }
    }

    @Test
    fun `return after a deep link replaces the Cyan topic does not refresh inside the window`() = runTest {
        scenario {
            startOnCyan()
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            recreateViaTab {
                flagTopicReturn.onStackReplaced()
                advance(10_000)
            }

            landAndResume()

            assertCalls()
            assertPinned(FlagTab.Cyan, FlagType.CYAN)
        }
    }

    @Test
    fun superReturnDoesNotArmNextCategoryReturn() = runTest {
        scenario {
            startOnCyan()
            visit(FlagTab.Super)
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            returnFromTopic()
            assertCalls()

            visit(FlagTab.Cyan)
            leaveForCategory()
            advance(10_000)
            openTopicReturn()
            landAndResume()
            assertCalls()

            leaveForTopic(stale = true, coldCatalogue = false)
            returnFromTopic()
            assertCalls(refreshes = listOf(FlagType.CYAN))
        }
    }

    @Test
    fun `return ten seconds after refresh runs one inventory and displays the cache while it runs`() = runTest {
        for (stale in listOf(false, true)) {
            scenario {
                startOnCyan()
                leaveForTopic(stale)
                advance(10_000)
                val finishInventory = holdNextRefresh()

                returnFromTopic()

                assertEquals(pinnedFlag(FlagType.CYAN, INITIAL_ANCHOR + 1), displayedRow().flag)
                finishInventory()

                assertCalls(refreshes = listOf(FlagType.CYAN))
                assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = if (stale) 2 else 1, readPage = 5)
            }
        }
    }

    @Test
    fun `ordinary reentry does not repeat a consumed topic return inventory`() = runTest {
        scenario {
            startOnCyan()
            leaveForTopic(stale = true, coldCatalogue = false)
            returnFromTopic()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            advance(10_000)
            reopenOrdinaryRoute()
            landAndResume()

            assertCalls()
        }
    }

    @Test
    fun `a topic read outside Flags exempts only the first TAB arrival`() = runTest {
        scenario {
            startOnCyan()
            consumeRecallListToTop()
            advance(20_000)
            recreateViaTab { readTopic() }

            assertCalls()
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertEquals(FlagRefreshTrigger.RETURN_FROM_TOPIC, flags.refreshTriggers.last())
            assertTrue(recallListToTop())

            advance(20_000)
            reopenOrdinaryRoute(fromTabSwitch = true)
            landAndResume()
            assertCalls()
        }
    }

    @Test
    fun `a topic read outside Flags exempts only the first LAUNCH arrival`() = runTest {
        scenario {
            startOnCyan()
            readTopic()
            advance(20_000)
            reopenOrdinaryRoute()
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            advance(20_000)
            reopenOrdinaryRoute()
            landAndResume()
            assertCalls()
        }
    }

    @Test
    fun `a topic read outside Flags exempts only the first subsequent RESUME`() = runTest {
        scenario {
            startOnCyan()
            readTopic()
            advance(20_000)
            resumeRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            advance(20_000)
            resumeRoute()
            assertCalls()
        }
    }

    @Test
    fun `a cancelled admission leaves one refresh due on the next arrival`() = runTest {
        scenario {
            startOnCyan()
            advance(20_000)
            readTopic()
            reopenOrdinaryRoute(fromTabSwitch = true)
            flags.beforeNextAdmission = { throw CancellationException("Inventory cancelled before admission") }

            landAndResume()
            assertNull(flags.beforeNextAdmission)
            assertCalls()

            advance(20_000)
            resumeRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            resumeRoute()
            assertCalls()
        }
    }

    @Test
    fun `a REST refusal with cached rows leaves one refresh due on the next arrival`() = runTest {
        scenario {
            startOnCyan()
            advance(20_000)
            readTopic()
            reopenOrdinaryRoute(fromTabSwitch = true)
            flags.beforeNextAdmission = { block.value = HfrRestBlock(Instant.EPOCH.plusSeconds(35), 429) }
            flags.blocked = true

            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            val cached = flagsState() as FlagsListUiState.Success
            assertEquals(FlagRefreshStatus.FAILED, cached.refreshStatus)
            assertTrue(cached.coverage.categories.any { it.failure == FlagFailureKind.BLOCKED })

            advance(20_000)
            block.value = null
            flags.blocked = false
            resumeRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            resumeRoute()
            assertCalls()
        }
    }

    @Test
    fun `a switch before admission cannot send the previous account's exempt refresh`() = runTest {
        scenario {
            startOnCyan()
            advance(20_000)
            readTopic()
            reopenOrdinaryRoute(fromTabSwitch = true)
            flags.beforeNextAdmission = { expectedAccount ->
                assertEquals("xat", expectedAccount)
                auth.value = AuthState.Authenticated("Other")
            }

            landAndResume()
            assertNull(flags.beforeNextAdmission)
            assertCalls()

            resumeRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertEquals(FlagRefreshTrigger.RESUME, flags.refreshTriggers.last())
        }
    }

    @Test
    fun `a topic read for another account does not exempt a TAB arrival`() = runTest {
        scenario {
            startOnCyan()
            advance(20_000)
            recreateViaTab { readTopic("Other") }

            landAndResume()
            assertCalls()
        }
    }

    @Test
    fun `a blocked TAB arrival keeps the topic read for the next arrival`() = runTest {
        scenario {
            startOnCyan()
            advance(20_000)
            block.value = HfrRestBlock(Instant.EPOCH.plusSeconds(35), 429)
            recreateViaTab { readTopic() }

            landAndResume()
            assertCalls()

            advance(20_000)
            block.value = null
            reopenOrdinaryRoute(fromTabSwitch = true)
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))
        }
    }

    @Test
    fun `a row return restores its tab before the preference loads without bypassing the window`() = runTest {
        val preferenceRead = CompletableDeferred<Unit>()
        scenario(beforeScrollTopCheck = { preferenceRead.await() }) {
            startOnCyan()
            visit(FlagTab.Red)
            assertCalls(refreshes = listOf(FlagType.RED))
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            recreateViaTab { advance(20_000) }

            landAndResume()
            assertCalls()
            assertPinned(FlagTab.Red, FlagType.RED)
            assertNull(consumeTopicReturnRecall())

            preferenceRead.complete(Unit)
            settle()

            assertCalls()
            assertPinned(FlagTab.Red, FlagType.RED)
            assertNull(consumeTopicReturnRecall())
        }
    }

    @Test
    fun `a row return after 121 seconds refreshes without recalling the list to the top`() = runTest {
        for (read in listOf(false, true)) {
            scenario {
                startOnCyan()
                consumeRecallListToTop()
                leaveForTopic(stale = true, coldCatalogue = false, read = read)
                advance(121_000)

                returnFromTopic()

                assertCalls(refreshes = listOf(FlagType.CYAN))
                assertFalse(recallListToTop())
            }
        }
    }

    @Test
    fun `a topic return only forces an immediate recall even when the refresh commits later`() = runTest {
        scenario(scrollTopOnTopicReturn = true) {
            startOnCyan()
            consumeRecallListToTop()
            leaveForTopic(stale = true, coldCatalogue = false)
            advance(121_000)
            val finishRefresh = holdNextRefresh()

            returnFromTopic()

            assertEquals(FlagTab.Cyan, consumeTopicReturnRecall())
            assertFalse(recallListToTop())
            assertCalls(refreshes = listOf(FlagType.CYAN))

            finishRefresh()
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2, readPage = 5)
            assertFalse(recallListToTop())
            assertNull(consumeTopicReturnRecall())
        }
    }

    @Test
    fun `a topic return with auto refresh disabled recalls the list only when enabled`() = runTest {
        for (scrollTop in listOf(false, true)) {
            scenario(scrollTopOnTopicReturn = scrollTop) {
                startOnCyan()
                consumeRecallListToTop()
                leaveForTopic(stale = true, coldCatalogue = false)
                advance(121_000)
                disableAutoRefresh()

                returnFromTopic()

                assertCalls()
                assertFalse(recallListToTop())
                assertEquals(FlagTab.Cyan.takeIf { scrollTop }, consumeTopicReturnRecall())
            }
        }
    }

    @Test
    fun `a throttled topic return still recalls the list when enabled`() = runTest {
        for (scrollTop in listOf(false, true)) {
            scenario(scrollTopOnTopicReturn = scrollTop) {
                startOnCyan()
                consumeRecallListToTop()
                leaveForTopic(stale = true, coldCatalogue = false, read = false)
                advance(20_000)

                returnFromTopic()

                assertCalls()
                assertFalse(recallListToTop())
                assertEquals(FlagTab.Cyan.takeIf { scrollTop }, consumeTopicReturnRecall())
            }
        }
    }

    @Test
    fun `a topic return during an HFR pause still recalls the list when enabled`() = runTest {
        for (scrollTop in listOf(false, true)) {
            scenario(scrollTopOnTopicReturn = scrollTop) {
                startOnCyan()
                consumeRecallListToTop()
                leaveForTopic(stale = true, coldCatalogue = false)
                advance(20_000)
                block.value = HfrRestBlock(Instant.EPOCH.plusSeconds(35), 429)

                returnFromTopic()

                assertCalls()
                assertFalse(recallListToTop())
                assertEquals(FlagTab.Cyan.takeIf { scrollTop }, consumeTopicReturnRecall())
            }
        }
    }

    @Test
    fun `Super and DT returns recall their own list when enabled without refreshing flags`() = runTest {
        for (scrollTop in listOf(false, true)) {
            scenario(scrollTopOnTopicReturn = scrollTop) {
                startOnCyan()
                for (tab in listOf(FlagTab.Super, FlagTab.Dt)) {
                    visit(tab)
                    consumeRecallListToTop()
                    leaveForTopic(stale = true, coldCatalogue = false, read = false)

                    returnFromTopic()

                    assertCalls()
                    assertFalse(recallListToTop())
                    assertEquals(tab.takeIf { scrollTop }, consumeTopicReturnRecall())
                }
            }
        }
    }

    @Test
    fun `a DT return after ViewModel recreation keeps the ordinary tab landing when recall is disabled`() = runTest {
        val preferenceRead = CompletableDeferred<Unit>()
        scenario(beforeScrollTopCheck = { preferenceRead.await() }) {
            startOnCyan()
            visit(FlagTab.Dt)
            consumeRecallListToTop()
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            assertEquals(FlagTab.Dt, flagTopicReturn.pending?.tab)
            recreateViaTab { advance(20_000) }
            val ignoredTabs = ignored(NetworkTrigger.TAB)

            landAndResume()

            assertEquals(FlagTab.Cyan, selectedTab())
            assertEquals(ignoredTabs + 1, ignored(NetworkTrigger.TAB))
            assertCalls()
            assertFalse(recallListToTop())
            assertNull(consumeTopicReturnRecall())
            assertNull(flagTopicReturn.pending)

            preferenceRead.complete(Unit)
            settle()

            assertEquals(FlagTab.Cyan, selectedTab())
            assertEquals(ignoredTabs + 1, ignored(NetworkTrigger.TAB))
            assertCalls()
            assertFalse(recallListToTop())
            assertNull(consumeTopicReturnRecall())
        }
    }

    @Test
    fun `a recreated ViewModel restores Favorites before the preference loads and recalls it once enabled`() = runTest {
        val preferenceRead = CompletableDeferred<Unit>()
        scenario(scrollTopOnTopicReturn = true, beforeScrollTopCheck = { preferenceRead.await() }) {
            startOnCyan()
            visit(FlagTab.Favorite)
            assertCalls(refreshes = listOf(FlagType.FAVORITE))
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            recreateViaTab()

            landAndResume()

            assertCalls()
            assertEquals(FlagTab.Favorite, selectedTab())
            assertNull(consumeTopicReturnRecall())

            preferenceRead.complete(Unit)
            settle()

            assertCalls()
            assertEquals(FlagTab.Favorite, selectedTab())
            assertEquals(FlagTab.Favorite, consumeTopicReturnRecall())
        }
    }

    @Test
    fun `a recreated ViewModel restores and recalls DT once the preference loads as enabled`() = runTest {
        val preferenceRead = CompletableDeferred<Unit>()
        scenario(scrollTopOnTopicReturn = true, beforeScrollTopCheck = { preferenceRead.await() }) {
            startOnCyan()
            visit(FlagTab.Dt)
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            recreateViaTab()

            landAndResume()

            assertEquals(FlagTab.Cyan, selectedTab())
            assertNull(consumeTopicReturnRecall())

            preferenceRead.complete(Unit)
            settle()

            assertCalls()
            assertEquals(FlagTab.Dt, selectedTab())
            assertEquals(FlagTab.Dt, consumeTopicReturnRecall())
        }
    }

    @Test
    fun `switching away and back invalidates a DT return waiting for the preference`() = runTest {
        val preferenceRead = CompletableDeferred<Unit>()
        scenario(scrollTopOnTopicReturn = true, beforeScrollTopCheck = { preferenceRead.await() }) {
            startOnCyan()
            visit(FlagTab.Dt)
            leaveForTopic(stale = true, coldCatalogue = false, read = false)
            recreateViaTab()
            landAndResume()
            assertEquals(FlagTab.Cyan, selectedTab())

            selectTab(FlagTab.Super)
            selectTab(FlagTab.Cyan)
            preferenceRead.complete(Unit)
            settle()

            assertEquals(FlagTab.Cyan, selectedTab())
            assertNull(consumeTopicReturnRecall())
        }
    }

    @Test
    fun `switching tabs and back issues no topic return recall with either preference`() = runTest {
        for (scrollTop in listOf(false, true)) {
            scenario(scrollTopOnTopicReturn = scrollTop) {
                startOnCyan()

                selectTab(FlagTab.Super)
                landOnRoute()
                selectTab(FlagTab.Cyan)
                landOnRoute()

                assertNull(consumeTopicReturnRecall())
            }
        }
    }

    @Test
    fun `a first Red visit during a Cyan topic return refreshes Red once after Cyan`() = runTest {
        scenario {
            startOnCyan()
            leaveForTopic(stale = true, coldCatalogue = false)
            advance(20_000)
            val finishCyan = holdNextRefresh()
            returnFromTopic()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            selectTab(FlagTab.Red)
            landOnRoute()
            assertCalls()

            finishCyan()
            assertCalls(refreshes = listOf(FlagType.RED))
            assertPinned(FlagTab.Red, FlagType.RED, readPage = 5)

            selectTab(FlagTab.Cyan)
            landOnRoute()
            selectTab(FlagTab.Red)
            landOnRoute()
            assertCalls()
        }
    }

    @Test
    fun `a return through the category banner after ten seconds does not run an inventory`() = runTest {
        scenario {
            startOnCyan()
            advance(10_000)

            reopenOrdinaryRoute()
            landAndResume()

            assertCalls()
        }
    }

    @Test
    fun `remount and first resume share one inventory after either callback completes it`() = runTest {
        for (resumeFirst in listOf(false, true)) {
            scenario {
                startOnCyan()
                leaveForTopic(stale = true)
                advance(10_000)
                openTopicReturn()

                if (resumeFirst) resumeRoute() else landOnRoute()
                assertCalls(refreshes = listOf(FlagType.CYAN))

                // The second callback would also be due as a regular resume after two minutes.
                advance(130_000)
                if (resumeFirst) landOnRoute() else resumeRoute()
                assertCalls()
            }
        }
    }

    @Test
    fun `first resume loads flags once for the account switched after landing`() = runTest {
        scenario {
            landOnRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN)

            auth.value = AuthState.Authenticated("Other")
            settle()
            assertNull(flagsState())
            assertCalls()

            flags.serverReadPage = 7
            resumeRoute()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, readPage = 7)
        }
    }

    @Test
    fun `return joins a manual pull already in flight for the same type`() = runTest {
        scenario {
            startOnCyan()
            leaveForTopic(stale = true)
            advance(30_000)
            val finishPull = holdNextRefresh()
            pull()

            returnFromTopic()
            finishPull()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2, readPage = 5)
        }
    }

    @Test
    fun `a topic read during an inventory gets a refresh after that inventory on TAB arrival`() = runTest {
        scenario {
            startOnCyan()
            advance(6_000)
            val finishPull = holdNextRefresh()
            pull()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            readTopic()
            reopenOrdinaryRoute(fromTabSwitch = true)
            landAndResume()
            assertCalls()

            finishPull()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertEquals(FlagRefreshTrigger.RETURN_FROM_TOPIC, flags.refreshTriggers.last())
        }
    }

    @Test
    fun `a covering pull can finish while return admission is suspended`() = runTest {
        val cooldownCheck = CompletableDeferred<Unit>()
        var delayCooldownCheck = false
        scenario(beforeCooldownCheck = { if (delayCooldownCheck) cooldownCheck.await() }) {
            startOnCyan()
            leaveForTopic(stale = true)
            advance(30_000)
            val finishPull = holdNextRefresh()
            pull()

            delayCooldownCheck = true
            returnFromTopic()
            finishPull()
            cooldownCheck.complete(Unit)
            settle()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2, readPage = 5)
        }
    }

    @Test
    fun `a pull starting and finishing during the return wait covers the inventory`() = runTest {
        for (waitForPreference in listOf(false, true)) {
            val checkStarted = CompletableDeferred<Unit>()
            val releaseCheck = CompletableDeferred<Unit>()
            var suspendLanding = false
            val gate: suspend () -> Unit = {
                if (suspendLanding) {
                    checkStarted.complete(Unit)
                    releaseCheck.await()
                }
            }
            scenario(
                beforeAutoRefreshCheck = { if (waitForPreference) gate() },
                beforeCooldownCheck = { if (!waitForPreference) gate() },
            ) {
                startOnCyan()
                leaveForTopic(stale = true)
                advance(30_000)
                suspendLanding = true
                returnFromTopic()
                check(checkStarted.isCompleted)
                assertCalls()

                pull()
                assertCalls(refreshes = listOf(FlagType.CYAN))
                assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2, readPage = 5)

                releaseCheck.complete(Unit)
                settle()
                assertCalls()
            }
        }
    }

    @Test
    fun `Super and DT do not inventory any flags on return`() = runTest {
        scenario {
            startOnCyan()
            for (tab in listOf(FlagTab.Super, FlagTab.Dt)) {
                visit(tab)
                for (elapsed in listOf(10_000L, 130_000L)) {
                    leaveForTopic(stale = true)
                    advance(elapsed)
                    returnFromTopic()
                    assertCalls()
                }
            }
        }
    }

    @Test
    fun `resumes at ten and twenty seconds both stay inside the window`() = runTest {
        scenario {
            startOnCyan()
            repeat(2) {
                resumeAfter(10_000)
                assertCalls()
                assertPinned(FlagTab.Cyan, FlagType.CYAN)
            }
        }
    }

    @Test
    fun `resumes at thirty and ninety seconds are ignored while the one at 130 seconds refreshes`() = runTest {
        scenario {
            startOnCyan()

            val ignoredBeforeResume = ignored(NetworkTrigger.RESUME)
            resumeAfter(30_000)
            assertCalls()
            resumeAfter(60_000)
            assertCalls()
            resumeAfter(40_000)
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2)
            assertEquals(2, ignored(NetworkTrigger.RESUME) - ignoredBeforeResume)
        }
    }

    @Test
    fun `Cyan pull sends a request one second after a successful refresh`() = runTest {
        scenario {
            startOnCyan()
            val ignoredBefore = ignored(NetworkTrigger.PULL)
            advance(1_000)
            pull()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2)
            assertEquals(ignoredBefore, ignored(NetworkTrigger.PULL))
        }
    }

    @Test
    fun `Super pull refreshes the three backing types in order without observing them`() = runTest {
        scenario {
            startOnCyan()
            advance(30_000)
            visit(FlagTab.Super)
            assertCalls()

            pull()

            assertCalls(refreshes = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), sharedSweep = true)
            assertPinned(FlagTab.Super, FlagType.CYAN, explicitRefreshes = 2)
        }
    }

    @Test
    fun `Super pull shares the sticky sweep of a Cyan refresh already in flight`() = runTest {
        scenario {
            startOnCyan()
            advance(30_000)
            val finishCyan = holdNextRefresh()
            pull()

            visit(FlagTab.Super)
            pull()
            finishCyan()

            assertCalls(refreshes = listOf(FlagType.CYAN, FlagType.RED, FlagType.FAVORITE), sharedSweep = true)
            assertPinned(FlagTab.Super, FlagType.CYAN, explicitRefreshes = 2)
        }
    }

    @Test
    fun `a second pull for the same tab joins its in-flight refresh`() = runTest {
        scenario {
            startOnCyan()
            val finish = holdNextRefresh()
            val ignoredBefore = ignored(NetworkTrigger.PULL)
            pull()
            pull()
            finish()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertEquals(ignoredBefore + 1, ignored(NetworkTrigger.PULL))
            assertPinned(FlagTab.Cyan, FlagType.CYAN, explicitRefreshes = 2)
        }
    }

    @Test
    fun `Cyan pull sends a request one second after a failed refresh`() = runTest {
        scenario {
            startOnCyan()
            flags.failure = FlagsResult.Failure(IllegalStateException("Inventory failed"))
            pull()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertTrue(flagsState() is FlagsListUiState.Failure)
            assertEquals(Instant.EPOCH, lastSuccessfulRefreshAt())

            flags.failure = null
            advance(1_000)
            pull()

            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertTrue(flagsState() is FlagsListUiState.Success)
        }
    }

    @Test
    fun `retry sends a request one second after an incomplete refresh`() = runTest {
        scenario {
            startOnCyan()
            flags.incomplete = true
            pull()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            advance(1_000)
            retryWarning()

            assertCalls(refreshes = listOf(FlagType.CYAN))
        }
    }

    @Test
    fun `Super can pull immediately after a backing type completed`() = runTest {
        scenario {
            startOnCyan()
            visit(FlagTab.Super)

            pull()

            assertCalls(refreshes = FlagType.entries, sharedSweep = true)
            assertPinned(FlagTab.Super, FlagType.CYAN, explicitRefreshes = 2)
        }
    }

    @Test
    fun `an HFR pause silently blocks pulls and holds topic returns`() = runTest {
        scenario {
            startOnCyan()
            advance(3_000)
            val deadline = Instant.EPOCH.plusSeconds(45)
            block.value = HfrRestBlock(deadline, 429)
            settle()
            val ignoredBeforePull = ignored(NetworkTrigger.PULL)
            pull(expectAdmission = false)
            assertCalls()
            assertEquals(ignoredBeforePull + 1, ignored(NetworkTrigger.PULL))
            assertNoRefreshWarning()

            leaveForTopic(stale = true)
            val ignoredBefore = ignored(NetworkTrigger.RETURN_FROM_TOPIC)
            returnFromTopic()
            assertCalls()
            assertEquals(ignoredBefore + 1, ignored(NetworkTrigger.RETURN_FROM_TOPIC))

            advance(42_000)
            block.value = null
            settle()
            pull()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            landAndResume()
            assertCalls()
        }
    }

    @Test
    fun `changing account clears the automatic refresh window`() = runTest {
        scenario {
            startOnCyan()
            advance(5_000)
            auth.value = AuthState.Authenticated("Other")
            settle()
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))

            auth.value = AuthState.Authenticated("Third")
            settle()
            pull()
            assertCalls(refreshes = listOf(FlagType.CYAN))
        }
    }

    private suspend fun TestScope.scenario(
        beforeAutoRefreshCheck: suspend () -> Unit = {},
        beforeCooldownCheck: suspend () -> Unit = {},
        scrollTopOnTopicReturn: Boolean = false,
        beforeScrollTopCheck: suspend () -> Unit = {},
        block: suspend Scenario.() -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val auth = MutableStateFlow<AuthState>(AuthState.Authenticated("XaT"))
            val flags = RecordingFlagRepository(auth)
            val catalogue = RecordingCatalogue()
            val landingChecks = LandingChecks(
                beforeAutoRefreshCheck, beforeCooldownCheck, scrollTopOnTopicReturn, beforeScrollTopCheck,
            )
            val ignored = mutableMapOf<NetworkTrigger, Int>()
            val actions = NetworkActionRecorder { action, trigger, count ->
                if (action == NetworkAction.FLAG_REFRESH_IGNORED) {
                    ignored[trigger] = ignored.getOrDefault(trigger, 0) + count.toInt()
                }
            }
            val createViewModel = viewModelFactory(flags, catalogue.repository, auth, landingChecks, actions)
            val scenario = Scenario(this, createViewModel, flags, catalogue, auth, landingChecks, ignored)
            try {
                scenario.mount()
                // Eager observation starts before the first route effect.
                scenario.assertCalls()
                scenario.block()
            } finally {
                scenario.unmount()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.viewModelFactory(
        flags: FlagRepository,
        forum: ForumRepository,
        auth: MutableStateFlow<AuthState>,
        landingChecks: LandingChecks,
        actions: NetworkActionRecorder,
    ): (FlagTopicReturn, FlagRefreshCadence) -> FlagsViewModel {
        val preferences = mockk<UserPreferencesRepository> {
            every { observeShowDtSection() } returns flowOf(false)
            every { observeFunnyEmptyState() } returns flowOf(false)
            every { observeProxyConfig() } returns flowOf(ProxyConfig())
            every { observeAvatarAppearance() } returns flowOf(AvatarAppearance())
            every { observeFlagsAutoRefresh() } returns landingChecks.autoRefresh
            every { observeFlagsScrollTopOnTopicReturn() } returns landingChecks.scrollTopOnTopicReturn
            every { observeFlagsGroupByCategory() } returns flowOf(false)
            every { observeFlagsHideReadCategories() } returns flowOf(false)
            every { observeFlagsPerTabOverride() } returns flowOf(false)
            every { observeFlagsViewSettings(any()) } answers {
                flowOf(FlagsViewSettings(groupByCategory = false, unreadOnly = false))
            }
        }
        val superFavorites = mockk<SuperFavoriteRepository> {
            every { observeSuperFavorites() } answers {
                auth.map { state ->
                    val topic = SuperFavoriteTopic(CATEGORY_ID, PINNED_TOPIC_ID, "Pinned topic", subcat = null)
                    SuperFavoriteSnapshot((state as? AuthState.Authenticated)?.pseudo?.lowercase(), setOf(topic))
                }
            }
        }
        return { flagTopicReturn, cadence ->
            FlagsViewModel(
                authRepository = mockk<AuthRepository> {
                    every { observeAuthState() } returns auth
                },
                flagRepository = flags,
                forumRepository = forum,
                userPreferencesRepository = preferences,
                superFavoriteRepository = superFavorites,
                superFavoriteListMapper = SuperFavoriteListMapper(flags, forum, preferences),
                messagesRepository = mockk(),
                mpStorageRepository = mockk(),
                refreshCadence = cadence,
                flagTopicReturn = flagTopicReturn,
                externalScope = backgroundScope,
                refreshDiagnostics = FlagRefreshDiagnostics(DiagnosticsLog(), networkActions = actions),
                restAvailability = landingChecks,
            )
        }
    }

    private class LandingChecks(
        beforeAutoRefreshCheck: suspend () -> Unit,
        private val beforeCooldownCheck: suspend () -> Unit,
        scrollTopEnabled: Boolean,
        beforeScrollTopCheck: suspend () -> Unit,
    ) : HfrRestAvailability by HfrRestAvailability.Available {
        var autoRefreshEnabled = true
        val autoRefresh: Flow<Boolean> = flow {
            beforeAutoRefreshCheck()
            emit(autoRefreshEnabled)
        }
        val scrollTopOnTopicReturn: Flow<Boolean> = flow {
            beforeScrollTopCheck()
            emit(scrollTopEnabled)
        }
        override val block = MutableStateFlow<HfrRestBlock?>(null)
        override fun currentBlock() = block.value

        override suspend fun cooldownDeadline(): Instant? {
            beforeCooldownCheck()
            return block.value?.until
        }
    }

    @Suppress("LongParameterList") // Each input is shared with the scenario's ViewModel or collection scope.
    private class Scenario(
        private val scope: TestScope,
        private val createViewModel: (FlagTopicReturn, FlagRefreshCadence) -> FlagsViewModel,
        val flags: RecordingFlagRepository,
        private val catalogue: RecordingCatalogue,
        val auth: MutableStateFlow<AuthState>,
        private val landingChecks: LandingChecks,
        private val ignored: Map<NetworkTrigger, Int>,
    ) {
        val flagTopicReturn = FlagTopicReturn()
        private val cadence = FlagRefreshCadence(FlagRefreshClock { scope.testScheduler.currentTime * 1_000_000L })
        private var vm = createViewModel(flagTopicReturn, cadence)
        val rendered = mutableListOf<FlagsTabListUiState>()
        val block = landingChecks.block

        fun disableAutoRefresh() {
            landingChecks.autoRefreshEnabled = false
        }

        fun mount(fromTabSwitch: Boolean = false) {
            vm.viewModelScope.launch { vm.restBlock.collect() }
            vm.viewModelScope.launch { vm.flagsTabState.collect { rendered += it } }
            scope.runCurrent()
            vm.onRouteOpened(fromTabSwitch)
            scope.runCurrent()
        }

        fun unmount() {
            vm.viewModelScope.cancel()
            scope.runCurrent()
        }

        fun recreateViaTab(whileUnmounted: () -> Unit = {}) {
            unmount()
            whileUnmounted()
            rendered.clear()
            vm = createViewModel(flagTopicReturn, cadence)
            mount(fromTabSwitch = true)
        }

        fun ignored(trigger: NetworkTrigger): Int = ignored.getOrDefault(trigger, 0)

        fun assertNoRefreshWarning() = assertNull(vm.refreshWarning.value)

        fun advance(millis: Long) = scope.advanceTimeBy(millis)

        fun settle() = scope.runCurrent()

        fun startOnCyan() {
            landAndResume()
            assertCalls(refreshes = listOf(FlagType.CYAN))
            assertPinned(FlagTab.Cyan, FlagType.CYAN)
        }

        fun landAndResume() {
            vm.onRouteLanding()
            vm.onRouteResume()
            scope.runCurrent()
        }

        fun selectTab(tab: FlagTab) {
            vm.selectTab(tab)
            scope.runCurrent()
        }

        fun visit(tab: FlagTab) {
            selectTab(tab)
            vm.maybeAutoRefresh()
            scope.runCurrent()
        }

        fun leaveForTopic(stale: Boolean, coldCatalogue: Boolean = true, read: Boolean = true) {
            vm.onFlagOpened()
            vm.onRouteClosed()
            if (read) readTopic()
            catalogue.cold = coldCatalogue
            flags.serverReadPage = 5
            flags.expireSnapshot(FlagType.CYAN, keepRows = stale)
            scope.runCurrent()
        }

        fun leaveForCategory() = vm.onRouteClosed()

        fun readTopic(pseudo: String = "XaT") = cadence.recordTopicRead(pseudo, cadence.beginTopicRead())

        fun consumeRecallListToTop() = vm.consumeRecallListToTop()

        fun recallListToTop(): Boolean = vm.recallListToTop.value

        fun selectedTab(): FlagTab = vm.selectedTab.value

        fun consumeTopicReturnRecall(): FlagTab? =
            vm.topicReturnRecall.value?.also(vm::consumeTopicReturnRecall)?.tab

        fun reopenOrdinaryRoute(fromTabSwitch: Boolean = false) {
            vm.onRouteClosed()
            scope.runCurrent()
            vm.onRouteOpened(fromTabSwitch)
            scope.runCurrent()
        }

        fun openTopicReturn() {
            vm.onRouteOpened()
            scope.runCurrent()
        }

        fun landOnRoute() {
            vm.onRouteLanding()
            scope.runCurrent()
        }

        fun resumeRoute() {
            vm.onRouteResume()
            scope.runCurrent()
        }

        fun returnFromTopic() {
            openTopicReturn()
            landAndResume()
        }

        fun flagsState() = vm.flagsTabState.value.flagsState

        fun lastSuccessfulRefreshAt() = vm.flagsTabState.value.lastSuccessfulRefreshAt

        fun firstRender(account: String): FlagsListUiState? =
            rendered.first { it.forAccount(account) != null }.flagsState

        fun resumeAfter(millis: Long) {
            scope.advanceTimeBy(millis)
            vm.maybeAutoRefresh(FlagRefreshTrigger.RESUME)
            scope.runCurrent()
        }

        fun pull(expectAdmission: Boolean = true) {
            var admitted = false
            vm.pullRefresh { admitted = true }
            assertEquals(expectAdmission, admitted)
            scope.runCurrent()
            if (!expectAdmission) assertFalse(vm.isRefreshing.value)
        }

        fun retryWarning() {
            vm.retryRefreshWarning(requireNotNull(vm.refreshWarning.value))
            scope.runCurrent()
        }

        fun holdNextRefresh(): () -> Unit {
            val gate = CompletableDeferred<Unit>()
            flags.refreshGate = gate
            return {
                gate.complete(Unit)
                scope.runCurrent()
            }
        }

        fun assertCalls(
            refreshes: List<FlagType> = emptyList(),
            sharedSweep: Boolean = false,
        ) {
            assertEquals("cold catalogue or label fetches", 0, catalogue.requests)
            assertEquals("explicit refreshes", refreshes, flags.refreshes.toList())
            assertEquals("cold observation fetches", emptyList<FlagType>(), flags.initialObserves.toList())
            val sweepBatches = flags.pullBatches.map(::requireNotNull)
            assertEquals("sticky sweep batches", if (sharedSweep) 1 else refreshes.size, sweepBatches.distinct().size)
            flags.pullBatches.clear()
            flags.refreshes.clear()
            flags.initialObserves.clear()
        }

        fun displayedRow() = ((flagsState() as FlagsListUiState.Success).content as FlagsContent.Flat).rows.single()

        fun assertPinned(tab: FlagTab, type: FlagType, explicitRefreshes: Int = 1, readPage: Int = 4) {
            val tabState = vm.flagsTabState.value
            assertEquals(tab, tabState.tab)
            assertTrue("expected a rendered list, got $tabState", tabState.flagsState is FlagsListUiState.Success)
            val state = tabState.flagsState as FlagsListUiState.Success
            assertEquals(FlagRefreshStatus.COMPLETE, state.refreshStatus)
            val row = (state.content as FlagsContent.Flat).rows.single().flag
            val expected = pinnedFlag(type, INITIAL_ANCHOR + explicitRefreshes).copy(lastReadPage = readPage)
            assertEquals(expected, row)
            assertFalse(vm.isRefreshing.value)
            assertNull(vm.refreshWarning.value)
        }
    }

    private class RecordingCatalogue {
        var cold = false
        var requests = 0
            private set
        private val categories = ForumResult.Success(listOf(
            Category(id = CATEGORY_ID, name = "IA", forceSubcat = false, subcategoryCount = 1),
        ))
        private val subcategories = ForumResult.Success(listOf(SubCategory(1, "Projets", CATEGORY_ID)))
        val repository = mockk<ForumRepository> {
            every { observeCategories() } returns flow {
                if (cold) requests++
                emit(categories)
            }
            every { observeCachedCategories() } answers { flowOf(categories.takeUnless { cold }) }
            every { observeCachedSubcategories(CATEGORY_ID) } answers { flowOf(subcategories.takeUnless { cold }) }
            coEvery { refreshMissingSubcategories(any()) } coAnswers { if (cold) requests++ }
        }
    }

    private class RecordingFlagRepository(private val auth: MutableStateFlow<AuthState>) : FlagRepository {
        private data class Snapshot(val owner: String?, val result: FlagsResult)

        private val staleTypes = mutableSetOf<FlagType>()
        private val snapshots = FlagType.entries.associateWith { MutableStateFlow<Snapshot?>(null) }
        private val cacheUpdates = MutableSharedFlow<FlagType>(extraBufferCapacity = FlagType.entries.size)
        val refreshes = mutableListOf<FlagType>()
        val refreshTriggers = mutableListOf<FlagRefreshTrigger?>()
        val initialObserves = mutableListOf<FlagType>()
        val pullBatches = mutableListOf<FlagPullBatch?>()
        var incomplete = false
        var serverReadPage = 4
        var refreshGate: CompletableDeferred<Unit>? = null
        var cachedReadGate: CompletableDeferred<Unit>? = null
        var failure: FlagsResult.Failure? = null
        var beforeNextAdmission: ((String?) -> Unit)? = null
        var blocked = false
        private var isRefreshing = false

        override fun observe(type: FlagType): Flow<FlagsResult> = flow {
            val owner = currentAccount()
            if (cachedSuccess(type, owner) == null || type in staleTypes) {
                initialObserves += type
                emit(FlagsResult.Loading)
                publish(owner, pinnedFlag(type, INITIAL_ANCHOR))
            }
            emitAll(observeCached(type))
        }

        override fun observeCached(type: FlagType): Flow<FlagsResult> = flow {
            val owner = currentAccount()
            cachedReadGate?.await()
            emitAll(snapshots.getValue(type).map { it?.takeIf { it.owner == owner }?.result ?: FlagsResult.NotLoaded })
        }

        private fun currentAccount(): String? = (auth.value as? AuthState.Authenticated)?.pseudo

        private fun cachedSuccess(type: FlagType, owner: String?): FlagsResult.Success? =
            snapshots.getValue(type).value?.takeIf { it.owner == owner }?.result as? FlagsResult.Success

        fun expireSnapshot(type: FlagType, keepRows: Boolean) {
            staleTypes += type
            if (!keepRows) snapshots.getValue(type).value = null
        }

        override suspend fun refresh(type: FlagType, expectedAccount: String?): FlagsResult {
            val beforeAdmission = beforeNextAdmission
            beforeNextAdmission = null
            beforeAdmission?.invoke(expectedAccount)
            val owner = currentAccount()
            if (expectedAccount != null && owner?.lowercase() != expectedAccount) {
                throw CancellationException("Flags account changed before admission")
            }
            check(!isRefreshing) { "Expected sequential refreshes" }
            isRefreshing = true
            try {
                refreshes += type
                refreshTriggers += currentCoroutineContext()[FlagRefreshTrace]?.trigger
                pullBatches += currentCoroutineContext()[FlagPullBatch]
                val gate = refreshGate
                refreshGate = null
                gate?.await()
                yield()
                val failed = failure
                val previous = cachedSuccess(type, owner)
                return when {
                    failed != null -> failed.also { snapshots.getValue(type).value = Snapshot(owner, it) }
                    blocked -> publishBlocked(type, owner, requireNotNull(previous))
                    else -> {
                        val previousAnchor = previous?.flags?.single()?.lastPostReadId
                        val issue = if (incomplete) FlagRefreshIssue(paginationTruncated = true) else null
                        val updated = pinnedFlag(type, (previousAnchor ?: INITIAL_ANCHOR) + 1)
                            .copy(lastReadPage = serverReadPage)
                        publish(owner, updated, issue)
                    }
                }
            } catch (cancelled: CancellationException) {
                if (cachedSuccess(type, owner) == null && currentAccount() == owner) {
                    val interrupted = FlagsResult.Failure(IllegalStateException("Inventory interrupted"))
                    snapshots.getValue(type).value = Snapshot(owner, interrupted)
                }
                throw cancelled
            } finally {
                isRefreshing = false
            }
        }

        private fun publishBlocked(type: FlagType, owner: String?, cached: FlagsResult.Success): FlagsResult.Success =
            cached.copy(
                coverage = FlagCoverage(cached.coverage.categories.map { it.copy(failure = FlagFailureKind.BLOCKED) }),
                refreshStatus = FlagRefreshStatus.FAILED,
            ).also { snapshots.getValue(type).value = Snapshot(owner, it) }

        private suspend fun publish(owner: String?, flag: Flag, issue: FlagRefreshIssue? = null): FlagsResult.Success =
            FlagsResult.Success(listOf(flag), issue, coverage = FlagCoverage(
                listOf(FlagSource.BUCKET, FlagSource.STICKY).map {
                    FlagCategoryCoverage(flag.cat, it, Instant.EPOCH, Instant.EPOCH)
                },
            )).also {
                staleTypes.remove(flag.type)
                snapshots.getValue(flag.type).value = Snapshot(owner, it)
                cacheUpdates.emit(flag.type)
            }

        override fun observeCacheUpdates(types: Set<FlagType>): Flow<FlagType> = cacheUpdates.filter { it in types }

        override fun clearSessionCache() {
            snapshots.values.forEach { it.value = null }
        }

        override suspend fun findCachedFlag(cat: Int, topicId: Int): Flag? =
            FlagType.entries.asSequence().flatMap { cachedSuccess(it, currentAccount())?.flags.orEmpty().asSequence() }
                .firstOrNull { it.cat == cat && it.topicId == topicId }

        override suspend fun addFlag(
            context: FlagAddContext,
            expectedAccount: String,
            allowMove: Boolean,
            allowMarkUnread: Boolean,
        ): Result<Unit> {
            val owner = currentAccount()
            if (owner?.lowercase() != expectedAccount) return Result.failure(IllegalStateException("Account changed"))
            for ((type, flow) in snapshots) {
                val cached = cachedSuccess(type, owner) ?: continue
                val rows = cached.flags.map { row ->
                    if (row.cat == context.cat && row.topicId == context.topicId) {
                        row.afterFavoriteAdded(context)
                    } else {
                        row
                    }
                }
                staleTypes += type
                flow.value = Snapshot(owner, cached.copy(flags = rows))
                cacheUpdates.emit(type)
            }
            return Result.success(Unit)
        }

        private fun Flag.afterFavoriteAdded(context: FlagAddContext): Flag {
            val position = context.postIndex
            return if (isPositionStale || position == null || postsPerPage <= 0) {
                copy(
                    isFavorite = true,
                    isPositionStale = true,
                    favoriteResumePostId = context.numreponse,
                    hasUnread = false,
                    totalPages = maxOf(totalPages, context.page),
                    lastReadPage = context.page,
                    lastPosition = null,
                    lastPostReadId = null,
                )
            } else {
                val page = (position - 1) / postsPerPage + 1
                copy(
                    isFavorite = true,
                    hasUnread = position <= replyCount,
                    totalPages = maxOf(totalPages, page),
                    replyCount = maxOf(replyCount, position - 1),
                    lastReadPage = page,
                    lastPosition = position,
                    lastPostReadId = context.numreponse.toLong(),
                )
            }
        }

        override suspend fun removeFlag(flag: Flag, expectedAccount: String): Result<Unit> =
            error("Unexpected removeFlag")
        override suspend fun resolveFavorite(cat: Int, topicId: Int): Result<Boolean> =
            error("Unexpected resolveFavorite")
        override suspend fun findFlag(cat: Int, topicId: Int): FlagLookup = error("Unexpected findFlag")
    }

    private companion object {
        const val CATEGORY_ID = 32
        const val PINNED_TOPIC_ID = 1
        const val INITIAL_ANCHOR = 40_563L

        fun pinnedFlag(type: FlagType, lastPostReadId: Long) = Flag(
            cat = CATEGORY_ID,
            subcat = 1,
            topicId = PINNED_TOPIC_ID,
            title = "Pinned topic",
            totalPages = 7,
            replyCount = 172,
            type = type,
            isFavorite = type == FlagType.FAVORITE,
            hasUnread = type == FlagType.CYAN,
            lastReadPage = 4,
            lastPostReadId = lastPostReadId,
            firstPostAuthor = "",
            lastReplyAuthor = "",
            lastReplyAt = "",
        )
    }
}

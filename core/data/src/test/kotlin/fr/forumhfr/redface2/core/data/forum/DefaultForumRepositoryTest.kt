package fr.forumhfr.redface2.core.data.forum

import app.cash.turbine.test
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.diagnostics.FlagFetchTrace
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshDiagnostics
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshPhase
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshTrigger
import fr.forumhfr.redface2.core.domain.diagnostics.HfrCallOutcome
import fr.forumhfr.redface2.core.domain.diagnostics.HfrCallSummary
import fr.forumhfr.redface2.core.domain.diagnostics.HfrCatalogueTrace
import fr.forumhfr.redface2.core.domain.diagnostics.HfrClientRole
import fr.forumhfr.redface2.core.domain.diagnostics.HfrEndpoint
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.forum.FlagFilterBucket
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.network.HfrApiClient
import fr.forumhfr.redface2.core.network.HfrRestFlagBucket
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultForumRepositoryTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun `empty catalogue is not cached and the next request can retry - 984`() = runTest {
        val api = mockk<HfrApiClient>()
        val valid = fixture("rest_categories.json")
        val envelope = json.decodeFromString<RestListEnvelope<RestCategory>>(valid)
        val empty = json.encodeToString(envelope.copy(
            resource = envelope.resource.copy(resources = emptyList(), resultsCount = 0),
        ))
        coEvery { api.getCategories(any()) } returnsMany listOf(empty, valid)
        val repo = repository(api)
        val first = repo.getCategories(forceRefreshIfStale = true) as ForumResult.Success
        assertTrue(first.value.isEmpty())
        assertNull(repo.observeCachedCategories().first())
        val retried = repo.getCategories(forceRefreshIfStale = true) as ForumResult.Success
        assertEquals(19, retried.value.size)
        coVerify(exactly = 2) { api.getCategories(useAuth = false) }
    }

    @Test
    fun `categories cancellation propagates even when a stale fallback exists - 984`() = runTest {
        val cancellation = CancellationException("cancel catalogue")
        val api = mockk<HfrApiClient>()
        coEvery { api.getCategories(any()) } returns fixture("rest_categories.json")
        val initial = Instant.parse("2026-05-03T12:00:00Z")
        val clock = MutableClock(initial)
        val repo = repository(api, clock)
        assertTrue(repo.getCategories(forceRefreshIfStale = true) is ForumResult.Success)
        clock.advance(java.time.Duration.ofDays(2))
        coEvery { api.getCategories(any()) } throws cancellation

        assertCancellation(cancellation,
            runCatching { repo.getCategories(forceRefreshIfStale = true) }.exceptionOrNull())
    }

    @Test
    fun `subcategories cancellation is not converted to Failure - 984`() = runTest {
        val cancellation = CancellationException("cancel subcategories")
        val api = mockk<HfrApiClient>()
        coEvery { api.getSubcategories(13) } throws cancellation
        assertCancellation(cancellation,
            runCatching { repository(api).refreshSubcategories(13) }.exceptionOrNull())
    }

    @Test
    fun subcategoryWaveStopsOn429() = runTest {
        val categories = (1..15).toList()
        val forumCat = 23
        val refusal = CompletableDeferred<Unit>()
        val forumResponse = CompletableDeferred<Unit>()
        val calls = mutableListOf<Int>()
        var inFlight = 0
        var peak = 0
        var refuse = true
        val response = fixture("rest_subcategories_cat13.json")
        val api = mockk<HfrApiClient> {
            coEvery { getSubcategories(any()) } coAnswers {
                val cat = firstArg<Int>()
                calls += cat
                peak = maxOf(peak, ++inFlight)
                try {
                    if (cat == forumCat) forumResponse.await()
                    if (cat == categories.first() && refuse) {
                        refusal.await()
                        throw HfrRestBlockedException(429)
                    }
                    response
                } finally {
                    inFlight--
                }
            }
        }
        val repo = DefaultForumRepository(api, json, StandardTestDispatcher(testScheduler), Clock.systemUTC(),
            backgroundScope)
        val forumRead = async { repo.observeSubcategories(forumCat).first { it != ForumResult.Loading } }
        runCurrent()
        val wave = async { repo.refreshMissingSubcategories(categories) }
        runCurrent()
        try {
            assertEquals(listOf(forumCat, categories.first()), calls)
            assertEquals(2, peak)

            refusal.complete(Unit)
            runCurrent()
            assertTrue(wave.isCompleted)
            wave.await()
            repeat(2) { assertNull(repo.observeCachedSubcategories(categories[1]).first()) }
            assertEquals(listOf(forumCat, categories.first()), calls)
        } finally {
            refusal.complete(Unit)
            forumResponse.complete(Unit)
        }
        assertTrue(forumRead.await() is ForumResult.Success)

        refuse = false
        calls.clear()
        repo.refreshMissingSubcategories(categories)
        assertEquals(categories.toSet(), calls.toSet())
        assertEquals(categories.size, calls.size)
        assertEquals(2, peak)
    }

    @Test
    fun `Flags reuses cached subcategory names after their Forum TTL`() = runTest {
        val api = mockk<HfrApiClient>()
        coEvery { api.getSubcategories(13) } returns fixture("rest_subcategories_cat13.json")
        val clock = MutableClock(Instant.EPOCH)
        val repo = repository(api, clock)
        repo.refreshSubcategories(13)
        clock.advance(java.time.Duration.ofHours(7))

        repo.refreshMissingSubcategories(listOf(13))

        assertTrue(repo.observeCachedSubcategories(13).first() is ForumResult.Success)
        coVerify(exactly = 1) { api.getSubcategories(13) }
    }

    @Test
    fun `overlapping Flags waves and Forum share one cold subcategory read`() = runTest {
        val release = CompletableDeferred<Unit>()
        val api = mockk<HfrApiClient>()
        coEvery { api.getSubcategories(13) } coAnswers {
            release.await()
            fixture("rest_subcategories_cat13.json")
        }
        val repo = repository(api)
        val firstWave = async { repo.refreshMissingSubcategories(listOf(13)) }
        runCurrent()
        val secondWave = async { repo.refreshMissingSubcategories(listOf(13)) }
        val forum = async { repo.observeSubcategories(13).first { it != ForumResult.Loading } }
        runCurrent()
        coVerify(exactly = 1) { api.getSubcategories(13) }
        assertFalse(secondWave.isCompleted)
        assertFalse(forum.isCompleted)

        release.complete(Unit)
        firstWave.await()
        secondWave.await()
        assertTrue(forum.await() is ForumResult.Success)
        coVerify(exactly = 1) { api.getSubcategories(13) }
    }

    @Test
    fun `topic list cancellation is not converted to Failure - 984`() = runTest {
        val cancellation = CancellationException("cancel topics")
        val api = mockk<HfrApiClient>()
        coEvery {
            api.getTopicList(cat = 13, subcat = null, page = 1, resultsPerPage = any(), useAuth = true)
        } throws cancellation
        assertCancellation(cancellation,
            runCatching { repository(api).refreshTopicList(13, null, 1) }.exceptionOrNull())
    }

    @Test
    fun `observeCategories emits Loading then Success on the first subscription`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        repo.observeCategories().test {
            assertEquals(ForumResult.Loading, awaitItem())
            val success = awaitItem() as ForumResult.Success
            assertEquals(19, success.value.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `categories cache replays Success without re-fetching`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }
        // Second observer must reuse the cached payload — no second network call.
        repo.observeCategories().test {
            val cached = awaitItem() as ForumResult.Success
            assertEquals(19, cached.value.size)
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `observeCachedCategories emits null on cold cache without fetching`() = runTest {
        val apiClient = mockk<HfrApiClient>(relaxed = true)
        val repo = repository(apiClient)

        repo.observeCachedCategories().test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 0) { apiClient.getCategories(any()) }
    }

    @Test
    fun `observeCachedCategories emits a warmed cache without fetching again`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }

        repo.observeCachedCategories().test {
            val cached = awaitItem() as ForumResult.Success
            assertEquals(19, cached.value.size)
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `concurrent cold observers coalesce into a single categories fetch`() = runTest {
        // Two collectors subscribe before either fetch completes (the gate keeps the first
        // getCategories suspended). Without the single-flight mutex both would see a cold
        // cache and each fire getCategories — the classic #179 cold-start double-fetch
        // (FlagsViewModel grouping + DefaultFlagRepository.loadCategories racing).
        val gate = CompletableDeferred<Unit>()
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } coAnswers {
                gate.await()
                fixture("rest_categories.json")
            }
        }
        val repo = repository(apiClient)

        val first = async { repo.observeCategories().first { it is ForumResult.Success } }
        val second = async { repo.observeCategories().first { it is ForumResult.Success } }
        runCurrent() // let both collectors reach the (cold) fetch branch and the mutex

        gate.complete(Unit)
        val firstResult = first.await() as ForumResult.Success
        val secondResult = second.await() as ForumResult.Success

        assertEquals(19, firstResult.value.size)
        assertEquals(19, secondResult.value.size)
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `refreshes joining an observer catalogue load retain its shared transport summary - 984`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } coAnswers {
                val catalogue = currentCoroutineContext()[HfrCatalogueTrace]
                assertNotNull(catalogue)
                // The observer starts without a FlagFetchTrace, just like the grouping collector.
                assertNull(currentCoroutineContext()[FlagFetchTrace])
                gate.await()
                catalogue!!.call(HfrCallSummary(
                    id = 1, endpoint = HfrEndpoint(HfrEndpoint.Family.CATEGORIES), role = HfrClientRole.ANON,
                    refreshId = null, phase = FlagRefreshPhase.CATALOGUE, waitMs = 0, dnsMs = 100,
                    connectMs = 200, tlsMs = 150, headersSentToReceivedMs = 1_900, bodyMs = 100,
                    totalMs = 2_300, status = 200, protocol = "h2", reusedConnection = false,
                    inFlightAtStart = 1, outcome = HfrCallOutcome.OK,
                ))
                fixture("rest_categories.json")
            }
        }
        val repo = repository(apiClient)
        val observer = async { repo.observeCategories().first { it is ForumResult.Success } }
        runCurrent()
        val log = DiagnosticsLog()
        val trace = FlagRefreshDiagnostics(log).begin(FlagRefreshTrigger.PULL, listOf(FlagType.CYAN, FlagType.RED))
        val fetches = listOf(FlagType.CYAN, FlagType.RED).map { FlagFetchTrace(trace.id, it) }
        val waiters = fetches.map { fetch ->
            async { withContext(trace + fetch) { repo.getCategories(forceRefreshIfStale = true) } }
        }
        runCurrent()
        waiters.forEach { assertFalse(it.isCompleted) }
        gate.complete(Unit)
        assertTrue(observer.await() is ForumResult.Success)
        waiters.forEach { assertTrue(it.await() is ForumResult.Success) }
        fetches.forEach { fetch ->
            assertTrue(fetch.joinedCatalogue())
            val call = fetch.callSnapshot().single()
            assertEquals(trace.id, call.refreshId)
            assertEquals(fetch.type, call.flagType)
            trace.attach(fetch, false)
            trace.result(fetch.type, fetch)
            fetch.markFinished()
        }
        trace.published()
        trace.finish()

        val summary = log.entries.value.last().message
        listOf("catalogue=joined", "calls=1 ", "catalogueCallMs=2300", "dnsMs=100", "connectMs=200").forEach {
            assertTrue(summary, summary.contains(it))
        }
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
        // An ordinary later cache hit must not be attributed the previous load's HTTP time.
        val cachedFetch = FlagFetchTrace(99, FlagType.FAVORITE)
        withContext(cachedFetch) { repo.getCategories(forceRefreshIfStale = true) }
        assertTrue(cachedFetch.callSnapshot().isEmpty())
    }

    @Test
    fun `network failure propagates as Failure with the original cause`() = runTest {
        val boom = IllegalStateException("HFR explosé")
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } throws boom
        }
        val repo = repository(apiClient)

        repo.observeCategories().test {
            awaitItem() // Loading
            val failure = awaitItem() as ForumResult.Failure
            assertEquals(boom, failure.cause)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refreshCategories rebroadcasts Loading then a fresh Success`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        repo.observeCategories().test {
            awaitItem() // initial Loading
            awaitItem() // initial Success
            repo.refreshCategories()
            assertEquals(ForumResult.Loading, awaitItem())
            assertTrue(awaitItem() is ForumResult.Success)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `category updates mark only the explicit refresh emissions`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        repo.observeCategoryUpdates().test {
            assertFalse(awaitItem().isRefresh)
            val initial = awaitItem()
            assertTrue(initial.result is ForumResult.Success)
            assertFalse(initial.isRefresh)

            repo.refreshCategories()
            val loading = awaitItem()
            assertEquals(ForumResult.Loading, loading.result)
            assertTrue(loading.isRefresh)
            val refreshed = awaitItem()
            assertEquals(initial.result, refreshed.result)
            assertTrue(refreshed.isRefresh)
        }

        coVerify(exactly = 2) { apiClient.getCategories(useAuth = false) }
    }

    @Test
    fun `observeCachedSubcategories emits null on cold cache without fetching`() = runTest {
        val apiClient = mockk<HfrApiClient>(relaxed = true)
        val repo = repository(apiClient)

        repo.observeCachedSubcategories(13).test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 0) { apiClient.getSubcategories(any()) }
    }

    @Test
    fun `observeCachedSubcategories emits a warmed cache without fetching again`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getSubcategories(cat = 13) } returns fixture("rest_subcategories_cat13.json")
        }
        val repo = repository(apiClient)

        repo.observeSubcategories(13).test {
            assertEquals(ForumResult.Loading, awaitItem())
            val success = awaitItem() as ForumResult.Success
            assertEquals(15, success.value.size)
            cancelAndIgnoreRemainingEvents()
        }

        repo.observeCachedSubcategories(13).test {
            val cached = awaitItem() as ForumResult.Success
            assertEquals(15, cached.value.size)
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) { apiClient.getSubcategories(cat = 13) }
    }

    @Test
    fun `prefetchTopicList issues an unauthenticated REST request`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getTopicList(cat = 23, subcat = 550, page = 2, resultsPerPage = 50, useAuth = false)
            } returns fixture("rest_topics_cat23_subcat550_p1.json")
        }
        val repo = repository(apiClient)

        repo.prefetchTopicList(cat = 23, subcat = 550, page = 2)

        // Cookie-bearing path must NOT be invoked. ADR-003 § Prefetch makes this
        // the inviolable rule: a prefetch with `useAuth = true` would silently
        // mark drapeaux as read on HFR.
        coVerify(exactly = 1) {
            apiClient.getTopicList(cat = 23, subcat = 550, page = 2, resultsPerPage = 50, useAuth = false)
        }
        coVerify(exactly = 0) {
            apiClient.getTopicList(any(), any(), any(), any(), useAuth = true)
        }
    }

    @Test
    fun `prefetchTopicList swallows network failures`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getTopicList(any(), any(), any(), any(), useAuth = false)
            } throws IllegalStateException("HFR éteint")
        }
        val repo = repository(apiClient)

        // Best-effort prefetch — must not bubble up. The screen's authenticated
        // observeTopicList will fail visibly later if HFR is really down.
        repo.prefetchTopicList(cat = 23, subcat = 550, page = 2)
    }

    @Test
    fun `categories cache replays past CachePolicy categories TTL when stale`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val mutableClock = MutableClock(Instant.parse("2026-04-26T18:00:00Z"))
        val repo = repository(apiClient, clock = mutableClock)

        // Warm the cache.
        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }
        // Advance past the 24h categories TTL — the next observer should re-fetch.
        mutableClock.advance(java.time.Duration.ofHours(25))
        repo.observeCategories().test {
            // First emission is the still-cached (stale) Success — UX-preserving so
            // the screen does not flash through Loading. Then Loading + a fresh Success.
            awaitItem() as ForumResult.Success
            assertEquals(ForumResult.Loading, awaitItem())
            assertTrue(awaitItem() is ForumResult.Success)
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 2) { apiClient.getCategories(any()) }
    }

    @Test
    fun `getCategories returns the fresh cache without a network fetch`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        // Warm the cache (one network fetch).
        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }

        val forced = repo.getCategories(forceRefreshIfStale = true)
        val unforced = repo.getCategories(forceRefreshIfStale = false)

        // A fresh cache is served from memory regardless of the flag — same cached value, single fetch.
        val cachedValue = (forced as ForumResult.Success).value
        assertTrue("the cached categories must be non-empty", cachedValue.isNotEmpty())
        assertEquals(cachedValue, (unforced as ForumResult.Success).value)
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `getCategories degrades to the stale cache when the forced refresh fails`() = runTest {
        // #251 follow-up (code review) — when the forced refresh hits a transient categories-endpoint
        // failure but a stale cache exists, getCategories must DEGRADE to last-known-good rather than
        // failing the caller (the flags fan-out would otherwise blank the whole Drapeaux screen on a
        // momentary outage). A cold cache, having nothing to fall back to, still surfaces the Failure.
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json") andThenThrows
                java.io.IOException("offline")
        }
        val mutableClock = MutableClock(Instant.parse("2026-04-26T18:00:00Z"))
        val repo = repository(apiClient, clock = mutableClock)

        // Warm the cache (1st network call succeeds), then age it past the 24h TTL.
        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }
        mutableClock.advance(java.time.Duration.ofHours(25))

        // Forced refresh fires the 2nd network call which throws → degrade to the stale cache.
        val result = repo.getCategories(forceRefreshIfStale = true)

        assertTrue("expected degraded Success (last-known-good), got $result", result is ForumResult.Success)
        assertTrue((result as ForumResult.Success).value.isNotEmpty())
        coVerify(exactly = 2) { apiClient.getCategories(any()) }
    }

    @Test
    fun `getCategories forces a network re-fetch when the cache is stale - 251`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val mutableClock = MutableClock(Instant.parse("2026-04-26T18:00:00Z"))
        val repo = repository(apiClient, clock = mutableClock)

        // Warm the cache, then age it past the 24h categories TTL.
        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }
        mutableClock.advance(java.time.Duration.ofHours(25))

        val result = repo.getCategories(forceRefreshIfStale = true)

        assertTrue("expected Success, got $result", result is ForumResult.Success)
        // #251 — a stale catalogue must be re-fetched so a category added to HFR after the cache
        // was warmed is enumerated. Two fetches total: the warm + this forced refresh.
        coVerify(exactly = 2) { apiClient.getCategories(any()) }
    }

    @Test
    fun `getCategories returns the stale cache without fetch when force is false`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val mutableClock = MutableClock(Instant.parse("2026-04-26T18:00:00Z"))
        val repo = repository(apiClient, clock = mutableClock)

        repo.observeCategories().test {
            awaitItem() // Loading
            awaitItem() // Success
            cancelAndIgnoreRemainingEvents()
        }
        mutableClock.advance(java.time.Duration.ofHours(25))

        val result = repo.getCategories(forceRefreshIfStale = false)

        assertTrue("expected Success, got $result", result is ForumResult.Success)
        // Caller tolerated staleness — no extra round-trip beyond the warm.
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `getCategories fetches on a cold cache`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery { getCategories(any()) } returns fixture("rest_categories.json")
        }
        val repo = repository(apiClient)

        val result = repo.getCategories(forceRefreshIfStale = false)

        assertTrue("expected Success, got $result", result is ForumResult.Success)
        coVerify(exactly = 1) { apiClient.getCategories(any()) }
    }

    @Test
    fun `observeTopicList wires the page to the apiClient call`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getTopicList(cat = 23, subcat = 550, page = 1, resultsPerPage = 50, useAuth = true)
            } returns fixture("rest_topics_cat23_subcat550_p1.json")
        }
        val repo = repository(apiClient)

        repo.observeTopicList(cat = 23, subcat = 550, page = 1).test {
            assertEquals(ForumResult.Loading, awaitItem())
            val success = awaitItem() as ForumResult.Success
            assertTrue(success.value.topics.isNotEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 1) {
            apiClient.getTopicList(cat = 23, subcat = 550, page = 1, resultsPerPage = 50, useAuth = true)
        }
    }

    @Test
    fun `a silent listing refresh broadcasts only successes to both open categories`() = runTest {
        val api = mockk<HfrApiClient>()
        val page = fixture("rest_topics_cat23_subcat550_p1.json")
        var offline = false
        coEvery { api.getTopicList(23, 550, 1, 50, useAuth = true) } coAnswers {
            if (offline) throw java.io.IOException()
            page
        }
        val repo = repository(api)
        val listing = repo.observeTopicList(23, 550, 1)
        listing.test {
            val first = this
            assertEquals(ForumResult.Loading, awaitItem())
            assertTrue(awaitItem() is ForumResult.Success)
            listing.test {
                assertEquals(ForumResult.Loading, awaitItem())
                assertTrue(awaitItem() is ForumResult.Success)
                offline = true
                repo.refreshTopicList(23, 550, 1, silent = true)
                runCurrent()
                first.expectNoEvents()
                expectNoEvents()
                offline = false
                repo.refreshTopicList(23, 550, 1, silent = true)
                assertTrue(first.awaitItem() is ForumResult.Success)
                assertTrue(awaitItem() is ForumResult.Success)
                cancelAndIgnoreRemainingEvents()
            }
            cancelAndIgnoreRemainingEvents()
        }
        coVerify(exactly = 4) { api.getTopicList(23, 550, 1, 50, useAuth = true) }
    }

    @Test
    fun `getFlagFilteredTopics maps the participated bucket to a TopicListPage`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getCategoryFlagTopics(
                    cat = 23,
                    bucket = HfrRestFlagBucket.PARTICIPATED,
                    subcat = null,
                    page = any(),
                    resultsPerPage = any(),
                    useAuth = true,
                )
            } returns fixture("rest_cat23_participated.json")
        }
        val repo = repository(apiClient)

        val result = repo.getFlagFilteredTopics(cat = 23, subcat = null, bucket = FlagFilterBucket.PARTICIPATED)

        assertTrue("expected Success, got $result", result is ForumResult.Success)
        val page = (result as ForumResult.Success).value
        assertEquals(23, page.cat)
        assertTrue("the bucket fixture should map at least one topic", page.topics.isNotEmpty())
    }

    @Test
    fun `getFlagFilteredTopics forwards the subcat and bucket to the api client`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getCategoryFlagTopics(
                    cat = 23,
                    bucket = HfrRestFlagBucket.FAVORITES,
                    subcat = 550,
                    page = any(),
                    resultsPerPage = any(),
                    useAuth = true,
                )
            } returns fixture("rest_cat23_participated.json")
        }
        val repo = repository(apiClient)

        repo.getFlagFilteredTopics(cat = 23, subcat = 550, bucket = FlagFilterBucket.FAVORITES)

        coVerify(exactly = 1) {
            apiClient.getCategoryFlagTopics(
                cat = 23,
                bucket = HfrRestFlagBucket.FAVORITES,
                subcat = 550,
                page = any(),
                resultsPerPage = any(),
                useAuth = true,
            )
        }
    }

    @Test
    fun `getFlagFilteredTopics returns Failure on a network error`() = runTest {
        val apiClient = mockk<HfrApiClient> {
            coEvery {
                getCategoryFlagTopics(any(), any(), any(), any(), any(), any())
            } throws RuntimeException("boom")
        }
        val repo = repository(apiClient)

        val result = repo.getFlagFilteredTopics(cat = 23, subcat = null, bucket = FlagFilterBucket.READ)

        assertTrue("expected Failure, got $result", result is ForumResult.Failure)
    }

    private fun assertCancellation(expected: CancellationException, actual: Throwable?) {
        assertTrue("CancellationException must propagate, got $actual", actual is CancellationException)
        assertEquals(expected.message, actual?.message)
    }

    private fun TestScope.repository(
        apiClient: HfrApiClient,
        clock: Clock = Clock.fixed(Instant.parse("2026-04-26T18:00:00Z"), ZoneOffset.UTC),
    ): DefaultForumRepository =
        DefaultForumRepository(
            apiClient = apiClient,
            json = json,
            ioDispatcher = UnconfinedTestDispatcher(),
            clock = clock,
            applicationScope = backgroundScope,
        )

    /**
     * A minimal mutable [Clock] whose [Clock.instant] result can be advanced at
     * test time. Avoids depending on the deprecated `Clock.offset` chain or
     * MockK shadowing for a one-off helper.
     */
    private class MutableClock(private var current: Instant) : Clock() {
        override fun getZone(): java.time.ZoneId = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId): Clock = this
        override fun instant(): Instant = current
        fun advance(duration: java.time.Duration) {
            current = current.plus(duration)
        }
    }

    private fun fixture(name: String): String {
        val resource = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "fixture missing: $name"
        }
        return resource.bufferedReader().use { it.readText() }
    }
}

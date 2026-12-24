package fr.forumhfr.redface2.core.data.flags

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.forumhfr.redface2.core.data.forum.DefaultForumRepository
import fr.forumhfr.redface2.core.data.forum.RestCategory
import fr.forumhfr.redface2.core.data.forum.RestListEnvelope
import fr.forumhfr.redface2.core.data.forum.RestTopic
import fr.forumhfr.redface2.core.data.preferences.DataStoreUserPreferencesRepository
import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.database.dao.FlagDao
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshDiagnostics
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.flags.FlagPullBatch
import fr.forumhfr.redface2.core.domain.flags.FlagLookup
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCadence
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshClock
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.flags.FlagsResult
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.network.FlagReadClock
import fr.forumhfr.redface2.core.network.FlagReadExecutor
import fr.forumhfr.redface2.core.network.FlagReadJitter
import fr.forumhfr.redface2.core.network.FlagReadLimiter
import fr.forumhfr.redface2.core.network.HfrApiClient
import fr.forumhfr.redface2.core.network.HfrRestPause
import fr.forumhfr.redface2.core.network.HfrRestFlagBucket
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.Closeable
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Request budgets with 20 categories. Scenarios using the wire harness count exchanges received
 * by MockWebServer. The other scenarios count application calls and measure their peak in flight.
 *
 * | Operation | Requests before → after | Peak before → after |
 * | --- | ---: | ---: |
 * | CYAN refresh, cold / warm catalogue | 41 / 40 → 41 / 40 | 15 / 15 → 5 / 5 |
 * | CYAN initial observe, then landing refresh, then warm observe | 41 + 40 + 0 → 41 + 40 + 0 | 15 → 5 |
 * | CYAN cold refresh admitted before observation | 41 shared → 41 shared | 15 → 5 |
 * | First RED / FAVORITE observation after a completed sweep, then landing refresh | 20 + 40 → 20 + 40 each | 15 → 5 |
 * | Super pull, warm catalogue | 120 → 80 | 15 → 5 |
 * | Refused pull or banner/snackbar retry within 30 s, one type / Super | 40 / 120 → 0 / 0 | 15 → 0 |
 * | Resume at 30 s then 90 s then 130 s from the first refresh | 40 + 40 + 40 → 0 + 0 + 40 | 15 → 5 |
 * | One Apache 403 amid other HTTP failures, then a healthy pull after expiry | 20 + 40 → 5 + 40 | 15 → 5 |
 * | Apache 403, warm catalogue, detecting pull | 20 → 5 | 15 → 5 |
 * | Apache 403, cold catalogue, two pulls | 1 + 1 → 1 + 0 | 1 → 1 |
 *
 * | HTTP 429 with Retry-After, cold catalogue, two pulls | 1 + 1 → 1 + 0 | 1 → 1 |
 * | Pull during an active cooldown, warm / cold catalogue | 20 / 1 → 0 / 0 | 15 / 1 → 0 / 0 |
 * | Cold RED observation during the pause | 1 → 0 | 1 → 0 |
 * | Subcategories during the pause | 1 → 1 | 1 → 1 |
 * | findFlag, cold catalogue / cached hit | 5 / 0 → 5 / 0 | 3 / 0 → 3 / 0 |
 * | resolveFavorite, sticky hit / memo hit | 2 / 0 → 2 / 0 | 1 / 0 → 1 / 0 |
 * | Subcategory names, cold / cached subscription | 1 / 0 → 1 / 0 | 1 / 0 → 1 / 0 |
 * | CYAN refresh, persisted LEGACY with N = 5, cold catalogue | 41 → 41 | 20 → 5 |
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class FlagRequestBudgetTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val catalogue = json.decodeFromString<RestListEnvelope<RestCategory>>(fixture("rest_categories.json"))
    private val categories = catalogue.resource.resources + RestCategory(id = IA, name = "IA")
    private val categoryIds = categories.map { it.id }.toSet()

    @Test
    fun `CYAN refresh pays for the catalogue once and sweeps each category on both pulls`() = runTest {
        repositories(wire = true) {
            val cold = request { flags.refresh(FlagType.CYAN) }
            assertComplete(cold, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 1, peak = 5)

            val warm = request { flags.refresh(FlagType.CYAN) }
            assertEquals(cold, warm)
            assertSweep("participated", catalogueCalls = 0, peak = 5)
        }
    }

    @Test
    fun `initial observe that settles before landing pays for a second sweep on refresh`() = runTest {
        repositories {
            val cold = request { flags.observe(FlagType.CYAN).first { it != FlagsResult.Loading } }
            assertComplete(cold, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 1, peak = 5)

            val refreshed = request { flags.refresh(FlagType.CYAN) }
            assertComplete(refreshed, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 0, peak = 5)

            assertEquals(refreshed, request { flags.observe(FlagType.CYAN).first() })
            assertBudget(RequestCounts(), peak = 0)
        }
    }

    @Test
    fun `cold observation joins a refresh that opened its sweep first`() = runTest {
        repositories {
            request {
                coroutineScope {
                    val refresh = async(start = CoroutineStart.UNDISPATCHED) { flags.refresh(FlagType.CYAN) }
                    val observed = flags.observe(FlagType.CYAN).first { it != FlagsResult.Loading }
                    val refreshed = refresh.await()
                    assertComplete(refreshed, FlagType.CYAN)
                    assertEquals(refreshed, observed)
                }
            }
            assertSweep("participated", catalogueCalls = 1, peak = 5)
        }
    }

    @Test
    fun `first RED and FAVORITE observations reuse the preceding tab's sticky sweep`() = runTest {
        repositories {
            primeCyan()

            for ((type, bucket) in listOf(FlagType.RED to "read", FlagType.FAVORITE to "favorites")) {
                val observed = request { flags.observe(type).first { it != FlagsResult.Loading } }
                assertComplete(observed, type)
                assertBucketsOnly(bucket)

                assertComplete(request { flags.refresh(type) }, type)
                assertSweep(bucket, catalogueCalls = 0, peak = 5)
            }
        }
    }

    @Test
    fun `Super pull refreshes three buckets with one shared sticky sweep`() = runTest {
        repositories(wire = true) {
            warmCatalogue()
            val batch = listOf(
                FlagType.CYAN to "participated",
                FlagType.RED to "read",
                FlagType.FAVORITE to "favorites",
            )
            request {
                withContext(FlagPullBatch()) {
                    for ((type, bucket) in batch) {
                        assertComplete(flags.refresh(type), type)
                        if (type == FlagType.CYAN) assertSweep(bucket, catalogueCalls = 0, peak = 5)
                        else assertBucketsOnly(bucket)
                    }
                }
            }
        }
    }

    @Test
    fun `cached observation on return costs one ordinary inventory with or without a covering pull`() = runTest {
        for (withCachedRow in listOf(false, true)) {
            for (pullInFlight in listOf(false, true)) {
                repositories(wire = true) {
                    val envelope = decodeFlagPage(json, fixture("rest_cat23_participated.json"))
                    val cachedFlag = RestFlagMappers.toFlags(envelope, FlagType.CYAN, fallbackCat = 23)
                        .single { it.topicId == 35395 }
                    if (withCachedRow) {
                        val old = Instant.parse("2026-11-25T12:00:00Z")
                        val row = cachedFlag.toEntity("xat", old, FlagSource.BUCKET)
                        dao.replaceSnapshot("xat", FlagType.CYAN, FlagCacheSnapshot(listOf(row), emptyList()))
                    }

                    // The HTTP dispatcher holds the pull on its first wave until the return joins it.
                    val pull = if (pullInFlight) start { flags.refresh(FlagType.CYAN) } else null
                    val displayed = mutableListOf<FlagsResult>()
                    val observer = scope.backgroundScope.launch {
                        combine(
                            flags.observeCached(FlagType.CYAN),
                            forum.observeCachedCategories(),
                            forum.observeCachedSubcategories(23),
                        ) { result, _, _ -> result }.collect { displayed += it }
                    }
                    try {
                        scope.runCurrent()
                        // Cached observations can render before any exchanges reach the wire.
                        assertBudget(RequestCounts(), peak = null)
                        val initial = displayed.last()
                        if (withCachedRow) assertEquals(cachedFlag, (initial as FlagsResult.Success).flags.single())
                        else assertEquals(if (pullInFlight) FlagsResult.Loading else FlagsResult.NotLoaded, initial)

                        if (!pullInFlight) assertFalse(http.executeAdmittedCalls())
                        val inventory = start { flags.refresh(FlagType.CYAN) }
                        while (!inventory.isCompleted || pull?.isCompleted == false) driveWave()
                        val result = inventory.await()
                        assertComplete(result, FlagType.CYAN)
                        pull?.let { assertEquals(result, it.await()) }
                        assertSweep("participated", catalogueCalls = 1, peak = null)
                        assertFalse(http.executeAdmittedCalls())
                    } finally {
                        observer.cancel()
                    }
                }
            }
        }
    }

    @Test
    fun `a warm inventory starts normally as soon as the thirty second pause expires`() = runTest {
        repositories(wire = true) {
            val old = primeCyan()
            val anchor = 2_783_260L
            replaceBucketReadState(cat = 23, topicId = 35395, anchor = anchor)
            http.failureCode = 403
            http.headerDelayMs = 100
            assertBlockedWarm(old, bucketCalls = 5)
            http.failureCode = null

            advanceTimeBy(29_999)
            assertBlockedWarm(old, bucketCalls = 0)
            advanceTimeBy(1)

            val result = request { flags.refresh(FlagType.CYAN) } as FlagsResult.Success
            assertRead(result, old, cat = 23, topicId = 35395, anchor = anchor)
            assertSweep("participated", catalogueCalls = 0, peak = null)
        }
    }

    @Test
    fun `one qualifying 403 stops the current collection after the requests already sent`() = runTest {
        repositories(wire = true) {
            http.headerDelayMs = 100
            val cached = primeCyan()
            http.failureCode = 500
            http.forbiddenCategory = categoryIds.first()

            val result = request { flags.refresh(FlagType.CYAN) } as FlagsResult.Success
            assertEquals(cached.flags, result.flags)
            assertEquals(cached.cachedAt, result.cachedAt)
            assertEquals(FlagRefreshStatus.FAILED, result.refreshStatus)
            assertEquals(4, result.coverage.categories.count { it.failure == FlagFailureKind.SERVER })
            assertEquals(36, result.coverage.categories.count { it.failure == FlagFailureKind.BLOCKED })
            assertBudget(RequestCounts(bucket = 5), peak = 5)

            http.failureCode = null
            http.forbiddenCategory = null
            advanceTimeBy(30_000)
            assertComplete(request { flags.refresh(FlagType.CYAN) }, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 0, peak = 5)
        }
    }

    @Test
    fun `Apache 403 with a warm catalogue stops after the first wave and retains pinned rows`() = runTest {
        repositories(wire = true) {
            http.headerDelayMs = 100
            val cached = primeCyan()
            http.failureCode = 403
            assertBlockedWarm(cached, bucketCalls = 5)
            assertBlockedWarm(cached, bucketCalls = 0)
        }
    }

    @Test
    fun `Apache 403 with no catalogue refuses the next pull`() = runTest {
        repositories(wire = true) {
            http.headerDelayMs = 100
            http.failureCode = 403
            assertBlockedCold(code = 403)
            assertBlockedCold(code = null)
        }
    }

    @Test
    fun `429 blocks cold pulls and observations while subcategories and catalogue remain available`() = runTest {
        repositories(wire = true) {
            http.failureCode = 429
            val startedAt = currentTime
            assertBlockedCold(code = 429)
            http.failureCode = null
            assertBlockedCold(code = null)

            val observed = request { flags.observe(FlagType.RED).first { it != FlagsResult.Loading } }
            val error = (observed as FlagsResult.Failure).cause as HfrRestBlockedException
            assertNull(error.statusCode)
            assertBudget(RequestCounts(), peak = 0)

            request { forum.refreshSubcategories(DISCUSSIONS) }
            assertTrue(request { forum.observeCachedSubcategories(DISCUSSIONS).first() } is ForumResult.Success)
            assertBudget(RequestCounts(subcategories = 1), peak = null)
            warmCatalogue()
            assertEquals(startedAt, currentTime)
        }
    }

    @Test
    fun pausedInventoryCannotJoinTargetedLookup() = runTest {
        repositories(wire = true) {
            useSingleCategoryCatalogue()
            http.failureCode = 429
            assertBlockedCold(code = 429)
            http.failureCode = null

            val lookup = start { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) }
            driveWave() // Catalogue.
            driveWave() // The three targeted buckets; the shared sticky read is now queued.
            assertFalse(lookup.isCompleted)
            assertBudget(RequestCounts(catalogue = 1, bucket = 3), peak = null)

            assertBlockedCold(code = null)
            assertFalse(lookup.isCompleted)
            driveWave()

            assertPinned((lookup.await() as FlagLookup.Found).flag, FlagType.FAVORITE)
            assertBudget(RequestCounts(sticky = 1), peak = null)
        }
    }

    @Test
    fun `targeted lookup reuses a completed inventory sticky sweep in the same generation`() = runTest {
        repositories {
            useSingleCategoryCatalogue()
            val inventory = request { flags.refresh(FlagType.CYAN) } as FlagsResult.Success
            assertTrue(inventory.coverage.covers(DISCUSSIONS))
            assertBudget(RequestCounts(catalogue = 1, bucket = 1, sticky = 1), peak = null)

            val lookup = request { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) } as FlagLookup.Found
            assertPinned(lookup.flag, FlagType.FAVORITE)
            assertBudget(RequestCounts(bucket = 2), peak = null)
        }
    }

    @Test
    fun `targeted lookup reuses the inventory sticky HTTP 500 in the same generation`() = runTest {
        repositories {
            useSingleCategoryCatalogue()
            val inventory = start { flags.refresh(FlagType.CYAN) }
            driveWave() // Catalogue.
            driveWave() // Cyan bucket.
            http.failureCode = 500
            driveWave() // topics/last only.
            val result = inventory.await() as FlagsResult.Success
            val sticky = result.coverage.categories.single { it.source == FlagSource.STICKY }
            assertEquals(FlagFailureKind.SERVER, sticky.failure)
            assertBudget(RequestCounts(catalogue = 1, bucket = 1, sticky = 1), peak = null)

            http.failureCode = null
            val lookup = request { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) }
            assertBudget(RequestCounts(bucket = 2), peak = null)
            assertEquals(FlagLookup.Unavailable, lookup)
        }
    }

    @Test
    fun `an admitted inventory cannot join a targeted sticky sweep after a refusal`() = runTest {
        repositories(wire = true) {
            useSingleCategoryCatalogue()
            request { forum.getCategories() }
            assertBudget(RequestCounts(catalogue = 1), peak = null)

            val inventory = start { flags.refresh(FlagType.CYAN) }
            driveWave() // The bucket reached HFR before the pause.
            val inventorySticky = http.takeAdmittedCalls()
            assertEquals(1, inventorySticky.size)
            assertBudget(RequestCounts(bucket = 1), peak = null)

            http.failureCode = 429
            request { forum.refreshSubcategories(DISCUSSIONS) }
            assertBudget(RequestCounts(subcategories = 1), peak = null)
            http.failureCode = null

            val lookup = start { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) }
            driveWave()
            driveWave()
            assertPinned((lookup.await() as FlagLookup.Found).flag, FlagType.FAVORITE)
            assertBudget(RequestCounts(bucket = 3, sticky = 1), peak = null)
            assertFalse(inventory.isCompleted)

            http.resumeAdmittedCalls(inventorySticky)
            driveWave()
            assertTrue(inventory.await() is FlagsResult.Success)
            assertBudget(RequestCounts(), peak = null)
        }
    }

    @Test
    fun `findFlag reads three buckets and a shared sticky page for only the requested category`() = runTest {
        repositories {
            val lookup = request { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) } as FlagLookup.Found
            assertPinned(lookup.flag, FlagType.FAVORITE)
            val calls = assertBudget(RequestCounts(catalogue = 1, bucket = 3, sticky = 1), peak = 3)
            assertEquals(
                setOf(
                    RecordedRequest(Kind.BUCKET, DISCUSSIONS, "participated", 1),
                    RecordedRequest(Kind.BUCKET, DISCUSSIONS, "read", 1),
                    RecordedRequest(Kind.BUCKET, DISCUSSIONS, "favorites", 1),
                    RecordedRequest(Kind.STICKY, DISCUSSIONS, page = 1, resultsPerPage = 1),
                ),
                calls.filter { it.kind != Kind.CATALOGUE }.toSet(),
            )

            assertEquals(lookup, request { flags.findFlag(DISCUSSIONS, FAVORITE_PIN) })
            assertBudget(RequestCounts(), peak = 0)
        }
    }

    @Test
    fun `resolveFavorite checks the sticky page when the bucket is empty then memoizes the hit`() = runTest {
        repositories {
            assertTrue(request { flags.resolveFavorite(DISCUSSIONS, FAVORITE_PIN) }.getOrThrow())
            val calls = assertBudget(RequestCounts(bucket = 1, sticky = 1), peak = 1)
            assertEquals(
                listOf(
                    RecordedRequest(Kind.BUCKET, DISCUSSIONS, "favorites", 1),
                    RecordedRequest(Kind.STICKY, DISCUSSIONS, page = 1, resultsPerPage = 50),
                ),
                calls,
            )

            assertTrue(request { flags.resolveFavorite(DISCUSSIONS, FAVORITE_PIN) }.getOrThrow())
            assertBudget(RequestCounts(), peak = 0)
        }
    }

    @Test
    fun `subcategory names fetch once and then replay from the forum cache`() = runTest {
        repositories {
            assertNull(request { forum.observeCachedSubcategories(DISCUSSIONS).first() })
            assertBudget(RequestCounts(), peak = 0)
            request { forum.refreshSubcategories(DISCUSSIONS) }
            val calls = assertBudget(RequestCounts(subcategories = 1), peak = 1)
            assertEquals(listOf(RecordedRequest(Kind.SUBCATEGORIES, DISCUSSIONS)), calls)

            val names = request { forum.observeCachedSubcategories(DISCUSSIONS).first() } as ForumResult.Success
            assertEquals(15, names.value.size)
            assertEquals("Actualité", names.value.single { it.id == 422 }.name)
            assertBudget(RequestCounts(), peak = 0)
        }
    }

    @Test
    fun `persisted LEGACY uses baseline and the stored concurrency of five`() = runTest {
        repositories(persistLegacy = true) {
            assertComplete(request { flags.refresh(FlagType.CYAN) }, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 1, peak = 5)
        }
    }

    private fun assertComplete(result: FlagsResult, type: FlagType) {
        val success = result as FlagsResult.Success
        assertEquals(FlagRefreshStatus.COMPLETE, success.refreshStatus)
        assertTrue(success.coverage.isComplete)
        assertCoverage(success)
        val pinned = success.flags.single { it.cat == pinCategory(type) && it.topicId == pinId(type) }
        assertPinned(pinned, type)
        if (type == FlagType.CYAN) {
            val bucketRow = success.flags.single { it.cat == 23 && it.topicId == 35395 }
            assertFalse(bucketRow.isPositionStale)
            assertTrue(bucketRow.hasUnread)
            assertEquals(12, bucketRow.lastReadPage)
            assertEquals(2783256L, bucketRow.lastPostReadId)
        }
    }

    private fun assertCoverage(result: FlagsResult.Success, failure: FlagFailureKind? = null) {
        val expected = categoryIds.flatMap { cat ->
            listOf(Triple(cat, FlagSource.BUCKET, failure), Triple(cat, FlagSource.STICKY, failure))
        }.toSet()
        val coverage = result.coverage.categories
        assertEquals(expected.size, coverage.size)
        assertEquals(expected, coverage.map { Triple(it.cat, it.source, it.failure) }.toSet())
    }

    private fun assertRead(
        result: FlagsResult.Success,
        old: FlagsResult.Success,
        cat: Int,
        topicId: Int,
        anchor: Long,
    ) {
        assertEquals(FlagRefreshStatus.COMPLETE, result.refreshStatus)
        assertNull(result.issue)
        assertCoverage(result)
        val row = result.flags.single { it.cat == cat && it.topicId == topicId }
        assertFalse(row.hasUnread)
        assertEquals(anchor, row.lastPostReadId)
        assertEquals(old.flags.filterNot { it.cat == cat && it.topicId == topicId },
            result.flags.filterNot { it.cat == cat && it.topicId == topicId })
    }

    private fun pinId(type: FlagType): Int = when (type) {
        FlagType.CYAN -> CYAN_PIN
        FlagType.RED -> RED_PIN
        FlagType.FAVORITE -> FAVORITE_PIN
    }

    private fun assertPinned(flag: Flag, type: FlagType) {
        assertEquals(pinId(type), flag.topicId)
        assertEquals(type, flag.type)
        assertEquals(pinCategory(type), flag.cat)
        assertEquals(type == FlagType.FAVORITE, flag.isFavorite)
        assertEquals(type != FlagType.FAVORITE, flag.hasUnread)
        assertEquals(if (type == FlagType.CYAN) 5 else 1, flag.lastReadPage)
        assertEquals(
            when (type) {
                FlagType.CYAN -> 40563L
                FlagType.RED -> 0L
                FlagType.FAVORITE -> 28173029L
            },
            flag.lastPostReadId,
        )
    }

    private fun pinCategory(type: FlagType): Int = if (type == FlagType.CYAN) IA else DISCUSSIONS

    private suspend fun TestScope.repositories(
        persistLegacy: Boolean = false,
        wire: Boolean = false,
        block: suspend Repositories.() -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val settingsFile = temporaryFolder.newFolder().resolve("user.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { settingsFile }
        if (persistLegacy) {
            store.edit {
                it[stringPreferencesKey("flags_refresh_strategy")] = "legacy"
                it[intPreferencesKey("flags_refresh_concurrency")] = 5
            }
        }
        // Prime only DataStore, so the wave driver below only waits on REST calls.
        store.data.first()
        val preferences = DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = mockk(),
            startScreenBootstrapStore = mockk(),
            navBarLabelsBootstrapStore = mockk(),
            ioDispatcher = dispatcher,
            externalScope = backgroundScope,
        )
        val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)
        val monotonicClock = mockk<FlagReadClock>()
        every { monotonicClock.nowNanos() } answers { testScheduler.currentTime * 1_000_000L }
        val limiter = FlagReadLimiter()
        val diagnostics = DiagnosticsLog()
        val auth = mockk<AuthRepository> {
            every { observeAuthState() } returns flowOf(AuthState.Authenticated("XaT"))
        }
        CountingHttp(responseBodies(), if (wire) MockWebServer() else null).use { http ->
            val client = OkHttpClient.Builder().apply {
                if (!wire) dns(Dns { error("Unexpected DNS lookup for $it") }).addInterceptor(http)
            }.build()
            val authenticatedClient = if (wire) client.newBuilder().addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Cookie", "md_id=1; md_user=XaT; md_passs=test-session")
                    .build()
                chain.proceed(request)
            }.build() else client
            val restPause = HfrRestPause(clock, FlagRefreshClock { testScheduler.currentTime * 1_000_000L })
            val dao = snapshotDao()
            val api = HfrApiClient(
                authenticated = authenticatedClient,
                anonymous = client,
                baseUrl = http.baseUrl,
                ioDispatcher = http,
                flagReadExecutor = FlagReadExecutor(limiter, FlagReadJitter()),
                restPause = restPause,
            )
            val forum = DefaultForumRepository(api, json, dispatcher, clock, backgroundScope)
            val flags = DefaultFlagRepository(
                apiClient = api,
                hfrClient = mockk(),
                flagAddResponseParser = mockk(),
                flagDeleteResponseParser = mockk(),
                forumRepository = forum,
                authRepository = auth,
                flagCacheStore = FlagCacheStore(dao, clock, dispatcher),
                json = json,
                ioDispatcher = dispatcher,
                clock = clock,
                diagnostics = diagnostics,
                refreshDiagnostics = FlagRefreshDiagnostics(diagnostics),
                flagReadClock = monotonicClock,
                preferences = preferences,
                refreshCadence = FlagRefreshCadence(FlagRefreshClock { 0L }),
                readLimiter = limiter,
                restAvailability = restPause,
            )
            Repositories(this, flags, forum, http, dao).block()
        }
    }

    private fun snapshotDao(): FlagDao {
        val snapshots = mutableMapOf<FlagType, FlagCacheSnapshot>()
        return mockk {
            coEvery { getSnapshot("xat", any()) } coAnswers {
                snapshots[secondArg<FlagType>()] ?: FlagCacheSnapshot(emptyList(), emptyList())
            }
            coEvery { replaceSnapshot("xat", any(), any()) } coAnswers {
                snapshots[secondArg<FlagType>()] = thirdArg<FlagCacheSnapshot>()
            }
        }
    }

    private inner class Repositories(
        val scope: TestScope,
        val flags: DefaultFlagRepository,
        val forum: DefaultForumRepository,
        val http: CountingHttp,
        val dao: FlagDao,
    ) {
        fun <T> start(operation: suspend () -> T): Deferred<T> =
            scope.async { operation() }.also { scope.runCurrent() }

        fun driveWave() {
            check(http.executeAdmittedCalls()) {
                "Repository suspended after ${http.requestCounts()} with no admitted HTTP calls"
            }
            scope.runCurrent()
        }

        suspend fun <T> request(operation: suspend () -> T): T {
            val result = start(operation)
            while (!result.isCompleted) driveWave()
            return result.await()
        }

        fun replaceBucketReadState(cat: Int, topicId: Int, anchor: Long) {
            val entry = RecordedRequest(Kind.BUCKET, cat, "participated", page = 1)
            val envelope = json.decodeFromString<RestListEnvelope<RestTopic>>(http.body(entry))
            val topics = envelope.resource.resources.map { topic ->
                if (topic.id == topicId) topic.copy(isRead = true, lastPostReadId = anchor) else topic
            }
            http.overrideBody(entry, json.encodeToString(envelope.copy(resource = envelope.resource.copy(
                resources = topics,
            ))))
        }

        fun useSingleCategoryCatalogue() {
            http.overrideBody(RecordedRequest(Kind.CATALOGUE), json.encodeToString(catalogue.copy(
                resource = catalogue.resource.copy(
                    resources = categories.filter { it.id == DISCUSSIONS },
                    resultsCount = 1,
                    resultsPerPage = 1,
                ),
            )))
        }

        suspend fun warmCatalogue() {
            val result = request { forum.getCategories() } as ForumResult.Success
            assertEquals(20, result.value.size)
            assertBudget(RequestCounts(catalogue = 1), peak = 1)
        }

        suspend fun primeCyan(): FlagsResult.Success {
            val cached = request { flags.refresh(FlagType.CYAN) } as FlagsResult.Success
            assertComplete(cached, FlagType.CYAN)
            assertSweep("participated", catalogueCalls = 1, peak = if (http.wire) null else 5)
            return cached
        }

        suspend fun assertBlockedWarm(cached: FlagsResult.Success, bucketCalls: Int) {
            val result = request { flags.refresh(FlagType.CYAN) }
            if (bucketCalls == 0) {
                val cause = (result as FlagsResult.Failure).cause as HfrRestBlockedException
                assertNull(cause.statusCode)
                assertEquals(cached.flags, (flags.observeCached(FlagType.CYAN).first() as FlagsResult.Success).flags)
            } else {
                val partial = result as FlagsResult.Success
                assertEquals(FlagRefreshStatus.FAILED, partial.refreshStatus)
                assertEquals(cached.flags, partial.flags)
                assertEquals(cached.cachedAt, partial.cachedAt)
                assertCoverage(partial, failure = FlagFailureKind.BLOCKED)
            }
            val calls = assertBudget(RequestCounts(bucket = bucketCalls), peak = if (http.wire) null else bucketCalls)
            assertEquals(bucketCalls, calls.map { it.cat }.distinct().size)
            assertTrue(calls.all { it.cat in categoryIds && it.bucket == "participated" && it.page == 1 })
        }

        suspend fun assertBlockedCold(code: Int?) {
            val result = request { flags.refresh(FlagType.CYAN) } as FlagsResult.Failure
            val cause = result.cause as HfrRestBlockedException
            assertEquals(code, cause.statusCode)
            val sent = if (code == null) 0 else 1
            assertBudget(RequestCounts(catalogue = sent), peak = sent)
        }

        fun assertSweep(bucket: String, catalogueCalls: Int, peak: Int?) {
            val calls = assertBudget(RequestCounts(catalogue = catalogueCalls, bucket = 20, sticky = 20), peak)
            assertCategoryPages(calls, Kind.BUCKET, bucket)
            assertCategoryPages(calls, Kind.STICKY)
        }

        fun assertBucketsOnly(bucket: String) {
            val calls = assertBudget(RequestCounts(bucket = 20), peak = 5)
            assertCategoryPages(calls, Kind.BUCKET, bucket)
        }

        private fun assertCategoryPages(calls: List<RecordedRequest>, kind: Kind, bucket: String? = null) {
            val pageSize = 1.takeIf { kind == Kind.STICKY }
            val expected = categoryIds.map { cat ->
                RecordedRequest(kind, cat, bucket, page = 1, resultsPerPage = pageSize)
            }.toSet()
            assertEquals(expected, calls.filter { it.kind == kind }.toSet())
        }

        fun assertBudget(expected: RequestCounts, peak: Int?): List<RecordedRequest> {
            val calls = http.takeRequests()
            val counts = calls.groupingBy { it.kind }.eachCount()
            assertEquals(expected, RequestCounts(
                catalogue = counts[Kind.CATALOGUE] ?: 0,
                bucket = counts[Kind.BUCKET] ?: 0,
                sticky = counts[Kind.STICKY] ?: 0,
                global = counts[Kind.GLOBAL] ?: 0,
                subcategories = counts[Kind.SUBCATEGORIES] ?: 0,
                other = counts[Kind.OTHER] ?: 0,
            ))
            val measuredPeak = http.takePeak()
            if (!http.wire && peak != null) assertEquals("peak in-flight calls", peak, measuredPeak)
            return calls
        }
    }

    /**
     * The test scheduler runs admission first. Every Call that reached the client's IO dispatcher
     * then enters OkHttp on a worker and waits for the other admitted Calls. The barrier size
     * comes from the scheduler's queue, so a different limiter policy changes the measured peak.
     */
    private class CountingHttp(
        private val bodies: Map<RecordedRequest, String>,
        private val server: MockWebServer?,
    ) :
        CoroutineDispatcher(), Interceptor, Closeable {
        private val pending = ConcurrentLinkedQueue<Runnable>()
        private val requests = ConcurrentLinkedQueue<RecordedRequest>()
        private val workers = Executors.newCachedThreadPool()
        private val inFlight = AtomicInteger()
        private val peak = AtomicInteger()
        private lateinit var wave: CountDownLatch
        private val reachedOkHttp = ThreadLocal<Boolean>()
        var failureCode: Int? = null
        var forbiddenCategory: Int? = null
        private val overrides = mutableMapOf<RecordedRequest, String>()

        val wire: Boolean get() = server != null
        var headerDelayMs = 0L
        val baseUrl = server?.url("/") ?: "https://hfr.test/".toHttpUrl()

        init {
            server?.dispatcher = object : Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                    val entry = requireNotNull(request.requestUrl).record()
                    requests.add(entry)
                    val reply = replyFor(entry)
                    return MockResponse().setResponseCode(reply.code).setHeader("Content-Type", reply.contentType)
                        .apply { if (reply.code == 429) setHeader("Retry-After", "120") }
                        .setHeadersDelay(headerDelayMs, TimeUnit.MILLISECONDS).setBody(reply.body)
                }
            }
        }

        fun body(entry: RecordedRequest): String = overrides[entry] ?: bodies[entry] ?: EMPTY_LIST

        fun overrideBody(entry: RecordedRequest, body: String) {
            overrides[entry] = body
        }

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pending.add(block)
        }

        fun takeAdmittedCalls(): List<Runnable> = generateSequence(pending::poll).toList()

        fun resumeAdmittedCalls(calls: List<Runnable>) {
            pending.addAll(calls)
        }

        fun executeAdmittedCalls(): Boolean {
            val admitted = takeAdmittedCalls()
            if (admitted.isEmpty()) return false
            wave = CountDownLatch(admitted.size)
            val work = admitted.map { block ->
                workers.submit {
                    try {
                        block.run()
                    } finally {
                        if (reachedOkHttp.get() != true) wave.countDown()
                        reachedOkHttp.remove()
                    }
                }
            }
            work.forEach { it.get(WORKER_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
            return true
        }

        override fun intercept(chain: Interceptor.Chain): Response {
            reachedOkHttp.set(true)
            val request = chain.request()
            val entry = request.url.record()
            requests.add(entry)
            peak.accumulateAndGet(inFlight.incrementAndGet(), ::maxOf)
            try {
                wave.countDown()
                check(wave.await(WORKER_TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "HTTP wave did not reach OkHttp" }
                val reply = replyFor(entry)
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(reply.code)
                    .message("Test HTTP ${reply.code}")
                    .header("Content-Type", reply.contentType)
                    .apply { if (reply.code == 429) header("Retry-After", "120") }
                    .body(reply.body.toResponseBody(reply.contentType.toMediaType()))
                    .build()
            } finally {
                inFlight.decrementAndGet()
            }
        }

        private fun replyFor(entry: RecordedRequest): TestReply {
            val defaultCode = if (entry.kind == Kind.OTHER) 404 else 200
            val code = when {
                forbiddenCategory != null && entry.cat == forbiddenCategory -> 403
                else -> failureCode ?: defaultCode
            }
            val contentType = if (code == 403) "text/html; charset=iso-8859-1" else "application/json"
            val body = when (code) {
                403 -> APACHE_FORBIDDEN
                200 -> body(entry.copy(resultsPerPage = null))
                else -> "{}"
            }
            return TestReply(code, contentType, body)
        }

        private data class TestReply(val code: Int, val contentType: String, val body: String)

        fun requestCounts(): Map<Kind, Int> = requests.groupingBy { it.kind }.eachCount()

        fun takeRequests(): List<RecordedRequest> = generateSequence(requests::poll).toList()

        fun takePeak(): Int = peak.getAndSet(0)

        override fun close() {
            workers.shutdownNow()
            server?.shutdown()
        }
    }

    private enum class Kind { CATALOGUE, BUCKET, STICKY, GLOBAL, SUBCATEGORIES, OTHER }

    private data class RecordedRequest(
        val kind: Kind,
        val cat: Int? = null,
        val bucket: String? = null,
        val page: Int? = null,
        val subcat: Int? = null,
        val resultsPerPage: Int? = null,
    )

    private data class RequestCounts(
        val catalogue: Int = 0,
        val bucket: Int = 0,
        val sticky: Int = 0,
        val global: Int = 0,
        val subcategories: Int = 0,
        val other: Int = 0,
    )

    private fun responseBodies(): Map<RecordedRequest, String> {
        val discussionTopics = json.decodeFromString<RestListEnvelope<RestTopic>>(
            fixture("rest_cat13_topics_last_sticky_favorite.json"),
        )
        // The capture has an unflagged sticky alongside the captured favourite. Give it a RED flag
        // in this scenario so each type has a pinned row that can only come from topics/last.
        val discussions = discussionTopics.resource.resources.map { topic ->
            if (topic.id == RED_PIN) topic.copy(flagOwntopic = 2) else topic
        }
        return mapOf(
            RecordedRequest(Kind.CATALOGUE) to json.encodeToString(catalogue.copy(
                resource = catalogue.resource.copy(
                    resources = categories,
                    resultsCount = categories.size,
                    resultsPerPage = categories.size,
                ),
            )),
            RecordedRequest(Kind.BUCKET, 23, "participated", 1) to fixture("rest_cat23_participated.json"),
            RecordedRequest(Kind.BUCKET, DISCUSSIONS, "favorites", 1) to
                fixture("rest_cat13_favorites_empty_despite_sticky.json"),
            RecordedRequest(Kind.STICKY, DISCUSSIONS, page = 1) to json.encodeToString(
                discussionTopics.copy(resource = discussionTopics.resource.copy(resources = discussions)),
            ),
            RecordedRequest(Kind.STICKY, IA, page = 1) to fixture("rest_cat32_topics_last_sticky.json"),
            RecordedRequest(Kind.SUBCATEGORIES, DISCUSSIONS) to fixture("rest_subcategories_cat13.json"),
            RecordedRequest(Kind.GLOBAL, bucket = "participated") to fixture("rest_global_participated.json"),
            RecordedRequest(Kind.GLOBAL, bucket = "read") to fixture("rest_global_read.json"),
            RecordedRequest(Kind.GLOBAL, bucket = "favorites") to fixture("rest_global_favorites.json"),
        )
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$name")) { "Missing fixture $name" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    private companion object {
        const val DISCUSSIONS = 13
        const val IA = 32
        const val CYAN_PIN = 1
        const val RED_PIN = 73768
        const val FAVORITE_PIN = 100217
        const val WORKER_TIMEOUT_SECONDS = 5L
        const val EMPTY_LIST = """{"resource":{"resources":[],"results_count":0}}"""
        const val APACHE_FORBIDDEN = """
            <html><head><title>403 Forbidden</title></head><body><h1>Forbidden</h1>
            <p>You don't have permission to access /webservices/rest_api.php on this server.</p></body></html>
        """

        val CATEGORY_TOPICS = Regex("forums/hardwarefr/categories/(\\d+)/(?:subcategories/(\\d+)/)?topics/(\\w+)/")
        val GLOBAL_TOPICS = Regex("forums/hardwarefr/topics/(participated|read|favorites)/")
        val SUBCATEGORY_NAMES = Regex("forums/hardwarefr/categories/(\\d+)/subcategories/")
        val BUCKETS = setOf("participated", "read", "favorites")


        fun HttpUrl.record(): RecordedRequest {
            val uri = queryParameter("uri").orEmpty()
            val subcategoryNames = SUBCATEGORY_NAMES.matchEntire(uri)
            val globalTopics = GLOBAL_TOPICS.matchEntire(uri)
            val categoryTopics = CATEGORY_TOPICS.matchEntire(uri)
            return when {
                encodedPath != "/webservices/rest_api.php" -> RecordedRequest(Kind.OTHER)
                uri == "forums/hardwarefr/categories/" -> RecordedRequest(Kind.CATALOGUE)
                subcategoryNames != null ->
                    RecordedRequest(Kind.SUBCATEGORIES, cat = subcategoryNames.groupValues[1].toInt())
                globalTopics != null -> RecordedRequest(Kind.GLOBAL, bucket = globalTopics.groupValues[1])
                categoryTopics != null -> categoryTopics.toCategoryRequest(
                    queryParameter("page")?.toIntOrNull(),
                    queryParameter("results_per_page")?.toIntOrNull(),
                )
                else -> RecordedRequest(Kind.OTHER)
            }
        }

        fun MatchResult.toCategoryRequest(page: Int?, resultsPerPage: Int?): RecordedRequest {
            val (cat, subcat, endpoint) = destructured
            return when (endpoint) {
                "last" -> RecordedRequest(Kind.STICKY, cat.toInt(), page = page,
                    subcat = subcat.toIntOrNull(), resultsPerPage = resultsPerPage)
                in BUCKETS -> RecordedRequest(Kind.BUCKET, cat.toInt(), endpoint, page, subcat.toIntOrNull())
                else -> RecordedRequest(Kind.OTHER)
            }
        }
    }
}

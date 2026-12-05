package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshCadence
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshClock
import fr.forumhfr.redface2.core.model.FlagType
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HfrRestPauseTest {
    @get:Rule val server = MockWebServer()

    private val clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC)
    private var nowNanos = 0L
    private val elapsed = FlagRefreshClock { nowNanos }
    private val pause = HfrRestPause(clock, elapsed)
    private val client = OkHttpClient()

    @Test
    fun `403 requires the Apache signature and HTML on the REST endpoint`() {
        val signature = "You don't have permission to access"
        val denial = Response.Builder()
            .request(Request.Builder().url("https://hfr.test/webservices/rest_api.php").build())
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message("Forbidden")
            .header("Content-Type", "text/html; charset=iso-8859-1")
            .build()

        assertTrue(denial.restReply(signature)?.qualifying == true)
        assertFalse(denial.restReply("Access to this category is restricted")?.qualifying == true)
        val json = denial.newBuilder().header("Content-Type", "application/json").build()
        assertFalse(json.restReply(signature)?.qualifying == true)
        val html = denial.newBuilder().request(Request.Builder().url("https://hfr.test/forum2.php").build()).build()
        assertNull(html.restReply(signature))
    }

    @Test
    fun `first 429 uses the Retry-After floor and cap`() = runBlocking {
        val cases = listOf(
            null to 30L,
            "120" to 120L,
            "3600" to 300L,
            "Fri, 27 Nov 2026 12:02:00 GMT" to 120L,
            "Fri, 27 Nov 2026 11:58:00 GMT" to 30L,
            "invalid" to 30L,
        )
        for ((retryAfter, seconds) in cases) {
            val fresh = HfrRestPause(clock, elapsed)
            val response = MockResponse().setResponseCode(429).apply {
                if (retryAfter != null) setHeader("Retry-After", retryAfter)
            }
            server.enqueue(response)

            val error = runCatching { api(fresh).getCategories() }.exceptionOrNull() as HfrRestBlockedException

            assertEquals(429, error.statusCode)
            assertEquals(clock.instant().plusSeconds(seconds), fresh.cooldownDeadline())
        }
        assertEquals(cases.size, server.requestCount)
    }

    @Test
    fun `Apache 403 arms thirty seconds and keeps its status for the banner`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setHeader("Content-Type", "text/html")
            .setBody("You don't have permission to access"))
        val error = runCatching { api().getCategories() }.exceptionOrNull() as HfrRestBlockedException
        assertEquals(403, error.statusCode)
        assertEquals(403, pause.currentBlock()?.statusCode)
        assertEquals(clock.instant().plusSeconds(30), pause.cooldownDeadline())
    }

    @Test
    fun `category requests still exchange during the pause and a fresh instance starts available`() = runBlocking {
        val api = api()
        server.enqueue(MockResponse().setResponseCode(429))
        val refusal = runCatching { api.getTopicList(23, null, useAuth = false) }.exceptionOrNull()
        assertTrue(refusal is HfrRestBlockedException)
        val session = FlagReadSession()
        val local = runCatching {
            withContext(session) { api.getCategoryFlagTopics(23, HfrRestFlagBucket.READ) }
        }.exceptionOrNull() as HfrRestBlockedException
        assertNull(local.statusCode)
        assertEquals(1, server.requestCount)
        assertEquals(0L, session.counters().getValue("applicationCalls"))

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "3600"))
        assertTrue(runCatching { api.getCategories() }.exceptionOrNull() is HfrRestBlockedException)
        server.enqueue(MockResponse().setBody("category listing"))
        assertEquals("category listing", api.getTopicList(23, null, useAuth = true))
        assertEquals(clock.instant().plusSeconds(30), pause.cooldownDeadline())

        val restarted = HfrRestPause(clock, elapsed)
        assertNull(restarted.cooldownDeadline())
        server.enqueue(MockResponse().setBody("inventory"))
        assertEquals("inventory", withContext(FlagReadSession()) { api(restarted).getCategories() })
        assertEquals(4, server.requestCount)
    }

    @Test
    fun `expiry clears both flows without traffic and the next inventory can send immediately`() = runTest {
        val deadline = async { pause.blockedUntil.take(3).toList() }
        val probe = async { pause.probeBlocked.take(3).toList() }
        runCurrent()
        server.enqueue(MockResponse().setResponseCode(429))
        val api = api()
        assertTrue(runCatching { api.getCategories() }.exceptionOrNull() is HfrRestBlockedException)
        runCurrent()

        nowNanos = 30_000_000_000
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(listOf(null, clock.instant().plusSeconds(30), null), deadline.await())
        assertEquals(listOf(false, true, false), probe.await())
        pause.checkProbeAllowed()
        assertEquals(1, server.requestCount)
        server.enqueue(MockResponse().setBody("inventory"))
        // The inventory timeout runs in real time alongside MockWebServer.
        assertEquals("inventory", withContext(Dispatchers.IO + FlagReadSession()) { api.getCategories() })
        assertEquals(2, server.requestCount)
    }

    @Test
    fun elapsedSleepExpiresPauseAndCadence() = runTest {
        val banner = async { pause.block.take(3).toList() }
        val probe = async { pause.probeBlocked.take(3).toList() }
        val cadence = FlagRefreshCadence(elapsed)
        val type = FlagType.CYAN
        val collection = FlagReadSession(nanoTime = { 0L })
        runCurrent()

        pause.recordRefusal(RestReply(429, successful = false, qualifying = true, headers = Headers.Builder().build()))
        cadence.recordAutomaticAttempt("XaT", type)
        cadence.recordCompletion("XaT", type, successful = true)
        runCurrent()

        nowNanos = 4_999_999_999L
        assertTrue(cadence.manualFloor("xat", listOf(type)) != null)
        nowNanos++
        assertNull(cadence.manualFloor("xat", listOf(type)))

        nowNanos = 29_999_999_999L
        assertTrue(pause.currentBlock() != null)
        assertTrue(cadence.isAutomaticThrottled("xat", type, nowNanos))

        nowNanos++
        pause.onForeground()
        runCurrent()
        assertTrue(banner.isCompleted)
        assertTrue(probe.isCompleted)
        assertNull(pause.currentBlock())
        assertEquals(listOf(null, 429, null), banner.await().map { it?.statusCode })
        assertEquals(listOf(false, true, false), probe.await())

        nowNanos = 119_999_999_999L
        assertTrue(cadence.isAutomaticThrottled("xat", type, nowNanos))
        nowNanos++
        assertFalse(cadence.isAutomaticThrottled("xat", type, nowNanos))
        assertEquals(FlagReadSession.COLLECTION_TIMEOUT_MS, collection.remainingMillis())
    }

    @Test
    fun `a refusal stops the follow-up of a flag request already on the wire`() = runBlocking {
        val sent = CountDownLatch(1)
        val reply = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val uri = request.requestUrl?.queryParameter("uri").orEmpty()
                if (!uri.endsWith("/read/")) return MockResponse().setResponseCode(429)
                sent.countDown()
                check(reply.await(5, TimeUnit.SECONDS))
                return MockResponse().setResponseCode(503).setHeader("Retry-After", "0")
            }
        }
        val api = api()
        val session = FlagReadSession()
        val inFlight = async(Dispatchers.IO + session) {
            runCatching { api.getCategoryFlagTopics(23, HfrRestFlagBucket.READ) }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { sent.await(5, TimeUnit.SECONDS) })
            val error = withContext(session) { runCatching { api.getCategories() }.exceptionOrNull() }
            assertTrue(error is HfrRestBlockedException)
        } finally {
            reply.countDown()
        }
        assertTrue(inFlight.await().exceptionOrNull() is HfrRestBlockedException)
        assertEquals(2, server.requestCount)
        assertEquals(0L, session.counters().getValue("retriesAttempted"))
    }

    private fun api(restPause: HfrRestPause = pause) =
        HfrApiClient(client, client, server.url("/"), Dispatchers.IO, restPause = restPause)
}

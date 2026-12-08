package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import io.mockk.mockkObject
import io.mockk.verify
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HfrApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: HfrApiClient

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val okHttp = OkHttpClient.Builder().build()
        val authenticated = okHttp.newBuilder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Cookie", SESSION_COOKIES).build())
        }.build()
        client = HfrApiClient(
            authenticated = authenticated,
            anonymous = okHttp,
            baseUrl = server.url("/"),
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `authenticated REST cancellation interrupts pending headers - 984`() =
        assertRestCancellation(useAuth = true, duringBody = false)

    @Test
    fun `anonymous REST cancellation interrupts pending headers - 984`() =
        assertRestCancellation(useAuth = false, duringBody = false)

    @Test
    fun `authenticated REST cancellation interrupts body reading - 984`() =
        assertRestCancellation(useAuth = true, duringBody = true)

    @Test
    fun `anonymous REST cancellation interrupts body reading - 984`() =
        assertRestCancellation(useAuth = false, duringBody = true)

    @Test
    fun `REST preserves network errors while the coroutine stays active - 984`() = runTest {
        val failure = IOException("network failure")
        val okHttp = OkHttpClient.Builder().addInterceptor { throw failure }.build()
        val failingClient = HfrApiClient(okHttp, okHttp, server.url("/"), Dispatchers.IO)
        listOf(false, true).forEach { useAuth ->
            val error = runCatching { failingClient.getCategories(useAuth) }.exceptionOrNull()
            assertTrue("IOException must propagate, got $error", error is IOException)
            assertEquals(failure.message, error?.message)
        }
    }

    @Test
    fun `OkHttp read timeout remains a network failure with an active coroutine - 984`() = runTest {
        val listener = CallLifecycleListener()
        val okHttp = OkHttpClient.Builder()
            .eventListener(listener)
            .readTimeout(500, TimeUnit.MILLISECONDS)
            .build()
        val timedClient = HfrApiClient(okHttp, okHttp, server.url("/"), Dispatchers.IO)
        server.enqueue(MockResponse().setBody("ab").throttleBody(1, 30, TimeUnit.SECONDS))

        try {
            val error = runCatching { timedClient.getCategories(useAuth = true) }.exceptionOrNull()
            assertTrue("OkHttp timeout must remain an IOException, got $error", error is IOException)
            assertTrue("network failure must not cancel the coroutine", currentCoroutineContext().isActive)
            assertEquals("the timeout must occur while reading the body", 0L, listener.responseBodyStarted.count)
            assertTrue("timed-out Call must terminate",
                listener.terminalFailure.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertTrue(requireNotNull(listener.activeCall).isExecuted())
        } finally {
            listener.activeCall?.cancel()
        }
    }

    @Test
    fun `withTimeout propagates cancellation and cancels the blocked REST Call - 984`() = runTest {
        val listener = CallLifecycleListener()
        val okHttp = OkHttpClient.Builder().eventListener(listener).build()
        val timedClient = HfrApiClient(okHttp, okHttp, server.url("/"), Dispatchers.IO)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        // IO supplies a real-time timeout; runTest's virtual clock must not race the Call barrier.
        val inFlight = async(Dispatchers.IO) {
            withTimeout(1_000) { timedClient.getCategories(useAuth = false) }
        }

        try {
            assertTrue("REST call did not reach the headers barrier",
                listener.requestHeadersSent.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertEquals(1L, listener.responseHeadersReceived.count)
            val error = runCatching { inFlight.await() }.exceptionOrNull()
            assertTrue("withTimeout must propagate its exception, got $error", error is TimeoutCancellationException)
            assertTrue("timeout must invoke Call.cancel()",
                listener.canceled.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertTrue(requireNotNull(listener.activeCall).isCanceled())
            assertTrue("cancelled Call must terminate",
                listener.terminalFailure.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertTrue(inFlight.isCompleted)
        } finally {
            listener.activeCall?.cancel()
            inFlight.cancel()
        }
    }

    @Test
    fun `getCategories hits rest_api with uri=forums hardwarefr categories`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getCategories(useAuth = false)

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals("/webservices/rest_api.php", url.encodedPath)
        assertEquals("forums/hardwarefr/categories/", url.queryParameter("uri"))
    }

    @Test
    fun `getSubcategories embeds the cat id in the uri path`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getSubcategories(cat = 13)

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals("forums/hardwarefr/categories/13/subcategories/", url.queryParameter("uri"))
    }

    @Test
    fun `getTopicList with subcat sends top-level page and results_per_page`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getTopicList(cat = 23, subcat = 550, page = 1, resultsPerPage = 50, useAuth = false)

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals(
            "forums/hardwarefr/categories/23/subcategories/550/topics/last/",
            url.queryParameter("uri"),
        )
        assertEquals("1", url.queryParameter("page"))
        assertEquals("50", url.queryParameter("results_per_page"))
    }

    @Test
    fun `getTopicList without subcat hits the cat-level last topics endpoint`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getTopicList(cat = 13, subcat = null, page = 2, resultsPerPage = 50, useAuth = false)

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals("forums/hardwarefr/categories/13/topics/last/", url.queryParameter("uri"))
        assertEquals("2", url.queryParameter("page"))
        assertEquals("50", url.queryParameter("results_per_page"))
    }

    @Test
    fun `getCategoryFlagTopics scopes the URI to the cat plus bucket segment`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getCategoryFlagTopics(
            cat = 23,
            bucket = HfrRestFlagBucket.PARTICIPATED,
            page = 2,
            resultsPerPage = 30,
            useAuth = true,
        )

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals("forums/hardwarefr/categories/23/topics/participated/", url.queryParameter("uri"))
        assertEquals("2", url.queryParameter("page"))
        assertEquals("30", url.queryParameter("results_per_page"))
    }

    @Test
    fun `getCategoryFlagTopics with subcat scopes the URI to the subcategory bucket`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getCategoryFlagTopics(
            cat = 13,
            bucket = HfrRestFlagBucket.FAVORITES,
            subcat = 422,
            page = 1,
            resultsPerPage = 100,
            useAuth = true,
        )

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals(
            "forums/hardwarefr/categories/13/subcategories/422/topics/favorites/",
            url.queryParameter("uri"),
        )
        assertEquals("1", url.queryParameter("page"))
        assertEquals("100", url.queryParameter("results_per_page"))
    }

    @Test
    fun `getCategoryFlagTopics rejects page = 0 and out-of-range resultsPerPage`() = runTest {
        val zeroPage = runCatching {
            client.getCategoryFlagTopics(cat = 23, bucket = HfrRestFlagBucket.PARTICIPATED, page = 0)
        }.exceptionOrNull()
        assertTrue("expected IAE for page=0, got $zeroPage", zeroPage is IllegalArgumentException)

        val tooLarge = runCatching {
            client.getCategoryFlagTopics(cat = 23, bucket = HfrRestFlagBucket.PARTICIPATED, resultsPerPage = 101)
        }.exceptionOrNull()
        assertTrue("expected IAE for rpp=101, got $tooLarge", tooLarge is IllegalArgumentException)
    }

    @Test
    fun `getCategoryFlagTopics surfaces SessionExpiredException on a login redirect`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("login form"))

        val error = runCatching {
            client.getCategoryFlagTopics(cat = 23, bucket = HfrRestFlagBucket.PARTICIPATED)
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `getTopicMetadata hits the topic-level URI without page params`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.getTopicMetadata(cat = 23, topicId = 35395)

        val recorded = server.takeRequest()
        val url = requireNotNull(recorded.requestUrl)
        assertEquals("forums/hardwarefr/categories/23/topics/35395/", url.queryParameter("uri"))
        assertNull(url.queryParameter("page"))
        assertNull(url.queryParameter("results_per_page"))
    }

    @Test
    fun `HTTP 500 surfaces an HfrServerException with the code and URL`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("internal explode"))

        val error = runCatching { client.getCategories() }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(500, typed.code)
        assertEquals("HFR returned 500 for ${server.takeRequest().requestUrl}", typed.message)
    }

    @Test
    fun `authenticated HTTP 502 surfaces an HfrServerException carrying the code`() = runTest {
        // #324 — the authenticated REST path feeds the topic
        // listings and the drapeaux; a REST 5xx must be typed too or an HFR outage would
        // be classified as a network cut.
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))

        val error = runCatching {
            client.getTopicList(cat = 13, subcat = null, page = 1, useAuth = true)
        }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(502, typed.code)
        assertEquals("HFR returned 502 for ${server.takeRequest().requestUrl}", typed.message)
    }

    @Test
    fun `HTTP 200 REST internal errors carry the envelope code for both clients`() = runTest {
        for (useAuth in listOf(false, true)) {
            server.enqueue(MockResponse().setBody(INTERNAL_ERROR))

            val error = runCatching { client.getTopicList(22, null, useAuth = useAuth) }.exceptionOrNull()

            assertEquals(500, (error as? HfrServerException)?.code)
            assertEquals("HFR REST error envelope 500 Internal error", error?.message)
        }
    }

    @Test
    fun `HTTP 200 Forbidden envelope expires authenticated category and subcategory flag reads`() = runTest {
        val buckets = listOf(
            HfrRestFlagBucket.PARTICIPATED to null,
            HfrRestFlagBucket.FAVORITES to null,
            HfrRestFlagBucket.READ to 550,
        )
        for ((bucket, subcat) in buckets) {
            server.enqueue(MockResponse().setBody(FORBIDDEN))
            val expired = runCatching { client.getCategoryFlagTopics(23, bucket, subcat = subcat) }.exceptionOrNull()
            assertTrue("expected SessionExpiredException, got $expired", expired is SessionExpiredException)
        }
    }

    @Test
    fun forbiddenWithArrayResourceExpiresAuthenticatedBucket() = runTest {
        val fields = """"error":true,"error_code":403,"error_description":"Forbidden""""
        val resource = """"resource":[]"""
        for (body in listOf("{$resource,$fields}", "{$fields,$resource}")) {
            server.enqueue(MockResponse().setBody(body))
            val error = runCatching { client.getCategoryFlagTopics(23, HfrRestFlagBucket.PARTICIPATED) }
                .exceptionOrNull()
            assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
        }
    }

    @Test
    fun `HTTP 200 Forbidden envelope stays a server exception for anonymous flag reads`() = runTest {
        server.enqueue(MockResponse().setBody(FORBIDDEN))
        val anonymous = runCatching {
            client.getCategoryFlagTopics(23, HfrRestFlagBucket.PARTICIPATED, useAuth = false)
        }.exceptionOrNull()

        assertNull(server.takeRequest().getHeader("Cookie"))
        assertEquals(403, (anonymous as? HfrServerException)?.code)
        assertEquals("HFR REST error envelope 403 Forbidden", anonymous?.message)
    }

    @Test
    fun `HTTP 200 Forbidden envelope stays a server exception for an authenticated topic list`() = runTest {
        server.enqueue(MockResponse().setBody(FORBIDDEN))

        val error = runCatching { client.getTopicList(23, null, useAuth = true) }.exceptionOrNull()

        assertEquals(SESSION_COOKIES, server.takeRequest().getHeader("Cookie"))
        assertEquals(403, (error as? HfrServerException)?.code)
        assertEquals("HFR REST error envelope 403 Forbidden", error?.message)
    }

    @Test
    fun `HTTP 200 Bad Request envelope is a server exception even with auth`() = runTest {
        server.enqueue(MockResponse().setBody(BAD_REQUEST))

        val error = runCatching { client.getTopicList(999, null, useAuth = true) }.exceptionOrNull()

        assertEquals(403, (error as? HfrServerException)?.code)
        assertEquals("HFR REST error envelope 403 Bad Request", error?.message)
    }

    @Test
    fun `missing noninteger and out of range REST codes default to 500`() = runTest {
        val codeFields = listOf("", """"error_code":"403",""", """"error_code":403.5,""",
            """"error_code":99,""", """"error_code":600,""")
        for (codeField in codeFields) {
            val body = """{"error_description":"Internal error",$codeField"error":true}"""
            server.enqueue(MockResponse().setBody(body))

            val error = runCatching { client.getCategories() }.exceptionOrNull()

            assertEquals(500, (error as? HfrServerException)?.code)
            assertEquals("HFR REST error envelope 500 Internal error", error?.message)
        }
    }

    @Test
    fun `long REST error envelopes retain their typed failures`() = runTest {
        val longFields = """"extra":{"label":"${"x".repeat(2_048)}"},"""
        server.enqueue(MockResponse().setBody(FORBIDDEN.replaceFirst("{", "{$longFields")))
        val forbidden = runCatching { client.getGlobalFlagTopics(HfrRestFlagBucket.PARTICIPATED) }.exceptionOrNull()
        assertTrue("expected SessionExpiredException, got $forbidden", forbidden is SessionExpiredException)

        server.enqueue(MockResponse().setBody(INTERNAL_ERROR.replaceFirst("{", "{$longFields")))
        val internal = runCatching { client.getTopicList(23, null, useAuth = true) }.exceptionOrNull()
        assertEquals(500, (internal as? HfrServerException)?.code)
    }

    @Test
    fun `envelope inspection skips decoding when a resource object is the first member`() {
        val bodies = listOf("""{"resource":{"error":true}}""", " \t\r\n { \"res\\u006Furce\" : {} }")
        mockkObject(Json) {
            for (body in bodies) assertNull(body, body.restErrorEnvelope())
            verify(exactly = 0) { Json.parseToJsonElement(any()) }

            val resourceAfterMetadata = """{"error":true,"resource":{}}"""
            assertNull(resourceAfterMetadata.restErrorEnvelope())
            verify(exactly = 1) { Json.parseToJsonElement(resourceAfterMetadata) }

            val resourceArray = """{"resource":[1]}"""
            assertNull(resourceArray.restErrorEnvelope())
            verify(exactly = 1) { Json.parseToJsonElement(resourceArray) }
        }
    }

    @Test
    fun `REST error diagnostics replace unknown descriptions with other`() = runTest {
        server.enqueue(MockResponse().setBody(FORBIDDEN.replace("Forbidden", "Forbidden for a user")))

        val error = runCatching { client.getGlobalFlagTopics(HfrRestFlagBucket.FAVORITES) }.exceptionOrNull()

        assertEquals(403, (error as? HfrServerException)?.code)
        assertEquals("HFR REST error envelope 403 other", error?.message)
    }

    @Test
    fun `REST returns successful lists and leaves non-envelopes to resource decoders`() = runTest {
        val largeListWithErrorInTitle = LIST_WITH_ERROR_IN_TITLE.replace(
            "title\":\"",
            "title\":\"${"x".repeat(64 * 1_024)}",
        )
        val bodies = listOf(
            OLD_ANONYMOUS_EMPTY,
            LIST_WITH_ERROR_IN_TITLE,
            """{"resource":{"error":true}}""",
            """{"resource":{},"error":true,"error_code":403,"error_description":"Forbidden"}""",
            """{"error":"true"}""",
            """{"error":true""",
            largeListWithErrorInTitle,
        )
        for (body in bodies) {
            server.enqueue(MockResponse().setBody(body))
            assertEquals(body, client.getCategoryFlagTopics(23, HfrRestFlagBucket.PARTICIPATED, useAuth = false))
        }
    }

    @Test
    fun `flag read executor applies the same error and success handling`() = runTest {
        val session = FlagReadSession()
        withContext(Dispatchers.IO + session) {
            server.enqueue(MockResponse().setBody(INTERNAL_ERROR))
            val internal = runCatching { client.getTopicList(22, null, useAuth = true) }.exceptionOrNull()
            assertEquals(500, (internal as? HfrServerException)?.code)

            server.enqueue(MockResponse().setBody(FORBIDDEN))
            val forbidden = runCatching { client.getGlobalFlagTopics(HfrRestFlagBucket.PARTICIPATED) }.exceptionOrNull()
            assertTrue("expected SessionExpiredException, got $forbidden", forbidden is SessionExpiredException)

            server.enqueue(MockResponse().setBody(BAD_REQUEST))
            val badRequest = runCatching { client.getCategoryFlagTopics(23, HfrRestFlagBucket.READ) }.exceptionOrNull()
            assertEquals(403, (badRequest as? HfrServerException)?.code)
            assertEquals("HFR REST error envelope 403 Bad Request", badRequest?.message)

            for (body in listOf(OLD_ANONYMOUS_EMPTY, LIST_WITH_ERROR_IN_TITLE)) {
                server.enqueue(MockResponse().setBody(body))
                assertEquals(body, client.getCategoryFlagTopics(23, HfrRestFlagBucket.PARTICIPATED, useAuth = false))
            }
        }
        assertEquals(5L, session.counters().getValue("applicationCalls"))
        assertEquals(0L, session.counters().getValue("retriesAttempted"))
    }

    @Test
    fun `authenticated call detects a session expired login redirect`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("login form"))

        val error = runCatching {
            client.getTopicList(cat = 13, subcat = null, page = 1, useAuth = true)
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `authenticated REST call detects a login form in HTTP 200 without a redirect`() = runTest {
        server.enqueue(MockResponse().setBody(
            """<form action="/login_validation.php"><input name="pseudo"><input name="password"></form>""",
        ))

        val error = runCatching { client.getTopicList(23, null, useAuth = true) }.exceptionOrNull()

        assertEquals(server.takeRequest().requestUrl.toString(), (error as? SessionExpiredException)?.finalUrl)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `rewriteHateoasHref converts a HATEOAS href into a callable URL with carried over query params`() {
        val href = (
            "https://forum.hardware.fr/api/forums/hardwarefr/categories/" +
                "23/topics/35395/posts/?page=12&results_per_page=40"
            ).toHttpUrl()

        val rewritten = client.rewriteHateoasHref(href)

        assertEquals("https", rewritten.scheme)
        assertEquals("forum.hardware.fr", rewritten.host)
        assertEquals("/webservices/rest_api.php", rewritten.encodedPath)
        assertEquals(
            "forums/hardwarefr/categories/23/topics/35395/posts/",
            rewritten.queryParameter("uri"),
        )
        assertEquals("12", rewritten.queryParameter("page"))
        assertEquals("40", rewritten.queryParameter("results_per_page"))
    }

    @Test
    fun `rewriteHateoasHref keeps a uri-less link clean`() {
        val href = "https://forum.hardware.fr/api/forums/hardwarefr/categories/13/".toHttpUrl()

        val rewritten = client.rewriteHateoasHref(href)

        assertEquals("forums/hardwarefr/categories/13/", rewritten.queryParameter("uri"))
        assertNull(rewritten.queryParameter("page"))
    }

    @Test
    fun `rewriteHateoasHref rejects a wrong host`() {
        val bad: HttpUrl = "https://example.com/api/forums/hardwarefr/categories/".toHttpUrl()

        val error = runCatching { client.rewriteHateoasHref(bad) }.exceptionOrNull()

        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
    }

    @Test
    fun `rewriteHateoasHref rejects a non-api path`() {
        val bad: HttpUrl = "https://forum.hardware.fr/forum2.php?cat=23".toHttpUrl()

        val error = runCatching { client.rewriteHateoasHref(bad) }.exceptionOrNull()

        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
    }

    @Test
    fun `getTopicList rejects resultsPerPage = 0`() = runTest {
        val error = runCatching {
            client.getTopicList(cat = 13, subcat = null, page = 1, resultsPerPage = 0, useAuth = false)
        }.exceptionOrNull()

        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
    }

    @Test
    fun `getTopicList rejects resultsPerPage above the cap`() = runTest {
        val error = runCatching {
            client.getTopicList(cat = 13, subcat = null, page = 1, resultsPerPage = 101, useAuth = false)
        }.exceptionOrNull()

        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
    }

    @Test
    fun `getTopicList rejects page = 0`() = runTest {
        val error = runCatching {
            client.getTopicList(cat = 13, subcat = null, page = 0, resultsPerPage = 50, useAuth = false)
        }.exceptionOrNull()

        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
    }

    @Test
    fun `rewriteHateoasHref strips an incoming uri query param so it does not pollute the rewritten URL`() {
        // Defensive guard: if HFR ever returned a HATEOAS href that already had a `uri=`
        // query (it doesn't today, but the rewrite is the boundary that protects us),
        // the rewritten URL must use the path-derived `uri` value, not the inherited one.
        val href = (
            "https://forum.hardware.fr/api/forums/hardwarefr/categories/" +
                "23/topics/35395/posts/?uri=should-not-leak&page=12&results_per_page=40"
            ).toHttpUrl()

        val rewritten = client.rewriteHateoasHref(href)

        // Only the path-derived `uri` survives — the incoming one is not propagated.
        assertEquals(
            "forums/hardwarefr/categories/23/topics/35395/posts/",
            rewritten.queryParameter("uri"),
        )
        // The other query params still ride along.
        assertEquals("12", rewritten.queryParameter("page"))
        assertEquals("40", rewritten.queryParameter("results_per_page"))
        // And there is exactly one `uri` value, not two.
        assertEquals(
            listOf("forums/hardwarefr/categories/23/topics/35395/posts/"),
            rewritten.queryParameterValues("uri"),
        )
    }

    private fun assertRestCancellation(useAuth: Boolean, duringBody: Boolean) = runTest {
        val listener = CallLifecycleListener()
        val okHttp = OkHttpClient.Builder().eventListener(listener).build()
        val cancellable = HfrApiClient(okHttp, okHttp, server.url("/"), Dispatchers.IO)
        server.enqueue(if (duringBody) {
            MockResponse().setBody("ab").throttleBody(1, 30, TimeUnit.SECONDS)
        } else {
            MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        })
        val inFlight = async(Dispatchers.IO) { cancellable.getCategories(useAuth) }
        try {
            val ready = if (duringBody) listener.responseBodyStarted else listener.requestHeadersSent
            assertTrue("REST call did not reach the barrier", ready.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            if (!duringBody) assertEquals(1L, listener.responseHeadersReceived.count)
            inFlight.assertCancelledAtCallLevel(listener)
        } finally {
            // Manual cancellation only cleans up a failing red test, after the assertions.
            listener.activeCall?.cancel()
            inFlight.cancel()
        }
    }

    private suspend fun Deferred<String>.assertCancelledAtCallLevel(listener: CallLifecycleListener) {
        val completed = CountDownLatch(1)
        invokeOnCompletion { completed.countDown() }
        cancel()
        assertTrue("coroutine cancellation must invoke Call.cancel()",
            listener.canceled.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        assertTrue(requireNotNull(listener.activeCall).isCanceled())
        assertTrue("cancelled REST call must fail promptly",
            listener.terminalFailure.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        assertTrue("cancelled coroutine must complete promptly",
            completed.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        val error = runCatching { await() }.exceptionOrNull()
        assertTrue("CancellationException must propagate, got $error", error is CancellationException)
    }

    private class CallLifecycleListener : EventListener() {
        @Volatile var activeCall: Call? = null
        val requestHeadersSent = CountDownLatch(1)
        val responseHeadersReceived = CountDownLatch(1)
        val responseBodyStarted = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val terminalFailure = CountDownLatch(1)

        override fun callStart(call: Call) { activeCall = call }
        override fun requestHeadersEnd(call: Call, request: Request) { requestHeadersSent.countDown() }
        override fun responseHeadersEnd(call: Call, response: Response) { responseHeadersReceived.countDown() }
        override fun responseBodyStart(call: Call) { responseBodyStarted.countDown() }
        override fun canceled(call: Call) { canceled.countDown() }
        override fun callFailed(call: Call, ioe: IOException) { terminalFailure.countDown() }
    }

    private companion object {
        const val CALL_EVENT_TIMEOUT_SECONDS = 5L
        const val SESSION_COOKIES = "md_id=42; md_user=test; md_passs=test-token"
        // Exact HFR captures from :core:data's rest_*platform_*.json fixtures for #1696.
        const val INTERNAL_ERROR =
            """{"resource":null,"error":true,"error_code":500,"error_description":"Internal error"}"""
        const val FORBIDDEN = """{"resource":null,"error":true,"error_code":403,"error_description":"Forbidden"}"""
        const val BAD_REQUEST = """{"resource":null,"error":true,"error_code":403,"error_description":"Bad Request"}"""
        const val OLD_ANONYMOUS_EMPTY =
            """{"resource":{"page":1,"results_count":0,"results_per_page":0,"resources":[],""" +
                """"list_type":"list","type":"list","href":"https:\/\/forum.hardware.fr\/api\/forums\/hardwarefr\/""" +
                """topics\/participated\/?page=1&results_per_page=25"}}"""
        const val LIST_WITH_ERROR_IN_TITLE =
            """{"resource":{"results_count":1,"resources":[{"id":42,"title":"Quoted \"error\":true"}]}}"""
    }
}

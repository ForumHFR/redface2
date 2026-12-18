package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.network.HfrClient
import fr.forumhfr.redface2.core.parser.HfrParser
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnonymousFavoritePositionResolverTest {
    private lateinit var server: MockWebServer
    private lateinit var resolver: AnonymousFavoritePositionResolver

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val baseUrl = server.url("/")
        val session = Cookie.Builder().name("md_user").value("Test").hostOnlyDomain(baseUrl.host).build()
        val cookieJar = object : CookieJar {
            override fun loadForRequest(url: HttpUrl): List<Cookie> = listOf(session)
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit
        }
        val anonymous = OkHttpClient.Builder().cookieJar(CookieJar.NO_COOKIES).build()
        val authenticated = anonymous.newBuilder().cookieJar(cookieJar).build()
        resolver = AnonymousFavoritePositionResolver(
            client = HfrClient(authenticated, anonymous, authenticated, baseUrl, Dispatchers.Unconfined),
            parser = HfrParser(),
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `last anonymous page excludes the recap and uses the reply count instead of REST totalPages`() = runTest {
        enqueueFixture("topic_dev_p75_msgicon.html")
        val topic = summary(cat = 23, subcat = 550, id = 35_421, replies = 2_986, restPages = 60)

        assertEquals(FlagAddContext(23, 550, 35_421, 75, 2_800_343, 27), resolver.resolveLastPost(topic).getOrThrow())
        assertAnonymousTopicPages(75)
    }

    @Test
    fun `single page uses one request and the rank of the last post`() = runTest {
        enqueueFixture("topic_page_single.html")
        val topic = summary(cat = 1, subcat = 253, id = 999_395, replies = 13, restPages = 1)

        assertEquals(FlagAddContext(1, 253, 999_395, 1, 9_763_604, 14), resolver.resolveLastPost(topic).getOrThrow())
        assertAnonymousTopicPages(1)
    }

    @Test
    fun `the anonymous pager gets one correction and a nonterminal response fails safely`() = runTest {
        enqueueFixture("topic_khakha_page_2.html")
        // The archive has no capture of page 152. Simulate HFR returning page 146 instead.
        enqueueFixture("topic_khakha_page_146.html")
        val topic = summary(cat = 13, subcat = 422, id = 84_540, replies = 79, restPages = 2)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertAnonymousTopicPages(2, 152)
    }

    @Test
    fun `the canonical redirect consumes one of the two anonymous requests`() = runTest {
        val canonicalPath = "/hfr/Discussions/Viepratique/unique-defequer-serenite-sujet_84540_2.htm"
        server.enqueue(
            MockResponse().setResponseCode(301)
                .addHeader("Location", canonicalPath)
                .addHeader("Set-Cookie", "md_user=Unexpected; Path=/"),
        )
        enqueueFixture("topic_khakha_page_2.html")
        server.enqueue(MockResponse().setResponseCode(404))
        val topic = summary(cat = 13, subcat = 422, id = 84_540, replies = 79, restPages = 2)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertEquals(2, server.requestCount)
        val legacyRequest = server.takeRequest()
        val canonicalRequest = server.takeRequest()
        assertEquals("/forum2.php", legacyRequest.requestUrl?.encodedPath)
        assertEquals(canonicalPath, canonicalRequest.requestUrl?.encodedPath)
        assertNull(legacyRequest.getHeader("Cookie"))
        assertNull(canonicalRequest.getHeader("Cookie"))
    }

    @Test
    fun `a topic unavailable to guests never falls back to the signed in client`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(403))
        val topic = summary(cat = 23, subcat = 550, id = 35_421, replies = 10, restPages = 1)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertAnonymousTopicPages(1)
    }

    private fun assertAnonymousTopicPages(vararg pages: Int) {
        assertEquals(pages.size, server.requestCount)
        pages.forEach { page ->
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/forum2.php", request.requestUrl?.encodedPath)
            assertEquals(page.toString(), request.requestUrl?.queryParameter("page"))
            assertNull(request.getHeader("Cookie"))
        }
    }

    private fun enqueueFixture(name: String) {
        val candidates = listOf(
            File("../parser/src/test/resources/fixtures", name),
            File("core/parser/src/test/resources/fixtures", name),
        )
        val fixture = candidates.first { it.isFile }
        server.enqueue(MockResponse().setBody(fixture.readText()))
    }

    private fun summary(cat: Int, subcat: Int, id: Int, replies: Int, restPages: Int) = TopicSummary(
        cat = cat,
        subcat = subcat,
        topicId = id,
        title = "",
        author = "",
        lastReplyAuthor = "",
        lastReplyAt = "",
        replyCount = replies,
        totalPages = restPages,
        isSticky = false,
        isLocked = false,
        hasUnread = null,
        lastReadPage = null,
        lastPostReadId = null,
        flagType = null,
    )
}

package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.network.AnonymousTopicPageReader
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
        val client = OkHttpClient.Builder().cookieJar(cookieJar).build()
        resolver = AnonymousFavoritePositionResolver(
            reader = AnonymousTopicPageReader(client, baseUrl, Dispatchers.Unconfined),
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

        assertEquals(
            FlagAddContext(23, 550, 35_421, 75, 2_800_343, 27, postIndex = 2_987),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertAnonymousTopicPages(75)
    }

    @Test
    fun `rewritten quote link on the last anonymous page supplies the global rank`() = runTest {
        enqueueFixture("topic_apple_2511_last_page.html")
        val topic = summary(cat = 25, subcat = null, id = 2_511, replies = 41_128, restPages = 1_029)

        assertEquals(
            FlagAddContext(25, null, 2_511, 1_029, 939_106, 9, postIndex = 41_129),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertAnonymousTopicPages(1_029)
    }

    @Test
    fun `last anonymous post rank above the page size is rejected`() = runTest {
        enqueueApplePageWithLastRank(41)
        val topic = summary(cat = 25, subcat = null, id = 2_511, replies = 41_128, restPages = 1_029)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertAnonymousTopicPages(1_029)
    }

    @Test
    fun `last anonymous post rank at the page size is accepted`() = runTest {
        enqueueApplePageWithLastRank(40)
        val topic = summary(cat = 25, subcat = null, id = 2_511, replies = 41_128, restPages = 1_029)

        assertEquals(
            FlagAddContext(25, null, 2_511, 1_029, 939_106, 40, postIndex = 41_160),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertAnonymousTopicPages(1_029)
    }

    @Test
    fun `single page uses one request and the rank of the last post`() = runTest {
        enqueueFixture("topic_page_single.html")
        val topic = summary(cat = 1, subcat = 253, id = 999_395, replies = 13, restPages = 1)

        assertEquals(
            FlagAddContext(1, 253, 999_395, 1, 9_763_604, 14, postIndex = 14),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertAnonymousTopicPages(1)
    }

    @Test
    fun `a terminal page with fewer posts than the listing is rejected`() = runTest {
        enqueueFixture("topic_dev_p75_msgicon.html")
        val topic = summary(cat = 23, subcat = 550, id = 35_421, replies = 2_987, restPages = 75)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertAnonymousTopicPages(75)
    }

    @Test
    fun `a newer anonymous terminal page can include more posts than the listing`() = runTest {
        enqueueFixture("topic_dev_p75_msgicon.html")
        val topic = summary(cat = 23, subcat = 550, id = 35_421, replies = 2_985, restPages = 75)

        assertEquals(
            FlagAddContext(23, 550, 35_421, 75, 2_800_343, 27, postIndex = 2_987),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertAnonymousTopicPages(75)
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
    fun `canonical redirects leave room to request the corrected page`() = runTest {
        val canonicalPrefix = "/hfr/Discussions/Viepratique/unique-defequer-serenite-sujet_84540_"
        server.enqueue(
            MockResponse().setResponseCode(301)
                .addHeader("Location", "${canonicalPrefix}2.htm")
                .addHeader("Set-Cookie", "md_user=Unexpected; Path=/"),
        )
        enqueueFixture("topic_khakha_page_2.html")
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "${canonicalPrefix}152.htm"))
        // The archive has no capture of page 152. A different page must still fail safely.
        enqueueFixture("topic_khakha_page_146.html")
        val topic = summary(cat = 13, subcat = 422, id = 84_540, replies = 79, restPages = 2)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertEquals(4, server.requestCount)
        for (page in listOf(2, 152)) {
            val legacyRequest = server.takeRequest()
            val canonicalRequest = server.takeRequest()
            assertEquals("/forum2.php", legacyRequest.requestUrl?.encodedPath)
            assertEquals(page.toString(), legacyRequest.requestUrl?.queryParameter("page"))
            assertEquals("$canonicalPrefix$page.htm", canonicalRequest.requestUrl?.encodedPath)
            assertNull(legacyRequest.getHeader("Cookie"))
            assertNull(canonicalRequest.getHeader("Cookie"))
        }
    }

    @Test
    fun `an anonymous read follows up to two same origin redirects`() = runTest {
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "/intermediate"))
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "/canonical"))
        enqueueFixture("topic_page_single.html")
        val topic = summary(cat = 1, subcat = 253, id = 999_395, replies = 13, restPages = 1)

        assertEquals(
            FlagAddContext(1, 253, 999_395, 1, 9_763_604, 14, postIndex = 14),
            resolver.resolveLastPost(topic).getOrThrow(),
        )
        assertEquals(3, server.requestCount)
        assertEquals("/forum2.php", server.takeRequest().requestUrl?.encodedPath)
        assertEquals("/intermediate", server.takeRequest().requestUrl?.encodedPath)
        assertEquals("/canonical", server.takeRequest().requestUrl?.encodedPath)
    }

    @Test
    fun `an anonymous read refuses a third redirect`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", "/canonical")) }
        enqueueFixture("topic_page_single.html")
        val topic = summary(cat = 1, subcat = 253, id = 999_395, replies = 13, restPages = 1)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `an anonymous read never follows a redirect to another host`() = runTest {
        val localUrl = server.url("/canonical")
        val otherHost = if (localUrl.host == "localhost") "127.0.0.1" else "localhost"
        val target = localUrl.newBuilder().host(otherHost).build()
        server.enqueue(MockResponse().setResponseCode(301).addHeader("Location", target.toString()))
        enqueueFixture("topic_page_single.html")
        val topic = summary(cat = 1, subcat = 253, id = 999_395, replies = 13, restPages = 1)

        assertTrue(resolver.resolveLastPost(topic).isFailure)
        assertEquals(1, server.requestCount)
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
        server.enqueue(MockResponse().setBody(fixture(name)))
    }

    private fun enqueueApplePageWithLastRank(rank: Int) {
        val html = fixture("topic_apple_2511_last_page.html")
        val quoteStart = html.lastIndexOf("<span class=\"md_noclass_cryptlink")
        val spanEnd = "</span>"
        val quoteEnd = html.indexOf(spanEnd, quoteStart) + spanEnd.length
        val quote = """<a href="/hfr/apple/citer-2511-939106-1029-$rank.htm"></a>"""
        server.enqueue(MockResponse().setBody(html.replaceRange(quoteStart, quoteEnd, quote)))
    }

    private fun fixture(name: String): String {
        val candidates = listOf(
            File("../parser/src/test/resources/fixtures", name),
            File("core/parser/src/test/resources/fixtures", name),
        )
        return candidates.first { it.isFile }.readText()
    }

    private fun summary(cat: Int, subcat: Int?, id: Int, replies: Int, restPages: Int) = TopicSummary(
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

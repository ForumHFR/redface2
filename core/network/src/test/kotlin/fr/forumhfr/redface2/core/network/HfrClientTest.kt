package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.model.search.SearchTextScope
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.network.cookie.CookieStore
import fr.forumhfr.redface2.core.network.cookie.PersistentCookieJar
import fr.forumhfr.redface2.core.network.di.NetworkModule
import fr.forumhfr.redface2.core.network.stats.testClientListeners
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Cookie
import okhttp3.EventListener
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

class HfrClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: HfrClient
    private lateinit var anonymousClient: OkHttpClient
    private lateinit var cookies: PersistentCookieJar
    private lateinit var storedCookies: MutableStateFlow<List<Cookie>>

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        storedCookies = MutableStateFlow(emptyList())
        val store = object : CookieStore {
            override fun observe() = storedCookies
            override suspend fun save(cookies: List<Cookie>) { storedCookies.value = cookies }
            override suspend fun clear() { storedCookies.value = emptyList() }
        }
        cookies = PersistentCookieJar(store, Dispatchers.Unconfined)
        val listeners = testClientListeners()
        // Give the base client a cookie jar so the provider must explicitly strip it.
        val anonymousBase = taggedClient("anonymous").newBuilder().cookieJar(cookies).build()
        anonymousClient = NetworkModule.provideAnonymousClient(anonymousBase, listeners)
        client = HfrClient(
            authenticated = NetworkModule.provideAuthenticatedClient(
                taggedClient("authenticated"), cookies, listeners,
            ),
            anonymous = anonymousClient,
            mutation = taggedClient("mutation").newBuilder()
                .retryOnConnectionFailure(false)
                .build(),
            baseUrl = server.url("/"),
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        cookies.close()
        server.shutdown()
    }

    @Test
    fun `private edit uses its real page while MPStorage keeps the default first page`() = runTest {
        server.enqueue(MockResponse().setBody("ok"))
        server.enqueue(MockResponse().setBody("ok"))
        client.getPrivateMessageEditForm(threadId = 3000003, numreponse = 1980000302, page = 4)
        client.getPrivateMessageEditForm(threadId = 3000003, numreponse = 1980000301)

        val edit = server.takeRequest()
        val storage = server.takeRequest()
        val prefix = "/message.php?config=hfr.inc&cat=prive&post=3000003&numreponse="
        val suffix = "&p=1&subcat=0&sondage=0&owntopic=0&new=0"
        assertEquals("${prefix}1980000302&page=4$suffix", edit.path)
        assertEquals("${prefix}1980000301&page=1$suffix", storage.path)
        assertEquals("authenticated", edit.getHeader("X-RF2-Client"))
        assertEquals("authenticated", storage.getHeader("X-RF2-Client"))
        assertEquals("GET", edit.method)
        assertEquals("GET", storage.method)
    }

    @Test
    fun `Wiki detail encodes the full token and uses the anonymous client`() = runTest {
        val html = sharedParserFixture("smiley_wiki_detail-ticento-6.html")
        server.enqueue(MockResponse().addHeader("Content-Type", "text/html; charset=utf-8").setBody(html))

        assertEquals(html, client.getSmileyWikiDetail("[:ticento:6]"))
        val request = server.takeRequest()
        assertEquals("/wikismilies.php?config=hfr.inc&detail=%5B%3Aticento%3A6%5D", request.path)
        assertEquals("anonymous", request.getHeader("X-RF2-Client"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun `Wiki detail HTTP failure propagates as a server error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val error = runCatching { client.getSmileyWikiDetail("[:ticento:6]") }.exceptionOrNull()
        assertTrue(error is HfrServerException)
    }

    @Test
    fun `getPrivateMessageListPage throws SessionExpired on login form served as HTTP 200`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    <html><body>
                      <form action="/login_validation.php?config=hfr.inc">
                        <input name="pseudo">
                        <input name="password" type="password">
                      </form>
                    </body></html>
                    """.trimIndent(),
                ),
        )

        val error = runCatching { client.getPrivateMessageListPage(page = 1) }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `getTopicPage throws SessionExpired when authenticated and final URL is login`() = runTest {
        // Without this hardening, an expired session would be parsed silently as an empty
        // topic — wrong empty screen, no reconnect CTA. Mirrors the getMP protection.
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>login</html>"))

        val error = runCatching {
            client.getTopicPage(cat = 23, post = 35395, page = 1, useAuth = true)
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `getTopicPage with useAuth=false skips session expiry detection`() = runTest {
        // The anonymous prefetch path must NOT raise SessionExpired even on a login-like body:
        // there is no session to expire, the caller wants whatever HTML the server returned.
        val loginLikeBody = """
            <html><body>
              <form action="/login_validation.php?config=hfr.inc">
                <input name="pseudo">
                <input name="password" type="password">
              </form>
            </body></html>
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(loginLikeBody))

        val html = client.getTopicPage(cat = 23, post = 35395, page = 1, useAuth = false)

        assertEquals(loginLikeBody, html)
    }

    @Test
    fun `searchTopics builds the all-categories mixed search URL on anonymous client`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        val html = client.searchTopics(
            query = "kotlin coroutines",
            cat = null,
            page = 1,
            date = LocalDate.of(2026, 5, 22),
            textScope = SearchTextScope.TitlesAndPosts,
        )

        assertEquals("<html><body>ok</body></html>", html)
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("/forum1.php", url.encodedPath)
        assertEquals("anonymous", request.headers["X-RF2-Client"])
        assertEquals(
            "recherches=1&cat=&orderSearch=0&config=hfr.inc&pseud=&search=kotlin%20coroutines&titre=3" +
                "&jour=22&mois=5&annee=2026&resSearch=20&daterange=2&subcat=0&searchtype=1" +
                "&trash=0&trash_post=0&moderation=0",
            url.encodedQuery,
        )
    }

    @Test
    fun `searchTopics encodes the date and range for searches starting on a day and on a single day`() = runTest {
        val date = LocalDate.of(2025, 1, 9)
        val filters = listOf(SearchDateFilter.From(date) to "1", SearchDateFilter.On(date) to "0")
        for ((filter, expectedRange) in filters) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

            client.searchTopics(
                query = "android",
                cat = 10,
                page = 1,
                date = LocalDate.of(2026, 5, 22),
                textScope = SearchTextScope.PostsOnly,
                dateFilter = filter,
            )

            val url = requireNotNull(server.takeRequest().requestUrl)
            assertEquals(expectedRange, url.queryParameter("daterange"))
            assertEquals("9", url.queryParameter("jour"))
            assertEquals("1", url.queryParameter("mois"))
            assertEquals("2025", url.queryParameter("annee"))
        }
    }

    @Test
    fun `searchTopics encodes category scope and explicit page`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        client.searchTopics(
            query = "android",
            cat = 10,
            page = 3,
            date = LocalDate.of(2026, 5, 22),
            textScope = SearchTextScope.TitlesOnly,
        )

        val url = requireNotNull(server.takeRequest().requestUrl)
        assertEquals("10*hfr.inc", url.queryParameter("cat"))
        assertEquals("3", url.queryParameter("page"))
        assertEquals("1", url.queryParameter("titre"))
        assertEquals("1", url.queryParameter("orderSearch"))
    }

    @Test
    fun `searchTopics encodes the author filter on the anonymous client even with an empty query`() = runTest {
        // #402 — author-only search (« Derniers messages » from the profile) : pseud= carries the
        // pseudo (space and all, OkHttp-encoded), search= rides along empty.
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        client.searchTopics(
            query = "",
            cat = null,
            page = 1,
            date = LocalDate.of(2026, 6, 11),
            textScope = SearchTextScope.TitlesAndPosts,
            pseudo = "Lt Ripley",
        )

        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("anonymous", request.headers["X-RF2-Client"])
        assertEquals("Lt Ripley", url.queryParameter("pseud"))
        assertEquals("", url.queryParameter("search"))
        assertNull("page=1 should use HFR's implicit first page", url.queryParameter("page"))
    }

    @Test
    fun `searchTopics encodes posts-only scope`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        client.searchTopics(
            query = "kotlin",
            cat = null,
            page = 1,
            date = LocalDate.of(2026, 5, 22),
            textScope = SearchTextScope.PostsOnly,
        )

        val url = requireNotNull(server.takeRequest().requestUrl)
        assertEquals("0", url.queryParameter("titre"))
        assertEquals("0", url.queryParameter("orderSearch"))
    }

    @Test
    fun `searchInTopic POSTs transsearch on the authenticated client with the form contract`() = runTest {
        // Chantier C (#546) — the response is a topic page ; here we only assert the REQUEST shape
        // (the response round-trip is NOT testable — no live transsearch capture, see the model KDoc).
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        val html = client.searchInTopic(
            cat = 23,
            topicId = 35395,
            word = "betatest",
            spseudo = "XaTriX",
            onlyMatches = true,
            hashCheck = "deadbeef",
            firstnum = 2783602,
            owntopic = 0,
        )

        assertEquals("<html><body>ok</body></html>", html)
        val request = server.takeRequest()
        assertEquals("authenticated", request.headers["X-RF2-Client"])
        assertEquals("POST", request.method)
        assertEquals("/transsearch.php", requireNotNull(request.requestUrl).encodedPath)
        val body = formFields(request.body.readUtf8())
        assertEquals("deadbeef", body["hash_check"])
        assertEquals("35395", body["post"])
        assertEquals("23", body["cat"])
        assertEquals("hfr.inc", body["config"])
        assertEquals("1", body["p"])
        assertEquals("0", body["sondage"])
        assertEquals("0", body["owntopic"])
        assertEquals("betatest", body["word"])
        assertEquals("XaTriX", body["spseudo"])
        // onlyMatches=true ⇒ HFR's `filter` checkbox is checked.
        assertEquals("1", body["filter"])
        assertEquals("0", body["dep"])
        assertEquals("2783602", body["firstnum"])
        // Fresh search ⇒ the JS-managed cursor is sent empty (HFR clears it on submit).
        assertEquals("", body["currentnum"])
    }

    @Test
    fun `searchInTopic omits filter when onlyMatches is false and carries the nav cursor`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        client.searchInTopic(
            cat = 32,
            topicId = 7,
            word = "",
            spseudo = "someone",
            onlyMatches = false,
            hashCheck = "tok",
            firstnum = 16244,
            owntopic = 1,
            currentnum = "16300",
        )

        val body = formFields(server.takeRequest().body.readUtf8())
        // An unchecked HTML checkbox sends no field at all — `filter` must be absent.
        assertNull("filter must be omitted when onlyMatches=false", body["filter"])
        assertEquals("1", body["owntopic"])
        // Navigation cursor carried verbatim so HFR advances to the next match.
        assertEquals("16300", body["currentnum"])
        assertEquals("someone", body["spseudo"])
        assertEquals("", body["word"])
    }

    @Test
    fun `searchInTopic omits firstnum and dep on a navigation step (firstnum null)`() = runTest {
        // Chantier B (#546) — stepping between results must OMIT firstnum (and dep). Re-sending
        // firstnum re-anchors HFR on the FIRST match so the cursor never advances (the stepping bug).
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        client.searchInTopic(
            cat = 23,
            topicId = 35395,
            word = "betatest",
            spseudo = "",
            onlyMatches = false,
            hashCheck = "tok",
            firstnum = null,
            currentnum = "2786594",
        )

        val body = formFields(server.takeRequest().body.readUtf8())
        assertNull("firstnum must be omitted on a navigation step", body["firstnum"])
        assertNull("dep must be omitted on a navigation step", body["dep"])
        // The cursor still rides along so HFR knows the current match to advance from.
        assertEquals("2786594", body["currentnum"])
    }

    @Test
    fun `searchInTopic raises SessionExpired when the authenticated POST lands on login`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>login</html>"))

        val error = runCatching {
            client.searchInTopic(
                cat = 23,
                topicId = 35395,
                word = "x",
                spseudo = "",
                onlyMatches = true,
                hashCheck = "tok",
                firstnum = 1,
            )
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `submitPrivateMessageEdit POSTs bdd_php on the mutation client and forwards the form body`() = runTest {
        // MPStorage write (#6, ADR-014 §4) — GUARDED, NOT OBSERVED LIVE: the bdd.php cat=prive write
        // contract was never captured. Here we only assert the REQUEST shape (endpoint + that the
        // repository-built body, carrying cat=prive as a String, is forwarded verbatim).
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        val body = okhttp3.FormBody.Builder(Charsets.UTF_8)
            .add("hash_check", "deadbeef")
            .add("cat", "prive")
            .add("content_form", """{"data":[]}""")
            .build()

        val html = client.submitPrivateMessageEdit(body)

        assertEquals("<html><body>ok</body></html>", html)
        val request = server.takeRequest()
        assertEquals("mutation", request.headers["X-RF2-Client"])
        assertEquals("POST", request.method)
        assertEquals("/bdd.php", requireNotNull(request.requestUrl).encodedPath)
        assertEquals("hfr.inc", request.requestUrl!!.queryParameter("config"))
        val fields = formFields(request.body.readUtf8())
        assertEquals("deadbeef", fields["hash_check"])
        assertEquals("prive", fields["cat"])
        assertEquals("""{"data":[]}""", fields["content_form"])
    }

    @Test
    fun `submitPollVote POSTs vote_php on the mutation client without Referer and forwards body`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<div class=\"hop\">ok</div>"))
        val formBody = okhttp3.FormBody.Builder(Charsets.UTF_8)
            .add("hash_check", "00000000000000000000000000000000")
            .add("cat", "13")
            .add("page", "1")
            .add("numeropost", "96127")
            .add("reponse", "2")
            .build()

        val html = client.submitPollVote(formBody)

        assertEquals("<div class=\"hop\">ok</div>", html)
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("mutation", request.headers["X-RF2-Client"])
        assertEquals("POST", request.method)
        assertEquals("/user/vote.php", url.encodedPath)
        assertEquals("hfr.inc", url.queryParameter("config"))
        assertNull("live contract requires no Referer", request.headers["Referer"])
        assertEquals(
            mapOf(
                "hash_check" to "00000000000000000000000000000000",
                "cat" to "13",
                "page" to "1",
                "numeropost" to "96127",
                "reponse" to "2",
            ),
            formFields(request.body.readUtf8()),
        )
    }

    @Test
    fun `reply edit new-topic and poll-close use the mutation client`() = runTest {
        val formBody = okhttp3.FormBody.Builder(Charsets.UTF_8)
            .add("hash_check", "deadbeef")
            .build()

        suspend fun assertMutationCall(
            expectedMethod: String,
            expectedPath: String,
            call: suspend () -> Unit,
        ) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

            call()

            val request = server.takeRequest()
            assertEquals("mutation", request.headers["X-RF2-Client"])
            assertEquals(expectedMethod, request.method)
            assertEquals(expectedPath, requireNotNull(request.requestUrl).encodedPath)
        }

        assertMutationCall("POST", "/bddpost.php") { client.submitReply(formBody) }
        assertMutationCall("POST", "/bdd.php") { client.submitEditPost(formBody) }
        assertMutationCall("POST", "/bddpost.php") { client.submitNewTopic(formBody) }
        assertMutationCall("GET", "/user/close_sondage.php") { client.closePoll(cat = 23, topicId = 35395) }
    }

    @Test
    fun `addFlag builds the addflag URL on the mutation client without owntopic mapping`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>Favori positionné</body></html>"))
        val context = FlagAddContext(
            cat = 23,
            subcat = 550,
            topicId = 21748,
            page = 1,
            numreponse = 520054,
            ref = 3,
        )

        val html = withContext(FlagMutationAccount("alice")) { client.addFlag(context) }

        assertTrue(html.contains("Favori positionné"))
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("mutation", request.headers["X-RF2-Client"])
        assertEquals("GET", request.method)
        assertEquals("/user/addflag.php", url.encodedPath)
        assertEquals(
            "config=hfr.inc&cat=23&post=21748&numreponse=520054&page=1&ref=3" +
                "&p=1&sondage=0&owntopic=0&subcat=550",
            url.encodedQuery,
        )
    }

    @Test
    fun `addFlag emits an empty subcat when the topic has none`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        withContext(FlagMutationAccount("alice")) {
            client.addFlag(
                FlagAddContext(cat = 5, subcat = null, topicId = 1000, page = 1, numreponse = 4242, ref = 1),
            )
        }

        val url = requireNotNull(server.takeRequest().requestUrl)
        assertEquals("", url.queryParameter("subcat"))
    }

    @Test
    fun `addFlag surfaces a 302 to the login page without following it`() =
        assertAddFlagLoginRedirect(302, "/login.php")

    @Test
    fun `addFlag surfaces a 303 to the login page without following it`() =
        assertAddFlagLoginRedirect(303, "/login.php")

    @Test
    fun `addFlag surfaces a 302 to login validation without following it`() =
        assertAddFlagLoginRedirect(302, "/login_validation.php")

    private fun assertAddFlagLoginRedirect(status: Int, location: String) = runTest {
        server.enqueue(MockResponse().setResponseCode(status).addHeader("Location", location))
        server.enqueue(MockResponse().setResponseCode(200))
        val context = FlagAddContext(cat = 23, subcat = 550, topicId = 35395, page = 1, numreponse = 1, ref = 1)

        val error = runCatching {
            withContext(FlagMutationAccount("alice")) { client.addFlag(context) }
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `addFlag never follows an HTTP redirect to the topic`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/forum2.php?cat=23&post=35395"))
        server.enqueue(MockResponse().setResponseCode(404))
        val context = FlagAddContext(cat = 23, subcat = 550, topicId = 35395, page = 1, numreponse = 1, ref = 1)

        assertTrue(runCatching { withContext(FlagMutationAccount("alice")) { client.addFlag(context) } }.isFailure)
        assertEquals(1, server.requestCount)
        assertEquals("/user/addflag.php", server.takeRequest().requestUrl?.encodedPath)
    }

    @Test
    fun `owned flag add is stopped when the cookie changes before sending`() = runTest {
        val url = server.url("/")
        val ownerCookie = Cookie.Builder().name("md_user").hostOnlyDomain(url.host)
        cookies.saveFromResponse(url, listOf(ownerCookie.value("Alice").build()))
        val bob = ownerCookie.value("Bob").build()
        val base = taggedClient("mutation").newBuilder()
            .addInterceptor { chain ->
                // Switch after HfrClient has built the request, before OkHttp selects cookies.
                cookies.saveFromResponse(url, listOf(bob))
                chain.proceed(chain.request())
            }
            .build()
        val guarded = HfrClient(
            authenticated = taggedClient("authenticated"),
            anonymous = taggedClient("anonymous"),
            mutation = NetworkModule.provideMutationClient(base, cookies, testClientListeners()),
            baseUrl = url,
            ioDispatcher = Dispatchers.IO,
        )
        val context = FlagAddContext(cat = 23, subcat = 550, topicId = 35395, page = 1, numreponse = 1, ref = 1)
        server.enqueue(MockResponse().setBody("<html>ok</html>"))

        val error = runCatching {
            withContext(FlagMutationAccount("alice")) { guarded.addFlag(context) }
        }.exceptionOrNull()
        assertEquals(0, server.requestCount)
        assertEquals("HFR account changed before a flag mutation", error?.message)

        val result = withContext(FlagMutationAccount("bob")) { guarded.addFlag(context) }
        assertEquals("<html>ok</html>", result)
        assertEquals("md_user=Bob", server.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun `removeFlag builds the delflag URL on the mutation client mapping each type to owntopic`() = runTest {
        // owntopic discriminator: CYAN→1, RED→2, FAVORITE→3 (cf. Flag.kt / protocol-hfr.md).
        listOf(
            FlagType.CYAN to "1",
            FlagType.RED to "2",
            FlagType.FAVORITE to "3",
        ).forEach { (type, expectedOwntopic) ->
            server.enqueue(
                MockResponse().setResponseCode(200).setBody("<html><body>Drapeau effacé avec succès</body></html>"),
            )

            val html = withContext(FlagMutationAccount("alice")) {
                client.removeFlag(cat = 23, subcat = 550, topicId = 35395, type = type, page = 7)
            }

            assertTrue(html.contains("Drapeau effacé avec succès"))
            val request = server.takeRequest()
            val url = requireNotNull(request.requestUrl)
            assertEquals("mutation", request.headers["X-RF2-Client"])
            assertEquals("/user/delflag.php", url.encodedPath)
            assertEquals("hfr.inc", url.queryParameter("config"))
            assertEquals("23", url.queryParameter("cat"))
            assertEquals("550", url.queryParameter("subcat"))
            assertEquals("35395", url.queryParameter("post"))
            assertEquals("7", url.queryParameter("page"))
            assertEquals("1", url.queryParameter("p"))
            assertEquals("0", url.queryParameter("sondage"))
            assertEquals(expectedOwntopic, url.queryParameter("owntopic"))
            assertEquals("0", url.queryParameter("new"))
        }
    }

    @Test
    fun `removeFlag emits an empty subcat when the flag has none`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"))

        withContext(FlagMutationAccount("alice")) {
            client.removeFlag(cat = 5, subcat = null, topicId = 1000, type = FlagType.FAVORITE, page = 1)
        }

        val url = requireNotNull(server.takeRequest().requestUrl)
        // A null subcat serialises as `subcat=` (empty) rather than being dropped, mirroring
        // how HFR's own listing links serialise a missing sub-category.
        assertEquals("", url.queryParameter("subcat"))
    }

    @Test
    fun `removeFlag raises SessionExpired when HFR serves the login form`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>login</html>"))

        val error = runCatching {
            withContext(FlagMutationAccount("alice")) {
                client.removeFlag(cat = 23, subcat = 550, topicId = 35395, type = FlagType.CYAN, page = 1)
            }
        }.exceptionOrNull()

        assertTrue("expected SessionExpiredException, got $error", error is SessionExpiredException)
    }

    @Test
    fun `owned flag removal is stopped before sending a different account cookie`() = runTest {
        val guarded = HfrClient(
            authenticated = taggedClient("authenticated"),
            anonymous = taggedClient("anonymous"),
            mutation = NetworkModule.provideMutationClient(taggedClient("mutation"), cookies, testClientListeners()),
            baseUrl = server.url("/"),
            ioDispatcher = Dispatchers.IO,
        )
        val url = server.url("/")
        cookies.saveFromResponse(url, listOf(Cookie.Builder().name("md_user").value("Bob").hostOnlyDomain(url.host)
            .build()))
        server.enqueue(MockResponse().setBody("<html>ok</html>"))

        val error = runCatching {
            withContext(FlagMutationAccount("alice")) { guarded.removeFlag(23, null, 35395, FlagType.CYAN, 1) }
        }.exceptionOrNull()
        assertEquals("HFR account changed before a flag mutation", error?.message)
        assertEquals(0, server.requestCount)

        val result = withContext(FlagMutationAccount("bob")) { guarded.removeFlag(23, null, 35395, FlagType.CYAN, 1) }
        assertEquals("<html>ok</html>", result)
        assertEquals("md_user=Bob", server.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun `the mutation client rejects untagged flag writes even with a valid cookie`() {
        val url = server.url("/")
        cookies.saveFromResponse(url, listOf(Cookie.Builder().name("md_user").value("Alice").hostOnlyDomain(url.host)
            .build()))
        val guarded = NetworkModule.provideMutationClient(taggedClient("mutation"), cookies, testClientListeners())
        listOf("/user/addflag.php", "/user/delflag.php").forEach { path ->
            server.enqueue(MockResponse().setBody("ok"))
            val request = Request.Builder().url(server.url(path)).build()
            val error = runCatching { guarded.newCall(request).execute().close() }.exceptionOrNull()
            assertEquals("HFR account changed before a flag mutation", error?.message)
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `resolveTopicPageUrl returns the Location of a 301 without following the redirect`() = runTest {
        // Live-proven shape (#277, 2026-06-10) : HFR answers the page=1 probe with a 301
        // whose Location is the relative pretty URL of the REAL page, fragment included.
        server.enqueue(
            MockResponse()
                .setResponseCode(301)
                .addHeader("Location", "/hfr/gsmgpspda/redface-dev-sujet_35421_3.htm#t2786758"),
        )
        // A second response is enqueued on purpose : if the client followed the redirect,
        // it would consume it and requestCount would be 2.
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>page 3</html>"))

        val location = client.resolveTopicPageUrl(cat = 23, post = 35421, numreponse = 2786758)

        assertEquals("/hfr/gsmgpspda/redface-dev-sujet_35421_3.htm#t2786758", location)
        assertEquals("redirect must NOT be followed", 1, server.requestCount)
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("/forum2.php", url.encodedPath)
        assertEquals("anonymous", request.headers["X-RF2-Client"])
        assertEquals("hfr.inc", url.queryParameter("config"))
        assertEquals("23", url.queryParameter("cat"))
        assertEquals("35421", url.queryParameter("post"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals("2786758", url.queryParameter("numreponse"))
    }

    @Test
    fun `getCitingPosts follows the redirect and returns the captured quote-only body`() = runTest {
        val fixture = sharedParserFixture("quote_only_citing_posts.html")
        server.enqueue(
            MockResponse()
                .setResponseCode(301)
                .addHeader("Location", "/hfr/Discussions/Societe/citations-sujet_95092_1.htm"),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(fixture))

        val html = client.getCitingPosts(cat = 13, post = 95_092, numreponse = 23_786_379)

        assertEquals(fixture, html)
        assertEquals("the quote-only read must follow HFR's redirect", 2, server.requestCount)
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("/forum2.php", url.encodedPath)
        assertEquals("anonymous", request.headers["X-RF2-Client"])
        assertEquals("hfr.inc", url.queryParameter("config"))
        assertEquals("13", url.queryParameter("cat"))
        assertEquals("95092", url.queryParameter("post"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals("23786379", url.queryParameter("numreponse"))
        assertEquals("1", url.queryParameter("quote_only"))
        assertEquals(
            "/hfr/Discussions/Societe/citations-sujet_95092_1.htm",
            server.takeRequest().requestUrl?.encodedPath,
        )
    }

    @Test
    fun `getCitingPosts surfaces a server response as typed HfrServerException`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("maintenance"))

        val error = runCatching {
            client.getCitingPosts(cat = 13, post = 95_092, numreponse = 23_786_379)
        }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(503, typed.code)
    }

    @Test
    fun `getPostSource uses the exact anonymous URL without sending installed session cookies`() = runTest {
        installSessionCookies()
        assertEquals(3, cookies.loadForRequest(server.url("/")).size)
        val html = sharedParserFixture("viewbbcode_rich.html")
        server.enqueue(MockResponse().addHeader("Content-Type", "text/html; charset=utf-8").setBody(html))

        assertEquals(html, client.getPostSource(cat = 23, numreponse = 2_808_603))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/viewbbcode.php?config=hfr.inc&cat=23&numreponse=2808603", request.path)
        assertEquals("anonymous", request.getHeader("X-RF2-Client"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun `getPostSource preserves HTTP 404`() = runTest {
        val html = sharedParserFixture("viewbbcode_invalid_category.html")
        server.enqueue(MockResponse().setResponseCode(404).setBody(html))

        val error = runCatching { client.getPostSource(cat = 99_999, numreponse = 2_808_600) }.exceptionOrNull()

        assertEquals(404, (error as HfrServerException).code)
    }

    @Test
    fun `getPostSource rejects redirects without requesting their target`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setBody("login"))

        val error = runCatching { client.getPostSource(cat = 23, numreponse = 2_808_603) }.exceptionOrNull()

        assertEquals(1, server.requestCount)
        assertEquals(302, (error as HfrServerException).code)
    }

    @Test
    fun `getPostSource returns 408 after one GET`() = runTest {
        assertPostSourceDoesNotRetry(MockResponse().setResponseCode(408), 408)
    }

    @Test
    fun `getPostSource returns 503 after one GET even with Retry-After zero`() = runTest {
        assertPostSourceDoesNotRetry(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"), 503)
    }

    @Test
    fun `getPostSource tries only one connection when the first DNS route fails`() = runTest {
        server.enqueue(MockResponse().setBody("reachable by the second route"))
        val reachable = InetAddress.getByName(server.hostName)
        val unreachable = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 2))
        val attempts = mutableListOf<InetSocketAddress>()
        val routed = anonymousClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .dns { listOf(unreachable, reachable) }
            .fastFallback(false)
            .eventListener(object : EventListener() {
                override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                    attempts += inetSocketAddress
                }
            })
            .build()
        val routedClient = HfrClient(
            routed, routed, routed, server.url("/").newBuilder().host("hfr.test").build(), Dispatchers.Unconfined,
        )

        val error = runCatching { routedClient.getPostSource(cat = 23, numreponse = 2_808_603) }.exceptionOrNull()

        assertEquals(listOf(InetSocketAddress(unreachable, server.port)), attempts)
        assertEquals(0, server.requestCount)
        assertTrue("expected a connection failure, got $error", error is IOException)
    }

    private suspend fun assertPostSourceDoesNotRetry(response: MockResponse, code: Int) {
        server.enqueue(response)
        server.enqueue(MockResponse().setBody("late success"))

        val error = runCatching { client.getPostSource(cat = 23, numreponse = 2_808_603) }.exceptionOrNull()

        assertEquals(1, server.requestCount)
        assertEquals("GET", server.takeRequest().method)
        assertEquals(code, (error as HfrServerException).code)
    }

    @Test
    fun `getPostSource bounds even a chunked body without Content-Length`() = runTest {
        val maxBody = "a".repeat(256 * 1024)
        server.enqueue(MockResponse().setChunkedBody(maxBody, 8_192))
        server.enqueue(MockResponse().setChunkedBody(maxBody + "b", 8_192))

        assertEquals(maxBody, client.getPostSource(cat = 23, numreponse = 2_808_603))
        val error = runCatching { client.getPostSource(cat = 23, numreponse = 2_808_603) }.exceptionOrNull()
        assertEquals(IOException::class.java, error?.javaClass)
        assertEquals("HFR post source page is too large", error?.message)
    }

    @Test
    fun `getPostSource times out while the caller remains active`() = runTest {
        server.enqueue(MockResponse().setBody("late page").setHeadersDelay(6, TimeUnit.SECONDS))

        val error = runCatching { client.getPostSource(cat = 23, numreponse = 2_808_603) }.exceptionOrNull()

        assertTrue("expected a call timeout, got $error", error is InterruptedIOException)
    }

    @Test
    fun `cancelling getPostSource during the body read cancels the OkHttp call`() = runTest {
        val listener = CallLifecycleListener()
        val cancellableClient = cancellableClient(listener)
        server.enqueue(MockResponse().setBody("ab").throttleBody(1, 30, TimeUnit.SECONDS))

        val inFlight = async(Dispatchers.IO) {
            cancellableClient.getPostSource(cat = 23, numreponse = 2_808_603)
        }
        try {
            assertTrue(listener.responseBodyStarted.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS))

            inFlight.assertCancelledAtCallLevel(listener)
        } finally {
            listener.cancelCall()
            inFlight.cancel()
        }
    }

    @Test
    fun `resolveTopicPageUrl returns null on a non-redirect response`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>not a redirect</html>"))

        assertNull(client.resolveTopicPageUrl(cat = 23, post = 35421, numreponse = 2786758))
    }

    @Test
    fun `resolveTopicPageUrl returns null when the redirect has no Location header`() = runTest {
        server.enqueue(MockResponse().setResponseCode(301))

        assertNull(client.resolveTopicPageUrl(cat = 23, post = 35421, numreponse = 2786758))
    }

    @Test
    fun `resolveTopicPageUrl returns null on a network failure`() = runTest {
        // Shut the server down so the call fails with an IOException — the method must
        // degrade to null (caller falls back to the search-href page), not throw.
        server.shutdown()

        assertNull(client.resolveTopicPageUrl(cat = 23, post = 35421, numreponse = 2786758))
    }

    @Test
    fun `resolveTopicPageUrl aborts a stalled probe after its dedicated call timeout`() = runTest {
        // Coroutine cancellation now interrupts the Call, but this probe has no external
        // cancellation in the nominal path. Its intrinsic 3 s budget therefore remains enforced
        // by OkHttp (ProbeCallTimeout on the derived no-redirect client). The server stalls the
        // headers for 10 s ; without the dedicated timeout the late answer would be a valid
        // redirect, so the assertNull below would fail too (double signal).
        server.enqueue(
            MockResponse()
                .setResponseCode(301)
                .addHeader("Location", "/hfr/cat/sujet_1_3.htm#t42")
                .setHeadersDelay(10, TimeUnit.SECONDS),
        )

        val startedAtMs = System.currentTimeMillis()
        val location = client.resolveTopicPageUrl(cat = 23, post = 35421, numreponse = 2786758)
        val elapsedMs = System.currentTimeMillis() - startedAtMs

        assertNull("a stalled probe must degrade to the page-1 fallback", location)
        assertTrue(
            "probe must be cut by its own call timeout, not the 30 s default (took ${"$"}{elapsedMs}ms)",
            elapsedMs < 9_000,
        )
    }

    @Test
    fun `cancelling authenticated call before response headers cancels the OkHttp call`() = runTest {
        val listener = CallLifecycleListener()
        val cancellableClient = cancellableClient(listener)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setSocketPolicy(SocketPolicy.NO_RESPONSE),
        )

        val inFlight = async(Dispatchers.IO) {
            cancellableClient.getPrivateMessageListPage(page = 1)
        }
        try {
            assertTrue(
                "the real call did not send its request headers before the test deadline",
                listener.requestHeadersSent.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS),
            )
            assertEquals(
                "response headers must still be pending when cancellation starts",
                1L,
                listener.responseHeadersReceived.count,
            )

            inFlight.assertCancelledAtCallLevel(listener)
        } finally {
            listener.cancelCall()
            inFlight.cancel()
        }
    }

    @Test
    fun `cancelling anonymous call during response body cancels the OkHttp call`() = runTest {
        val listener = CallLifecycleListener()
        val cancellableClient = cancellableClient(listener)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("ab")
                .throttleBody(1, 30, TimeUnit.SECONDS),
        )

        val inFlight = async(Dispatchers.IO) {
            cancellableClient.getTopicPage(cat = 23, post = 35395, page = 2, useAuth = false)
        }
        try {
            assertTrue(
                "the real call did not start consuming the response body before the test deadline",
                listener.responseBodyStarted.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS),
            )

            inFlight.assertCancelledAtCallLevel(listener)
        } finally {
            listener.cancelCall()
            inFlight.cancel()
        }
    }

    @Test
    fun `getTopicPage anonymous surfaces a 500 as HfrServerException carrying the code`() = runTest {
        // #324 — a non-2xx answered by HFR must be typed (HfrServerException) so the read
        // screens can tell « HFR est en panne » (5xx) from a local network cut.
        server.enqueue(MockResponse().setResponseCode(500).setBody("<html>boom</html>"))

        val error = runCatching {
            client.getTopicPage(cat = 23, post = 35395, page = 1, useAuth = false)
        }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(500, typed.code)
        assertTrue("missing status in message: ${typed.message}", "500" in typed.message.orEmpty())
    }

    @Test
    fun `getTopicPage authenticated surfaces a 503 as HfrServerException carrying the code`() = runTest {
        // Covers the shared executeAuthenticatedHtml() path (topic auth, MP list/thread, …).
        server.enqueue(MockResponse().setResponseCode(503).setBody("<html>maintenance</html>"))

        val error = runCatching {
            client.getTopicPage(cat = 23, post = 35395, page = 1, useAuth = true)
        }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(503, typed.code)
    }

    @Test
    fun `getProfile surfaces a 500 as HfrServerException carrying the code`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("<html>boom</html>"))

        val error = runCatching { client.getProfile(userId = 12345) }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(500, typed.code)
    }

    @Test
    fun `getStaffResponsables GETs the exact staff endpoint on the anonymous client`() = runTest {
        // #1112 / #221 — l'annuaire staff global est la source primaire du badge. Le GET doit viser
        // message-smi-mp-aj.php avec responsable=1 (sans cat) et partir sur le client ANONYME.
        server.enqueue(MockResponse().setResponseCode(200).setBody("<table class=\"main\"></table>"))

        val html = client.getStaffResponsables()

        assertEquals("<table class=\"main\"></table>", html)
        val request = server.takeRequest()
        val url = requireNotNull(request.requestUrl)
        assertEquals("GET", request.method)
        assertEquals("anonymous", request.headers["X-RF2-Client"])
        assertEquals("/message-smi-mp-aj.php", url.encodedPath)
        assertEquals("hfr.inc", url.queryParameter("config"))
        assertEquals("0", url.queryParameter("user_id"))
        assertEquals("1", url.queryParameter("responsable"))
        assertNull("l'annuaire staff est global, sans paramètre cat", url.queryParameter("cat"))
    }

    @Test
    fun `getStaffResponsables surfaces a 500 as HfrServerException carrying the code`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("<html>boom</html>"))

        val error = runCatching { client.getStaffResponsables() }.exceptionOrNull()

        val typed = error as? HfrServerException
            ?: throw AssertionError("expected HfrServerException, got $error")
        assertEquals(500, typed.code)
    }

    @Test
    fun `getProfile GETs the exact profile path on the authenticated client with session cookies`() = runTest {
        installSessionCookies()
        val profile = sharedParserFixture("profile/profile_xatrix_authenticated.html")
        server.enqueue(MockResponse().setBody(profile))

        val session = AuthState.Authenticated("test-user", 54596)
        assertEquals(profile, client.getProfile(userId = 54596, session = session))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("authenticated", request.headers["X-RF2-Client"])
        assertEquals("/hfr/profil-54596.htm", requireNotNull(request.requestUrl).encodedPath)
        val sent = request.getHeader("Cookie").orEmpty().split("; ").toSet()
        assertEquals(setOf("md_user=test-user", "md_id=54596", "md_passs=test-session"), sent)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `getProfile without a session sends no cookies and preserves the HTTP rejection`() = runTest {
        for (code in listOf(403, 404)) {
            server.enqueue(MockResponse().setResponseCode(code))

            val error = runCatching { client.getProfile(userId = 54596) }.exceptionOrNull() as HfrServerException

            assertEquals(code, error.code)
            val request = server.takeRequest()
            assertEquals("authenticated", request.getHeader("X-RF2-Client"))
            assertNull(request.getHeader("Cookie"))
            // The next request must also be cookie-free when only a residual cookie remains.
            val url = server.url("/")
            cookies.saveFromResponse(url, listOf(requireNotNull(Cookie.parse(url, "md_id=54596"))))
        }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `getProfile rejects a redirect to login when the session has expired`() = runTest {
        installSessionCookies()
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/login.php"))
        server.enqueue(MockResponse().setBody("login"))

        val error = runCatching { client.getProfile(userId = 54596) }.exceptionOrNull()

        assertEquals(server.url("/login.php").toString(), (error as SessionExpiredException).finalUrl)
        assertEquals("/hfr/profil-54596.htm", server.takeRequest().path)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `getProfile refuses other redirects without requesting their target`() = runTest {
        installSessionCookies()
        val login = server.url("/login.php")
        val otherHost = if (login.host == "localhost") "127.0.0.1" else "localhost"
        val externalLogin = login.newBuilder().host(otherHost).build()
        val otherPort = if (login.port == 65535) 65534 else login.port + 1
        val redirects = listOf(
            302 to "/forum2.php?cat=1",
            301 to "/login.php",
            302 to "/autre/login.php",
            302 to login.newBuilder().port(otherPort).build().toString(),
            302 to login.newBuilder().scheme("https").port(login.port).build().toString(),
            302 to externalLogin.toString(),
        )
        for ((code, location) in redirects) {
            server.enqueue(MockResponse().setResponseCode(code).addHeader("Location", location))
            val error = runCatching { client.getProfile(54596) }.exceptionOrNull() as HfrServerException
            assertEquals(code, error.code)
            assertEquals("/hfr/profil-54596.htm", server.takeRequest().path)
        }
        assertEquals(redirects.size, server.requestCount)
    }

    @Test
    fun `getProfile still rejects an inline login form`() = runTest {
        installSessionCookies()
        server.enqueue(
            MockResponse().setBody(
                """<form action="/login_validation.php"><input name="pseudo"><input name="password"></form>""",
            ),
        )

        val error = runCatching { client.getProfile(54596) }.exceptionOrNull()

        assertTrue(error is SessionExpiredException)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `getProfile drops all residual cookies when md_user is empty`() = runTest {
        val url = server.url("/")
        val residual = listOf("md_user=", "md_id=54596", "md_passs=test-session")
        cookies.saveFromResponse(url, residual.map { requireNotNull(Cookie.parse(url, it)) })
        server.enqueue(MockResponse().setResponseCode(404))

        val error = runCatching { client.getProfile(54596) }.exceptionOrNull() as HfrServerException

        assertEquals(404, error.code)
        assertNull(server.takeRequest().getHeader("Cookie"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `getProfile emits no request when the selected cookies no longer match the requesting session`() = runTest {
        installSessionCookies()
        server.enqueue(MockResponse().setResponseCode(403))

        val error = runCatching {
            client.getProfile(54596, session = AuthState.Authenticated("previous-user", 42))
        }.exceptionOrNull()

        assertTrue(error is ProfileSessionChangedException)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `getProfile with a requesting session refuses missing and expired md_user before sending`() = runTest {
        val url = server.url("/")
        val session = AuthState.Authenticated("test-user", 54596)
        for (userCookie in listOf(null, "md_user=test-user; Max-Age=0")) {
            val residual = listOfNotNull(userCookie, "md_id=54596", "md_passs=test-session")
            storedCookies.value = residual.map { requireNotNull(Cookie.parse(url, it)) }
            assertEquals(storedCookies.value, cookies.state.value)
            server.enqueue(MockResponse().setResponseCode(403))

            val error = runCatching { client.getProfile(54596, session) }.exceptionOrNull()

            assertTrue(error is ProfileSessionChangedException)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `getProfile matches an encoded md_user even if md_id is absent`() = runTest {
        val url = server.url("/")
        cookies.saveFromResponse(url, listOf(requireNotNull(Cookie.parse(url, "md_user=Colonel+MythO"))))
        server.enqueue(MockResponse().setResponseCode(403))

        val result = runCatching { client.getProfile(54596, AuthState.Authenticated("Colonel MythO", 42)) }

        assertEquals(403, (result.exceptionOrNull() as HfrServerException).code)
        assertEquals("md_user=Colonel+MythO", server.takeRequest().getHeader("Cookie"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `getProfile refuses a different md_id even when md_user matches`() = runTest {
        assertProfileRejectsSessionId("md_id=42")
    }

    @Test
    fun `getProfile refuses conflicting md_id cookies`() = runTest {
        assertProfileRejectsSessionId("md_id=54596; Path=/", "md_id=42; Path=/hfr")
    }

    @Test
    fun `getProfile refuses a non-numeric md_id`() = runTest {
        assertProfileRejectsSessionId("md_id=invalid")
    }

    private suspend fun assertProfileRejectsSessionId(vararg idCookies: String) {
        val url = server.url("/")
        val sessionCookies = listOf("md_user=test-user", "md_passs=test-session") + idCookies
        cookies.saveFromResponse(url, sessionCookies.map { requireNotNull(Cookie.parse(url, it)) })
        server.enqueue(MockResponse().setBody("profile"))

        val session = AuthState.Authenticated("test-user", 54596)
        val error = runCatching { client.getProfile(54596, session) }.exceptionOrNull()

        assertTrue("expected ProfileSessionChangedException, got $error", error is ProfileSessionChangedException)
        assertEquals(0, server.requestCount)
    }

    private fun installSessionCookies() {
        val url = server.url("/")
        val session = listOf("md_user=test-user", "md_id=54596", "md_passs=test-session")
        cookies.saveFromResponse(url, session.map { requireNotNull(Cookie.parse(url, it)) })
    }

    @Test
    fun `configuration uses an anonymous GET with an encoded pseudo containing a space`() = runTest {
        val html = sharedParserFixture("profile/configuration_colonel_anonymous.html")
        server.enqueue(MockResponse().addHeader("Content-Type", "text/html; charset=utf-8").setBody(html))

        assertEquals(html, client.getUserConfiguration("Colonel MythO"))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/configuration.php?config=hfr.inc&pseudo=Colonel%20MythO", request.path)
        assertEquals("anonymous", request.getHeader("X-RF2-Client"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun `configuration encodes query delimiters as part of the pseudo`() = runTest {
        server.enqueue(MockResponse().setBody("configuration"))

        client.getUserConfiguration("A&B+é")

        val request = server.takeRequest()
        assertEquals("A&B+é", requireNotNull(request.requestUrl).queryParameter("pseudo"))
        assertEquals(2, requireNotNull(request.requestUrl).querySize)
    }

    @Test
    fun `configuration HTTP failure propagates as a server error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))

        val error = runCatching { client.getUserConfiguration("XaTriX") }.exceptionOrNull()

        assertTrue(error is HfrServerException)
        assertEquals(503, (error as HfrServerException).code)
    }

    /**
     * Decodes an `application/x-www-form-urlencoded` POST body into a field map. A field absent from
     * the body (e.g. an unchecked checkbox) is simply not a key — `map["filter"]` is then `null`.
     */
    private fun formFields(body: String): Map<String, String> =
        body.split("&")
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val name = pair.substringBefore("=")
                val value = pair.substringAfter("=", "")
                java.net.URLDecoder.decode(name, "UTF-8") to java.net.URLDecoder.decode(value, "UTF-8")
            }

    private fun cancellableClient(listener: EventListener): HfrClient = HfrClient(
        authenticated = taggedClient("authenticated", listener),
        anonymous = anonymousClient.newBuilder().eventListener(listener).build(),
        mutation = taggedClient("mutation", listener).newBuilder()
            .retryOnConnectionFailure(false)
            .build(),
        baseUrl = server.url("/"),
        ioDispatcher = Dispatchers.IO,
    )

    private suspend fun Deferred<String>.assertCancelledAtCallLevel(listener: CallLifecycleListener) {
        val coroutineCompleted = CountDownLatch(1)
        invokeOnCompletion { coroutineCompleted.countDown() }

        cancel()

        assertTrue(
            "coroutine cancellation did not invoke Call.cancel() before the test deadline",
            listener.canceled.await(CALL_CANCELLATION_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS),
        )
        assertTrue(
            "the canceled OkHttp call did not reach its terminal callFailed event",
            listener.terminalFailure.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS),
        )
        assertTrue("OkHttp timed out instead of being canceled", listener.failure !is InterruptedIOException)
        assertTrue(
            "the coroutine did not complete promptly after the OkHttp call failed",
            coroutineCompleted.await(CALL_EVENT_TIMEOUT_SECONDS, TimeUnit.SECONDS),
        )
        val error = runCatching { await() }.exceptionOrNull()
        assertTrue("CancellationException must propagate, got ${error?.javaClass}", error is CancellationException)
    }

    private fun taggedClient(tag: String, listener: EventListener = EventListener.NONE): OkHttpClient =
        OkHttpClient.Builder()
            .eventListener(listener)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("X-RF2-Client", tag)
                    .build()
                chain.proceed(request)
            }
            .build()

    /**
     * #783 keeps the real anonymous capture in :core:parser, its single source of truth. Gradle
     * runs a subproject test from that subproject directory while IDE runners commonly use the
     * repository root, so accept exactly those two deterministic layouts instead of copying the
     * 150 KB fixture into :core:network.
     */
    private fun sharedParserFixture(name: String): String {
        val candidates = listOf(
            File("../parser/src/test/resources/fixtures", name),
            File("core/parser/src/test/resources/fixtures", name),
        )
        val file = candidates.firstOrNull { candidate -> candidate.isFile }
            ?: error("Shared parser fixture not found: $name (tried $candidates)")
        return file.readText()
    }

    private class CallLifecycleListener : EventListener() {
        @Volatile
        private var activeCall: Call? = null

        val requestHeadersSent = CountDownLatch(1)
        val responseHeadersReceived = CountDownLatch(1)
        val responseBodyStarted = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val terminalFailure = CountDownLatch(1)
        var failure: IOException? = null
            private set

        override fun callStart(call: Call) {
            activeCall = call
        }

        override fun requestHeadersEnd(call: Call, request: Request) {
            requestHeadersSent.countDown()
        }

        override fun responseHeadersEnd(call: Call, response: Response) {
            responseHeadersReceived.countDown()
        }

        override fun responseBodyStart(call: Call) {
            responseBodyStarted.countDown()
        }

        override fun canceled(call: Call) {
            canceled.countDown()
        }

        override fun callFailed(call: Call, ioe: IOException) {
            failure = ioe
            terminalFailure.countDown()
        }

        fun cancelCall() {
            activeCall?.cancel()
        }
    }

    private companion object {
        private const val CALL_CANCELLATION_TIMEOUT_MILLIS = 750L
        private const val CALL_EVENT_TIMEOUT_SECONDS = 5L
    }
}

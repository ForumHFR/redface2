package fr.forumhfr.redface2.core.data

import fr.forumhfr.redface2.core.data.flags.FlagsJsonModule
import fr.forumhfr.redface2.core.data.flags.GlobalFlagRefresh
import fr.forumhfr.redface2.core.data.flags.RestFlagMappers
import fr.forumhfr.redface2.core.data.flags.decodeFlagPage
import fr.forumhfr.redface2.core.data.flags.decodeGlobalFlags
import fr.forumhfr.redface2.core.data.flags.mergeFlagSnapshot
import fr.forumhfr.redface2.core.data.flags.toEntity
import fr.forumhfr.redface2.core.data.forum.ForumJsonModule
import fr.forumhfr.redface2.core.data.forum.RestForumMappers
import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.network.FlagReadSession
import fr.forumhfr.redface2.core.network.HfrApiClient
import fr.forumhfr.redface2.core.network.cookie.CookieStore
import fr.forumhfr.redface2.core.network.cookie.PersistentCookieJar
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestPlatformCompatibilityTest {
    private val forumJson = ForumJsonModule.provideForumJson()
    private val flagsJson = FlagsJsonModule.provideFlagsJson()

    @Test
    fun `both platforms decode to the same categories`() =
        assertSameDecoding("categories") { body ->
            RestForumMappers.toCategories(forumJson.decodeFromString(body))
        }

    @Test
    fun `both platforms decode to the same subcategories`() =
        assertSameDecoding("subcategories_cat13") { body ->
            RestForumMappers.toSubcategories(forumJson.decodeFromString(body), parentCategoryId = 13)
        }

    @Test
    fun `both platforms decode to the same topic list`() =
        assertSameDecoding("cat13_topics_last") { body ->
            RestForumMappers.toTopicListPage(forumJson.decodeFromString(body), cat = 13, subcat = null)
        }

    @Test
    fun `both platforms decode to the same topic metadata`() =
        assertSameDecoding("topic_meta_23_35421") { body ->
            RestForumMappers.toTopicSummary(forumJson.decodeFromString(body), cat = 23)
        }

    @Test
    fun `both platforms decode to the same grouped global flags`() =
        assertSameDecoding("global_participated") { body ->
            decodeGlobalFlags(flagsJson, body, FlagType.CYAN)
        }

    @Test
    fun `both platforms decode to the same category flags`() =
        assertSameDecoding("cat23_participated") { body ->
            RestFlagMappers.toFlags(decodeFlagPage(flagsJson, body), type = FlagType.CYAN, fallbackCat = 23)
        }

    @Test
    fun `captured Bad Request from an unknown category keeps its REST error code`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(fixture("rest_newplatform_error_403_bad_request.json")))
            val okHttp = OkHttpClient()
            val api = HfrApiClient(okHttp, okHttp, server.url("/"), Dispatchers.IO)

            val error = runCatching { api.getTopicList(999, null, useAuth = false) }.exceptionOrNull()

            assertEquals(403, (error as? HfrServerException)?.code)
            assertEquals("HFR REST error envelope 403 Bad Request", error?.message)
        }
    }

    @Test
    fun `old platform empty global flags reconcile only with the cache owner cookie on the wire`() = runTest {
        val now = Instant.parse("2026-11-15T12:00:00Z")
        val type = FlagType.CYAN
        val body = fixture("rest_oldplatform_global_participated.json")
        val row = decodeGlobalFlags(flagsJson, body, type).observations.first().copy(hasUnread = true)
            .toEntity("xat", now.minusSeconds(1), FlagSource.BUCKET)
        val sticky = row.copy(topicId = row.topicId + 1, source = FlagSource.STICKY)
        val old = FlagCacheSnapshot(listOf(row, sticky), emptyList())
        val cases = listOf(
            Triple("md_user=XaT; Max-Age=0", null, null),
            Triple("md_user=Other", "md_user=Other", "other"),
            Triple("md_user=XaT", "md_user=XaT", "xat"),
        )
        MockWebServer().use { server ->
            for ((storedCookie, sentCookie, owner) in cases) {
                server.enqueue(MockResponse().setBody(fixture("rest_oldplatform_flags_anon_empty.json")))
                val url = server.url("/")
                val cookie = requireNotNull(Cookie.parse(url, storedCookie))
                val store = mockk<CookieStore>()
                every { store.observe() } returns flowOf(listOf(cookie))
                PersistentCookieJar(store, Dispatchers.Unconfined).use { jar ->
                    val authenticated = OkHttpClient.Builder().cookieJar(jar).build()
                    val api = HfrApiClient(authenticated, OkHttpClient(), url, Dispatchers.Unconfined)
                    val refresh = GlobalFlagRefresh(api, flagsJson, Clock.fixed(now, ZoneOffset.UTC))

                    val batch = withContext(FlagReadSession()) { refresh.collect(type) }
                        .copy(strategy = FlagsRefreshStrategy.GLOBAL_ONLY)

                    assertNull(batch.cause)
                    val request = requireNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                    assertEquals(storedCookie, sentCookie, request.getHeader("Cookie"))
                    val response = requireNotNull(batch.globalResponse)
                    assertTrue(response.observations.isEmpty())
                    assertEquals(storedCookie, owner, response.sessionOwner)
                    val merged = mergeFlagSnapshot(old, row.userId, type, batch)
                    val expected = if (owner == row.userId) listOf(row.copy(
                        hasUnread = false, lastReadPage = row.totalPages, lastPosition = row.replyCount + 1,
                        lastPostReadId = null, fetchedAt = now,
                    ), sticky) else old.rows
                    assertEquals(storedCookie, expected, merged.rows)
                }
            }
        }
    }

    private fun <T> assertSameDecoding(capture: String, decode: (String) -> T) {
        val old = decode(fixture("rest_oldplatform_$capture.json"))
        val new = decode(fixture("rest_newplatform_$capture.json"))
        assertEquals(capture, old, new)
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/fixtures/$name")) { "Missing fixture: $name" }.readText()
}

package fr.forumhfr.redface2.core.data

import fr.forumhfr.redface2.core.data.flags.FlagsJsonModule
import fr.forumhfr.redface2.core.data.flags.RestFlagMappers
import fr.forumhfr.redface2.core.data.flags.decodeFlagPage
import fr.forumhfr.redface2.core.data.flags.decodeGlobalFlags
import fr.forumhfr.redface2.core.data.forum.ForumJsonModule
import fr.forumhfr.redface2.core.data.forum.RestForumMappers
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.network.HfrApiClient
import fr.forumhfr.redface2.core.network.HfrRestFlagBucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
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
    fun `old platform global flags without cookies decode as a valid empty list`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(fixture("rest_oldplatform_flags_anon_empty.json")))
            val noCookies = OkHttpClient()
            val api = HfrApiClient(noCookies, noCookies, server.url("/"), Dispatchers.IO)

            val body = api.getGlobalFlagTopics(HfrRestFlagBucket.PARTICIPATED)

            assertNull(server.takeRequest().getHeader("Cookie"))
            assertTrue(decodeGlobalFlags(flagsJson, body, FlagType.CYAN).observations.isEmpty())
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

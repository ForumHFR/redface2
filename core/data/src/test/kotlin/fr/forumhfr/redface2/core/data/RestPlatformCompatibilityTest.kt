package fr.forumhfr.redface2.core.data

import fr.forumhfr.redface2.core.data.flags.FlagsJsonModule
import fr.forumhfr.redface2.core.data.flags.RestFlagMappers
import fr.forumhfr.redface2.core.data.flags.decodeFlagPage
import fr.forumhfr.redface2.core.data.flags.decodeGlobalFlags
import fr.forumhfr.redface2.core.data.forum.ForumJsonModule
import fr.forumhfr.redface2.core.data.forum.RestForumMappers
import fr.forumhfr.redface2.core.model.FlagType
import org.junit.Assert.assertEquals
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

    private fun <T> assertSameDecoding(capture: String, decode: (String) -> T) {
        val old = decode(fixture("rest_oldplatform_$capture.json"))
        val new = decode(fixture("rest_newplatform_$capture.json"))
        assertEquals(capture, old, new)
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/fixtures/$name")) { "Missing fixture: $name" }.readText()
}

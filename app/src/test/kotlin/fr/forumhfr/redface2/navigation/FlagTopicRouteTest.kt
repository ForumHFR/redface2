package fr.forumhfr.redface2.navigation

import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagTopicRouteTest {
    @Test
    fun `an explicitly chosen last-read page preserves exact anchoring even at the end of the topic`() {
        val route = flagTopicRoute(flag, page = flag.totalPages, resumeReading = false)

        assertEquals(5, route.page)
        assertEquals(123, route.scrollTo)
        assertFalse(route.resumeFlagReading)
        assertTrue(route.forceRefresh)
    }

    @Test
    fun `only a resume carries the last-read id to a different page`() {
        val outOfBounds = flag.copy(lastReadPage = 7)
        val resume = flagTopicRoute(outOfBounds, page = 5, resumeReading = true)

        assertEquals(123, resume.scrollTo)
        assertTrue(resume.resumeFlagReading)
        assertNull(flagTopicRoute(outOfBounds, page = 5, resumeReading = false).scrollTo)
    }

    @Test
    fun `resuming a stale flag resolves the new favorite post without using the old anchor`() {
        val stale = flag.copy(isPositionStale = true, favoriteResumePostId = 456)

        assertEquals(
            TopicRoute(cat = 13, post = 42, scrollTo = 456, forceRefresh = true, resolveScrollToPage = true),
            flagTopicRoute(stale, page = 5, resumeReading = true),
        )
        assertEquals(
            TopicRoute(cat = 13, post = 42, page = 5),
            flagTopicRoute(stale, page = 5, resumeReading = false),
        )
    }

    @Test
    fun `resuming a stale flag without a new target opens page one`() {
        val stale = flag.copy(isPositionStale = true)

        assertEquals(TopicRoute(cat = 13, post = 42), flagTopicRoute(stale, page = 5, resumeReading = true))
    }

    private val flag = Flag(
        cat = 13,
        subcat = null,
        topicId = 42,
        title = "Topic",
        totalPages = 5,
        replyCount = 42,
        type = FlagType.CYAN,
        hasUnread = false,
        lastReadPage = 5,
        lastPostReadId = 123,
        firstPostAuthor = "Author",
        lastReplyAuthor = "Reader",
        lastReplyAt = "",
    )
}

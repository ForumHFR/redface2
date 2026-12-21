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
    fun `resuming a moved favourite uses its placement page while probing the post`() {
        val stale = flag.copy(isPositionStale = true, favoriteResumePostId = 456, lastReadPage = 4)

        assertEquals(
            TopicRoute(
                cat = 13, post = 42, page = 4, scrollTo = 456,
                forceRefresh = true, resolveScrollToPage = true, resumeFlagReading = true,
            ),
            flagTopicRoute(stale, page = 4, resumeReading = true),
        )
    }

    @Test
    fun `explicitly opening a stale flag's last page forces a refresh without an anchor`() {
        val stale = flag.copy(isPositionStale = true, favoriteResumePostId = 456)

        assertEquals(
            TopicRoute(cat = 13, post = 42, page = 5, forceRefresh = true),
            flagTopicRoute(stale, page = 5, resumeReading = false),
        )
        assertEquals(TopicRoute(cat = 13, post = 42, page = 3), flagTopicRoute(stale, 3, resumeReading = false))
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

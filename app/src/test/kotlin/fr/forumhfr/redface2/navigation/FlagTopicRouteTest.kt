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

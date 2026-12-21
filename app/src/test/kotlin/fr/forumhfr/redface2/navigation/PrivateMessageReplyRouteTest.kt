package fr.forumhfr.redface2.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateMessageReplyRouteTest {

    @Test
    fun `legacy quote route accepts a recap reference`() {
        val route = PrivateMessageReplyRoute(threadId = 42, page = 2, quotedNumreponse = 101, quoteRef = 0)

        assertEquals(0, route.quoteRef)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `legacy quote route rejects a negative reference`() {
        PrivateMessageReplyRoute(threadId = 42, page = 2, quotedNumreponse = 101, quoteRef = -1)
    }
}

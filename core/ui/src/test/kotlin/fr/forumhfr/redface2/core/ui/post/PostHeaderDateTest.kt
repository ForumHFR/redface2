package fr.forumhfr.redface2.core.ui.post

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class PostHeaderDateTest {
    @Test
    fun `the current year keeps the seconds and leaves the year out`() {
        val date = postHeaderDate(Instant.parse("2026-12-29T11:12:12Z"), now = Instant.parse("2026-12-30T00:00:00Z"))
        assertEquals(PostHeaderDate("29/12 12:12:12", "29/12 12:12", "29/12", "29/12/2026 12:12:12"), date)
    }

    @Test
    fun `another year shows two digits and no seconds`() {
        val date = postHeaderDate(Instant.parse("2025-12-29T11:12:12Z"), now = Instant.parse("2026-12-30T00:00:00Z"))
        assertEquals(PostHeaderDate("29/12/25 12:12", "29/12/25 12:12", "29/12/25", "29/12/2025 12:12:12"), date)
    }

    @Test
    fun `the year changes at midnight in Paris`() {
        // 23:30 UTC on 31 December is already 2027 in Paris, for the post and for the reader alike.
        val newYear = Instant.parse("2026-12-31T23:30:00Z")
        assertEquals("01/01 00:30:00", postHeaderDate(newYear, now = newYear).text)
        assertEquals("31/12/26 23:59", postHeaderDate(Instant.parse("2026-12-31T22:59:59Z"), now = newYear).text)
    }
}

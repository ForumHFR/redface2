package fr.forumhfr.redface2.feature.messages

import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxEntriesTest {

    @Test
    fun `current year uses capitalized French month names in conversation order`() {
        val entries = inboxEntries(
            conversations = listOf(
                summary(1, "2026-12-10T12:00:00Z"),
                summary(2, "2026-12-03T12:00:00Z"),
                summary(3, "2026-11-28T12:00:00Z"),
                summary(4, "2026-08-01T12:00:00Z"),
            ),
            now = now,
            zone = paris,
        )

        assertEquals(listOf("Décembre", 1, 2, "Novembre", 3, "Août", 4), entries.labelsAndThreadIds())
    }

    @Test
    fun `past years use one heading across adjacent months of the same year`() {
        val entries = inboxEntries(
            conversations = listOf(
                summary(1, "2025-11-28T12:00:00Z"),
                summary(2, "2025-01-03T12:00:00Z"),
                summary(3, "2024-12-31T12:00:00Z"),
            ),
            now = now,
            zone = paris,
        )

        assertEquals(listOf("2025", 1, 2, "2024", 3), entries.labelsAndThreadIds())
    }

    @Test
    fun `Paris year rollover applies to both the clock and the conversation timestamps`() {
        val newYearInParis = Instant.parse("2026-12-31T23:30:00Z")
        val entries = inboxEntries(
            conversations = listOf(
                summary(1, "2027-01-01T00:15:00Z"),
                summary(2, "2026-12-31T23:30:00Z"),
                summary(3, "2026-12-31T22:30:00Z"),
            ),
            now = newYearInParis,
            zone = paris,
        )

        assertEquals(listOf("Janvier", 1, 2, "2026", 3), entries.labelsAndThreadIds())
    }

    @Test
    fun `a returning period gets a new heading and all keys are distinct`() {
        val entries = inboxEntries(
            conversations = listOf(
                summary(1, "2026-12-12T12:00:00Z"),
                summary(2, "2026-11-28T12:00:00Z"),
                summary(3, "2026-12-03T12:00:00Z"),
            ),
            now = now,
            zone = paris,
        )

        assertEquals(listOf("Décembre", 1, "Novembre", 2, "Décembre", 3), entries.labelsAndThreadIds())
        val keys = entries.map(InboxEntry::key)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(listOf(1, 2, 3), keys.filterIsInstance<Int>())
        assertEquals(3, keys.filterIsInstance<String>().size)
    }

    @Test
    fun `a future year shares its month heading with the current year`() {
        val entries = inboxEntries(
            conversations = listOf(
                summary(1, "2028-12-04T12:00:00Z"),
                summary(2, "2026-12-03T12:00:00Z"),
            ),
            now = now,
            zone = paris,
        )

        assertEquals(listOf("Décembre", 1, 2), entries.labelsAndThreadIds())
    }

    @Test
    fun `empty inbox has no entries`() {
        assertTrue(inboxEntries(emptyList(), now, paris).isEmpty())
    }

    private fun List<InboxEntry>.labelsAndThreadIds(): List<Any> = map { entry ->
        when (entry) {
            is InboxEntry.PeriodHeader -> entry.label
            is InboxEntry.Conversation -> entry.summary.threadId
        }
    }

    private fun summary(threadId: Int, date: String) = PrivateMessageSummary(
        threadId = threadId,
        correspondent = "Correspondent $threadId",
        subject = "Subject $threadId",
        date = Instant.parse(date),
        hasUnread = false,
    )

    private companion object {
        val now = Instant.parse("2026-12-15T12:00:00Z")
        val paris = ZoneId.of("Europe/Paris")
    }
}

package fr.forumhfr.redface2.feature.messages

import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

internal val inboxZone: ZoneId = ZoneId.of("Europe/Paris")

internal sealed interface InboxEntry {
    val key: Any

    data class PeriodHeader(override val key: String, val label: String) : InboxEntry

    data class Conversation(val summary: PrivateMessageSummary) : InboxEntry {
        override val key: Int get() = summary.threadId
    }
}

/** Inserts a heading at each period change, preserving the server's order within the inbox page. */
internal fun inboxEntries(
    conversations: List<PrivateMessageSummary>,
    now: Instant,
    zone: ZoneId,
): List<InboxEntry> = buildList {
    val currentYear = now.atZone(zone).year
    var previousPeriod: InboxPeriod? = null
    for (conversation in conversations) {
        val date = conversation.date.atZone(zone)
        val period = if (date.year < currentYear) {
            InboxPeriod(year = date.year)
        } else {
            InboxPeriod(year = currentYear, month = date.month)
        }
        if (period != previousPeriod) {
            // The first thread identifies this run even if the same period reappears later.
            add(InboxEntry.PeriodHeader(key = "inbox-period-${conversation.threadId}", label = period.label()))
            previousPeriod = period
        }
        add(InboxEntry.Conversation(conversation))
    }
}

private data class InboxPeriod(val year: Int, val month: Month? = null) {
    fun label(): String = month
        ?.getDisplayName(TextStyle.FULL_STANDALONE, Locale.FRANCE)
        ?.replaceFirstChar { it.titlecase(Locale.FRANCE) }
        ?: year.toString()
}

package fr.forumhfr.redface2.feature.messages

import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrivateMessageMultiQuoteTest {

    @Test
    fun `recap selection keeps the displayed page zero ref and message details`() {
        val message = message(numreponse = 202, author = "Alice", quoteRef = 0)

        val selection = message.toPrivateMessageQuoteSelectionOrNull(page = 2)

        assertEquals(QuoteLocator(page = 2, numreponse = 202, ref = 0), selection?.locator)
        assertEquals("Alice", selection?.author)
        assertEquals("Corps du message", selection?.excerpt)
    }

    @Test
    fun `selection fails closed with a missing or negative ref`() {
        assertNull(message(numreponse = 202, author = "Alice", quoteRef = null)
            .toPrivateMessageQuoteSelectionOrNull(page = 4))
        assertNull(message(numreponse = 202, author = "Alice", quoteRef = -1)
            .toPrivateMessageQuoteSelectionOrNull(page = 4))
    }

    @Test
    fun `blocking an author finds their selections across pages canonically`() {
        val selections = listOf(
            selection(numreponse = 101, page = 1, author = "Alice"),
            selection(numreponse = 202, page = 4, author = "Bob"),
            selection(numreponse = 303, page = 8, author = "ALICE"),
        )

        assertEquals(
            setOf(101, 303),
            hiddenMultiQuoteNumreponses(
                selections = selections,
                page = 4,
                collapsedNumreponses = emptySet(),
                newlyBlockedAuthors = setOf("alice"),
            ),
        )
    }

    @Test
    fun `only collapsed selections from the current page are removed when the blacklist is unchanged`() {
        val selections = listOf(
            selection(numreponse = 101, page = 1, author = "Alice"),
            selection(numreponse = 202, page = 2, author = "Alice"),
            selection(numreponse = 203, page = 2, author = "Alice"),
        )

        assertEquals(
            setOf(202),
            hiddenMultiQuoteNumreponses(
                selections = selections,
                page = 2,
                collapsedNumreponses = setOf(101, 202),
                newlyBlockedAuthors = emptySet(),
            ),
        )
    }

    private fun selection(numreponse: Int, page: Int, author: String): QuoteSelection = QuoteSelection(
        locator = QuoteLocator(page = page, numreponse = numreponse, ref = 1),
        author = author,
        excerpt = "Extrait",
    )

    private fun message(numreponse: Int, author: String, quoteRef: Int?): Post = Post(
        numreponse = numreponse,
        author = author,
        date = Instant.EPOCH,
        content = PostContent(
            blocks = listOf(
                PostBlock.Paragraph(listOf(PostInline.Text("Corps du message"))),
            ),
        ),
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quoteRef = quoteRef,
        quotedAuthors = emptyList(),
        postIndex = null,
    )
}

package fr.forumhfr.redface2.feature.messages

import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadPagePreviewTest {
    private val secret = PostContent(listOf(PostBlock.Fixed("hidden")))
    private val body = PostContent(
        listOf(
            PostBlock.Quote("Bob", 10, 1, secret),
            PostBlock.Spoiler(null, secret),
            PostBlock.Paragraph(listOf(PostInline.Text("Hi"), PostInline.InlineImage("private", "image"))),
            PostBlock.Image("private", "image"),
        ),
    )
    private val post = Post(1, "Alice", Instant.EPOCH, body, null, false, false, emptyList(), null)
    private val thread = PrivateMessageThread(
        threadId = 42,
        subject = "Subject",
        correspondent = "Alice",
        messages = listOf(post, post.copy(numreponse = 2, author = " BOB ")),
        page = 1,
        totalPages = 4,
    )
    private val valid = MutableStateFlow(true)
    private val snapshot = PrivateMessageThreadPreview(thread, valid)
    private val state = PrivateMessageThreadUiState.initial(PrivateMessageThreadRequest(42, 2)).copy(
        connectedPseudo = "reader",
        mode = PrivateMessageThreadUiState.Mode.Content(
            thread.copy(page = 2), PrivateMessageThreadPage.Source.NETWORK, blockedAuthorsAddedAt = mapOf("bob" to 1L),
        ),
        totalPages = 4,
    )
    private val landing = resolveThreadLanding(1, "reader", 1, null)

    @Test
    fun `unseen previous starts at zero and preserves markup with both blacklist masks`() {
        assertTrue(landing is PrivateMessagePageLanding.Top)
        val source = ThreadPreviewSource(snapshot, landing)
        val preview = requireNotNull(source.project(state, 1))
        assertEquals(PrivateMessageScrollAnchor(0, 0), preview.position)
        assertEquals(body, preview.content.thread.messages.first().content)
        assertEquals(setOf(2), preview.content.hiddenNumreponses)
        assertEquals(setOf("bob"), preview.content.blockedQuoteAuthors)
        assertEquals(mapOf("bob" to 1L), preview.content.blockedAuthorsAddedAt)
    }

    @Test
    fun `stale owners wrong pages and revoked slots always return a miss`() {
        val source = ThreadPreviewSource(snapshot, landing)
        assertNull(source.project(state.copy(connectedPseudo = "other"), 1))
        assertNull(source.project(state.copy(request = PrivateMessageThreadRequest(7)), 1))
        assertNull(source.project(state, 3))
        valid.value = false
        assertNull(source.project(state, 1))
    }

    @Test
    fun `a long message restores its anchor even without departure measurements`() {
        val anchor = PrivateMessageScrollAnchor(0, 1300)
        val source = ThreadPreviewSource(snapshot, resolveThreadLanding(7, "reader", 1, anchor))
        assertEquals(anchor, source.project(state, 1)?.position)
        assertEquals(anchor, source.project(state.copy(fullWidthPosts = true), 1)?.position)
    }

    @Test
    fun `only the placed aligned generation uncovers cache even while network is outstanding`() {
        val journey = ThreadFlight(1, forward = false, arrived = true)
        val alignment = PrivateMessageListAlignment()
        val target = state.copy(page = 1, pageGeneration = 2, isRefreshing = true)
        fun result(current: PrivateMessageThreadUiState) =
            resolveThreadReleaseResult(journey, state, current, alignment)

        assertEquals(ThreadReleaseResult.WAIT, result(state.copy(isRefreshing = true, pendingPage = 1)))
        assertEquals(ThreadReleaseResult.RETURN, result(state))
        alignment.placed = ThreadPlacement(1, 1)
        alignment.onLandingApplied(1)
        assertEquals(ThreadReleaseResult.WAIT, result(target))
        alignment.placed = target.placement()
        assertEquals(ThreadReleaseResult.WAIT, result(target.copy(pageLanding = landing)))
        assertEquals(ThreadReleaseResult.REVEAL, result(target))
    }
}

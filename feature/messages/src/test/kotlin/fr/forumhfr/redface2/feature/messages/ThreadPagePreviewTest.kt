package fr.forumhfr.redface2.feature.messages

import androidx.compose.ui.unit.IntSize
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
            thread.copy(page = 2), PrivateMessageThreadPage.Source.NETWORK, blockedQuoteAuthors = setOf("bob"),
        ),
        totalPages = 4,
    )
    private val landing = resolveThreadLanding(1, "reader", 1, null)

    @Test
    fun `unseen previous starts at zero and the rows drop blocked bodies quotes spoilers and media sources`() {
        assertTrue(landing is PrivateMessagePageLanding.Top)
        val source = ThreadPreviewSource(snapshot, landing)
        val preview = requireNotNull(source.project(state, 1, null))
        assertNull(preview.geometry)
        assertEquals("Hi▧", preview.rows.first().excerpt)
        assertEquals(1, preview.rows.first().imageCount)
        assertNull(preview.rows.last().excerpt)
        assertEquals(0, preview.rows.last().imageCount)
    }

    @Test
    fun `stale owners wrong pages and revoked slots always return a miss`() {
        val source = ThreadPreviewSource(snapshot, landing)
        assertNull(source.project(state.copy(connectedPseudo = "other"), 1, null))
        assertNull(source.project(state.copy(request = PrivateMessageThreadRequest(7)), 1, null))
        assertNull(source.project(state, 3, null))
        valid.value = false
        assertNull(source.project(state, 1, null))
    }

    @Test
    fun `a long message needs the exact saved viewport to project its anchor`() {
        val anchor = PrivateMessageScrollAnchor(0, 1300)
        val geometry = ThreadGeometry(anchor, IntSize(900, 1080), false, mapOf(0 to 4000), mapOf(0 to -1300))
        val source = ThreadPreviewSource(snapshot, resolveThreadLanding(7, "reader", 1, anchor))
        assertEquals(geometry, source.project(state, 1, geometry)?.geometry)
        assertNull(source.project(state, 1, null))
        assertNull(source.project(state, 1, geometry.copy(anchor = anchor.copy(offset = 13))))
        assertNull(source.project(state.copy(fullWidthPosts = true), 1, geometry))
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

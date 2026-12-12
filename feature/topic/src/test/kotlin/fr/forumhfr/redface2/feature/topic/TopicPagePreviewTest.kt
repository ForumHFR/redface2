package fr.forumhfr.redface2.feature.topic

import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicPagePreviewTest {
    private val posts = List(3) { index ->
        Post(100 + index, "Author", Instant.EPOCH, PostContent(emptyList()), null, false, false, emptyList(), null)
    }
    private val poll = Poll("Question", emptyList(), false, 0, false)
    private val loaded = TopicUiState.Mode.Loaded(fakeTopic(2, 3, posts = posts, poll = poll))

    @Test
    fun `previous lands on its last post including the HFR recap but excluding the closing card`() {
        val previous = resolveSwipeLanding(3, 2, null)
        val preview = requireNotNull(resolveTopicPreview(loaded, previous))
        assertEquals(TopicScrollAnchor(3, 0), previous.position(3))
        assertEquals(previous.position(3), preview.position)
        assertTrue(preview.fits(1080, false))
        assertEquals(TopicScrollAnchor(1, 0), previous.position(1))
        assertNull(previous.position(0))
        assertFalse(preview.lastPage)
        assertEquals(poll.question, preview.question)
    }

    @Test
    fun `new forward pages and non adjacent jumps start at the poll slot`() {
        val next = resolveSwipeLanding(1, 2, null)
        assertEquals(TopicScrollAnchor(0, 0), next.position(3))
        assertEquals(next, resolveSwipeLanding(4, 2, null))
        val candidate = requireNotNull(resolveTopicPreview(loaded, next))
        assertEquals(next.position(3), candidate.position)
        assertTrue(candidate.fits(1080, false))
        val empty = TopicUiState.Mode.Loaded(fakeTopic(2, 2))
        val preview = requireNotNull(resolveTopicPreview(empty, next))
        assertTrue(preview.lastPage)
        assertTrue(preview.rows.isEmpty())
        assertNull(next.position(0))
    }

    @Test
    fun `either direction allows a deep offset unless a known viewport differs`() {
        val anchor = TopicScrollAnchor(1, 1200)
        val landing = resolveSwipeLanding(3, 2, anchor)
        assertEquals(landing, resolveSwipeLanding(1, 2, anchor))
        assertEquals(anchor, landing.position(3))
        val geometry = TopicPageGeometry(anchor, 1080, false, mapOf(1 to 3600), 900, mapOf(1 to -1200))
        val preview = requireNotNull(resolveTopicPreview(loaded, landing, geometry))
        assertEquals(anchor, preview.position)
        assertTrue(preview.fits(1080, false))
        assertFalse(preview.fits(1080, true))
        assertFalse(preview.fits(720, false))
        assertTrue(requireNotNull(resolveTopicPreview(loaded, landing)).fits(1080, false))
        val otherRow = geometry.copy(heights = mapOf(2 to 3600))
        assertTrue(requireNotNull(resolveTopicPreview(loaded, landing, otherRow)).fits(1080, false))
    }

    @Test
    fun `a visible poll does not rule out a matching viewport`() {
        val anchor = TopicScrollAnchor(0, 60)
        val geometry = TopicPageGeometry(anchor, 1080, false, mapOf(0 to 240), 900, mapOf(0 to -60))
        val preview = requireNotNull(resolveTopicPreview(loaded, resolveSwipeLanding(1, 2, anchor), geometry))
        assertEquals(geometry, preview.geometry)
        assertTrue(preview.fits(1080, false))
    }

    @Test
    fun `formatted inline media keep a static slot without exposing the source or description`() {
        val image = PostInline.InlineImage("https://example.invalid/photo", "sensitive")
        val paragraph = PostBlock.Paragraph(
            listOf(PostInline.Text("A"), PostInline.Strong(listOf(image)), PostInline.Text("B")),
        )
        val post = posts.first().copy(content = PostContent(listOf(paragraph)))
        val page = loaded.copy(topic = loaded.topic.copy(posts = listOf(post)))
        val preview = requireNotNull(resolveTopicPreview(page, resolveSwipeLanding(1, 2, null)))
        assertEquals("A▧B", preview.rows.single().excerpt)
    }

    @Test
    fun `search results provisional responses and wrong pages never become previews`() {
        val landing = resolveSwipeLanding(1, 2, null)
        assertNull(resolveTopicPreview(loaded.copy(fromSearch = true), landing))
        assertNull(resolveTopicPreview(loaded.copy(provisional = true), landing))
        assertNull(resolveTopicPreview(loaded, resolveSwipeLanding(2, 3, null)))
    }

    @Test
    fun `only the placed and acknowledged target or its placed error may uncover the reader`() {
        val state = TopicUiState(
            request = TopicRequest(1, 1, 2, null),
            mode = loaded,
            availablePages = (1..3).toList(),
            landing = TopicUiState.Landing.Applied(7, 2),
        )
        val placed = state.placement()
        assertTrue(canRevealTarget(state, placed))
        assertFalse(canRevealTarget(state, null))
        assertFalse(canRevealTarget(state, placed.copy(landingId = 6)))
        val appended = loaded.topic.copy(posts = posts + posts.first().copy(numreponse = 200))
        assertFalse(canRevealTarget(state.copy(mode = loaded.copy(topic = appended)), placed))
        assertFalse(canRevealTarget(state.copy(landing = TopicUiState.Landing.Pending(7, 2)), placed))
        val grace = state.copy(mode = loaded.copy(topic = fakeTopic(1, 3)), returnPage = 1)
        assertFalse(canRevealTarget(grace, grace.placement()))
        val loading = grace.copy(mode = TopicUiState.Mode.Loading)
        assertFalse(canRevealTarget(loading, loading.placement()))
        val error = loading.copy(
            mode = TopicUiState.Mode.Error("offline"),
            landing = TopicUiState.Landing.Pending(7, 2),
        )
        assertFalse(canRevealTarget(error, placed))
        assertTrue(canRevealTarget(error, error.placement()))
    }
}

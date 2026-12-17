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
        assertEquals(TopicScrollAnchor(1, 0), previous.position(1))
        assertNull(previous.position(0))
        assertEquals(poll.question, preview.loaded.topic.poll?.question)
    }

    @Test
    fun `new forward pages and non adjacent jumps start at the poll slot`() {
        val next = resolveSwipeLanding(1, 2, null)
        assertEquals(TopicScrollAnchor(0, 0), next.position(3))
        assertEquals(next, resolveSwipeLanding(4, 2, null))
        val candidate = requireNotNull(resolveTopicPreview(loaded, next))
        assertEquals(next.position(3), candidate.position)
        val empty = TopicUiState.Mode.Loaded(fakeTopic(2, 2))
        val preview = requireNotNull(resolveTopicPreview(empty, next))
        assertTrue(preview.loaded.topic.posts.isEmpty())
        assertNull(next.position(0))
    }

    @Test
    fun `either direction restores a deep offset without a viewport measurement`() {
        val anchor = TopicScrollAnchor(1, 1200)
        val landing = resolveSwipeLanding(3, 2, anchor)
        assertEquals(landing, resolveSwipeLanding(1, 2, anchor))
        assertEquals(anchor, landing.position(3))
        assertEquals(anchor, resolveTopicPreview(loaded, landing)?.position)
    }

    @Test
    fun `avatar history is bounded and the latest member page wins without mutating a frozen pane`() {
        val authors = List(200) { posts.first().copy(author = "Author $it", avatarUrl = "avatar-$it") }
        val previous = emptyMap<String, String>().withPageAvatars(authors)
        val current = previous.withPageAvatars(
            listOf(
                authors.first().copy(author = "AUTHOR 0", avatarUrl = "new"),
                authors.last().copy(author = "Another", avatarUrl = "another"),
            ),
        )
        assertEquals("avatar-0", previous["author 0"])
        assertEquals(200, current.size)
        assertEquals("new", current["author 0"])
        assertNull(current["author 1"])
        assertEquals("another", current["another"])
        assertNull(current.withPageAvatars(listOf(authors.first().copy(avatarUrl = null)))["author 0"])
    }

    @Test
    fun `formatted inline media reach the same renderer intact`() {
        val image = PostInline.InlineImage("https://example.invalid/photo", "sensitive")
        val paragraph = PostBlock.Paragraph(
            listOf(PostInline.Text("A"), PostInline.Strong(listOf(image)), PostInline.Text("B")),
        )
        val post = posts.first().copy(content = PostContent(listOf(paragraph)))
        val page = loaded.copy(topic = loaded.topic.copy(posts = listOf(post)))
        val preview = requireNotNull(resolveTopicPreview(page, resolveSwipeLanding(1, 2, null)))
        assertEquals(listOf(paragraph), preview.loaded.topic.posts.single().content.blocks)
    }

    @Test
    fun `search results and wrong pages are refused but cache content is usable`() {
        val landing = resolveSwipeLanding(1, 2, null)
        assertNull(resolveTopicPreview(loaded.copy(fromSearch = true), landing))
        assertTrue(requireNotNull(resolveTopicPreview(loaded.copy(provisional = true), landing)).loaded.provisional)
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

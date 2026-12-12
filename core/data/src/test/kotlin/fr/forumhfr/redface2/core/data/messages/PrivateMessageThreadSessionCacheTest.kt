package fr.forumhfr.redface2.core.data.messages

import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateMessageThreadSessionCacheTest {

    @Test
    fun `keys normalize the account and isolate thread and page`() {
        val cache = PrivateMessageThreadSessionCache()
        val alice = cache.capture("  Alice  ")
        val stored = thread(threadId = 42, page = 2)

        cache.write(alice, threadId = 42, page = 2, thread = stored)

        assertEquals(stored, cache.peek(cache.capture("alice"), threadId = 42, page = 2)?.thread)
        assertEquals(stored, cache.read(cache.capture("alice"), threadId = 42, page = 2))
        assertNull(cache.peek(cache.capture("bob"), threadId = 42, page = 2))
        assertNull(cache.read(cache.capture("alice"), threadId = 43, page = 2))
        assertNull(cache.read(cache.capture("alice"), threadId = 42, page = 1))
        assertNull(cache.read(cache.capture("bob"), threadId = 42, page = 2))
    }

    @Test
    fun `LRU is global and bounded to five pages`() {
        val cache = PrivateMessageThreadSessionCache()
        val stamp = cache.capture("alice")
        (1..5).forEach { page ->
            cache.write(stamp, threadId = 42, page = page, thread = thread(page = page))
        }
        // A read promotes page 1. The sixth global entry must evict page 2, not page 1.
        assertEquals(1, cache.read(stamp, threadId = 42, page = 1)?.page)
        val otherAccount = cache.capture("bob")

        cache.write(otherAccount, threadId = 99, page = 1, thread = thread(threadId = 99, page = 1))

        assertEquals(1, cache.read(stamp, threadId = 42, page = 1)?.page)
        assertNull(cache.read(stamp, threadId = 42, page = 2))
        assertEquals(1, cache.read(otherAccount, threadId = 99, page = 1)?.page)
    }

    @Test
    fun `peek never promotes and a frozen slot cannot survive eviction refill or a generation change`() {
        val cache = PrivateMessageThreadSessionCache()
        val alice = cache.capture("alice")
        (1..5).forEach { cache.write(alice, 42, it, thread(page = it)) }
        val first = requireNotNull(cache.peek(alice, 42, 1))
        cache.write(alice, 42, 6, thread(page = 6))
        assertNull(cache.peek(alice, 42, 1))
        cache.write(alice, 42, 1, first.thread)
        assertFalse(first.isCurrent.value)
        val second = requireNotNull(cache.peek(alice, 42, 1))
        cache.write(alice, 42, 1, thread(subject = "updated"))
        assertTrue(second.isCurrent.value)
        cache.clearAndAdvanceGeneration()
        cache.write(cache.capture("alice"), 42, 1, first.thread)
        assertFalse(second.isCurrent.value)
        assertNull(cache.peek(alice, 42, 1))
    }

    @Test
    fun `a removed message revokes only its frozen page even when another fills the gap`() {
        val cache = PrivateMessageThreadSessionCache()
        val stamp = cache.capture("alice")
        val body = PostContent(listOf(PostBlock.Fixed("Private")))
        val post = Post(1, "Alice", Instant.EPOCH, body, null, false, false, emptyList(), null)
        cache.write(stamp, 42, 1, thread().copy(messages = listOf(post)))
        cache.write(stamp, 42, 2, thread(page = 2))
        val frozen = requireNotNull(cache.peek(stamp, 42, 1))
        val neighbour = requireNotNull(cache.peek(stamp, 42, 2))
        val updated = thread().copy(messages = listOf(post.copy(numreponse = 2)))

        cache.write(stamp, 42, 1, updated)

        assertFalse(frozen.isCurrent.value)
        assertTrue(neighbour.isCurrent.value)
        val fresh = requireNotNull(cache.peek(stamp, 42, 1))
        assertEquals(updated, fresh.thread)
        assertEquals(updated, cache.read(stamp, 42, 1))

        // A missing body can also leave the same numreponse with the parser's deleted placeholder
        // (PostContentParser's fallback AST; core:data tests do not see jsoup, so it is built here).
        val placeholder = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text("[Message supprimé]")))))
        val deleted = updated.messages.single().copy(content = placeholder)
        cache.write(stamp, 42, 1, updated.copy(messages = listOf(deleted)))
        assertFalse(fresh.isCurrent.value)
    }

    @Test
    fun `retiring a preview cannot invalidate a selection or the next session`() {
        val cache = PrivateMessageThreadSessionCache()
        val alice = cache.capture("alice")
        val bob = cache.capture("bob")
        cache.write(alice, 42, 1, thread())
        cache.write(bob, 42, 1, thread())
        val old = requireNotNull(cache.peek(alice, 42, 1))

        cache.revokePreviews(alice)

        assertFalse(old.isCurrent.value)
        assertNull(cache.peek(alice, 42, 1))
        assertEquals(thread(), cache.read(alice, 42, 1))
        assertEquals(thread(), cache.peek(bob, 42, 1)?.thread)
        cache.clearAndAdvanceGeneration()
        val next = cache.capture("alice")
        cache.write(next, 42, 1, thread())
        cache.revokePreviews(alice)
        assertEquals(thread(), cache.peek(next, 42, 1)?.thread)
    }

    @Test
    fun `clear advances the generation and rejects every stale stamp`() {
        val cache = PrivateMessageThreadSessionCache()
        val stale = cache.capture("alice")
        cache.write(stale, threadId = 42, page = 1, thread = thread())

        cache.clearAndAdvanceGeneration()

        assertFalse(cache.isCurrent(stale))
        assertNull(cache.peek(stale, threadId = 42, page = 1))
        assertNull(cache.read(stale, threadId = 42, page = 1))
        cache.write(stale, threadId = 42, page = 1, thread = thread(subject = "late"))
        val current = cache.capture("alice")
        assertTrue(cache.isCurrent(current))
        assertNull(cache.read(current, threadId = 42, page = 1))
    }

    private fun thread(
        threadId: Int = 42,
        subject: String = "Sujet",
        page: Int = 1,
    ) = PrivateMessageThread(
        threadId = threadId,
        subject = subject,
        correspondent = "Correspondant",
        messages = emptyList(),
        page = page,
        totalPages = page,
    )
}

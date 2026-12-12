package fr.forumhfr.redface2.core.data.messages

import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-memory-only LRU for private conversation pages.
 *
 * The request stamp closes the logout/account-switch race: every access must still belong to the
 * generation captured before the network request. [clearAndAdvanceGeneration] is synchronous so
 * [fr.forumhfr.redface2.core.data.cache.CacheInvalidator] can invalidate in-flight work before its
 * first suspending persistence purge.
 */
@Singleton
internal class PrivateMessageThreadSessionCache @Inject constructor() {
    private class Slot(thread: PrivateMessageThread) {
        val valid = MutableStateFlow(true)
        var preview = PrivateMessageThreadPreview(thread, valid.asStateFlow())
    }

    private val pages = LinkedHashMap<Key, Slot>(MAX_PAGES + 1, LOAD_FACTOR, true)
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    private var generation: Long = 0

    @Synchronized
    fun capture(account: String): Stamp = Stamp(
        account = canonicalizePseudo(account),
        generation = generation,
    )

    @Synchronized
    fun read(stamp: Stamp, threadId: Int, page: Int): PrivateMessageThread? =
        if (isStampCurrent(stamp)) pages[Key(stamp.account, threadId, page)]?.preview?.thread else null

    /** Iterating at most five entries avoids the access-order mutation of LinkedHashMap.get. */
    @Synchronized
    fun peek(stamp: Stamp, threadId: Int, page: Int): PrivateMessageThreadPreview? {
        if (!isStampCurrent(stamp)) return null
        val key = Key(stamp.account, threadId, page)
        return pages.entries.firstOrNull { it.key == key }?.value?.preview?.takeIf { it.isCurrent.value }
    }

    @Synchronized
    fun write(stamp: Stamp, threadId: Int, page: Int, thread: PrivateMessageThread) {
        if (!isStampCurrent(stamp)) return
        val key = Key(stamp.account, threadId, page)
        val slot = pages[key]
        if (slot != null && slot.valid.value) {
            // A deletion can remove the row or replace its body under the same numreponse.
            val updated = thread.messages.associateBy { it.numreponse }
            if (slot.preview.thread.messages.any { updated[it.numreponse]?.content != it.content }) {
                slot.valid.value = false
            }
        }
        if (slot == null || !slot.valid.value) {
            pages[key] = Slot(thread)
            if (pages.size > MAX_PAGES) pages.remove(pages.keys.first())?.valid?.value = false
        } else {
            // Revalidation may replace the page while an older frame is still crossing the screen.
            slot.preview = PrivateMessageThreadPreview(thread, slot.preview.isCurrent)
        }
        revision.value++
    }

    /**
     * Auth can reach a preview observer before CacheInvalidator. Retire only the old frames,
     * without advancing the generation of an unrelated in-flight selection or promoting a key.
     */
    @Synchronized
    fun revokePreviews(stamp: Stamp) {
        if (!isStampCurrent(stamp)) return
        val live = pages.filter { (key, slot) -> key.account == stamp.account && slot.valid.value }
        if (live.isEmpty()) return
        live.values.forEach { it.valid.value = false }
        revision.value++
    }

    @Synchronized
    fun isCurrent(stamp: Stamp): Boolean = isStampCurrent(stamp)

    @Synchronized
    fun clearAndAdvanceGeneration() {
        val revoked = pages.values.toList()
        pages.clear()
        generation += 1
        revoked.forEach { it.valid.value = false }
        revision.value++
    }

    private fun isStampCurrent(stamp: Stamp): Boolean =
        stamp.generation == generation

    data class Stamp internal constructor(
        val account: String,
        val generation: Long,
    )

    private data class Key(
        val account: String,
        val threadId: Int,
        val page: Int,
    )

    private companion object {
        const val MAX_PAGES = 5
        const val LOAD_FACTOR = 0.75f
    }
}

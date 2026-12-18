package fr.forumhfr.redface2.feature.topic

import fr.forumhfr.redface2.core.model.Post

/**
 * #307 — position within a topic page. Post rows keep their id and an offset from the post's
 * own top edge. The poll and footer use coordinates, as do saves from before ids were stored.
 *
 * @property index logical list index (0 = poll slot), used when the post id is unavailable.
 * @property offset scroll offset in pixels.
 * @property postId HFR post id, scoped to this topic page.
 */
data class TopicScrollAnchor(val index: Int, val offset: Int, val postId: Int? = null)

internal fun List<Post>.itemIndex(postId: Int): Int? =
    (indexOfFirst { it.numreponse == postId } + 1).takeIf { it > 0 }

internal fun TopicScrollAnchor.resolve(posts: List<Post>): TopicScrollAnchor =
    postId?.let(posts::itemIndex)?.let { copy(index = it) } ?: this

internal fun TopicScrollAnchor.canRestoreOn(posts: List<Post>, terminal: Boolean): Boolean =
    terminal || postId == null || posts.itemIndex(postId) != null

/** #412 applies to a single backwards step by any manual control, including swipe. */
internal fun resolveSwipeLanding(source: Int, target: Int, anchor: TopicScrollAnchor?): TopicEffect.PagePosition =
    when {
        anchor != null -> TopicEffect.ScrollToAnchor(anchor, target)
        target == source - 1 -> TopicEffect.ScrollToEndOfPage(target)
        else -> TopicEffect.ScrollToTop(target)
    }

/**
 * Item zero is always the poll slot. Count the HFR recap like any other post. The last post,
 * not the closing card, is the bottom target. LazyColumn handles short-page clamping.
 */
internal fun TopicEffect.PagePosition.position(postCount: Int): TopicScrollAnchor? = when {
    postCount == 0 -> null
    this is TopicEffect.ScrollToAnchor -> anchor
    this is TopicEffect.ScrollToEndOfPage -> TopicScrollAnchor(postCount, 0)
    else -> TopicScrollAnchor(0, 0)
}

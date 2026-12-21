package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.write.PollVoteForm
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors

/**
 * Session-local presentation of a topic, shared across its pages. No POST fields, selection,
 * ownership bits or page coordinates are transferred to a guest neighbour. Unknown authors
 * retain the same fixed-size placeholder.
 */
data class TopicPageLayout(
    val canReply: Boolean,
    val poll: Poll?,
    val vote: PollVoteForm?,
    val avatars: Map<String, String>,
)

private const val MAX_SESSION_AVATARS = 200

/** Keep the most recently seen authors without mutating a layout already frozen for a swipe. */
internal fun Map<String, String>.withPageAvatars(posts: List<Post>): Map<String, String> {
    val avatars = LinkedHashMap(this)
    for (post in posts) {
        val author = canonicalizePseudo(post.author)
        if (author.isEmpty()) continue
        avatars.remove(author)
        post.avatarUrl?.takeIf { it.isNotBlank() }?.let { avatars[author] = it }
        if (avatars.size > MAX_SESSION_AVATARS) avatars.remove(avatars.keys.first())
    }
    return avatars
}

internal val TopicUiState.Mode.Loaded.displayTopic: Topic
    get() {
        val layout = cachedLayout ?: return topic
        return topic.copy(
            canReply = layout.canReply,
            poll = layout.poll ?: topic.poll?.copy(canClose = false),
            pollVoteForm = null,
            posts = topic.posts.map { post ->
                val avatar = post.avatarUrl ?: layout.avatars[canonicalizePseudo(post.author)]
                if (post.isEditable || post.isOwnPost || post.avatarUrl != avatar) {
                    post.copy(avatarUrl = avatar, isEditable = false, isOwnPost = false)
                } else {
                    post
                }
            },
        )
    }

internal data class TopicPagePreview(
    val loaded: TopicUiState.Mode.Loaded,
    val position: TopicScrollAnchor,
) {
    val page: Int get() = loaded.topic.page
}

/** Use the exact same poll-aware, recap-aware item index as the foreground landing. */
internal fun resolveTopicPreview(
    loaded: TopicUiState.Mode.Loaded,
    landing: TopicEffect.PagePosition,
): TopicPagePreview? {
    val topic = loaded.topic
    if (loaded.fromSearch || topic.page != landing.page) return null
    val position = landing.position(topic.posts.size)?.resolve(topic.posts) ?: TopicScrollAnchor(0, 0)
    return TopicPagePreview(loaded, position)
}

@Composable
internal fun TopicPreviewPane(
    preview: TopicPagePreview,
    source: TopicUiState,
    pollManualExpanded: Boolean? = null,
    multiQuoteSelection: List<Int> = emptyList(),
) {
    val list = remember(preview.page, preview.position) {
        LazyListState(preview.position.index, preview.position.offset)
    }
    CompositionLocalProvider(LocalBlockedQuoteAuthors provides preview.loaded.blockedQuoteAuthors) {
        TopicPostList(
            state = source.copy(
                request = source.request.copy(page = preview.page),
                mode = preview.loaded,
                entryReadMarker = null,
            ),
            listState = list,
            pollManualExpanded = pollManualExpanded,
            multiQuoteSelection = multiQuoteSelection,
            postActionsInteractive = false,
        )
    }
}

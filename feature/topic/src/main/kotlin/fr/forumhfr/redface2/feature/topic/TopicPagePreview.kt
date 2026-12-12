package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors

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
    return TopicPagePreview(loaded, landing.position(topic.posts.size) ?: TopicScrollAnchor(0, 0))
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
            state = source.copy(request = source.request.copy(page = preview.page), mode = preview.loaded),
            listState = list,
            pollManualExpanded = pollManualExpanded,
            multiQuoteSelection = multiQuoteSelection,
        )
    }
}

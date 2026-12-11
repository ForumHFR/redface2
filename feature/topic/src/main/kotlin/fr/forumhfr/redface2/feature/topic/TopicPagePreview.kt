package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.postContentExcerpt
import fr.forumhfr.redface2.core.ui.post.ReadingPostPreview
import fr.forumhfr.redface2.core.ui.post.ReadingPreviewRow

/** Only visible heights, captured at departure. A long post can dwarf its static excerpt. */
internal data class TopicPageGeometry(
    val anchor: TopicScrollAnchor,
    val width: Int,
    val fullWidth: Boolean,
    val heights: Map<Int, Int>,
)

internal data class TopicPagePreview(
    val page: Int,
    val lastPage: Boolean,
    val question: String?,
    val rows: List<ReadingPreviewRow>,
    val position: TopicScrollAnchor,
    val geometry: TopicPageGeometry?,
)

/** Drop all capabilities, URLs, nested quotes and spoilers before anything reaches the pane. */
internal fun resolveTopicPreview(
    loaded: TopicUiState.Mode.Loaded,
    landing: TopicEffect.PagePosition,
    geometry: TopicPageGeometry? = null,
): TopicPagePreview? {
    val topic = loaded.topic
    if (loaded.fromSearch || loaded.provisional || topic.page != landing.page) return null
    val position = landing.position(topic.posts.size) ?: TopicScrollAnchor(0, 0)
    val matching = geometry?.takeIf { it.anchor == position && position.index in it.heights }
    return TopicPagePreview(
        page = topic.page,
        lastPage = topic.page == topic.totalPages,
        question = topic.poll?.question,
        rows = topic.posts.map { post ->
            if (post.numreponse in loaded.hiddenNumreponses) {
                ReadingPreviewRow(post.author, null)
            } else {
                ReadingPreviewRow(
                    author = post.author,
                    excerpt = postContentExcerpt(post.content.withInlineSlots(), maxChars = 4096),
                    imageCount = post.content.blocks.count { it is PostBlock.Image },
                )
            }
        },
        position = position,
        geometry = matching,
    )
}

// Keep a text-sized placeholder in reading order, including linked images. Never descend
// into quote or spoiler blocks. The normal excerpt strips formatting, destinations and media.
private fun PostContent.withInlineSlots(): PostContent = PostContent(
    blocks.map { block ->
        if (block is PostBlock.Paragraph) {
            PostBlock.Paragraph(buildList { appendPreviewInlines(block.inlines) })
        } else {
            block
        }
    },
)

private fun MutableList<PostInline>.appendPreviewInlines(inlines: List<PostInline>) {
    for (inline in inlines) {
        when (inline) {
            is PostInline.InlineImage -> add(PostInline.Text("▧"))
            is PostInline.Link -> appendPreviewInlines(inline.children)
            is PostInline.Strong -> appendPreviewInlines(inline.children)
            is PostInline.Underline -> appendPreviewInlines(inline.children)
            is PostInline.Emphasis -> appendPreviewInlines(inline.children)
            is PostInline.Color -> appendPreviewInlines(inline.children)
            is PostInline.Strike -> appendPreviewInlines(inline.children)
            else -> add(inline)
        }
    }
}

internal fun TopicPagePreview.fits(width: Int, fullWidth: Boolean): Boolean {
    val measured = geometry ?: return position.offset == 0
    return measured.width == width && measured.fullWidth == fullWidth
}

/** No rememberSaveable, scrollbar, gestures or active cards. The leading slot is always present. */
@Composable
internal fun TopicPreviewPane(preview: TopicPagePreview, fullWidth: Boolean) {
    val list = remember(preview) { LazyListState(preview.position.index, preview.position.offset) }
    val density = LocalDensity.current
    fun row(index: Int): Modifier = preview.geometry?.heights?.get(index)?.let { px ->
        Modifier.height(with(density) { px.toDp() }).clipToBounds()
    } ?: Modifier
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = list,
        userScrollEnabled = false,
        contentPadding = topicListContentPadding(fullWidth),
        verticalArrangement = topicListArrangement(fullWidth),
    ) {
        item {
            preview.question?.let { question ->
                OutlinedCard(row(0).islandPadding(fullWidth).fillMaxWidth()) {
                    Text(question, Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        items(preview.rows.size) { index ->
            val post = preview.rows[index]
            val modifier = row(index + 1)
            val inset = if (post.excerpt == null) modifier.islandPadding(fullWidth) else modifier
            ReadingPostPreview(post, fullWidth, inset)
        }
        item {
            val modifier = row(preview.rows.size + 1).islandPadding(fullWidth)
            if (preview.lastPage) EndOfTopicCard(modifier) else PageBoundaryCard(preview.page, null, modifier)
        }
    }
}

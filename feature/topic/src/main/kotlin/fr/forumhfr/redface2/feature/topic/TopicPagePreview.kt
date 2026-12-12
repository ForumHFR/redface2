package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.postContentExcerpt
import fr.forumhfr.redface2.core.ui.post.ReadingPostPreview
import fr.forumhfr.redface2.core.ui.post.ReadingPreviewRow

/** Capture the actual viewport at departure, including any clamp at the end of the list. */
internal data class TopicPageGeometry(
    val anchor: TopicScrollAnchor,
    val width: Int,
    val fullWidth: Boolean,
    val heights: Map<Int, Int>,
    val viewportHeight: Int,
    val offsets: Map<Int, Int>,
)

internal fun LazyListState.pageGeometry(fullWidth: Boolean): TopicPageGeometry {
    val layout = layoutInfo
    return TopicPageGeometry(
        anchor = TopicScrollAnchor(firstVisibleItemIndex, firstVisibleItemScrollOffset),
        width = layout.viewportSize.width,
        fullWidth = fullWidth,
        heights = layout.visibleItemsInfo.associate { it.index to it.size },
        viewportHeight = layout.viewportSize.height,
        offsets = layout.visibleItemsInfo.associate { it.index to it.offset },
    )
}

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
    if (loaded.fromSearch || loaded.awaitingConfirmation || topic.page != landing.page) return null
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
    val measured = geometry ?: return false
    // A question alone cannot reproduce an expanded poll. Its expansion is owned by the reader.
    val visiblePoll = question != null && 0 in measured.heights
    return !visiblePoll && measured.width == width && measured.fullWidth == fullWidth
}

/** No rememberSaveable, scrollbar, gestures or active cards. The leading slot is always present. */
@Composable
internal fun TopicPreviewPane(
    preview: TopicPagePreview,
    fullWidth: Boolean,
    onMeasured: (Boolean) -> Unit = {},
) {
    val list = remember(preview) { LazyListState(preview.position.index, preview.position.offset) }
    var matches by remember(preview, fullWidth) { mutableStateOf<Boolean?>(null) }
    // Never draw an unverified list, even when the gesture beats the first measurement.
    if (matches != false) {
        val measure = Modifier
            .graphicsLayer { alpha = if (matches == true) 1f else 0f }
            .onGloballyPositioned {
                val measured = list.pageGeometry(fullWidth)
                val compatible = preview.fits(measured.width, fullWidth) && preview.geometry == measured
                matches = compatible
                onMeasured(compatible)
            }
        PreviewList(preview, fullWidth, list, measure)
    }
    if (matches != true) TopicLoadingSkeleton(page = preview.page)
}

@Composable
private fun PreviewList(preview: TopicPagePreview, fullWidth: Boolean, list: LazyListState, modifier: Modifier) {
    val density = LocalDensity.current
    fun row(index: Int): Modifier = preview.geometry?.heights?.get(index)?.let { px ->
        // Cap tall excerpts, but never stretch a short one to manufacture a matching height.
        Modifier.heightIn(max = with(density) { px.toDp() }).clipToBounds()
    } ?: Modifier
    LazyColumn(
        modifier = modifier.fillMaxSize(),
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

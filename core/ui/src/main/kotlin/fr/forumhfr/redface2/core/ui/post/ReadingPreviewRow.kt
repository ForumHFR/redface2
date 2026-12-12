package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.postContentExcerpt
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.loading.SkeletonBox

/** Plain, already filtered content only. No URLs, selection, links, actions or media loaders. */
data class ReadingPreviewRow(
    val author: String,
    val excerpt: String?,
    val imageCount: Int = 0,
)

/** Project only inert text and image slots. Never inspect a hidden body. */
fun readingPreviewRow(post: Post, hidden: Boolean): ReadingPreviewRow =
    if (hidden) {
        ReadingPreviewRow(post.author, null)
    } else {
        ReadingPreviewRow(
            author = post.author,
            excerpt = postContentExcerpt(post.content.withInlineSlots(), maxChars = 4096),
            imageCount = post.content.blocks.count { it is PostBlock.Image },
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

/** Static stand-in for a measured reading item. Null text denotes a masked author. */
@Composable
fun ReadingPostPreview(row: ReadingPreviewRow, fullWidth: Boolean, modifier: Modifier = Modifier) {
    val shape = if (fullWidth) Modifier else Modifier.clip(MaterialTheme.shapes.large)
    Column(
        modifier.fillMaxWidth().clipToBounds().then(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (row.excerpt == null) {
            Text(
                stringResource(R.string.post_hidden_by_author, row.author),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(Modifier.size(32.dp).clip(CircleShape), animated = false)
                Text(row.author, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            if (row.excerpt.isNotEmpty()) {
                Text(row.excerpt, style = MaterialTheme.typography.bodyLarge, overflow = TextOverflow.Ellipsis)
            }
            repeat(row.imageCount) {
                SkeletonBox(Modifier.fillMaxWidth().height(160.dp), animated = false)
            }
        }
    }
}

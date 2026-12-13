package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.unit.Density
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.isCcImageUrl

// Up to two large decodes per side. One image at a time per side leaves a worker for icons.
internal const val MAX_IMAGES_PER_PAGE = 2

internal data class NeighbourImage(val url: String, val inline: Boolean, val quoteDepth: Int)

/** Start with the landing item, then read forward. At the end of a page the previous rows fill the viewport. */
internal fun NeighbourMediaPage.arrivalOrder(): List<Post> {
    if (posts.isEmpty()) return emptyList()
    val start = firstPostIndex.coerceIn(posts.indices)
    return (posts.drop(start) + posts.take(start).asReversed()).filterNot { it.numreponse in hiddenNumreponses }
}

internal fun neighbourImages(
    posts: List<Post>,
    showSignatures: Boolean,
    blockedQuoteAuthors: Set<String>,
    foldLongQuotes: Boolean,
): List<NeighbourImage> {
    val images = ImageCollector(blockedQuoteAuthors, foldLongQuotes)
    for (post in posts) {
        images.visit(post.content, 0)
        if (showSignatures) post.signature?.let { images.visit(it, 0) }
        if (images.full) break
    }
    return images.entries.values.toList()
}

private class ImageCollector(private val blockedQuoteAuthors: Set<String>, private val foldLongQuotes: Boolean) {
    val entries = linkedMapOf<String, NeighbourImage>()
    val full get() = entries.size >= MAX_IMAGES_PER_PAGE

    fun visit(content: PostContent, depth: Int) {
        for (block in content.blocks) {
            if (full) break
            when (block) {
                is PostBlock.Image -> add(block.url, false, depth)
                is PostBlock.Paragraph -> paragraph(block, depth)
                is PostBlock.Quote -> if (visible(block, depth)) visit(block.content, depth + 1)
                // Never contact a hidden image host on the user's behalf.
                is PostBlock.Spoiler, is PostBlock.CodeBlock, is PostBlock.Fixed -> Unit
            }
        }
    }

    private fun visible(block: PostBlock.Quote, depth: Int): Boolean =
        !isBlockedQuoteAuthor(block.author, blockedQuoteAuthors) && !isCollapsedQuoteDepth(depth) &&
            !(foldLongQuotes && isLongQuote(block, depth))

    private fun paragraph(block: PostBlock.Paragraph, depth: Int) {
        for (segment in partitionParagraph(block.inlines)) {
            if (full) break
            when (segment) {
                is ParagraphSegment.MediaRun -> segment.images.forEach { add(it.image.url, false, depth) }
                is ParagraphSegment.InlineSegment ->
                    collectMeasurableImageUrls(segment.inlines).forEach { add(it, true, depth) }
            }
        }
    }

    private fun add(url: String, inline: Boolean, depth: Int) {
        if (!full && isEligiblePostImageUrl(url) && !isCcImageUrl(url)) {
            entries.putIfAbsent(url, NeighbourImage(url, inline, depth))
        }
    }
}

/** Reconstruct the same physical column as ReadingPostCard and each nested QuoteFrame. */
internal data class NeighbourImageLayout(
    val bodyWidthPx: Int,
    val density: Density,
    val imageWidth: PostImageMaxWidth,
    val blockCapDp: Float,
    val animationsEnabled: Boolean,
    val foldLongQuotes: Boolean,
) {
    fun constraints(image: NeighbourImage): ContentMediaConstraints = with(density) {
        val quotePadding = QUOTE_START_PADDING.roundToPx() + QUOTE_END_PADDING.roundToPx()
        val widthPx = (bodyWidthPx - image.quoteDepth * quotePadding).coerceAtLeast(1).toDp().toPx()
        if (image.inline) {
            inlineMediaConstraints(widthPx, imageWidth)
        } else {
            blockMediaConstraints(widthPx, imageWidth, blockCapDp)
        }
    }
}

package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.unit.Density
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.isCcImageUrl

// Up to two large decodes per side. One image at a time per side leaves a worker for icons.
internal const val MAX_IMAGES_PER_PAGE = 2

internal data class NeighbourImage(
    val url: String,
    val inline: Boolean,
    val quoteDepth: Int,
    val inBulletList: Boolean = false,
)

/** Start with the landing item, then read forward. At the end of a page the previous rows fill the viewport. */
internal fun NeighbourMediaPage.arrivalOrder(): List<Post> {
    if (posts.isEmpty()) return emptyList()
    val start = firstPostIndex.coerceIn(posts.indices)
    return (posts.drop(start) + posts.take(start).asReversed()).filterNot { it.numreponse in hiddenNumreponses }
}

/** Walk only as far as the shared budget needs. Cache hits and cross-page duplicates cost no slot. */
internal fun neighbourImages(
    posts: List<Post>,
    showSignatures: Boolean,
    blockedQuoteAuthors: Set<String>,
    foldLongQuotes: Boolean,
): Sequence<NeighbourImage> = sequence<NeighbourImage> {
    suspend fun SequenceScope<NeighbourImage>.visit(content: PostContent, depth: Int) {
        for (block in content.blocks) {
            when (block) {
                is PostBlock.Image -> yield(NeighbourImage(block.url, false, depth))
                is PostBlock.Paragraph -> paragraphImages(block, depth)
                is PostBlock.Quote -> if (block.isVisibleForPreload(depth, blockedQuoteAuthors, foldLongQuotes)) {
                    visit(block.content, depth + 1)
                }
                // Never contact a hidden image host on the user's behalf.
                is PostBlock.Spoiler, is PostBlock.CodeBlock, is PostBlock.Fixed -> Unit
            }
        }
    }

    for (post in posts) {
        visit(post.content, 0)
        if (showSignatures) post.signature?.let { visit(it, 0) }
    }
}.filter { isEligiblePostImageUrl(it.url) && !isCcImageUrl(it.url) }.distinctBy { it.url }

internal fun PostBlock.Quote.isVisibleForPreload(
    depth: Int,
    blockedQuoteAuthors: Set<String>,
    foldLongQuotes: Boolean,
): Boolean = !isBlockedQuoteAuthor(author, blockedQuoteAuthors) && !isCollapsedQuoteDepth(depth) &&
    !(foldLongQuotes && isLongQuote(this, depth))

private suspend fun SequenceScope<NeighbourImage>.paragraphImages(block: PostBlock.Paragraph, depth: Int) {
    for (segment in partitionParagraph(block.inlines)) {
        when (segment) {
            is ParagraphSegment.MediaRun -> segment.images.forEach { yield(NeighbourImage(it.image.url, false, depth)) }
            is ParagraphSegment.InlineSegment -> collectMeasurableImageUrls(segment.inlines).forEach {
                yield(NeighbourImage(it, true, depth, inBulletList = block.isBulletList))
            }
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
    val bulletInsetPx: Int = 0,
) {
    fun constraints(image: NeighbourImage): ContentMediaConstraints = with(density) {
        val quotePadding = QUOTE_START_PADDING.roundToPx() + QUOTE_END_PADDING.roundToPx()
        val inset = if (image.inBulletList) bulletInsetPx else 0
        val widthPx = (bodyWidthPx - image.quoteDepth * quotePadding - inset).coerceAtLeast(1).toDp().toPx()
        if (image.inline) {
            inlineMediaConstraints(widthPx, imageWidth)
        } else {
            blockMediaConstraints(widthPx, imageWidth, blockCapDp)
        }
    }
}

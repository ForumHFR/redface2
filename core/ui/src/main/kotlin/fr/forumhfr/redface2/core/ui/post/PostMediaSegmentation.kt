package fr.forumhfr.redface2.core.ui.post

import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.isCcImageUrl

/**
 * #876/#956 (Lot 1A) — pure paragraph partition into [ParagraphSegment.InlineSegment] (prose)
 * and [ParagraphSegment.MediaRun] (block gallery), per the frozen images contract v1.4 §2 :
 * the inline/block decision is taken on the AST STRUCTURE alone — measured dimensions never
 * participate (they only size, §3, later lots).
 * v1.5 — #1279: a linked inline image opens the viewer when its target is image-like. Only the
 * tap action is aligned with block images; these §2 inline/block partition rules stay unchanged.
 *
 * Wired into `ParagraphBlock` since #957 (Lot 1B) : the renderer maps [InlineSegment] to the
 * historical prose path and [MediaRun] to spaced `BlockImage` columns (§4). Types are DERIVED,
 * UI-side data — the persisted [fr.forumhfr.redface2.core.model.PostContent] model (pinned for
 * Room) is untouched.
 *
 * Contract rules implemented (v1.4 §2.1/§2.2) :
 * - A MediaRun is a MAXIMAL sequence of : content images (cc-image marker excluded, #256) ;
 *   [PostInline.LineBreak] ; blank [PostInline.Text] ; style wrappers (Strong/Emphasis/
 *   Underline/Strike/Color) recursively containing only such members ; links whose useful
 *   descendants are EXCLUSIVELY images (the `href` stays attached to each image).
 * - Run boundaries : non-blank text, smileys (#175), cc-images, textual or MIXED text+image
 *   links (G3 : the whole link stays inline prose), any other inline, paragraph frontiers.
 *   A link carrying NO image is never a run member nor silently dropped — it stays prose.
 * - Decision : a run with ≥ 2 images renders BLOCK, always. A single-image run renders BLOCK
 *   only when ISOLATED (G1) : on the ORIGINAL sequence — before any separator consumption —
 *   the image's nearest non-blank neighbour on EACH side is a paragraph frontier or a
 *   [PostInline.LineBreak] (cadrage Sol #956 : `text+BR+image+BR+text` → block ;
 *   `image+text` → inline ; `frontier+BR` counts as isolating).
 * - Separator consumption : LineBreaks/blanks absorbed by (or immediately bordering) a BLOCK
 *   run are consumed — replaced by the single §4 spacing at render time, multi-br included.
 *   Around an image that stays inline they are preserved verbatim inside the prose.
 * - Quotes/spoilers partition their own paragraphs : recursion is the CALLER's duty (Lot 1B),
 *   this function only ever sees one paragraph's inline list.
 */
internal sealed interface ParagraphSegment {
    /** Prose slice with its original inline index and the length trimmed from its leading edge. */
    data class InlineSegment(
        val inlines: List<PostInline>,
        val sourceStart: Int,
        val trimmedPrefixLength: Int,
    ) : ParagraphSegment

    /** Block gallery : each image gets its own centred line, §4 spacing between them. */
    data class MediaRun(val images: List<RunImage>) : ParagraphSegment
}

/** One block-rendered image ; [linkUrl] is the enclosing image-only link's href, if any. */
internal data class RunImage(
    val image: PostInline.InlineImage,
    val linkUrl: String?,
)

@Suppress("CyclomaticComplexMethod") // One-pass §2 topology; the E7 edge trimming pushed it past the threshold.
internal fun partitionParagraph(inlines: List<PostInline>): List<ParagraphSegment> {
    if (inlines.isEmpty()) return emptyList()

    val segments = mutableListOf<ParagraphSegment>()
    val prose = mutableListOf<PostInline>()
    var index = 0

    fun flushProse(beforeBlock: Boolean = false) {
        var emitted = prose.toList()
        var trimmedPrefixLength = 0
        if (segments.lastOrNull() is ParagraphSegment.MediaRun) {
            emitted = trimBlockEdgeSeparators(emitted, leading = true) { trimmedPrefixLength += it }
        }
        if (beforeBlock) {
            emitted = trimBlockEdgeSeparators(emitted, leading = false)
        }
        if (emitted.isNotEmpty()) {
            segments += ParagraphSegment.InlineSegment(emitted, index - prose.size, trimmedPrefixLength)
        }
        prose.clear()
    }

    while (index < inlines.size) {
        val inline = inlines[index]
        if (!isRunMember(inline)) {
            prose += inline
            index++
            continue
        }
        // Maximal member run starting here.
        var end = index
        while (end < inlines.size && isRunMember(inlines[end])) end++
        val members = inlines.subList(index, end)
        val images = members.flatMap(::collectRunImages)

        when {
            // A breaks/blanks-only stretch is NOT a run (§2.2) : plain prose separators.
            images.isEmpty() -> prose += members

            // Run of ≥ 2 images → BLOCK, always (I2.1). Absorbed separators are consumed.
            images.size >= 2 -> {
                flushProse(beforeBlock = true)
                segments += ParagraphSegment.MediaRun(images)
            }

            // Singleton : BLOCK only when isolated (G1) on the ORIGINAL sequence — the image's
            // nearest non-blank neighbour on each side is a paragraph frontier or a LineBreak.
            isSingletonIsolated(inlines, images.single().image) -> {
                flushProse(beforeBlock = true)
                segments += ParagraphSegment.MediaRun(images)
            }

            // Non-isolated singleton : the image stays INLINE — every member (breaks and blanks
            // included) is re-emitted verbatim into the surrounding prose (§2.2, preservation).
            else -> prose += members
        }
        index = end
    }
    flushProse()
    return segments
}

/**
 * Consumes blank text and line breaks at one prose edge adjacent to a block run. Transparent
 * wrappers remain in place when they still contain significant prose; only their separator-only
 * edge is removed recursively, preserving style parameters and link targets.
 */
@Suppress("ReturnCount") // Edge loop with three verdicts: removed, unchanged, replaced.
private fun trimBlockEdgeSeparators(
    nodes: List<PostInline>,
    leading: Boolean,
    onTrim: (Int) -> Unit = {},
): List<PostInline> {
    val remaining = nodes.toMutableList()
    while (remaining.isNotEmpty()) {
        val index = if (leading) 0 else remaining.lastIndex
        val original = remaining[index]
        val trimmed = trimBlockEdgeSeparators(original, leading, onTrim)
        when {
            trimmed == null -> remaining.removeAt(index)
            trimmed == original -> return remaining
            else -> {
                remaining[index] = trimmed
                return remaining
            }
        }
    }
    return emptyList()
}

private fun trimBlockEdgeSeparators(node: PostInline, leading: Boolean, onTrim: (Int) -> Unit): PostInline? {
    fun trimmed(children: List<PostInline>): List<PostInline> =
        trimBlockEdgeSeparators(children, leading, onTrim)

    fun keep(children: List<PostInline>, copy: (List<PostInline>) -> PostInline): PostInline? =
        children.takeIf { it.isNotEmpty() }?.let(copy)

    return when (node) {
        is PostInline.LineBreak -> {
            onTrim(1)
            null
        }
        is PostInline.Text -> if (node.value.isBlank()) {
            onTrim(node.value.length)
            null
        } else {
            node
        }
        is PostInline.Strong -> keep(trimmed(node.children)) { node.copy(children = it) }
        is PostInline.Emphasis -> keep(trimmed(node.children)) { node.copy(children = it) }
        is PostInline.Underline -> keep(trimmed(node.children)) { node.copy(children = it) }
        is PostInline.Strike -> keep(trimmed(node.children)) { node.copy(children = it) }
        is PostInline.Color -> keep(trimmed(node.children)) { node.copy(children = it) }
        is PostInline.Link -> keep(trimmed(node.children)) { node.copy(children = it) }
        else -> node
    }
}

/**
 * G1 isolation, evaluated on the ORIGINAL paragraph sequence before any consumption, FROM THE
 * IMAGE ITSELF : the paragraph is flattened through the transparent containers (style wrappers
 * and links — gate #956 r1 : `text + Strong(BR + image + BR) + text` must see the BRs as the
 * image's structural neighbours), then we walk outwards from the image skipping ONLY blank
 * text ; both sides must reach a [PostInline.LineBreak] or the paragraph frontier.
 */
private fun isSingletonIsolated(inlines: List<PostInline>, image: PostInline.InlineImage): Boolean {
    val flat = flattenTransparent(inlines)
    val imageIndex = flat.indexOfFirst { it === image }

    fun qualifies(from: Int, step: Int, frontier: Int): Boolean {
        var i = from
        while (i != frontier && (flat[i] as? PostInline.Text)?.value?.isBlank() == true) i += step
        return i == frontier || flat[i] is PostInline.LineBreak
    }
    return qualifies(imageIndex - 1, -1, -1) && qualifies(imageIndex + 1, +1, flat.size)
}

/** Depth-first linearisation through the transparent containers (style wrappers, links). */
private fun flattenTransparent(nodes: List<PostInline>): List<PostInline> =
    nodes.flatMap { node ->
        when (node) {
            is PostInline.Strong -> flattenTransparent(node.children)
            is PostInline.Emphasis -> flattenTransparent(node.children)
            is PostInline.Underline -> flattenTransparent(node.children)
            is PostInline.Strike -> flattenTransparent(node.children)
            is PostInline.Color -> flattenTransparent(node.children)
            is PostInline.Link -> flattenTransparent(node.children)
            else -> listOf(node)
        }
    }

/** §2.1 membership. cc-images (#256) and smileys (#175) are boundaries, never members. */
private fun isRunMember(inline: PostInline): Boolean = when (inline) {
    is PostInline.LineBreak -> true
    is PostInline.Text -> inline.value.isBlank()
    is PostInline.InlineImage -> !isCcImageUrl(inline.url)
    is PostInline.Strong -> inline.children.all(::isRunMember)
    is PostInline.Emphasis -> inline.children.all(::isRunMember)
    is PostInline.Underline -> inline.children.all(::isRunMember)
    is PostInline.Strike -> inline.children.all(::isRunMember)
    is PostInline.Color -> inline.children.all(::isRunMember)
    // A link is a member only when its useful content is EXCLUSIVELY images (wrappers/blanks/
    // breaks admitted) AND it carries at least one : a mixed or textual link is a boundary (G3),
    // an image-less link is plain prose — never a run member, never dropped (cadrage cond. 4).
    is PostInline.Link ->
        inline.children.all(::isLinkImageContent) && inline.children.any { hasContentImage(it) }
    else -> false
}

/** Link-content check : like membership but links cannot nest, and cc disqualifies. */
private fun isLinkImageContent(inline: PostInline): Boolean = when (inline) {
    is PostInline.LineBreak -> true
    is PostInline.Text -> inline.value.isBlank()
    is PostInline.InlineImage -> !isCcImageUrl(inline.url)
    is PostInline.Strong -> inline.children.all(::isLinkImageContent)
    is PostInline.Emphasis -> inline.children.all(::isLinkImageContent)
    is PostInline.Underline -> inline.children.all(::isLinkImageContent)
    is PostInline.Strike -> inline.children.all(::isLinkImageContent)
    is PostInline.Color -> inline.children.all(::isLinkImageContent)
    else -> false
}

private fun hasContentImage(inline: PostInline): Boolean = when (inline) {
    is PostInline.InlineImage -> !isCcImageUrl(inline.url)
    is PostInline.Strong -> inline.children.any(::hasContentImage)
    is PostInline.Emphasis -> inline.children.any(::hasContentImage)
    is PostInline.Underline -> inline.children.any(::hasContentImage)
    is PostInline.Strike -> inline.children.any(::hasContentImage)
    is PostInline.Color -> inline.children.any(::hasContentImage)
    is PostInline.Link -> inline.children.any(::hasContentImage)
    else -> false
}

/** Flattens a member into its ordered [RunImage]s, attaching the enclosing link href. */
private fun collectRunImages(inline: PostInline, linkUrl: String? = null): List<RunImage> =
    when (inline) {
        is PostInline.InlineImage ->
            if (isCcImageUrl(inline.url)) emptyList() else listOf(RunImage(inline, linkUrl))
        is PostInline.Link -> inline.children.flatMap { collectRunImages(it, inline.url) }
        is PostInline.Strong -> inline.children.flatMap { collectRunImages(it, linkUrl) }
        is PostInline.Emphasis -> inline.children.flatMap { collectRunImages(it, linkUrl) }
        is PostInline.Underline -> inline.children.flatMap { collectRunImages(it, linkUrl) }
        is PostInline.Strike -> inline.children.flatMap { collectRunImages(it, linkUrl) }
        is PostInline.Color -> inline.children.flatMap { collectRunImages(it, linkUrl) }
        else -> emptyList()
    }

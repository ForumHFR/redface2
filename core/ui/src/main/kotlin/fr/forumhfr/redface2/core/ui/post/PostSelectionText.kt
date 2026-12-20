package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withAnnotation

private const val INLINE_IMAGE_ANNOTATION = "fr.forumhfr.redface2.post.inlineImage"
private const val SMILEY_ANNOTATION = "fr.forumhfr.redface2.post.smiley"

internal fun AnnotatedString.Builder.appendPostInlineImage(id: String, alternateText: String) {
    withAnnotation(tag = INLINE_IMAGE_ANNOTATION, annotation = id) {
        appendInlineContent(id, alternateText)
    }
}

internal fun AnnotatedString.Builder.appendPostSmiley(id: String?, token: String) {
    withAnnotation(tag = SMILEY_ANNOTATION, annotation = token) {
        if (id == null) append(token) else appendInlineContent(id, token)
    }
}

internal fun AnnotatedString.postSmileys(): List<AnnotatedString.Range<String>> =
    getStringAnnotations(SMILEY_ANNOTATION, 0, length)

internal fun AnnotatedString.hasPostInlineImage(): Boolean = hasStringAnnotations(INLINE_IMAGE_ANNOTATION, 0, length)

/** Counts Compose's inline image alternative as one position in the post body. */
internal fun AnnotatedString.postBodyOffset(offset: Int): Int? {
    val images = getStringAnnotations(INLINE_IMAGE_ANNOTATION, 0, length)
    if (images.any { offset > it.start && offset < it.end }) return null
    return offset - images.filter { it.end <= offset }.sumOf { it.end - it.start - 1 }
}

/** Restores clipped smileys and leaves a word boundary where an image separated visible text. */
internal fun AnnotatedString.withPostMediaResolved(): AnnotatedString {
    val images = getStringAnnotations(INLINE_IMAGE_ANNOTATION, 0, length).map {
        AnnotatedString.Range<String?>(null, it.start, it.end)
    }
    val clippedSmileys = postSmileys().filter { it.end - it.start < it.item.length }
    val media = (images + clippedSmileys).filter { it.start < it.end }.sortedBy { it.start }
    if (media.isEmpty()) return this

    return buildAnnotatedString {
        val selected = this@withPostMediaResolved
        var offset = 0
        var previousChar: Char? = null
        var omittedImage = false

        fun separateAfterImage(nextChar: Char) {
            if (omittedImage && previousChar?.isWhitespace() == false && !nextChar.isWhitespace()) append(' ')
            omittedImage = false
        }

        fun appendText(end: Int) {
            if (offset >= end) return
            separateAfterImage(selected[offset])
            append(selected, offset, end)
            previousChar = selected[end - 1]
        }

        for (atom in media) {
            appendText(atom.start)
            val token = atom.item
            if (token == null) {
                omittedImage = true
            } else {
                separateAfterImage(token.first())
                appendRestoredSmiley(selected, atom, token)
                previousChar = token.last()
            }
            offset = atom.end
        }
        appendText(selected.length)
    }
}

private fun AnnotatedString.Builder.appendRestoredSmiley(
    selected: AnnotatedString,
    range: AnnotatedString.Range<*>,
    token: String,
) {
    val start = length
    appendPostSmiley(id = null, token = token)
    // A renderer link covers the whole smiley. Keep it even when the selection clipped the token.
    for (link in selected.getLinkAnnotations(range.start, range.end)) {
        val url = link.item as? LinkAnnotation.Url ?: continue
        addLink(url, start, length)
    }
}

/** Keeps visible link labels and smiley tokens while omitting inline image alternatives. */
internal fun selectedPostPlainText(texts: List<AnnotatedString>): String =
    texts.joinToString("\n") { it.withPostMediaResolved().text }.takeUnless { it.isBlank() }.orEmpty()

internal data class VisibleSelectionText(
    val text: String,
    val links: List<AnnotatedString.Range<String?>>,
    val smileys: List<AnnotatedString.Range<String>>,
    val images: List<AnnotatedString.Range<String>>,
) {
    fun matchesPreview(preview: VisibleSelectionText): Boolean =
        text == preview.text && links == preview.links && images == preview.images && matchesSmileys(preview.smileys)

    private fun matchesSmileys(reparsed: List<AnnotatedString.Range<String>>): Boolean {
        var index = 0
        for (smiley in smileys) {
            val next = reparsed.getOrNull(index)
            // The preview deliberately leaves punctuation smileys as text. Any reparsed
            // smiley before or inside this range would change the selected text's meaning.
            if (next == smiley) {
                index++
            } else if ((next != null && next.start < smiley.end) ||
                text.substring(smiley.start, smiley.end) != smiley.item
            ) {
                return false
            }
        }
        return index == reparsed.size
    }
}

/**
 * The preview trims edge line breaks and represents blank lines as paragraph boundaries.
 * Compare prose with one LF per interior run of CR/LF, remapping the annotation ranges along with it.
 * Horizontal whitespace and raw block contents retain their exact spelling.
 */
internal fun AnnotatedString.visibleSelectionText(raw: Boolean): VisibleSelectionText {
    val offsets = IntArray(length + 1) { it }
    val visible = if (raw) text else text.normalizedProse(offsets)
    val links = getLinkAnnotations(0, length).map {
        AnnotatedString.Range((it.item as? LinkAnnotation.Url)?.url, it.start, it.end)
    }
    return VisibleSelectionText(
        text = visible,
        links = links.remapRanges(offsets, mergeAdjacent = true),
        smileys = postSmileys().remapRanges(offsets, mergeAdjacent = false),
        images = getStringAnnotations(INLINE_IMAGE_ANNOTATION, 0, length).remapRanges(offsets, mergeAdjacent = false),
    )
}

private fun Char.isLineEnding(): Boolean = this == '\n' || this == '\r'

private fun String.normalizedProse(offsets: IntArray): String = buildString(length) {
    val source = this@normalizedProse
    val content = source.indexOfFirst { !it.isLineEnding() }..source.indexOfLast { !it.isLineEnding() }
    source.forEachIndexed { index, char ->
        if (index in content) {
            if (!char.isLineEnding()) append(char) else if (lastOrNull() != '\n') append('\n')
        }
        offsets[index + 1] = length
    }
}

private fun <T> List<AnnotatedString.Range<T>>.remapRanges(
    offsets: IntArray,
    mergeAdjacent: Boolean,
): List<AnnotatedString.Range<T>> = buildList {
    for (range in this@remapRanges.sortedBy { it.start }) {
        val start = offsets[range.start]
        val end = offsets[range.end]
        if (start == end) continue
        val previous = if (mergeAdjacent) lastOrNull() else null
        if (previous != null && previous.end == start && previous.item == range.item) {
            this[lastIndex] = previous.copy(end = end)
        } else {
            add(AnnotatedString.Range(range.item, start, end))
        }
    }
}

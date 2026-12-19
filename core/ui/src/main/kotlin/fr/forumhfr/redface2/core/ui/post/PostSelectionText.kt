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

/** Restores clipped smiley tokens and removes image alternates, including inside links. */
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
        for (atom in media) {
            if (offset < atom.start) append(selected, offset, atom.start)
            atom.item?.let { token ->
                val start = length
                appendPostSmiley(id = null, token = token)
                // A renderer link covers the whole smiley. The selected range may cover only
                // one character of it, so carry the link over the restored token.
                for (link in selected.getLinkAnnotations(atom.start, atom.end)) {
                    val url = link.item as? LinkAnnotation.Url ?: continue
                    addLink(url, start, length)
                }
            }
            offset = atom.end
        }
        if (offset < selected.length) append(selected, offset, selected.length)
    }
}

/** Keeps visible link labels and smiley tokens while omitting inline image alternatives. */
internal fun selectedPostPlainText(texts: List<AnnotatedString>): String =
    texts.joinToString("\n") { it.withPostMediaResolved().text }.takeUnless { it.isBlank() }.orEmpty()

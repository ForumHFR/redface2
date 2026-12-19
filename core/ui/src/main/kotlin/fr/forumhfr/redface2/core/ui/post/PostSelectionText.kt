package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.withAnnotation

private const val INLINE_IMAGE_ANNOTATION = "fr.forumhfr.redface2.post.inlineImage"

internal fun AnnotatedString.Builder.appendPostInlineImage(id: String, alternateText: String) {
    withAnnotation(tag = INLINE_IMAGE_ANNOTATION, annotation = id) {
        appendInlineContent(id, alternateText)
    }
}

/** Keeps visible link labels and smiley tokens while omitting inline image alternatives. */
internal fun selectedPostPlainText(texts: List<AnnotatedString>): String =
    texts.joinToString("\n") { selected ->
        val images = selected.getStringAnnotations(INLINE_IMAGE_ANNOTATION, 0, selected.length)
        buildString {
            var start = 0
            for (image in images) {
                append(selected.text, start, image.start)
                start = image.end
            }
            append(selected.text, start, selected.length)
        }.filterNot { it == '\uFFFC' || it == '\uFFFD' }
    }.takeUnless { it.isBlank() }.orEmpty()

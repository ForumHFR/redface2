package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import org.junit.Assert.assertEquals
import org.junit.Test

class PostSelectionTextTest {

    @Test
    fun `uses visible link text and keeps inline smiley tokens`() {
        val selected = buildAnnotatedString {
            withLink(LinkAnnotation.Url("https://example.org/post")) { append("See this") }
            append(' ')
            appendInlineContent("smiley", ":jap:")
        }

        assertEquals("See this :jap:", selectedPostPlainText(listOf(selected)))
    }

    @Test
    fun `drops only annotated inline image text including clipped image alternatives`() {
        val paragraph = buildAnnotatedString {
            appendPostInlineImage("described", "A bicycle")
            appendPostInlineImage("generic", "[image]")
            append("Literal [image]")
        }
        val selected = paragraph.subSequence(2, paragraph.length)

        assertEquals("Literal [image]", selectedPostPlainText(listOf(selected)))
    }

    @Test
    fun `joins text nodes in order and removes replacement characters`() {
        val first = AnnotatedString("First\uFFFC line\nSecond line")
        val second = buildAnnotatedString {
            appendInlineContent("placeholder")
            append("Third line")
        }

        assertEquals("First line\nSecond line\nThird line", selectedPostPlainText(listOf(first, second)))
    }

    @Test
    fun `returns empty for no selection or selection without useful text`() {
        val imageOnly = buildAnnotatedString { appendPostInlineImage("image", "A bicycle") }

        assertEquals("", selectedPostPlainText(emptyList()))
        assertEquals("", selectedPostPlainText(listOf(imageOnly, AnnotatedString(" \n\t\uFFFC\uFFFD"))))
    }
}

package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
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
    fun `adjacent omitted images leave one space between text runs`() {
        val selected = buildAnnotatedString {
            append(":ja")
            appendPostInlineImage("first", "First photo")
            appendPostInlineImage("second", "Second photo")
            append("p:")
            appendPostInlineImage("third", "Third photo")
            append(" already spaced")
        }

        assertEquals(":ja p: already spaced", selectedPostPlainText(listOf(selected)))
    }

    @Test
    fun `joins nodes and preserves literal Unicode replacement characters`() {
        val first = AnnotatedString("First\uFFFC line\nSecond line")
        val second = buildAnnotatedString {
            appendPostInlineImage("image", "\uFFFC")
            append("Third line\uFFFD")
        }

        assertEquals("First\uFFFC line\nSecond line\nThird line\uFFFD", selectedPostPlainText(listOf(first, second)))
    }

    @Test
    fun `restores the full smiley when either end of the range clips it`() {
        val paragraph = buildInlineText(
            inlines = listOf(
                PostInline.Smiley(SmileyKind.Builtin(":jap:"), "https://example.test/first.gif"),
                PostInline.Text(" reply "),
                PostInline.Smiley(SmileyKind.Builtin(":o"), "https://example.test/last.gif"),
            ),
            linkStyles = TextLinkStyles(),
            imageAlt = "[image]",
        )

        assertEquals(":jap: reply :o", selectedPostPlainText(listOf(paragraph.subSequence(1, paragraph.length - 1))))
    }

    @Test
    fun `returns empty for no selection or selection without useful text`() {
        val imageOnly = buildAnnotatedString { appendPostInlineImage("image", "A bicycle") }

        assertEquals("", selectedPostPlainText(emptyList()))
        assertEquals("", selectedPostPlainText(listOf(imageOnly, AnnotatedString(" \n\t"))))
    }
}

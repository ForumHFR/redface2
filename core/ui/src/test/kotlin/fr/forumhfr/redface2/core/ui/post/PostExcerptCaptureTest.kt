package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptResult
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.parser.BbcodeContentParser
import fr.forumhfr.redface2.core.parser.PostExcerptResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostExcerptCaptureTest {
    @Test
    fun `list selections keep body offsets source markers and literal fallback across blank lines`() {
        for (blank in listOf(false, true)) {
            val extra = if (blank) listOf(PostInline.LineBreak) else emptyList()
            val separator = if (blank) "\n\n" else "\n"
            val source = "intro${separator}[*]one\n[*]two${separator}after"
            val blocks = listOf(
                PostBlock.Paragraph(listOf(PostInline.Text("intro")) + extra),
                PostBlock.Paragraph(
                    listOf(PostInline.Text("• one"), PostInline.LineBreak, PostInline.Text("• two")) + extra,
                    isBulletList = true,
                ),
                PostBlock.Paragraph(listOf(PostInline.Text("after"))),
            )
            val whole = blocks.mapIndexed { index, block ->
                buildInlineText(block.inlines, TextLinkStyles(), imageAlt = "\uFFFC")
                    .withPostSelectionBlock(PostSelectionBlock("129/1/body/$index"))
            }
            val (intro, list, after) = whole
            fun checkExcerpt(expected: String, vararg parts: AnnotatedString) {
                val selected = parts.toList()
                val selection = checkNotNull(capturePostExcerpt(selected, whole)).selection
                val resolved = PostExcerptResolver().resolve(source, PostContent(blocks), selection)
                assertEquals(PostExcerptResult.Enriched(QuoteBody.Excerpt(expected)), resolved)
                val fallback = selectedPostBbcode(selected, BbcodePreviewParser(BbcodeContentParser()::parse))
                assertEquals(SelectedPostBbcode.Success(expected.replace("[*]", "• ")), fallback)
            }
            checkExcerpt("tro${separator}[*]on", intro.subSequence(2, intro.length), list.subSequence(0, 4))
            checkExcerpt("ne\n[*]tw", list.subSequence(3, 10))
            checkExcerpt("[*]two${separator}af", list.subSequence(6, list.length), after.subSequence(0, 2))
        }
    }

    @Test
    fun `gallery segments sharing a block path retain their own offsets`() {
        val block = PostSelectionBlock("119/101/body/0")
        val first = AnnotatedString("same before").withPostSelectionBlock(block)
        val second = AnnotatedString("same after").withPostSelectionBlock(block, sourceOffset = 17)
        val selected = listOf(first.subSequence(5, first.length), second.subSequence(0, 4))

        val capture = checkNotNull(capturePostExcerpt(selected, listOf(first, second)))
        assertEquals(listOf(PostExcerptRange("/0", 5, 11), PostExcerptRange("/0", 17, 21)), capture.selection.ranges)
        assertEquals(listOf(PostExcerptRange("/0", 11, 17)), capture.selection.mediaGaps)
    }

    @Test
    fun `identical selections within one segment are refused when both offsets match`() {
        val whole = AnnotatedString("same same").withPostSelectionBlock(PostSelectionBlock("/0"))
        val fragment = whole.subSequence(5, 9)

        assertNull(capturePostExcerpt(listOf(fragment), listOf(whole)))
    }

    @Test
    fun `a long repeated selection conservatively falls back before comparing every annotation slice`() {
        val half = "a".repeat(8_000)
        val whole = buildAnnotatedString {
            append(half)
            append(half)
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), half.length, length)
        }.withPostSelectionBlock(PostSelectionBlock("/0"))
        val fragment = whole.subSequence(half.length, whole.length)

        assertNull(capturePostExcerpt(listOf(fragment), listOf(whole))?.selection)
    }

    @Test
    fun `the DEV changelog excerpt preserves authored formatting after many partial text matches`() {
        // Source from viewbbcode_2808605.html and viewbbcode_2808604.html in :core:parser.
        val source = checkNotNull(javaClass.getResource("/fixtures/post_excerpt_dev_concat.bbcode"))
            .readText().trimEnd('\n').replace("[*]", "- ")
        val parser = BbcodeContentParser()
        // Flatten the paragraphs into one selectable while keeping their separators.
        val paragraphBreak = listOf(PostInline.LineBreak, PostInline.LineBreak)
        val inlines = parser.parse(source).blocks.flatMapIndexed { index, block ->
            val paragraph = block as PostBlock.Paragraph
            if (index == 0) paragraph.inlines else paragraphBreak + paragraph.inlines
        }
        val displayed = PostContent(listOf(PostBlock.Paragraph(inlines)))
        val whole = buildInlineText(inlines, TextLinkStyles(), imageAlt = "\uFFFC")
            .withPostSelectionBlock(PostSelectionBlock("/0"))
        val marker = "et F-Droid dev."
        val start = whole.text.lastIndexOf(marker)
        val fragment = whole.subSequence(start, whole.length)
        assertEquals(938, fragment.length)

        val capture = checkNotNull(capturePostExcerpt(listOf(fragment), listOf(whole)))
        val expected = QuoteBody.Excerpt(source.substring(source.lastIndexOf(marker)))
        val result = PostExcerptResolver(parser).resolve(source, displayed, capture.selection)
        assertEquals(PostExcerptResult.Enriched(expected), result)
    }

    @Test
    fun `checking 500 selected fixed blocks reads the visible segments once and rejects edits`() {
        val segments = List(500) { index ->
            val path = "119/101/body/$index"
            val block = PostSelectionBlock(path, listOf(PostSelectionFrame(path, PostSelectionTag.Fixed)))
            AnnotatedString("x").withPostSelectionBlock(block)
        }
        val capture = checkNotNull(capturePostExcerpt(segments, segments))
        var reads = 0
        val visible = object : AbstractList<AnnotatedString>() {
            override val size: Int get() = segments.size

            override fun get(index: Int): AnnotatedString = segments[index].also { reads++ }
        }

        assertEquals(segments.size, capture.selection.ranges.size)
        assertTrue(capture.isStillVisible(visible))
        assertEquals(segments.size, reads)

        val edited = segments.toMutableList()
        edited[0] = buildAnnotatedString {
            append(segments[0])
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, length)
        }
        assertFalse(capture.isStillVisible(edited))
    }

    @Test
    fun `inline image alternatives count as one position and cannot be clipped`() {
        val whole = buildAnnotatedString {
            append("before")
            appendPostInlineImage("image", "alternative")
            append("after")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))
        val after = whole.subSequence(whole.length - 5, whole.length)
        val capture = checkNotNull(capturePostExcerpt(listOf(after), listOf(whole)))
        assertEquals(listOf(PostExcerptRange("/0", 7, 12)), capture.selection.ranges)
        assertNull(capturePostExcerpt(listOf(whole.subSequence(8, 10)), listOf(whole)))
    }
}

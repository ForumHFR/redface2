package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostExcerptCaptureTest {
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

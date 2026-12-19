package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import org.junit.Assert.assertEquals
import org.junit.Test

class SelectedPostBbcodeTest {

    @Test
    fun `a backwards range serializes characters in reading order`() {
        val paragraph = fragment("before excerpt after")
        val backwards = TextRange(14, 7)

        assertBbcode("excerpt", paragraph.subSequence(backwards.min, backwards.max))
    }

    @Test
    fun `nested frames close at their common ancestor and adjacent spoilers stay distinct`() {
        val quote = PostSelectionFrame("/q0", PostSelectionTag.Quote)
        val first = PostSelectionFrame("/q0/s0", PostSelectionTag.Spoiler)
        val second = PostSelectionFrame("/q0/s1", PostSelectionTag.Spoiler)

        assertBbcode(
            "[quote][spoiler]first\ncontinued[/spoiler]\n[spoiler]second[/spoiler][/quote]\nreply",
            fragment("first", "/q0/s0/0", quote, first),
            fragment("continued", "/q0/s0/1", quote, first),
            fragment("second", "/q0/s1/0", quote, second),
            fragment("reply", "/1"),
        )
    }

    @Test
    fun `paragraph segments share their wrapper and keep their line breaks`() {
        val spoiler = PostSelectionFrame("/s0", PostSelectionTag.Spoiler)

        assertBbcode(
            "[spoiler]before\nafter\nlast line[/spoiler]",
            fragment("before", "/s0/0", spoiler),
            fragment("after\nlast line", "/s0/0", spoiler),
        )
    }

    @Test
    fun `only the selected label is linked`() {
        val url = "https://example.test/a?b=1&c=2"
        val paragraph = buildAnnotatedString {
            append("See ")
            withLink(LinkAnnotation.Url(url)) { append("this page") }
            append(" today")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode("e [url=$url]this[/url]", paragraph.subSequence(2, 8))
    }

    @Test
    fun `unsafe targets keep their labels and blank links emit no tag`() {
        val paragraph = buildAnnotatedString {
            withLink(LinkAnnotation.Url("javascript:alert(1)")) { append("first") }
            withLink(LinkAnnotation.Url("https://example.test/")) { append(' ') }
            withLink(LinkAnnotation.Url("https://example.test/[/url]")) { append("second") }
            withLink(LinkAnnotation.Url("https://example.test@other.test/")) { append(" third") }
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode("first second third", paragraph)
    }

    @Test
    fun `a selection starting or ending inside a smiley restores the whole token`() {
        val paragraph = buildAnnotatedString {
            appendPostSmiley(id = "smiley", token = ":jap:")
            append(" reply ")
            appendPostSmiley(id = "smiley2", token = ":o")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode(":jap: reply :o", paragraph.subSequence(2, paragraph.length - 1))
    }

    @Test
    fun `a personal smiley is accepted only when the renderer identified it`() {
        val token = "[:cosmoschtroumpf]"
        val paragraph = buildAnnotatedString {
            appendPostSmiley(id = "smiley", token = token)
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode(token, paragraph.subSequence(1, paragraph.length - 1))
        assertEquals(
            SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral),
            selectedPostBbcode(listOf(fragment(token))),
        )
    }

    @Test
    fun `a clipped linked smiley and its label stay in one link`() {
        val url = "https://example.test/smile"
        val paragraph = buildAnnotatedString {
            withLink(LinkAnnotation.Url(url)) {
                append("See ")
                appendPostSmiley(id = "smiley", token = ":o")
            }
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode("[url=$url]See :o[/url]", paragraph.subSequence(0, paragraph.length - 1))
    }

    @Test
    fun `linked image alternates disappear even when only part of the image is selected`() {
        val paragraph = buildAnnotatedString {
            withLink(LinkAnnotation.Url("https://example.test/image")) {
                appendPostInlineImage("image", "A photo")
            }
        }.withPostSelectionBlock(
            PostSelectionBlock("/s0/0", listOf(PostSelectionFrame("/s0", PostSelectionTag.Spoiler))),
        )

        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(listOf(paragraph.subSequence(1, 4))))
        assertBbcode("before\nafter", fragment("before"), paragraph, fragment("after", "/2"))
    }

    @Test
    fun `unicode and ordinary brackets are preserved`() {
        val text = "Été 🐱 日本語\uFFFC\uFFFD [0]"

        assertBbcode(text, fragment(text))
    }

    @Test
    fun `fixed and code retain whitespace and use the HFR toolbar tags`() {
        assertBbcode(
            "[fixed]  X\n    Y[/fixed]\n[cpp]val row = grid[0]\n  print(row)[/cpp]",
            fragment("  X\n    Y", "/0", PostSelectionFrame("/0", PostSelectionTag.Fixed)),
            fragment("val row = grid[0]\n  print(row)", "/1", PostSelectionFrame("/1", PostSelectionTag.Code)),
        )
    }

    @Test
    fun `literal BBCode and unfinished attributes are refused`() {
        val code = PostSelectionFrame("/0", PostSelectionTag.Code)
        val literals = listOf("[B]text[/B]", "closing [/quotemsg]", "[url=unfinished", "literal [*]", "[/cpp]")
        literals.forEach { literal ->
            assertEquals(
                literal,
                SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral),
                selectedPostBbcode(listOf(fragment(literal, "/0", code))),
            )
        }
    }

    @Test
    fun `omitting an image cannot turn literal text into a delimiter`() {
        val paragraph = buildAnnotatedString {
            append("[")
            appendPostInlineImage("image", "A photo")
            append("/spoiler]")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertEquals(
            SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral),
            selectedPostBbcode(listOf(paragraph)),
        )
    }

    @Test
    fun `empty selections are empty and foreign text is refused`() {
        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(emptyList()))
        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(listOf(fragment("\n  "))))
        assertEquals(
            SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.MissingBlockProvenance),
            selectedPostBbcode(listOf(AnnotatedString("Foreign text"))),
        )
    }

    private fun fragment(text: String, path: String = "/0", vararg frames: PostSelectionFrame): AnnotatedString =
        AnnotatedString(text).withPostSelectionBlock(PostSelectionBlock(path, frames.toList()))

    private fun assertBbcode(expected: String, vararg fragments: AnnotatedString) {
        assertEquals(SelectedPostBbcode.Success(expected), selectedPostBbcode(fragments.toList()))
    }
}

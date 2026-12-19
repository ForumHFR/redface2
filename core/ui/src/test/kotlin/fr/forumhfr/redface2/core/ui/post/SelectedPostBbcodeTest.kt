package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.parser.BbcodeContentParser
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
    fun `a selected URL pointing elsewhere keeps only its visible text`() {
        val target = "https://example.test.other.test"
        val paragraph = linkedFragment(target, target)
        val excerpt = "https://example.test"

        assertBbcode(excerpt, paragraph.subSequence(0, excerpt.length))
    }

    @Test
    fun `a selected bare domain pointing elsewhere keeps only its visible text`() {
        val target = "https://example.test.other.test"
        val label = "example.test.other.test"
        val excerpt = "example.test"

        assertBbcode(excerpt, linkedFragment(label, target).subSequence(0, excerpt.length))
    }

    @Test
    fun `a URL or bare domain matching its target stays linked`() {
        val target = "https://example.test/page"

        assertBbcode("[url=$target]$target[/url]", linkedFragment(target, target))
        assertBbcode("[url=$target]EXAMPLE.test[/url]", linkedFragment("EXAMPLE.test", target))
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
        assertRefused(fragment(token))
        assertRefused(fragment("[:nom accentué:2]"))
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
    fun `unrecognized bracketed text stays literal`() {
        val literals = listOf(
            "[OFFICIEL]", "[TU ]", "array[index]", "[0]", "[size=12]", "[/color]", "[list]", "[#xyz]",
            "[ * ]", "[/spoiler=unused]", "[spoiler\n]", "[url=invalid\rbreak]",
        )

        literals.forEach { assertBbcode(it, fragment(it)) }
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
    fun `supported tags are refused with opening closing case and whitespace variants`() {
        val names = listOf(
            "b", "i", "u", "strike", "url", "email", "img", "fixed", "code", "cpp", "quote", "quotemsg",
            "spoiler", "#aB12CD",
        )
        for (name in names) {
            val upper = name.uppercase()
            val literals = listOf("[$name]", "[/$name]", "[$upper]", "[/$upper]", "[ \t$upper ]", "[/ \t$upper ]")
            for (literal in literals) assertRefused(fragment(literal))
        }
        assertRefused(fragment("[*]"))
    }

    @Test
    fun `trailing whitespace on a closing delimiter cannot close a generated wrapper`() {
        assertRefused(fragment("[/spoiler ]"))
        assertRefused(fragment("[/quotemsg ]"))
        assertRefused(fragment("[/spoiler\u00A0]"))
    }

    @Test
    fun `complete and unfinished attributes on supported tags are refused`() {
        for (literal in listOf("[URL=example.test]", "[ URL =unfinished", "[quotemsg=", "[#ABCDEF=unfinished")) {
            assertRefused(fragment(literal))
        }
    }

    @Test
    fun `an unfinished unknown tag stays literal without swallowing the enclosing quote close`() {
        val literal = "[OFFICIEL=unfinished"
        val result = selectedPostBbcode(listOf(fragment(literal)))
        assertEquals(SelectedPostBbcode.Success("$literal\n"), result)
        check(result is SelectedPostBbcode.Success)
        val quote = BbcodeContentParser().parse("[quotemsg=123,4,5]${result.bbcode}[/quotemsg]")
            .blocks.single() as PostBlock.Quote
        val paragraph = quote.content.blocks.single() as PostBlock.Paragraph

        assertEquals(listOf(PostInline.Text(literal)), paragraph.inlines)
    }

    @Test
    fun `omitting an image keeps the two halves of a closing delimiter apart`() {
        val paragraph = buildAnnotatedString {
            append("[")
            appendPostInlineImage("image", "A photo")
            append("/spoiler]")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode("[ /spoiler]", paragraph)
    }

    @Test
    fun `an image gap can still leave a tag that the parser trims`() {
        val paragraph = buildAnnotatedString {
            append("[/spoiler")
            appendPostInlineImage("image", "A photo")
            append(']')
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertRefused(paragraph)
    }

    @Test
    fun `omitting an image cannot assemble a builtin smiley`() {
        val paragraph = buildAnnotatedString {
            append(":ja")
            appendPostInlineImage("image", "A photo")
            append("p:")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode(":ja p:", paragraph)
    }

    @Test
    fun `the line break between selected fragments prevents smiley assembly`() {
        assertBbcode(":ja\np:", fragment(":ja"), fragment("p:"))
    }

    @Test
    fun `an unannotated builtin smiley outside a raw block is refused`() {
        assertRefused(fragment(":jap:"))
        assertRefused(fragment(":unknown:jap:"))
    }

    @Test
    fun `unknown smiley codes and builtin codes in raw blocks stay literal`() {
        assertBbcode("10:30:45 :unknown: :JAP:", fragment("10:30:45 :unknown: :JAP:"))
        assertBbcode(
            "[fixed]:jap:[/fixed]\n[cpp]:jap:[/cpp]",
            fragment(":jap:", "/0", PostSelectionFrame("/0", PostSelectionTag.Fixed)),
            fragment(":jap:", "/1", PostSelectionFrame("/1", PostSelectionTag.Code)),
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

    private fun linkedFragment(label: String, target: String): AnnotatedString = buildAnnotatedString {
        withLink(LinkAnnotation.Url(target)) { append(label) }
    }.withPostSelectionBlock(PostSelectionBlock("/0"))

    private fun assertBbcode(expected: String, vararg fragments: AnnotatedString) {
        assertEquals(SelectedPostBbcode.Success(expected), selectedPostBbcode(fragments.toList()))
    }

    private fun assertRefused(fragment: AnnotatedString) {
        assertEquals(
            fragment.text,
            SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral),
            selectedPostBbcode(listOf(fragment)),
        )
    }
}

package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.parser.BbcodeContentParser
import fr.forumhfr.redface2.core.ui.post.SelectedPostBbcode.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val punctuationSmileys = listOf(":D", ":o", ":)", ":(", ";)", ":p", ":'(")

class SelectedPostBbcodeTest {

    private val previewParser = BbcodePreviewParser(BbcodeContentParser()::parse)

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
    fun `a partial label without punctuation becomes plain text`() {
        val url = "https://example.test/a?b=1&c=2"
        val paragraph = sourceFragment(PostInline.Text("See "), link(url, "this page"), PostInline.Text(" today"))

        assertBbcode("e this", paragraph.subSequence(2, 8))
    }

    @Test
    fun `a clipped URL pointing elsewhere becomes plain text`() {
        val target = "https://example.test.other.test"
        val paragraph = linkedFragment(target, target)
        val excerpt = "https://example.test"

        assertBbcode(excerpt, paragraph.subSequence(0, excerpt.length))
    }

    @Test
    fun `a clipped bare domain pointing elsewhere becomes plain text`() {
        val target = "https://example.test.other.test"
        val label = "example.test.other.test"
        val excerpt = "example.test"

        assertBbcode(excerpt, linkedFragment(label, target).subSequence(0, excerpt.length))
    }

    @Test
    fun `a matching address stays linked only when its label is complete`() {
        val target = "https://example.test/page"

        for (address in listOf(target, "EXAMPLE.test")) {
            assertBbcode("[url=$target]$address[/url]", linkedFragment(address, target))
            assertBbcode(address, linkedFragment("$address guide", target).subSequence(0, address.length))
        }
    }

    @Test
    fun `a different address inside a clipped link label becomes plain text`() {
        val target = "https://example.test.other.test"
        val paragraph = linkedFragment("See $target", target)
        val excerpt = paragraph.subSequence(0, "See https://example.test".length)

        assertBbcode(excerpt.text, excerpt)
        assertBbcode("[url=$target]See $target[/url]", paragraph)
    }

    @Test
    fun `a clipped bare domain in prose loses its misleading target`() {
        val target = "https://example.test.other.test"
        val label = "Voir example.test.other.test"
        val excerpt = "Voir example.test"
        val paragraph = linkedFragment(label, target)

        assertBbcode(excerpt, paragraph.subSequence(0, excerpt.length))
        assertBbcode("[url=$target]$label[/url]", paragraph)
    }

    @Test
    fun `a clipped label loses its link while the next complete label keeps the same target`() {
        val target = "https://example.test/page"
        val clipped = "example.test et (other.test/page)"
        val complete = "Voir other.test."
        val prefix = "Accès à "
        val paragraph = sourceFragment(link(target, prefix + clipped), PostInline.Text(" "), link(target, complete))

        assertBbcode("$clipped [url=$target]$complete[/url]", paragraph.subSequence(prefix.length, paragraph.length))
    }

    @Test
    fun `a complete link stays separate from a clipped neighbor with the same target`() {
        val target = "https://example.test.other.test"
        val first = "example."
        val second = "test.other.test"
        val paragraph = sourceFragment(link(target, first), link(target, second))
        val clipped = "example.test"

        assertBbcode("[url=$target]$first[/url]test", paragraph.subSequence(0, clipped.length))
        val prefix = "See "
        val bothClipped = sourceFragment(link(target, prefix + first), link(target, second))
        assertBbcode(clipped, bothClipped.subSequence(prefix.length, prefix.length + clipped.length))
    }

    @Test
    fun `complete adjacent links with the same target keep separate boundaries`() {
        val target = "https://example.test.other.test"
        val first = "example."
        val second = "test.other.test"
        val paragraph = sourceFragment(link(target, first), link(target, second))

        assertBbcode("[url=$target]$first[/url][url=$target]$second[/url]", paragraph)
    }

    @Test
    fun `a clipped label with a lookalike dot becomes plain text`() {
        val label = "example\uA4F8test"
        val paragraph = linkedFragment("$label guide", "https://example.test.other.test")

        assertBbcode(label, paragraph.subSequence(0, label.length))
    }

    @Test
    fun `the pieces of a link split by an image become plain text`() {
        val target = "https://example.test.other.test"
        val left = "example.test"
        val right = "guide"
        val paragraph = sourceFragment(PostInline.Link(target, listOf(
            PostInline.Text(left),
            PostInline.InlineImage("https://example.test/photo.png", "Photo"),
            PostInline.Text(right),
        )))

        val sources = listOf(
            paragraph.subSequence(0, left.length),
            paragraph.subSequence(paragraph.length - right.length, paragraph.length),
        ).map { it.postSelectionLinks().single().item }
        val source = PostSelectionLink(0, 0, paragraph.length, verbatimLabel = false, url = target)
        assertEquals(listOf(source, source), sources)
        assertBbcode(left, paragraph.subSequence(0, left.length))
        assertBbcode(right, paragraph.subSequence(paragraph.length - right.length, paragraph.length))
        assertBbcode("$left $right", paragraph)
    }

    @Test
    fun `a formatted label becomes plain text when formatting would be omitted`() {
        val target = "https://example.test"
        val paragraph = sourceFragment(PostInline.Link(target, listOf(
            PostInline.Text("A "),
            PostInline.Strong(listOf(PostInline.Text("label"))),
        )))

        assertBbcode("A label", paragraph)
    }

    @Test
    fun `a version label stays linked only when selected in full`() {
        val target = "https://redface.example/download"
        val label = "Redface 0.76.4"
        val paragraph = linkedFragment(label, target)

        assertBbcode("[url=$target]$label[/url]", paragraph)
        assertBbcode(label, linkedFragment("$label release", target).subSequence(0, label.length))
        assertBbcode("Redface 0.76", paragraph.subSequence(0, "Redface 0.76".length))
        assertBbcode("Redface", paragraph.subSequence(0, "Redface".length))
    }

    @Test
    fun `a clipped label with repeated dots loses its link`() {
        val excerpt = "Voir...example.test"
        val paragraph = linkedFragment("$excerpt pour la suite", "https://redface.example/download")

        assertBbcode(excerpt, paragraph.subSequence(0, excerpt.length))
    }

    @Test
    fun `a clipped label with an IPv4 address and port loses its link`() {
        val excerpt = "192.0.2.1:8080/page"
        val paragraph = linkedFragment("$excerpt pour la suite", "https://redface.example/download")

        assertBbcode(excerpt, paragraph.subSequence(0, excerpt.length))
    }

    @Test
    fun `omitting a linked image keeps the two halves of a smiley apart`() {
        val paragraph = sourceFragment(PostInline.Link("https://example.test", listOf(
            PostInline.Text(":ja\n"),
            PostInline.InlineImage("https://example.test/photo.png", "A photo"),
            PostInline.Text("\np:"),
        )))

        assertBbcode(":ja\n\np:", paragraph)
    }

    @Test
    fun `an unfinished color attribute cannot swallow a generated link close`() {
        val paragraph = sourceFragment(
            link("https://example.test", "[#abcdef="), PostInline.LineBreak, PostInline.Text("more"),
        )

        assertRefused(paragraph, Reason.RoundTripMismatch)
    }

    @Test
    fun `unsafe targets cannot be quoted without changing the links`() {
        for (target in listOf(
            "javascript:alert(1)", "https://example.test/[/url]", "https://example.test@other.test/",
        )) {
            assertRefused(linkedFragment("label", target), Reason.RoundTripMismatch)
        }
    }

    @Test
    fun `a selection starting or ending inside a smiley restores the whole token`() {
        val paragraph = buildAnnotatedString {
            appendPostSmiley(id = "smiley", token = ":jap:")
            append(" reply ")
            appendPostSmiley(id = "smiley2", token = ":bounce:")
        }.withPostSelectionBlock(PostSelectionBlock("/0"))

        assertBbcode(":jap: reply :bounce:", paragraph.subSequence(2, paragraph.length - 1))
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
    fun `a full linked smiley label stays linked and clipping restores only its text`() {
        val url = "https://example.test/smile"
        val paragraph = sourceFragment(PostInline.Link(url, listOf(
            PostInline.Text("See "),
            PostInline.Smiley(SmileyKind.Builtin(":jap:"), "https://example.test/smiley.gif"),
        )))

        assertBbcode("[url=$url]See :jap:[/url]", paragraph)
        assertBbcode("See :jap:", paragraph.subSequence(0, paragraph.length - 1))
    }

    @Test
    fun `a clipped punctuation smiley can reparse as literal text`() {
        for (token in punctuationSmileys) {
            val paragraph = buildAnnotatedString { appendPostSmiley(id = "smiley", token = token) }
                .withPostSelectionBlock(PostSelectionBlock("/0"))

            assertBbcode(token, paragraph.subSequence(1, 2))
        }
    }

    @Test
    fun `literal punctuation smileys are refused even when the preview leaves them as text`() {
        for (token in punctuationSmileys) {
            assertRefused(sourceFragment(PostInline.Text("Message $token here")))
        }
    }

    @Test
    fun `a visible URL containing a wink stays literal`() {
        val url = "https://example.test/a;)b"

        assertBbcode("[url=$url]$url[/url]", linkedFragment(url, url))
        assertBbcode(url, fragment(url))
    }

    @Test
    fun `short smileys embedded in ordinary text stay literal`() {
        val prose = "for(;;) word:D 10:o0 /:o"

        assertBbcode("for(;;)", fragment("for(;;)"))
        assertBbcode(prose, fragment(prose))
    }

    @Test
    fun `URL exclusion ends at the edge of a retained link`() {
        val url = "https://example.test/?q=;)"
        val bareAddress = "www.example.test/?q=;)"

        assertBbcode("[url=$url]$url[/url]", linkedFragment(url, url))
        assertBbcode(bareAddress, fragment(bareAddress))
        assertRefused(sourceFragment(link(url, url), PostInline.Text(":D")))
    }

    @Test
    fun `a retained link label still refuses standalone literal punctuation`() {
        assertRefused(sourceFragment(PostInline.Text("word"), link("https://example.test", ":D")))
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

        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(listOf(paragraph.subSequence(1, 4)), previewParser))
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
        val result = selectedPostBbcode(listOf(fragment(literal)), previewParser)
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
        val prose = "10:30:45 :unknown: :JAP: :orange"
        val raw = ":jap: :D ;)"
        assertBbcode(prose, fragment(prose))
        assertBbcode(
            "[fixed]$raw[/fixed]\n[cpp]$raw[/cpp]",
            fragment(raw, "/0", PostSelectionFrame("/0", PostSelectionTag.Fixed)),
            fragment(raw, "/1", PostSelectionFrame("/1", PostSelectionTag.Code)),
        )
    }

    @Test
    fun `empty selections are empty and foreign text is refused`() {
        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(emptyList(), previewParser))
        assertEquals(SelectedPostBbcode.Empty, selectedPostBbcode(listOf(fragment("\n  ")), previewParser))
        assertEquals(
            SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.MissingBlockProvenance),
            selectedPostBbcode(listOf(AnnotatedString("Foreign text")), previewParser),
        )
    }

    @Test
    fun `prose line endings can normalize but spaces inside a link remain linked`() {
        val target = "https://example.test"
        val paragraph = sourceFragment(
            PostInline.Text("\r\nBefore\r\n\r\n"), link(target, " a  b "), PostInline.Text("\rAfter\n"),
        )

        assertBbcode("\r\nBefore\r\n\r\n[url=$target] a  b [/url]\rAfter\n", paragraph)
    }

    @Test
    fun `the capture enforces the transport budget in UTF-8 bytes`() {
        val text = "é".repeat(QuoteBody.MAX_EXCERPT_BYTES / 2)

        assertBbcode(text, fragment(text))
        assertEquals(SelectedPostBbcode.TooLong, selectedPostBbcode(listOf(fragment(text + "é")), previewParser))
    }

    @Test
    fun `every successful excerpt of rich posts survives the editor preview`() {
        val outer = PostSelectionFrame("/q0", PostSelectionTag.Quote)
        val inner = PostSelectionFrame("/q0/q0", PostSelectionTag.Quote)
        val spoiler = PostSelectionFrame("/q0/q0/s0", PostSelectionTag.Spoiler)
        val nextSpoiler = PostSelectionFrame("/q0/q0/s1", PostSelectionTag.Spoiler)
        val linkedMedia = sourceFragment(
            PostInline.Link("https://example.test", listOf(PostInline.Text("lien "), builtinSmiley(":jap:"))),
            PostInline.InlineImage("https://example.test/photo.png", "A photo"),
            PostInline.Text("suite"),
            block = PostSelectionBlock("/q0/q0/s0/0", listOf(outer, inner, spoiler)),
        )
        val punctuationPost = punctuationPost()
        val posts = listOf(
            punctuationPost,
            listOf(
                linkedMedia,
                fragment("second", "/q0/q0/s1/0", outer, inner, nextSpoiler),
                fragment("  X", "/q0/1", outer, PostSelectionFrame("/q0/1", PostSelectionTag.Fixed)),
                fragment("val n = a[0]", "/2", PostSelectionFrame("/2", PostSelectionTag.Code)),
            ),
            listOf(
                fragment("Été [i] et prose"),
                linkedFragment("see https://example.test", "https://example.test"),
                fragment("  :jap: ", "/2", PostSelectionFrame("/2", PostSelectionTag.Fixed)),
            ),
        )
        val parser = BbcodeContentParser()
        var successes = 0
        var refusals = 0
        for (post in posts) {
            var retainedLink = false
            for (selection in subranges(post)) {
                when (val result = selectedPostBbcode(selection, previewParser)) {
                    is SelectedPostBbcode.Success -> {
                        assertPreview(selection, parser, result.bbcode)
                        successes++
                        retainedLink = retainedLink || "[url=" in result.bbcode
                    }
                    is SelectedPostBbcode.Refused -> {
                        assertTrue("Unexpected refusal for $selection: $result", post !== punctuationPost)
                        refusals++
                    }
                    else -> Unit
                }
            }
            assertTrue("Expected a retained link in $post", retainedLink)
        }
        assertTrue("Expected broad successful coverage, got $successes", successes > 1_000)
        assertTrue("Expected unsafe selections to be refused", refusals > 0)
    }

    private fun punctuationPost(): List<AnnotatedString> {
        val spoiler = PostSelectionFrame("/s0", PostSelectionTag.Spoiler)
        val linkedSmileys = buildList {
            punctuationSmileys.forEach { token ->
                add(builtinSmiley(token))
                add(PostInline.Text(" "))
            }
            add(builtinSmiley(":pfff:"))
        }
        return listOf(
            buildAnnotatedString {
                append("before")
                punctuationSmileys.forEach { appendPostSmiley(id = it, token = it) }
                append("after")
            }.withPostSelectionBlock(PostSelectionBlock("/0")),
            sourceFragment(
                PostInline.Link("https://example.test", linkedSmileys),
                block = PostSelectionBlock("/s0/0", listOf(spoiler)),
            ),
        )
    }

    private fun subranges(post: List<AnnotatedString>): Sequence<List<AnnotatedString>> = sequence {
        val positions = post.flatMapIndexed { index, text -> text.indices.map { index to it } }
        for ((start, from) in positions.withIndex()) {
            for (end in start..positions.lastIndex) {
                val (first, startOffset) = from
                val (last, endOffset) = positions[end]
                yield((first..last).map { index ->
                    val text = post[index]
                    text.subSequence(
                        if (index == first) startOffset else 0,
                        if (index == last) endOffset + 1 else text.length,
                    )
                })
            }
        }
    }

    private fun assertPreview(selection: List<AnnotatedString>, parser: BbcodeContentParser, bbcode: String) {
        val frames = mutableMapOf<PostSelectionFrame, Int>()
        val expected = selection.mapNotNull { fragment ->
            val text = fragment.withPostMediaResolved()
            if (text.isEmpty()) return@mapNotNull null
            val path = requireNotNull(fragment.postSelectionBlock()).frames.map {
                it.tag to frames.getOrPut(it) { frames.size }
            }
            text.previewLine(path)
        }
        val outer = parser.parse("[quotemsg=1,1,1]$bbcode[/quotemsg]").blocks.single() as PostBlock.Quote
        val actual = PreviewLines().read(outer.content.blocks)
        assertEquals(bbcode, expected.size, actual.size)
        expected.zip(actual).forEach { (selected, reparsed) ->
            val smileys = selected.smileys.filterNot { smiley ->
                smiley.item in punctuationSmileys && smiley !in reparsed.smileys &&
                    reparsed.text.substring(smiley.start, smiley.end) == smiley.item
            }
            // A misleading link can become plain text. Any retained link must keep its original target.
            val links = selected.links.zip(reparsed.links).map { (before, after) -> before.takeIf { after != null } }
            assertEquals(bbcode, selected.copy(links = links, smileys = smileys), reparsed)
        }
    }

    private class PreviewLines {
        private var nextFrame = 0

        fun read(
            blocks: List<PostBlock>,
            path: List<Pair<PostSelectionTag, Int>> = emptyList(),
        ): List<PreviewLine> = blocks.flatMap { block ->
            when (block) {
                is PostBlock.Paragraph -> {
                    val text = buildInlineText(block.inlines, TextLinkStyles(), imageAlt = "\uFFFC")
                    var offset = 0
                    text.text.lines().map { line ->
                        text.subSequence(offset, offset + line.length).previewLine(path).also {
                            offset += line.length + 1
                        }
                    }
                }
                is PostBlock.Quote -> read(block.content.blocks, path + (PostSelectionTag.Quote to nextFrame++))
                is PostBlock.Spoiler -> read(block.content.blocks, path + (PostSelectionTag.Spoiler to nextFrame++))
                is PostBlock.Fixed -> listOf(AnnotatedString(block.text).previewLine(
                    path + (PostSelectionTag.Fixed to nextFrame++),
                ))
                is PostBlock.CodeBlock -> listOf(AnnotatedString(block.text).previewLine(
                    path + (PostSelectionTag.Code to nextFrame++),
                ))
                is PostBlock.Image -> error("The selection introduced an image")
            }
        }
    }

    private fun fragment(text: String, path: String = "/0", vararg frames: PostSelectionFrame): AnnotatedString =
        AnnotatedString(text).withPostSelectionBlock(PostSelectionBlock(path, frames.toList()))

    private fun linkedFragment(label: String, target: String): AnnotatedString = sourceFragment(link(target, label))

    private fun link(target: String, label: String) = PostInline.Link(target, listOf(PostInline.Text(label)))

    private fun builtinSmiley(token: String) =
        PostInline.Smiley(SmileyKind.Builtin(token), "https://example.test/smiley.gif")

    private fun sourceFragment(
        vararg inlines: PostInline,
        block: PostSelectionBlock = PostSelectionBlock("/0"),
    ): AnnotatedString =
        buildInlineText(
            inlines.toList(), TextLinkStyles(), imageAlt = "Image", sourceInlineOffsets = IntArray(inlines.size),
        ).withPostSelectionBlock(block)

    private fun assertBbcode(expected: String, vararg fragments: AnnotatedString) {
        assertEquals(SelectedPostBbcode.Success(expected), selectedPostBbcode(fragments.toList(), previewParser))
    }

    private fun assertRefused(fragment: AnnotatedString, reason: Reason = Reason.AmbiguousLiteral) {
        assertEquals(
            fragment.text,
            SelectedPostBbcode.Refused(reason),
            selectedPostBbcode(listOf(fragment), previewParser),
        )
    }
}

private data class PreviewLine(
    val text: String,
    val path: List<Pair<PostSelectionTag, Int>>,
    val links: List<String?>,
    val smileys: List<AnnotatedString.Range<String>>,
)

private fun AnnotatedString.previewLine(path: List<Pair<PostSelectionTag, Int>>): PreviewLine = PreviewLine(
    text,
    path,
    indices.map { index -> (getLinkAnnotations(index, index + 1).singleOrNull()?.item as? LinkAnnotation.Url)?.url },
    postSmileys(),
)

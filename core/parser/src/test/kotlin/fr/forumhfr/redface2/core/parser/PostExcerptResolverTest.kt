package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptResult
import fr.forumhfr.redface2.core.model.write.PostExcerptResult.Reason
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection
import fr.forumhfr.redface2.core.parser.topic.ViewBbcodeParser
import org.junit.Assert.assertEquals
import org.junit.Test

class PostExcerptResolverTest {
    private val resolver = PostExcerptResolver()
    private val rich by lazy { pair(2808603, "rich") }

    @Test
    fun `partial nested styles retain their original nesting and color spelling`() {
        rich.assertEnriched("/0", "avec italique imbri", "[b]avec [i]italique imbri[/i][/b]")
        rich.assertEnriched("/0", "Bleu avec gras", "[#0000ff]Bleu avec [b]gras[/b][/#0000ff]")
        rich.assertEnriched("/0", "souligné, barré", "[u]souligné[/u], [strike]barré[/strike]")
    }

    @Test
    fun `images between selected texts retain the original image and link targets`() {
        val image = "https://rehost.diberie.com/Picture/Get/r/591697"
        val target = "https://rehost.diberie.com/Picture/Get/f/591697"
        rich.assertEnriched("/0", "seule : \uFFFC puis", "seule : [img]$image[/img] puis")
        rich.assertEnriched("/0", "liée : \uFFFC entre", "liée : [url=$target][img]$image[/img][/url] entre")
    }

    @Test
    fun `a block image requires surrounding text bounds`() {
        val image = "https://rehost.diberie.com/Picture/Get/r/591697"
        val source = "before\n[img]$image[/img]\nafter"
        val content = BbcodeContentParser().parse(source)
        val pair = Pairing(source, content)
        val before = pair.range("/0", "before")
        val after = pair.range("/2", "after")
        assertEquals(source, pair.resolve(before, after).enriched())
        assertEquals("before", pair.resolve(before).enriched())
    }

    @Test
    fun `gallery prose segments can bracket fully covered inline images`() {
        val image = "https://rehost.diberie.com/Picture/Get/r/591697"
        val tag = "[img]$image[/img]"
        val content = PostContent(listOf(PostBlock.Paragraph(listOf(
            PostInline.Text("left"),
            PostInline.LineBreak,
            PostInline.InlineImage(image, null),
            PostInline.LineBreak,
            PostInline.InlineImage(image, null),
            PostInline.LineBreak,
            PostInline.Text("right"),
        ))))
        val source = "left\n$tag\n$tag\nright"
        val pair = Pairing(source, content)
        val left = pair.range("/0", "left")
        val right = pair.range("/0", "right")
        val gallery = PostExcerptSelection(
            listOf(left, right),
            mediaGaps = listOf(PostExcerptRange("/0", left.endExclusive, right.start)),
        )
        assertEquals(source, resolver.resolve(source, content, gallery).enriched())
        assertEquals(fallback(Reason.UnprovedConstruction), pair.resolve(left, right))
    }

    @Test
    fun `the second identical styled occurrence is selected by its offset`() {
        val text = "gras répété"
        val selection = rich.range("/0", text, rich.text("/0").indexOf(text) + text.length)
        assertEquals("[b]gras répété[/b].", rich.resolve(selection.copy(endExclusive = selection.endExclusive + 1))
            .enriched())
    }

    @Test
    fun `an unanchored occurrence and an edited source fall back`() {
        assertEquals(fallback(Reason.AmbiguousAlignment), rich.resolve())
        val edited = rich.copy(source = rich.source.replaceFirst("gras répété", "ancien texte"))
        assertEquals(fallback(Reason.AmbiguousAlignment), edited.resolve(rich.range("/0", "Gras")))
    }

    @Test
    fun `the HFR short label maps to its full bare URL`() {
        rich.assertEnriched(
            "/0",
            "https://github.com/ForumHFR/redface [...] uthentifie",
            "https://github.com/ForumHFR/redface2/blob/main/docs/specs/protocol-hfr.md" +
                "#regle-critique-prefetch-non-authentifie",
        )
    }

    @Test
    fun `a fully selected titled link keeps its tag but a partial label loses the envelope`() {
        rich.assertEnriched("/0", "doc de Redface", "doc de Redface")
        rich.assertEnriched(
            "/0",
            "la doc de Redface 2",
            "[url=https://forumhfr.github.io/redface2/]la doc de Redface 2[/url]",
        )
    }

    @Test
    fun `short and personal smileys remain atomic`() {
        rich.assertEnriched("/0", ":D :o :jap: [:pierre_tramo]", ":D :o :jap: [:pierre_tramo]")
        rich.assertEnriched("/6", "[:bidoo-one kenobi:2]", "[:bidoo-one kenobi:2]")
        assertEquals(fallback(Reason.AmbiguousAlignment), rich.resolve(rich.range("/0", ":pierre")))
    }

    @Test
    fun `other builtin short smileys are atomic and a clipped token cannot be quoted`() {
        val source = "before ;) :p after"
        val displayed = PostContent(listOf(PostBlock.Paragraph(listOf(
            PostInline.Text("before "),
            PostInline.Smiley(SmileyKind.Builtin(";)"), ""),
            PostInline.Text(" "),
            PostInline.Smiley(SmileyKind.Builtin(":p"), ""),
            PostInline.Text(" after"),
        ))))
        val pair = Pairing(source, displayed)
        pair.assertEnriched("/0", ";) :p", ";) :p")
        assertEquals(fallback(Reason.AmbiguousAlignment), pair.resolve(pair.range("/0", ")")))
    }

    @Test
    fun `literal short smiley suffixes in paths and doubled punctuation can still be cut`() {
        val source = "path/:p (also ;;))"
        val pair = Pairing(source, BbcodeContentParser().parse(source))
        pair.assertEnriched("/0", "p (also ;", "p (also ;")
        pair.assertEnriched("/0", ";;)", ";;)")
    }

    @Test
    fun `raw frames retain their source spelling and indentation`() {
        rich.assertEnriched(
            "/4", "chasse \u00a0 \u00a0fixe\n\u00a0 indenté", "[fixed]chasse    fixe\n  indenté[/fixed]",
        )
        rich.assertEnriched("/5", "1 < 2 && 3 > 2", "[code]1 < 2 && 3 > 2[/code]")
    }

    @Test
    fun `the four raw spaces between chasse and fixe cannot produce a tagged excerpt`() {
        val range = rich.range("/4", " \u00a0 \u00a0")
        assertEquals(PostExcerptRange("/4", 16, 20), range)
        assertEquals(fallback(Reason.EmptySelection), rich.resolve(range))
    }

    @Test
    fun `a fully selected inline image can be quoted on its own`() {
        val image = "https://rehost.diberie.com/Picture/Get/r/591697"
        rich.assertEnriched("/0", "\uFFFC", "[img]$image[/img]")
    }

    @Test
    fun `entity decoding happens once and source prose keeps the authored spaces`() {
        rich.assertEnriched("/6", "& < > \" ' et espaces multiples", "& < > \" ' et    espaces    multiples")
    }

    @Test
    fun `a nested HFR quote keeps its opaque fields independently of the visible header`() {
        rich.assertEnriched(
            "/q1/0",
            "posté après",
            "[quotemsg=2808591,4735,1214571]posté après[/quotemsg]",
        )
        rich.assertEnriched("/q2/0", "du gras", "[quote][b]du gras[/b][/quote]")
    }

    @Test
    fun `missing text inside a spoiler cannot leak into an excerpt`() {
        val before = rich.range("/q2/0", "du gras.")
        val after = rich.range("/4", "Texte")
        assertEquals(fallback(Reason.UnprovedConstruction), rich.resolve(before, after))
    }

    @Test
    fun `an unproved construction only refuses a range that touches it`() {
        val source = "Outside [email=test@example.invalid]unsupported[/email] and [b]proved[/b]"
        val pair = Pairing(source, BbcodeContentParser().parse(source))
        pair.assertEnriched("/0", "proved", "[b]proved[/b]")
        assertEquals(fallback(Reason.UnprovedConstruction), pair.resolve(pair.range("/0", "unsupported")))
    }

    @Test
    fun `both DEV list captures preserve item markup and literal brackets or punctuation`() {
        val first = pair(2808604, "dev")
        val second = pair(2808605, "dev")
        first.assertEnriched("/1", "• « Favori sur le dernier", "[*]« Favori sur le dernier")
        first.assertEnriched("/2", "1. Catégorie Apple, appui long sur « [Topic Unique]",
            "[b]1.[/b] Catégorie Apple, appui long sur « [Topic Unique]")
        first.assertEnriched("/2", "message… »", "message… »")
        first.assertEnriched("/2", "menu « ⋯ »", "menu « ⋯ »")
        second.assertEnriched("/1", "menu ⋮ quand Android", "menu ⋮ quand Android")
        second.assertEnriched("/2", "2. Même chose", "[b]2.[/b] Même chose")
    }

    @Test
    fun `a selection across two lists requires the exact source gap and retains literal bullets`() {
        for (extra in 0..1) {
            val separator = "\n".repeat(1 + extra)
            val first = PostBlock.Paragraph(
                listOf(PostInline.Text("• one")) + List(extra) { PostInline.LineBreak },
                isBulletList = true,
            )
            val second = PostBlock.Paragraph(listOf(PostInline.Text("• two")), isBulletList = true)
            val pair = Pairing("[*]one${separator}[*]two", PostContent(listOf(first, second)))
            val start = pair.range("/0", "ne")
            val end = pair.range("/1", "• tw")
            assertEquals("ne${separator}[*]tw", pair.resolve(start, end).enriched())
            val edited = pair.copy(source = pair.source.replace(separator, "\n".repeat(2 - extra)))
            assertEquals(fallback(Reason.AmbiguousAlignment), edited.resolve(start, end))
        }
        val literal = "• plain text"
        val pair = Pairing(literal, PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text(literal))))))
        pair.assertEnriched("/0", literal, literal)
    }

    @Test
    fun `a literal bullet after a blank line cannot silently become an authored list item`() {
        val paragraph = PostBlock.Paragraph(listOf(
            PostInline.Text("A"), PostInline.LineBreak, PostInline.LineBreak, PostInline.Text("• B"),
        ))
        val pair = Pairing("A\n\n[*]B", PostContent(listOf(paragraph)))
        val range = pair.range("/0", "A\n\n• B")
        val mixed = pair.withTrailingList()
        val mismatch = fallback(Reason.RoundTripMismatch)
        assertEquals(mismatch, pair.resolve(range))
        assertEquals(mismatch, mixed.resolve(range))
        assertEquals(mismatch, mixed.resolve(range, mixed.range("/1", "• item")))
    }

    @Test
    fun `a typed bullet after a real list cannot become an authored list item`() {
        val list = PostBlock.Paragraph(listOf(PostInline.Text("• A"), PostInline.LineBreak), isBulletList = true)
        val typed = PostBlock.Paragraph(listOf(PostInline.Text("• B")))
        val pair = Pairing("[*]A\n\n[*]B", PostContent(listOf(list, typed)))
        val range = pair.range("/0", "• A")
        assertEquals(fallback(Reason.RoundTripMismatch), pair.resolve(range, pair.range("/1", "• B")))
        val second = typed.copy(isBulletList = true)
        val lists = pair.copy(displayed = PostContent(listOf(list, second)))
        assertEquals("[*]A\n\n[*]B", lists.resolve(range, lists.range("/1", "• B")).enriched())
    }

    @Test
    fun `linked images keep the legacy paragraph gap on either side even across a separate list`() {
        val target = "https://example.org/full"
        val image = "https://example.org/thumb.png"
        val linked = PostInline.Link(target, listOf(PostInline.InlineImage(image, null)))
        for (breaks in 3..4) {
            for ((left, right) in listOf(breaks to 1, 1 to breaks)) {
                val source = "before" + "\n".repeat(left) + "[url=$target][img]$image[/img][/url]" +
                    "\n".repeat(right) + "after"
                val paragraph = PostBlock.Paragraph(
                    listOf(PostInline.Text("before")) + List(left) { PostInline.LineBreak } + linked +
                        List(right) { PostInline.LineBreak } + PostInline.Text("after"),
                )
                val pair = Pairing(source, PostContent(listOf(paragraph)))
                val before = pair.range("/0", "before")
                val after = pair.range("/0", "after")
                val selection = PostExcerptSelection(
                    listOf(before, after),
                    mediaGaps = listOf(PostExcerptRange("/0", before.endExclusive, after.start)),
                )
                val mixed = pair.withTrailingList()
                val full = selection.copy(ranges = selection.ranges + mixed.range("/1", "• item"))
                assertEquals(source, resolver.resolve(source, pair.displayed, selection).enriched())
                assertEquals(source, resolver.resolve(mixed.source, mixed.displayed, selection).enriched())
                assertEquals(mixed.source, resolver.resolve(mixed.source, mixed.displayed, full).enriched())
            }
        }
    }

    private fun Pairing.withTrailingList(): Pairing {
        val first = displayed.blocks.single() as PostBlock.Paragraph
        val intro = first.copy(inlines = first.inlines + PostInline.LineBreak)
        val list = PostBlock.Paragraph(listOf(PostInline.Text("• item")), isBulletList = true)
        return Pairing("$source\n\n[*]item", PostContent(listOf(intro, list)))
    }

    @Test
    fun `marked boundaries reject a changed separator while old caches keep the DEV rules`() {
        val original = pair(2808604, "dev")
        val list = original.displayed.blocks[1] as PostBlock.Paragraph
        val before = original.range("/1", "message.")
        val after = original.range("/2", "À tester")
        val edited = original.copy(source = original.source.replaceFirst("message.\n\n[b]À", "message.\n[b]À"))
        assertEquals(fallback(Reason.AmbiguousAlignment), edited.resolve(before, after))
        val oldBlocks = original.displayed.blocks.toMutableList()
        oldBlocks[1] = list.copy(inlines = list.inlines.dropLast(1), isBulletList = false)
        val cached = original.copy(displayed = PostContent(oldBlocks))
        assertEquals("message.\n\n[b]À tester[/b]", cached.resolve(before, after).enriched())
    }

    @Test
    fun `favori DEV list separators cannot carry a foreign quote after an edit`() =
        assertForeignSeparatorRefused(2808604, "message.")

    @Test
    fun `quote toolbar DEV list separators cannot carry a foreign quote after an edit`() =
        assertForeignSeparatorRefused(2808605, "Traduire ».")

    @Test
    fun `unavailable source and an oversized UTF-8 excerpt are distinguishable`() {
        assertEquals(fallback(Reason.SourceUnavailable), resolver.resolve(
            null, rich.displayed, PostExcerptSelection(listOf(rich.range("/0", "Gras"))),
        ))
        val source = "é".repeat(8193)
        val pair = Pairing(source, BbcodeContentParser().parse(source))
        assertEquals(fallback(Reason.TooLarge), pair.resolve(pair.range("/0", source)))
    }

    @Test
    fun `a literal that consumes the closing quote tag fails the round trip`() {
        val source = "literal [url=unfinished"
        val pair = Pairing(source, BbcodeContentParser().parse(source))

        assertEquals(fallback(Reason.RoundTripMismatch), pair.resolve(pair.range("/0", source)))
    }

    private fun assertForeignSeparatorRefused(post: Int, endOfList: String) {
        val original = pair(post, "dev")
        val before = original.range("/1", endOfList)
        val after = original.range("/2", "À tester")
        assertEquals("$endOfList\n\n[b]À tester[/b]", original.resolve(before, after).enriched())
        val gap = "$endOfList\n\n[b]À tester"
        check(gap in original.source)
        val edited = original.copy(source = original.source.replaceFirst(
            gap, "$endOfList[quotemsg=2808591,4735,1214571]\n\n[/quotemsg][b]À tester",
        ))
        assertEquals(fallback(Reason.AmbiguousAlignment), edited.resolve(before, after))
    }

    private fun pair(post: Int, label: String): Pairing {
        val sourceName = if (label == "rich") label else post.toString()
        val source = ViewBbcodeParser().parse(fixture("viewbbcode_${sourceName}.html")) as ViewBbcodeParser.Result.Found
        val topic = TopicPageParser().parse(fixture("topic_viewbbcode_${label}.html"))
        assertEquals(119, topic.page)
        return Pairing(source.bbcode, topic.posts.single { it.numreponse == post }.content)
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/fixtures/$name")).readText()

    private fun fallback(reason: Reason) = PostExcerptResult.Fallback(reason)

    private fun PostExcerptResult.enriched(): String {
        check(this is PostExcerptResult.Enriched) { "Expected enrichment, got $this" }
        return excerpt.bbcode
    }

    private data class Pairing(val source: String, val displayed: PostContent) {
        fun text(path: String): String = displayed.text(path.removePrefix("/").split('/'))
        fun range(path: String, part: String, from: Int = 0): PostExcerptRange {
            val start = text(path).indexOf(part, from)
            check(start >= 0) { "Missing '$part' in $path" }
            return PostExcerptRange(path, start, start + part.length)
        }

        fun resolve(vararg ranges: PostExcerptRange): PostExcerptResult = PostExcerptResolver().resolve(
            source, displayed, PostExcerptSelection(ranges.toList()),
        )
    }

    private fun Pairing.assertEnriched(path: String, part: String, expected: String) {
        assertEquals(expected, resolve(range(path, part)).enriched())
    }
}

private fun PostContent.text(path: List<String>): String {
    val index = path.first().trimStart('q', 's').toInt()
    return when (val block = blocks[index]) {
        is PostBlock.Paragraph -> block.inlines.joinToString("") { it.text() }
        is PostBlock.Quote -> block.content.text(path.drop(1))
        is PostBlock.Spoiler -> block.content.text(path.drop(1))
        is PostBlock.Fixed -> block.text
        is PostBlock.CodeBlock -> block.text
        is PostBlock.Image -> error("A block image has no selectable text")
    }
}

private fun PostInline.text(): String = when (this) {
    is PostInline.Text -> value
    PostInline.LineBreak -> "\n"
    is PostInline.InlineImage -> "\uFFFC"
    is PostInline.Smiley -> when (val smiley = kind) {
        is SmileyKind.Builtin -> smiley.code
        is SmileyKind.Perso -> "[:${smiley.name}]"
    }
    else -> excerptChildren().joinToString("") { it.text() }
}

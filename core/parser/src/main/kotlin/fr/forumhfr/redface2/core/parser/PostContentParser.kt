package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.isCcImageUrl
import fr.forumhfr.redface2.core.parser.common.HfrSelectors
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

class PostContentParser {
    fun parse(contentElement: Element?): ParsedPostContent {
        if (contentElement == null) {
            return ParsedPostContent(
                quotedAuthors = emptyList(),
                ast = deletedFallbackAst(),
                signature = null,
            )
        }

        val sanitized = contentElement.clone().apply {
            select("${HfrSelectors.POST_EDITED}, ${HfrSelectors.POST_SIGNATURE}").remove()
        }

        val parsedBlocks = parseBlocks(sanitized.childNodes())
        val ast = if (parsedBlocks.isEmpty()) deletedFallbackAst() else PostContent(blocks = parsedBlocks)
        val quotedAuthors = collectQuotedAuthors(ast)

        return ParsedPostContent(
            quotedAuthors = quotedAuthors,
            ast = ast,
            signature = parseSignature(contentElement),
        )
    }

    /**
     * #330 — extracts the author signature trailer (`<span class="signature">`, a descendant of
     * the `div[id^=para]` content element, after the post body and any `div.edited` marker) into
     * the same AST as the body so it renders with the shared `PostRenderer`.
     *
     * HFR opens every signature span with a literal separator « --------------- » (a dashes-only
     * text node, then a `<br>`) before the author's real signature, and closes it with a trailing
     * `clear: both` spacer div. The spacer edge-trims away, but the dashes are a NON-blank text node
     * so [parseBlockRun]'s edge trim never drops them (they leaked as the first signature line, web
     * separator chrome the app must not show — XaaT). The leading separator node is therefore removed
     * explicitly before parsing; its following `<br>` then becomes a leading break and edge-trims
     * away too. A signature that is ONLY the separator + decoration yields no real block and is
     * reported as `null` — same "no noise" contract as a never-edited [editedAt].
     */
    private fun parseSignature(contentElement: Element): PostContent? {
        val span = contentElement.selectFirst(HfrSelectors.POST_SIGNATURE)?.clone() ?: return null
        // Match HFR's exact separator shape — a leading dashes-only text node IMMEDIATELY followed by
        // the `<br>` it always emits — before removing it. Requiring the `<br>` sibling keeps the
        // strip precise to the server chrome and guards a (hypothetical) real signature that merely
        // opens with dashes (Codex review): on raw HFR the user's content always sits AFTER this pair.
        (span.childNodes().firstOrNull() as? TextNode)
            ?.takeIf { it.wholeText.isHfrSignatureSeparator() && it.nextSibling().isLineBreakElement() }
            ?.remove()
        val blocks = parseBlocks(span.childNodes())
        return blocks.takeIf { it.isNotEmpty() }?.let { PostContent(blocks = it) }
    }

    /** HFR's server-inserted signature separator: a run of dashes only (after trimming whitespace). */
    private fun String.isHfrSignatureSeparator(): Boolean {
        val trimmed = trim { it.isWhitespace() || it == NBSP }
        return trimmed.length >= MIN_SIGNATURE_SEPARATOR_DASHES && trimmed.all { it == '-' }
    }

    private fun Node?.isLineBreakElement(): Boolean = (this as? Element)?.tagName() == "br"

    private fun deletedFallbackAst(): PostContent = PostContent(
        blocks = listOf(PostBlock.Paragraph(listOf(PostInline.Text(DELETED_PLACEHOLDER)))),
    )

    private fun parseBlocks(nodes: List<Node>): List<PostBlock> {
        val firstList = nodes.indexOfFirst { it.isBulletList() }
        if (firstList < 0) return parseBlockRun(nodes)

        val blocks = mutableListOf<PostBlock>()
        var start = 0
        for (index in firstList..nodes.size) {
            // Leave empty lists in the ordinary run. Null marks the end of the input.
            val items = nodes.getOrNull(index)?.bulletItems()
            if (items?.isEmpty() == true) continue
            val between = nodes.subList(start, index)
            val run = parseBlockRun(between)
            // A blank <p> between lists has no block of its own. Count it only once.
            if (run.firstOrNull() is PostBlock.Paragraph || (run.isEmpty() && items != null)) {
                blocks.appendBlankLines(between.listEdgeBlanks(leading = true))
            }
            blocks += run
            if (items != null) {
                if (run.lastOrNull() is PostBlock.Paragraph) {
                    blocks.appendBlankLines(between.listEdgeBlanks(leading = false))
                }
                blocks += PostBlock.Paragraph(items, isBulletList = true)
            }
            start = index + 1
        }
        return blocks
    }

    private fun Node.isBulletList(): Boolean = this is Element && tagName() == "ul"

    private fun Node.bulletItems(): List<PostInline> {
        if (!isBulletList()) return emptyList()
        return parseInline(this).dropWhile { it.isBlankOrBreak() }.dropLastWhile { it.isBlankOrBreak() }
    }

    // Keep the first character of each following selectable at offset zero (#381).
    private fun MutableList<PostBlock>.appendBlankLines(count: Int) {
        val previous = lastOrNull() as? PostBlock.Paragraph ?: return
        if (count > 0) {
            this[lastIndex] = previous.copy(inlines = previous.inlines + List(count) { PostInline.LineBreak })
        }
    }

    // #532 — orphan NBSPs and blank paragraphs occupy lines of their own. Only the final
    // break after text is already supplied by the list boundary.
    private fun List<Node>.listEdgeBlanks(leading: Boolean): Int {
        fun List<Node>.fromEdge() = if (leading) this else asReversed()
        fun extraBreaks(count: Int) = if (leading) count else (count - 1).coerceAtLeast(0)
        var blanks = 0
        var breaks = 0
        // Only empty lists remain between two boundaries. They take no room on the site.
        for (node in fromEdge().filterNot { it.isBulletList() }) {
            when {
                node.isLineBreakElement() -> breaks++
                node is TextNode && node.wholeText.isBlank() -> blanks += orphanNbspCount(node)
                node is Element && node.tagName() == "p" -> {
                    val body = node.childNodes().fromEdge()
                    val edge = body.takeWhile { it.isBlankOrBreak() }
                    val count = edge.count { it.isLineBreakElement() }
                    if (edge.size < body.size) return blanks + breaks + extraBreaks(count)
                    blanks += body.blankParagraphLines()
                }
                else -> break
            }
        }
        return blanks + extraBreaks(breaks)
    }

    // An empty <p> has no height on the site. A break or an NBSP gives it a line.
    private fun List<Node>.blankParagraphLines(): Int {
        val spaces = sumOf { (it as? TextNode)?.let(::orphanNbspCount) ?: 0 }
        return count { it.isLineBreakElement() }.coerceAtLeast(spaces.coerceAtMost(1))
    }

    private fun Node.isBlankOrBreak(): Boolean = isLineBreakElement() || (this is TextNode && wholeText.isBlank())

    @Suppress("CyclomaticComplexMethod")
    private fun parseBlockRun(nodes: List<Node>): List<PostBlock> {
        val blocks = mutableListOf<PostBlock>()
        val paragraph = mutableListOf<PostInline>()

        // #466 (Codex review) — true ONLY while [paragraph]'s tail is the inline body of a CLOSED
        // inline-only <p> with nothing appended after it, kept buffered so a FOLLOWING <p> can still
        // merge with it. Any other sibling closes the merge window: an inline node or a
        // block flushes the buffered <p> as its own paragraph (the sibling is not appended to it),
        // and a top-level <br> appends its LineBreak but clears this flag (the extended buffer is no
        // longer a pristine <p> body, so the next <p> must not merge with it).
        var pendingParagraph = false

        fun flushParagraph() {
            // #333 — trim breaks and blank fragments at the paragraph EDGES only: breaks adjacent
            // to a block boundary (quote, image, end of post) duplicate the renderer's inter-block
            // spacing, but INTERIOR breaks are the author's literal line structure — including
            // consecutive ones, i.e. deliberate empty lines — and must survive verbatim.
            val cleaned = collapseInlines(paragraph)
                .dropWhile { it.isBlankOrBreak() }
                .dropLastWhile { it.isBlankOrBreak() }
            if (cleaned.any { it.isNonBlank() }) {
                blocks += PostBlock.Paragraph(cleaned)
            }
            paragraph.clear()
            pendingParagraph = false
        }

        // #466/#532 — count of orphan `&nbsp;` (U+00A0) carried by the last top-level
        // whitespace-only text node, kept pending until we know what follows it. Live captures for
        // #532 establish that EVERY `&nbsp;` between two sibling <p> represents one visible blank
        // line; a leading <br> in the following <p> represents one more. See
        // `parseParagraphContainer` for the AST newline conversion.
        var pendingNbsp = 0

        nodes.forEach { node ->
            when (classifyNode(node)) {
                NodeKind.IGNORE -> Unit
                // #333/#280 — a top-level <br> used to FLUSH the paragraph, so every authored
                // line became its own Paragraph block: blank lines (the `<br><br>` HFR emits for
                // an empty line) collapsed into a single dropped-empty-paragraph (#333) and the
                // renderer's 8dp inter-block gap replaced the natural line height between every
                // line (#280). A top-level break is now an inline LineBreak INSIDE the running
                // paragraph — web parity: N consecutive breaks render N newlines.
                NodeKind.LINE_BREAK -> {
                    paragraph += PostInline.LineBreak
                    pendingNbsp = 0
                    // A top-level <br> appended after a buffered closed <p> EXTENDS the running
                    // paragraph, so the buffer is no longer a pristine inline-only <p> body: a
                    // FOLLOWING <p> must NOT merge with it (`<p>A</p><br>&nbsp;&nbsp;<p>B</p>` stays
                    // two blocks, matching legacy — the break is a non-<p> sibling that closes the
                    // merge window, #466 Codex review). The break itself stays for web parity (#280).
                    pendingParagraph = false
                }

                NodeKind.QUOTE -> {
                    flushParagraph()
                    pendingNbsp = 0
                    parseQuote(node as Element)?.let(blocks::add)
                }

                NodeKind.SPOILER -> {
                    flushParagraph()
                    pendingNbsp = 0
                    parseSpoiler(node as Element)?.let(blocks::add)
                }

                NodeKind.IMAGE_BLOCK -> {
                    flushParagraph()
                    pendingNbsp = 0
                    parseImageBlock(node as Element)?.let(blocks::add)
                }

                NodeKind.FIXED_BLOCK -> {
                    flushParagraph()
                    pendingNbsp = 0
                    parseFixedBlock(node as Element)?.let(blocks::add)
                }

                NodeKind.CODE_BLOCK -> {
                    flushParagraph()
                    pendingNbsp = 0
                    parseCodeBlock(node as Element)?.let(blocks::add)
                }

                NodeKind.BLANK_TEXT -> pendingNbsp = orphanNbspCount(node as TextNode)

                NodeKind.INLINE -> {
                    if (pendingParagraph) {
                        // Only two sibling <p> bodies can merge across this separator (#466).
                        flushParagraph()
                        pendingNbsp = 0
                    } else if (pendingNbsp > 0) {
                        // A pending `&nbsp;` between two plain inline siblings is genuine word spacing,
                        // not a paragraph separator: keep it so `<a>one</a>&nbsp;<a>two</a>` reads
                        // "one two", not "onetwo" (#466 Codex review).
                        paragraph += PostInline.Text(" ")
                        pendingNbsp = 0
                    }
                    paragraph += parseInline(node)
                }

                NodeKind.PARAGRAPH_CONTAINER -> {
                    pendingParagraph = parseParagraphContainer(
                        element = node as Element,
                        blocks = blocks,
                        paragraph = paragraph,
                        pendingNbsp = pendingNbsp,
                        pendingParagraph = pendingParagraph,
                        flushParagraph = ::flushParagraph,
                    )
                    pendingNbsp = 0
                }
            }
        }

        flushParagraph()
        return blocks
    }

    /**
     * #466/#532 — folds the orphan `&nbsp;` run separating two `<p>` into rendered empty lines.
     *
     * Live HFR captures for #532 establish the server contract: every orphan `&nbsp;` between two
     * sibling `<p>` is one visible blank line, and a `<br>` at the very start of the following `<p>`
     * adds one more. Compose renders N [PostInline.LineBreak] nodes between non-empty text lines as
     * N - 1 empty typographic lines, so the AST needs one boundary break in addition to the visible
     * blank-line count.
     *
     * An inline-only `<p>` (HFR never nests a block table/container directly inside a `<p>`,
     * verified across the fixtures) is accumulated into the running paragraph buffer rather than
     * sub-parsed, so the NEXT `<p>` can decide to merge with it:
     *  - when at least one `&nbsp;` is pending and the running paragraph already holds real content,
     *    the two `<p>` bodies are kept in ONE paragraph. The separator contributes
     *    `pendingNbsp + 1` LineBreaks, plus one if the next `<p>` starts with `<br>`.
     *  - otherwise (no `&nbsp;`, or an empty running paragraph) the running paragraph is flushed
     *    first, so unrelated paragraphs stay distinct blocks.
     *
     * A `<p>` that does carry a nested block keeps the legacy path: flush, then sub-parse so the
     * inner block surfaces.
     */
    @Suppress("LongParameterList") // shares parseBlockRun's mutable state (blocks/paragraph) + the merge
    // inputs (pendingNbsp/pendingParagraph) and its flush closure; a wrapper object would only hide it.
    private fun parseParagraphContainer(
        element: Element,
        blocks: MutableList<PostBlock>,
        paragraph: MutableList<PostInline>,
        pendingNbsp: Int,
        pendingParagraph: Boolean,
        flushParagraph: () -> Unit,
    ): Boolean {
        val children = element.childNodes()
        if (children.any { isBlockNode(it) }) {
            // Legacy path: a <p> carrying a nested block is flushed + sub-parsed, leaving nothing
            // buffered to merge with — return false so the caller does not treat it as a pending <p>.
            flushParagraph()
            blocks += parseBlocks(children)
            return false
        }
        // Only fold the `&nbsp;` separator into empty lines when the buffer is genuinely the body of
        // a PREVIOUS inline-only <p> ([pendingParagraph]) — NOT arbitrary buffered inline content.
        // `<strong>A</strong>&nbsp;&nbsp;<p>B</p>` must stay two blocks, not merge (#466 Codex review).
        val mergeable = pendingNbsp > 0 && pendingParagraph && paragraph.any { it.isNonBlank() }
        if (mergeable) {
            // #466 (Codex review) — drop a trailing border <br> on the first paragraph so its edge
            // break does not pile onto the separator breaks below (the legacy sub-parse edge-trimmed
            // it via flushParagraph). Only the separator + the paragraphs' INTERIOR breaks remain.
            while (paragraph.isNotEmpty() && paragraph.last().isBlankOrBreak()) {
                paragraph.removeAt(paragraph.lastIndex)
            }
            val leadingParagraphBreak = children.firstOrNull().isLineBreakElement()
            val separatorBreakCount = pendingNbsp + 1 + if (leadingParagraphBreak) 1 else 0
            repeat(separatorBreakCount) { paragraph += PostInline.LineBreak }
        } else {
            // Close the previous paragraph as its own block, then accumulate this <p>'s inline
            // content into the now-empty buffer so a following <p> can still merge with it (#466).
            flushParagraph()
        }
        // Accumulate the <p> body inline, honouring the same per-node classification as the block
        // path: a nested <br> stays a LineBreak and an ignored node (e.g. a `clear: both` spacer
        // div) is dropped. EDGE-trim leading/trailing breaks (#466 Codex review): a leading <br> is
        // represented exactly once in separatorBreakCount when paragraphs merge, while unrelated
        // paragraph edges keep the legacy trim. Only INTERIOR breaks remain in the parsed body.
        val merged = buildList {
            children.forEach { child ->
                when (classifyNode(child)) {
                    NodeKind.IGNORE -> Unit
                    NodeKind.LINE_BREAK -> add(PostInline.LineBreak)
                    else -> addAll(parseInline(child))
                }
            }
        }.dropWhile { it.isBlankOrBreak() }.dropLastWhile { it.isBlankOrBreak() }
        paragraph += merged
        // The buffer now holds this inline-only <p>'s body: a following <p> may still merge with it,
        // so report it as pending (the caller closes it if the next sibling is not a <p>).
        return true
    }

    /** #466 — a top-level text node made solely of whitespace carries its U+00A0 (`&nbsp;`) count. */
    private fun orphanNbspCount(node: TextNode): Int =
        node.wholeText.count { it == NBSP }

    /** #466 — true when [node] would be parsed as a block (so a `<p>` wrapping it can't be merged). */
    private fun isBlockNode(node: Node): Boolean = when (classifyNode(node)) {
        NodeKind.QUOTE, NodeKind.SPOILER, NodeKind.IMAGE_BLOCK,
        NodeKind.FIXED_BLOCK, NodeKind.CODE_BLOCK, NodeKind.PARAGRAPH_CONTAINER -> true

        else -> false
    }

    private fun classifyNode(node: Node): NodeKind {
        val element = (node as? Element) ?: return classifyNonElement(node)
        return when (element.tagName()) {
            "br" -> NodeKind.LINE_BREAK
            "div" -> classifyDiv(element)
            "p" -> NodeKind.PARAGRAPH_CONTAINER
            "img" -> if (isStandaloneImage(element)) NodeKind.IMAGE_BLOCK else NodeKind.INLINE
            // HFR emits [fixed] / [code] as <table> children direct of <div id="paraN">, with no
            // wrapping <div class="container"> like quotes have. The classifyDiv path therefore
            // never sees them; recognising them at the top level here is what keeps the body
            // out of the surrounding paragraph (see classifyTable for the per-class dispatch).
            "table" -> classifyTable(element)
            else -> NodeKind.INLINE
        }
    }

    private fun classifyNonElement(node: Node): NodeKind = when {
        node !is TextNode -> NodeKind.IGNORE
        // #466/#532 — a whitespace-only text node carrying at least one `&nbsp;` (U+00A0) can be
        // HFR's compressed inter-paragraph empty-line run. It is BLANK_TEXT so parseBlockRun can defer
        // the decision until it sees the following node. A whitespace text node WITHOUT `&nbsp;`
        // stays INLINE: it is genuine word spacing inside a paragraph and must survive between two
        // text runs.
        node.wholeText.isBlank() && node.wholeText.any { it == NBSP } -> NodeKind.BLANK_TEXT
        else -> NodeKind.INLINE
    }

    private fun classifyDiv(element: Element): NodeKind {
        // HFR renders [quotemsg=...] as <table class="citation"> (with author anchor) and a bare
        // [quote] as <table class="quote"> — both map to the same Quote block. Logged-in users whose
        // profile uses the classic citation style get the "old"-prefixed classes instead:
        // <table class="oldcitation"> for [quotemsg] and <table class="oldquote"> for a bare [quote]
        // — same structure, different class. All four must be recognised or the quote is swallowed
        // and rendered as plain text (real bug on the logged-in vélo topic, page 8270, post 74749781).
        // [fixed] / [code] usually surface as <table> children direct of <div id="paraN"> (handled
        // by classifyTable) ; matching them here is defensive wrapper support, pinned by synthetic
        // tests.
        //
        // These block tables NEST (#393 : a quote whose quoted content embeds a [spoiler] ; the
        // inverse spoiler-around-quote is real too, cf. CitationIndex), and selectFirst matches
        // descendants — so a static branch order would mis-classify whichever nesting it tests
        // first. The OUTERMOST block table decides : selectFirst over the combined selector
        // returns the first match in document order, and an ancestor always precedes its
        // descendants there.
        val blockTable = element.selectFirst(
            "table.spoiler, table.citation, table.oldcitation, table.quote, table.oldquote, table.fixed, table.code",
        )
        return when {
            blockTable != null -> classifyTable(blockTable)
            element.attr("style").contains("clear: both") -> NodeKind.IGNORE
            else -> NodeKind.PARAGRAPH_CONTAINER
        }
    }

    private fun classifyTable(element: Element): NodeKind = when {
        element.hasClass("spoiler") -> NodeKind.SPOILER
        element.hasClass("citation") || element.hasClass("oldcitation") ||
            element.hasClass("quote") || element.hasClass("oldquote") -> NodeKind.QUOTE
        element.hasClass("fixed") -> NodeKind.FIXED_BLOCK
        element.hasClass("code") -> NodeKind.CODE_BLOCK
        else -> NodeKind.INLINE
    }

    private fun isStandaloneImage(element: Element): Boolean {
        val parent = element.parent()
        return parseSmiley(element) == null && !isCcImageUrl(element.attr("src")) && parent != null &&
            parent.childNodes().none { sibling -> sibling !== element && isContentSibling(sibling) }
    }

    private fun isContentSibling(node: Node): Boolean = when (node) {
        is TextNode -> node.text().isNotBlank()
        is Element -> true
        else -> false
    }

    private fun parseQuote(element: Element): PostBlock.Quote? {
        val table = resolveTable(element, "table.citation, table.oldcitation, table.quote, table.oldquote")
        val cell = table?.selectFirst("td")?.clone()
        if (table == null || cell == null) return null

        val authorAnchor = table.selectFirst(HfrSelectors.POST_CITATION_AUTHOR)
        // <table class="quote"> / <table class="oldquote"> (a bare [quote]) has no a.Topic, so
        // author/page/numreponse stay null. The "Citation :" <b class="s1"> label is removed below.
        val author = authorAnchor
            ?.text()
            ?.substringBefore(" a écrit")
            ?.trim()
            ?.takeIf(String::isNotEmpty)

        // Anonymous pages use a static permalink, while authenticated pages use forum2.php with
        // the page in the query string. In both forms the fragment is the cited post target.
        val match = authorAnchor?.attr("href")?.let { href ->
            CITATION_HREF_REGEX.find(href) ?: DYNAMIC_CITATION_HREF_REGEX.find(href)
        }
        val page = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        val numreponse = match?.groupValues?.getOrNull(2)?.toIntOrNull()

        cell.children()
            .firstOrNull { it.tagName() == "b" && it.hasClass("s1") }
            ?.remove()
        while (cell.children().firstOrNull()?.tagName() == "br") {
            cell.children().firstOrNull()?.remove()
        }

        return PostBlock.Quote(
            author = author,
            numreponse = numreponse,
            page = page,
            content = PostContent(parseBlocks(cell.childNodes())),
        )
    }

    private fun parseSpoiler(element: Element): PostBlock.Spoiler? {
        val table = resolveTable(element, "table.spoiler")
        val cell = table?.selectFirst("td")?.clone()
        if (table == null || cell == null) return null

        // Header is <b class="s1Topic">Spoiler :</b> — keep the label without the trailing colon
        // so the renderer can format it consistently.
        val labelElement = cell.selectFirst("b.s1Topic")
        val label = labelElement
            ?.text()
            ?.removeSuffix(":")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
        labelElement?.remove()
        while (cell.children().firstOrNull()?.tagName() == "br") {
            cell.children().firstOrNull()?.remove()
        }

        // The hidden body is wrapped in <div class="Topic masque"> — unwrap it before recursing
        // so paragraphs/inlines surface at the top level of the Spoiler content.
        val masque = cell.selectFirst("div.Topic.masque")
        val source = masque ?: cell
        return PostBlock.Spoiler(
            label = label,
            content = PostContent(parseBlocks(source.childNodes())),
        )
    }

    private fun parseImageBlock(element: Element): PostBlock.Image? {
        val url = sanitizeImageHref(element.attr("src")) ?: return null
        val description = element.attr("alt").ifBlank { element.attr("title") }.takeIf(String::isNotBlank)
        return PostBlock.Image(url = url, description = description)
    }

    private fun parseFixedBlock(element: Element): PostBlock.Fixed? {
        val cell = resolveTable(element, "table.fixed")?.selectFirst("td")?.clone() ?: return null
        // Defensive: HFR currently renders [fixed] without the "Code :" label, but if a future
        // skin re-uses <b class="s1"> as a header here, drop it the same way parseCodeBlock does.
        cell.select("b.s1").remove()
        val text = extractCellText(cell)
        return text.takeIf(String::isNotBlank)?.let { PostBlock.Fixed(it) }
    }

    private fun parseCodeBlock(element: Element): PostBlock.CodeBlock? {
        val cell = resolveTable(element, "table.code")?.selectFirst("td")?.clone() ?: return null
        cell.select("b.s1").remove()

        // [code lang] renders the body inside <pre class="<lang>"> (e.g. <pre class="cpp">). The
        // language hint sits on that element. Plain [code] uses <ol class="olcode"> directly under
        // the <td> with no <pre>, hence language stays null.
        val pre = cell.selectFirst("pre")
        val language = pre?.classNames()?.firstOrNull()?.takeIf(String::isNotBlank)

        // Both shapes ultimately wrap each source line in an <li>:
        //   - plain:    <ol class="olcode"><li>line</li>...</ol>
        //   - colored:  <pre class="cpp"><ol><li class="li1"><div class="de1">line</div></li>...</ol></pre>
        // Joining li.wholeText() with \n flattens the syntax-highlight spans (kw3/me1/st0/de1)
        // into raw source text — Phase 1 contract per issue #79; coloration is Phase 2 work.
        val items = cell.select("li")
        val text = if (items.isNotEmpty()) {
            items.joinToString("\n") { extractCellText(it) }
        } else {
            extractCellText(cell)
        }
        return text.takeIf(String::isNotBlank)
            ?.let { PostBlock.CodeBlock(text = it, language = language) }
    }

    /**
     * Extracts the visible source text from a `[fixed]` / `[code]` table cell. The clone is
     * mutated in place:
     *   - each `<br>` becomes a literal newline so single-line authoring survives ;
     *   - each `<p>` is suffixed with a newline so a multi-paragraph `[fixed]` body keeps its
     *     paragraph separations — `wholeText()` does not insert whitespace between sibling block
     *     elements, so `<p>A</p><p>B</p>` would otherwise collapse into `AB` ;
     * then `wholeText()` walks the DOM preserving whitespace so indentation inside `<pre>` stays
     * intact (unlike `text()`, which collapses runs of whitespace to a single space). Only empty
     * boundary lines injected by the HTML structure are trimmed; leading spaces on real content
     * lines are part of the `[fixed]` / `[code]` contract and must survive.
     */
    private fun extractCellText(element: Element): String {
        element.select("br").forEach { it.replaceWith(TextNode("\n")) }
        element.select("p").forEach { it.appendChild(TextNode("\n")) }
        return element.wholeText().trimStructuralBlankLines()
    }

    private fun String.trimStructuralBlankLines(): String {
        val lines = replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val firstContentLine = lines.indexOfFirst { it.isNotBlank() }
        if (firstContentLine == -1) return ""
        val lastContentLine = lines.indexOfLast { it.isNotBlank() }
        return lines.subList(firstContentLine, lastContentLine + 1).joinToString("\n")
    }

    /**
     * HFR can emit the same semantic block in two shapes:
     *   - `<div class="container"><table class="<kind>">...</table></div>` (typical for quotes)
     *   - `<table class="<kind>">...</table>` direct child of `<div id="paraN">` (typical for
     *     `[fixed]` / `[code]`).
     * The classifier dispatches both shapes to the same parse method; this helper resolves the
     * table element regardless of whether [element] is the wrapping div or the table itself.
     */
    private fun resolveTable(element: Element, selector: String): Element? =
        if (element.tagName() == "table") element else element.selectFirst(selector)

    private fun parseInline(node: Node): List<PostInline> = when (node) {
        is TextNode -> listOfNotNull(normalizeText(node.text())?.let(PostInline::Text))
        is Element -> parseInlineElement(node)
        else -> emptyList()
    }

    @Suppress("CyclomaticComplexMethod")
    private fun parseInlineElement(element: Element): List<PostInline> = when (element.tagName()) {
        // Every <br> is an intra-paragraph LineBreak (#333/#280):
        //   - top-level <br> joins the running paragraph in parseBlockRun (it used to FLUSH it,
        //     which split each authored line into its own block — see the comment there).
        //   - <br> nested inside any inline parent (<strong>, <a>, <span>, <font>, …) keeps
        //     the author's intra-paragraph break as an explicit LineBreak so the renderer
        //     does not silently merge the two text runs.
        "br" -> listOf(PostInline.LineBreak)
        "b", "strong" -> listOf(PostInline.Strong(parseInlineChildren(element)))
        "i", "em" -> listOf(PostInline.Emphasis(parseInlineChildren(element)))
        "u" -> listOf(PostInline.Underline(parseInlineChildren(element)))
        "s", "strike" -> listOf(PostInline.Strike(parseInlineChildren(element)))
        "a" -> parseAnchor(element)
        "img" -> parseImageInline(element)
        "font" -> parseFont(element)
        "span" -> parseSpan(element)
        // HFR's [*] items are <ul><li> in topic_page_multipage.html:161 onwards.
        // Keep the existing paragraph AST and give reading the same bullet/line structure as preview.
        "ul" -> parseInlineChildren(element) + PostInline.LineBreak
        "li" -> if (element.parent()?.tagName() == "ul") {
            listOf(PostInline.LineBreak, PostInline.Text("• ")) + parseInlineChildren(element)
        } else parseInlineChildren(element)
        else -> parseInlineChildren(element)
    }

    private fun parseInlineChildren(element: Element): List<PostInline> {
        val out = mutableListOf<PostInline>()
        element.childNodes().forEach { child -> out += parseInline(child) }
        return collapseInlines(out)
    }

    private fun parseAnchor(element: Element): List<PostInline> {
        val href = sanitizeLinkHref(element.attr("href"))
        val children = parseInlineChildren(element)
        return if (href == null) children else listOf(PostInline.Link(href, children))
    }

    private fun parseImageInline(element: Element): List<PostInline> {
        val smiley = parseSmiley(element)
        val src = sanitizeImageHref(element.attr("src"))
        val description = element.attr("alt").ifBlank { element.attr("title") }.takeIf(String::isNotBlank)
        return when {
            smiley != null -> listOf(smiley)
            src == null -> emptyList()
            else -> listOf(PostInline.InlineImage(url = src, description = description))
        }
    }

    private fun parseSmiley(element: Element): PostInline.Smiley? {
        if (element.tagName() != "img") return null
        // HFR keeps `title` canonical-cased (e.g. ":D") while `alt` can drift to lowercase
        // (`:d`) on legacy posts. Pick title first so :D and :d don't end up as two distinct
        // builtin tokens for the same emoticon.
        val title = element.attr("title").trim()
        val alt = element.attr("alt").trim()
        val token = title.ifBlank { alt }
        val imageUrl = sanitizeImageHref(element.attr("src"))
        return when {
            token.isEmpty() -> null
            PERSO_SMILEY_REGEX.matches(token) -> {
                // token = "[:name]" → strip "[:" prefix and trailing "]"
                val name = token.substring(2, token.length - 1)
                PostInline.Smiley(SmileyKind.Perso(name), imageUrl)
            }

            BUILTIN_SMILEY_REGEX.matches(token) -> {
                // The BBCode token is the canonical identity (`:)`, `;)`, `:jap:`, `:??:` …);
                // stripping the colons would collapse `:)` and `;)` to the same `)`.
                PostInline.Smiley(SmileyKind.Builtin(token), imageUrl)
            }

            else -> null
        }
    }

    private fun parseFont(element: Element): List<PostInline> {
        val color = element.attr("color").trim().takeIf(String::isNotEmpty)
        val normalized = normalizeColorHex(color)
        val children = parseInlineChildren(element)
        return if (normalized == null) children else listOf(PostInline.Color(normalized, children))
    }

    private fun parseSpan(element: Element): List<PostInline> {
        val children = parseInlineChildren(element)
        // HFR renders [u]...[/u] as <span class="u">…</span>. Without this branch the underline
        // semantics would be silently dropped (parseSpan only knew about color styles).
        if (element.hasClass("u")) {
            return listOf(PostInline.Underline(children))
        }
        val style = element.attr("style")
        val color = STYLE_COLOR_REGEX.find(style)?.groupValues?.getOrNull(1)?.trim()
        val normalized = normalizeColorHex(color)
        return if (normalized == null) children else listOf(PostInline.Color(normalized, children))
    }

    private fun normalizeColorHex(raw: String?): String? {
        if (raw == null) return null
        val hex = raw.trim().removePrefix("#")
        return when (hex.length) {
            6, 8 -> if (hex.matches(HEX_REGEX)) "#${hex.uppercase()}" else null
            3 -> {
                val expanded = hex.toCharArray().joinToString("") { "$it$it" }
                if (expanded.matches(HEX_REGEX)) "#${expanded.uppercase()}" else null
            }

            else -> null
        }
    }

    private fun normalizeText(text: String): String? {
        val normalized = text
            .replace(' ', ' ')
            .replace(WHITESPACE_REGEX, " ")
        return normalized.takeIf(String::isNotEmpty)
    }

    private fun collapseInlines(inlines: List<PostInline>): List<PostInline> {
        if (inlines.isEmpty()) return inlines
        val out = mutableListOf<PostInline>()
        inlines.forEach { current ->
            val previous = out.lastOrNull()
            if (previous is PostInline.Text && current is PostInline.Text) {
                out[out.lastIndex] = PostInline.Text(previous.value + current.value)
            } else {
                out += current
            }
        }
        return out
            .map(::normalizeEdge)
            .filterNot { it is PostInline.Text && it.value.isEmpty() }
    }

    private fun normalizeEdge(inline: PostInline): PostInline = when (inline) {
        is PostInline.Text -> PostInline.Text(inline.value.replace(WHITESPACE_REGEX, " "))
        else -> inline
    }

    private fun PostInline.isNonBlank(): Boolean = when (this) {
        is PostInline.Text -> value.isNotBlank()
        else -> true
    }

    /** #333 — edge-trim predicate for [parseBlockRun]: breaks and whitespace-only fragments. */
    private fun PostInline.isBlankOrBreak(): Boolean = when (this) {
        PostInline.LineBreak -> true
        is PostInline.Text -> value.isBlank()
        else -> false
    }

    private fun collectQuotedAuthors(content: PostContent): List<String> {
        val out = mutableListOf<String>()
        fun walk(blocks: List<PostBlock>) {
            blocks.forEach { block ->
                when (block) {
                    is PostBlock.Quote -> {
                        block.author?.takeIf(String::isNotEmpty)?.let(out::add)
                        walk(block.content.blocks)
                    }

                    is PostBlock.Spoiler -> walk(block.content.blocks)
                    else -> Unit
                }
            }
        }
        walk(content.blocks)
        return out.distinct()
    }

    private enum class NodeKind {
        IGNORE,
        LINE_BREAK,
        QUOTE,
        SPOILER,
        IMAGE_BLOCK,
        FIXED_BLOCK,
        CODE_BLOCK,
        INLINE,

        /** #466 — a whitespace-only orphan text node carrying `&nbsp;` separators. */
        BLANK_TEXT,
        PARAGRAPH_CONTAINER,
    }

    private companion object {
        const val DELETED_PLACEHOLDER = "[Message supprimé]"

        // #466 — non-breaking space (U+00A0). HFR encodes inter-paragraph blank lines as runs of
        // `&nbsp;` between sibling <p>; Jsoup keeps them as this literal char until normalizeText.
        const val NBSP = '\u00A0'

        // #330 follow-up \u2014 minimum dashes for a text node to count as HFR's signature separator
        // \u00AB --------------- \u00BB (server-inserted before every signature). 3+ avoids treating a stray
        // \u00AB -- \u00BB in real signature content as the separator.
        const val MIN_SIGNATURE_SEPARATOR_DASHES = 3

        val WHITESPACE_REGEX = Regex("\\s+")
        val HEX_REGEX = Regex("[0-9a-fA-F]+")
        val STYLE_COLOR_REGEX = Regex("""color\s*:\s*(#?[0-9a-fA-F]{3,8})""")

        // HFR builtin smileys (~25 tokens) appear as alt="<token>" in the rendered HTML.
        // Two shapes coexist:
        //   - emoticons starting with `:` or `;` (`:)`, `;)`, `:D`, `:/`, `:o`)
        //   - named codes wrapped in colons (`:jap:`, `:lol:`, `:spamafote:`, `:??:`)
        // The character set covers the punctuation actually observed in the fixtures.
        val BUILTIN_SMILEY_REGEX = Regex("""^[:;][\w)(/?;\-']{1,15}:?$""")

        // HFR custom smileys are wrapped as alt="[:name]" — name may contain spaces and punctuation.
        val PERSO_SMILEY_REGEX = Regex("""^\[:[^]]+]$""")

        // Static citation permalink: .../sujet_<topicPost>_<page>.htm#t<numreponse>
        val CITATION_HREF_REGEX = Regex("""sujet_\d+_(\d+)\.htm#t(\d+)""")

        // Authenticated citation href, shared by topics and private-message threads. The query's
        // numreponse is not the target on every surface (topics can serve 0), so group 2 reads the
        // authoritative in-document target from the fragment instead.
        val DYNAMIC_CITATION_HREF_REGEX = Regex(
            """(?:^|/)forum2\.php\?(?:[^#&]+&)*page=(\d+)(?:&[^#]*)?#t(\d+)""",
        )
    }
}

internal fun sanitizeLinkHref(rawHref: String): String? =
    rawHref.trim()
        .takeIf(String::isNotBlank)
        ?.let { href ->
            when {
                href.startsWith("/") -> "https://forum.hardware.fr$href"
                href.startsWith("http://", ignoreCase = true) -> href
                href.startsWith("https://", ignoreCase = true) -> href
                else -> null
            }
        }

internal fun sanitizeImageHref(rawSrc: String): String? =
    rawSrc.trim()
        .takeIf(String::isNotBlank)
        ?.let { src ->
            // Same whitelist as sanitizeLinkHref: only http(s) and absolute HFR paths reach the
            // renderer / Coil. data:, file:, content:, javascript:, fixture-relative paths are
            // rejected so a malicious or unexpected scheme cannot smuggle through `<img src>`.
            when {
                src.startsWith("/") -> "https://forum.hardware.fr$src"
                src.startsWith("http://", ignoreCase = true) -> src
                src.startsWith("https://", ignoreCase = true) -> src
                else -> null
            }
        }

data class ParsedPostContent(
    val quotedAuthors: List<String>,
    val ast: PostContent,
    /**
     * #330 — the author signature AST (`<span class="signature">`), or `null` when the post has
     * no signature (the span is absent, or holds only decoration that edge-trims to nothing).
     */
    val signature: PostContent? = null,
)

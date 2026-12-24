package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.BUILTIN_HFR_SMILEYS
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.persoSmileyUrl

/**
 * Best-effort BBCode → [PostContent] parser for the Phase 2B editor preview.
 *
 * Two design constraints govern this implementation:
 *
 * 1. **User input is never trusted.** The parser must never crash, loop forever, or
 *    throw on malformed BBCode. Unknown tags, missing closes and inverted nesting
 *    degrade to plain text rather than blowing up the preview.
 * 2. **Subset coverage.** Phase 2B covers the inlines and blocks the toolbar can
 *    insert plus the constructs HFR pre-fills (notably `[quotemsg=…]`). Anything
 *    outside the subset is preserved as raw text. Images become blocks at top level
 *    and inline images inside links, formatting and color containers.
 *
 * The parser intentionally lives in `:core:parser` per ADR-011 and the contract
 * documented in `docs/specs/architecture.md` (`fun parsePostContentFromBbcode(...)`).
 */
class BbcodeContentParser private constructor(private val trace: BbcodeSourceTrace?) {

    constructor() : this(null)

    fun parse(bbcode: String): PostContent {
        val tokens = protectRawBullets(Tokenizer(bbcode).tokenize())
        return parseTokens(tokens)
    }

    internal fun parseWithSource(bbcode: String): BbcodeSourceTrace {
        val tokens = protectRawBullets(Tokenizer(bbcode).tokenize())
        return BbcodeSourceTrace(bbcode, tokens).also { sourceTrace ->
            BbcodeContentParser(sourceTrace).parseTokens(tokens)
        }
    }

    private fun parseTokens(tokens: List<Token>): PostContent {
        val blocks = parseBlocks(tokens, 0, tokens.size, depth = 0).blocks
        return if (blocks.isEmpty()) EMPTY_AST else PostContent(blocks = blocks)
    }

    private fun parseBlocks(tokens: List<Token>, from: Int, to: Int, depth: Int): BlockSlice {
        val out = mutableListOf<PostBlock>()
        val paragraph = mutableListOf<PostInline>()
        var i = from

        fun flushParagraph() {
            val cleaned = collapseInlines(paragraph)
            if (cleaned.isNotEmpty()) {
                out += PostBlock.Paragraph(cleaned)
            }
            paragraph.clear()
        }

        while (i < to) {
            i = when (val token = tokens[i]) {
                is Token.Text -> {
                    appendTextWithLineBreaks(token.value, paragraph) { flushParagraph() }
                    i + 1
                }

                is Token.Open -> handleOpenToken(
                    tokens = tokens,
                    i = i,
                    to = to,
                    depth = depth,
                    token = token,
                    out = out,
                    paragraph = paragraph,
                    flushParagraph = ::flushParagraph,
                )

                is Token.Close -> {
                    // Stray close — keep the raw text so the user sees what they wrote.
                    paragraph += PostInline.Text(token.raw)
                    i + 1
                }
            }
        }

        flushParagraph()
        return BlockSlice(out, i)
    }

    // 3 returns is the natural shape of a dispatcher: text-fallback when missing close,
    // dispatched block handler when block-level, inline parsing for the rest.
    @Suppress("LongParameterList", "ReturnCount")
    private fun handleOpenToken(
        tokens: List<Token>,
        i: Int,
        to: Int,
        depth: Int,
        token: Token.Open,
        out: MutableList<PostBlock>,
        paragraph: MutableList<PostInline>,
        flushParagraph: () -> Unit,
    ): Int {
        val tagName = token.name.lowercase()

        // Block-level tags require a matching close. Without one, the contract is "degrade
        // to plain text" — keep the raw open token in the paragraph buffer so the user sees
        // what they typed instead of conjuring an empty block (Codex review on PR #161).
        if (tagName in BlockLevelTags) {
            val close = findMatchingClose(tokens, i, to, tagName)
            if (close <= i) {
                paragraph += PostInline.Text(token.raw)
                return i + 1
            }
            return when (tagName) {
                "quote", "quotemsg", "spoiler" -> {
                    flushParagraph()
                    handleNestableBlock(tokens, i, close, depth, token, tagName, out)
                }
                "fixed", "code", "cpp" -> {
                    flushParagraph()
                    handleRawTextBlock(tokens, i, close, token, tagName, out)
                }
                "img" -> handleImageBlock(tokens, i, close, out, paragraph, flushParagraph)
                else -> error("Unhandled block-level tag $tagName")
            }
        }

        return i + handleInlineOpen(tokens, i, to, depth, paragraph).consumed.coerceAtLeast(1)
    }

    @Suppress("LongParameterList") // intentionally explicit — context object would add noise
    private fun handleNestableBlock(
        tokens: List<Token>,
        i: Int,
        close: Int,
        depth: Int,
        token: Token.Open,
        tagName: String,
        out: MutableList<PostBlock>,
    ): Int {
        // Bound recursion. The contract says we degrade to text on pathological input —
        // a deeply nested [quote] tower would otherwise blow the JVM stack.
        val inner = if (depth + 1 >= MAX_NESTING_DEPTH) {
            listOf(PostBlock.Paragraph(listOf(PostInline.Text(flattenRawText(tokens, i + 1, close)))))
        } else {
            parseBlocks(tokens, i + 1, close, depth = depth + 1).blocks
        }
        val block = buildNestableBlock(tagName, token, inner)
        out += block
        trace?.recordBlock(i, close, block)
        return close + 1
    }

    private fun buildNestableBlock(
        tagName: String,
        token: Token.Open,
        inner: List<PostBlock>,
    ): PostBlock {
        val nested = PostContent(blocks = inner)
        return when (tagName) {
            "quote" -> PostBlock.Quote(author = null, numreponse = null, page = null, content = nested)
            "quotemsg" -> {
                val params = parseQuoteMsgParams(token.params)
                PostBlock.Quote(author = null, numreponse = params.numreponse, page = null, content = nested)
            }
            "spoiler" -> PostBlock.Spoiler(label = null, content = nested)
            else -> error("Unsupported nestable tag $tagName")
        }
    }

    @Suppress("LongParameterList") // intentionally explicit — context object would add noise
    private fun handleRawTextBlock(
        tokens: List<Token>,
        i: Int,
        close: Int,
        token: Token.Open,
        tagName: String,
        out: MutableList<PostBlock>,
    ): Int {
        val text = flattenRawText(tokens, i + 1, close)
        val block = when (tagName) {
            "fixed" -> PostBlock.Fixed(text = text)
            "code" -> PostBlock.CodeBlock(text = text, language = token.params.takeIf { it.isNotBlank() })
            "cpp" -> PostBlock.CodeBlock(text = text, language = "cpp")
            else -> error("Unsupported raw-text tag $tagName")
        }
        out += block
        trace?.recordBlock(i, close, block)
        return close + 1
    }

    @Suppress("LongParameterList") // image fallback needs both block output and current paragraph buffer
    private fun handleImageBlock(
        tokens: List<Token>,
        i: Int,
        close: Int,
        out: MutableList<PostBlock>,
        paragraph: MutableList<PostInline>,
        flushParagraph: () -> Unit,
    ): Int {
        val rawUrl = flattenRawText(tokens, i + 1, close).trim()
        val url = sanitizeImageHref(rawUrl)
        if (url != null) {
            // HFR inserts images via the toolbar as block-level — render the same way so
            // the preview matches what users see on the web.
            flushParagraph()
            val image = PostBlock.Image(url = url, description = null)
            out += image
            trace?.recordBlock(i, close, image)
        } else {
            paragraph += PostInline.Text(flattenRawText(tokens, i, close + 1))
        }
        return close + 1
    }

    private fun handleInlineOpen(
        tokens: List<Token>,
        i: Int,
        to: Int,
        depth: Int,
        paragraph: MutableList<PostInline>,
    ): InlineSlice {
        val inline = parseInline(tokens, i, to, depth)
        // Carry the list boundary through wrappers so their parent's text also starts a new line.
        if (inline.startsWithBullet && paragraph.isNotEmpty() && paragraph.last() !is PostInline.LineBreak) {
            paragraph += PostInline.LineBreak
        }
        paragraph += inline.node
        return inline
    }

    private fun parseInline(tokens: List<Token>, from: Int, to: Int, depth: Int): InlineSlice {
        val open = tokens[from] as Token.Open
        // Only the standalone marker opens an item, without a closing tag (quote-form fixture).
        val inline = if (open.raw == "[*]") {
            InlineSlice(PostInline.Text("• "), consumed = 1, startsWithBullet = true)
        } else {
            parseFormattedInline(tokens, from, to, depth, open)
        }
        trace?.recordInline(from, inline.consumed, inline.node)
        return inline
    }

    private fun parseFormattedInline(
        tokens: List<Token>,
        from: Int,
        to: Int,
        depth: Int,
        open: Token.Open,
    ): InlineSlice {
        val tag = open.name.lowercase()
        if (depth >= MAX_NESTING_DEPTH) {
            return InlineSlice(PostInline.Text(open.raw), 1)
        }
        return when (tag) {
            "b" -> wrapInline(tokens, from, to, depth, tag) { PostInline.Strong(it) }
            "i" -> wrapInline(tokens, from, to, depth, tag) { PostInline.Emphasis(it) }
            "u" -> wrapInline(tokens, from, to, depth, tag) { PostInline.Underline(it) }
            "strike" -> wrapInline(tokens, from, to, depth, tag) { PostInline.Strike(it) }
            "img" -> parseInlineImage(tokens, from, to)
            "url" -> parseInlineUrl(tokens, from, to, depth, open)
            "email" -> parseInlineEmail(tokens, from, to, depth, open)
            else -> {
                if (tag.startsWith("#") && tag.length == 7 && tag.drop(1).all { it.isHexDigit() }) {
                    parseInlineColor(tokens, from, to, depth, tag)
                } else {
                    InlineSlice(PostInline.Text(open.raw), 0)
                }
            }
        }
    }

    @Suppress("LongParameterList") // intentionally explicit — context object would add noise
    private fun wrapInline(
        tokens: List<Token>,
        from: Int,
        to: Int,
        depth: Int,
        tagName: String,
        wrap: (List<PostInline>) -> PostInline,
    ): InlineSlice {
        val close = findMatchingClose(tokens, from, to, tagName)
        if (close <= from) {
            // Unclosed inline → keep raw open tag as text, but keep walking
            return InlineSlice(PostInline.Text((tokens[from] as Token.Open).raw), 1)
        }
        val children = parseInlinesOnly(tokens, from + 1, close, depth + 1)
        return InlineSlice(wrap(children.nodes), close - from + 1, children.startsWithBullet)
    }

    private fun parseInlineImage(tokens: List<Token>, from: Int, to: Int): InlineSlice {
        val close = findMatchingClose(tokens, from, to, "img")
        if (close <= from) {
            return InlineSlice(PostInline.Text((tokens[from] as Token.Open).raw), 1)
        }
        val rawUrl = flattenRawText(tokens, from + 1, close).trim()
        // Nested or crossed tags belong to the draft text, never to an image URL.
        val containsTag = tokens.subList(from + 1, close).any { it !is Token.Text }
        val url = if (containsTag) null else sanitizeImageHref(rawUrl)
        val node = if (url == null) {
            PostInline.Text(flattenRawText(tokens, from, close + 1))
        } else {
            PostInline.InlineImage(url = url, description = null)
        }
        return InlineSlice(node, close - from + 1)
    }

    private fun parseInlineUrl(
        tokens: List<Token>,
        from: Int,
        to: Int,
        depth: Int,
        open: Token.Open,
    ): InlineSlice {
        val close = findMatchingClose(tokens, from, to, "url")
        if (close <= from) {
            return InlineSlice(PostInline.Text(open.raw), 1)
        }
        val children = parseInlinesOnly(tokens, from + 1, close, depth + 1)
        val rawUrl = open.params.takeIf { it.isNotBlank() } ?: flattenInlineText(children.nodes)
        val url = sanitizeLinkHref(rawUrl)
        val node = if (url == null) {
            PostInline.Text(flattenRawText(tokens, from, close + 1))
        } else {
            PostInline.Link(url = url, children = children.nodes)
        }
        return InlineSlice(
            node,
            close - from + 1,
            startsWithBullet = url != null && children.startsWithBullet,
        )
    }

    private fun parseInlineEmail(
        tokens: List<Token>,
        from: Int,
        to: Int,
        depth: Int,
        open: Token.Open,
    ): InlineSlice {
        val close = findMatchingClose(tokens, from, to, "email")
        if (close <= from) {
            return InlineSlice(PostInline.Text(open.raw), 1)
        }
        val children = parseInlinesOnly(tokens, from + 1, close, depth + 1)
        val address = open.params.takeIf { it.isNotBlank() } ?: flattenInlineText(children.nodes)
        return InlineSlice(
            PostInline.Link(url = "mailto:$address", children = children.nodes),
            close - from + 1,
            startsWithBullet = children.startsWithBullet,
        )
    }

    private fun parseInlineColor(
        tokens: List<Token>,
        from: Int,
        to: Int,
        depth: Int,
        tag: String,
    ): InlineSlice {
        val close = findMatchingClose(tokens, from, to, tag)
        if (close <= from) {
            return InlineSlice(PostInline.Text((tokens[from] as Token.Open).raw), 1)
        }
        val children = parseInlinesOnly(tokens, from + 1, close, depth + 1)
        return InlineSlice(
            PostInline.Color(colorHex = tag.uppercase(), children = children.nodes),
            close - from + 1,
            startsWithBullet = children.startsWithBullet,
        )
    }

    private fun parseInlinesOnly(tokens: List<Token>, from: Int, to: Int, depth: Int): InlineChildren {
        val out = mutableListOf<PostInline>()
        var startsWithBullet = false
        var i = from
        while (i < to) {
            val token = tokens[i]
            when (token) {
                is Token.Text -> {
                    appendTextWithLineBreaks(token.value, out) { /* preserve line breaks in-place */ }
                    i += 1
                }

                is Token.Open -> {
                    val first = out.all { it is PostInline.LineBreak }
                    val inline = handleInlineOpen(tokens, i, to, depth, out)
                    if (first) startsWithBullet = inline.startsWithBullet
                    i += inline.consumed.coerceAtLeast(1)
                }

                is Token.Close -> {
                    out += PostInline.Text(token.raw)
                    i += 1
                }
            }
        }
        return InlineChildren(collapseInlines(out), startsWithBullet)
    }

    private fun protectRawBullets(tokens: List<Token>): List<Token> {
        var rawClose = -1
        return tokens.mapIndexed { index, token ->
            if (index > rawClose && token is Token.Open && token.name.lowercase() in RawTextTags) {
                rawClose = findMatchingClose(tokens, index, tokens.size, token.name)
            }
            // Protect only [*]; keep the existing inline fallback for nested raw block tags.
            if (index < rawClose && token is Token.Open && token.raw == "[*]") {
                Token.Text(token.raw)
            } else {
                token
            }
        }
    }

    private fun findMatchingClose(
        tokens: List<Token>,
        openIndex: Int,
        to: Int,
        tagName: String,
    ): Int {
        var depth = 1
        var i = openIndex + 1
        while (i < to) {
            val token = tokens[i]
            if (token is Token.Open && token.name.equals(tagName, ignoreCase = true)) {
                depth += 1
            } else if (token is Token.Close && token.name.equals(tagName, ignoreCase = true)) {
                depth -= 1
                if (depth == 0) return i
            }
            i += 1
        }
        return -1
    }

    private fun flattenRawText(tokens: List<Token>, from: Int, to: Int): String {
        val sb = StringBuilder()
        for (i in from until to) {
            sb.append(
                when (val token = tokens[i]) {
                    is Token.Text -> token.value
                    is Token.Open -> token.raw
                    is Token.Close -> token.raw
                },
            )
        }
        return sb.toString()
    }

    private fun flattenInlineText(inlines: List<PostInline>): String = buildString {
        inlines.forEach { node ->
            when (node) {
                is PostInline.Text -> append(node.value)
                is PostInline.LineBreak -> append('\n')
                is PostInline.Strong -> append(flattenInlineText(node.children))
                is PostInline.Emphasis -> append(flattenInlineText(node.children))
                is PostInline.Underline -> append(flattenInlineText(node.children))
                is PostInline.Strike -> append(flattenInlineText(node.children))
                is PostInline.Color -> append(flattenInlineText(node.children))
                is PostInline.Link -> append(flattenInlineText(node.children))
                is PostInline.InlineImage -> append(node.url)
                is PostInline.Smiley -> Unit
            }
        }
    }

    private fun appendTextWithLineBreaks(
        text: String,
        out: MutableList<PostInline>,
        onParagraphBreak: () -> Unit,
    ) {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        if (normalized.isEmpty()) return

        val segments = normalized.split("\n\n")
        segments.forEachIndexed { segmentIndex, segment ->
            val lines = segment.split('\n')
            lines.forEachIndexed { lineIndex, line ->
                if (line.isNotEmpty()) {
                    out += PostInline.Text(line)
                }
                if (lineIndex < lines.lastIndex) {
                    out += PostInline.LineBreak
                }
            }
            if (segmentIndex < segments.lastIndex) {
                onParagraphBreak()
            }
        }
    }

    private fun collapseInlines(inlines: List<PostInline>): List<PostInline> {
        if (inlines.isEmpty()) return inlines
        val out = mutableListOf<PostInline>()
        // Strip leading/trailing line breaks inside a paragraph for cosmetics, mirroring
        // PostContentParser's behaviour on HTML input.
        var start = 0
        var end = inlines.size
        while (start < end && inlines[start] is PostInline.LineBreak) start += 1
        while (end > start && inlines[end - 1] is PostInline.LineBreak) end -= 1
        for (i in start until end) {
            val current = inlines[i]
            val previous = out.lastOrNull()
            if (current is PostInline.Text && previous is PostInline.Text) {
                out[out.lastIndex] = PostInline.Text(previous.value + current.value)
            } else {
                out += current
            }
        }
        // #873 — smiley pass AFTER the text merge : the tokenizer may fragment a `[:name]` run
        // across several Text tokens (the `[` open is rejected as a tag), so scanning any earlier
        // would miss smileys straddling fragments. Runs only on final paragraph/inline content —
        // raw-text blocks (fixed/code) never reach collapseInlines, exactly like the web.
        return splitSmileysInTexts(out)
    }

    /** #873 — expand every [PostInline.Text] into `Text | Smiley` runs, other nodes untouched. */
    private fun splitSmileysInTexts(inlines: List<PostInline>): List<PostInline> =
        inlines.flatMap { node ->
            if (node is PostInline.Text) splitSmileyRuns(node.value) else listOf(node)
        }

    /**
     * #873 — detect the two HFR smiley syntaxes inside a plain-text run for the editor preview :
     *
     *  - **builtin `:code:`** — candidates are proposed by [BUILTIN_CANDIDATE_REGEX] then validated
     *    by EXACT membership in [BuiltinSmileyUrls] (built from `BUILTIN_HFR_SMILEYS`) : `:30:` in
     *    « 10:30:45 » is a candidate but not a token, so it stays text. The punctuation emoticons
     *    (`:)`, `:D`, `:o`, `:/`) are deliberately NOT scanned — in free text they are ambiguous
     *    (URLs, code, prose) and a wrong hit is worse in a preview than a missing sprite.
     *  - **perso `[:name]`** — unambiguous bracket syntax (names may carry spaces/accents/`:N`
     *    variants). ED-66 uses the same pure URL derivation as local favorites. Failed images
     *    fall back to the typed token in the renderer; parsing never performs a network lookup.
     */
    private fun splitSmileyRuns(text: String): List<PostInline> {
        val out = mutableListOf<PostInline>()
        var cursor = 0
        var match = SMILEY_CANDIDATE_REGEX.find(text)
        while (match != null) {
            val candidate = match.value
            val smiley = when {
                candidate.startsWith("[:") -> PostInline.Smiley(
                    kind = SmileyKind.Perso(candidate.removeSurrounding("[:", "]")),
                    imageUrl = persoSmileyUrl(candidate),
                )
                else -> BuiltinSmileyUrls[candidate]?.let { url ->
                    PostInline.Smiley(kind = SmileyKind.Builtin(candidate), imageUrl = url)
                }
            }
            val searchFrom: Int
            if (smiley == null) {
                // Rejected candidate (not a real token) : resume INSIDE it, not after it —
                // a non-overlapping skip would eat the shared colon and mask a genuine token
                // right behind (`:inconnu:jap:` must still render `:jap:` — gate Sol r1).
                searchFrom = match.range.first + 1
            } else {
                if (match.range.first > cursor) {
                    out += PostInline.Text(text.substring(cursor, match.range.first))
                }
                out += smiley
                cursor = match.range.last + 1
                searchFrom = cursor
            }
            match = if (searchFrom < text.length) SMILEY_CANDIDATE_REGEX.find(text, searchFrom) else null
        }
        if (out.isEmpty()) return listOf(PostInline.Text(text))
        if (cursor < text.length) out += PostInline.Text(text.substring(cursor))
        return out
    }

    private data class BlockSlice(val blocks: List<PostBlock>, val consumed: Int)

    private data class InlineSlice(
        val node: PostInline,
        val consumed: Int,
        val startsWithBullet: Boolean = false,
    )

    private data class InlineChildren(val nodes: List<PostInline>, val startsWithBullet: Boolean)

    private companion object {
        val EMPTY_AST: PostContent = PostContent(blocks = emptyList())

        /**
         * #873 — one regex proposes candidates for BOTH syntaxes, membership then validates :
         * `\[:[^\[\]]+]` = perso bracket runs, `:[A-Za-z0-9_?]+:` = word-form builtin codes
         * (`:pt1cable:` has a digit, `:??:` question marks). Punctuation emoticons (`:)`, `:D`)
         * are intentionally not candidates — cf. [splitSmileyRuns].
         */
        val SMILEY_CANDIDATE_REGEX = Regex("""\[:[^\[\]]+]|:[A-Za-z0-9_?]+:""")

        /** #873 — word-form builtin tokens only, mapped to their canonical sprite URL. */
        val BuiltinSmileyUrls: Map<String, String> = BUILTIN_HFR_SMILEYS
            .filter { SMILEY_CANDIDATE_REGEX.matches(it.token) }
            .associate { it.token to it.imageUrl }

        /** Contents flattened verbatim at block level, including image URLs. */
        val RawTextTags: Set<String> = setOf("fixed", "code", "cpp", "img")

        /**
         * Tag names handled at block level (paragraph flush + dedicated block node).
         * Anything outside this set falls through to inline parsing or text fallback.
         */
        val BlockLevelTags: Set<String> = setOf("quote", "quotemsg", "spoiler") + RawTextTags

        /**
         * Hard cap on how deep [parseBlocks] and [parseInlinesOnly] are willing to
         * recurse. The contract is "never crash on user input" — without this guard a
         * deeply nested `[quote]` (or `[b][b][b]...`) chain would blow the JVM stack on
         * Android (~500 frames). Once reached, the parser degrades to plain text rather
         * than recursing further. 64 is well below the JVM stack budget and well above
         * anything a real HFR thread is likely to produce.
         */
        const val MAX_NESTING_DEPTH = 64
    }
}

internal data class QuoteMsgParams(
    val numreponse: Int?,
    val opaqueSecond: String?,
    val userId: Int?,
)

internal fun parseQuoteMsgParams(raw: String): QuoteMsgParams {
    if (raw.isBlank()) return QuoteMsgParams(null, null, null)
    val parts = raw.split(',').map { it.trim() }
    val numreponse = parts.getOrNull(0)?.toIntOrNull()
    val opaque = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
    val userId = parts.getOrNull(2)?.toIntOrNull()
    return QuoteMsgParams(numreponse = numreponse, opaqueSecond = opaque, userId = userId)
}

internal sealed interface Token {
    data class Text(val value: String) : Token

    /** `[name]` or `[name=params]`. `raw` keeps the original substring for fallback rendering. */
    data class Open(val name: String, val params: String, val raw: String) : Token

    /** `[/name]`. `raw` keeps the original substring. */
    data class Close(val name: String, val raw: String) : Token
}

internal class Tokenizer(private val source: String) {

    private var index: Int = 0
    private val tokens: MutableList<Token> = mutableListOf()
    private val buffer: StringBuilder = StringBuilder()

    fun tokenize(): List<Token> {
        while (index < source.length) {
            val char = source[index]
            if (char == '[') {
                val nextClose = source.indexOf(']', startIndex = index + 1)
                if (nextClose == -1) {
                    // No matching ']' anywhere — flush remainder as text.
                    buffer.append(source.substring(index))
                    index = source.length
                    break
                }
                val rawTag = source.substring(index, nextClose + 1)
                val parsed = parseTag(rawTag)
                if (parsed != null) {
                    flushBuffer()
                    tokens += parsed
                    index = nextClose + 1
                } else {
                    buffer.append(char)
                    index += 1
                }
            } else {
                buffer.append(char)
                index += 1
            }
        }
        flushBuffer()
        return tokens
    }

    private fun parseTag(raw: String): Token? {
        // raw is "[…]". Strip braces.
        val inner = raw.substring(1, raw.length - 1)
        if (inner.isEmpty() || inner.any { it == '\n' || it == '\r' }) return null

        return if (inner.startsWith('/')) {
            val name = inner.substring(1).trim()
            if (isValidTagName(name)) Token.Close(name = name, raw = raw) else null
        } else {
            buildOpenToken(inner, raw)
        }
    }

    private fun buildOpenToken(inner: String, raw: String): Token.Open? {
        val equalsIndex = inner.indexOf('=')
        val name = if (equalsIndex == -1) inner.trim() else inner.substring(0, equalsIndex).trim()
        val params = if (equalsIndex == -1) "" else inner.substring(equalsIndex + 1)
        return if (isValidTagName(name)) Token.Open(name = name, params = params, raw = raw) else null
    }

    private fun isValidTagName(name: String): Boolean = when {
        name.isEmpty() -> false
        // Color shortcut [#RRGGBB] — six hex digits.
        name.startsWith('#') -> name.length == 7 && name.drop(1).all { it.isHexDigit() }
        else -> name.all { it.isLetterOrDigit() || it == '*' || it == '-' || it == '_' }
    }

    private fun flushBuffer() {
        if (buffer.isEmpty()) return
        tokens += Token.Text(buffer.toString())
        buffer.clear()
    }
}

private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

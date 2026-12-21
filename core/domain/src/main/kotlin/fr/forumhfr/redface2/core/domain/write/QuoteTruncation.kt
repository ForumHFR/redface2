package fr.forumhfr.redface2.core.domain.write

import fr.forumhfr.redface2.core.model.write.QuoteBody

/**
 * Truncates an HFR quote prefill, treating consecutive blocks with the same opening tag as
 * paragraphs of one quote. Malformed or already short prefills are returned unchanged.
 */
fun truncateQuote(bbcode: String, limit: Int = DEFAULT_TRUNCATED_QUOTE_LIMIT): String {
    val quote = outerQuote(bbcode)
    val truncated = quote
        ?.takeUnless { it.isAlreadyTruncated(limit.coerceAtLeast(0)) }
        ?.let { truncatedQuoteContent(it.content, limit.coerceAtLeast(0)) }

    return if (quote != null && truncated != null) {
        quote.renderContent(truncated + TRUNCATION_MARKER)
    } else {
        bbcode
    }
}

/** Replace the bodies of a complete, nonempty server quote with a single excerpt for this post. */
fun replaceQuoteBody(bbcode: String, numreponse: Int, replacement: String): String {
    val quote = outerQuote(bbcode)
    check(quote != null && quote.numreponse == numreponse && quote.content.isNotBlank()) {
        "Invalid quote prefill"
    }
    require(replacement.isNotBlank()) { "An excerpt must contain BBCode" }
    return quote.renderContent(replacement)
}

/**
 * Materialize the requested quote body after appending the closing tags missing from the prefill.
 * Literal openings in `[code]` or `[fixed]` also count and can leave an extra editable closing tag.
 */
internal fun materializeQuoteBody(prefill: String, numreponse: Int, body: QuoteBody): String {
    check(prefill.isNotBlank()) { "Quote prefill came back blank" }
    val balanced = closeQuotes(prefill)
    return when (body) {
        QuoteBody.Full -> balanced
        QuoteBody.Beginning -> truncateQuote(balanced.trimEnd())
        is QuoteBody.Excerpt -> replaceQuoteBody(balanced, numreponse, body.bbcode)
    }
}

private fun closeQuotes(prefill: String): String {
    val unclosed = QuotedNumreponses.QUOTEMSG_OPEN_TAG.findAll(prefill).count() -
        QUOTEMSG_CLOSE_TAG.findAll(prefill).count()
    return prefill + "[/quotemsg]".repeat(unclosed.coerceAtLeast(0))
}

@Suppress("ReturnCount") // Reject an invalid opening, boundary, or closing tag before building the quote.
private fun outerQuote(bbcode: String): QuoteShell? {
    val first = bbcode.skipWhitespace(0)
    val open = quoteOpeningAt(bbcode, first) ?: return null
    val numreponse = open.groupValues[1].toIntOrNull() ?: return null
    val openTag = open.value
    val bodies = mutableListOf<String>()
    var start = first
    var close: MatchResult
    do {
        if (!bbcode.startsWith(openTag, start)) return null
        val bodyStart = start + openTag.length
        close = matchingQuoteClose(bbcode, bodyStart) ?: return null
        bodies += bbcode.substring(bodyStart, close.range.first)
        start = bbcode.skipWhitespace(close.range.last + 1)
    } while (start < bbcode.length)

    return QuoteShell(
        numreponse = numreponse,
        leading = bbcode.substring(0, first),
        openTag = openTag,
        content = bodies.filter { it.isNotBlank() }.joinToString(separator = "\n\n"),
        closeTag = close.value,
        trailing = bbcode.substring(close.range.last + 1),
    )
}

private fun String.skipWhitespace(startIndex: Int): Int {
    var index = startIndex
    while (index < length && this[index].isWhitespace()) {
        index++
    }
    return index
}

// The preview tokenizer rejects line breaks inside a tag.
private fun quoteOpeningAt(bbcode: String, index: Int): MatchResult? =
    QuotedNumreponses.QUOTEMSG_OPEN_TAG.matchAt(bbcode, index)
        ?.takeUnless { '\n' in it.value || '\r' in it.value }

private fun matchingQuoteClose(bbcode: String, startIndex: Int): MatchResult? {
    var depth = 1
    for (tag in QUOTEMSG_TAG_START.findAll(bbcode, startIndex)) {
        val index = tag.range.first
        val close = QUOTEMSG_CLOSE_TAG.matchAt(bbcode, index)
        when {
            close != null -> {
                depth--
                if (depth == 0) return close
            }

            quoteOpeningAt(bbcode, index) != null -> depth++
            else -> break
        }
    }
    return null
}

private fun truncatedQuoteContent(content: String, limit: Int): String? =
    if (!exceedsVisibleLength(content, limit)) {
        null
    } else {
        val scan = scanQuoteContent(content, limit)
        val chosen = chooseCutBoundary(scan)
        content.substring(0, chosen.rawIndex).trimEnd() + closingTagsFor(chosen)
    }

private fun scanQuoteContent(content: String, limit: Int): TruncationScan {
    var state = initialScanState(limit)
    while (state.index < content.length && state.visible < limit) {
        state = nextScanState(content, state, limit)
    }
    return state.toTruncationScan()
}

private fun initialScanState(limit: Int): ScanState =
    ScanState(hardCut = START_BOUNDARY.takeIf { limit == 0 })

private fun nextScanState(content: String, state: ScanState, limit: Int): ScanState {
    val tag = bbcodeTagAt(content, state.index)
    val atom = nonSplittableAtomAt(content, state.index)
    return if (tag != null) {
        scanBbcodeTag(state, tag)
    } else if (atom != null) {
        scanNonSplittableAtom(state, atom, limit)
    } else {
        scanVisibleCodePoint(state, content, limit)
    }
}

private fun scanBbcodeTag(state: ScanState, tag: MatchResult): ScanState =
    state.copy(
        index = tag.range.last + 1,
        openTags = state.openTags.after(tag),
    )

private fun scanNonSplittableAtom(state: ScanState, atom: MatchResult, limit: Int): ScanState {
    val boundary = Boundary(rawIndex = state.index, openTags = state.openTags)
    val nextVisible = state.visible + atom.value.codePointCount(0, atom.value.length)
    return state.copy(
        index = atom.range.last + 1,
        visible = nextVisible,
        cuts = state.cuts + boundary,
        hardCut = boundary.takeIf { nextVisible >= limit } ?: state.hardCut,
    )
}

private fun scanVisibleCodePoint(state: ScanState, content: String, limit: Int): ScanState {
    val codePoint = content.codePointAt(state.index)
    val rawLength = Character.charCount(codePoint)
    val nextVisible = state.visible + 1
    val boundary = Boundary(rawIndex = state.index + rawLength, openTags = state.openTags)
    return state.copy(
        index = state.index + rawLength,
        visible = nextVisible,
        cuts = state.cuts + boundary,
        wordBoundaries = state.wordBoundaries.plusIfWordBoundary(codePoint, boundary),
        hardCut = boundary.takeIf { nextVisible >= limit } ?: state.hardCut,
    )
}

private fun List<String>.after(tag: MatchResult): List<String> {
    val name = tag.groupValues[2].lowercase()
    return if (tag.isClosingTag()) close(name) else this + name
}

private fun List<String>.close(name: String): List<String> {
    val last = lastIndexOf(name)
    return if (last == lastIndex) dropLast(1) else this
}

private fun List<Boundary>.plusIfWordBoundary(codePoint: Int, boundary: Boundary): List<Boundary> =
    if (isWordOrLineBoundary(codePoint)) this + boundary else this

private fun chooseCutBoundary(scan: TruncationScan): Boundary {
    val preferred = scan.preferredBoundary()
    return if (preferred.hasExcludedOpenTag()) {
        scan.safeBoundaryBefore(preferred)
    } else {
        preferred
    }
}

private fun TruncationScan.preferredBoundary(): Boundary =
    wordBoundaries.lastOrNull() ?: hardCut ?: START_BOUNDARY

private fun TruncationScan.safeBoundaryBefore(preferred: Boundary): Boundary =
    cuts.lastOrNull { boundary ->
        boundary.rawIndex <= preferred.rawIndex &&
            !boundary.hasExcludedOpenTag()
    } ?: START_BOUNDARY

private fun Boundary.hasExcludedOpenTag(): Boolean =
    openTags.any { it in EXCLUDED_IF_OPEN_TAGS }

private fun closingTagsFor(boundary: Boundary): String =
    boundary.openTags.asReversed().joinToString(separator = "") { tag -> "[/$tag]" }

private fun exceedsVisibleLength(content: String, limit: Int): Boolean {
    var index = 0
    var length = 0
    while (index < content.length && length <= limit) {
        val tag = bbcodeTagAt(content, index)
        if (tag != null) {
            index = tag.range.last + 1
        } else {
            val codePoint = content.codePointAt(index)
            length += 1
            index += Character.charCount(codePoint)
        }
    }
    return length > limit
}

private fun bbcodeTagAt(content: String, index: Int): MatchResult? =
    BBCODE_TAG.matchAt(content, index)

private fun nonSplittableAtomAt(content: String, index: Int): MatchResult? =
    NON_SPLITTABLE_ATOMS.firstNotNullOfOrNull { regex ->
        regex.matchAt(content, index)
    }

private fun MatchResult.isClosingTag(): Boolean =
    groupValues[1] == "/"

private fun isWordOrLineBoundary(codePoint: Int): Boolean =
    Character.isWhitespace(codePoint) || codePoint in WORD_BOUNDARY_PUNCTUATION

private data class QuoteShell(
    val numreponse: Int,
    val leading: String,
    val openTag: String,
    val content: String,
    val closeTag: String,
    val trailing: String,
)

private fun QuoteShell.isAlreadyTruncated(limit: Int): Boolean =
    content.trimEnd().endsWith(TRUNCATION_MARKER) &&
        !exceedsVisibleLength(content, limit + TRUNCATION_MARKER.length)

private fun QuoteShell.renderContent(content: String): String =
    leading + openTag + content + closeTag + trailing

private data class ScanState(
    val index: Int = 0,
    val visible: Int = 0,
    val openTags: List<String> = emptyList(),
    val cuts: List<Boundary> = emptyList(),
    val wordBoundaries: List<Boundary> = emptyList(),
    val hardCut: Boundary? = null,
)

private fun ScanState.toTruncationScan(): TruncationScan =
    TruncationScan(cuts = cuts, wordBoundaries = wordBoundaries, hardCut = hardCut)

private data class TruncationScan(
    val cuts: List<Boundary>,
    val wordBoundaries: List<Boundary>,
    val hardCut: Boundary?,
)

private data class Boundary(
    val rawIndex: Int,
    val openTags: List<String>,
)

private val START_BOUNDARY = Boundary(rawIndex = 0, openTags = emptyList())

const val DEFAULT_TRUNCATED_QUOTE_LIMIT = 300

private const val TRUNCATION_MARKER = " [...]"

private const val QUOTEMSG_TAG_SPACE = """[\p{javaWhitespace}\p{Z}]"""

// Include spaced tags so matchingQuoteClose rejects ambiguous quote boundaries.
// Stop at the first bracket or line break, including when it interrupts an argument.
private val QUOTEMSG_TAG_START = Regex(
    """\[(?:/?quotemsg\b|$QUOTEMSG_TAG_SPACE*(?:/$QUOTEMSG_TAG_SPACE*)?""" +
        """quotemsg$QUOTEMSG_TAG_SPACE*(?:=[^\[\]\r\n]*[\[\]\r\n]|]))""",
    RegexOption.IGNORE_CASE,
)
private val QUOTEMSG_CLOSE_TAG = Regex("""\[/quotemsg]""", RegexOption.IGNORE_CASE)

private val BBCODE_TAG = Regex("""\[(/?)([#a-z][#a-z0-9]*)(?:=[^\]]*)?]""", RegexOption.IGNORE_CASE)

private val PERSONAL_SMILEY_ATOM = Regex("""\[:[^\]]+]""")

// Requires at least one letter or underscore so digit-only pairs (e.g. the `:30:` inside
// a clock time like `12:30:00`) are not mistaken for a builtin smiley code.
private val BUILTIN_SMILEY_ATOM = Regex(""":[a-z0-9_]*[a-z_][a-z0-9_]*:""", RegexOption.IGNORE_CASE)

// A raw `[` starts a BBCode tag in quote content and must remain available to [BBCODE_TAG].
private val URL_ATOM = Regex("""https?://[^\s\[]+""", RegexOption.IGNORE_CASE)

private val NON_SPLITTABLE_ATOMS = listOf(PERSONAL_SMILEY_ATOM, BUILTIN_SMILEY_ATOM, URL_ATOM)

private val EXCLUDED_IF_OPEN_TAGS = setOf("img", "quotemsg", "url")

private val WORD_BOUNDARY_PUNCTUATION = setOf(
    ','.code,
    ';'.code,
    '!'.code,
    '?'.code,
    ')'.code,
    ']'.code,
    '}'.code,
    '»'.code,
)

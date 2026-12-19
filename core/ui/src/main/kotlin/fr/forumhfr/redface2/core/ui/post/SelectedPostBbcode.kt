package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.BUILTIN_HFR_SMILEYS
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.write.QuoteBody
import java.net.URI

internal sealed interface SelectedPostBbcode {
    data class Success(val bbcode: String) : SelectedPostBbcode {
        init {
            require(bbcode.isNotBlank())
        }
    }

    data object Empty : SelectedPostBbcode
    data object TooLong : SelectedPostBbcode
    data class Refused(val reason: Reason) : SelectedPostBbcode

    enum class Reason {
        AmbiguousLiteral,
        MissingBlockProvenance,
        RoundTripMismatch,
    }
}

/**
 * Serializes the selected fragments in visual order, including for a backwards selection.
 * Frames share their prefix by structural identity, so adjacent spoilers remain distinct.
 */
// Empty and refused captures return directly, including when a later fragment cannot be serialized.
@Suppress("ReturnCount")
internal fun selectedPostBbcode(texts: List<AnnotatedString>, previewParser: BbcodePreviewParser): SelectedPostBbcode {
    val visible = texts.map { it.withoutIncompleteSourceLinks().withPostMediaResolved() }
    if (visible.all { it.isBlank() }) return SelectedPostBbcode.Empty

    val bbcode = StringBuilder()
    val selection = SelectionContent()
    var frames = emptyList<PostSelectionFrame>()
    for ((index, fragment) in visible.withIndex()) {
        if (fragment.isEmpty()) continue
        if (fragment.length > QuoteBody.MAX_EXCERPT_BYTES) return SelectedPostBbcode.TooLong
        val block = texts[index].postSelectionBlock()
            ?: return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.MissingBlockProvenance)
        val links = fragment.serializableLinks()
        if (fragment.hasAmbiguousLiteral(block.frames, links)) {
            return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral)
        }
        val shared = frames.zip(block.frames).takeWhile { (old, new) -> old == new }.size
        bbcode.closeFrames(frames, shared)
        repeat(frames.size - shared) { selection.close() }
        // A fragment boundary must also break any split smiley or literal delimiter.
        if (bbcode.isNotEmpty()) bbcode.append('\n')
        for (frame in block.frames.drop(shared)) {
            bbcode.append(frame.tag.bbcode.openTag)
            selection.open(frame.tag)
        }
        bbcode.appendLinkedText(fragment.text, links)
        if (bbcode.length > QuoteBody.MAX_EXCERPT_BYTES) return SelectedPostBbcode.TooLong
        selection.append(fragment)
        frames = block.frames
    }
    bbcode.closeFrames(frames, 0)
    bbcode.separateUnfinishedAttribute()
    val excerpt = bbcode.toString()
    if (excerpt.encodeToByteArray().size > QuoteBody.MAX_EXCERPT_BYTES) return SelectedPostBbcode.TooLong
    repeat(frames.size) { selection.close() }
    val preview = previewSelection(excerpt, previewParser)
    return if (selection.finish().matchesPreview(preview)) {
        SelectedPostBbcode.Success(excerpt)
    } else {
        SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.RoundTripMismatch)
    }
}

private fun previewSelection(excerpt: String, previewParser: BbcodePreviewParser): List<SelectionPart>? {
    // The excerpt is spliced inside the server quote. Include that boundary and its nesting level.
    val blocks = previewParser.parsePreview("[quotemsg=1,1,1]$excerpt[/quotemsg]").blocks
    val quote = blocks.singleOrNull() as? PostBlock.Quote ?: return null
    return SelectionContent().apply { appendBlocks(quote.content.blocks) }.finish()
}

private sealed interface SelectionPart {
    data class Open(val tag: PostSelectionTag) : SelectionPart
    data object Close : SelectionPart
    data class Text(val content: VisibleSelectionText) : SelectionPart
    data object Image : SelectionPart
}

private fun List<SelectionPart>.matchesPreview(preview: List<SelectionPart>?): Boolean =
    preview != null && size == preview.size && indices.all { index ->
        val selected = this[index]
        val reparsed = preview[index]
        if (selected is SelectionPart.Text && reparsed is SelectionPart.Text) {
            selected.content.matchesPreview(reparsed.content)
        } else {
            selected == reparsed
        }
    }

/** Keeps each wrapper boundary while allowing prose to be split across renderer nodes or paragraphs. */
private class SelectionContent {
    private val parts = mutableListOf<SelectionPart>()
    private var text = AnnotatedString.Builder()
    private var raw = false

    fun open(tag: PostSelectionTag) {
        flushText()
        parts += SelectionPart.Open(tag)
        raw = tag == PostSelectionTag.Fixed || tag == PostSelectionTag.Code
    }

    fun close() {
        flushText()
        parts += SelectionPart.Close
        raw = false
    }

    fun append(fragment: AnnotatedString) {
        if (text.length > 0) text.append('\n')
        text.append(fragment)
    }

    fun finish(): List<SelectionPart> {
        flushText()
        return parts
    }

    private fun flushText() {
        if (text.length == 0) return
        val visible = text.toAnnotatedString().visibleSelectionText(raw)
        if (visible.text.isNotEmpty()) parts += SelectionPart.Text(visible)
        text = AnnotatedString.Builder()
    }

    fun appendBlocks(blocks: List<PostBlock>) {
        for (block in blocks) {
            when (block) {
                is PostBlock.Paragraph -> append(buildInlineText(block.inlines, TextLinkStyles(), imageAlt = "\uFFFC"))
                is PostBlock.Quote -> within(PostSelectionTag.Quote) { appendBlocks(block.content.blocks) }
                is PostBlock.Spoiler -> within(PostSelectionTag.Spoiler) { appendBlocks(block.content.blocks) }
                is PostBlock.Fixed -> within(PostSelectionTag.Fixed) { append(AnnotatedString(block.text)) }
                is PostBlock.CodeBlock -> within(PostSelectionTag.Code) { append(AnnotatedString(block.text)) }
                is PostBlock.Image -> {
                    flushText()
                    parts += SelectionPart.Image
                }
            }
        }
    }

    private inline fun within(tag: PostSelectionTag, content: () -> Unit) {
        open(tag)
        content()
        close()
    }
}

private fun StringBuilder.closeFrames(frames: List<PostSelectionFrame>, shared: Int) {
    if (shared < frames.size) separateUnfinishedAttribute()
    for (index in frames.lastIndex downTo shared) append(frames[index].tag.bbcode.closeTag)
}

// Match the tags handled by BbcodeContentParser, including HFR's server-supplied [quotemsg].
// The tokenizer trims names, after the slash for a close, and rejects CR/LF inside a tag.
private const val TAG_NAME = """(?:b|i|u|strike|url|email|img|fixed|code|cpp|quote|quotemsg|spoiler|#[0-9a-f]{6})"""
private const val TAG_PADDING = """[\p{Z}\t\u000B\f\u001C-\u001F]*"""
private val LITERAL_TAG = Regex(
    """\[(?:/$TAG_PADDING$TAG_NAME$TAG_PADDING]|$TAG_PADDING$TAG_NAME$TAG_PADDING(?:]|=[^\]\r\n]*(?:]|\z))|\*])""",
    RegexOption.IGNORE_CASE,
)

// The preview tokenizes unknown tag names too. Keep an unfinished attribute literal by
// separating it from any generated tag that follows, including the enclosing server quote.
private val UNFINISHED_ATTRIBUTE = Regex("""\[$TAG_PADDING[\p{L}\p{Nd}*_-]+$TAG_PADDING=[^\]\r\n]*\z""")

private fun StringBuilder.separateUnfinishedAttribute() {
    if (UNFINISHED_ATTRIBUTE.find(this, lastIndexOf(']') + 1) != null) append('\n')
}

private val PREVIEW_SMILEY_TOKEN = Regex(
    BUILTIN_HFR_SMILEYS.filter { it.token.endsWith(':') }
        .joinToString(separator = "|", prefix = """\[:[^\[\]]+]|""") { Regex.escape(it.token) },
)

private const val WORD_OR_PATH = """[\p{L}\p{M}\p{N}_/]"""
private const val BARE_URL = """(?i:(?<![\p{L}\p{N}_])(?:[a-z][a-z0-9+.-]*+://|www\.)[^\s\p{Z}\u001C-\u001F<>]*)"""

// The preview leaves short smileys as text. Use the word/path boundaries and URL exclusions
// from SmileyUsageExtractor, and keep doubled punctuation such as the semicolons in for(;;) literal.
private val URL_OR_SHORT_SMILEY = run {
    val tokens = BUILTIN_HFR_SMILEYS.filterNot { it.token.endsWith(':') }
        .joinToString(separator = "|") { smiley ->
            val token = Regex.escape(smiley.token)
            if (smiley.token.startsWith(';')) "(?<!;)$token" else token
        }
    Regex("""$BARE_URL|(?<!$WORD_OR_PATH)(?<!:)($tokens)(?!$WORD_OR_PATH)""")
}

private fun AnnotatedString.hasAmbiguousLiteral(
    frames: List<PostSelectionFrame>,
    links: List<AnnotatedString.Range<String>>,
): Boolean {
    val rawText = frames.any { it.tag == PostSelectionTag.Fixed || it.tag == PostSelectionTag.Code }
    val smileys = postSmileys().associateBy { it.start }
    return LITERAL_TAG.containsMatchIn(text) || PREVIEW_SMILEY_TOKEN.findAll(text).any { match ->
        (!rawText || match.value.startsWith("[:")) && match.isUnannotated(smileys)
    } || (!rawText && hasUnannotatedShortSmiley(links, smileys))
}

private fun AnnotatedString.hasUnannotatedShortSmiley(
    links: List<AnnotatedString.Range<String>>,
    smileys: Map<Int, AnnotatedString.Range<String>>,
): Boolean {
    // Generated URL tags delimit text runs. Their destinations are markup, and their labels are text.
    val boundaries = buildList {
        add(0)
        for (link in links) {
            add(link.start)
            add(link.end)
        }
        add(length)
    }
    return boundaries.zipWithNext().any { (start, end) ->
        URL_OR_SHORT_SMILEY.findAll(text.substring(start, end)).any { match ->
            match.groups[1] != null && match.isUnannotated(smileys, start)
        }
    }
}

private fun MatchResult.isUnannotated(smileys: Map<Int, AnnotatedString.Range<String>>, offset: Int = 0): Boolean {
    val annotated = smileys[offset + range.first]
    return annotated?.end != offset + range.last + 1 || annotated.item != value
}

private fun AnnotatedString.serializableLinks(): List<AnnotatedString.Range<String>> = buildList {
    for (range in getLinkAnnotations(0, length).sortedBy { it.start }) {
        val url = (range.item as? LinkAnnotation.Url)?.url
        val previousEnd = lastOrNull()?.end ?: 0
        if (range.start in previousEnd until range.end && url != null && isSafeBbcodeUrl(url)) {
            add(AnnotatedString.Range(url, range.start, range.end))
        }
    }
}

private fun AnnotatedString.withoutIncompleteSourceLinks(): AnnotatedString {
    val links = getLinkAnnotations(0, length)
    if (links.isEmpty()) return this
    val sources = postSelectionLinks().groupBy { it.start to it.end }
    val removed = links.filterTo(mutableSetOf()) { link ->
        val source = sources[link.start to link.end]?.singleOrNull()?.item
        val url = (link.item as? LinkAnnotation.Url)?.url
        url != null && !isVerbatimLink(link, url, source)
    }
    return if (removed.isEmpty()) this else flatMapAnnotations { range ->
        if (range in removed) emptyList() else listOf(range)
    }
}

private fun AnnotatedString.isVerbatimLink(
    link: AnnotatedString.Range<LinkAnnotation>,
    url: String,
    source: PostSelectionLink?,
): Boolean = source != null && source.url == url && source.verbatimLabel &&
    link.end - link.start == source.end - source.start &&
    !UNFINISHED_ATTRIBUTE.containsMatchIn(text.substring(link.start, link.end))

private fun StringBuilder.appendLinkedText(text: String, links: List<AnnotatedString.Range<String>>) {
    var offset = 0
    for (link in links) {
        append(text, offset, link.start)
        separateUnfinishedAttribute()
        append("[url=").append(link.item).append(']').append(text, link.start, link.end).append("[/url]")
        offset = link.end
    }
    append(text, offset, text.length)
}

private fun isSafeBbcodeUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") &&
        !uri.host.isNullOrBlank() && uri.rawUserInfo == null && '[' !in url && ']' !in url
}

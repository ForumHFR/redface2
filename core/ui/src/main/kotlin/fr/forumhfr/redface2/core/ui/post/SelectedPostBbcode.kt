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
    val visible = texts.map { it.withPostMediaResolved() }
    if (visible.all { it.isBlank() }) return SelectedPostBbcode.Empty

    val bbcode = StringBuilder()
    val selection = SelectionContent()
    var frames = emptyList<PostSelectionFrame>()
    for ((index, fragment) in visible.withIndex()) {
        if (fragment.isEmpty()) continue
        if (fragment.length > QuoteBody.MAX_EXCERPT_BYTES) return SelectedPostBbcode.TooLong
        val block = texts[index].postSelectionBlock()
            ?: return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.MissingBlockProvenance)
        if (fragment.hasAmbiguousLiteral(block.frames)) {
            return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral)
        }
        val links = fragment.serializableLinks()
        val misleading = links.filterTo(mutableSetOf()) { link ->
            isMisleadingLinkLabel(fragment.text.substring(link.start, link.end), link.item)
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
        bbcode.appendLinkedText(fragment.text, links - misleading)
        if (bbcode.length > QuoteBody.MAX_EXCERPT_BYTES) return SelectedPostBbcode.TooLong
        selection.append(fragment.withoutLinks(misleading))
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

private val SMILEY_CANDIDATE = Regex("""\[:[^\[\]]+]|:[A-Za-z0-9_?]+:""")
private val BUILTIN_SMILEY_TOKENS = BUILTIN_HFR_SMILEYS.mapTo(mutableSetOf()) { it.token }

private fun AnnotatedString.hasAmbiguousLiteral(frames: List<PostSelectionFrame>): Boolean {
    val rawText = frames.any { it.tag == PostSelectionTag.Fixed || it.tag == PostSelectionTag.Code }
    return LITERAL_TAG.containsMatchIn(text) || hasUnannotatedSmiley(rawText)
}

private fun AnnotatedString.hasUnannotatedSmiley(rawText: Boolean): Boolean {
    val smileys = postSmileys().associateBy { it.start }
    var match = SMILEY_CANDIDATE.find(text)
    while (match != null) {
        val end = match.range.last + 1
        val annotated = smileys[match.range.first]
        val isSmiley = match.value.startsWith("[:") || (!rawText && match.value in BUILTIN_SMILEY_TOKENS)
        if (isSmiley && (annotated?.end != end || annotated.item != match.value)) return true

        // An unknown candidate can share its last colon with the next builtin, as in the preview.
        match = SMILEY_CANDIDATE.find(text, if (isSmiley) end else match.range.first + 1)
    }
    return false
}

private fun AnnotatedString.serializableLinks(): List<AnnotatedString.Range<String>> {
    val links = getLinkAnnotations(0, length).mapNotNull { range ->
        val url = (range.item as? LinkAnnotation.Url)?.url
        if (range.start < range.end && url != null && isSafeBbcodeUrl(url)) {
            AnnotatedString.Range(url, range.start, range.end)
        } else {
            null
        }
    }.sortedBy { it.start }

    return buildList {
        for (link in links) {
            val previous = lastOrNull()
            if (previous != null && previous.end == link.start && previous.item == link.item) {
                this[lastIndex] = previous.copy(end = link.end)
            } else {
                add(link)
            }
        }
    }
}

private fun AnnotatedString.withoutLinks(removed: Set<AnnotatedString.Range<String>>): AnnotatedString {
    if (removed.isEmpty()) return this
    return flatMapAnnotations { range ->
        val url = (range.item as? LinkAnnotation.Url)?.url ?: return@flatMapAnnotations listOf(range)
        // A serialized link can cover several adjacent ranges after resolving inline media.
        if (removed.any { it.item == url && it.start <= range.start && it.end >= range.end }) {
            emptyList()
        } else {
            listOf(range)
        }
    }
}

private fun StringBuilder.appendLinkedText(text: String, links: List<AnnotatedString.Range<String>>) {
    var offset = 0
    for (link in links) offset = appendLink(text, link, offset)
    append(text, offset, text.length)
}

private fun StringBuilder.appendLink(text: String, link: AnnotatedString.Range<String>, offset: Int): Int {
    val start = maxOf(link.start, offset)
    if (start >= link.end) return offset
    append(text, offset, start)
    separateUnfinishedAttribute()
    append("[url=").append(link.item).append(']').append(text, start, link.end)
    separateUnfinishedAttribute()
    append("[/url]")
    return link.end
}

private const val QUALIFIED_URL = """(?:(?<![a-z0-9+.-])[a-z][a-z0-9+.-]*+://|https?:|(?<!:)//)\S*"""
private const val DOMAIN_PART = """[\p{L}\p{N}](?:[\p{L}\p{N}-]*[\p{L}\p{N}])?"""
// A dotted filename can also be a hostname. Apply the same check to both shapes.
private const val DOMAIN_TLD = """\p{L}{2,}(?![\p{L}\p{M}\p{N}-]|\.[\p{L}\p{M}\p{N}-])"""
private const val DOMAIN_AUTHORITY = """(?:$DOMAIN_PART\.(?=[\p{L}\p{N}]))++$DOMAIN_TLD\.?(?::[0-9]+)?"""
private val ADDRESS_IN_LABEL = Regex(
    """($QUALIFIED_URL)|(?<![\p{L}\p{M}\p{N}.-])($DOMAIN_AUTHORITY)([/?#]\S*)?""",
    RegexOption.IGNORE_CASE,
)

private fun isMisleadingLinkLabel(label: String, target: String): Boolean {
    val uri = URI(target)
    fun differs(address: String) = runCatching { URI(address) }.getOrNull() != uri
    // The preview accepts arbitrary link labels. Check visible addresses even inside prose.
    return ADDRESS_IN_LABEL.findAll(label).any { match ->
        val (qualified, domain, suffix) = match.destructured
        when {
            qualified.startsWith("//") -> differs("${uri.scheme}:$qualified")
            qualified.isNotEmpty() -> differs(qualified)
            suffix.isNotEmpty() -> differs("${uri.scheme}://$domain$suffix")
            else -> !domain.trimEnd('.').equals(uri.rawAuthority.trimEnd('.'), ignoreCase = true)
        }
    }
}

private fun isSafeBbcodeUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") &&
        !uri.host.isNullOrBlank() && uri.rawUserInfo == null && '[' !in url && ']' !in url
}

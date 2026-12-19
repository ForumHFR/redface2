package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import fr.forumhfr.redface2.core.model.BUILTIN_HFR_SMILEYS
import java.net.URI

internal sealed interface SelectedPostBbcode {
    data class Success(val bbcode: String) : SelectedPostBbcode {
        init {
            require(bbcode.isNotBlank())
        }
    }

    data object Empty : SelectedPostBbcode
    data class Refused(val reason: Reason) : SelectedPostBbcode

    enum class Reason {
        AmbiguousLiteral,
        MissingBlockProvenance,
    }
}

/**
 * Serializes the selected fragments in visual order, including for a backwards selection.
 * Frames share their prefix by structural identity, so adjacent spoilers remain distinct.
 */
// Empty and refused captures return directly, including when a later fragment cannot be serialized.
@Suppress("ReturnCount")
internal fun selectedPostBbcode(texts: List<AnnotatedString>): SelectedPostBbcode {
    val visible = texts.map { it.withPostMediaResolved() }
    if (visible.all { it.isBlank() }) return SelectedPostBbcode.Empty

    val bbcode = StringBuilder()
    var frames = emptyList<PostSelectionFrame>()
    for ((index, fragment) in visible.withIndex()) {
        if (fragment.isEmpty()) continue
        val block = texts[index].postSelectionBlock()
            ?: return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.MissingBlockProvenance)
        if (fragment.hasAmbiguousLiteral(block.frames)) {
            return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral)
        }
        val shared = frames.zip(block.frames).takeWhile { (old, new) -> old == new }.size
        bbcode.closeFrames(frames, shared)
        // A fragment boundary must also break any split smiley or literal delimiter.
        if (bbcode.isNotEmpty()) bbcode.append('\n')
        for (frame in block.frames.drop(shared)) bbcode.append(frame.tag.bbcode.openTag)
        bbcode.appendLinkedText(fragment)
        frames = block.frames
    }
    bbcode.closeFrames(frames, 0)
    bbcode.separateUnfinishedAttribute()
    return SelectedPostBbcode.Success(bbcode.toString())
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

private fun StringBuilder.appendLinkedText(fragment: AnnotatedString) {
    val links = fragment.getLinkAnnotations(0, fragment.length).mapNotNull { range ->
        val url = (range.item as? LinkAnnotation.Url)?.url
        if (range.start < range.end && url != null && isSafeBbcodeUrl(url)) {
            AnnotatedString.Range(url, range.start, range.end)
        } else {
            null
        }
    }.sortedBy { it.start }

    var offset = 0
    var pending: AnnotatedString.Range<String>? = null
    for (link in links) {
        val previous = pending
        if (previous != null && previous.end == link.start && previous.item == link.item) {
            pending = previous.copy(end = link.end)
        } else {
            if (previous != null) offset = appendLink(fragment.text, previous, offset)
            pending = link
        }
    }
    pending?.let { offset = appendLink(fragment.text, it, offset) }
    append(fragment.text, offset, fragment.length)
}

private fun StringBuilder.appendLink(text: String, link: AnnotatedString.Range<String>, offset: Int): Int {
    val start = maxOf(link.start, offset)
    if (start >= link.end) return offset
    append(text, offset, start)
    val label = text.substring(start, link.end)
    if (label.isBlank() || isMisleadingLinkLabel(label, link.item)) {
        append(label)
    } else {
        separateUnfinishedAttribute()
        append("[url=").append(link.item).append(']').append(label)
        separateUnfinishedAttribute()
        append("[/url]")
    }
    return link.end
}

private val URL_LABEL = Regex("""(?:[a-z][a-z0-9+.-]*://|https?:)\S*""", RegexOption.IGNORE_CASE)
private val SCHEME_RELATIVE_LABEL = Regex("""//\S+""")
private const val DOMAIN_PART = """[\p{L}\p{N}](?:[\p{L}\p{N}-]*[\p{L}\p{N}])?"""
private const val DOMAIN_AUTHORITY = """(?:$DOMAIN_PART\.)+$DOMAIN_PART\.?(?::[0-9]+)?"""
private val DOMAIN_LABEL = Regex(DOMAIN_AUTHORITY)
private val DOMAIN_WITH_PATH_LABEL = Regex("""$DOMAIN_AUTHORITY[/?#]\S*""")

private fun isMisleadingLinkLabel(label: String, target: String): Boolean {
    val visible = label.trim()
    val uri = URI(target)
    val visibleAddress = when {
        URL_LABEL.matches(visible) -> visible
        SCHEME_RELATIVE_LABEL.matches(visible) -> "${uri.scheme}:$visible"
        DOMAIN_WITH_PATH_LABEL.matches(visible) -> "${uri.scheme}://$visible"
        else -> null
    }
    return if (visibleAddress != null) {
        runCatching { URI(visibleAddress) }.getOrNull() != uri
    } else {
        DOMAIN_LABEL.matches(visible) && !visible.equals(uri.rawAuthority, ignoreCase = true)
    }
}

private fun isSafeBbcodeUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") &&
        !uri.host.isNullOrBlank() && uri.rawUserInfo == null && '[' !in url && ']' !in url
}

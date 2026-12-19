package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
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
        if (fragment.hasAmbiguousLiteral()) {
            return SelectedPostBbcode.Refused(SelectedPostBbcode.Reason.AmbiguousLiteral)
        }
        val shared = frames.zip(block.frames).takeWhile { (old, new) -> old == new }.size
        bbcode.closeFrames(frames, shared)
        if (bbcode.isNotEmpty()) bbcode.append('\n')
        for (frame in block.frames.drop(shared)) bbcode.append(frame.tag.bbcode.openTag)
        bbcode.appendLinkedText(fragment)
        frames = block.frames
    }
    bbcode.closeFrames(frames, 0)
    return SelectedPostBbcode.Success(bbcode.toString())
}

private fun StringBuilder.closeFrames(frames: List<PostSelectionFrame>, shared: Int) {
    for (index in frames.lastIndex downTo shared) append(frames[index].tag.bbcode.closeTag)
}

// Incomplete attributes can consume a generated closing bracket. Keep them out of the excerpt too.
private val LITERAL_DELIMITER = Regex(
    """\[(?:/?[#a-z][#a-z0-9]*(?:]|=[^\]]*(?:]|$))|\*]|:[^\]]*(?:]|$))""",
    RegexOption.IGNORE_CASE,
)

private fun AnnotatedString.hasAmbiguousLiteral(): Boolean {
    val smileyEnds = postSmileys().associate { it.start to it.end }
    return LITERAL_DELIMITER.findAll(text).any { match ->
        smileyEnds[match.range.first] != match.range.last + 1
    }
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
    if (label.isBlank()) {
        append(label)
    } else {
        append("[url=").append(link.item).append(']').append(label).append("[/url]")
    }
    return link.end
}

private fun isSafeBbcodeUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") &&
        !uri.host.isNullOrBlank() && uri.rawUserInfo == null && '[' !in url && ']' !in url
}

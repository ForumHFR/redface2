package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection

internal data class PostExcerptCapture(
    val selection: PostExcerptSelection,
    private val segments: List<AnnotatedString>,
) {
    // Include the complete annotated text so edits under the same segment ID invalidate the capture.
    fun isStillVisible(current: List<AnnotatedString>): Boolean = current.toHashSet().containsAll(segments)
}

/** Match Compose's clipped annotations against the complete selectable captured at click time. */
internal fun capturePostExcerpt(
    selected: List<AnnotatedString>,
    selectable: List<AnnotatedString>,
): PostExcerptCapture? {
    val bySegment = selectable.groupBy { it.postSelectionSegment() }
    val nonEmpty = selected.filter { it.isNotEmpty() }
    val fragments = nonEmpty.mapNotNull { fragment ->
        fragment.postSelectionSegment()?.let { id ->
            bySegment[id]?.singleOrNull()?.let { locateFragment(fragment, it, id) }
        }
    }
    if (fragments.isEmpty() || fragments.size != nonEmpty.size) return null

    val gaps = fragments.zipWithNext().mapNotNull { (left, right) -> left.galleryGapBefore(right) }
    return PostExcerptCapture(
        PostExcerptSelection(fragments.map { it.range }, mediaGaps = gaps),
        fragments.map { it.whole },
    )
}

private fun locateFragment(
    fragment: AnnotatedString,
    whole: AnnotatedString,
    id: PostSelectionSegment,
): CapturedFragment? = uniqueAnnotatedMatch(fragment, whole)?.let {
    toCapturedFragment(whole, id, it, it + fragment.length)
}

// Exhausting the annotation budget leaves the occurrence unproved, even if a candidate matched.
@Suppress("ReturnCount")
private fun uniqueAnnotatedMatch(
    fragment: AnnotatedString,
    whole: AnnotatedString,
): Int? {
    if (fragment.length >= whole.length) return 0.takeIf { whole == fragment }

    val pattern = fragment.text
    val prefixLengths = pattern.prefixLengths()
    var matchedLength = 0
    var matchStart: Int? = null
    var annotationComparisons = 0
    for (index in whole.text.indices) {
        matchedLength = pattern.extendMatch(whole.text[index], matchedLength, prefixLengths)
        if (matchedLength != pattern.length) continue

        if (++annotationComparisons > MAX_ANNOTATION_COMPARISONS) return null
        val end = index + 1
        val start = end - matchedLength
        if (whole.subSequence(start, end) == fragment) {
            if (matchStart != null) return null
            matchStart = start
        }
        // Keep the matched suffix so overlapping occurrences are checked too.
        matchedLength = prefixLengths[matchedLength - 1]
    }
    return matchStart
}

// Knuth–Morris–Pratt reuses the longest matching prefix when a candidate fails.
private fun String.prefixLengths(): IntArray {
    val lengths = IntArray(length)
    for (index in 1 until length) {
        lengths[index] = extendMatch(this[index], lengths[index - 1], lengths)
    }
    return lengths
}

private fun String.extendMatch(char: Char, matchedLength: Int, prefixLengths: IntArray): Int {
    var prefix = matchedLength
    while (prefix > 0 && this[prefix] != char) {
        prefix = prefixLengths[prefix - 1]
    }
    return if (this[prefix] == char) prefix + 1 else prefix
}

private const val MAX_ANNOTATION_COMPARISONS = 64

private fun toCapturedFragment(
    whole: AnnotatedString,
    id: PostSelectionSegment,
    start: Int,
    end: Int,
): CapturedFragment? {
    val first = whole.postBodyOffset(start)
    val last = whole.postBodyOffset(end)
    // ReadingPostCard's fold path carries the page and post identity before the body path.
    val bodyPath = id.path.substringAfter("/body", missingDelimiterValue = id.path)
    return if (first != null && last != null) {
        CapturedFragment(
            PostExcerptRange(bodyPath, id.sourceOffset + first, id.sourceOffset + last),
            whole,
            startsAtEdge = start == 0,
            endsAtEdge = end == whole.length,
        )
    } else {
        null
    }
}

private data class CapturedFragment(
    val range: PostExcerptRange,
    val whole: AnnotatedString,
    val startsAtEdge: Boolean,
    val endsAtEdge: Boolean,
) {
    fun galleryGapBefore(next: CapturedFragment): PostExcerptRange? {
        val acrossGallery = range.path == next.range.path && endsAtEdge && next.startsAtEdge
        return PostExcerptRange(range.path, range.endExclusive, next.range.start)
            .takeIf { acrossGallery && it.start < it.endExclusive }
    }
}

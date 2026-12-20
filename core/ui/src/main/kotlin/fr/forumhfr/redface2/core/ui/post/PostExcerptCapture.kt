package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.text.AnnotatedString
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection

internal data class PostExcerptCapture(
    val selection: PostExcerptSelection,
    val segments: List<AnnotatedString>,
)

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

// Exhausting the comparison budget leaves the occurrence unproved, even if a candidate matched.
@Suppress("ReturnCount")
private fun locateFragment(
    fragment: AnnotatedString,
    whole: AnnotatedString,
    id: PostSelectionSegment,
): CapturedFragment? {
    val lastStart = whole.length - fragment.length
    val first = fragment.text.first()
    var match = whole.text.indexOf(first)
    var matchStart: Int? = null
    var remaining = MAX_OCCURRENCE_COMPARISON_UNITS
    var annotationComparisons = 0
    while (match in 0..lastStart) {
        remaining -= fragment.length
        if (remaining < 0) return null
        if (whole.text.regionMatches(match, fragment.text, 0, fragment.length)) {
            if (++annotationComparisons > MAX_ANNOTATION_COMPARISONS) return null
            if (whole.subSequence(match, match + fragment.length) == fragment) {
                if (matchStart != null) return null
                matchStart = match
            }
        }
        match = whole.text.indexOf(first, match + 1)
    }
    return matchStart?.let { toCapturedFragment(whole, id, it, it + fragment.length) }
}

private const val MAX_OCCURRENCE_COMPARISON_UNITS = 64 * 1024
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

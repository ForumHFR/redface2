package fr.forumhfr.redface2.core.parser

import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptResult
import fr.forumhfr.redface2.core.model.write.PostExcerptResult.Reason
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection
import fr.forumhfr.redface2.core.model.write.QuoteBody

/** Resolves a selection against the source of the same public post. */
class PostExcerptResolver(private val parser: BbcodeContentParser = BbcodeContentParser()) {

    fun resolve(source: String?, displayed: PostContent, selection: PostExcerptSelection): PostExcerptResult {
        if (source.isNullOrBlank()) return PostExcerptResult.Fallback(Reason.SourceUnavailable)

        val sourceAtoms = parser.parseWithSource(source).atoms()
        val authored = sourceAtoms.withSeparators()
        val visible = RenderedExcerptProjection().atoms(displayed).withSeparators()
        val selected = visible.selectedSpan(selection)
        return when {
            selected == null -> PostExcerptResult.Fallback(Reason.AmbiguousAlignment)
            selected.all { visible[it].atom.isBlankText() } -> PostExcerptResult.Fallback(Reason.EmptySelection)
            !authored.alignsWith(visible) -> PostExcerptResult.Fallback(Reason.AmbiguousAlignment)
            !visible.covers(selected, selection) -> PostExcerptResult.Fallback(Reason.UnprovedConstruction)
            authored.subList(selected.first, selected.last + 1).any { it.atom.isUnproved() } ->
                PostExcerptResult.Fallback(Reason.UnprovedConstruction)
            else -> renderExcerpt(source, authored.cut(selected, sourceAtoms, visible))
        }
    }

    private fun renderExcerpt(source: String, slice: List<SpacedAtom>): PostExcerptResult {
        val excerpt = emit(source, slice)
        return when {
            excerpt.encodeToByteArray().size > QuoteBody.MAX_EXCERPT_BYTES ->
                PostExcerptResult.Fallback(Reason.TooLarge)
            excerpt.isBlank() || !roundTrips(excerpt, slice) -> PostExcerptResult.Fallback(Reason.RoundTripMismatch)
            else -> PostExcerptResult.Enriched(QuoteBody.Excerpt(excerpt))
        }
    }

    private fun roundTrips(excerpt: String, slice: List<SpacedAtom>): Boolean {
        // Match the nesting and adjacent closing tag used when the server's quote shell is filled.
        val blocks = parser.parse("[quotemsg=1,1,1]$excerpt[/quotemsg]").blocks
        val quote = blocks.singleOrNull() as? PostBlock.Quote ?: return false
        val reparsed = RenderedExcerptProjection(preview = true).atoms(quote.content).withSeparators()
        return quote.numreponse == 1 && slice.alignsWith(reparsed)
    }
}

private fun ExcerptAtom.isBlankText(): Boolean = key.kind == ExcerptKind.Text && key.value.isBlank()

private data class SpacedAtom(
    val atom: ExcerptAtom,
    val before: List<ExcerptAtom>,
    val atListBoundary: Boolean = false,
)

private fun List<ExcerptAtom>.withSeparators(): List<SpacedAtom> = buildList {
    var before = mutableListOf<ExcerptAtom>()
    for (atom in this@withSeparators) {
        if (atom.isBreak) {
            before += atom
        } else {
            add(SpacedAtom(atom, before))
            before = mutableListOf()
        }
    }
}

/**
 * Every non-break atom is paired from the beginning in order. Never search ahead for the
 * selected text. In addition to equal frame styles, require a bijection of frame identities.
 */
private fun List<SpacedAtom>.alignsWith(other: List<SpacedAtom>): Boolean {
    val frames = AlignedFrames()
    return size == other.size && indices.all { index ->
        val left = this[index]
        val previousRendered = other.getOrNull(index - 1)?.atom
        val right = if (left.atListBoundary) other[index].atPreviewListBoundary(previousRendered) else other[index]
        val previous = getOrNull(index - 1)?.atom
        left.atom.key == right.atom.key && frames.matches(left.atom.frames, right.atom.frames) &&
            left.hasAnchoredSeparators(previous) &&
            right.hasAnchoredSeparators(previousRendered) &&
            separatorsMatch(previous, left, right, frames)
    }
}

// Only an aligned boundary in the displayed selection proves that a preview paragraph gap
// represents two newlines even before [*]. Block images have no paragraph path.
private fun SpacedAtom.atPreviewListBoundary(previous: ExcerptAtom?): SpacedAtom {
    val gap = before.singleOrNull() ?: return this
    val inParagraphs = previous?.location?.path != null && atom.location.path != null
    return if (inParagraphs && gap.key.kind == ExcerptKind.BlockGap) {
        val line = gap.copy(key = ExcerptKey(ExcerptKind.LineBreak, "\n"))
        copy(before = listOf(line, line))
    } else this
}

private class AlignedFrames {
    private val sourceFrames = mutableMapOf<Int, Int>()
    private val renderedFrames = mutableMapOf<Int, Int>()

    fun matches(source: List<ExcerptFrame>, rendered: List<ExcerptFrame>): Boolean =
        source.size == rendered.size && source.indices.all { index ->
            val left = source[index]
            val right = rendered[index]
            left.style == right.style &&
                sourceFrames.getOrPut(left.id) { right.id } == right.id &&
                renderedFrames.getOrPut(right.id) { left.id } == left.id
        }
}

// Every frame emitted with a separator needs an aligned non-break atom beside it.
private fun SpacedAtom.hasAnchoredSeparators(previous: ExcerptAtom?): Boolean = before.all { separator ->
    separator.frames.all { it in atom.frames || previous?.frames?.contains(it) == true }
}

private fun separatorsMatch(
    previous: ExcerptAtom?,
    left: SpacedAtom,
    right: SpacedAtom,
    frames: AlignedFrames,
): Boolean {
    if (previous == null || crossesBlockFrame(previous, left.atom)) return true
    val hasBlockGap = right.before.any { it.key.kind == ExcerptKind.BlockGap }
    val raw = left.atom.frames.any { it.style.isRaw }
    return when {
        raw -> left.before.size == right.before.size
        hasBlockGap -> blockGapMatches(previous, left)
        else -> left.before.size == right.before.size && left.before.indices.all { index ->
            frames.matches(left.before[index].frames, right.before[index].frames)
        }
    }
}

private fun crossesBlockFrame(left: ExcerptAtom, right: ExcerptAtom): Boolean =
    left.frames.filter { it.style.isBlock } != right.frames.filter { it.style.isBlock }

private fun blockGapMatches(previous: ExcerptAtom, next: SpacedAtom): Boolean = when {
    // The preview makes bare images blocks. HFR can render the same image in a paragraph.
    previous.key.kind == ExcerptKind.Image || next.atom.key.kind == ExcerptKind.Image -> true
    // In the DEV captures the opening ul consumes the preceding br at the paragraph edge.
    next.atom.key.kind == ExcerptKind.Bullet -> next.before.size == 1
    // The preview's paragraphs stand for blank lines. Reading also splits after each ul.
    else -> next.before.size == 2
}

private fun List<SpacedAtom>.selectedSpan(selection: PostExcerptSelection): IntRange? {
    val first = selection.ranges.firstOrNull() ?: return null
    val last = selection.ranges.last()
    val start = indexOfFirst { it.atom.location.path == first.path && it.atom.location.range.first == first.start }
    val end = indexOfLast {
        it.atom.location.path == last.path && it.atom.location.range.last + 1 == last.endExclusive
    }
    return (start..end).takeIf { start >= 0 && end >= start }
}

private fun List<SpacedAtom>.covers(span: IntRange, selection: PostExcerptSelection): Boolean {
    val selected = subList(span.first, span.last + 1)
    val ranges = RangeCoverage(selection.ranges)
    val revealedFrames = buildSet {
        for ((atom) in selected) {
            if (atom.key.kind != ExcerptKind.Image && ranges.covers(atom)) addAll(atom.frames)
        }
    }
    val galleries = RangeCoverage(selected.galleryRanges(selection.mediaGaps))
    return selected.all { item ->
        val atom = item.atom
        val inGallery = galleries.covers(atom)
        val covered = ranges.covers(atom)
        when (atom.key.kind) {
            ExcerptKind.Image -> {
                val frameVisible = atom.frames.filter { it.style.isBlock }.all { it in revealedFrames }
                frameVisible && (atom.location.path == null || covered || inGallery)
            }
            ExcerptKind.Text -> covered || (inGallery && atom.key.value == " ")
            else -> covered
        }
    }
}

private fun List<SpacedAtom>.galleryRanges(gaps: List<PostExcerptRange>): List<PostExcerptRange> {
    if (gaps.isEmpty()) return emptyList()
    // Inline images occupy one unit, and each path's offsets are already in reading order.
    val images = asSequence().map { it.atom }
        .filter { it.key.kind == ExcerptKind.Image && it.location.path != null }
        .groupBy({ it.location.path }, { it.location.range.first })
    return gaps.filter { gap ->
        val offsets = images[gap.path].orEmpty()
        val index = offsets.binarySearch { if (it < gap.start) -1 else 1 }.inv()
        offsets.getOrNull(index)?.let { it < gap.endExclusive } == true
    }
}

private class RangeCoverage(ranges: List<PostExcerptRange>) {
    private val byPath = ranges.groupBy { it.path }.mapValues { (_, entries) ->
        var farthestEnd = 0
        entries.sortedBy { it.start }.map { range ->
            farthestEnd = maxOf(farthestEnd, range.endExclusive)
            range.copy(endExclusive = farthestEnd)
        }
    }

    fun covers(atom: ExcerptAtom): Boolean {
        val ranges = byPath[atom.location.path] ?: return false
        val bounds = atom.location.range
        // Use the last start at or before the atom to test coverage by one original range.
        val end = ranges.binarySearch { if (it.start <= bounds.first) -1 else 1 }.inv()
        return end > 0 && ranges[end - 1].endExclusive > bounds.last
    }
}

private fun ExcerptAtom.isUnproved(): Boolean = unproved ||
    frames.any { frame -> frame.style.parameter?.startsWith("mailto:") == true }

private fun List<SpacedAtom>.cut(
    span: IntRange,
    sourceAtoms: List<ExcerptAtom>,
    visible: List<SpacedAtom>,
): List<SpacedAtom> {
    val start = this[span.first].atom.location.range.first
    val end = this[span.last].atom.location.range.last
    val incompleteLinks = mutableSetOf<ExcerptFrame>()
    for (atom in sourceAtoms) {
        val range = atom.location.range
        if (range.first < start || range.last > end) {
            incompleteLinks += atom.frames.filter { it.style.tag == ExcerptTag.Link }
        }
    }
    return span.map { index ->
        val item = this[index]
        val separators = if (index == span.first) emptyList() else item.before.map { it.without(incompleteLinks) }
        val atListBoundary = index != span.first &&
            visible[index].before.any { it.key.kind == ExcerptKind.ListBoundary }
        SpacedAtom(item.atom.without(incompleteLinks), separators, atListBoundary)
    }
}

private fun ExcerptAtom.without(framesToDrop: Set<ExcerptFrame>): ExcerptAtom =
    copy(frames = frames.filterNot { it in framesToDrop })

private fun emit(source: String, slice: List<SpacedAtom>): String = buildString {
    var active = emptyList<ExcerptFrame>()
    for (item in slice) {
        for (atom in item.before + item.atom) {
            val shared = active.zip(atom.frames).takeWhile { (left, right) -> left == right }.size
            for (index in active.lastIndex downTo shared) append(checkNotNull(active[index].tags).close)
            for (index in shared until atom.frames.size) append(checkNotNull(atom.frames[index].tags).open)
            append(source, atom.location.range.first, atom.location.range.last + 1)
            active = atom.frames
        }
    }
    for (frame in active.asReversed()) append(checkNotNull(frame.tags).close)
}

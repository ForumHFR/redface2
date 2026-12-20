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
            !authored.alignsWith(visible) -> PostExcerptResult.Fallback(Reason.AmbiguousAlignment)
            !visible.covers(selected, selection) -> PostExcerptResult.Fallback(Reason.UnprovedConstruction)
            authored.subList(selected.first, selected.last + 1).any { it.atom.isUnproved() } ->
                PostExcerptResult.Fallback(Reason.UnprovedConstruction)
            else -> renderExcerpt(source, authored.cut(selected, sourceAtoms))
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

private data class SpacedAtom(val atom: ExcerptAtom, val before: List<ExcerptAtom>)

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
        val right = other[index]
        left.atom.key == right.atom.key && frames.matches(left.atom.frames, right.atom.frames) &&
            separatorsMatch(getOrNull(index - 1)?.atom, left, right)
    }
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

private fun separatorsMatch(previous: ExcerptAtom?, left: SpacedAtom, right: SpacedAtom): Boolean {
    if (previous == null || crossesBlockFrame(previous, left.atom)) return true
    val hasBlockGap = right.before.any { it.key.kind == ExcerptKind.BlockGap }
    val raw = left.atom.frames.any { it.style.isRaw }
    return when {
        raw -> left.before.size == right.before.size
        hasBlockGap -> blockGapMatches(previous, left)
        else -> left.before.map { it.frames.map(ExcerptFrame::style) } ==
            right.before.map { it.frames.map(ExcerptFrame::style) }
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
    val revealedFrames = selected.mapNotNull { item ->
        item.atom.takeIf { atom -> atom.key.kind != ExcerptKind.Image && selection.covers(atom) }
    }.flatMap { it.frames }.toSet()
    val galleries = selection.mediaGaps.filter { gap ->
        selected.any { it.atom.key.kind == ExcerptKind.Image && gap.covers(it.atom) }
    }
    return selected.all { item ->
        val atom = item.atom
        val inGallery = galleries.any { it.covers(atom) }
        val covered = selection.covers(atom)
        when (atom.key.kind) {
            ExcerptKind.Image -> {
                val frameVisible = atom.frames.filter { it.style.isBlock }.all { it in revealedFrames }
                val bounded = atom.location.path == null || covered || inGallery
                selection.imagesVisible && frameVisible && bounded
            }
            ExcerptKind.Text -> covered || (inGallery && atom.key.value == " ")
            else -> covered
        }
    }
}

private fun PostExcerptSelection.covers(atom: ExcerptAtom): Boolean =
    ranges.any { it.covers(atom) }

private fun PostExcerptRange.covers(atom: ExcerptAtom): Boolean =
    path == atom.location.path && start <= atom.location.range.first && endExclusive > atom.location.range.last

private fun ExcerptAtom.isUnproved(): Boolean = unproved ||
    frames.any { frame -> frame.style.parameter?.startsWith("mailto:") == true }

private fun List<SpacedAtom>.cut(span: IntRange, sourceAtoms: List<ExcerptAtom>): List<SpacedAtom> {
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
        SpacedAtom(item.atom.without(incompleteLinks), separators)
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

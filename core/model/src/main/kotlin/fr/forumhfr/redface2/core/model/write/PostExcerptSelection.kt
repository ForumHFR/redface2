package fr.forumhfr.redface2.core.model.write

/**
 * Transient coordinates in the displayed post body. Paths identify blocks (for example
 * `/q2/0` is the first block inside the third block, a quote, and `s` denotes a spoiler).
 * Offsets are UTF-16 in the block's text, counting a smiley by its token and an inline
 * image as one object character.
 */
data class PostExcerptSelection(
    val ranges: List<PostExcerptRange>,
    val imagesVisible: Boolean,
    /** Gaps bounded by two selected prose segments surrounding a rendered gallery. */
    val mediaGaps: List<PostExcerptRange> = emptyList(),
)

data class PostExcerptRange(val path: String, val start: Int, val endExclusive: Int)

sealed interface PostExcerptResult {
    data class Enriched(val excerpt: QuoteBody.Excerpt) : PostExcerptResult
    data class Fallback(val reason: Reason) : PostExcerptResult

    enum class Reason {
        SourceUnavailable,
        AmbiguousAlignment,
        UnprovedConstruction,
        RoundTripMismatch,
        TooLarge,
    }
}

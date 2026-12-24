package fr.forumhfr.redface2.core.model.write

/** The body to materialize inside the server's citation. */
sealed interface QuoteBody {
    data object Full : QuoteBody
    data object Beginning : QuoteBody

    data class Excerpt(val bbcode: String) : QuoteBody {
        init {
            require(bbcode.isNotBlank()) { "An excerpt must contain BBCode" }
        }

        override fun toString(): String = "Excerpt"
    }

    companion object {
        const val MAX_EXCERPT_BYTES = 16_384
    }
}

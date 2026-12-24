package fr.forumhfr.redface2.core.model.write

/**
 * Server identifiers required to fetch one HFR private-message quote form (#1074).
 *
 * [numreponse] is the cited message id. [ref] is the non-negative value HFR serves in the source
 * page's quote link, including zero for the previous-page recap (#1110). Callers forward it
 * unchanged and hide the quote action when the reference is unavailable.
 */
data class PrivateMessageQuote(
    val numreponse: Int,
    val ref: Int,
) {
    init {
        require(numreponse > 0) { "numreponse must be > 0, was $numreponse" }
        require(ref >= 0) { "ref must be >= 0 for a private-message quote, was $ref" }
    }
}

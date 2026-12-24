package fr.forumhfr.redface2.core.model.write

/**
 * Identifies the exact HFR topic position where `/user/addflag.php` must place a
 * favourite (#986).
 *
 * `addflag.php` only creates favourites : cyan/read drapeaux are HFR side-effects, not a
 * caller-selected type. HFR anchors on [numreponse]. Pass the parsed [page] and [ref]
 * of that post for consistency with the web reader. [ref] is the 1-based rank inside
 * [page]. The category and subcategory can come from the listing for an anonymous page.
 */
data class FlagAddContext(
    val cat: Int,
    val subcat: Int?,
    val topicId: Int,
    val page: Int,
    val numreponse: Int,
    val ref: Int,
    /** 1-based position in the whole topic, when the caller can establish it. */
    val postIndex: Int? = null,
    /** REST listing that supplied the row, when outside the first page of the category. */
    val listingOrigin: ListingOrigin? = null,
) {
    init {
        require(cat >= 0) { "cat must be >= 0, was $cat" }
        require(subcat == null || subcat >= 0) {
            "subcat must be null or >= 0 (SUBCAT_UNKNOWN sentinel rejected), was $subcat"
        }
        require(topicId > 0) { "topicId must be > 0, was $topicId" }
        require(page >= 1) { "page must be >= 1, was $page" }
        require(numreponse > 0) { "numreponse must be > 0, was $numreponse" }
        require(postIndex == null || postIndex >= 1) { "postIndex must be null or >= 1" }
        require(ref >= 1) { "ref must be >= 1, was $ref" }
    }

    /** Listing scope and page, independent of the topic's own subcategory and post page. */
    data class ListingOrigin(val subcat: Int?, val page: Int)
}

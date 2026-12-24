package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.data.forum.RestList
import fr.forumhfr.redface2.core.data.forum.RestListEnvelope
import fr.forumhfr.redface2.core.data.forum.RestTopic
import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.model.FlagFailureKind
import fr.forumhfr.redface2.core.network.FlagReadDeadlineException
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** DTO defaults are convenient elsewhere, but a missing list is not a valid empty flags response. */
internal fun decodeFlagPage(
    json: Json,
    body: String,
    requirePagination: Boolean = false,
): RestListEnvelope<RestTopic> {
    val root = json.parseToJsonElement(body) as? JsonObject
    val resource = root?.get("resource") as? JsonObject
    if (resource == null || "resources" !in resource || "results_count" !in resource) {
        throw SerializationException("Missing flags list schema")
    }
    if (requirePagination && ("page" !in resource || "results_per_page" !in resource)) {
        throw SerializationException("Missing favourite position lookup pagination")
    }
    return json.decodeFromString<RestListEnvelope<RestTopic>>(body)
}

/**
 * HFR may omit session fields on individual topics. A nonempty page needs at least one row with
 * session fields, while a genuine empty bucket has no rows to carry them.
 */
internal fun RestList<RestTopic>.requireFavoriteSource(cat: Int, bucket: String, subcat: Int? = null) {
    val categoryPath = "$CATEGORY_HREF_PREFIX$cat/"
    val scopePath = if (subcat == null) categoryPath else "${categoryPath}subcategories/$subcat/"
    val reason = when {
        href?.substringBefore('?') != "${scopePath}topics/$bucket/" ->
            "Unexpected category or bucket in favourite position lookup"
        resources.any { !it.hasFlagTopicIdentity(cat) } ->
            "Invalid topic identity in favourite position lookup"
        // HFR includes category-wide stickies even on a subcategory listing.
        subcat != null && resources.any { !it.isSticky && it.links.subcategory?.href != scopePath } ->
            "Invalid topic subcategory in favourite position lookup"
        resources.isNotEmpty() && resources.none(RestTopic::hasAuthenticatedFlagFields) ->
            "Missing authenticated fields in favourite position lookup"
        else -> return
    }
    throw SerializationException(reason)
}

private fun RestTopic.hasAuthenticatedFlagFields(): Boolean =
    isRead != null || flagOwntopic != null || lastPosition != null || lastPostReadId != null

internal fun RestTopic.hasFlagTopicIdentity(cat: Int): Boolean =
    id > 0 && links.category?.href?.let(::flagCategoryId) == cat && hasFlagPostIdentity(cat)

private fun RestTopic.hasFlagPostIdentity(cat: Int): Boolean {
    val identity = links.posts?.href?.substringBefore('?')?.let(FLAG_POSTS::matchEntire) ?: return false
    return identity.groupValues[1].toIntOrNull() == cat &&
        identity.groupValues[3].toIntOrNull() == id &&
        hasFlagSubcategoryIdentity(cat, identity.groupValues[2])
}

private fun RestTopic.hasFlagSubcategoryIdentity(cat: Int, postsSubcat: String): Boolean {
    val link = links.subcategory ?: return true
    val identity = link.href?.let(FLAG_SUBCATEGORY::matchEntire)
    val subcat = identity?.groupValues?.get(2)?.toIntOrNull()
    return subcat != null && identity.groupValues[1].toIntOrNull() == cat &&
        (postsSubcat.isEmpty() || postsSubcat.toIntOrNull() == subcat)
}

private const val CATEGORY_HREF_PREFIX = "https://forum.hardware.fr/api/forums/hardwarefr/categories/"
private val FLAG_CATEGORY = Regex(Regex.escape(CATEGORY_HREF_PREFIX) + "([1-9][0-9]*)/")
private val FLAG_SUBCATEGORY = Regex("${FLAG_CATEGORY.pattern}subcategories/([1-9][0-9]*)/")
private val FLAG_POSTS = Regex("${FLAG_CATEGORY.pattern}(?:subcategories/([1-9][0-9]*)/)?topics/([1-9][0-9]*)/posts/")

internal fun flagCategoryId(href: String): Int? = FLAG_CATEGORY.matchEntire(href)?.groupValues?.get(1)?.toIntOrNull()

/** [precedingRows] is supplied when walking a bucket from its first page. */
internal fun RestList<RestTopic>.requireFavoritePage(
    expectedPage: Int,
    paginatedRows: Int,
    precedingRows: Int? = null,
) {
    val offset = (expectedPage - 1L) * resultsPerPage
    val expectedRows = minOf(resultsPerPage.toLong(), (resultsCount - offset).coerceAtLeast(0))
    val validPageSize = resultsPerPage > 0 || (resultsPerPage == 0 && resultsCount == 0)
    val validPage = page == expectedPage && (precedingRows == null || offset == precedingRows.toLong())
    val validRowCounts = resultsCount >= 0 && expectedRows == paginatedRows.toLong()
    if (!validPageSize || !validPage || !validRowCounts) {
        throw SerializationException("Inconsistent pagination in favourite position lookup")
    }
}

internal class FlagPageCapException : IllegalStateException("Flags page limit reached")

internal fun checkFlagSession(expired: AtomicBoolean?) {
    if (expired?.get() == true) throw SessionExpiredException("[redacted]")
}

internal fun Throwable.toFlagFailureKind(): FlagFailureKind = when (this) {
    is SessionExpiredException -> FlagFailureKind.SESSION
    is HfrRestBlockedException -> FlagFailureKind.BLOCKED
    is HfrServerException -> FlagFailureKind.SERVER
    is SerializationException -> FlagFailureKind.SCHEMA
    is FlagPageCapException -> FlagFailureKind.PAGE_CAP
    is FlagReadDeadlineException -> FlagFailureKind.DEADLINE
    is IOException -> FlagFailureKind.NETWORK
    else -> FlagFailureKind.UNKNOWN
}

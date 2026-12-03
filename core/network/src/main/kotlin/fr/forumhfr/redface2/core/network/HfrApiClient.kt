package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.auth.SessionExpiredException
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.network.diagnostics.HfrCallTag
import fr.forumhfr.redface2.core.network.diagnostics.withHfrDiagnostics
import fr.forumhfr.redface2.core.network.qualifiers.AnonymousClient
import fr.forumhfr.redface2.core.network.qualifiers.AuthenticatedClient
import fr.forumhfr.redface2.core.network.qualifiers.HfrBaseUrl
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * REST client for the JSON HFR API exposed at `/webservices/rest_api.php`. Phase 1C-A
 * per ADR-003: the browsing layer (categories, subcategories, topic listings, topic
 * metadata) is fed by this client. HTML scraping via [HfrClient] stays for posts, MPs,
 * mutations and login.
 *
 * URL shape: every call hits `${baseUrl}webservices/rest_api.php?uri=<path>` where the
 * `uri` value is a HATEOAS-style path (e.g. `forums/hardwarefr/categories/`). Query
 * parameters that influence the result (`page`, `results_per_page`) are sent as
 * top-level query parameters, **not** baked into the `uri` value, mirroring what the
 * server contract advertises and what the captured fixtures confirm.
 *
 * The client returns raw JSON [String] for resource decoding in `:core:data`. HTTP
 * failures and REST error envelopes raise [HfrServerException]. Authenticated calls
 * raise [SessionExpiredException] for a login response or a Forbidden envelope on a flag bucket.
 * A 500 envelope on a topic list uses the screen's generic server error message.
 */
@Singleton
class HfrApiClient @Inject constructor(
    @param:AuthenticatedClient private val authenticated: OkHttpClient,
    @param:AnonymousClient private val anonymous: OkHttpClient,
    @param:HfrBaseUrl private val baseUrl: HttpUrl,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val flagReadExecutor: FlagReadExecutor = FlagReadExecutor(FlagReadLimiter(), FlagReadJitter()),
) {

    suspend fun getCategories(useAuth: Boolean = false): String =
        get(uri = CATEGORIES_URI, useAuth = useAuth, flagOperation = FlagReadOperation.CATALOGUE)

    /** Grouped-by-category envelope; this dedicated URI is never decoded as a flat topic list. */
    suspend fun getGlobalFlagTopics(bucket: HfrRestFlagBucket): String = get(
        uri = "forums/hardwarefr/topics/${bucket.uriSegment}/",
        useAuth = true,
        flagOperation = FlagReadOperation.GLOBAL_BUCKET,
    )

    suspend fun getSubcategories(cat: Int): String =
        get(uri = "${CATEGORIES_URI}$cat/subcategories/", useAuth = false)

    /**
     * Fetches a page of topics for `cat` (and optionally `subcat`).
     *
     * `useAuth` has no default — callers must pick explicitly. Authenticated calls
     * surface per-user fields the topic listing UI relies on (`is_read`,
     * `last_post_read_id`, `links.posts.href?page=N` for the last read page),
     * while a future prefetch path that hits `/topics/last/` to warm a cache must
     * stay unauthenticated to avoid mutating the user's drapeaux state.
     */
    suspend fun getTopicList(
        cat: Int,
        subcat: Int?,
        page: Int = 1,
        resultsPerPage: Int = DEFAULT_RESULTS_PER_PAGE,
        useAuth: Boolean,
    ): String {
        require(page >= 1) { "page must be >= 1, got $page" }
        require(resultsPerPage in 1..MAX_RESULTS_PER_PAGE) {
            "resultsPerPage must be in 1..$MAX_RESULTS_PER_PAGE, got $resultsPerPage"
        }
        val uri = if (subcat == null) {
            "${CATEGORIES_URI}$cat/topics/last/"
        } else {
            "${CATEGORIES_URI}$cat/subcategories/$subcat/topics/last/"
        }
        return get(
            uri = uri,
            useAuth = useAuth,
            flagOperation = FlagReadOperation.STICKY_LAST,
            extraParams = mapOf(
                PARAM_PAGE to page.toString(),
                PARAM_RESULTS_PER_PAGE to resultsPerPage.toString(),
            ),
        )
    }

    suspend fun getTopicMetadata(
        cat: Int,
        topicId: Int,
        useAuth: Boolean = false,
    ): String = get(uri = "${CATEGORIES_URI}$cat/topics/$topicId/", useAuth = useAuth)

    /**
     * Per-(sub)category drapeaux endpoint :
     * `forums/hardwarefr/categories/{cat}/topics/{bucket}/` (whole category) or
     * `forums/hardwarefr/categories/{cat}/subcategories/{subcat}/topics/{bucket}/` when
     * [subcat] is non-null. This is the REST equivalent of the web `owntopic=1|2|3` filter
     * (#455): the server returns ONLY the user's flagged topics of that (sub)category, same
     * `[RestListEnvelope]<RestTopic>` shape as the regular listing — contract proven live and
     * by `rest_cat23_participated.json` / `rest_cat13_participated_favorites.json`. The flag
     * buckets are not really paginated server-side (the whole bucket comes back in one page),
     * but [page] / [resultsPerPage] are still sent for symmetry with [getTopicList].
     *
     * `useAuth` defaults to `true` because a flags listing is per-user.
     *
     * The matching grouped global endpoint has a dedicated [getGlobalFlagTopics] method.
     */
    // 6 params: every one maps to a distinct REST URI segment / query param (cat, subcat,
    // bucket, page, results_per_page) plus the auth toggle. They are not a cohesive object
    // and bundling them would obscure the URL contract. Suppressing locally (#455) rather
    // than relaxing the project-wide threshold.
    @Suppress("LongParameterList")
    suspend fun getCategoryFlagTopics(
        cat: Int,
        bucket: HfrRestFlagBucket,
        subcat: Int? = null,
        page: Int = 1,
        resultsPerPage: Int = DEFAULT_RESULTS_PER_PAGE,
        useAuth: Boolean = true,
    ): String {
        require(page >= 1) { "page must be >= 1, got $page" }
        require(resultsPerPage in 1..MAX_RESULTS_PER_PAGE) {
            "resultsPerPage must be in 1..$MAX_RESULTS_PER_PAGE, got $resultsPerPage"
        }
        val uri = if (subcat == null) {
            "${CATEGORIES_URI}$cat/topics/${bucket.uriSegment}/"
        } else {
            "${CATEGORIES_URI}$cat/subcategories/$subcat/topics/${bucket.uriSegment}/"
        }
        return get(
            uri = uri,
            useAuth = useAuth,
            flagOperation = FlagReadOperation.CATEGORY_BUCKET,
            extraParams = mapOf(
                PARAM_PAGE to page.toString(),
                PARAM_RESULTS_PER_PAGE to resultsPerPage.toString(),
            ),
        )
    }

    /**
     * Rewrites a HATEOAS `href` returned by the server (`https://forum.hardware.fr/api/...`)
     * into the actual callable URL on HFR (`/webservices/rest_api.php?uri=...`). Apache on
     * forum.hardware.fr never had the `/api/` rewrite enabled, so any href consumed without
     * this transformation 404s. The rewrite is intentionally strict: only the canonical
     * host + scheme + `/api/` path prefix are accepted, anything else throws.
     *
     * Phase 1C-A keeps this helper around but largely **unused** in production — the
     * mappers are happy to read query params off the raw href string (e.g.
     * `?page=N&results_per_page=M` for the topic listing) and the four high-level
     * `getXxx(...)` methods build URIs deterministically from `cat`/`subcat`. The
     * helper exists for the next slice that follows a HATEOAS link verbatim
     * (e.g. derefing `links.posts.href` to load the actual posts page in REST).
     *
     * @throws IllegalArgumentException if [href] is not a valid HFR HATEOAS link.
     */
    fun rewriteHateoasHref(href: HttpUrl): HttpUrl {
        require(href.scheme == HFR_SCHEME) {
            "Unsupported scheme: ${href.scheme}, expected $HFR_SCHEME"
        }
        require(href.host == HFR_HOST) {
            "Unsupported host: ${href.host}, expected $HFR_HOST"
        }
        require(href.encodedPath.startsWith(HFR_API_PREFIX)) {
            "Unsupported path: ${href.encodedPath}, expected to start with $HFR_API_PREFIX"
        }
        val tail = href.encodedPath.removePrefix(HFR_API_PREFIX)
        // Start the builder from `href` to preserve scheme + host (always
        // forum.hardware.fr / https here per the validations above), independently of
        // any test-time `baseUrl` override pointing to a MockWebServer. The rewrite is
        // a pure transformation: HATEOAS URL on HFR -> callable URL on HFR.
        val builder = href.newBuilder()
            .encodedPath(REST_API_PATH)
            .setEncodedQueryParameter(PARAM_URI, tail)
        for (i in 0 until href.querySize) {
            val name = href.queryParameterName(i)
            val value = href.queryParameterValue(i)
            if (name != PARAM_URI && value != null) {
                builder.addQueryParameter(name, value)
            }
        }
        return builder.build()
    }

    private suspend fun get(
        uri: String,
        useAuth: Boolean,
        extraParams: Map<String, String> = emptyMap(),
        flagOperation: FlagReadOperation? = null,
    ): String {
        val builder = baseUrl.newBuilder()
            .encodedPath(REST_API_PATH)
            .setEncodedQueryParameter(PARAM_URI, uri)
        extraParams.forEach { (name, value) -> builder.addQueryParameter(name, value) }
        val url = builder.build()
        val request = Request.Builder().url(url).get().build().withHfrDiagnostics(currentCoroutineContext())
        val client = if (useAuth) authenticated else anonymous
        val authenticatedFlagBucket = useAuth && flagOperation in FLAG_BUCKET_OPERATIONS
        val session = currentCoroutineContext()[FlagReadSession]
        return if (session == null || flagOperation == null) {
            executeJson(client.newCall(request), useAuth, authenticatedFlagBucket)
        } else {
            flagReadExecutor.execute(client, request, flagOperation, session) {
                executeJson(it, useAuth, authenticatedFlagBucket)
            }
        }
    }

    private suspend fun executeJson(call: Call, useAuth: Boolean, authenticatedFlagBucket: Boolean): String =
        call.executeCancellable { response ->
            readJson(response, response.body.string(), useAuth, authenticatedFlagBucket)
        }

    /** Keep the cancellation bridge alive through both headers and body, as in [HfrClient]. */
    private suspend fun <T> Call.executeCancellable(readResponse: (Response) -> T): T = withContext(ioDispatcher) {
        val call = this@executeCancellable
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching {
                call.request().tag(HfrCallTag::class.java)?.executing()
                call.execute().use(readResponse)
            })
        }
    }

    private fun readJson(response: Response, body: String, useAuth: Boolean, authenticatedFlagBucket: Boolean): String {
        val finalUrl = response.request.url
        if (!response.isSuccessful) {
            throw HfrServerException(code = response.code, url = finalUrl.toString())
        }
        if (useAuth && (finalUrl.isLoginUrl() || body.looksLikeLoginPage())) {
            throw SessionExpiredException(finalUrl.toString())
        }
        checkRestErrorEnvelope(body, finalUrl, authenticatedFlagBucket)
        return body
    }

    /** HFR can signal a REST failure inside an HTTP success. */
    private fun checkRestErrorEnvelope(body: String, url: HttpUrl, authenticatedFlagBucket: Boolean) {
        val envelope = body.smallJsonObject() ?: return
        if (envelope["error"] != JsonPrimitive(true) || envelope["resource"] is JsonObject) return

        val code = (envelope["error_code"] as? JsonPrimitive)?.takeUnless { it.isString }
            ?.content?.toIntOrNull()?.takeIf { it in 100..599 } ?: 500
        val description = (envelope["error_description"] as? JsonPrimitive)?.takeIf { it.isString }
            ?.content?.takeIf { it in KNOWN_ERROR_DESCRIPTIONS } ?: "other"
        if (authenticatedFlagBucket && code == 403 && description == "Forbidden") {
            throw SessionExpiredException(url.toString())
        }
        throw HfrServerException(
            code = code,
            url = url.toString(),
            detailMessage = "HFR REST error envelope $code $description",
        )
    }

    private fun String.smallJsonObject(): JsonObject? {
        if (length > MAX_ERROR_ENVELOPE_CHARS || firstOrNull { !it.isWhitespace() } != '{') return null
        return try {
            Json.parseToJsonElement(this) as? JsonObject
        } catch (_: SerializationException) {
            null // Leave malformed payloads to the resource decoder.
        }
    }

    private fun HttpUrl.isLoginUrl(): Boolean =
        encodedPath.endsWith("/login.php") || encodedPath.endsWith("/login_validation.php")

    private fun String.looksLikeLoginPage(): Boolean {
        val lower = lowercase()
        return "login_validation.php" in lower &&
            "name=\"pseudo\"" in lower &&
            "name=\"password\"" in lower
    }

    private companion object {
        const val HFR_SCHEME = "https"
        const val HFR_HOST = "forum.hardware.fr"
        const val HFR_API_PREFIX = "/api/"
        const val REST_API_PATH = "/webservices/rest_api.php"
        const val CATEGORIES_URI = "forums/hardwarefr/categories/"
        const val PARAM_URI = "uri"
        const val PARAM_PAGE = "page"
        const val PARAM_RESULTS_PER_PAGE = "results_per_page"
        const val DEFAULT_RESULTS_PER_PAGE = 50
        const val MAX_RESULTS_PER_PAGE = 100
        // Captured envelopes are under 100 characters; 1,024 leaves room for longer messages
        // while avoiding a second JSON parse for typical resource lists.
        const val MAX_ERROR_ENVELOPE_CHARS = 1_024
        val FLAG_BUCKET_OPERATIONS = setOf(FlagReadOperation.GLOBAL_BUCKET, FlagReadOperation.CATEGORY_BUCKET)
        val KNOWN_ERROR_DESCRIPTIONS = setOf("Forbidden", "Bad Request", "Internal error", "Not found")
    }
}

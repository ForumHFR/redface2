package fr.forumhfr.redface2.core.network

import androidx.tracing.trace
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.network.qualifiers.AnonymousClient
import fr.forumhfr.redface2.core.network.qualifiers.HfrBaseUrl
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Anonymous topic reads for finding the last post from a category listing (#297). */
@Singleton
class AnonymousTopicPageReader @Inject constructor(
    @AnonymousClient anonymous: OkHttpClient,
    @param:HfrBaseUrl private val baseUrl: HttpUrl,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val client = anonymous.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .addInterceptor(::followTopicRedirects)
        .build()

    suspend fun readPage(cat: Int, post: Int, page: Int): String =
        client.readAnonymousTopicPage(baseUrl.topicPageUrl(cat, post, page), ioDispatcher)

    private fun followTopicRedirects(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var redirects = 0
        while (true) {
            val response = chain.proceed(request)
            if (!response.isRedirect) return response
            request = response.use {
                if (redirects == MAX_REDIRECTS) throw IOException("Anonymous topic redirect limit reached")
                val target = it.header("Location")?.let(request.url::resolve)
                if (target == null || !target.hasSameOrigin(request.url)) {
                    throw IOException("Invalid anonymous topic redirect")
                }
                request.newBuilder().url(target).build()
            }
            redirects++
        }
    }

    private companion object {
        const val MAX_REDIRECTS = 2
    }
}

internal fun HttpUrl.hasSameOrigin(other: HttpUrl): Boolean =
    scheme == other.scheme && host == other.host && port == other.port

internal fun HttpUrl.topicPageUrl(cat: Int, post: Int, page: Int): HttpUrl = newBuilder()
    .addPathSegment("forum2.php")
    .addQueryParameter("config", "hfr.inc")
    .addQueryParameter("cat", cat.toString())
    .addQueryParameter("post", post.toString())
    .addQueryParameter("page", page.toString())
    .build()

internal suspend fun OkHttpClient.readAnonymousTopicPage(url: HttpUrl, ioDispatcher: CoroutineDispatcher): String {
    val request = Request.Builder().url(url).get().build()
    return newDiagnosticCall(request).executeCancellable(ioDispatcher, TOPIC_TRACE_PREFIX) { response ->
        if (!response.isSuccessful) throw HfrServerException(response.code, url.toString())
        trace("$TOPIC_TRACE_PREFIX.body_read") { response.body.string() }
    }
}

// Prefix consumed by `docs/guides/profiling.md`.
internal const val TOPIC_TRACE_PREFIX = "rf2.topic"

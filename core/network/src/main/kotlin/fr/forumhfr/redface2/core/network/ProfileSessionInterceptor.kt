package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
import fr.forumhfr.redface2.core.model.AuthState
import java.net.URLDecoder
import okhttp3.Interceptor
import okhttp3.Response

internal class ProfileRead(val session: AuthState.Authenticated?)

/**
 * Checks the Cookie header after OkHttp has selected the cookies and before it sends the GET.
 * When the session has a userId, every `md_id` present must match it. An absent `md_id` is allowed.
 */
internal class ProfileSessionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val profile = request.tag(ProfileRead::class.java) ?: return chain.proceed(request)
        val headers = request.headers.values("Cookie")
        val cookies = headers.flatMap { it.split(';') }
        val pseudos = cookieValues(cookies, "md_user").filter(String::isNotBlank).map(::decodePseudo).distinct()
        profile.session?.let { session ->
            if (pseudos.singleOrNull() != session.pseudo || !matchesSessionId(cookies, session.userId)) {
                throw ProfileSessionChangedException()
            }
        }

        val outgoing = if (headers.isNotEmpty() && pseudos.isEmpty()) {
            request.newBuilder().removeHeader("Cookie").build()
        } else {
            request
        }
        return chain.proceed(outgoing)
    }

    private fun matchesSessionId(cookies: List<String>, expectedId: Int?): Boolean {
        if (expectedId == null) return true
        return cookieValues(cookies, "md_id").all { it.toIntOrNull() == expectedId }
    }

    private fun cookieValues(cookies: List<String>, name: String): List<String> = cookies
        .filter { it.substringBefore('=').trim() == name }
        .map { it.substringAfter('=', "").trim() }

    private fun decodePseudo(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value.replace('+', ' '))
}

package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
import fr.forumhfr.redface2.core.model.AuthState
import java.net.URLDecoder
import okhttp3.Interceptor
import okhttp3.Response

internal class ProfileRead(val session: AuthState.Authenticated?)

/** Checks the Cookie header after OkHttp has selected the cookies and before it sends the GET. */
internal class ProfileSessionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val profile = request.tag(ProfileRead::class.java) ?: return chain.proceed(request)
        val headers = request.headers.values("Cookie")
        val pseudos = headers.flatMap { it.split(';') }.mapNotNull(::sessionPseudo).distinct()
        if (profile.session != null && pseudos.singleOrNull() != profile.session.pseudo) {
            throw ProfileSessionChangedException()
        }

        val outgoing = if (headers.isNotEmpty() && pseudos.isEmpty()) {
            request.newBuilder().removeHeader("Cookie").build()
        } else {
            request
        }
        return chain.proceed(outgoing)
    }

    private fun sessionPseudo(cookie: String): String? {
        if (cookie.substringBefore('=').trim() != "md_user") return null
        return cookie.substringAfter('=', "").trim().takeIf(String::isNotBlank)?.let(::decodePseudo)
    }

    private fun decodePseudo(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value.replace('+', ' '))
}

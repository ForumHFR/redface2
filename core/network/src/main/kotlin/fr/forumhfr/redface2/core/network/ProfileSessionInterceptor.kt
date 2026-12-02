package fr.forumhfr.redface2.core.network

import okhttp3.Interceptor
import okhttp3.Response

internal object ProfileRead

/** Makes profile reads cookie-free when the jar has cookies left over from an expired session. */
internal class ProfileSessionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.tag(ProfileRead::class.java) == null) return chain.proceed(request)

        val cookies = request.headers.values("Cookie")
        val hasSession = cookies.any { header ->
            header.split(';').any { cookie ->
                cookie.substringBefore('=').trim() == "md_user" &&
                    cookie.substringAfter('=', "").isNotBlank()
            }
        }
        val outgoing = if (cookies.isNotEmpty() && !hasSession) {
            request.newBuilder().removeHeader("Cookie").build()
        } else {
            request
        }
        return chain.proceed(outgoing)
    }
}

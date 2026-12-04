package fr.forumhfr.redface2.core.network

import java.io.IOException
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import okhttp3.Interceptor
import okhttp3.Response

class FlagRemovalAccount(val pseudo: String) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<FlagRemovalAccount>
}

/** Checks the actual outgoing session for a removal confirmed from an owned Flags row. */
internal class FlagRemovalAccountInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val expected = request.tag(FlagRemovalAccount::class.java)
        if (expected != null && request.hfrCookieOwner() != expected.pseudo) {
            throw IOException("HFR account changed before removing a flag")
        }
        return chain.proceed(request)
    }
}

package fr.forumhfr.redface2.core.network

import java.io.IOException
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import okhttp3.Interceptor
import okhttp3.Response

class FlagMutationAccount(val pseudo: String) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<FlagMutationAccount>
}

/** Checks the session selected by the cookie jar for an owned flag mutation. */
internal class FlagMutationAccountInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val expected = request.tag(FlagMutationAccount::class.java)
        if (expected != null && request.hfrCookieOwner() != expected.pseudo) {
            throw IOException("HFR account changed before a flag mutation")
        }
        return chain.proceed(request)
    }
}

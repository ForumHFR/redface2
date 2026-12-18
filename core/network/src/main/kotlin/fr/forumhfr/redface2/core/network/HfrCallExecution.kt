package fr.forumhfr.redface2.core.network

import androidx.tracing.trace
import fr.forumhfr.redface2.core.network.diagnostics.HfrCallTag
import fr.forumhfr.redface2.core.network.diagnostics.withHfrDiagnostics
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal suspend fun OkHttpClient.newDiagnosticCall(request: Request): Call =
    newCall(request.withHfrDiagnostics(currentCoroutineContext()))

/**
 * Runs this blocking call on [ioDispatcher] while the continuation stays cancellable.
 * [Call.cancel] interrupts both a wait for headers and a body read already in progress.
 * The response is closed after [readResponse], including on failure or cancellation.
 */
internal suspend fun <T> Call.executeCancellable(
    ioDispatcher: CoroutineDispatcher,
    tracePrefix: String? = null,
    readResponse: (Response) -> T,
): T = withContext(ioDispatcher) {
    val call = this@executeCancellable
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        continuation.resumeWith(
            runCatching {
                call.request().tag(HfrCallTag::class.java)?.executing()
                val response = if (tracePrefix != null) {
                    trace("$tracePrefix.network") { call.execute() }
                } else {
                    call.execute()
                }
                response.use(readResponse)
            },
        )
    }
}

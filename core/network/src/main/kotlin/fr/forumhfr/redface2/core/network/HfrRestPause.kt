package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.domain.error.HfrRestAvailability
import fr.forumhfr.redface2.core.domain.error.HfrRestBlock
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshClock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import okhttp3.Headers
import okhttp3.Response

/** One process-wide pause for flags inventories and the Diagnostics probe. */
@Singleton
class HfrRestPause @Inject constructor(
    private val clock: Clock,
    private val elapsed: FlagRefreshClock,
) : HfrRestAvailability {
    private val active = MutableStateFlow<Pause?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val block: Flow<HfrRestBlock?> = active.transformLatest { pause ->
        if (pause != null && remainingNanos(pause) > 0) {
            emit(pause.block)
            var remaining = remainingNanos(pause)
            while (remaining > 0) {
                delay(Duration.ofNanos(remaining).toMillis().coerceAtLeast(1))
                remaining = remainingNanos(pause)
            }
        }
        emit(null)
    }.distinctUntilChanged()

    override val probeBlocked: Flow<Boolean> = block.map { it != null }.distinctUntilChanged()

    override fun currentBlock(): HfrRestBlock? = active.value?.takeIf { remainingNanos(it) > 0 }?.block

    /** Recheck a subscribed banner after waking, even if its scheduled delay is still pending. */
    @Synchronized
    fun onForeground() {
        val pause = active.value ?: return
        active.value = pause.takeIf { remainingNanos(it) > 0 }?.let { Pause(it.deadlineNanos, it.block) }
    }

    override suspend fun checkProbeAllowed() = checkAllowed()

    internal fun checkAllowed(purpose: FlagReadPurpose = FlagReadPurpose.INVENTORY) {
        if (purpose == FlagReadPurpose.INVENTORY && currentBlock() != null) throw HfrRestBlockedException()
    }

    @Synchronized
    internal fun recordRefusal(reply: RestReply?) {
        if (reply?.qualifying != true || currentBlock() != null) return
        val now = clock.instant()
        val duration = maxOf(MIN_PAUSE, reply.headers.retryAfterDelay(now))
        active.value = Pause(elapsed.nowNanos() + duration.toNanos(), HfrRestBlock(now.plus(duration), reply.code))
    }

    private fun remainingNanos(pause: Pause): Long = pause.deadlineNanos - elapsed.nowNanos()

    private class Pause(val deadlineNanos: Long, val block: HfrRestBlock)

    companion object {
        private val MIN_PAUSE = Duration.ofSeconds(30)
        private val MAX_PAUSE = Duration.ofMinutes(5)

        internal fun inMemory() = HfrRestPause(Clock.systemUTC(), FlagRefreshClock(System::nanoTime))

        private fun Headers.retryAfterDelay(now: Instant): Duration {
            val value = get("Retry-After").orEmpty()
            return if (value.isNotEmpty() && value.all { it in '0'..'9' }) {
                val seconds = value.trimStart('0').ifEmpty { "0" }.toLongOrNull() ?: MAX_PAUSE.seconds
                Duration.ofSeconds(seconds.coerceAtMost(MAX_PAUSE.seconds))
            } else {
                getInstant("Retry-After")?.let { Duration.between(now, it).coerceIn(Duration.ZERO, MAX_PAUSE) }
                    ?: Duration.ZERO
            }
        }
    }
}

internal data class RestReply(
    val code: Int,
    val successful: Boolean,
    val qualifying: Boolean,
    val headers: Headers,
)

internal val Response.isRestReply: Boolean get() = request.url.encodedPath == "/webservices/rest_api.php"

internal val Response.isRestRateLimited: Boolean get() = isRestReply && code == 429

internal val Response.isApacheForbiddenCandidate: Boolean
    get() = isRestReply && code == 403 &&
        header("Content-Type")?.substringBefore(';')?.trim().equals("text/html", ignoreCase = true)

internal fun Response.restReply(body: String? = null, error: RestErrorEnvelope? = null): RestReply? = if (isRestReply) {
    val qualifies = isRestRateLimited ||
        (isApacheForbiddenCandidate && body?.contains("You don't have permission to access") == true)
    RestReply(code, isSuccessful && error == null, qualifies, headers)
} else {
    null
}

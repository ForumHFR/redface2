package fr.forumhfr.redface2.core.domain.error

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class HfrRestBlock(val until: Instant, val statusCode: Int)

interface HfrRestAvailability {
    val block: Flow<HfrRestBlock?>

    fun currentBlock(): HfrRestBlock?
    /** The current cooldown deadline, cleared on expiry even when no request is made. */
    val blockedUntil: Flow<Instant?> get() = block.map { it?.until }

    /** A fresh deadline check independent of the UI subscription. */
    suspend fun cooldownDeadline(): Instant? = currentBlock()?.until

    /** Diagnostics is unavailable during the same pause as flags inventories. */
    val probeBlocked: Flow<Boolean>

    /** Checks the pause before starting the probe. */
    suspend fun checkProbeAllowed()

    object Available : HfrRestAvailability {
        override val block: Flow<HfrRestBlock?> = flowOf(null)
        override fun currentBlock(): HfrRestBlock? = null
        override val probeBlocked: Flow<Boolean> = flowOf(false)
        override suspend fun checkProbeAllowed() = Unit
    }
}

class HfrRestBlockedException(val statusCode: Int? = null) : IOException(
    statusCode?.let { "HFR REST refused the request (HTTP $it)" } ?: "HFR REST traffic is paused",
)

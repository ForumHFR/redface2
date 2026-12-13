package fr.forumhfr.redface2.core.domain.preferences

import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsContextProvider
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Observe only while reading. Never speculate from a default before DataStore has answered. */
class NeighbourImagePolicy(
    private val modes: Flow<NeighbourImagePreload>,
    private val io: CoroutineDispatcher,
    private val network: NetworkDiagnosticsContextProvider,
) {
    @Inject
    constructor(
        preferences: UserPreferencesRepository,
        @IoDispatcher io: CoroutineDispatcher,
        network: NetworkDiagnosticsContextProvider,
    ) : this(preferences.observeNeighbourImagePreload(), io, network)

    private val changes = callbackFlow {
        val subscription = network.observe { trySend(Unit) }
        trySend(Unit)
        awaitClose { subscription.close() }
    }

    /** A denial cancels the running batch. A new default network can make the same page eligible. */
    fun permittedMode(): Flow<NeighbourImagePreload?> =
        combine(modes, changes) { mode, _ ->
            mode.takeIf { it.allows(network.snapshot().metered) }
        }.distinctUntilChanged().flowOn(io)

    /** Re-check after queueing and between header and pixel requests, even without a callback. */
    suspend fun allowsNow(mode: NeighbourImagePreload): Boolean = withContext(io) {
        mode.allows(network.snapshot().metered)
    }
}

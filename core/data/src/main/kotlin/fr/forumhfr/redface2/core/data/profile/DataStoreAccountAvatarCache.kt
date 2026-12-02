package fr.forumhfr.redface2.core.data.profile

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.profile.AccountAvatarCache
import fr.forumhfr.redface2.core.domain.profile.ProfileRepository
import fr.forumhfr.redface2.core.model.AuthState
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Persists one account's profile lookup, including a successful lookup with no avatar. */
@Singleton
class DataStoreAccountAvatarCache @Inject constructor(
    @param:AccountAvatarDataStore private val store: DataStore<Preferences>,
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
    @ApplicationScope applicationScope: CoroutineScope,
) : AccountAvatarCache {
    private val scope = CoroutineScope(
        applicationScope.coroutineContext + SupervisorJob(applicationScope.coroutineContext[Job]),
    )
    // Serialize disk changes with logout, never hold the lock during a profile GET.
    private val mutex = Mutex()
    private var current: SessionCache? = null

    init {
        scope.launch {
            authRepository.observeAuthState().collect {
                mutex.withLock { synchronizeSession() }
            }
        }
    }

    override suspend fun getAvatarUrl(account: AuthState.Authenticated): String? {
        val keys = account.userId?.let(::AvatarKeys)
        val flight = mutex.withLock {
            val session = synchronizeSession()
            if (keys == null || session.auth != account) return@withLock null

            val now = clock.instant()
            if (session.hasFreshEntryOrBackoff(now)) return session.entry?.url

            // Only the current account can have a flight. Every caller for its userId awaits it.
            session.flight?.takeUnless { it.isCompleted }
                ?: scope.async { fetchAvatar(account, keys, session) }.also { session.flight = it }
        }
        return flight?.await()
    }

    private suspend fun synchronizeSession(): SessionCache {
        // A caller may reach the lock before the observer handles an auth transition.
        val auth = authRepository.observeAuthState().first()
        val previous = current
        if (previous?.auth == auth) return previous

        previous?.flight?.cancel()
        val keys = if (previous == null) (auth as? AuthState.Authenticated)?.userId?.let(::AvatarKeys) else null
        // On startup retain only the current account's old keys. Every later transition drops
        // the prior session's entry and failure backoff, even when the same user signs in again.
        val entry = pruneStore(keys)
        return SessionCache(auth, entry).also { current = it }
    }

    private suspend fun fetchAvatar(
        account: AuthState.Authenticated,
        keys: AvatarKeys,
        session: SessionCache,
    ): String? {
        val result = profileRepository.getProfile(keys.userId, account)
        return mutex.withLock {
            currentCoroutineContext().ensureActive()
            if (current !== session || authRepository.observeAuthState().first() != account) return@withLock null

            result.fold(
                onSuccess = { profile ->
                    val entry = Entry(profile.avatarUrl, clock.instant())
                    session.entry = entry
                    session.failedAt = null
                    writeEntry(keys, entry)
                    entry.url
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    session.failedAt = clock.instant()
                    session.entry?.url
                },
            )
        }
    }

    private suspend fun pruneStore(keys: AvatarKeys?): Entry? = try {
        val preferences = store.edit { stored ->
            if (keys == null || stored[keys.fetchedAt] == null) {
                stored.clear()
            } else {
                val retained = setOf(keys.url, keys.fetchedAt)
                (stored.asMap().keys - retained).forEach { stored.remove(it) }
            }
        }
        keys?.let { retained ->
            preferences[retained.fetchedAt]?.let { millis ->
                Entry(preferences[retained.url], Instant.ofEpochMilli(millis))
            }
        }
    } catch (@Suppress("SwallowedException") error: IOException) {
        null
    }

    private suspend fun writeEntry(keys: AvatarKeys, entry: Entry) {
        try {
            store.edit { stored ->
                stored.clear()
                stored[keys.fetchedAt] = entry.fetchedAt.toEpochMilli()
                entry.url?.let { stored[keys.url] = it }
            }
        } catch (@Suppress("SwallowedException") error: IOException) {
            // The singleton can still serve the successful lookup from memory.
        }
    }

    private class AvatarKeys(val userId: Int) {
        val url = stringPreferencesKey("avatar_url_$userId")
        val fetchedAt = longPreferencesKey("fetched_at_$userId")
    }

    private data class Entry(val url: String?, val fetchedAt: Instant)

    private class SessionCache(val auth: AuthState, var entry: Entry?) {
        var flight: Deferred<String?>? = null
        var failedAt: Instant? = null

        fun hasFreshEntryOrBackoff(now: Instant): Boolean =
            entry?.fetchedAt.isRecent(now, SUCCESS_TTL) || failedAt.isRecent(now, FAILURE_BACKOFF)

        private fun Instant?.isRecent(now: Instant, duration: Duration): Boolean =
            this != null && this <= now && plus(duration).isAfter(now)
    }

    private companion object {
        val SUCCESS_TTL: Duration = Duration.ofHours(24)
        val FAILURE_BACKOFF: Duration = Duration.ofHours(1)
    }
}

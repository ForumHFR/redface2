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
import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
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

/**
 * Persists one account's profile lookup, including a successful lookup with no avatar.
 * A logout can go unobserved if the same account signs back in while the observer waits for the mutex.
 */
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
                mutex.withLock { synchronizeSession(currentAccount()) }
            }
        }
    }

    override suspend fun getAvatarUrl(account: AuthState.Authenticated): String? {
        val keys = account.userId?.let(::AvatarKeys)
        val flight = mutex.withLock {
            val active = currentAccount()
            val session = synchronizeSession(active)
            if (keys == null || active == null || active.userId != keys.userId) return@withLock null

            val now = clock.instant()
            if (session.hasFreshEntryOrBackoff(now)) return session.entry?.url

            // Only the current account can have a flight. Every caller for its userId awaits it.
            session.flight?.takeUnless { it.isCompleted }
                ?: scope.async { fetchAvatar(active, keys, session) }.also { session.flight = it }
        }
        return try {
            flight?.await()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        }
    }

    // Read under the mutex: a caller may reach it before the observer handles an auth transition.
    private suspend fun currentAccount(): AuthState.Authenticated? =
        authRepository.observeAuthState().first() as? AuthState.Authenticated

    private suspend fun synchronizeSession(account: AuthState.Authenticated?): SessionCache {
        val userId = account?.userId
        val previous = current
        val session = if (previous != null && previous.userId == userId) {
            previous
        } else {
            previous?.flight?.cancel()
            // Only startup can reuse a persisted entry. A transition starts with an empty cache.
            val retainedKeys = if (previous == null) userId?.let(::AvatarKeys) else null
            SessionCache(userId, retainedKeys).also { current = it }
        }
        if (!session.storeSynchronized) pruneStore(session)
        return session
    }

    private suspend fun fetchAvatar(
        account: AuthState.Authenticated,
        keys: AvatarKeys,
        session: SessionCache,
    ): String? {
        val result = profileRepository.getProfile(keys.userId, account)
        return mutex.withLock {
            currentCoroutineContext().ensureActive()
            if (current !== session || currentAccount()?.userId != keys.userId) return@withLock null

            result.fold(
                onSuccess = { profile ->
                    val entry = Entry(profile.avatarUrl, clock.instant())
                    session.entry = entry
                    session.failedAt = null
                    writeEntry(keys, entry, session)
                    entry.url
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    if (error !is ProfileSessionChangedException) session.failedAt = clock.instant()
                    session.entry?.url
                },
            )
        }
    }

    private suspend fun pruneStore(session: SessionCache) {
        val keys = session.retainedKeys
        try {
            val preferences = store.edit { stored ->
                if (keys == null || stored[keys.fetchedAt] == null) {
                    stored.clear()
                } else {
                    val retained = setOf(keys.url, keys.fetchedAt)
                    (stored.asMap().keys - retained).forEach { stored.remove(it) }
                }
            }
            if (session.entry == null && keys != null) {
                session.entry = preferences[keys.fetchedAt]?.let { millis ->
                    Entry(preferences[keys.url], Instant.ofEpochMilli(millis))
                }
            }
            session.storeSynchronized = true
        } catch (@Suppress("SwallowedException") error: IOException) {
            // Keep the purge pending for the next cache access or successful replacement write.
        }
    }

    private suspend fun writeEntry(keys: AvatarKeys, entry: Entry, session: SessionCache) {
        try {
            store.edit { stored ->
                stored.clear()
                stored[keys.fetchedAt] = entry.fetchedAt.toEpochMilli()
                entry.url?.let { stored[keys.url] = it }
            }
            session.storeSynchronized = true
        } catch (@Suppress("SwallowedException") error: IOException) {
            // The singleton can still serve the successful lookup from memory.
        }
    }

    private class AvatarKeys(val userId: Int) {
        val url = stringPreferencesKey("avatar_url_$userId")
        val fetchedAt = longPreferencesKey("fetched_at_$userId")
    }

    private data class Entry(val url: String?, val fetchedAt: Instant)

    private class SessionCache(val userId: Int?, val retainedKeys: AvatarKeys?) {
        var storeSynchronized = false
        var entry: Entry? = null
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

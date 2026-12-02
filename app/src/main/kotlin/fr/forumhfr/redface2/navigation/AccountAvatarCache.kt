package fr.forumhfr.redface2.navigation

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.forumhfr.redface2.core.domain.profile.ProfileRepository
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shares the account badge's profile reads across ViewModels and persists successful lookups by user ID. */
@Singleton
class AccountAvatarCache internal constructor(
    private val store: DataStore<Preferences>,
    private val profileRepository: ProfileRepository,
    private val clock: Clock,
) {
    @Inject
    constructor(@ApplicationContext context: Context, profileRepository: ProfileRepository, clock: Clock) : this(
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("account_avatars") }),
        profileRepository,
        clock,
    )

    // Keep the lookup and the fetch in one cancellable section so two ViewModels cannot both miss.
    private val mutex = Mutex()
    private val successfulLookups = mutableMapOf<Int, Entry>()
    private val failedAt = mutableMapOf<Int, Instant>()

    suspend fun getAvatarUrl(userId: Int): String? = mutex.withLock {
        val now = clock.instant()
        if (failedAt[userId]?.plus(FAILURE_BACKOFF)?.isAfter(now) == true) return@withLock null

        val urlKey = stringPreferencesKey("avatar_url_$userId")
        val fetchedAtKey = longPreferencesKey("fetched_at_$userId")
        val cached = successfulLookups[userId] ?: readEntry(urlKey, fetchedAtKey)
        if (cached != null && cached.fetchedAt.plus(SUCCESS_TTL).isAfter(now)) return@withLock cached.url

        val result = profileRepository.getProfile(userId)
        currentCoroutineContext().ensureActive()
        result.fold(
            onSuccess = { profile ->
                val entry = Entry(profile.avatarUrl, clock.instant())
                successfulLookups[userId] = entry
                failedAt.remove(userId)
                writeEntry(urlKey, fetchedAtKey, entry)
                entry.url
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                failedAt[userId] = clock.instant()
                null
            },
        )
    }

    private suspend fun readEntry(urlKey: Preferences.Key<String>, fetchedAtKey: Preferences.Key<Long>): Entry? = try {
        val preferences = store.data.first()
        preferences[fetchedAtKey]?.let { Entry(preferences[urlKey], Instant.ofEpochMilli(it)) }
    } catch (@Suppress("SwallowedException") error: IOException) {
        null
    }

    private suspend fun writeEntry(urlKey: Preferences.Key<String>, fetchedAtKey: Preferences.Key<Long>, entry: Entry) {
        try {
            store.edit { preferences ->
                preferences[fetchedAtKey] = entry.fetchedAt.toEpochMilli()
                if (entry.url == null) preferences.remove(urlKey) else preferences[urlKey] = entry.url
            }
        } catch (@Suppress("SwallowedException") error: IOException) {
            // The singleton still has the successful result for the rest of this process.
        }
    }

    private data class Entry(val url: String?, val fetchedAt: Instant)

    private companion object {
        val SUCCESS_TTL: Duration = Duration.ofHours(24)
        val FAILURE_BACKOFF: Duration = Duration.ofHours(1)
    }
}

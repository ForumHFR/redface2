package fr.forumhfr.redface2.core.data.profile

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.profile.ProfileRepository
import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreAccountAvatarCacheTest {
    @get:Rule val temporary = TemporaryFolder()

    private val firstAccount = AuthState.Authenticated("Member", 42)
    private val nextAccount = AuthState.Authenticated("Other", 43)
    private val authState = MutableStateFlow<AuthState>(firstAccount)
    private val auth = mockk<AuthRepository> { every { observeAuthState() } returns authState }
    private val profiles = mockk<ProfileRepository>()
    private var now = Instant.parse("2026-12-02T10:00:00Z")
    private val clock = mockk<Clock> { every { instant() } answers { now } }

    @Test
    fun `a lookup with no avatar survives reopening the store and expires at 24 hours`() = runTest {
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, null))
        val initialJob = SupervisorJob(backgroundScope.coroutineContext[Job])
        val initialScope = CoroutineScope(backgroundScope.coroutineContext + initialJob)
        val initialCache = cache(store(initialScope), initialScope)

        assertNull(initialCache.getAvatarUrl(firstAccount))
        initialJob.cancelAndJoin()
        val reopened = cache(store(backgroundScope), backgroundScope)

        now = now.plus(Duration.ofHours(24)).minusMillis(1)
        assertNull(reopened.getAvatarUrl(firstAccount))
        coVerify(exactly = 1) { profiles.getProfile(42, firstAccount) }

        now = now.plusMillis(1)
        assertNull(reopened.getAvatarUrl(firstAccount))
        coVerify(exactly = 2) { profiles.getProfile(42, firstAccount) }
    }

    @Test
    fun `an account switch needs only two GETs even when both waiters cancel during the second GET`() = runTest {
        val response = CompletableDeferred<Result<UserProfile>>()
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, "https://img/42.png"))
        coEvery { profiles.getProfile(43, nextAccount) } coAnswers { response.await() }
        val storage = store(backgroundScope)
        val cache = cache(storage, backgroundScope)
        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))

        authState.value = nextAccount
        val firstWaiter = async { cache.getAvatarUrl(nextAccount) }
        val secondWaiter = async { cache.getAvatarUrl(nextAccount) }
        runCurrent()
        coVerify(exactly = 2) { profiles.getProfile(any(), any()) }
        firstWaiter.cancelAndJoin()
        secondWaiter.cancelAndJoin()

        response.complete(Result.success(profile(nextAccount, "https://img/43.png")))
        runCurrent()

        assertEquals("https://img/43.png", storage.data.first()[stringPreferencesKey("avatar_url_43")])
        assertNull(storage.data.first()[longPreferencesKey("fetched_at_42")])
        assertEquals("https://img/43.png", cache.getAvatarUrl(nextAccount))
        coVerify(exactly = 2) { profiles.getProfile(any(), any()) }
    }

    @Test
    fun `another user can load before a cancelled request for the previous user returns`() = runTest {
        val late = CompletableDeferred<Result<UserProfile>>()
        coEvery { profiles.getProfile(42, firstAccount) } coAnswers { withContext(NonCancellable) { late.await() } }
        coEvery { profiles.getProfile(43, nextAccount) } returns
            Result.success(profile(nextAccount, "https://img/43.png"))
        val storage = store(backgroundScope)
        val cache = cache(storage, backgroundScope)
        val previous = async { cache.getAvatarUrl(firstAccount) }
        runCurrent()

        authState.value = nextAccount
        try {
            assertEquals("https://img/43.png", cache.getAvatarUrl(nextAccount))
        } finally {
            late.complete(Result.success(profile(firstAccount, "https://img/42.png")))
        }
        runCurrent()

        assertNull(previous.await())
        assertNull(storage.data.first()[longPreferencesKey("fetched_at_42")])
    }

    @Test
    fun `logout purges the existing entry and a late response cannot restore it`() = runTest {
        val late = CompletableDeferred<Result<UserProfile>>()
        val original = Result.success(profile(firstAccount, "https://img/42.png"))
        coEvery { profiles.getProfile(42, firstAccount) } returns original
        val storage = store(backgroundScope)
        val cache = cache(storage, backgroundScope)
        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        now = now.plus(Duration.ofHours(24))
        coEvery { profiles.getProfile(42, firstAccount) } coAnswers { withContext(NonCancellable) { late.await() } }
        val pending = async { cache.getAvatarUrl(firstAccount) }
        runCurrent()

        authState.value = AuthState.Anonymous
        runCurrent()
        late.complete(original)
        runCurrent()

        assertNull(pending.await())
        assertTrue(storage.data.first().asMap().isEmpty())
        assertNull(cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 2) { profiles.getProfile(any(), any()) }
    }

    @Test
    fun `logout retries a failed disk purge on the next cache read`() = runTest {
        val disk = store(backgroundScope)
        var rejectedPurges = 0
        val storage = object : DataStore<Preferences> by disk {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                disk.updateData { before ->
                    val after = transform(before)
                    if (before.asMap().isNotEmpty() && after.asMap().isEmpty() && rejectedPurges == 0) {
                        rejectedPurges++
                        throw IOException("disk purge failed")
                    }
                    after
                }
        }
        val avatar = "https://img/42.png"
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.success(profile(firstAccount, avatar))
        val cache = cache(storage, backgroundScope)
        assertEquals(avatar, cache.getAvatarUrl(firstAccount))

        authState.value = AuthState.Anonymous
        runCurrent()
        assertEquals(1, rejectedPurges)
        assertEquals(avatar, disk.data.first()[stringPreferencesKey("avatar_url_42")])

        assertNull(cache.getAvatarUrl(firstAccount))
        assertTrue(disk.data.first().asMap().isEmpty())
        coVerify(exactly = 1) { profiles.getProfile(any(), any()) }
    }

    @Test
    fun `renaming an account at the same userId preserves its cached avatar without a GET`() = runTest {
        val avatar = "https://img/42.png"
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.success(profile(firstAccount, avatar))
        val storage = store(backgroundScope)
        val cache = cache(storage, backgroundScope)
        assertEquals(avatar, cache.getAvatarUrl(firstAccount))

        val renamed = firstAccount.copy(pseudo = "Renamed")
        authState.value = renamed
        runCurrent()

        assertEquals(avatar, cache.getAvatarUrl(renamed))
        assertEquals(avatar, storage.data.first()[stringPreferencesKey("avatar_url_42")])
        coVerify(exactly = 1) { profiles.getProfile(any(), any()) }
    }

    @Test
    fun `session rejection can be retried immediately without a backoff`() = runTest {
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.failure(ProfileSessionChangedException())
        val cache = cache(store(backgroundScope), backgroundScope)
        assertNull(cache.getAvatarUrl(firstAccount))

        val avatar = "https://img/42.png"
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.success(profile(firstAccount, avatar))

        assertEquals(avatar, cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 2) { profiles.getProfile(42, firstAccount) }
    }

    @Test
    fun `a failed refresh returns the stale avatar during backoff and sign-in resets the backoff`() = runTest {
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, "https://img/42.png"))
        val cache = cache(store(backgroundScope), backgroundScope)
        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        now = now.plus(Duration.ofHours(24))
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.failure(IOException("profile unavailable"))

        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        now = now.plus(Duration.ofHours(1)).minusMillis(1)
        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 2) { profiles.getProfile(42, firstAccount) }

        authState.value = AuthState.Anonymous
        runCurrent()
        authState.value = firstAccount
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, "https://img/new.png"))

        assertEquals("https://img/new.png", cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 3) { profiles.getProfile(42, firstAccount) }
    }

    @Test
    fun `a failed refresh is retried when the one hour backoff expires`() = runTest {
        coEvery { profiles.getProfile(42, firstAccount) } returns Result.failure(IOException("profile unavailable"))
        val cache = cache(store(backgroundScope), backgroundScope)
        assertNull(cache.getAvatarUrl(firstAccount))

        now = now.plus(Duration.ofHours(1)).minusMillis(1)
        assertNull(cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 1) { profiles.getProfile(42, firstAccount) }

        now = now.plusMillis(1)
        assertNull(cache.getAvatarUrl(firstAccount))
        coVerify(exactly = 2) { profiles.getProfile(42, firstAccount) }
    }

    @Test
    fun `startup drops other accounts and a timestamp in the future requires a refresh`() = runTest {
        val storage = store(backgroundScope)
        storage.edit {
            val future = now.plusSeconds(60).toEpochMilli()
            it[longPreferencesKey("fetched_at_42")] = future
            it[stringPreferencesKey("avatar_url_42")] = "https://img/old.png"
            it[longPreferencesKey("fetched_at_43")] = future
            it[stringPreferencesKey("avatar_url_43")] = "https://img/43.png"
        }
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, "https://img/new.png"))
        val cache = cache(storage, backgroundScope)

        assertEquals("https://img/new.png", cache.getAvatarUrl(firstAccount))
        assertEquals(
            setOf("fetched_at_42", "avatar_url_42"),
            storage.data.first().asMap().keys.map { it.name }.toSet(),
        )
        coVerify(exactly = 1) { profiles.getProfile(42, firstAccount) }
    }

    @Test
    fun `a failed disk write preserves the successful avatar lookup in memory`() = runTest {
        val storage = object : DataStore<Preferences> {
            override val data = MutableStateFlow<Preferences>(emptyPreferences())

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                if (transform(data.value) != data.value) throw IOException("disk write failed")
                return data.value
            }
        }
        coEvery { profiles.getProfile(42, firstAccount) } returns
            Result.success(profile(firstAccount, "https://img/42.png"))
        val cache = cache(storage, backgroundScope)

        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        assertEquals("https://img/42.png", cache.getAvatarUrl(firstAccount))
        assertTrue(storage.data.value.asMap().isEmpty())
        coVerify(exactly = 1) { profiles.getProfile(42, firstAccount) }
    }

    private fun store(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) { temporary.root.resolve("account_avatars.preferences_pb") }

    private fun cache(storage: DataStore<Preferences>, scope: CoroutineScope): DataStoreAccountAvatarCache =
        DataStoreAccountAvatarCache(storage, profiles, auth, clock, scope)

    private fun profile(account: AuthState.Authenticated, avatarUrl: String?): UserProfile = UserProfile(
        userId = requireNotNull(account.userId),
        pseudo = account.pseudo,
        avatarUrl = avatarUrl,
        registeredAt = null,
        postCount = null,
        location = null,
        signatureText = null,
    )
}

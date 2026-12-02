package fr.forumhfr.redface2.core.data.profile

import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.profile.ProfileRepository
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.UserProfile
import fr.forumhfr.redface2.core.network.HfrClient
import fr.forumhfr.redface2.core.parser.HfrParser
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Phase 2 finish (#208) — default implementation of [ProfileRepository].
 *
 * [HfrClient.getProfile] uses the current session (#1689), and [HfrParser.parseUserProfile]
 * parses the response off the main thread. Hardware configurations are fetched anonymously.
 * Full profiles are fetched on demand, and cancellation propagates to the caller.
 */
@Singleton
class DefaultProfileRepository @Inject constructor(
    private val client: HfrClient,
    private val parser: HfrParser,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileRepository {

    override suspend fun getUserConfiguration(pseudo: String): Result<List<String>> =
        withContext(ioDispatcher) {
            val lines = runCatching {
                parser.parseUserConfiguration(client.getUserConfiguration(pseudo))
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                return@withContext Result.failure(error)
            }
            Result.success(lines)
        }

    override suspend fun getProfile(userId: Int, session: AuthState.Authenticated): Result<UserProfile> =
        withContext(ioDispatcher) {
            try {
                val html = client.getProfile(userId, session)
                val profile = parser.parseUserProfile(html, userId)
                Result.success(profile)
            } catch (cancellation: CancellationException) {
                // Cooperative cancellation MUST propagate so the surrounding job
                // can complete cleanly. `runCatching` swallows it ; we do not.
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
                // Catch broad because we want every IO failure, parse failure, Jsoup
                // crash, etc. to surface as Result.failure for the ViewModel. The same
                // suppression is used across :core:data repositories that wrap network
                // + parse pipelines (DefaultReplyRepository, DefaultTopicFormRepository).
                Result.failure(throwable)
            }
        }
}

package fr.forumhfr.redface2.core.domain.profile

import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.UserProfile

/**
 * Phase 2 finish (#208) — domain interface for loading user profiles from
 * `/hfr/profil-{userId}.htm`.
 *
 * Navigation is always [userId]-first: [pseudo] and [avatarUrl] are display
 * hints that can be pre-populated from the topic page before the full profile
 * is loaded, but the canonical key is always the numeric [userId].
 *
 * Profiles are fetched on demand using the current session (#1689).
 */
interface ProfileRepository {
    /**
     * Fetches and parses the profile for user [userId] with [session].
     * A request whose outgoing cookies do not match [session] fails with [ProfileSessionChangedException].
     *
     * Returns a [Result] wrapping [UserProfile] on success, or an exception
     * (typically [java.io.IOException] for network errors or
     * [fr.forumhfr.redface2.core.domain.auth.SessionExpiredException] if the
     * client detects a login page).
     */
    suspend fun getProfile(userId: Int, session: AuthState.Authenticated): Result<UserProfile>

    /**
     * Public hardware configuration from `configuration.php`, independently of the profile load.
     * Lines are decoded and trimmed, with blank lines removed. Empty and unknown users both return
     * an empty list. Transport errors and unexpected HTML return failure; cancellation propagates.
     */
    suspend fun getUserConfiguration(pseudo: String): Result<List<String>>
}

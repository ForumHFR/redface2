package fr.forumhfr.redface2.core.domain.profile

import fr.forumhfr.redface2.core.model.AuthState

/** Shares the account badge's profile lookup across callers for the current HFR account. */
interface AccountAvatarCache {
    suspend fun getAvatarUrl(account: AuthState.Authenticated): String?
}

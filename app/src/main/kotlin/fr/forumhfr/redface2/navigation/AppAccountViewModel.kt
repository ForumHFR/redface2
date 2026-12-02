package fr.forumhfr.redface2.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.model.AuthState
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Issue #198 — single source of truth for the global account menu surfaced from the top-bar
 * slot `topBarActions` of `Drapeaux`, `Forum`, `Recherche` and `Messages` (cf.
 * `RedfaceNavigation.kt`). `ForumCategoryScreen` and `TopicScreen` deliberately stay
 * untouched in this PR — those sub-pages have their own back-stack and the slot integration
 * is tracked as follow-up.
 *
 * Hoisted out of the legacy `FlagsViewModel.logout` / `MessagesViewModel.logout` (both removed
 * by PRs #207 and #198 respectively) so the menu does not depend on whichever tab is
 * currently bound. The logout ordering — clear the per-user flag cache **before** wiping
 * auth — is preserved so a Flags tab recomposed mid-logout never leaks the previous pseudo's
 * CYAN list for a frame. The contract is pinned by `AppAccountViewModelTest`.
 *
 * Lives in `:app/navigation/` rather than `:core:ui` because it owns the Hilt injection of
 * domain repositories. `RedfaceAccountMenu` in `:core:ui` stays pure UI and is fed by this
 * ViewModel's state + callbacks.
 */
@HiltViewModel
class AppAccountViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val flagRepository: FlagRepository,
    private val accountAvatarCache: AccountAvatarCache,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val authState: StateFlow<AuthState?> = authRepository.observeAuthState()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    private val resolvedAvatar = MutableStateFlow<ResolvedAvatar?>(null)

    /**
     * Publish identity and avatar together so the badge never pairs a new account with the previous avatar.
     */
    val accountSession: StateFlow<AccountSession> = combine(authState, resolvedAvatar) { auth, avatar ->
        val avatarUrl = avatar?.takeIf { it.userId == (auth as? AuthState.Authenticated)?.userId }?.url
        AccountSession(auth, avatarUrl)
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AccountSession(auth = null, avatarUrl = null),
        )

    /**
     * #718 — GLOBAL appearance of the top-bar account avatar badge (border + background). Observed
     * directly from the user preferences (NOT routed through the Drapeaux sheet, which is only an
     * editing point) so the badge looks the same on every main screen's top bar. Bundled so
     * [RedfaceAccountMenu] reads ONE value and never flickers between two independently-observed flows.
     */
    val avatarAppearance: StateFlow<AvatarAppearance> = userPreferencesRepository.observeAvatarAppearance()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AvatarAppearance(),
        )

    init {
        observeAvatarForConnectedUser()
    }

    private fun observeAvatarForConnectedUser() {
        viewModelScope.launch {
            authState
                .map { (it as? AuthState.Authenticated)?.userId }
                .distinctUntilChanged()
                // A logout or account switch cancels any in-flight lookup for the previous user.
                .collectLatest { userId ->
                    resolvedAvatar.value = null
                    if (userId != null) fetchAvatar(userId)
                }
        }
    }

    private suspend fun fetchAvatar(userId: Int) {
        // A profile request uses the session and leaves topic flags untouched. The shared cache
        // limits reads across ViewModel instances, and the badge falls back to the pseudo initial.
        val avatar = accountAvatarCache.getAvatarUrl(userId)
        currentCoroutineContext().ensureActive()
        resolvedAvatar.value = ResolvedAvatar(userId, avatar)
    }

    fun logout() {
        viewModelScope.launch {
            // Drop the per-user cache BEFORE flipping auth state so any recomposing tab
            // cannot re-render the previous user's content for a frame. The ordering is
            // verrouillé par `AppAccountViewModelTest`.
            flagRepository.clearSessionCache()
            authRepository.logout()
        }
    }

    data class AccountSession(val auth: AuthState?, val avatarUrl: String?)

    private data class ResolvedAvatar(val userId: Int, val url: String?)
}

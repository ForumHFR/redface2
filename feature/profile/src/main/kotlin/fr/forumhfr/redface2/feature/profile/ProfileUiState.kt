package fr.forumhfr.redface2.feature.profile

import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.model.UserProfile

/**
 * Phase 2 finish (#208) — MVI state / intent / effect for the profile feature.
 *
 * Navigation is always userId-first: [pseudo] and [avatarUrl] may be pre-populated
 * from the topic page as display hints before the full profile loads. The canonical
 * key is always [userId].
 */
data class ProfileUiState(
    val userId: Int,
    /**
     * Hint populated immediately from the topic page tap site. Shown while [mode]
     * is [Mode.Loading] so the sheet / page renders a readable placeholder.
     */
    val pseudoHint: String,
    /**
     * Hint populated immediately from the topic page avatar. Shown as the avatar
     * placeholder image while [mode] is [Mode.Loading].
     */
    val avatarUrlHint: String?,
    val mode: Mode,
    /**
     * #509 — whether this user is currently on the local blacklist. Driven by the repository's
     * `observeBlockedCanonicals` flow so the « Masquer / Ne plus masquer » button label always
     * reflects the live state (including a toggle made from the post menu while the sheet is open).
     */
    val isBlocked: Boolean = false,
    /** #509 — a blacklist write is in flight; the toggle button is disabled to prevent a double-tap. */
    val isUpdatingBlocked: Boolean = false,
    /**
     * #509 — `true` when the previewed user is the logged-in user. The blacklist toggle is hidden then,
     * for parity with the post menu (which hides « Masquer » on one's own posts — blacklisting oneself
     * is pointless).
     */
    val isOwnProfile: Boolean = false,
    /** #1467 — null when closed; the anonymous load starts only on an explicit request. */
    val configurationSheet: ConfigurationSheet? = null,
) {
    /** #509 — the blacklist toggle is shown only on someone else's profile, and gated by its own write. */
    val canToggleBlocked: Boolean get() = !isOwnProfile && !isUpdatingBlocked

    sealed interface ConfigurationSheet {
        data object Loading : ConfigurationSheet
        data class Loaded(val lines: List<String>) : ConfigurationSheet
        data object Error : ConfigurationSheet
    }

    sealed interface Mode {
        data object Loading : Mode

        sealed interface Failure : Mode

        data object SignInRequired : Failure

        data class Loaded(
            val profile: UserProfile,
        ) : Mode

        /**
         * Review feedback I7: the ViewModel must not own the user-visible string.
         * It surfaces the classified [HfrErrorKind] (and optionally the originating
         * [Throwable] for diagnostics) and the UI maps it to a localised
         * `stringResource(...)` — the shared `:core:ui` labels for ServerDown /
         * Network (#324), the feature's generic string for Other. This keeps
         * `:feature:profile` layer-clean and i18n-ready.
         */
        data class Error(
            val kind: HfrErrorKind,
            val cause: Throwable? = null,
        ) : Failure
    }

    companion object {
        fun initial(userId: Int, pseudoHint: String, avatarUrlHint: String?): ProfileUiState =
            ProfileUiState(
                userId = userId,
                pseudoHint = pseudoHint,
                avatarUrlHint = avatarUrlHint,
                mode = Mode.Loading,
            )
    }
}

sealed interface ProfileIntent {
    data object Retry : ProfileIntent

    data object RetryConfiguration : ProfileIntent

    data object RequestConfiguration : ProfileIntent

    data object DismissConfiguration : ProfileIntent

    /** #509 — add or remove this user from the local blacklist (toggles on [ProfileUiState.isBlocked]). */
    data object ToggleBlocked : ProfileIntent
}

/**
 * One-shot side effects produced by [ProfileViewModel].
 * Currently no effects are needed for the MVP — navigation to the full profile
 * page is handled by the bottom sheet's « Voir le profil complet » button callback
 * hoisted to `:app`.
 */
sealed interface ProfileEffect

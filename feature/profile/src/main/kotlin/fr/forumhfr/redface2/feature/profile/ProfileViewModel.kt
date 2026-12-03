package fr.forumhfr.redface2.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.blacklist.BlacklistRepository
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.profile.ProfileRepository
import fr.forumhfr.redface2.core.domain.profile.ProfileSessionChangedException
import fr.forumhfr.redface2.core.model.AuthState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Phase 2 finish (#208) — ViewModel for the user profile feature.
 *
 * Fetches the user profile from [ProfileRepository] and exposes [ProfileUiState]
 * to the UI. Does **not** own the navigation decision to open the full page — that
 * is hoisted to `:app` via a callback on the bottom sheet composable, keeping the
 * feature module navigation-graph-free.
 *
 * Uses `@AssistedInject` so that [userId], [pseudoHint], and [avatarUrlHint] can be
 * supplied at construction time by the Compose caller (`hiltViewModel(creationCallback
 * = { factory -> factory.create(...) })`), while [profileRepository] is injected by
 * Hilt's usual component binding.
 *
 * Review feedback I7/I8: error states surface the classified `HfrErrorKind` (the UI
 * resolves the user-visible string via `stringResource`) and a [loadJob] is held so
 * concurrent Retry taps cancel the previous in-flight load.
 */
@HiltViewModel(assistedFactory = ProfileViewModel.Factory::class)
class ProfileViewModel @AssistedInject constructor(
    private val profileRepository: ProfileRepository,
    private val blacklistRepository: BlacklistRepository,
    private val authRepository: AuthRepository,
    @Assisted("userId") private val userId: Int,
    @Assisted("pseudoHint") private val pseudoHint: String,
    @Assisted("avatarUrlHint") private val avatarUrlHint: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ProfileUiState.initial(userId, pseudoHint, avatarUrlHint),
    )
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    /**
     * #509 — canonical key of the previewed user. [pseudoHint] is the post author pseudo from the tap
     * site (always present, and the same identity the post menu blocks), so matching the blacklist on
     * its canonical form keeps the two entry points in sync.
     */
    private val pseudoCanonical = canonicalizePseudo(pseudoHint)

    /**
     * The current session's load job. Cancelled on Retry or an identity change.
     * Keeping the completed job avoids fetching again when the same sheet is reopened.
     * The same account can reopen an already loaded public member profile after local cookie expiry.
     */
    private var loadJob: Job? = null
    private var configurationJob: Job? = null
    /** Tracks profile composition, independently of Activity visibility. */
    private var isOpen = false
    private var authState: AuthState? = null
    private var configurationSession: Any? = null

    init {
        observeBlacklist()
        observeAuthState()
    }

    fun onIntent(intent: ProfileIntent) {
        when (intent) {
            ProfileIntent.Retry -> (authState as? AuthState.Authenticated)?.let(::loadProfile)
            ProfileIntent.RequestConfiguration -> onConfigurationRequested()
            ProfileIntent.DismissConfiguration -> onConfigurationDismissed()
            ProfileIntent.RetryConfiguration -> onConfigurationRetry()
            ProfileIntent.ToggleBlocked -> toggleBlocked()
        }
    }

    /** The Activity can retain this VM; opening the profile never requests configuration.php. */
    fun onOpened() {
        isOpen = true
        reloadAfterSignIn()
    }

    fun onClosed() {
        isOpen = false
        onConfigurationDismissed()
    }

    fun onConfigurationRequested() {
        if (_state.value.configurationSheet != null) return
        requestConfiguration()
    }

    /** Invalidate before cancelling, including a repository response that ignores cancellation. */
    fun onConfigurationDismissed() {
        cancelConfigurationLoad()
        _state.update { it.copy(configurationSheet = null) }
    }

    private fun cancelConfigurationLoad() {
        configurationSession = null
        configurationJob?.cancel()
        configurationJob = null
    }

    fun onConfigurationRetry() {
        if (_state.value.configurationSheet == null) return
        requestConfiguration()
    }

    private fun requestConfiguration() {
        val profile = (_state.value.mode as? ProfileUiState.Mode.Loaded)?.profile ?: return
        val usablePseudo = profile.pseudo.isNotBlank() && profile.pseudo != "?"
        if (isOpen && profile.hasHardwareConfiguration && usablePseudo) {
            loadConfiguration(profile.pseudo)
        }
    }

    /**
     * Keeps [ProfileUiState.isBlocked] in sync with the live blacklist. `observeBlockedCanonicals`
     * emits its current value immediately (documented contract), so the button renders the right label
     * from the first frame, and flips if the same user is (un)blocked elsewhere while the sheet is open.
     */
    private fun observeBlacklist() {
        viewModelScope.launch {
            blacklistRepository.observeBlockedCanonicals().collect { blocked ->
                _state.update { it.copy(isBlocked = pseudoCanonical in blocked) }
            }
        }
    }

    /**
     * #509 — flags the previewed user as the logged-in user, so the blacklist toggle is hidden on one's
     * OWN profile (parity with the post menu, which sets `onToggleBlockAuthor = null` for `isOwnPost` —
     * « blacklisting oneself is pointless »). Matched on the numeric id when HFR provided it, else on the
     * canonical pseudo. `observeAuthState` emits immediately and on every login/logout (cold flow).
     */
    private fun observeAuthState() {
        viewModelScope.launch {
            authRepository.observeAuthState().collect(::onAuthChanged)
        }
    }

    private fun onAuthChanged(auth: AuthState) {
        if (auth == authState) return
        val sameAccount = authState.isSameAccount(auth)
        authState = auth

        val own = auth is AuthState.Authenticated &&
            (auth.userId == userId || canonicalizePseudo(auth.pseudo) == pseudoCanonical)
        if (sameAccount) {
            _state.update { it.copy(isOwnProfile = own) }
            return
        }

        loadJob?.cancel()
        loadJob = null
        cancelConfigurationLoad()

        val mode = if (auth == AuthState.Anonymous) ProfileUiState.Mode.SignInRequired else ProfileUiState.Mode.Loading
        _state.update { it.copy(mode = mode, isOwnProfile = own, configurationSheet = null) }
        reloadAfterSignIn()
    }

    private fun reloadAfterSignIn() {
        if (isOpen && loadJob == null) {
            (authState as? AuthState.Authenticated)?.let(::loadProfile)
        }
    }

    private fun toggleBlocked() {
        // Guard re-entrancy: `isBlocked` only flips once the store write lands and `observeBlacklist`
        // re-emits, so without this a rapid double-tap reads the same stale value twice and fires the
        // same direction twice (block+block) instead of toggling. The button is also disabled while
        // `isUpdatingBlocked` (see ProfilePreviewSheet) — this is the model-side backstop.
        if (_state.value.isUpdatingBlocked) return
        val wasBlocked = _state.value.isBlocked
        _state.update { it.copy(isUpdatingBlocked = true) }
        viewModelScope.launch {
            try {
                if (wasBlocked) {
                    blacklistRepository.unblock(pseudoHint)
                } else {
                    blacklistRepository.block(pseudoHint)
                }
                // `isBlocked` is not flipped here: the `observeBlacklist` collector is the single source
                // of truth and updates it once the store write lands.
            } finally {
                _state.update { it.copy(isUpdatingBlocked = false) }
            }
        }
    }

    private fun loadProfile(session: AuthState.Authenticated) {
        // Review feedback I8: cancel any in-flight load before starting a new one.
        // Without this, a tap-spam on « Réessayer » fans out N concurrent coroutines
        // and the slowest one wins the race to update _state.
        if (!isOpen) return
        loadJob?.cancel()
        _state.update { it.copy(mode = ProfileUiState.Mode.Loading) }
        loadJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val result = profileRepository.getProfile(userId, session)
            currentCoroutineContext().ensureActive()
            // The cookie jar may have changed before the long-lived collector was scheduled.
            val current = authRepository.observeAuthState().first()
            currentCoroutineContext().ensureActive()
            onAuthChanged(current)
            if (!session.isSameAccount(current)) return@launch
            val mode = result.fold(
                onSuccess = { profile -> ProfileUiState.Mode.Loaded(profile) },
                onFailure = ::profileFailure,
            )
            _state.update { it.copy(mode = mode) }
        }
        loadJob?.start()
    }

    private fun profileFailure(error: Throwable): ProfileUiState.Mode =
        when (error) {
            is CancellationException -> throw error
            is ProfileSessionChangedException -> ProfileUiState.Mode.Error(kind = HfrErrorKind.Other, cause = error)
            else -> ProfileUiState.Mode.Error(kind = classifyHfrError(error), cause = error)
        }

    private fun loadConfiguration(pseudo: String) {
        val session = Any()
        configurationSession = session
        configurationJob?.cancel()
        _state.update { it.copy(configurationSheet = ProfileUiState.ConfigurationSheet.Loading) }
        configurationJob = viewModelScope.launch {
            val result = profileRepository.getUserConfiguration(pseudo)
            currentCoroutineContext().ensureActive()
            if (session !== configurationSession) return@launch
            result.fold(
                onSuccess = { lines ->
                    _state.update { it.copy(configurationSheet = ProfileUiState.ConfigurationSheet.Loaded(lines)) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _state.update { it.copy(configurationSheet = ProfileUiState.ConfigurationSheet.Error) }
                },
            )
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("userId") userId: Int,
            @Assisted("pseudoHint") pseudoHint: String,
            @Assisted("avatarUrlHint") avatarUrlHint: String?,
        ): ProfileViewModel
    }

}

private fun AuthState?.isSameAccount(other: AuthState): Boolean =
    this is AuthState.Authenticated && other is AuthState.Authenticated &&
        if (userId != null || other.userId != null) userId == other.userId else pseudo == other.pseudo

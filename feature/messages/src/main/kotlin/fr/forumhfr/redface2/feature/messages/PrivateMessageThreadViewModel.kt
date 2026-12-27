package fr.forumhfr.redface2.feature.messages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.author.AuthorRoleRepository
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.blacklist.BlacklistRepository
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.editor.EditorDraftSession
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.media.ImageSaveException
import fr.forumhfr.redface2.core.domain.media.PostImageSaver
import fr.forumhfr.redface2.core.domain.messages.MessagesRepository
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageReadPositionStore
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.mpstorage.MpStorageLocationStore
import fr.forumhfr.redface2.core.domain.mpstorage.MpStorageRepository
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.write.PrivateMessageWriteRepository
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.model.mpstorage.MpStorageFlagEntry
import fr.forumhfr.redface2.core.model.write.PrivateMessageQuote
import fr.forumhfr.redface2.core.model.write.PrivateMessageReplyContext
import fr.forumhfr.redface2.core.model.write.PostSubmitOperation
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyForm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

/**
 * ViewModel for one private-message conversation. Receives its route arguments via Hilt
 * assisted injection ([PrivateMessageThreadRequest]), mirroring [TopicViewModel]. Loads the
 * requested page through the session-cache-then-network stream. Route arguments deliberately exclude
 * subject/correspondent so stale Navigation state cannot expose private metadata after logout.
 */
@HiltViewModel(assistedFactory = PrivateMessageThreadViewModel.Factory::class)
// Assisted route + one injected collaborator per independent thread concern; the image saver reuses
// this existing lifecycle/effect owner instead of introducing the duplicate ViewModel rejected for #1051.
// #221 tipped it over LargeClass with the best-effort staff loader ; splitting the thread hub is a
// separate refactor, tracked rather than forced by this feature (same posture as TopicViewModel).
@Suppress("LongParameterList", "LargeClass")
class PrivateMessageThreadViewModel @AssistedInject constructor(
    @Assisted private val request: PrivateMessageThreadRequest,
    private val repository: MessagesRepository,
    private val authRepository: AuthRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val blacklistRepository: BlacklistRepository,
    private val authorRoleRepository: AuthorRoleRepository,
    private val readPositionStore: PrivateMessageReadPositionStore,
    private val mpStorageRepository: MpStorageRepository,
    private val writeRepository: PrivateMessageWriteRepository,
    private val postImageSaver: PostImageSaver,
    private val draftStore: EditorDraftStore,
    private val mpStorageLocationStore: MpStorageLocationStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private var preparingReplyQuotes = false

    internal fun enqueueQuote(selection: QuoteSelection, onReady: (Int, PrivateMessageQuote) -> Unit) {
        val (page, numreponse, ref) = selection.locator
        if (ref == null) return
        val quote = PendingInlineQuoteRequest.Quote(numreponse, page, ref, selection.body)
        enqueueQuotes(listOf(quote)) { onReady(page, PrivateMessageQuote(numreponse, ref)) }
    }

    /**
     * ED-132 — persist Q before navigation; opening or recreating the reply never enqueues a route
     * snapshot. Ignore further quote actions while preparing the reply. A failed write keeps the
     * reader on the thread and says so, like the topic handoff.
     */
    fun enqueueQuotes(quotes: List<PendingInlineQuoteRequest.Quote>, onReady: () -> Unit) {
        if (quotes.isEmpty() || preparingReplyQuotes) return
        preparingReplyQuotes = true
        viewModelScope.launch {
            try {
                val written = try {
                    persistQuoteRequest(PendingInlineQuoteRequest.privateMessage(request.threadId, quotes))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: IllegalArgumentException) {
                    false
                } catch (_: java.io.IOException) {
                    false
                }
                if (written) onReady() else _effects.send(PrivateMessageThreadEffect.QuotePreparationFailed)
            } finally {
                preparingReplyQuotes = false
            }
        }
    }

    private suspend fun persistQuoteRequest(pending: PendingInlineQuoteRequest): Boolean {
        val drafts = EditorDraftSession(draftStore, pending.key)
        drafts.load()
        val owner = drafts.owner
        var result = drafts.enqueueInlineQuoteRequest(pending)
        // The reply autosave may have flushed between load and enqueue. Retry once on a fresh row.
        if (result is EditorDraftStore.StoreWriteResult.Conflict) {
            drafts.load()
            result = if (drafts.owner == owner) drafts.enqueueInlineQuoteRequest(pending) else {
                EditorDraftStore.StoreWriteResult.OwnerChanged
            }
        }
        return result is EditorDraftStore.StoreWriteResult.Written && drafts.ownsCurrentAccount()
    }

    private val _state = MutableStateFlow(PrivateMessageThreadUiState.initial(request))
    val state: StateFlow<PrivateMessageThreadUiState> = _state.asStateFlow()

    private val _effects: Channel<PrivateMessageThreadEffect> = Channel(capacity = Channel.BUFFERED)
    val effects: Flow<PrivateMessageThreadEffect> = _effects.receiveAsFlow()

    // A new page load (or retry) cancels the previous in-flight one so a stale result cannot
    // overwrite the page the user is actually on.
    private var loadJob: Job? = null
    // ADR-013 decision 3 — one structured group owns both adjacent authenticated prefetches. The
    // Compose lifecycle gate controls [pageActive]; the ViewModel remains retained off-screen.
    private var prefetchJob: Job? = null
    private var prefetchedGroup: PrivateMessagePrefetchGroup? = null
    // The initial load may finish before the first RESUME. Only false means we left.
    private var pageActive: Boolean? = null
    // #430 — single in-flight position write, latest-wins (cf. savePosition).
    private var saveJob: Job? = null
    private var authenticatedPseudo: String? = null
    // #509/#1050 — unlike the global render preferences, the blacklist snapshot is session-owned.
    // Its collector is restarted after login/account switch so the new session obtains a fresh
    // repository snapshot instead of reusing the previous session's in-memory entries.
    private var blacklistJob: Job? = null
    private var blockedAuthorsAddedAt: Map<String, Long>? = null
    // #221 — global, public and render-only: it survives private-session resets and account changes.
    private var staffByPseudo: Map<String, AuthorRole> = emptyMap()

    /**
     * #1040 lot 6 — reading anchors belong to the retained DISPLAY session, never to the shared
     * cache. Only [reportPageAnchor] / explicit departure captures write this map; prefetch has no
     * path to it. Logout and direct account switches clear the whole map in [clearPrivateState].
     */
    private val pageAnchors = mutableMapOf<Int, PrivateMessageScrollAnchor>()

    /**
     * One landing owner for cited messages, restored anchors and default-top arrivals. The owner is
     * sealed to `(generation, account, requested page)`; a newer load replaces it before the old
     * coroutine can publish. The public [PrivateMessagePageLanding] uses the PARSED page and is
     * published atomically with Content, then compare-and-cleared by [acknowledgePageLanding].
     */
    private var landingGeneration: Int = 0
    private var pendingNetworkGeneration: Int? = null
    /** Request of the latest [loadJob]: a departure cancels the job and keeps this for the return. */
    private var runningLoad: (() -> Unit)? = null
    private var runningEditEventId: Long? = null
    /** HFR marks a conversation read on every GET, so none runs while it is hidden. */
    private var deferredLoad: (() -> Unit)? = null
    private var pendingPageLanding: ArmedPageLanding? = null
    private var activeLoadOwner: PageLandingOwner? = null

    private data class PageLandingOwner(
        val generation: Int,
        val account: String,
        val page: Int,
    )

    private data class ArmedPageLanding(
        val landing: PrivateMessagePageLanding,
        val owner: PageLandingOwner,
    )

    private sealed interface LandingRequest {
        data object None : LandingRequest
        data object RestoreOrTop : LandingRequest
        data class CitedMessage(val numreponse: Int) : LandingRequest
    }

    /** Last opaque editor event consumed by this retained ViewModel; prevents recomposition replay. */
    private var lastSubmitEventId: Long? = null

    // #612 — participant roster. Single in-flight fetch (dedup on rapid taps / recomposition) and a
    // memory cache for the life of the screen: re-opening the sheet reuses the parsed list without a
    // second network round-trip. `null` means « not yet loaded ».
    private var rosterJob: Job? = null
    private var cachedRosterForm: ReplyForm? = null

    private val editAcknowledgements = PrivateMessageEditAcknowledgements(savedStateHandle, viewModelScope)

    fun editAcknowledgementPresented(id: Long) = editAcknowledgements.presented(id)

    private fun loadEditCapability(account: String) {
        viewModelScope.launch {
            val location = try {
                mpStorageLocationStore.read(account)
            } catch (_: java.io.IOException) {
                return@launch
            }
            if (authenticatedPseudo == account) {
                _state.update { it.copy(editActionsAvailable = location?.threadId != request.threadId) }
            }
        }
    }

    init {
        viewModelScope.launch {
            editAcknowledgements.ready.collect { id -> _state.update { it.copy(editAcknowledgement = id) } }
        }
        // #221 — one screen-lifetime load, deliberately outside the auth collector and every job
        // cancelled by clearPrivateState. It is public decoration, not private session state.
        loadStaff()
        viewModelScope.launch {
            authRepository.observeAuthState()
                .distinctUntilChanged()
                .collect { authState ->
                    when (authState) {
                        AuthState.Anonymous -> clearPrivateState()
                        is AuthState.Authenticated -> {
                            // Architecture contract (architecture.md): private state is purged on
                            // anonymous, logout AND session change. A DIRECT A → B switch must
                            // therefore reset through the same path as the logout — A's kept-on-
                            // screen conversation, roster job and cached roster form must never
                            // survive into B's session (with B's fetch free to fail without
                            // resurfacing them). Only the landing mode differs: B's load is known
                            // to follow, so the screen shows Loading, not the login placeholder.
                            if (authenticatedPseudo != null && authenticatedPseudo != authState.pseudo) {
                                clearPrivateState(nextMode = PrivateMessageThreadUiState.Mode.Loading)
                            }
                            authenticatedPseudo = authState.pseudo
                            editAcknowledgements.bind(authState.pseudo)
                            loadEditCapability(authState.pseudo)
                            // #1050 — expose the session pseudo for the Ego markers. The list
                            // derives both markers from this session-bound value (never from the
                            // cached Post.isOwnPost bit), so an A → B switch re-resolves them.
                            _state.update { it.copy(connectedPseudo = authState.pseudo) }
                            observeBlacklist()
                            loadInitial()
                        }
                    }
                }
        }
        // #1050 — the two global reading preferences are render-only flows. Keeping them separate
        // from page loading guarantees a hot toggle cannot trigger a private network request.
        userPreferencesRepository.observeTopicFullWidthPosts()
            .onEach { fullWidth -> _state.update { it.copy(fullWidthPosts = fullWidth) } }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeTopicSignatures()
            .onEach { show -> _state.update { it.copy(showSignatures = show) } }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeThemeColorPreferences()
            .onEach { preferences ->
                _state.update { it.copy(postHeaderEmphasis = preferences.postHeaderEmphasis) }
            }
            .launchIn(viewModelScope)
        userPreferencesRepository.observePostActions()
            .onEach { preferences -> _state.update { it.copy(postActions = preferences) } }
            .launchIn(viewModelScope)
        // #1050 — the two #874 Ego preferences are deliberately independent flows (a message can
        // keep its EgoPost background while an auto-quote inside keeps its own EgoQuote marker).
        userPreferencesRepository.observeTopicEgoQuoteEnabled()
            .onEach { enabled -> _state.update { it.copy(egoQuoteEnabled = enabled) } }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeTopicEgoPostEnabled()
            .onEach { enabled -> _state.update { it.copy(egoPostEnabled = enabled) } }
            .launchIn(viewModelScope)
        // #383/#1040 — keep the historical repository API/DataStore key, but apply the preference
        // to the MP page-FAB cluster as well as the topic cluster. Render-only: never refetch.
        userPreferencesRepository.observeTopicPageFabs()
            .onEach { enabled -> _state.update { it.copy(showPageFabs = enabled) } }
            .launchIn(viewModelScope)
    }

    fun selectPage(page: Int, departureAnchor: PrivateMessageScrollAnchor? = null) {
        val current = _state.value
        if (page !in 1..current.totalPages || page == (current.pendingPage ?: current.page)) return
        val content = current.mode as? PrivateMessageThreadUiState.Mode.Content
        if (page == current.page && content != null && content.source != PrivateMessageThreadPage.Source.NETWORK) {
            // B cancelled A's mandatory revalidation. Resume it without arming another scroll:
            // A may still be waiting for placement, or its landing may already be acknowledged.
            load(page, LandingRequest.None, pageStep = true)
        } else if (page == current.page) {
            // A -> B -> A before B emitted. A is already validated. Revoke B synchronously.
            landingGeneration++
            activeLoadOwner = null
            pendingPageLanding = null
            loadJob?.cancel()
            _state.update { it.copy(pendingPage = null, stepGeneration = null, isRefreshing = false) }
        } else {
            if (current.pendingPage == null) departureAnchor?.let(::reportPageAnchor)
            load(page, LandingRequest.RestoreOrTop)
        }
    }

    /** Only the two neighbouring slots are observed. No selection, landing or write is armed here. */
    internal fun observePagePreview(page: Int): Flow<ThreadPreviewSource?> {
        val current = _state.value
        val account = authenticatedPseudo
        val neighbours = adjacentPages(current.pendingPage ?: current.page, current.totalPages)
        if (account == null || page !in neighbours) return flowOf(null)
        val session = current.sessionGeneration
        return repository.observePrivateMessageThreadPreview(account, request.threadId, page).map { snapshot ->
            val thread = snapshot?.thread
            val sameOwner = session == _state.value.sessionGeneration && account == authenticatedPseudo
            val samePage = thread?.threadId == request.threadId && thread.page == page
            if (sameOwner && samePage && snapshot.isCurrent.value) {
                val landing = resolveThreadLanding(landingGeneration, account, page, pageAnchors[page])
                ThreadPreviewSource(snapshot, landing)
            } else {
                null
            }
        }
    }

    /**
     * #1074 — jumps to the message referenced by a parsed quote header. A target already on the
     * rendered page is published immediately without a load. A cross-page target is armed before
     * the cache-aside request starts; the first rendered target emission owns the visual landing.
     */
    fun goToCitedMessage(
        targetPage: Int,
        numreponse: Int,
        departureAnchor: PrivateMessageScrollAnchor? = null,
    ) {
        if (targetPage < 1 || numreponse < 1) return
        val content = _state.value.mode as? PrivateMessageThreadUiState.Mode.Content ?: return
        departureAnchor?.let(::reportPageAnchor)
        if (content.thread.page == targetPage) {
            landOnDisplayedMessage(content.thread, numreponse)
        } else {
            load(targetPage, LandingRequest.CitedMessage(numreponse))
        }
    }

    /** A remount can present the same terminal page after the inbox restored its unread dot. */
    internal fun consumeNetworkLoad(generation: Int): Boolean {
        if (pageActive != true || generation != pendingNetworkGeneration || generation != _state.value.pageGeneration) {
            return false
        }
        pendingNetworkGeneration = null
        return true
    }

    fun retry() {
        load(_state.value.page, LandingRequest.None)
    }

    /**
     * #351 — manual pull-to-refresh of the displayed page. NO-OP unless a page is on screen and no
     * keep-content load is already in flight (guards a double pull); the actual keep-content
     * behaviour lives in [load], which any reload from a loaded conversation shares.
     */
    fun refresh() {
        val current = _state.value
        if (current.mode !is PrivateMessageThreadUiState.Mode.Content || current.isRefreshing) return
        // #221 — retry an initial offline empty result on the user's explicit refresh. The
        // repository's 24 h cache and single-flight absorb fresh/concurrent calls.
        loadStaff()
        // Retry a failed local MPStorage read; the subject and cached thread exclusion still apply.
        if (!current.editActionsAvailable) authenticatedPseudo?.let(::loadEditCapability)
        load(current.page, LandingRequest.None)
    }

    /** Records raw coordinates for the canonical page currently rendered by this ViewModel. */
    fun reportPageAnchor(anchor: PrivateMessageScrollAnchor) {
        val current = _state.value
        val content = current.mode as? PrivateMessageThreadUiState.Mode.Content ?: return
        if (content.thread.page != current.page) return
        pageAnchors[current.page] = anchor
    }

    /**
     * Applies one successful editor handoff to this retained ViewModel. Repeated delivery of the
     * same [PrivateMessageSubmitResult.eventId] is inert; a fresh event force-refetches its page
     * without replacing the navigation entry (and therefore without losing [pageAnchors]).
     * Returns false until the account is known so the screen retains the handoff for a retry.
     * A result from another account is consumed without refreshing or acknowledging it.
     */
    @Suppress("ReturnCount") // Unknown account, duplicate and owner guards precede one accepted handoff.
    fun applySubmitResult(result: PrivateMessageSubmitResult): Boolean {
        val account = authenticatedPseudo ?: return false
        if (result.eventId == lastSubmitEventId) return true
        lastSubmitEventId = result.eventId
        // The handoff carries the canonical pseudo; compare in the same form, never raw cookie text.
        if (canonicalizePseudo(account) != canonicalizePseudo(result.account)) return true
        if (result.operation == PostSubmitOperation.Edit) {
            editAcknowledgements.accept(account, result.eventId)
        }
        val landing = if (result.page == _state.value.page) {
            LandingRequest.None
        } else {
            LandingRequest.RestoreOrTop
        }
        load(
            result.page, landing,
            editEventId = result.eventId.takeIf { result.operation == PostSubmitOperation.Edit },
        )
        return true
    }

    /** Clears exactly the landing the screen applied; a newer owner/value is never erased. */
    fun acknowledgePageLanding(landing: PrivateMessagePageLanding) {
        if (_state.value.pageLanding != landing) return
        val armed = pendingPageLanding
        if (
            armed != null &&
            armed.owner.generation == landing.generation &&
            armed.owner.account == landing.account
        ) {
            pendingPageLanding = null
        }
        _state.update { current ->
            if (current.pageLanding == landing) current.copy(pageLanding = null) else current
        }
    }

    /** Leaving cancels the load in flight. Coming back runs it again, once. */
    internal fun setPageActive(active: Boolean) {
        if (pageActive == active) return
        pageActive = active
        if (active) {
            val deferred = deferredLoad
            if (deferred != null) deferred() else recordVisiblePage()
        } else {
            deferredLoad = interruptedLoad()
            // Without an owner, the cancelled job cannot acknowledge an edit it never refreshed.
            activeLoadOwner = null
            loadJob?.cancel()
            pendingNetworkGeneration = null
            prefetchJob?.cancel()
        }
    }

    /** What the departure interrupts: a running load, or a result that never became visible. */
    private fun interruptedLoad(): (() -> Unit)? {
        val shown = _state.value
        val account = authenticatedPseudo
        val running = loadJob?.isActive == true
        val pageShown = shown.mode is PrivateMessageThreadUiState.Mode.Content &&
            shown.pageGeneration == landingGeneration
        return when {
            account == null -> null
            // Another page was asked for meanwhile: that request wins over the page on screen.
            running && !pageShown -> runningLoad
            pendingNetworkGeneration != null -> ({ load(shown.page, LandingRequest.None) })
            !running || !shown.isRefreshing -> null
            // Its cached copy is on screen: finish the same arrival, so that its landing and its
            // place in the pager stay valid.
            else -> {
                val owner = PageLandingOwner(landingGeneration, account, shown.page)
                val editEventId = runningEditEventId
                ({ startLoad(owner, editEventId) })
            }
        }
    }

    private fun recordVisiblePage() {
        val current = _state.value
        if (pageActive != true || pendingNetworkGeneration != current.pageGeneration) return
        val thread = (current.mode as? PrivateMessageThreadUiState.Mode.Content)?.thread
        val account = authenticatedPseudo
        if (thread != null && account != null) {
            savePosition(thread.page, account, thread.messages.lastOrNull()?.numreponse)
            maybeSchedulePrivateMessagePrefetch()
        }
    }

    /**
     * #831/#1051 — saves a post image outside the sheet composition. The sheet closes immediately
     * after routing the URL here; [viewModelScope] keeps the write alive and the typed effect is
     * rendered by [PrivateMessageThreadScreen] when it completes.
     */
    fun saveImage(url: String) {
        viewModelScope.launch {
            val effect = try {
                postImageSaver.save(url)
                PrivateMessageThreadEffect.ImageSaved
            } catch (e: ImageSaveException) {
                when (e) {
                    is ImageSaveException.Fetch -> PrivateMessageThreadEffect.ImageSaveFailedFetch
                    is ImageSaveException.Storage -> PrivateMessageThreadEffect.ImageSaveFailedStorage
                    is ImageSaveException.TooLarge -> PrivateMessageThreadEffect.ImageSaveFailedTooLarge
                }
            }
            _effects.send(effect)
        }
    }

    /** #831 — request host-side Android sharing for a direct post-image URL. */
    fun shareImage(url: String) {
        viewModelScope.launch {
            _effects.send(PrivateMessageThreadEffect.ShareImage(url))
        }
    }

    /**
     * #1051 — block/unblock an author from the private-message menu. The independent blacklist
     * collector rebuilds [PrivateMessageThreadUiState.Mode.Content] through [contentMode], so the
     * author's messages and quotes disappear/reappear together from the page already in memory.
     * No conversation fetch is involved.
     */
    fun setAuthorBlocked(author: String, blocked: Boolean) {
        viewModelScope.launch {
            if (blocked) blacklistRepository.block(author) else blacklistRepository.unblock(author)
        }
    }

    /**
     * #612 — open the « Participants » sheet. LAZY (Codex framing): the reply form is fetched here,
     * on demand, never on screen entry — it is an owner-only, rarely-used GET that also carries a
     * session `hash_check`. A cached form (from a previous open this screen-life) is reused, so
     * re-opening is instant. The fetch is deduplicated: a tap while a load is already in flight is a
     * no-op rather than a second round-trip.
     */
    fun openRoster() {
        // Reuse the cached form if we already loaded it this screen-life (no second GET).
        cachedRosterForm?.let { form ->
            _state.update { it.copy(roster = form.toRoster(authenticatedPseudo)) }
            return
        }
        if (rosterJob?.isActive == true) {
            // A fetch is already running (e.g. a double tap) — just make sure the sheet is open.
            _state.update { it.copy(roster = PrivateMessageThreadUiState.Roster.Loading) }
            return
        }
        loadRoster()
    }

    /** #612 — retry a failed roster load, from the sheet's retry affordance. */
    fun retryRoster() {
        if (rosterJob?.isActive == true) return
        loadRoster()
    }

    /** #612 — close the sheet. The cached form survives so the next open is instant. */
    fun dismissRoster() {
        // Cancel any in-flight load so a late response can't flip the roster back to Loaded/Error and
        // reopen the just-dismissed sheet (Codex).
        rosterJob?.cancel()
        _state.update { it.copy(roster = PrivateMessageThreadUiState.Roster.Hidden) }
    }

    private fun loadRoster() {
        if (authenticatedPseudo == null) {
            clearPrivateState()
            return
        }
        _state.update { it.copy(roster = PrivateMessageThreadUiState.Roster.Loading) }
        rosterJob = viewModelScope.launch {
            try {
                val form = writeRepository.fetchReplyForm(
                    PrivateMessageReplyContext(
                        threadId = request.threadId,
                        page = _state.value.page.coerceAtLeast(1),
                    ),
                    // The roster NEEDS newdest (message.php only); never degrade to the quick-reply
                    // form on a follow-GET failure — surface it as Error+retry instead (Codex).
                    allowEmbeddedFallback = false,
                )
                cachedRosterForm = form
                _state.update { it.copy(roster = form.toRoster(authenticatedPseudo)) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                // #316 — the raw message can embed the private conversation URL: surface only the
                // type-derived kind (classifyHfrError), never the throwable text.
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                _state.update {
                    it.copy(roster = PrivateMessageThreadUiState.Roster.Error(classifyHfrError(error)))
                }
            }
        }
    }

    /**
     * #612 / #618 — maps a loaded reply form to a roster state. HFR ships the member list (MINUS the
     * viewer — it never lists you in your own row) two ways on message.php:
     *  - OWNER : the editable `newdest` input → `canManageRecipients` true, roster from
     *    [ReplyForm.recipientsRoster] (falls back to [manageableRecipients] for a form built before
     *    #618 / a test fake that only sets `newdest`).
     *  - NON-OWNER : the read-only « Destinataires » span → `canManageRecipients` false, roster from
     *    [ReplyForm.recipientsRoster].
     *
     * Either way the roster prepends [owner] so the sheet shows the FULL group including the viewer
     * (Codex). Only a form with NO roster at all (a one-to-one MP) maps to
     * [PrivateMessageThreadUiState.Roster.Unavailable]. The `canManageRecipients` flag is forwarded so
     * the sheet offers the owner-only « Gérer les destinataires » entry to the owner alone.
     */
    private fun ReplyForm.toRoster(owner: String?): PrivateMessageThreadUiState.Roster {
        val rosterCsv = recipientsRoster
            ?: manageableRecipients
            ?: return PrivateMessageThreadUiState.Roster.Unavailable
        val members = RecipientCsv.parse(rosterCsv)
        val full = if (owner != null && members.none { it == owner.trim() }) {
            listOf(owner.trim()) + members
        } else {
            members
        }
        return PrivateMessageThreadUiState.Roster.Loaded(
            members = full,
            canManageRecipients = canManageRecipients,
        )
    }

    /**
     * Purges everything owned by the previous session: the in-flight jobs, the cached roster form
     * and the whole UI state — only the render-only preferences survive the reset (they are
     * not session data); the blacklist collector and its cached snapshot do not. This is the single
     * purge path for the three session exits of the architecture contract (anonymous, logout,
     * session change): the anonymous/logout callers keep
     * the default [nextMode] (the login placeholder), while a direct A → B account switch passes
     * [PrivateMessageThreadUiState.Mode.Loading] because B's load is already known to follow — the
     * reader must see neither A's conversation nor a spurious login screen in between.
     */
    private fun clearPrivateState(
        nextMode: PrivateMessageThreadUiState.Mode = PrivateMessageThreadUiState.Mode.RequiresLogin,
    ) {
        val fullWidthPosts = _state.value.fullWidthPosts
        val showSignatures = _state.value.showSignatures
        val postHeaderEmphasis = _state.value.postHeaderEmphasis
        val postActions = _state.value.postActions
        val egoQuoteEnabled = _state.value.egoQuoteEnabled
        val egoPostEnabled = _state.value.egoPostEnabled
        val showPageFabs = _state.value.showPageFabs
        authenticatedPseudo = null
        editAcknowledgements.clear()
        landingGeneration++
        pendingNetworkGeneration = null
        pendingPageLanding = null
        activeLoadOwner = null
        deferredLoad = null
        runningLoad = null
        pageAnchors.clear()
        lastSubmitEventId = null
        loadJob?.cancel()
        prefetchJob?.cancel()
        prefetchedGroup = null
        saveJob?.cancel()
        rosterJob?.cancel()
        blacklistJob?.cancel()
        blacklistJob = null
        blockedAuthorsAddedAt = null
        cachedRosterForm = null
        // The render-only preferences survive the reset (they are not session data); the session
        // pseudo does NOT — falling back to initial()'s null connectedPseudo purges it on every
        // session exit (logout AND account switch), so no former identity leaks past this line
        // and both Ego markers go dark until the next session re-exposes its own pseudo.
        _state.value = PrivateMessageThreadUiState.initial(request)
            .copy(
                mode = nextMode,
                sessionGeneration = landingGeneration,
                fullWidthPosts = fullWidthPosts,
                showSignatures = showSignatures,
                postHeaderEmphasis = postHeaderEmphasis,
                postActions = postActions,
                egoQuoteEnabled = egoQuoteEnabled,
                egoPostEnabled = egoPostEnabled,
                showPageFabs = showPageFabs,
            )
    }

    /**
     * Page the conversation opens on (#430). The route freezes the page known at opening time
     * (the inbox passes its last-page link — web parity), while the local per-account store
     * remembers the page actually displayed last (it survives process death, the original #430
     * bug). `max` of the two: a conversation that grew since the last visit opens on its NEW
     * last page (fresh messages win over an older resume point), and a reader who advanced past
     * the frozen opening page resumes where they actually were. A store failure falls back to
     * the route — opening the conversation must never break on a local read.
     */
    private suspend fun openingPage(owner: String): Int {
        val saved = try {
            readPositionStore.readPage(owner, request.threadId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            null
        }
        return maxOf(saved ?: 1, request.page.coerceAtLeast(1))
    }

    /**
     * Initial load of a (re)authenticated session (#430). The previous session's in-flight load
     * is cancelled BEFORE the first suspension point (the position-store read inside
     * [openingPage]): on an `Authenticated(A) → Authenticated(B)` switch, A's fetch could
     * otherwise land inside that window, pose A's conversation state and save A's position
     * under B's userId (review Codex PR #462).
     */
    private fun loadInitial() {
        val account = authenticatedPseudo ?: return
        if (pageActive == false) {
            deferredLoad = ::loadInitial
            return
        }
        deferredLoad = null
        val generation = ++landingGeneration
        pendingPageLanding = null
        _state.update { it.copy(pageLanding = null) }
        loadJob?.cancel()
        runningLoad = ::loadInitial
        runningEditEventId = null
        loadJob = viewModelScope.launch {
            val page = openingPage(account)
            val owner = PageLandingOwner(generation, account, page)
            if (!isCurrentLandingOwner(owner)) return@launch
            pendingPageLanding = ArmedPageLanding(
                landing = resolveThreadLanding(generation, account, page, pageAnchors[page]),
                owner = owner,
            )
            activeLoadOwner = owner
            try {
                fetchPage(owner)
            } finally {
                if (activeLoadOwner === owner) activeLoadOwner = null
            }
        }
    }

    private fun load(
        page: Int,
        landingRequest: LandingRequest,
        editEventId: Long? = null,
        pageStep: Boolean = landingRequest == LandingRequest.RestoreOrTop && editEventId == null,
    ) {
        val account = authenticatedPseudo
        if (account == null) {
            clearPrivateState()
            return
        }
        val request = { load(page, landingRequest, editEventId, pageStep) }
        if (pageActive == false) {
            deferredLoad = request
            return
        }
        deferredLoad = null
        // Changing the center page invalidates both N-1/N+1 children immediately, before the new
        // visible-page request suspends. A same-page refresh keeps its best-effort group intact.
        if (page != _state.value.page) prefetchJob?.cancel()
        loadJob?.cancel()
        val owner = PageLandingOwner(++landingGeneration, account, page)
        val pending = when (landingRequest) {
            LandingRequest.None -> null
            LandingRequest.RestoreOrTop -> resolveThreadLanding(owner.generation, account, page, pageAnchors[page])
            is LandingRequest.CitedMessage -> PrivateMessagePageLanding.CitedMessage(
                owner.generation, account, page, landingRequest.numreponse,
            )
        }
        pendingPageLanding = pending?.let { ArmedPageLanding(it, owner) }
        // A new destination cancels a cited jump even on a cold miss. A same-page editor
        // refresh must still preserve a swipe's unacknowledged landing before first layout.
        _state.update { current ->
            current.copy(
                pendingPage = page.takeUnless { it == current.page },
                stepGeneration = owner.generation.takeIf { pageStep },
                pageLanding = current.pageLanding?.takeUnless {
                    page != current.page && it is PrivateMessagePageLanding.CitedMessage
                },
            )
        }
        runningLoad = request
        startLoad(owner, editEventId)
    }

    private fun startLoad(owner: PageLandingOwner, editEventId: Long?) {
        deferredLoad = null
        activeLoadOwner = owner
        runningEditEventId = editEventId
        loadJob = viewModelScope.launch {
            try {
                fetchPage(owner)
            } finally {
                // By identity: a resumed page has an equal owner, and the cancelled job may end after it.
                if (activeLoadOwner === owner) {
                    activeLoadOwner = null
                    if (editEventId != null && authenticatedPseudo == owner.account) {
                        editAcknowledgements.refreshed(editEventId)
                    }
                }
            }
        }
    }

    /**
     * #509/#1050 — session-bound, load-independent blacklist collector. It is never a child of
     * [loadJob], so block/unblock updates the page already on screen without a refetch. Every
     * authenticated session gets the current entries, including the timestamps the quote basket
     * uses to detect reblocks. [clearPrivateState] drops the snapshot and cancels the subscription.
     */
    private fun observeBlacklist() {
        blacklistJob?.cancel()
        blacklistJob = blacklistRepository.observeEntries()
            .onEach { entries ->
                blockedAuthorsAddedAt = entries.associate { it.canonical to it.addedAt }
                _state.update { current ->
                    val content = current.mode as? PrivateMessageThreadUiState.Mode.Content
                        ?: return@update current
                    current.copy(mode = contentMode(content.thread, content.source))
                }
            }
            .catch { error ->
                android.util.Log.w("PrivateMessageThreadVM", "Blacklist observe failed", error)
            }
            .launchIn(viewModelScope)
    }

    /**
     * #221 — best-effort staff loader, independent from auth/page jobs. A late non-empty change
     * rebuilds exactly one Content value in place; empty, identical and ordinary failures are inert.
     */
    private fun loadStaff() {
        viewModelScope.launch {
            val staff = try {
                authorRoleRepository.getStaff()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                return@launch
            }
            if (staff.isEmpty() || staff == staffByPseudo) return@launch
            staffByPseudo = staff
            _state.update { current ->
                val content = current.mode as? PrivateMessageThreadUiState.Mode.Content
                    ?: return@update current
                current.copy(mode = contentMode(content.thread, content.source))
            }
        }
    }

    /**
     * Single construction seam for a loaded page: post-level and quote-level masking always use the
     * same blacklist snapshot, on initial load, page change and live blacklist re-filter alike.
     */
    private fun contentMode(
        thread: PrivateMessageThread,
        source: PrivateMessageThreadPage.Source,
    ) =
        PrivateMessageThreadUiState.Mode.Content(
            thread = thread,
            source = source,
            hiddenNumreponses = hiddenMessageIds(thread.messages, blockedAuthorsAddedAt.orEmpty().keys),
            blockedAuthorsAddedAt = blockedAuthorsAddedAt,
            staffByPseudo = staffByPseudo,
        )

    private suspend fun fetchPage(owner: PageLandingOwner) {
        // Snapshot of the session that issued this fetch — savePosition is sealed to it (#462).
        if (!isRunningLoad(owner)) return
        val page = owner.page
        // Keep the displayed conversation on screen while (re)loading. A hit for the target page
        // replaces it immediately, still under the refresh indicator until mandatory network
        // revalidation completes. `page` is never advanced before an actual cache/network emission.
        var hasContent = _state.value.mode is PrivateMessageThreadUiState.Mode.Content
        // A resumed load already published its cached page before the interruption.
        var hasEmittedPage = hasContent && _state.value.pageGeneration == owner.generation
        _state.update {
            if (hasContent) {
                it.copy(isRefreshing = true)
            } else {
                it.copy(mode = PrivateMessageThreadUiState.Mode.Loading, page = page)
            }
        }
        try {
            repository.getPrivateMessageThread(
                threadId = request.threadId,
                page = page,
                fallbackCorrespondent = null,
            ).collect { loadedPage ->
                if (!isRunningLoad(owner)) return@collect
                val thread = loadedPage.thread
                val pageLanding = pageLandingFor(thread, owner)
                hasEmittedPage = true
                hasContent = true
                val network = loadedPage.source == PrivateMessageThreadPage.Source.NETWORK
                pendingNetworkGeneration = owner.generation.takeIf { network }
                _state.update {
                    it.copy(
                        mode = contentMode(thread, loadedPage.source),
                        page = thread.page,
                        pendingPage = null,
                        pageGeneration = owner.generation,
                        totalPages = thread.totalPages,
                        isRefreshing = !network,
                        // The landing and the first target Content emission are one atomic state
                        // publication. Cache and network reuse this same value until the screen
                        // acknowledges it, so revalidation can never produce a second scroll.
                        pageLanding = pageLanding,
                    )
                }
                recordVisiblePage()
            }
            // The repository intentionally completes without an emission when its session stamp is
            // refused. If the SAME account still owns this load, the refusal is the invalidator race
            // from #1086: expose the existing generic retry path instead of leaving Loading (or the
            // refresh indicator) forever. If the owner changed, the auth collector owns the reset and
            // the replacement load; never turn that genuine cross-account refusal into a fake error.
            if (_state.value.isRefreshing || !hasEmittedPage) {
                finishIncompleteLoad(owner, hasContent, hasEmittedPage)
            }
        } catch (cancellation: CancellationException) {
            // Deliberately does NOT clear isRefreshing: a cancellation only comes from a
            // superseding load() (which owns the flag from its own start) or from
            // clearPrivateState() (which resets the whole state) — clearing it here could
            // race the superseding load and hide its in-flight indicator.
            throw cancellation
        } catch (
            // The throwable MESSAGE is intentionally NOT propagated to the UI state — it can
            // embed the private forum2.php?cat=prive&post=<id> URL (#316), so it must reach
            // neither the screen nor the exportable DiagnosticsLog. The Error state only
            // carries the #324 kind, a closed enum derived from the exception TYPE
            // (classifyHfrError) so the screen can tell an HFR 5xx outage from a network cut.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            if (isRunningLoad(owner)) {
                // A rendered cache page already owns the VISUAL landing even if mandatory network
                // revalidation fails. Clear only when the target produced no Content at all.
                if (!hasEmittedPage) clearPageLanding(owner)
                surfaceLoadFailure(hasContent, classifyHfrError(error))
            }
        }
    }

    /** A refused final response must also unlock a page already rendered from RAM or disk. */
    private suspend fun finishIncompleteLoad(owner: PageLandingOwner, hasContent: Boolean, emitted: Boolean) {
        if (!isCurrentLoadOwner(owner.account) || !isRunningLoad(owner)) return
        if (!emitted) clearPageLanding(owner)
        surfaceLoadFailure(hasContent, HfrErrorKind.Other)
    }

    private fun landOnDisplayedMessage(thread: PrivateMessageThread, numreponse: Int) {
        val account = authenticatedPseudo ?: return
        val activeOwner = activeLoadOwner
        val supersedesCrossPageLoad = activeOwner != null && activeOwner.page != thread.page
        // Preserve mandatory network revalidation when the displayed page came from cache. Only a
        // load aimed at ANOTHER page is superseded by this newer, explicitly local jump.
        val owner = if (supersedesCrossPageLoad) {
            loadJob?.cancel()
            activeLoadOwner = null
            _state.update { current -> current.copy(isRefreshing = false, pendingPage = null) }
            PageLandingOwner(++landingGeneration, account, thread.page)
        } else {
            activeOwner
                ?.takeIf { candidate -> candidate.account == account }
                ?: PageLandingOwner(landingGeneration, account, thread.page)
        }
        val landing = PrivateMessagePageLanding.CitedMessage(owner.generation, account, thread.page, numreponse)
        pendingPageLanding = ArmedPageLanding(landing, owner)
        _state.update { current -> current.copy(pageLanding = landing) }
    }

    /** A correction from HFR is a new arrival, even after the cache landing was acknowledged. */
    private fun pageLandingFor(
        thread: PrivateMessageThread,
        loadOwner: PageLandingOwner,
    ): PrivateMessagePageLanding? {
        val armed = pendingPageLanding?.takeIf { it.owner == loadOwner }?.landing
        val current = _state.value
        return when {
            armed is PrivateMessagePageLanding.CitedMessage -> armed.copy(page = thread.page)
            armed != null && armed.page == thread.page -> armed
            current.page != thread.page || armed != null -> resolveThreadLanding(
                loadOwner.generation, loadOwner.account, thread.page, pageAnchors[thread.page],
            )
            else -> current.pageLanding
        }
    }

    private fun clearPageLanding(owner: PageLandingOwner) {
        val armed = pendingPageLanding ?: return
        if (armed.owner == owner) pendingPageLanding = null
        _state.update { current ->
            val landing = current.pageLanding
            if (
                landing != null &&
                landing.generation == owner.generation &&
                landing.account == owner.account
            ) {
                current.copy(pageLanding = null)
            } else {
                current
            }
        }
    }

    /** By identity: a resumed page has an equal owner, and the cancelled job may still end after it. */
    private fun isRunningLoad(owner: PageLandingOwner): Boolean =
        activeLoadOwner === owner && isCurrentLandingOwner(owner)

    private fun isCurrentLandingOwner(owner: PageLandingOwner): Boolean =
        owner.generation == landingGeneration && owner.account == authenticatedPseudo

    private suspend fun isCurrentLoadOwner(owner: String): Boolean =
        (authRepository.observeAuthState().first() as? AuthState.Authenticated)
            ?.pseudo
            ?.let(::canonicalizePseudo) == canonicalizePseudo(owner)

    private suspend fun surfaceLoadFailure(hasContent: Boolean, kind: HfrErrorKind) {
        if (hasContent) {
            // #351 — the page on screen stays put (it is still valid); the screen surfaces
            // a one-shot Toast instead of swapping a readable conversation for an Error
            // placeholder. Initial loads (nothing on screen) keep the Error + Retry path.
            _state.update { it.copy(isRefreshing = false, pendingPage = null) }
            _effects.send(PrivateMessageThreadEffect.RefreshFailed)
        } else {
            _state.update {
                it.copy(
                    mode = PrivateMessageThreadUiState.Mode.Error(kind),
                    pendingPage = null,
                    isRefreshing = false,
                )
            }
        }
    }

    /**
     * The unique ADR-013 scheduler. Its group contains only the valid adjacent pages around the
     * terminal network page currently displayed; both children share one cancellable parent.
     *
     * #1087 — if production gains « Marquer comme non lu », gate this scheduler after that action
     * until the conversation is reopened: a deliberate `nonlu.php` restores the unread dot, so the
     * nominal « already consumed » rationale no longer applies. No dormant state before the action
     * exists.
     */
    private fun maybeSchedulePrivateMessagePrefetch() {
        val group = currentPrivateMessagePrefetchGroup() ?: return
        if (group == prefetchedGroup) return
        prefetchJob?.cancel()
        prefetchedGroup = group
        prefetchJob = viewModelScope.launch {
            supervisorScope {
                group.pages.forEach { targetPage ->
                    launch {
                        repository.prefetchPrivateMessageThread(
                            threadId = group.threadId,
                            page = targetPage,
                        )
                    }
                }
            }
        }
    }

    private fun currentPrivateMessagePrefetchGroup(): PrivateMessagePrefetchGroup? {
        val content = _state.value.mode as? PrivateMessageThreadUiState.Mode.Content
        val owner = authenticatedPseudo?.let(::canonicalizePseudo)
        val thread = content?.thread
        val pages = thread?.let { adjacentPages(it.page, it.totalPages) }.orEmpty()

        val isScreenActive = pageActive == true
        val isTerminalNetworkPage = content?.source == PrivateMessageThreadPage.Source.NETWORK
        val hasAuthenticatedOwner = owner != null
        val isRequestedThread = thread?.threadId == request.threadId
        val hasAdjacentPages = pages.isNotEmpty()
        val candidateGroup =
            owner?.let { sealedOwner ->
                thread?.let { sealedThread ->
                    PrivateMessagePrefetchGroup(
                        sealedOwner,
                        request.threadId,
                        sealedThread.page,
                        pages,
                    )
                }
            }

        return when {
            !isScreenActive -> null
            !isTerminalNetworkPage -> null
            !hasAuthenticatedOwner -> null
            !isRequestedThread -> null
            !hasAdjacentPages -> null
            else -> candidateGroup
        }
    }

    /**
     * #430 — records the landed page so the next opening (or a process-death restoration)
     * resumes here. Best-effort: a lost write only costs the resume position. Two guards from
     * the Codex review of PR #462:
     *
     * - **Serialized, latest-wins**: a new landing cancels the previous in-flight write
     *   ([saveJob]), so a save delayed by IO can never overwrite a more recent position
     *   (the cancelled write either never commits or had already committed BEFORE the newer
     *   one — Room serializes writers).
     * - **Sealed to the loading session**: [owner] is the pseudo snapshotted when the fetch
     *   started; if the active session changed before this write fires, it is dropped (the
     *   store also re-resolves the active session and no-ops when none is left).
     */
    private fun savePosition(page: Int, owner: String, lastPostNumreponse: Int?) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            if (owner != authenticatedPseudo) return@launch
            try {
                readPositionStore.savePage(owner, request.threadId, page)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                // Swallowed: the resume position is a nicety, never worth surfacing an error.
            }
            syncMpStoragePosition(page, owner, lastPostNumreponse)
        }
    }

    /**
     * #597 — best-effort AUTO sync of the landed reading position to the shared MPStorage document,
     * inside the SAME [saveJob] launch as the local save (so it shares its serialize-latest-wins and
     * session guards) and AFTER it (the local write is the source of truth ; the remote sync is a
     * bonus that must never delay or break the local save).
     *
     * UPDATE-ONLY ([MpStorageRepository.writeBackFlagIfPresent]) : it only refreshes a `threadId` the
     * document ALREADY tracks (DTCloud's DT conversations) and NEVER adds a new entry from a passive
     * page land (anti-pollution of the cross-userscript storage). The whole call is silent : the opt-in
     * is OFF by default (no network then), and any failure — transport, session, an unwritable document —
     * is swallowed. A null [numreponse] preserves the entry's existing anchor (the repository keeps it).
     *
     * Re-checks the session AFTER the local save's suspension point: the launch's initial
     * `owner == authenticatedPseudo` guard only held when the job started, but `savePage` suspends, so
     * the active account may have changed in between. We must never write the shared MPStorage document
     * under a session other than the one that actually read this page (invariant: authenticated user only).
     */
    private suspend fun syncMpStoragePosition(page: Int, owner: String, numreponse: Int?) {
        if (owner != authenticatedPseudo) return
        try {
            mpStorageRepository.writeBackFlagIfPresent(
                MpStorageFlagEntry(
                    threadId = request.threadId,
                    page = page,
                    numreponse = numreponse,
                    // uri↔page coherence: only emit a fresh desktop uri when the anchor is known (so the
                    // uri's #t<anchor> matches the page). With no anchor, pass null → the update-only path
                    // PRESERVES both the existing href AND uri rather than minting an anchorless / stale uri.
                    uri = numreponse?.let { buildDesktopUri(request.threadId, page, it) },
                ),
                // IDENTITY GUARD (C2) — the owner we snapshotted for THIS read. The repo re-resolves the
                // active pseudo and refuses (no POST) if it switched since this VM's own session re-check
                // above, closing the account-switch race across the repository's own suspension points.
                expectedPseudo = owner,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            // Swallowed: the MPStorage sync is a bonus on top of the (already done) local save. A failure
            // must never break the reading session — the local resume position is the source of truth.
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(request: PrivateMessageThreadRequest): PrivateMessageThreadViewModel
    }

    private data class PrivateMessagePrefetchGroup(
        val owner: String,
        val threadId: Int,
        val centerPage: Int,
        val pages: List<Int>,
    )
}

/** Returns only N-1/N+1 inside the server-reported page bounds, in deterministic order. */
internal fun adjacentPages(page: Int, totalPages: Int): List<Int> = buildList {
    if (page in 2..totalPages) add(page - 1)
    if (page in 1 until totalPages) add(page + 1)
}

/**
 * Rebuilds the canonical DTCloud desktop URI for an MPStorage `mpFlags.list[]` entry (#597) :
 * `/forum2.php?config=hfr.inc&cat=prive&post=<threadId>&page=<page>#t<numreponse>`. This is the exact
 * shape DTCloud stores (cf. the MpStorage parser fixtures) — relative path, the `t<numreponse>` anchor
 * as a fragment. The caller only builds it when the anchor is known, so the `#t…` fragment always
 * matches the page (uri↔page coherence); with no anchor the entry keeps its existing uri instead.
 */
internal fun buildDesktopUri(threadId: Int, page: Int, numreponse: Int): String =
    "/forum2.php?config=hfr.inc&cat=prive&post=$threadId&page=$page#t$numreponse"

/** Use a single blacklist snapshot for both top-level messages and nested quotes on either pane. */
internal fun hiddenMessageIds(messages: List<Post>, blocked: Set<String>): Set<Int> {
    if (blocked.isEmpty()) return emptySet()
    return messages.asSequence()
        .filter { message -> canonicalizePseudo(message.author) in blocked }
        .mapTo(mutableSetOf()) { message -> message.numreponse }
}

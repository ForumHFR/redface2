package fr.forumhfr.redface2.feature.topic

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tracing.Trace
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.author.AuthorRoleRepository
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.blacklist.BlacklistRepository
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.coroutines.awaitDetached
import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.domain.editor.EditorDraftKey
import fr.forumhfr.redface2.core.domain.editor.EditorDraftSession
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.flags.FavoriteMoveConfirmationRequired
import fr.forumhfr.redface2.core.domain.flags.FlagLookup
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.search.SearchRepository
import fr.forumhfr.redface2.core.domain.topic.NoTopicSearchResultsException
import fr.forumhfr.redface2.core.domain.topic.PostSourceRepository
import fr.forumhfr.redface2.core.domain.topic.PostSourceResult
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.domain.topic.TopicSearchRepository
import fr.forumhfr.redface2.core.domain.write.DeletePostRepository
import fr.forumhfr.redface2.core.domain.write.DeletePostResult
import fr.forumhfr.redface2.core.domain.write.ModerationRepository
import fr.forumhfr.redface2.core.domain.write.PollVoteRepository
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionRecorder
import fr.forumhfr.redface2.core.domain.stats.recordSafely
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.write.ModerationAlertOutcome
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.TopicSearchForm
import fr.forumhfr.redface2.core.model.TopicSearchRequest
import fr.forumhfr.redface2.core.model.write.EditPostContext
import fr.forumhfr.redface2.core.model.write.PollCloseResult
import fr.forumhfr.redface2.core.model.write.PollVoteChoice
import fr.forumhfr.redface2.core.model.write.PollVoteFailureReason
import fr.forumhfr.redface2.core.model.write.PollVoteForm
import fr.forumhfr.redface2.core.model.write.PollVoteResult
import fr.forumhfr.redface2.core.model.write.PostExcerptResult
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection
import fr.forumhfr.redface2.core.model.write.PostSubmitOperation
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyFailureReason
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Phase 1D-2 (#107) ViewModel for `:feature:topic`. Holds the cache-aside collection
 * for the current `(cat, post, page)` triple and emits a one-shot
 * [TopicEffect.ScrollToPost] when a deep link asks the screen to scroll to a
 * `numreponse` and that post is present in the loaded page.
 *
 * #895 (étape 4) — this ViewModel OWNS intra-topic pagination. `TopicRoute.page` is only the
 * initial entry ; `state.request.page` is the canonical current page, restored from
 * [SavedStateHandle] across process death. Page changes go through the internal switch engine
 * ([switchToPage] / [goToPost] / [returnFromJump] / [applySubmitResult]) : departure anchor saved,
 * owner generation bumped (latest-wins), in-flight work cancelled, LRU memory snapshot activated
 * atomically when available (no Loading flash), landing resolved by priority (explicit post >
 * eligible post-submit bottom > saved anchor > `page - 1` bottom step (#412) > top) and dispatched
 * on the first matching Loaded. Since PR 2 (`4248c22d`), `RedfaceNavigation` routes every in-topic page
 * change through this engine — the `TopicRoute` is frozen at entry (single nav entry).
 */
@HiltViewModel(assistedFactory = TopicViewModel.Factory::class)
// LongParameterList: the ViewModel aggregates its injected repositories, one per concern.
// LargeClass (#809): the topic ViewModel is the reading surface's single MVI hub — load / pagination /
// refresh / delete / intra-topic search / flag removal all live here by design (same aggregator shape
// as FlagsViewModel). Adding the #809 flow tipped it over the threshold; splitting the hub is a
// separate refactor, tracked rather than forced by this feature.
@Suppress("LongParameterList", "LargeClass")
class TopicViewModel @AssistedInject constructor(
    // #750 — `var`, not `val`: when [TopicRequest.resolveScrollToPage] is set the real target page
    // is only known after the resolution probe; the resolved request then REPLACES this one (and
    // `state.request`) so every later read — loads, retry, refresh, page indicator, highlight —
    // sees the actual page. Mutated in exactly one place ([resolveScrollToPageThenLoad]).
    @Assisted private var request: TopicRequest,
    // #895 (étape 4) — canonical current page + one-shot consumption markers, so a process death
    // neither loses the page the user had switched to nor replays an already-consumed entry
    // intention (scrollTo / forceRefresh / resolveScrollToPage). Plain Hilt
    // dependency : @HiltViewModel supports SavedStateHandle alongside assisted params.
    private val savedStateHandle: SavedStateHandle,
    private val topicRepository: TopicRepository,
    private val authRepository: AuthRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val deletePostRepository: DeletePostRepository,
    private val moderationRepository: ModerationRepository,
    private val pollVoteRepository: PollVoteRepository,
    private val blacklistRepository: BlacklistRepository,
    private val authorRoleRepository: AuthorRoleRepository,
    private val topicSearchRepository: TopicSearchRepository,
    private val searchRepository: SearchRepository,
    // #809 — plain Hilt dependency (the assisted Factory is unchanged): resolves + removes THIS
    // topic's drapeau for the top-bar long-press.
    private val flagRepository: FlagRepository,
    private val draftStore: EditorDraftStore,
    private val postSourceRepository: PostSourceRepository,
    private val bbcodePreviewParser: BbcodePreviewParser,
    // #1144/#779 — process-lifetime scope for the four HFR MUTATIONS this ViewModel owns (delete a
    // post, vote, remove the topic's drapeau, add a favourite). Since #1083 every HfrClient call is
    // cancellable, so those writes would be aborted mid-socket by a back press; [awaitDetached]
    // re-parents them here. READS stay on `viewModelScope` — leaving the screen must still cancel
    // them. Plain Hilt dependency, the assisted Factory is unchanged.
    @param:ApplicationScope private val externalScope: CoroutineScope,
    private val networkActions: NetworkActionRecorder = NetworkActionRecorder.None,
) : ViewModel() {

    private val _state = MutableStateFlow(TopicUiState.initial(request))
    val state: StateFlow<TopicUiState> = _state.asStateFlow()

    private var quotePreparation: Job? = null
    private var excerptPreparation: Job? = null
    private var editorOpeningAfterExcerpt: Job? = null

    /**
     * #1553: commit inline coordinates through the domain store before opening an editor.
     * Card previews travel in memory. Restoration never calls this entry point.
     */
    fun prepareEditorQuotes(quotes: List<QuoteSelection>, onPrepared: (List<QuoteSelection>) -> Unit) {
        if (quotes.isEmpty()) {
            prepareEditorOpening { onPrepared(quotes) }
            return
        }

        val prepare = suspend {
            val cards = quotes.none { it.body is QuoteBody.Excerpt } &&
                userPreferencesRepository.observeQuoteCardsEnabled().first()
            if (cards) {
                onPrepared(quotes)
            } else {
                persistEditorQuotes(quotes, onPrepared = { onPrepared(emptyList()) })
            }
        }
        val excerpt = excerptPreparation
        if (excerpt?.isActive == true) {
            openAfterExcerpt(excerpt) {
                if (!excerpt.isCancelled) prepareQuotes(prepare = prepare)
            }
        } else {
            prepareQuotes(prepare = prepare)
        }
    }

    internal fun prepareEditorOpening(open: () -> Unit) {
        val excerpt = excerptPreparation
        if (excerpt != null && !excerpt.isCompleted) {
            openAfterExcerpt(excerpt, open)
        } else {
            cancelPendingEditorOpening()
            open()
        }
    }

    private fun openAfterExcerpt(excerpt: Job, open: () -> Unit) {
        cancelPendingEditorOpening()
        // The enqueue can commit after cancellation. Wait for the job to finish before reading
        // the draft, and keep the waiter independent so a new visit can still open the editor.
        val opening = viewModelScope.launch(start = CoroutineStart.LAZY) {
            excerpt.join()
            editorOpeningAfterExcerpt = null
            open()
        }
        editorOpeningAfterExcerpt = opening
        opening.start()
    }

    private fun cancelPendingEditorOpening() {
        editorOpeningAfterExcerpt?.cancel()
        editorOpeningAfterExcerpt = null
    }

    internal fun prepareSelectionQuote(
        target: TopicExcerptTarget,
        isVisible: () -> Boolean,
        prepare: suspend () -> TopicExcerptRequest,
        onPrepared: (subcat: Int, page: Int) -> Unit,
    ) {
        val generation = ownerGeneration
        val session = _state.value.sessionGeneration
        val draftOwner = _state.value.connectedPseudo?.lowercase() ?: return
        fun canContinue(): Boolean {
            val sameOwner = generation == ownerGeneration && session == _state.value.sessionGeneration
            return sameOwner && currentExcerptTopic(target) != null && isVisible()
        }

        prepareQuotes(excerpt = true) {
            if (!canContinue()) return@prepareQuotes
            prepareSelectionExcerpt(target, ::canContinue, prepare, draftOwner, onPrepared)
        }
    }

    private suspend fun prepareSelectionExcerpt(
        target: TopicExcerptTarget,
        canContinue: () -> Boolean,
        prepare: suspend () -> TopicExcerptRequest,
        draftOwner: String,
        onPrepared: (subcat: Int, page: Int) -> Unit,
    ) {
        val context = currentCoroutineContext()
        val excerpt = prepare()
        fun canUseExcerpt(): Boolean = context.isActive && canContinue() && excerpt.isStillVisible()
        if (!canUseExcerpt()) return
        val enriched = resolveSelectionExcerpt(target.post, excerpt.selection)
        if (!canUseExcerpt()) return

        val body = (enriched as? PostExcerptResult.Enriched)?.excerpt ?: excerpt.fallback
        if (body == null) {
            excerpt.onRefused()
        } else {
            val quote = target.post.toQuoteSelection(target.page, body)
            persistEditorQuotes(listOf(quote), canContinue = ::canUseExcerpt, expectedOwner = draftOwner) {
                if (editorOpeningAfterExcerpt == null) {
                    currentExcerptTopic(target)?.let { onPrepared(it.subcat, it.page) }
                }
            }
        }
    }

    private fun currentExcerptTopic(target: TopicExcerptTarget): Topic? {
        val current = _state.value
        val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return null
        val topic = loaded.topic
        val post = topic.posts.firstOrNull { it.numreponse == target.post.numreponse }
        val visible = target.post.numreponse !in loaded.hiddenNumreponses || target.wasRevealed
        val postablePage = current.isAuthenticated && topic.canReply && loaded.cachedLayout == null
        val samePost = post?.let {
            it.content == target.post.content && it.editedAt == target.post.editedAt && it.author == target.post.author
        } == true
        val samePage = topic.page == target.page && visible
        return topic.takeIf { postablePage && samePage && samePost }
    }

    private suspend fun resolveSelectionExcerpt(post: Post, selection: PostExcerptSelection?): PostExcerptResult {
        if (selection == null) return PostExcerptResult.Fallback(PostExcerptResult.Reason.AmbiguousAlignment)
        val source = withTimeoutOrNull(POST_EXCERPT_SOURCE_TIMEOUT_MS) {
            postSourceRepository.getPostSource(request.cat, post.numreponse).getOrNull() as? PostSourceResult.Found
        }
        return bbcodePreviewParser.resolveExcerpt(source?.bbcode, post.content, selection)
    }

    private fun prepareQuotes(excerpt: Boolean = false, prepare: suspend () -> Unit) {
        if (quotePreparation?.isCompleted == false) return
        cancelPendingEditorOpening()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                prepare()
            } catch (_: IllegalArgumentException) {
                _effects.send(TopicEffect.QuotePreparationFailed)
            } catch (_: IOException) {
                _effects.send(TopicEffect.QuotePreparationFailed)
            }
        }
        quotePreparation = job
        excerptPreparation = job.takeIf { excerpt }
        job.start()
    }

    private suspend fun persistEditorQuotes(
        quotes: List<QuoteSelection>,
        canContinue: () -> Boolean = { true },
        expectedOwner: String? = null,
        onPrepared: () -> Unit,
    ) {
        val pending = PendingInlineQuoteRequest(request.cat, request.post, quotes.map {
            PendingInlineQuoteRequest.Quote(it.numreponse, it.locator.page, it.locator.ref, it.body)
        })
        val drafts = EditorDraftSession(draftStore, EditorDraftKey.reply(request.cat, request.post))
        drafts.load()
        val owner = drafts.owner
        val sameDraftOwner = expectedOwner == null || owner == expectedOwner
        if (!sameDraftOwner || !canContinue()) return
        var result = drafts.enqueueInlineQuoteRequest(pending)
        // A closing sheet may have flushed between load and enqueue. Retry once on a fresh row.
        if (result is EditorDraftStore.StoreWriteResult.Conflict) {
            drafts.load()
            if (!canContinue()) return
            result = if (drafts.owner == owner) drafts.enqueueInlineQuoteRequest(pending) else {
                EditorDraftStore.StoreWriteResult.OwnerChanged
            }
        }
        val written = result is EditorDraftStore.StoreWriteResult.Written && drafts.ownsCurrentAccount()
        if (canContinue()) {
            if (written) onPrepared() else _effects.send(TopicEffect.QuotePreparationFailed)
        }
    }

    internal val submitAcknowledgements = TopicAcknowledgements(savedStateHandle, viewModelScope)

    /**
     * #509 — latest set of blacklisted canonical pseudos. Kept fresh by the independent
     * [observeBlockedCanonicals] collector launched in [init] (NOT by a load job), so EVERY page that
     * is on screen — whatever path put it there (cache-aside load, pull-to-refresh, post-submit force
     * refresh, post-delete refetch, intra-topic search) — re-filters live when the blacklist changes.
     */
    private var blockedCanonicals: Set<String> = emptySet()

    /** #221 — latest non-empty global staff directory, independent from every page load job. */
    private var staffByPseudo: Map<String, AuthorRole> = emptyMap()

    private data class QueuedEffect(val effect: TopicEffect, val landing: ArmedLanding? = null)

    private val _effects: Channel<QueuedEffect> = Channel(capacity = Channel.BUFFERED)

    private fun Channel<QueuedEffect>.trySend(effect: TopicEffect) = trySend(QueuedEffect(effect))
    private suspend fun Channel<QueuedEffect>.send(effect: TopicEffect) = send(QueuedEffect(effect))

    /**
     * #1300 — landing effects remain owned by the ViewModel until the screen acknowledges them.
     * A new collector recovers the current unacknowledged id, even if cancellation lost its
     * channel element. Give earlier queued effects their turn and emit that id only once.
     */
    val effects: Flow<TopicEffect> = flow {
        val replay = unacknowledgedDelivery()
        var replayEmitted = false
        suspend fun forward(queued: QueuedEffect) {
            val (effect, landing) = queued
            val id = landing?.id
            val isReplay = id != null && id == replay?.armed?.id
            if (isReplay && replayEmitted) return
            if (landing?.pending?.flagRead == true && unacknowledgedDelivery()?.armed?.id != id) return
            if (isReplay) replayEmitted = true
            emit(effect)
        }
        if (replay != null) {
            while (!replayEmitted && unacknowledgedDelivery()?.armed?.id == replay.armed.id) {
                val queued = _effects.tryReceive().getOrNull()
                    ?: QueuedEffect(requireNotNull(replay.effect), replay.armed)
                forward(queued)
            }
        }
        _effects.receiveAsFlow().collect(::forward)
    }

    private var loadJob: Job? = null
    private val neighbourJobs = mutableMapOf<Int, Job>()
    private val completedWarmups = mutableSetOf<Int>()
    /** `null` until the screen first reports itself: only `false` means the topic is hidden. */
    private val pageActive = MutableStateFlow<Boolean?>(null)
    private var attemptedRevalidation = false
    private var moderationLoadJob: Job? = null
    private var moderationSubmitJob: Job? = null
    private var moderationGeneration: Int = 0
    private var pendingModerationAlertFor: Int? = request.moderationAlertFor
    // A cached page may arrive before the cold auth flow reads the persisted session.
    private val initialAuthObserved = CompletableDeferred<Unit>()

    /** Chantier C (#546) — at most one intra-topic search POST in flight at a time. */
    private var searchJob: Job? = null

    /** #779 — anti double-submit lock; the detached POST itself may outlive this job/VM. */
    private var pollVoteJob: Job? = null

    /** #1296 — fences a late accepted vote after a page/route departure or explicit refresh. */
    private var pollVisitGeneration = 0

    /**
     * Generation owning the visible Submitting/Refreshing phase. A page takeover advances
     * [ownerGeneration], so a later page emission cannot inherit another page's busy indicator.
     */
    private var pollVoteMutationGeneration: Int? = null

    /** Canonical account owning a poll mutation; kept private so no account token reaches UI. */
    private var pollVoteAccount: String? = null
    private var hasObservedPollVoteAccount: Boolean = false

    /**
     * #877 — at most one background « fetch a fresh search form » in flight (cf. [ensureSearchForm]).
     * Fired when the search bar opens over a page whose transient `searchForm` is absent — the
     * TTL-skip cache path never refetches, so without this the form (and thus submit) would stay
     * unavailable until an unrelated reload.
     */
    private var searchFormJob: Job? = null

    /** #783 — latest-wins reverse-citation read and post-page resolution. */
    private var citingPostsJob: Job? = null
    private var citingPostNavigationJob: Job? = null
    private var citingPostsGeneration: Int = 0

    // #986 — account-scoped owner token for the resolve → optional confirm → add interaction.
    // A logout/account switch cancels both jobs, advances the token and resets the visible state,
    // so a late result can never describe or mutate the next account's UI state.
    private var favoriteAuthGeneration: Int = 0
    private var favoriteResolveJob: Job? = null
    private var favoriteAddJob: Job? = null

    /**
     * #809 — drives the top-bar long-press « Retirer le drapeau » interaction. Explicit MVI state so
     * the confirmation gates the delflag call and the anti double-press guard is observable. The
     * [RemoveTopicFlagState.Resolving] step (which FlagsViewModel lacks — it already holds the Flag)
     * covers the async lookup that may fan out the network on a cold flag cache.
     */
    private val _removeTopicFlagState = MutableStateFlow<RemoveTopicFlagState>(RemoveTopicFlagState.Idle)
    val removeTopicFlagState: StateFlow<RemoveTopicFlagState> = _removeTopicFlagState.asStateFlow()

    private val _favoriteAtPostState = MutableStateFlow<FavoriteAtPostState>(FavoriteAtPostState.Unknown)
    val favoriteAtPostState: StateFlow<FavoriteAtPostState> = _favoriteAtPostState.asStateFlow()

    /**
     * Chantier C (#546), generalized by #895 étape 4 — monotonic token guarding against ANY stale
     * async write on the page. Incremented whenever a flow that owns the page (a normal load,
     * refresh, force-refresh, post-delete refetch, a new search — and now a PAGE SWITCH) takes
     * over. Every async producer ([submitSearch], the form fetch, the page-load collect, the
     * submit refresh, the landing dispatch) snapshots it before suspending and only applies its
     * result while the token is still current — latest-wins strict, per the #895 cadrage (F4 :
     * one common generation for page changes, `loadJob.cancel()` alone is not enough).
     */
    private var ownerGeneration: Int = 0

    // ─── #895 étape 4 — in-ViewModel pagination engine ───────────────────────────

    /**
     * F2 — LRU memory snapshots of TERMINAL page emissions. Keep the raw [Topic] and guest
     * provenance even after an offline fallback. Recompute the blacklist filter at activation
     * through [loadedMode]. Bounded to [MAX_PAGE_SNAPSHOTS] terminal
     * pages ; access-ordered so revisits refresh recency. Provisional emissions are displayed but
     * never recorded (they must not replace a terminal snapshot) ; `transsearch` result pages are
     * never recorded either (they are a search VIEW of the topic, not a canonical page).
     */
    private val pageSnapshots = object : LinkedHashMap<Int, TopicPageEmission>(
        SNAPSHOTS_INITIAL_CAPACITY,
        SNAPSHOTS_LOAD_FACTOR,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, TopicPageEmission>): Boolean =
            size > MAX_PAGE_SNAPSHOTS
    }

    /**
     * F3 — reading anchors per visited page, keyed by post where possible ([TopicScrollAnchor]).
     * The screen reports the current page's anchor through [reportPageAnchor] and hands the
     * departure anchor to the switch intents ; a revisit whose landing resolves to a saved anchor
     * emits [TopicEffect.ScrollToAnchor]. RAM map for visited pages ; the CURRENT page's anchor is
     * mirrored to [SavedStateHandle] (primitives only) so a process death restores the position.
     */
    private val pageAnchors = mutableMapOf<Int, TopicScrollAnchor>()
    private var invalidSnapshotOwner: Int? = null
    private var sessionLayout: TopicPageLayout? = null

    /**
     * #782 — quote-jump return stack, now owned by the ViewModel (F1) : each [goToPost] pushes the
     * departure `{page, tap-time anchor}`, [returnFromJump] pops and lands back on it. Transient by
     * design (never saved — a serialized chain would replay stale returns, PR #420 stance) ; a
     * MANUAL page switch clears it (browser-like, same rule as today's `onOpenPage`).
     */
    private val jumpStack = ArrayDeque<TopicJumpFrame>()

    /**
     * The current landing owns its delivery and its marker for the duration of this page visit.
     * [armLanding] replaces that owner, including any unacknowledged effect.
     */
    private var landingVisit: LandingVisit? = null
    private var nextLandingId: Long = 0

    private val pendingLanding: ArmedLanding?
        get() = landingVisit?.takeIf { !it.applied && it.effect == null }?.armed

    private val deliveredLanding: LandingVisit?
        get() = landingVisit?.takeIf { it.effect != null }

    private data class ArmedLanding(
        val id: Long,
        val landing: PendingLanding,
        val generation: Int,
        val page: Int,
        val initialScrollTo: Boolean = false,
    ) {
        val pending = TopicUiState.Landing.Pending(
            id,
            page,
            pageStep = landing is PendingLanding.PageStep,
            flagRead = landing is PendingLanding.FlagRead || (landing is PendingLanding.Anchor && landing.restoreFlag),
        )
    }

    private data class LandingVisit(
        val armed: ArmedLanding,
        val effect: TopicEffect? = null,
        val marker: TopicUiState.EntryReadMarker? = null,
        val applied: Boolean = false,
    ) {
        val flagRead: Boolean get() = armed.pending.flagRead
    }

    /**
     * Chantier B (#546) — client-side cursor history for next/previous result navigation in
     * NON-FILTERED mode. HFR's `transsearch` is forward-only (it has no « previous » endpoint), so we
     * record the `numreponse` of every visited match in order and replay the list to go back.
     * `searchCursors[0]` is the first match (reached by a FRESH search) ; subsequent entries are
     * reached by stepping. [searchCursorIndex] points at the entry currently shown (-1 when no search
     * is active / filtered mode). Reset on every fresh submit and on closing the search.
     */
    private val searchCursors = mutableListOf<Int>()
    private var searchCursorIndex = -1

    /**
     * #895 étape 4 — the landing model of the switch engine (F3 priority made explicit). One value
     * per switch/entry, dispatched by [dispatchPendingLanding] on the first matching Loaded :
     * - [Post] → [TopicEffect.ScrollToPost] once the numreponse is on the page (stays pending only
     *   through provisional emissions of the same generation, then resolves without scrolling) ;
     * - [FlagRead] → use an exact cached anchor immediately, or settle a miss on the terminal page ;
     * - [PostOrBottom] → [TopicEffect.ScrollToPost] when the numreponse is on the page, else no
     *   scroll — terminal on the first Loaded either way (#974/#1243 : a submit that carried quotes
     *   resumes on the cited post when visible and otherwise preserves the reader's position) ;
     * - [PostOrTop] → [TopicEffect.ScrollToPost] for a filtered citing-post return, or top only
     *   once the badge's post is absent from a terminal representation ;
     * - [Anchor] → [TopicEffect.ScrollToAnchor] (revisit / #782 return / process restore) ;
     * - [Bottom] → [TopicEffect.ScrollToEndOfPage] (post-submit `#bas`, #412 `page - 1` step) ;
     * - [Top] → [TopicEffect.ScrollToTop] (default landing of a fresh page).
     */
    private sealed interface PendingLanding {
        data class Post(val numreponse: Int, val lastRead: Boolean = false) : PendingLanding
        data class FlagRead(val numreponse: Int) : PendingLanding
        data object Stay : PendingLanding
        data class PostOrBottom(val numreponse: Int) : PendingLanding
        data class PostOrTop(val numreponse: Int) : PendingLanding
        data class Anchor(val anchor: TopicScrollAnchor, val restoreFlag: Boolean = false) : PendingLanding
        data class PageStep(val source: Int) : PendingLanding
        data object Bottom : PendingLanding
        data object Top : PendingLanding
    }

    /** Each refresh gets at most one redirect: plain-reply overflow or an explicit last-page click. */
    private data class SubmitRefreshPlan(
        val initialTarget: Int,
        val landing: PendingLanding?,
        val overflowRedirectAllowed: Boolean,
        val submittedElsewhereNotificationAllowed: Boolean,
        val lastPageRedirectAllowed: Boolean = false,
    ) {
        fun needsTailRedirect(target: Int, totalPages: Int): Boolean =
            if (lastPageRedirectAllowed) totalPages != target else totalPages > target
    }

    /** #782 — departure page + return landing captured before resolving the jump. */
    private data class TopicJumpFrame(val page: Int, val landing: PendingLanding?)

    /**
     * Async-trace cookie for the `rf2.topic.first_content` section. The section starts when
     * [loadCurrentPage] kicks off and ends on the first emission that lands in
     * [TopicUiState.Mode.Loaded] (cache hit or first network reply, whichever comes first).
     * The cookie is monotonically incremented on each retry / re-load so a previous in-flight
     * section can be ended cleanly before a new one starts; without this the trace would show
     * an open-ended section that never closes when the user retries mid-load.
     */
    private var firstContentCookie: Int = 0
    private var firstContentInFlight: Boolean = false

    init {
        // #509 — own the blacklist as a single independent collector (NOT tied to a load job). It
        // seeds [blockedCanonicals] and re-filters the page on screen live, so a block / unblock
        // applies on every load path (refresh / force-refresh / search) and not just the cache-aside
        // load. Launched FIRST so observeBlockedCanonicals' immediate first emission (its documented
        // contract) seeds [blockedCanonicals] before the load below computes the initial hidden set —
        // a blocked post therefore never flashes before it is hidden, even on the force-refresh path.
        observeBlockedCanonicals()
        // #221 — decorative and best-effort: starts once without joining loadJob, so posts never
        // wait for the staff directory and leaving the screen still cancels the read with the VM.
        loadStaff()
        // #895 F1 — the canonical current page survives process death : the SavedState page
        // (written by every switch and at init) or an already-resolved #750 page wins over the
        // route's initial page. A config change never reaches this code (the ViewModel survives).
        val canonicalPage = savedStateHandle.get<Int>(KEY_CURRENT_PAGE)
            ?: savedStateHandle.get<Int>(KEY_RESOLVED_PAGE)
        if (canonicalPage != null && canonicalPage != request.page) {
            request = request.copy(page = canonicalPage)
            _state.update { it.copy(request = request) }
        }
        // F3 — seed the current page from the persisted anchor, including older index-only saves.
        savedStateHandle.get<Int>(KEY_ANCHOR_INDEX)?.let { index ->
            pageAnchors[request.page] = TopicScrollAnchor(
                index,
                savedStateHandle.get<Int>(KEY_ANCHOR_OFFSET) ?: 0,
                savedStateHandle.get<Int>(KEY_ANCHOR_POST_ID),
            )
        }
        // Sol points 4-5 — ENTRY intentions are consumable one-shots : an already-consumed
        // scrollTo never replays after process death ; an interrupted one resumes.
        val initialScrollTo = (request.scrollTo ?: pendingModerationAlertFor)
            ?.takeIf { savedStateHandle.get<Boolean>(KEY_SCROLL_TO_CONSUMED) != true }
        val untrustedPageTarget = request.resolveScrollToPage && initialScrollTo != null &&
            canonicalPage == null
        // Gate Sol PR1 (bloquant 1) — the canonical page is only persisted once it is TRUSTED :
        // never before an unresolved #750 probe, or a process death mid-resolution would freeze
        // the untrusted route page as canonical and the resolution would never replay.
        if (!untrustedPageTarget) {
            savedStateHandle[KEY_CURRENT_PAGE] = request.page
        }
        // The entry landing (armed by the chosen load path AFTER it takes ownership — arming
        // before the ownership bump would tag it with a stale generation).
        val restoredAnchor = canonicalPage?.let { pageAnchors[it] }
        val flagRead = request.resumeFlagReading && request.scrollTo != null
        val entryLanding: PendingLanding? = when {
            flagRead && restoredAnchor != null -> {
                savedStateHandle[KEY_SCROLL_TO_CONSUMED] = true
                // A provisional page can still contain a post that the settled page will lose.
                PendingLanding.Anchor(restoredAnchor, restoreFlag = restoredAnchor.postId != null)
            }
            flagRead && initialScrollTo != null -> PendingLanding.FlagRead(initialScrollTo)
            initialScrollTo != null -> PendingLanding.Post(initialScrollTo, lastRead = request.forceRefresh)
            restoredAnchor != null -> PendingLanding.Anchor(restoredAnchor)
            flagRead -> PendingLanding.Stay
            else -> null
        }
        val entryLandingIsScrollTo = initialScrollTo != null && entryLanding !is PendingLanding.Anchor
        when {
            // #750 — email deep link: `page` is a lie (always 1), resolve the real one first.
            untrustedPageTarget -> resolveScrollToPageThenLoad(entryLanding, entryLandingIsScrollTo)
            else -> loadCurrentPage(entryLanding, entryLandingIsScrollTo)
        }
        // #220 — gate the write affordances on the live auth state, not just `canReply`.
        // A logged-out user may still hold a stale cached `canReply = true` row (the topic
        // cache is intentionally not purged on logout, cf. CacheInvalidator), so the gate
        // must consult auth explicitly to avoid opening a reply editor that can only fail
        // at submit. Symmetric with the « Créer topic » FAB (CategoryViewModel.canCreateTopic).
        authRepository.observeAuthState()
            .onEach { authState ->
                val connectedPseudo = (authState as? AuthState.Authenticated)?.pseudo
                submitAcknowledgements.accountChanged(connectedPseudo?.let(::canonicalizePseudo))
                val nextPollVoteAccount = connectedPseudo?.trim()?.lowercase()
                val pollVoteAccountChanged = hasObservedPollVoteAccount &&
                    pollVoteAccount != nextPollVoteAccount
                pollVoteAccount = nextPollVoteAccount
                hasObservedPollVoteAccount = true
                if (pollVoteAccountChanged) {
                    endFlagVisit()
                    // #779/#1204 — a transient form/token, its selection and the cached close
                    // capability belong to one account only. Dismiss any open close confirmation.
                    // The detached POST is deliberately not cancelled; its late result is fenced by
                    // the account snapshot, while the next account must fetch its own fresh form.
                    pollVoteMutationGeneration = null
                    // A late terminal emission from the previous account cannot refill the LRU.
                    invalidSnapshotOwner = ownerGeneration
                    attemptedRevalidation = false
                    sessionLayout = null
                    invalidatePageSnapshots()
                    if (_closePollState.value is ClosePollState.Confirming) {
                        _closePollState.value = ClosePollState.Idle
                    }
                }
                if (!_state.value.connectedPseudo.equals(connectedPseudo, ignoreCase = true)) {
                    excerptPreparation?.cancel()
                    dismissModerationAlert()
                    favoriteAuthGeneration++
                    _removeTopicFlagState.value = RemoveTopicFlagState.Idle
                    favoriteResolveJob?.cancel()
                    // #1144 — this still drops the UI half of an in-flight add (state + effect are
                    // owned by the cancelled job), but the addflag GET itself now runs detached and
                    // is still owned by the captured account. The repository checks ownership
                    // before sending and before reconciling its caches.
                    favoriteAddJob?.cancel()
                    _favoriteAtPostState.value = FavoriteAtPostState.Unknown
                }
                _state.update {
                    val accountSafeMode = if (pollVoteAccountChanged) {
                        (it.mode as? TopicUiState.Mode.Loaded)?.let { loaded ->
                            loaded.copy(
                                topic = loaded.topic.withoutSessionControls(),
                                cachedLayout = null,
                                pollVote = null,
                                pollJustVoted = false,
                            )
                        } ?: it.mode
                    } else {
                        it.mode
                    }
                    it.copy(
                        mode = accountSafeMode,
                        needsRevalidation = if (pollVoteAccountChanged) {
                            !it.isAuthenticated && connectedPseudo != null
                        } else it.needsRevalidation,
                        sessionGeneration = it.sessionGeneration + if (pollVoteAccountChanged) 1 else 0,
                        isAuthenticated = authState is AuthState.Authenticated,
                        // #545 — carry the session pseudo for the ownership fallback (profiles
                        // with affichoutils=0 get no toolbar : isEditable/isOwnPost are blind).
                        connectedPseudo = connectedPseudo,
                    )
                }
                initialAuthObserved.complete(Unit)
            }
            .launchIn(viewModelScope)
        // Build 89 follow-up — mirror the top-bar auto-hide preference into state so the screen
        // can switch between a pinned and an `enterAlways` scroll behaviour without a refetch.
        userPreferencesRepository.observeTopicTopBarAutoHide()
            .onEach { autoHide ->
                _state.update { it.copy(topBarAutoHide = autoHide) }
            }
            .launchIn(viewModelScope)
        // #383 — mirror the page-FABs preference so the screen can hide the ‹/› cluster
        // without a refetch, same pattern as the top-bar auto-hide above.
        userPreferencesRepository.observeTopicPageFabs()
            .onEach { enabled ->
                _state.update { it.copy(showPageFabs = enabled) }
            }
            .launchIn(viewModelScope)
        // #456 — mirror the polls-expanded preference: seeds the poll card's initial revealed
        // state (the in-card toggle stays per-topic on top of it).
        userPreferencesRepository.observeTopicPollsExpanded()
            .onEach { expanded ->
                _state.update { it.copy(pollsExpandedDefault = expanded) }
            }
            .launchIn(viewModelScope)
        // #1170 — independently keep live unanswered polls expanded when the global default is
        // collapsed. The screen combines this preference with the transient form capability.
        userPreferencesRepository.observeTopicUnansweredPollsExpanded()
            .onEach { expanded ->
                _state.update { it.copy(expandUnansweredPolls = expanded) }
            }
            .launchIn(viewModelScope)
        // #330 — mirror the signatures preference so the post cards can show/hide the author
        // signature without a refetch (it is always parsed and cached on the Post).
        userPreferencesRepository.observeTopicSignatures()
            .onEach { show ->
                _state.update { it.copy(showSignatures = show) }
            }
            .launchIn(viewModelScope)
        // #884 — mirror the full-width-posts preference so the screen can switch the post cards
        // between the inset card and an edge-to-edge layout without a refetch (rendered in a
        // later wave).
        userPreferencesRepository.observeTopicFullWidthPosts()
            .onEach { fullWidth ->
                _state.update { it.copy(fullWidthPosts = fullWidth) }
            }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeThemeColorPreferences()
            .onEach { preferences ->
                _state.update { it.copy(postHeaderEmphasis = preferences.postHeaderEmphasis) }
            }
            .launchIn(viewModelScope)
        userPreferencesRepository.observePostActions()
            .onEach { preferences -> _state.update { it.copy(postActions = preferences) } }
            .launchIn(viewModelScope)
        // #874 Q4/P1 — render-only Ego switches. They remain independent so an own post can keep
        // its blue container while an auto-citation inside it independently keeps the purple one.
        userPreferencesRepository.observeTopicEgoQuoteEnabled()
            .onEach { enabled ->
                _state.update { it.copy(egoQuoteEnabled = enabled) }
            }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeTopicEgoPostEnabled()
            .onEach { enabled ->
                _state.update { it.copy(egoPostEnabled = enabled) }
            }
            .launchIn(viewModelScope)
        // #806 — mirror the writing-surface preset so the screen can route each write tap
        // (reply FAB / « Citer » / « Citer N ») to the sheet or the full-screen editor.
        userPreferencesRepository.observeWritingSurfacePreset()
            .onEach { preset ->
                _state.update { it.copy(writingSurfacePreset = preset) }
            }
            .launchIn(viewModelScope)
    }

    @Suppress("CyclomaticComplexMethod") // MVI dispatcher : one branch per intent, no logic here —
    // splitting the when by domain would only scatter the single entry point (same rationale as the
    // class-level LargeClass suppress, #809/#879).
    fun send(intent: TopicIntent) {
        when (intent) {
            // Retry goes through the cache-aside path even after a post-submit force
            // refresh — by then the new post has been persisted and the user just wants
            // to recover from a transient error.
            TopicIntent.Retry -> loadCurrentPage()
            is TopicIntent.OnCitedBadgeClick -> openCitingPosts(intent.post)
            is TopicIntent.OnCitingPostClick -> openCitingPost(intent.post, intent.departureAnchor)
            TopicIntent.OnDismissCitingSheet -> dismissCitingPosts()
            is TopicIntent.DeletePost -> deletePost(intent.numreponse)
            is TopicIntent.RequestModerationAlert -> requestModerationAlert(intent.numreponse)
            is TopicIntent.UpdateModerationReason -> updateModerationReason(intent.reason)
            TopicIntent.SubmitModerationAlert -> submitModerationAlert()
            TopicIntent.JoinModerationAlert -> joinModerationAlert()
            TopicIntent.DismissModerationAlert -> dismissModerationAlert()
            TopicIntent.Refresh -> refresh()
            is TopicIntent.UpdatePollSelection -> updatePollSelection(intent.choice, intent.selected)
            TopicIntent.SubmitPollVote -> submitPollVote(PollVoteSubmissionType.NORMAL)
            TopicIntent.SubmitBlankPollVote -> submitPollVote(PollVoteSubmissionType.BLANK)
            TopicIntent.CloseTopicPoll -> requestClosePoll()
            is TopicIntent.SetAuthorBlocked -> setAuthorBlocked(intent.author, intent.blocked)
            TopicIntent.RequestRemoveTopicFlag -> requestRemoveTopicFlag()
            TopicIntent.OpenSearch -> openSearch()
            TopicIntent.CloseSearch -> closeSearch()
            is TopicIntent.SearchWordChanged ->
                _state.update { it.copy(search = it.search.copy(word = intent.word)) }
            is TopicIntent.SearchPseudoChanged ->
                _state.update { it.copy(search = it.search.copy(spseudo = intent.pseudo)) }
            is TopicIntent.SearchOnlyMatchesChanged ->
                _state.update { it.copy(search = it.search.copy(onlyMatches = intent.onlyMatches)) }
            is TopicIntent.SearchFromStartChanged ->
                _state.update { it.copy(search = it.search.copy(fromStart = intent.fromStart)) }
            TopicIntent.SubmitSearch -> submitSearch()
            TopicIntent.SearchNextResultsPage -> searchNextResultsPage()
            TopicIntent.NextResult -> nextResult()
            TopicIntent.PrevResult -> prevResult()
        }
    }

    /** Loads behind the topic's progress bar; dismiss cancels this read before any sheet is opened. */
    private fun requestModerationAlert(numreponse: Int) {
        val snapshot = _state.value
        val topic = (snapshot.mode as? TopicUiState.Mode.Loaded)?.topic ?: return
        if (!snapshot.isAuthenticated || moderationSubmitJob?.isActive == true ||
            topic.posts.none { it.numreponse == numreponse }
        ) return
        dismissModerationAlert()
        val generation = moderationGeneration
        _state.update { it.copy(moderationAlert = ModerationAlertUi.Loading) }
        moderationLoadJob = viewModelScope.launch {
            try {
                val alert = moderationRepository.loadAlert(topic.cat, topic.post, numreponse, topic.page)
                if (generation == moderationGeneration) {
                    _state.update { it.copy(moderationAlert = alert.toModerationAlertUi()) }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                if (generation == moderationGeneration) {
                    _state.update { it.copy(moderationAlert = null) }
                    _effects.trySend(TopicEffect.ModerationAlertFailed(classifyHfrError(error)))
                }
            }
        }
    }

    /** #293 — consume on the entry owner's first Loaded, including an absent target. */
    private fun dispatchPendingModerationAlert(topic: Topic, armed: ArmedLanding) {
        if (!armed.initialScrollTo || topic.page != armed.page) return
        val numreponse = pendingModerationAlertFor ?: return
        pendingModerationAlertFor = null
        if (topic.posts.any { it.numreponse == numreponse }) {
            viewModelScope.launch {
                initialAuthObserved.await()
                // Auth may suspend past a page switch: never open an entry sheet on its successor.
                if (armed.generation == ownerGeneration && armed.page == request.page) {
                    if (_state.value.isAuthenticated) {
                        requestModerationAlert(numreponse)
                    } else {
                        _effects.trySend(TopicEffect.ModerationAlertSignInRequired)
                    }
                }
            }
        }
    }

    private fun updateModerationReason(reason: String) {
        _state.update { state ->
            val form = state.moderationAlert as? ModerationAlertUi.Form
            if (form != null && !form.submitting) {
                state.copy(moderationAlert = form.copy(reasonDraft = reason))
            } else {
                state
            }
        }
    }

    private fun submitModerationAlert() {
        val form = _state.value.moderationAlert as? ModerationAlertUi.Form ?: return
        if (form.reasonDraft.isBlank() || form.submitting) return
        runModerationSubmission(form.copy(submitting = true), form) {
            moderationRepository.sendAlert(form.form, form.reasonDraft)
        }
    }

    private fun joinModerationAlert() {
        val prompt = _state.value.moderationAlert as? ModerationAlertUi.JoinPrompt ?: return
        if (prompt.submitting) return
        runModerationSubmission(prompt.copy(submitting = true), prompt) {
            moderationRepository.joinAlert(prompt.prompt)
        }
    }

    private fun runModerationSubmission(
        busy: ModerationAlertUi,
        idle: ModerationAlertUi,
        submit: suspend () -> ModerationAlertOutcome,
    ) {
        if (!_state.value.isAuthenticated || moderationSubmitJob?.isActive == true) return
        val generation = moderationGeneration
        _state.update { it.copy(moderationAlert = busy) }
        moderationSubmitJob = viewModelScope.launch {
            try {
                // Like the other confirmed writes, the POST survives leaving the screen. Only its
                // UI continuation is discarded on dismissal/account switch; no automatic replay.
                val outcome = externalScope.awaitDetached { submit() }
                if (generation == moderationGeneration) completeModerationAlert(outcome)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                if (generation == moderationGeneration) {
                    _state.update { it.copy(moderationAlert = idle) }
                    _effects.trySend(TopicEffect.ModerationAlertFailed(classifyHfrError(error)))
                }
            }
        }
    }

    private fun completeModerationAlert(outcome: ModerationAlertOutcome) {
        if (outcome is ModerationAlertOutcome.Rejected) {
            _state.update { it.copy(moderationAlert = ModerationAlertUi.Result(outcome)) }
        } else {
            _state.update { it.copy(moderationAlert = null) }
            _effects.trySend(TopicEffect.ModerationAlertCompleted(outcome))
        }
    }

    private fun dismissModerationAlert() {
        moderationGeneration++
        moderationLoadJob?.cancel()
        moderationLoadJob = null
        // Keep the submission lock until the already-confirmed mutation finishes.
        _state.update { it.copy(moderationAlert = null) }
    }

    /**
     * #783 — opens the sheet immediately then performs the volatile anonymous read. A second badge
     * tap cancels the first request; dismissal also cancels it, so a late result cannot reopen the
     * sheet. The server badge remains the title source even when the returned list is deduplicated.
     */
    private fun openCitingPosts(post: Post) {
        val citedCount = post.citedCount?.takeIf { it > 0 } ?: return
        citingPostNavigationJob?.cancel()
        citingPostsJob?.cancel()
        val generation = ++citingPostsGeneration
        val target = CitingPostsSheetState(
            numreponse = post.numreponse,
            citedCount = citedCount,
        )
        _state.update { it.copy(citingPostsSheet = target) }
        citingPostsJob = viewModelScope.launch {
            _state.update { state ->
                if (
                    generation == citingPostsGeneration &&
                    state.citingPostsSheet?.numreponse == target.numreponse
                ) {
                    state.copy(
                        citingPostsSheet = target.copy(content = CitingPostsSheetContent.Loading),
                    )
                } else {
                    state
                }
            }
            val result = try {
                topicRepository.getCitingPosts(
                    cat = request.cat,
                    post = request.post,
                    numreponse = target.numreponse,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
                Result.failure(throwable)
            }
            _state.update { state ->
                val current = state.citingPostsSheet
                if (
                    generation != citingPostsGeneration ||
                    current?.numreponse != target.numreponse
                ) {
                    return@update state
                }
                val content = result.fold(
                    onSuccess = { posts ->
                        if (posts.isEmpty()) {
                            CitingPostsSheetContent.Empty
                        } else {
                            CitingPostsSheetContent.Loaded(posts)
                        }
                    },
                    onFailure = { error ->
                        CitingPostsSheetContent.Error(classifyHfrError(error))
                    },
                )
                state.copy(citingPostsSheet = current.copy(content = content))
            }
        }
    }

    /**
     * #783 — filtered rows expose `page=1&numreponse=…`; HFR's redirect is the source of truth for
     * the real page. Once resolved, reuse [goToPost] so the #782 return chain and
     * [TopicEffect.ScrollToPost] landing remain identical to every other in-topic jump.
     */
    private fun openCitingPost(post: Post, departureAnchor: TopicScrollAnchor?) {
        val current = _state.value
        val sheet = current.citingPostsSheet ?: return
        val loaded = sheet.content as? CitingPostsSheetContent.Loaded
        if (loaded == null || loaded.posts.none { it.numreponse == post.numreponse }) return
        // Filtered coordinates cannot be replayed on a canonical page (same-page takeover or
        // cross-page return). Keep the badge's post instead, before dismissal and the probe.
        val pageAnchor = departureAnchor.takeUnless { current.search.showingFilteredResults }
        val returnLanding = if (current.search.showingFilteredResults) {
            PendingLanding.PostOrTop(sheet.numreponse)
        } else {
            pageAnchor?.let { PendingLanding.Anchor(it) }
        }
        dismissCitingPosts()
        citingPostNavigationJob?.cancel()
        // #1188 — capture the page owner BEFORE the probe suspends. A page switch during the ≤3 s
        // probe bumps [ownerGeneration] (and cancels this job via [becomePageOwner]) ; a late reply
        // that still lands must not tear the user off the page they chose. Same generation-guard
        // pattern as [resolveScrollToPageThenLoad].
        val generation = ownerGeneration
        citingPostNavigationJob = viewModelScope.launch {
            val resolvedPage = try {
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    searchRepository.resolveSearchResultPage(
                        cat = request.cat,
                        post = request.post,
                        numreponse = post.numreponse,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") ignored: Throwable) {
                null
            }
            awaitPageNotHidden()
            if (generation != ownerGeneration) return@launch
            // The unfiltered href rendered by quote_only carries page=1. A failed probe therefore
            // degrades to that same server-provided fallback, never to a guessed page.
            goToPost(
                targetPage = resolvedPage ?: 1,
                numreponse = post.numreponse,
                departureAnchor = pageAnchor,
                returnLanding = returnLanding,
            )
        }
    }

    private fun dismissCitingPosts() {
        citingPostsGeneration++
        citingPostsJob?.cancel()
        citingPostsJob = null
        _state.update { it.copy(citingPostsSheet = null) }
    }

    /**
     * #509 — block / unblock [author] from the post menu. This launch is on [viewModelScope], but the
     * DataStore commit still survives the sheet/ViewModel going away mid-write: the repository's
     * `persist {}` offloads the actual write to the application scope (the #507 pattern), so only the
     * `await` is cancelled, not the commit. The page re-filters live through the independent
     * [observeBlockedCanonicals] collector (launched in [init]), so the write here applies on whatever
     * page is currently on screen, regardless of how it was loaded — no manual state poke is needed.
     */
    private fun setAuthorBlocked(author: String, blocked: Boolean) {
        viewModelScope.launch {
            if (blocked) blacklistRepository.block(author) else blacklistRepository.unblock(author)
        }
    }

    // ─── poll vote (#779) ────────────────────────────────────────────────────────

    /**
     * Updates only the poll slice currently on screen. Radio forms replace the whole selection;
     * checkbox forms add/remove one choice and silently refuse an addition past HFR's known limit.
     */
    private fun updatePollSelection(choice: PollVoteChoice, selected: Boolean) {
        _state.update { current ->
            val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return@update current
            val pollVote = loaded.pollVote ?: return@update current
            if (
                pollVote.phase != PollVotePhase.Idle ||
                pollVote.form.hashCheck.isBlank() ||
                choice !in pollVote.form.choices
            ) {
                return@update current
            }

            val selection = if (!pollVote.form.multipleChoice) {
                if (selected) setOf(choice) else pollVote.selectedChoices - choice
            } else if (selected) {
                val atLimit = pollVote.form.maxSelections
                    ?.let { pollVote.selectedChoices.size >= it }
                    ?: false
                if (atLimit && choice !in pollVote.selectedChoices) {
                    pollVote.selectedChoices
                } else {
                    pollVote.selectedChoices + choice
                }
            } else {
                pollVote.selectedChoices - choice
            }

            current.copy(
                mode = loaded.copy(
                    pollVote = pollVote.copy(selectedChoices = selection, error = null),
                ),
            )
        }
    }

    /**
     * Submits exactly one normal or blank snapshot of the current form/selection. The POST is
     * detached so a back press cannot cut an already-requested mutation; every UI continuation
     * remains owned by this ViewModel and is fenced by topic/page/generation/account snapshots.
     */
    private fun submitPollVote(submissionType: PollVoteSubmissionType) {
        val snapshot = pollVoteSubmissionSnapshot(submissionType) ?: return
        pollVoteMutationGeneration = snapshot.generation
        _state.update { state ->
            val mode = state.mode as? TopicUiState.Mode.Loaded ?: return@update state
            val vote = mode.pollVote ?: return@update state
            state.copy(mode = mode.copy(pollVote = vote.copy(phase = PollVotePhase.Submitting, error = null)))
        }
        pollVoteJob = viewModelScope.launch { runPollVoteSubmission(snapshot) }
    }

    /**
     * Builds the mutation snapshot only when the requested submit matches the selection: non-empty
     * for a normal vote, empty for a blank vote. Both paths require the same live authenticated
     * form and idle lifecycle. Returns `null` otherwise, so [submitPollVote] stays a single guard.
     */
    private fun pollVoteSubmissionSnapshot(
        submissionType: PollVoteSubmissionType,
    ): PollVoteMutationSnapshot? {
        val current = _state.value
        val loaded = current.mode as? TopicUiState.Mode.Loaded
        val pollVote = loaded?.takeIf { it.cachedLayout == null }?.pollVote ?: return null
        val account = pollVoteAccount
        return if (account != null && isReadyToSubmitPollVote(current, pollVote, submissionType)) {
            PollVoteMutationSnapshot(
                cat = request.cat,
                post = request.post,
                page = request.page,
                form = pollVote.form,
                selectedChoices = pollVote.selectedChoices,
                submissionType = submissionType,
                generation = ownerGeneration,
                account = account,
                visitGeneration = pollVisitGeneration,
            )
        } else {
            null
        }
    }

    /** The pre-submit eligibility gate, decomposed into named clauses to keep each condition flat. */
    private fun isReadyToSubmitPollVote(
        state: TopicUiState,
        pollVote: PollVoteUiState,
        submissionType: PollVoteSubmissionType,
    ): Boolean {
        val alreadyRunning = pollVote.phase != PollVotePhase.Idle || pollVoteJob?.isActive == true
        val selectionMatchesSubmission = when (submissionType) {
            PollVoteSubmissionType.NORMAL -> pollVote.selectedChoices.isNotEmpty()
            PollVoteSubmissionType.BLANK -> pollVote.selectedChoices.isEmpty()
        }
        val hasLiveForm = pollVote.form.hashCheck.isNotBlank()
        return !alreadyRunning && selectionMatchesSubmission && hasLiveForm && state.isAuthenticated
    }

    /**
     * Runs the detached POST for [snapshot] and applies its terminal outcome, all fenced by
     * [ownsPollVoteMutation]. A cancellation propagates; any other failure keeps the selection and
     * surfaces a network error.
     */
    private suspend fun runPollVoteSubmission(snapshot: PollVoteMutationSnapshot) {
        val result = try {
            externalScope.awaitDetached {
                when (snapshot.submissionType) {
                    PollVoteSubmissionType.NORMAL ->
                        pollVoteRepository.submitPollVote(snapshot.form, snapshot.selectedChoices)
                    PollVoteSubmissionType.BLANK -> pollVoteRepository.submitBlankVote(snapshot.form)
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            android.util.Log.w(LOG_TAG, "Poll vote POST failed", error)
            if (ownsPollVoteMutation(snapshot)) settlePollVoteFailure(PollVoteUiError.Network)
            return
        }

        if (!ownsPollVoteMutation(snapshot)) return
        when (result) {
            PollVoteResult.Accepted,
            PollVoteResult.AlreadyVoted -> refreshAfterAcceptedPollVote(snapshot)
            is PollVoteResult.Failed -> settlePollVoteFailure(result.reason.toPollVoteUiError())
        }
    }

    /** Keeps the selected choices for a retry; only the lifecycle and localised error change. */
    private fun settlePollVoteFailure(error: PollVoteUiError) {
        pollVoteMutationGeneration = null
        _state.update { current ->
            val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return@update current
            val pollVote = loaded.pollVote ?: return@update current
            current.copy(
                mode = loaded.copy(
                    pollVote = pollVote.copy(phase = PollVotePhase.Idle, error = error),
                ),
            )
        }
    }

    /**
     * Accepted and AlreadyVoted are both terminal: consume the local submit capability, then issue
     * one authenticated current-page refresh. This path never calls [submitPollVote] recursively.
     */
    private fun refreshAfterAcceptedPollVote(snapshot: PollVoteMutationSnapshot) {
        if (!ownsPollVoteMutation(snapshot)) return
        becomePageOwner()
        removeSnapshot(snapshot.page)
        pollVoteMutationGeneration = ownerGeneration
        val refreshSnapshot = snapshot.copy(generation = ownerGeneration)
        _state.update { current ->
            val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return@update current
            val pollVote = loaded.pollVote ?: return@update current
            val consumedForm = pollVote.form.withoutPollVoteSubmitCapability()
            current.copy(
                mode = loaded.copy(
                    topic = loaded.topic.copy(pollVoteForm = consumedForm),
                    pollJustVoted = snapshot.visitGeneration == pollVisitGeneration,
                    pollVote = pollVote.copy(
                        form = consumedForm,
                        phase = PollVotePhase.Refreshing,
                        error = null,
                    ),
                ),
            )
        }

        // konsist:bypass-prefetch-guard — deliberate authenticated refetch following the user's
        // explicit vote mutation; [becomePageOwner] cancelled the anonymous warmup first.
        loadJob = viewModelScope.launch {
            try {
                val topic = topicRepository.refreshTopicPage(
                    refreshSnapshot.cat,
                    refreshSnapshot.post,
                    refreshSnapshot.page,
                )
                if (!ownsPollVoteMutation(refreshSnapshot)) return@launch
                _state.update { current ->
                    val previous = current.mode as? TopicUiState.Mode.Loaded
                    val refreshed = loadedMode(topic, previousLoaded = previous)
                    val settled = if (topic.pollVoteForm == null) {
                        refreshed
                    } else {
                        // A successful GET that still exposes the form is a stale view, not a vote
                        // rejection. Keep it read-only: a terminal outcome must never trigger POST 2.
                        val readOnlyVote = refreshed.pollVote?.let { vote ->
                            vote.copy(
                                form = vote.form.withoutPollVoteSubmitCapability(),
                                phase = PollVotePhase.Idle,
                                error = PollVoteUiError.RefreshFailedAfterAccepted,
                            )
                        }
                        refreshed.copy(
                            topic = refreshed.topic.copy(
                                pollVoteForm = readOnlyVote?.form,
                            ),
                            pollVote = readOnlyVote,
                        )
                    }
                    current.copy(
                        mode = settled,
                        needsRevalidation = false,
                        availablePages = (1..topic.totalPages).toList(),
                        search = current.search.capturingAnchor(topic),
                    )
                }
                dispatchPendingLanding(topic, terminal = true)
                pollVoteMutationGeneration = null
                recordSnapshot(topic)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") refreshError: Exception) {
                android.util.Log.w(LOG_TAG, "Post-poll-vote refresh failed", refreshError)
                if (ownsPollVoteMutation(refreshSnapshot)) {
                    settlePollVoteFailure(PollVoteUiError.RefreshFailedAfterAccepted)
                }
            }
        }
    }

    private fun ownsPollVoteMutation(snapshot: PollVoteMutationSnapshot): Boolean {
        val ownerMatches = snapshot.generation == ownerGeneration && snapshot.account == pollVoteAccount
        val requestMatches =
            snapshot.cat == request.cat && snapshot.post == request.post && snapshot.page == request.page
        val displayed = (_state.value.mode as? TopicUiState.Mode.Loaded)?.topic ?: return false
        val displayedMatches =
            displayed.cat == snapshot.cat && displayed.post == snapshot.post && displayed.page == snapshot.page
        return ownerMatches && requestMatches && displayedMatches
    }

    private data class PollVoteMutationSnapshot(
        val cat: Int,
        val post: Int,
        val page: Int,
        val form: PollVoteForm,
        val selectedChoices: Set<PollVoteChoice>,
        val submissionType: PollVoteSubmissionType,
        val generation: Int,
        val account: String,
        val visitGeneration: Int,
    )

    private enum class PollVoteSubmissionType { NORMAL, BLANK }

    private fun PollVoteFailureReason.toPollVoteUiError(): PollVoteUiError = when (this) {
        PollVoteFailureReason.InvalidHashCheck -> PollVoteUiError.InvalidHashCheck
        PollVoteFailureReason.EmptySelection -> PollVoteUiError.EmptySelection
        PollVoteFailureReason.InvalidSelection -> PollVoteUiError.InvalidSelection
        PollVoteFailureReason.TooManySelections -> PollVoteUiError.TooManySelections
        PollVoteFailureReason.MalformedForm -> PollVoteUiError.MalformedForm
        PollVoteFailureReason.UnexpectedResponse -> PollVoteUiError.UnexpectedResponse
    }

    /** Drops every POST-only field while retaining labels long enough to show refresh progress. */
    private fun PollVoteForm.withoutPollVoteSubmitCapability(): PollVoteForm = copy(
        hashCheck = "",
        hiddenFields = emptyMap(),
    )

    /**
     * #509 — single, load-independent owner of the blacklist. Collected once on [viewModelScope] (NOT
     * inside [loadJob], which the refresh / force-refresh / post-delete / search paths cancel and
     * replace), so a block / unblock applies live on the page currently on screen whatever path put it
     * there. On each emission it (a) caches the set in [blockedCanonicals] (so every load path can
     * compute the initial hidden set with the up-to-date blacklist) and (b) recomputes
     * [TopicUiState.Mode.Loaded.hiddenNumreponses] on the current loaded page and re-emits it. A
     * non-loaded state (Loading / Error) is left untouched; the next load reads the freshest
     * [blockedCanonicals].
     *
     * Launched FIRST in [init] so its emission usually seeds [blockedCanonicals] before the initial
     * page renders. But `observeBlockedCanonicals` is a COLD DataStore flow (not a StateFlow), so that
     * first emission is asynchronous — the ordering vs the initial load is NOT guaranteed (Codex
     * review). The (b) re-filter is the real guarantee: even if a load renders before the blacklist
     * lands, this collector immediately re-hides the blocked posts. The residual is at most a one-frame
     * flash on a cold open whose page-1 already contains a blocked author — and in practice the network
     * page load is slower than the (memory-cached) DataStore read, so it rarely shows.
     */
    private fun observeBlockedCanonicals() {
        blacklistRepository.observeBlockedCanonicals()
            .onEach { blocked ->
                if (blocked != blockedCanonicals) {
                    excerptPreparation?.cancel()
                    invalidatePreviews()
                }
                blockedCanonicals = blocked
                _state.update { current ->
                    val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return@update current
                    // #785 — rebuild the WHOLE loaded mode through the single seam (loadedMode) so
                    // the post-level mask (hiddenNumreponses) and the quote-level canonical set
                    // (blockedQuoteAuthors) re-filter together on a live blacklist change.
                    // #877 — this is a LOCAL transformation of the page already on screen : it must
                    // carry the provenance over, or a re-filter landing between the provisional
                    // cache emission and the settled one would fake-settle the pill (gate finding).
                    current.copy(mode = relocalizedMode(loaded))
                }
            }
            // This collector is independent of any load job, so an unhandled error here would tear
            // down viewModelScope and kill the screen. A DataStore read hiccup on the blacklist must
            // not do that — keep the last known set; the next emission recovers (Codex review; mirrors
            // the catch the former loadCurrentPage combine carried).
            .catch { error -> android.util.Log.w(LOG_TAG, "Blacklist observe failed", error) }
            .launchIn(viewModelScope)
    }

    /**
     * #221 — refreshes the global staff snapshot without touching the page load lifecycle. Empty or
     * identical results are inert; a late success rebuilds the sole Loaded instance in place and
     * preserves its #877 provisional provenance.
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
                val loaded = current.mode as? TopicUiState.Mode.Loaded
                    ?: return@update current.copy(previewRevision = current.previewRevision + 1)
                current.copy(mode = relocalizedMode(loaded))
            }
        }
    }

    /** A guest request can finish after login. Its page cannot restore the reply actions. */
    private fun TopicUiState.needsRevalidationAfterLoad() =
        needsRevalidation && ownerGeneration == invalidSnapshotOwner

    internal fun revalidateIfNeeded() {
        if (pageActive.value != true || attemptedRevalidation || !_state.value.canRevalidate) return
        attemptedRevalidation = true
        refresh(TopicRefreshKind.Revalidation)
    }

    /**
     * #335 — manual pull-to-refresh or revalidation of the current page. Replaces the
     * loaded page in place, WITHOUT the post-submit overflow redirect (#226) or any scroll effect, so
     * the user keeps their reading position. NO-OP unless a page is already loaded and no refresh is
     * in flight (guards a double pull). The [TopicRefreshKind.Manual] state is cleared in `finally`
     * so a cancellation — e.g. a delete's `refreshAfterDelete` re-assigning `loadJob` mid-refresh —
     * never leaves the spinner stuck. A post-submit refresh also blocks a competing pull, but uses
     * its dedicated under-bar indicator instead of the pull spinner (#1301).
     *
     * konsist:bypass-prefetch-guard — cancels the in-flight prefetch and force-fetches the page; this
     * reads only the visible page after a pull or login.
     */
    private fun refresh(kind: TopicRefreshKind = TopicRefreshKind.Manual) {
        // #910 — during a cold-switch grace the DISPLAYED page is the departed one while the
        // canonical page is already the target : a pull here would refresh a page the user is
        // leaving (and fight the in-flight switch load). The switch resolves within the grace.
        val displayed = (_state.value.mode as? TopicUiState.Mode.Loaded)
            ?.takeIf { it.topic.page == request.page } ?: return
        // #1296 — even when the vote owns the pending GET, the explicit refresh ends this visit's
        // expansion. Keep the single-flight guard below: neither cancel the vote nor issue GET 2.
        clearPollVisit()
        if (
            _state.value.refreshKind != TopicRefreshKind.None ||
            displayed.pollVote?.phase?.let { it != PollVotePhase.Idle } == true
        ) {
            return
        }
        // #221 — explicit refresh also retries a cold-start offline miss. Repository TTL and
        // single-flight keep this effectively free while the directory is fresh/in flight.
        if (kind == TopicRefreshKind.Manual) loadStaff()
        becomePageOwner(revalidatingVisit = true)
        _state.update { it.copy(refreshKind = kind) }
        // Gate Sol PR1 r2 (bloquant 1) — same ownership guard as every other async producer :
        // a reply landing after a page switch must never write over the new owner's page.
        val generation = ownerGeneration
        loadJob = viewModelScope.launch {
            try {
                val topic = topicRepository.refreshTopicPage(request.cat, request.post, request.page)
                ensureActive()
                if (generation != ownerGeneration) return@launch
                publishPage(topic)
                recordPageVisit()
                dispatchPendingLanding(topic, terminal = true, fromNetwork = true)
                recordSnapshot(topic)
                // Resume adjacent previews for the displayed page.
                maybeSchedulePrefetch(topic.totalPages)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") refreshError: Exception) {
                android.util.Log.w(LOG_TAG, "Topic refresh failed", refreshError)
                if (generation == ownerGeneration) {
                    if (kind == TopicRefreshKind.Manual) _effects.trySend(TopicEffect.RefreshFailed)
                    settleRetainedPageLanding(generation)
                }
            } finally {
                // Gate Sol PR1 r3 (bloquant 3) — only the still-current owner clears its spinner :
                // a superseded refresh must not cut a NEWER refresh's indicator (the takeover
                // itself already reset the stale one in becomePageOwner).
                if (generation == ownerGeneration) {
                    _state.update { it.copy(refreshKind = TopicRefreshKind.None) }
                }
            }
        }
    }

    override fun onCleared() {
        // Close the in-flight async trace section if the ViewModel dies before the first
        // emission lands — leaving an open async section in the trace would skew the next
        // measurement window and Perfetto would draw a never-ending sliver.
        endFirstContentSectionIfNeeded()
        super.onCleared()
    }

    private fun beginFirstContentSection() {
        endFirstContentSectionIfNeeded()
        firstContentCookie++
        Trace.beginAsyncSection(FIRST_CONTENT_SECTION, firstContentCookie)
        firstContentInFlight = true
    }

    private fun endFirstContentSectionIfNeeded() {
        if (firstContentInFlight) {
            Trace.endAsyncSection(FIRST_CONTENT_SECTION, firstContentCookie)
            firstContentInFlight = false
        }
    }

    /**
     * #750 — resolves the REAL page of [TopicRequest.scrollTo] through HFR's server-side redirect
     * (same probe + timeout + fallback contract as the search results, #277:
     * [SearchRepository.resolveSearchResultPage]) BEFORE the first load, while the screen shows the
     * loading skeleton. On success the resolved request replaces [request] AND `state.request`, so
     * the page becomes the real target everywhere (loads, retry, page indicator, highlight) — not a
     * presentational patch. On timeout / failure the untrusted page loads as-is: the pre-#750
     * behaviour, never worse. Runs at most once (init-only branch); a config change keeps the
     * ViewModel, a new topic nav entry builds a fresh one without the flag (in-topic page changes
     * keep this ViewModel — #895 étape 4).
     */
    private fun resolveScrollToPageThenLoad(
        entryLanding: PendingLanding?,
        entryLandingIsScrollTo: Boolean,
    ) {
        val scrollTo = requireNotNull(request.scrollTo ?: pendingModerationAlertFor) {
            "resolveScrollToPageThenLoad requires an entry post target"
        }
        _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
        // Gate Sol PR1 r2 (bloquant 1) — a switch / submit arriving DURING the probe owns the
        // page : the late resolution must neither adopt its page nor restart the load.
        val generation = ownerGeneration
        viewModelScope.launch {
            val outcome = runCatching {
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    searchRepository.resolveSearchResultPage(
                        cat = request.cat,
                        post = request.post,
                        numreponse = scrollTo,
                    )
                }
            }
            (outcome.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (generation != ownerGeneration) return@launch
            val resolved = outcome.getOrNull()
            if (resolved != null) {
                // Sol point 4 — #750 is consumed by STORING the resolved canonical page : a
                // process death after this point restores the real page and never re-probes ;
                // an interrupted probe (no stored page yet — gate Sol PR1 bloquant 1, the init
                // deliberately did NOT persist the untrusted route page) re-runs, never worse.
                savedStateHandle[KEY_RESOLVED_PAGE] = resolved
                savedStateHandle[KEY_CURRENT_PAGE] = resolved
                if (resolved != request.page) {
                    request = request.copy(page = resolved)
                    _state.update { it.copy(request = request) }
                }
            }
            // A FAILED probe deliberately persists nothing : the untrusted page loads as-is
            // (pre-#750 behaviour, never worse) but a later process restore re-probes — the
            // degraded outcome is not frozen as canonical. Any subsequent switch persists.
            awaitPageNotHidden()
            if (generation != ownerGeneration) return@launch
            loadCurrentPage(entryLanding, entryLandingIsScrollTo)
        }
    }

    private fun loadCurrentPage(
        entryLanding: PendingLanding? = null,
        entryLandingIsScrollTo: Boolean = false,
        countVisit: Boolean = true,
    ) {
        becomePageOwner(revalidatingVisit = true)
        if (entryLanding != null) {
            armLanding(entryLanding, initialScrollTo = entryLandingIsScrollTo)
        }
        startPageLoad(showLoading = true) { if (countVisit) recordPageVisit() }
    }

    private fun completeFirstContent(first: Boolean, topic: Topic, onFirstContent: (Topic) -> Unit) {
        if (first) {
            onFirstContent(topic)
            endFirstContentSectionIfNeeded()
        }
    }

    private fun recordPageVisit() = networkActions.recordSafely(NetworkAction.TOPIC_PAGE)

    /**
     * #895 étape 4 — the takeover prologue every path that (re)claims the page runs first : cancel
     * the in-flight search / form fetch / load / prefetch and bump [ownerGeneration] (via
     * [takeOverFromSearch]) so any late reply is dropped. Extracted so [internalSwitch] can take
     * ownership BEFORE arming its landing and activating a snapshot — the collect it then starts
     * must not bump the generation a second time.
     */
    private fun becomePageOwner(revalidatingVisit: Boolean = false) {
        takeOverFromSearch()
        // A refresh can replace a load before its first emission and never start another trace.
        endFirstContentSectionIfNeeded()
        loadJob?.cancel()
        cancelNeighbours()
        // #1188 — a page switch during a citing-post probe owns the page now : cancel the late
        // navigation so its resolved goToPost cannot rip the user off the page they just chose.
        citingPostNavigationJob?.cancel()
        reclaimRefreshState()
        val visit = landingVisit ?: return
        if (visit.flagRead && !revalidatingVisit) {
            invalidateFlagLanding()
        } else if (pendingLanding?.page == request.page) {
            // Retry and refresh can continue an undelivered landing of the same visit.
            landingVisit = visit.copy(armed = visit.armed.copy(generation = ownerGeneration))
        }
    }

    /**
     * Gate Sol PR1 r3/r4 / #1301 — refresh feedback belongs to the OUTGOING owner: EVERY takeover
     * (page switch, normal load, search, or another submit) resets it immediately. The new owner
     * then arms its own [TopicRefreshKind]. Without the search path a manual spinner could stay
     * stuck forever; without the generic reset a cancelled post-submit hairline could do the same.
     */
    private fun reclaimRefreshState() {
        if (_state.value.refreshKind != TopicRefreshKind.None) {
            _state.update { it.copy(refreshKind = TopicRefreshKind.None) }
        }
    }

    /** Replace the landing and its marker together, before any new delivery can be applied. */
    private fun armLanding(landing: PendingLanding?, initialScrollTo: Boolean = false) {
        if (!initialScrollTo) {
            pendingModerationAlertFor = null
            if (currentLanding()?.initialScrollTo == true) {
                savedStateHandle[KEY_SCROLL_TO_CONSUMED] = true
            }
        }
        setLandingVisit(landing?.let {
            LandingVisit(ArmedLanding(++nextLandingId, it, ownerGeneration, request.page, initialScrollTo))
        })
    }

    private fun setLandingVisit(visit: LandingVisit?) {
        landingVisit = visit
        _state.update { current ->
            val phase = when {
                visit?.applied == true -> TopicUiState.Landing.Applied(visit.armed.id, visit.armed.page)
                visit != null -> visit.armed.pending.copy(flagEffectReady = visit.flagRead && visit.effect != null)
                (current.landing as? TopicUiState.Landing.Applied)?.page == request.page -> current.landing
                else -> TopicUiState.Landing.None
            }
            current.copy(landing = phase, entryReadMarker = visit?.marker)
        }
    }

    private fun invalidateFlagLanding() {
        val visit = landingVisit?.takeIf { it.flagRead } ?: return
        armLanding(if (visit.applied) null else PendingLanding.Stay)
    }

    /** Settle any flag landing that belonged to the previous account. */
    private fun endFlagVisit() {
        if (landingVisit?.flagRead == true) {
            invalidateFlagLanding()
            dispatchLandingAgainstScreen()
        }
    }

    /**
     * #895 étape 4 — shared cache-aside collection of the CURRENT canonical page. Callers run
     * [becomePageOwner] first. [showLoading] is `false` when the switch engine already activated a
     * memory snapshot : the collect then refreshes the page IN PLACE (provisional pill + hairline,
     * quick win 3) instead of flashing the skeleton — removing that flash is the point of #895.
     * [refreshMissingPost] is the bounded #1447 same-page retry under the EXISTING owner: bypass
     * TTL once and settle its landing against the retained page even on failure/empty completion.
     * [settleRetainedPageOnCompletion] also releases a failed submit's cache-aside fallback without
     * forcing another network refresh or replaying the already-resolved submit landing.
     */
    private fun startPageLoad(
        showLoading: Boolean,
        graceLoading: Boolean = false,
        refreshMissingPost: Boolean = false,
        settleRetainedPageOnCompletion: Boolean = refreshMissingPost,
        onFirstContent: (Topic) -> Unit = {},
    ) {
        beginFirstContentSection()
        if (showLoading) {
            _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
        }
        val effectiveForceRefresh = refreshMissingPost || needsForceRefresh() ||
            pendingLanding?.landing is PendingLanding.FlagRead
        // F4 — belt over the job cancellation : a page switch bumps the owner generation, so an
        // emission raced from the previous owner can never write over the new page.
        val generation = ownerGeneration
        // A warm activation may already have delivered its landing before the first emission.
        val original = currentLanding()
        loadJob = viewModelScope.launch {
            // #910 — grace timer for a cold switch that kept the departed page on screen : post
            // the skeleton only if NO emission arrived within the grace. `received` (cadrage Sol :
            // the cancel alone cannot outrace a timer that already crossed its delay — both run
            // on the Main-confined scope, so the flag read/write cannot interleave) keeps a
            // late-firing timer from stomping a Loaded that just landed ; the generation guard
            // keeps a takeover's timer from stomping the next owner.
            var received = false
            val grace = if (graceLoading) {
                launch {
                    delay(SWITCH_GRACE_MS)
                    if (generation == ownerGeneration && !received) {
                        _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
                    }
                }
            } else {
                null
            }
            topicRepository
                .observeTopicPage(request.cat, request.post, request.page, forceRefresh = effectiveForceRefresh)
                // #509 — the blacklist is owned by the independent observeBlockedCanonicals collector
                // (launched in init), NOT combined here: it has already seeded blockedCanonicals by the
                // time this load runs (its first emission is synchronous, documented contract), so the
                // initial hidden set below is correct and there is no double-source / clignotement
                // between this load and the live re-filter — the init collector is the sole re-filter.
                .catch { error ->
                    if (error is CancellationException) throw error
                    // #910 — a failed load must never leave a dangling grace (it would post a
                    // skeleton over the error state, or an endless hairline).
                    grace?.cancel()
                    terminalizeLoadFailure(error, generation)
                }
                .collect { emission ->
                    // F4 — drop an emission raced from a previous owner (page switch / takeover).
                    if (generation != ownerGeneration) return@collect
                    // #910 — the target arrived within the grace : the skeleton never shows.
                    ensureActive()
                    val firstContent = !received
                    received = true
                    grace?.cancel()
                    val topic = emission.topic
                    publishPage(emission, original)
                    completeFirstContent(firstContent, topic, onFirstContent)
                    if (!emission.provisional) {
                        // F2 — only TERMINAL emissions become memory snapshots ; a provisional
                        // page may be displayed but must never replace a terminal snapshot.
                        recordSnapshot(topic, anonymousCache = emission.anonymousCache)
                        if (effectiveForceRefresh) {
                            savedStateHandle[KEY_FORCE_REFRESH_DONE] = true
                        }
                    }
                    maybeSchedulePrefetch(topic.totalPages)
                    dispatchPendingLanding(topic, terminal = !emission.provisional, fromNetwork = emission.fromNetwork)
                }
            grace?.cancel()
            finishPageLoad(generation, received, settleRetainedPageOnCompletion)
        }
    }

    // #231: the TTL bypass survives interruptions until the first terminal fresh emission.
    private fun needsForceRefresh(): Boolean =
        request.forceRefresh && savedStateHandle.get<Boolean>(KEY_FORCE_REFRESH_DONE) != true

    /** #910: empty completion and a failed revalidation must both release a pending landing. */
    private fun finishPageLoad(generation: Int, received: Boolean, settleRetained: Boolean) {
        if (generation != ownerGeneration) return
        if (!received) terminalizeEmptyCompletion()
        val provisional = (_state.value.mode as? TopicUiState.Mode.Loaded)?.provisional == true
        if (!received || settleRetained || provisional) settleRetainedPageLanding(generation)
    }

    private fun currentLanding(): ArmedLanding? =
        pendingLanding ?: deliveredLanding?.armed?.takeIf { it.page == request.page }

    private fun publishPage(topic: Topic) =
        publishPage(TopicPageEmission(topic, provisional = false, fromNetwork = true))

    /** A refresh can replace a switch GET. Both must reconcile the cursor before dispatch. */
    private fun publishPage(emission: TopicPageEmission, original: ArmedLanding? = null) {
        val topic = emission.topic
        if (topic.page != request.page) adoptEffectivePage(topic.page, original)
        reconcileFlagLanding(emission)
        val fromNetwork = emission.fromNetwork && !emission.provisional
        _state.update {
            it.copy(
                mode = loadedMode(emission),
                needsRevalidation = if (fromNetwork) it.needsRevalidationAfterLoad() else it.needsRevalidation,
                returnPage = null,
                availablePages = (1..topic.totalPages).toList(),
                search = it.search.capturingAnchor(topic),
                entryReadMarker = landingVisit?.marker,
            )
        }
    }

    /** Revalidate a delivered flag target before publishing a replacement page. */
    private fun reconcileFlagLanding(emission: TopicPageEmission) {
        if (!emission.fromNetwork || emission.provisional) return
        val topic = emission.topic
        val visit = landingVisit?.takeIf { it.flagRead && it.needsNewFlagTarget(topic) } ?: return

        val cachedMarker = visit.marker?.takeIf { it.exact && it.matches(topic) }
        val wasProvisional = (_state.value.mode as? TopicUiState.Mode.Loaded)?.provisional == true
        if (visit.applied && cachedMarker != null && wasProvisional) {
            // Publish the replacement marker with the network rows, under the same applied visit.
            val fallback = flagReadTarget(topic, cachedMarker.lastReadId, allowFallback = true)
            landingVisit = visit.copy(marker = fallback?.let { cachedMarker.copy(targetId = it) })
        } else {
            val next = visit.armed.takeUnless { visit.applied }
            armLanding(next?.landing, initialScrollTo = next?.initialScrollTo == true)
        }
    }

    private fun LandingVisit.needsNewFlagTarget(topic: Topic): Boolean {
        val read = armed.landing as? PendingLanding.FlagRead ?: return false
        val exactFound = marker?.exact != true && topic.posts.any { it.numreponse == read.numreponse }
        return if (marker == null) {
            effect is TopicEffect.LandingResolvedWithoutScroll && exactFound
        } else {
            exactFound || !marker.matches(topic) || topic.posts.none { it.numreponse == marker.targetId }
        }
    }

    /** A clamped response owns both the cursor and a fresh landing, even after a cache hit. */
    private fun adoptEffectivePage(page: Int, original: ArmedLanding?) {
        cancelNeighbours()
        // A cache landing can carry over after acknowledgement, as long as it still owns the page.
        val intent = currentLanding() ?: original?.takeIf {
            landingVisit?.takeIf { visit -> visit.applied }?.armed?.id == it.id
        }
        if (intent?.initialScrollTo == true && intent.landing is PendingLanding.FlagRead) {
            // Acknowledging the cache consumed this route target for the old page only.
            savedStateHandle[KEY_SCROLL_TO_CONSUMED] = false
        }
        val restoredFlag = (intent?.landing as? PendingLanding.Anchor)?.takeIf { it.restoreFlag }
        removeSnapshot(request.page)
        // Keep the post id in saved state if the process dies again before the corrected landing is applied.
        updateCanonicalPage(page, anchor = restoredFlag?.anchor ?: pageAnchors[page])
        val landing = when (val previous = intent?.landing) {
            is PendingLanding.Post, is PendingLanding.PostOrTop, is PendingLanding.PostOrBottom,
            is PendingLanding.FlagRead, is PendingLanding.PageStep -> previous
            else -> restoredFlag ?: pageAnchors[page]?.let { PendingLanding.Anchor(it) } ?: PendingLanding.Top
        }
        armLanding(landing, initialScrollTo = intent?.initialScrollTo == true)
    }

    /** #1447 — the current owner's refresh is over; settle its landing on the retained page. */
    private fun settleRetainedPageLanding(generation: Int) {
        if (generation != ownerGeneration) return
        val loaded = (_state.value.mode as? TopicUiState.Mode.Loaded)
            ?.takeIf { it.topic.page == request.page }
            ?: return
        _state.update { it.copy(mode = loaded.copy(provisional = false), returnPage = null) }
        dispatchPendingLanding(loaded.topic, terminal = true)
    }

    /**
     * #910 — terminal state of a load whose flow FAILED. Cache-first UX : a Loaded already on
     * screen OF THIS PAGE stays (the refresh failure is swallowed) ; anything else — grace hold
     * of the departed page, entry skeleton — surfaces Error (a durable « displayed ≠ canonical »
     * state is exactly what the #907 gates forbid, and Retry reloads the target).
     * A late failure from a superseded owner must not terminalize the new owner's load (#1447).
     */
    private fun terminalizeLoadFailure(error: Throwable, generation: Int) {
        if (generation != ownerGeneration) return
        _state.update { current ->
            val displayed = current.mode as? TopicUiState.Mode.Loaded
            if (displayed != null && displayed.topic.page == request.page) {
                current
            } else {
                current.copy(
                    mode = TopicUiState.Mode.Error(
                        message = error.message ?: "Unknown error",
                        // #324 — type-derived kind so the screen can tell an HFR
                        // 5xx outage from a local network cut.
                        kind = classifyHfrError(error),
                    ),
                )
            }
        }
        // Close the async trace section even on the error path so the trace
        // still draws a bounded sliver from intent to terminal state.
        endFirstContentSectionIfNeeded()
    }

    /**
     * #910 gate r1 — terminal state of a load whose flow completed NORMALLY with no emission :
     * an on-screen Loaded OF THIS PAGE stays (refresh flavour), an Error stays (a failed flow
     * also completes — the catch's typed Error must not be overwritten), anything else surfaces
     * a generic Error (Retry reloads the target).
     */
    private fun terminalizeEmptyCompletion() {
        _state.update { current ->
            val displayed = current.mode as? TopicUiState.Mode.Loaded
            when {
                current.mode is TopicUiState.Mode.Error -> current
                displayed != null && displayed.topic.page == request.page -> current
                else -> current.copy(
                    mode = TopicUiState.Mode.Error(
                        message = "Page load completed without content",
                        kind = HfrErrorKind.Other,
                    ),
                )
            }
        }
        endFirstContentSectionIfNeeded()
    }

    /** A public page may outlive its account, including an in-flight GET from the old session. */
    private fun Topic.withoutSessionControls() = copy(
        canReply = false,
        isFirstPostOwner = false,
        posts = posts.map { it.copy(isOwnPost = false, isEditable = false) },
        poll = poll?.copy(canClose = false, hasVoted = false),
        pollVoteForm = null,
    )

    /**
     * #785 — SINGLE construction seam for [TopicUiState.Mode.Loaded]. Every path that puts a page on
     * screen (cache-aside load, manual refresh, post-submit force refresh, post-delete refetch,
     * intra-topic search, live blacklist re-filter) builds the mode here, from the same
     * [blockedCanonicals] snapshot, so the post-level mask ([TopicUiState.Mode.Loaded.hiddenNumreponses])
     * and the quote-level canonical set ([TopicUiState.Mode.Loaded.blockedQuoteAuthors]) can never
     * diverge — a path bypassing this seam would make masked citations flicker across
     * refresh/search/delete (Codex framing reservation on #785).
     */
    private fun loadedMode(
        topic: Topic,
        provisional: Boolean = false,
        previousLoaded: TopicUiState.Mode.Loaded? = _state.value.mode as? TopicUiState.Mode.Loaded,
        // #1437 — default false : every canonical producer replaces a search view by a topic page.
        fromSearch: Boolean = false,
        anonymousCache: Boolean = false,
    ): TopicUiState.Mode.Loaded {
        val page = if (ownerGeneration == invalidSnapshotOwner) topic.withoutSessionControls() else topic
        return TopicUiState.Mode.Loaded(
            topic = page,
            cachedLayout = sessionLayout.takeIf {
                anonymousCache && !fromSearch && _state.value.isAuthenticated &&
                    topic.cat == request.cat && topic.post == request.post
            },
            hiddenNumreponses = computeHiddenNumreponses(topic, blockedCanonicals),
            blockedQuoteAuthors = blockedCanonicals,
            staffByPseudo = staffByPseudo,
            // #877 — default false : every other caller (refresh, force-refresh, post-delete,
            // search, live re-filter) renders a settled network page ; only the cache-aside
            // collect above forwards the repository's provenance.
            provisional = provisional,
            pollVote = resyncPollVote(previousLoaded?.pollVote, page.pollVoteForm),
            pollJustVoted = previousLoaded?.pollJustVoted == true &&
                isSamePollPage(previousLoaded.topic, topic),
            fromSearch = fromSearch,
        )
    }

    /** Apply identical permissions in the pane and on activation, regardless of freshness. */
    private fun loadedMode(page: TopicPageEmission): TopicUiState.Mode.Loaded =
        loadedMode(page.topic, provisional = page.provisional, anonymousCache = page.anonymousCache)

    /**
     * LOCAL rebuild of the page already on screen (blacklist / staff change): the content is the
     * same, so both provenances — #877 provisional and #1437 search view — are carried over.
     */
    private fun relocalizedMode(loaded: TopicUiState.Mode.Loaded): TopicUiState.Mode.Loaded =
        loadedMode(loaded.topic, provisional = loaded.provisional, fromSearch = loaded.fromSearch)
            .copy(cachedLayout = loaded.cachedLayout)

    /** #1296 — results change counters, not the identity of the page's single HFR poll. */
    private fun isSamePollPage(previous: Topic, current: Topic): Boolean {
        val previousPoll = previous.poll
        val currentPoll = current.poll
        return if (previousPoll == null || currentPoll == null) {
            false
        } else {
            val samePage = previous.cat == current.cat && previous.post == current.post && previous.page == current.page
            val samePoll = previousPoll.question == currentPoll.question &&
                previousPoll.optionLabels() == currentPoll.optionLabels()
            samePage && samePoll
        }
    }

    /**
     * HFR numbers RESULTS labels ("1. Kotlin"), but FORM labels are unnumbered ("Kotlin").
     * Strip only the result ordinal, preserving a number that belongs to the user's label.
     * See the real topic_poll_results_blank.html fixture and TopicPageParserTest.
     */
    private fun Poll.optionLabels(): List<String> = options.mapIndexed { index, option ->
        if (resultsAvailable) option.text.removePrefix("${index + 1}.").trimStart() else option.text
    }

    /** #1296 — a retained nav-entry VM starts a fresh visit when its route is left. */
    fun onTopicRouteLeft() {
        cancelPendingEditorOpening()
        excerptPreparation?.cancel()
        // A temporary departure can interrupt delivery before the first landing is acknowledged.
        if (landingVisit?.applied == true) invalidateFlagLanding()
        submitAcknowledgements.clear()
        clearPollVisit()
    }

    private fun clearPollVisit() {
        pollVisitGeneration++
        _state.update { current ->
            val loaded = current.mode as? TopicUiState.Mode.Loaded ?: return@update current
            current.copy(mode = loaded.copy(pollJustVoted = false))
        }
    }

    /**
     * #779 — single reducer for the transient poll form on every Topic emission. Selection survives
     * a cache/network/background refresh only when wire identities (`name`/`value`) are unchanged;
     * the new form's choice instances replace the old ones. A no-form emission always drops the
     * slice (results/no poll), while a busy lifecycle survives same-generation emissions.
     */
    private fun resyncPollVote(
        previous: PollVoteUiState?,
        form: PollVoteForm?,
    ): PollVoteUiState? {
        form ?: return null
        return if (previous == null) {
            PollVoteUiState(form = form)
        } else {
            val previousIdentities = previous.form.choices.map { it.name to it.value }
            val newIdentities = form.choices.map { it.name to it.value }
            val choicesUnchanged = previousIdentities == newIdentities
            val selectedIdentities = previous.selectedChoices.mapTo(HashSet()) { it.name to it.value }
            val selectedChoices = if (choicesUnchanged) {
                form.choices.filterTo(LinkedHashSet()) { (it.name to it.value) in selectedIdentities }
            } else {
                emptySet()
            }
            val mutationStillOwned = previous.phase != PollVotePhase.Idle &&
                pollVoteMutationGeneration == ownerGeneration

            PollVoteUiState(
                form = form,
                selectedChoices = selectedChoices,
                phase = if (mutationStillOwned) previous.phase else PollVotePhase.Idle,
                error = when {
                    mutationStillOwned -> previous.error
                    choicesUnchanged -> previous.error
                    else -> null
                },
            )
        }
    }

    /**
     * #509 — `numreponse` of the posts in [topic] whose author is blacklisted (canonical match). The
     * full [Topic.posts] list is kept intact; the screen renders a collapsed placeholder for these so
     * pagination, anchors and `numreponse` keys are unaffected. Fast-paths the common empty blacklist.
     */
    private fun computeHiddenNumreponses(topic: Topic, blocked: Set<String>): Set<Int> {
        if (blocked.isEmpty()) return emptySet()
        return topic.posts.asSequence()
            .filter { canonicalizePseudo(it.author) in blocked }
            .map { it.numreponse }
            .toSet()
    }

    /**
     * #895/#1300 — dispatch the landing owed to the page on screen, once, for the owning
     * generation. During a load, [terminal] comes from the CURRENT `TopicPageEmission`, never from
     * a retained `Mode.Loaded`: an LRU snapshot is settled historically but remains provisional
     * for this landing owner. An established same-page return may settle immediately when idle.
     * A missing [PendingLanding.Post] or [PendingLanding.PostOrTop] therefore
     * survives a transient representation; the first terminal one resolves it without scrolling
     * or falls back to top, respectively.
     */
    private fun dispatchPendingLanding(topic: Topic, terminal: Boolean, fromNetwork: Boolean = false) {
        // Gate Sol PR1 (bloquant 2) — refuse a stale pair : a dispatch reached from an untagged
        // path (same-page jump, snapshot activation) may run after a newer navigation replaced
        // the owner ; the armed landing knows who it belongs to.
        val armed = pendingLanding
            ?.takeIf { it.generation == ownerGeneration && it.page == request.page }
            ?: return
        dispatchPendingModerationAlert(topic, armed)
        val flagRead = armed.landing as? PendingLanding.FlagRead
        if (flagRead != null) {
            if (topic.page == armed.page) {
                dispatchFlagReadLanding(armed, topic, flagRead.numreponse, terminal, fromNetwork)
            }
        } else {
            val effect = landingEffect(armed, topic, terminal) ?: return
            deliverLanding(effect, armed)
        }
    }

    private fun flagReadTarget(topic: Topic, lastReadId: Int, allowFallback: Boolean): Int? {
        val ids = topic.posts.asSequence().map { it.numreponse }
        return when {
            lastReadId in ids -> lastReadId
            allowFallback -> ids.filter { it > lastReadId }.minOrNull() ?: ids.maxOrNull()
            else -> null
        }
    }

    private fun dispatchFlagReadLanding(
        armed: ArmedLanding,
        topic: Topic,
        lastReadId: Int,
        terminal: Boolean,
        fromNetwork: Boolean,
    ) {
        val targetId = flagReadTarget(topic, lastReadId, allowFallback = terminal && fromNetwork)
        if (targetId == null) {
            if (terminal) deliverLanding(TopicEffect.LandingResolvedWithoutScroll(armed.page), armed)
            return
        }
        val marker = TopicUiState.EntryReadMarker(topic.cat, topic.post, armed.page, armed.id, lastReadId, targetId)
        deliverLanding(TopicEffect.ScrollToPost(targetId, lastRead = !marker.beforePost), armed, marker)
    }

    private fun landingEffect(armed: ArmedLanding, topic: Topic, terminal: Boolean): TopicEffect? =
        when (val landing = armed.landing) {
            is PendingLanding.Post -> when {
                topic.posts.any { post -> post.numreponse == landing.numreponse } ->
                    TopicEffect.ScrollToPost(landing.numreponse, lastRead = landing.lastRead)
                terminal -> TopicEffect.LandingResolvedWithoutScroll(armed.page)
                else -> null
            }
            // #974/#1243 — a cited post absent from the landing page is terminal without a scroll:
            // do not jump to the bottom of a different page and rip the reader away from context,
            // but do explicitly reopen the persistence gate.
            is PendingLanding.PostOrBottom ->
                if (topic.posts.any { post -> post.numreponse == landing.numreponse }) {
                    TopicEffect.ScrollToPost(landing.numreponse)
                } else {
                    TopicEffect.LandingResolvedWithoutScroll(armed.page)
                }
            is PendingLanding.PostOrTop -> postOrTopLandingEffect(topic, landing, armed.page, terminal)
            is PendingLanding.PageStep -> resolveSwipeLanding(landing.source, armed.page, pageAnchors[armed.page])
            is PendingLanding.Anchor -> anchorLandingEffect(landing, topic, armed.page, terminal)
            PendingLanding.Bottom -> TopicEffect.ScrollToEndOfPage(armed.page)
            PendingLanding.Top -> TopicEffect.ScrollToTop(armed.page)
            PendingLanding.Stay -> TopicEffect.LandingResolvedWithoutScroll(armed.page)
            is PendingLanding.FlagRead -> null // Resolved against foreground provenance above.
        }

    private fun anchorLandingEffect(
        landing: PendingLanding.Anchor,
        topic: Topic,
        page: Int,
        terminal: Boolean,
    ): TopicEffect? = when {
        !landing.restoreFlag -> landing.anchor
            .takeIf { it.canRestoreOn(topic.posts, terminal) }
            ?.let { TopicEffect.ScrollToAnchor(it, page) }
        terminal -> TopicEffect.ScrollToAnchor(resolveRestoredFlagAnchor(landing.anchor, topic), page)
        else -> null
    }

    private fun resolveRestoredFlagAnchor(anchor: TopicScrollAnchor, topic: Topic): TopicScrollAnchor {
        val targetId = anchor.postId
            ?.let { postId -> flagReadTarget(topic, postId, allowFallback = true)?.takeUnless { it == postId } }
            ?: return anchor
        val index = requireNotNull(topic.posts.itemIndex(targetId))
        return TopicScrollAnchor(index, offset = 0, postId = targetId)
    }

    private fun postOrTopLandingEffect(
        topic: Topic,
        landing: PendingLanding.PostOrTop,
        page: Int,
        terminal: Boolean,
    ): TopicEffect? = when {
        topic.posts.any { post -> post.numreponse == landing.numreponse } ->
            TopicEffect.ScrollToPost(landing.numreponse)
        terminal -> TopicEffect.ScrollToTop(page)
        else -> null
    }

    /** Resolve the current owner's landing without moving the list (terminal miss/fallback). */
    private fun resolvePendingLandingWithoutScroll() {
        val armed = pendingLanding
            ?.takeIf { it.generation == ownerGeneration && it.page == request.page }
            ?: return
        deliverLanding(TopicEffect.LandingResolvedWithoutScroll(armed.page), armed)
    }

    /**
     * Keep the effect with its owner before notifying the screen. A full effects buffer may
     * delay a flag delivery, including on the last page emission, so queue it when room frees up.
     */
    private fun deliverLanding(
        effect: TopicEffect,
        armed: ArmedLanding,
        marker: TopicUiState.EntryReadMarker? = null,
    ) {
        val visit = landingVisit?.takeIf { it.armed === armed } ?: return
        val delivery = visit.copy(effect = effect, marker = marker)
        setLandingVisit(delivery)
        val queued = QueuedEffect(effect, armed)
        val result = _effects.trySend(queued)
        when {
            result.isSuccess -> {
                if (armed.initialScrollTo && !visit.flagRead) savedStateHandle[KEY_SCROLL_TO_CONSUMED] = true
            }
            visit.flagRead && !result.isClosed -> viewModelScope.launch {
                if (unacknowledgedDelivery()?.armed?.id == armed.id) _effects.send(queued)
            }
            landingVisit === delivery -> {
                // A closed channel cannot deliver a flag effect, even on a remount.
                setLandingVisit(if (visit.flagRead) visit.copy(applied = true) else visit)
            }
        }
    }

    private fun unacknowledgedDelivery(): LandingVisit? =
        deliveredLanding?.takeIf {
            request.page == it.armed.page && (_state.value.landing as? TopicUiState.Landing.Pending)?.id == it.armed.id
        }

    /**
     * F2 — record a TERMINAL emission of the CURRENT canonical page into the LRU snapshot map.
     * The page guard drops late replies raced from a previous page ; `transsearch` renders never
     * call this (a search view is not a canonical page).
     */
    private fun recordSnapshot(topic: Topic, anonymousCache: Boolean = false) {
        if (topic.page != request.page || ownerGeneration == invalidSnapshotOwner) return
        if (_state.value.needsRevalidation) return
        // #779 — the in-memory LRU may be replayed after a page/account round-trip. A transient
        // anti-CSRF form is tied to one live render and must be fetched again, never snapshotted.
        val evicting = pageSnapshots.size == MAX_PAGE_SNAPSHOTS && topic.page !in pageSnapshots
        val previousLayout = sessionLayout
        pageSnapshots[topic.page] = TopicPageEmission(
            topic.copy(pollVoteForm = null), provisional = false, anonymousCache = anonymousCache,
        )
        if (!anonymousCache && topic.cat == request.cat && topic.post == request.post) {
            sessionLayout = topic.pageLayout()
        }
        if (evicting || previousLayout != sessionLayout) {
            _state.update { it.copy(previewRevision = it.previewRevision + 1) }
        }
    }

    private fun Topic.pageLayout() = TopicPageLayout(
        canReply = canReply,
        poll = poll,
        vote = pollVoteForm?.takeIf { it.hashCheck.isNotBlank() }?.withoutPollVoteSubmitCapability(),
        avatars = sessionLayout?.avatars.orEmpty().withPageAvatars(posts),
    )

    /** Iteration is intentional. LinkedHashMap.get promotes a page in the access-order LRU. */
    private fun peekSnapshot(page: Int): TopicPageEmission? =
        pageSnapshots.entries.firstOrNull { it.key == page }?.value

    internal fun peekPageSnapshot(page: Int): Topic? = peekSnapshot(page)?.topic

    internal fun previewForPage(page: Int): TopicPagePreview? {
        val source = _state.value.mode as? TopicUiState.Mode.Loaded
        // A second swipe may expose either neighbour during grace or a cold load.
        if (source?.fromSearch == true) return null
        return (peekSnapshot(page) ?: _state.value.cachedNeighbours[page])?.let { snapshot ->
            val landing = resolveSwipeLanding(request.page, page, pageAnchors[page])
            resolveTopicPreview(loadedMode(snapshot), landing)
        }
    }

    private fun invalidatePreviews() {
        _state.update { it.copy(previewEpoch = it.previewEpoch + 1) }
    }

    /**
     * A dirty neighbour can still be frozen even when the current mode is unchanged. Removing
     * it advances [TopicUiState.previewEpoch], recreating motion and cancelling the current drag.
     */
    private fun removeSnapshot(page: Int) {
        if (pageSnapshots.remove(page) != null && page != request.page) invalidatePreviews()
    }

    private fun invalidatePageSnapshots() {
        pageSnapshots.clear()
        cancelNeighbours()
        invalidatePreviews()
    }

    /** Reject a queued effect superseded by another selection, including A → B → A. */
    internal fun ownsLanding(effect: TopicEffect): Boolean = validatedAppliedLanding(effect) != null

    // ─── #895 étape 4 — page switch engine (unbranched until the navigation PR) ──

    /**
     * #782/#895 étape 4 — mirror the jump chain's availability into state after EVERY mutation
     * (push / pop / clear), so the screen's `BackHandler(enabled = canReturnFromJump)` always
     * reflects the chain the next back gesture would unwind. StateFlow conflation makes the
     * no-change case free.
     */
    private fun syncJumpAvailability() {
        val available = jumpStack.isNotEmpty()
        _state.update { it.copy(canReturnFromJump = available) }
    }

    /**
     * F1/F3 — the screen reports the CURRENT page's reading anchor (on scroll settle / departure).
     * Feeds the RAM anchor map (revisit landings) and mirrors the primitives into the
     * [SavedStateHandle] so a process death restores the position of the page being read.
     */
    fun reportPageAnchor(anchor: TopicScrollAnchor) {
        pageAnchors[request.page] = anchor
        persistPageAnchor(anchor)
    }

    private fun persistPageAnchor(anchor: TopicScrollAnchor?) {
        savedStateHandle[KEY_ANCHOR_INDEX] = anchor?.index
        savedStateHandle[KEY_ANCHOR_OFFSET] = anchor?.offset
        savedStateHandle[KEY_ANCHOR_POST_ID] = anchor?.postId
    }

    /**
     * #1300 — acknowledge that the screen applied this exact landing effect. The referential
     * identity check prevents a late completion from acknowledging a newer same-page landing;
     * [TopicUiState.Landing.Applied] then lets a remounted composition restore its local alignment
     * gate without replaying the one-shot scroll.
     */
    fun onLandingApplied(effect: TopicEffect, anchor: TopicScrollAnchor? = null) {
        val visit = validatedAppliedLanding(effect) ?: return
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded
        if (loaded?.fromSearch == false && loaded.topic.page == visit.armed.page) {
            anchor?.let(::reportPageAnchor)
        }
        if (visit.flagRead) savedStateHandle[KEY_SCROLL_TO_CONSUMED] = true
        setLandingVisit(visit.copy(effect = null, applied = true))
    }

    /** Validate every owner and phase guard before acknowledging a delivered landing. */
    private fun validatedAppliedLanding(effect: TopicEffect): LandingVisit? =
        unacknowledgedDelivery()
            ?.takeIf { it.effect === effect && _state.value.mode is TopicUiState.Mode.Loaded }

    /**
     * F1 — MANUAL page change (pager, ‹/› FABs, swipe, boundary cards, page picker). Clears the
     * #782 jump chain (browser-like, same rule as today's `onOpenPage`). Landing : saved anchor
     * of the target if any, else bottom on a strict « page - 1 » reading step (#412), else top.
     */
    fun switchToPage(target: Int, departureAnchor: TopicScrollAnchor? = null) {
        if (target == request.page || target < 1) return
        jumpStack.clear()
        syncJumpAvailability()
        internalSwitch(
            target = target,
            departureAnchor = departureAnchor,
            landing = PendingLanding.PageStep(request.page),
        )
    }

    /**
     * #699/#782 — jump to a cited post : push the departure `{page, tap-time anchor}` on the jump
     * chain, switch when needed and land on [numreponse]. A same-page jump dispatches against the
     * page already on screen; a missing post on a settled page gets one forced cache-aside reload
     * under the same owner (#1447), so a recent citing post can appear even inside the cache TTL.
     * Missing posts in search results first reclaim the canonical snapshot under a new owner,
     * then share that same bounded retry and failure settlement instead of switching pages.
     */
    fun goToPost(targetPage: Int, numreponse: Int, departureAnchor: TopicScrollAnchor? = null) =
        goToPost(targetPage, numreponse, departureAnchor, departureAnchor?.let { PendingLanding.Anchor(it) })

    private fun goToPost(
        targetPage: Int,
        numreponse: Int,
        departureAnchor: TopicScrollAnchor?,
        returnLanding: PendingLanding?,
    ) {
        if (jumpStack.size >= JUMP_STACK_MAX) jumpStack.removeFirst()
        jumpStack.addLast(TopicJumpFrame(request.page, returnLanding))
        syncJumpAvailability()
        if (targetPage == request.page) {
            departureAnchor?.let { reportPageAnchor(it) }
            val leavingSearch = missingPostNeedsSearchTakeover(numreponse)
            val canonicalLoadRequired = leavingSearch && !restoreCanonicalPageFromSearch()
            armLanding(PendingLanding.Post(numreponse))
            if (canonicalLoadRequired) {
                startPageLoad(showLoading = true, refreshMissingPost = true)
            } else {
                dispatchLandingAgainstScreen()
                loadMissingSamePagePost(numreponse, reloadCanonicalPage = leavingSearch)
            }
            return
        }
        internalSwitch(targetPage, departureAnchor, landing = PendingLanding.Post(numreponse))
    }

    private fun missingPostNeedsSearchTakeover(numreponse: Int): Boolean {
        val current = _state.value
        val topic = (current.mode as? TopicUiState.Mode.Loaded)?.topic ?: return false
        val searchOwnsPage = current.search.showingFilteredResults ||
            searchJob?.isActive == true || searchCursorIndex >= 0
        // A citation already displayed in the results keeps its existing in-results jump.
        return searchOwnsPage && topic.posts.none { it.numreponse == numreponse }
    }

    /** #1447 — reclaim search ownership; return false when no canonical snapshot can be restored. */
    private fun restoreCanonicalPageFromSearch(): Boolean {
        submitAcknowledgements.clear()
        becomePageOwner()
        savedStateHandle[KEY_FORCE_REFRESH_DONE] = true
        val snapshot = pageSnapshots[request.page] ?: return false
        _state.update {
            it.copy(
                mode = loadedMode(snapshot),
                availablePages = (1..snapshot.topic.totalPages).toList(),
                search = it.search.capturingAnchor(snapshot.topic),
            )
        }
        return true
    }

    private fun loadMissingSamePagePost(numreponse: Int, reloadCanonicalPage: Boolean = false) {
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded ?: return
        // A provisional emission or an LRU snapshot whose load is still running must wait for
        // that owner's terminal content. In particular, a second jump shares the pending retry.
        val awaitingContent = loaded.provisional || loadJob?.isActive == true
        val missingPost = loaded.topic.posts.none { it.numreponse == numreponse }
        // A search exit still reloads a restored snapshot to rehydrate transient poll forms.
        // Only an absent target needs to bypass TTL and settle a retained landing on failure.
        val needsPageReload = reloadCanonicalPage || missingPost
        if (loaded.topic.page == request.page && !awaitingContent && needsPageReload) {
            startPageLoad(showLoading = false, refreshMissingPost = missingPost)
        }
    }

    /**
     * #782 — unwind ONE quote jump : land back on the departure page at the captured position.
     * Citing-post jumps from filtered results use the badge's post, or top if it is absent.
     * Returns `false` when the chain is empty — the caller (screen back handling) then lets the
     * system back leave the topic. A return is never a « page - 1 » reading step (no bottom).
     */
    fun returnFromJump(departureAnchor: TopicScrollAnchor? = null): Boolean {
        val frame = jumpStack.removeLastOrNull() ?: return false
        syncJumpAvailability()
        val landing = frame.landing
        if (frame.page == request.page) {
            departureAnchor?.let { reportPageAnchor(it) }
            // Same-page settles overwrite pageAnchors with the arrival, so only the frame's
            // captured landing can restore the departure. Without it, use the explicit top fallback.
            armLanding(landing ?: PendingLanding.Top)
            dispatchLandingAgainstScreen(terminal = loadJob?.isActive != true)
        } else {
            internalSwitch(frame.page, departureAnchor, landing = landing)
        }
        return true
    }

    /** Apply a full-editor event once, after the initial account verdict is available. */
    suspend fun applySubmitResult(result: TopicSubmitResult) {
        initialAuthObserved.await()
        val account = _state.value.connectedPseudo?.let(::canonicalizePseudo)
        if (account == null || !account.equals(result.account, ignoreCase = true)) return
        if (savedStateHandle.get<Long>(KEY_SUBMIT_CONSUMED_ID) == result.eventId) return
        applySubmitResult(result.targetPage, result.scrollTo, result.quotedNumreponses, result.operation)
        // Acceptance, identity and wait deadline are saved before marking or removing the relay.
        savedStateHandle[KEY_SUBMIT_CONSUMED_ID] = result.eventId
    }

    /**
     * Post-submit result delivered to THIS retained ViewModel (Sol GO, option A) : the editor /
     * quick-reply sheet publishes `{targetPage, scrollTo, quotedNumreponses}` after a successful
     * POST ; the target falls back on the CANONICAL current page (never the route page). Dirties the
     * target snapshot and force-fetches it. The single #226 redirect budget is armed only when that
     * target was the known tail before the submit (#1243). Landing, by priority :
     * - [quotedNumreponses] non-empty (#974/#1243) → the HIGHEST cited post (the one closest to
     *   the end, where the reading resumes) when it is on the landing page ; if absent, no scroll
     *   is emitted, because a reply to an older post must not throw the reader onto the fresh post
     *   at the bottom ;
     * - `scrollTo` (edit, HFR's `#t{N}`) → that post ;
     * - bottom (`#bas`, plain reply) only from the known tail; otherwise the current reading
     *   position is left untouched and a Snackbar offers the tail as an explicit action.
     *
     * Sheet submissions publish; the full editor supplies its explicit operation through the relay.
     *
     * Editing the last post on page N invalidates all RAM snapshots, but only the target page
     * is force-refreshed. Room keeps the separate recap on N+1 until that page is fetched again.
     * A fresh authenticated copy can therefore show the previous text for the rest of its 60 s
     * TTL. The next visit after expiry triggers a refresh.
     */
    fun applySubmitResult(
        targetPage: Int?,
        scrollTo: Int?,
        quotedNumreponses: List<Int> = emptyList(),
        operation: PostSubmitOperation = PostSubmitOperation.Publish,
    ) {
        val target = targetPage ?: request.page
        val plan = submitRefreshPlan(
            target = target,
            scrollTo = scrollTo,
            quotedNumreponse = quotedNumreponses.maxOrNull(),
        )
        // F2 — the submitted-to page is dirty : its snapshot must never serve again as terminal.
        // An edit can also change the recap on the next page.
        if (operation == PostSubmitOperation.Edit) invalidatePageSnapshots() else removeSnapshot(target)
        jumpStack.clear()
        syncJumpAvailability()
        val acknowledgementId = submitAcknowledgements.accept(
            _state.value.connectedPseudo?.let(::canonicalizePseudo).orEmpty(),
            operation,
            predictedLastPage = predictedSubmitLastPage(plan),
        )
        performSubmitRefresh(plan, TopicRefreshKind.PostSubmit, acknowledgementId)
    }

    /**
     * #1437 — the last-page offer is already certain at acceptance when the canonical pager known
     * BEFORE the refresh ends beyond the submit target: such a submit never redirects, and a pager
     * that shrank meanwhile (deletions) is resolved by the click's own redirect. The acknowledgement
     * then carries the offer at once instead of gaining it after a slow refresh. The canonical
     * pager is read, not the displayed topic: a transsearch page has its own, and the plan excludes
     * submissions from its results from both prediction and terminal enrichment.
     */
    private fun predictedSubmitLastPage(plan: SubmitRefreshPlan): Int? =
        _state.value.availablePages.lastOrNull()?.takeIf {
            plan.submittedElsewhereNotificationAllowed && !plan.overflowRedirectAllowed && it > plan.initialTarget
        }

    /** Resolve a possibly stale last-page offer with its own single redirect, only after the click. */
    fun openSubmittedPostPage(page: Int, departureAnchor: TopicScrollAnchor? = null) {
        if (page < 1) return
        submitAcknowledgements.clear()
        departureAnchor?.let { pageAnchors[request.page] = it }
        removeSnapshot(page)
        jumpStack.clear()
        syncJumpAvailability()
        performSubmitRefresh(
            plan = SubmitRefreshPlan(
                initialTarget = page,
                landing = PendingLanding.Bottom,
                overflowRedirectAllowed = false,
                submittedElsewhereNotificationAllowed = false,
                lastPageRedirectAllowed = true,
            ),
            submitRefreshKind = TopicRefreshKind.PostSubmitJump,
        )
    }

    /**
     * Build the post-submit refresh policy from the pre-refresh screen state only where it is
     * genuinely stable :
     * - the #226 overflow redirect is allowed only for a plain reply from the known tail. A quote
     *   submit never chases the new tail, because the user is resuming from the cited post ;
     * - the last-page offer is predicted at acceptance when the known pager proves it
     *   ([predictedSubmitLastPage]), otherwise decided after the refresh, when the refreshed
     *   [Topic.totalPages] is known and no redirect has already happened. This keeps stale-origin,
     *   unknown-count and quote-overflow submits on their source page while still offering an
     *   explicit jump to the end of the topic; totalPages does not locate the submitted post.
     */
    private fun submitRefreshPlan(target: Int, scrollTo: Int?, quotedNumreponse: Int?): SubmitRefreshPlan {
        val current = _state.value
        val loadedMode = current.mode as? TopicUiState.Mode.Loaded
        // Capture before performSubmitRefresh takes ownership and replaces the page. The provenance
        // is read from the DISPLAYED page, never from the search cursor / filtered flag: a later
        // search without result resets both while the previous transsearch page stays on screen.
        val fromSearchResults = loadedMode?.fromSearch == true
        val displayedTargetTopic = loadedMode?.topic?.takeIf { it.page == target }
        val terminalTargetTopic = displayedTargetTopic?.takeIf { !loadedMode.provisional }
        val targetWasKnownTail = terminalTargetTopic?.totalPages == target
        // Bottom landing only from the known tail (contract above), also when the page is provisional.
        val provisionalSamePagePlainReply = scrollTo == null &&
            quotedNumreponse == null &&
            loadedMode?.provisional == true &&
            displayedTargetTopic?.totalPages == target
        return SubmitRefreshPlan(
            initialTarget = target,
            landing = when {
                quotedNumreponse != null -> PendingLanding.PostOrBottom(quotedNumreponse)
                scrollTo != null -> PendingLanding.Post(scrollTo)
                targetWasKnownTail || provisionalSamePagePlainReply -> PendingLanding.Bottom
                else -> null
            },
            overflowRedirectAllowed = scrollTo == null && quotedNumreponse == null && targetWasKnownTail,
            submittedElsewhereNotificationAllowed = !fromSearchResults &&
                (scrollTo == null || quotedNumreponse != null),
        )
    }

    /**
     * F4 — the shared switch machinery : anchor saved, ownership taken (generation bump + cancels),
     * entry intentions superseded, canonical page updated, landing armed by priority, memory
     * snapshot activated atomically (no Loading) else skeleton, then the cache-aside collect.
     */
    private fun internalSwitch(
        target: Int,
        departureAnchor: TopicScrollAnchor?,
        landing: PendingLanding?,
    ) {
        submitAcknowledgements.clear()
        // A prepared Room row can be displayed at UP. It remains provisional and still goes
        // through the normal foreground observation, including its authenticated GET when anonymous.
        val neighbour = _state.value.cachedNeighbours[target]?.takeIf { landing is PendingLanding.PageStep }
        // F4 step 1 — save the departure anchor before anything else.
        departureAnchor?.let { pageAnchors[request.page] = it }
        // Steps 2-3 — new owner : generation bump + cancel search / form fetch / load / prefetch.
        becomePageOwner()
        // A navigation supersedes the #231 catch-up (entry intention of the ENTRY page) ; the
        // initial scrollTo supersession is handled by armLanding below (Sol points 4-5).
        savedStateHandle[KEY_FORCE_REFRESH_DONE] = true
        // A second selection can interrupt grace or an error. Never offer a return to the
        // target itself or to the independent pager of a transsearch response.
        val current = _state.value
        val source = current.returnPage ?: request.page.takeIf { current.mode is TopicUiState.Mode.Loaded }
        // Step 4 — the canonical current page (route stays untouched, F1).
        updateCanonicalPage(target)
        // Step 5 — landing by priority (F3) : explicit > saved anchor > page-1 bottom > top.
        // Armed AFTER the ownership bump and the page update, so it carries the right tags.
        armLanding(landing ?: pageAnchors[target]?.let { PendingLanding.Anchor(it) } ?: PendingLanding.Top)
        // Steps 6-8 — activate the RAM snapshot or prepared cache row with the current blacklist
        // and refresh in place. A miss keeps the CURRENT page on screen
        // under a grace timer (#910 stale-while-switching) — the skeleton only appears when the
        // target genuinely takes longer than the grace, or when there is nothing to keep showing.
        val snapshot = pageSnapshots[target] ?: neighbour
        val displayed = _state.value.mode as? TopicUiState.Mode.Loaded
        when {
            snapshot != null -> {
                _state.update {
                    it.copy(
                        mode = loadedMode(snapshot),
                        returnPage = null,
                        availablePages = (1..snapshot.topic.totalPages).toList(),
                        search = it.search.capturingAnchor(snapshot.topic),
                    )
                }
                recordPageVisit()
                dispatchLandingAgainstScreen()
                startPageLoad(showLoading = false)
            }
            displayed != null && !displayed.fromSearch && displayed.topic.page != target -> {
                // #910 — the departed page stays visible, flagged provisional : the pill keeps
                // describing the displayed content (#877 rule) and the 2 dp hairline signals the
                // switch. A fast target (Room hit ~30 ms, quick network) swaps Loaded→Loaded
                // with zero flash ; the grace timer inside startPageLoad posts the skeleton
                // only if nothing arrived in time.
                _state.update {
                    it.copy(mode = displayed.copy(provisional = true), returnPage = displayed.topic.page)
                }
                startPageLoad(showLoading = false, graceLoading = true) { recordPageVisit() }
            }
            else -> {
                _state.update { it.copy(returnPage = source?.takeUnless { page -> page == target }) }
                startPageLoad(showLoading = true) { recordPageVisit() }
            }
        }
    }

    /**
     * Dispatch the pending landing against the page already on screen (same-page / snapshot).
     * Synchronous since the r2 gate : [dispatchPendingLanding] no longer suspends, so there is no
     * untagged coroutine racing a newer navigation.
     * [terminal] settles a return on an established page when no load is pending. Snapshot
     * activations keep the default false because their new owner's load has yet to start.
     */
    private fun dispatchLandingAgainstScreen(terminal: Boolean = false) {
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded ?: return
        dispatchPendingLanding(loaded.topic, terminal = terminal && !loaded.provisional)
    }

    /**
     * Sol point 3 — the post-submit force fetch of the retained ViewModel, #226 anti-chase
     * included : the freshly-created-last-page redirect happens INTERNALLY (one switch, budget
     * consumed BEFORE it) and its landing is terminal. The current content stays on screen while
     * the same page refreshes (zero-flash) ; switching to another page without a snapshot shows
     * the skeleton (its content is unknown).
     *
     * konsist:bypass-prefetch-guard — deliberate authenticated refetch following an explicit
     * submit result ; ownership taken via [becomePageOwner] (which cancels the anonymous warmup),
     * never an anonymous prefetch escalating to authenticated.
     */
    private fun performSubmitRefresh(
        plan: SubmitRefreshPlan,
        submitRefreshKind: TopicRefreshKind,
        acknowledgementId: Long? = null,
    ) {
        val recordLandingVisit = submitLandingVisit(submitRefreshKind)
        becomePageOwner()
        // #1301 — expose the durable cause synchronously, before any adoption or network wait.
        _state.update { it.copy(refreshKind = submitRefreshKind) }
        savedStateHandle[KEY_FORCE_REFRESH_DONE] = true
        adoptSubmitTarget(plan.initialTarget, plan.landing)
        val generation = ownerGeneration
        loadJob = viewModelScope.launch {
            // Gate Sol PR1 (récursion fragile → ITÉRATIF) : the #226 redirect continues INSIDE
            // this job under the SAME ownership — no self-cancelling re-own mid-coroutine.
            var target = plan.initialTarget
            var redirected = false
            var redirectAvailable = plan.overflowRedirectAllowed || plan.lastPageRedirectAllowed
            while (true) {
                try {
                    val topic = topicRepository.refreshTopicPage(request.cat, request.post, target)
                    ensureActive()
                    if (generation != ownerGeneration) return@launch
                    val shouldRedirect = redirectAvailable && plan.needsTailRedirect(target, topic.totalPages)
                    _state.update {
                        it.copy(
                            mode = loadedMode(topic),
                            needsRevalidation = it.needsRevalidationAfterLoad(),
                            availablePages = (1..topic.totalPages).toList(),
                            search = it.search.capturingAnchor(topic),
                            // #1301 — the first #226 response is not terminal when it redirects.
                            refreshKind = if (shouldRedirect) {
                                submitRefreshKind
                            } else {
                                TopicRefreshKind.None
                            },
                        )
                    }
                    recordLandingVisit(topic)
                    // Plain-reply overflow and the explicit last-page action each get one
                    // redirect per refresh. Quote submissions still stay on the cited page.
                    // Consume before switching: a moving tail can never make this loop chase it.
                    if (shouldRedirect) {
                        redirectAvailable = false
                        redirected = true
                        removeSnapshot(target)
                        removeSnapshot(topic.totalPages)
                        target = topic.totalPages
                        adoptSubmitTarget(target, plan.landing)
                        continue
                    }
                    alignSubmittedPage(plan, topic)
                    recordSnapshot(topic)
                    dispatchPendingLanding(topic, terminal = true)
                    val offeredLastPage = topic.totalPages.takeIf {
                        plan.submittedElsewhereNotificationAllowed && !redirected && it > target
                    }
                    acknowledgementId?.let { submitAcknowledgements.refreshed(it, offeredLastPage) }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (@Suppress("TooGenericExceptionCaught") refreshError: Exception) {
                    // Same contract as the historical post-submit failure : HFR accepted the POST,
                    // tell the user, resolve the landing without scrolling a stale page, then fall
                    // back to the cache-aside path with a Retry affordance.
                    android.util.Log.w(LOG_TAG, "Submit-result refresh failed", refreshError)
                    if (generation != ownerGeneration) return@launch
                    handleSubmitRefreshFailure(acknowledgementId, generation, recordLandingVisit)
                }
                return@launch
            }
        }
    }

    private fun submitLandingVisit(kind: TopicRefreshKind): (Topic) -> Unit {
        val departingPage = request.page
        var recorded = false
        return { topic ->
            if (!recorded && (kind == TopicRefreshKind.PostSubmitJump || departingPage != topic.page)) {
                recorded = true
                recordPageVisit()
            }
        }
    }

    /** HFR may normalize the page even after our single redirect: the response owns the cursor. */
    private fun alignSubmittedPage(plan: SubmitRefreshPlan, topic: Topic) {
        if (plan.lastPageRedirectAllowed && topic.page != request.page) {
            updateCanonicalPage(topic.page)
            armLanding(plan.landing)
        }
    }

    private fun handleSubmitRefreshFailure(
        acknowledgementId: Long?,
        generation: Int,
        onFirstContent: (Topic) -> Unit,
    ) {
        _state.update { it.copy(refreshKind = TopicRefreshKind.None) }
        if (acknowledgementId != null) {
            submitAcknowledgements.refreshFailed(acknowledgementId)
        } else {
            submitAcknowledgements.refreshWarning(
                _state.value.connectedPseudo?.let(::canonicalizePseudo).orEmpty(),
            )
        }
        resolvePendingLandingWithoutScroll()
        settleRetainedPageLanding(generation)
        startPageLoad(
            showLoading = _state.value.mode !is TopicUiState.Mode.Loaded,
            settleRetainedPageOnCompletion = true,
            onFirstContent = onFirstContent,
        )
    }

    /**
     * Adopt [target] as the canonical submit-landing page : canonical page updated, content kept
     * on screen when it already shows something (zero-flash on the common same-page reply), the
     * skeleton only when the target's content is unknown, landing re-armed for the new page.
     */
    private fun adoptSubmitTarget(target: Int, landing: PendingLanding?) {
        if (target != request.page) {
            updateCanonicalPage(target)
            // A cross-page submit landing shows the skeleton unless a snapshot can bridge the
            // fetch — the dirty eviction in [applySubmitResult] only removed the TARGET page.
            if (pageSnapshots[target] == null) {
                _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
            }
        } else if (_state.value.mode !is TopicUiState.Mode.Loaded) {
            _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
        }
        _state.update { it.copy(returnPage = null) }
        armLanding(landing)
    }

    /**
     * F1 — the single writer of the canonical current page outside init : `request`/state,
     * [KEY_CURRENT_PAGE], and the [anchor] to restore for the new page.
     */
    private fun updateCanonicalPage(target: Int, anchor: TopicScrollAnchor? = pageAnchors[target]) {
        if (target != request.page) {
            clearPollVisit()
        }
        request = request.copy(page = target)
        savedStateHandle[KEY_CURRENT_PAGE] = target
        // Gate Sol PR1 r2 (réserve) — the persisted anchor must describe the NEW current page :
        // a known RAM anchor is copied immediately (a process death before the screen's next
        // reportPageAnchor would otherwise lose the restorable position) ; unknown → cleared.
        persistPageAnchor(anchor)
        // Only the current page's anchor can change. Refresh projections on departure even
        // if a quick A -> B -> A is conflated before the next composition.
        _state.update { it.copy(request = request, previewRevision = it.previewRevision + 1) }
    }

    internal fun setPageActive(active: Boolean) {
        val returning = pageActive.value == false
        pageActive.value = active
        if (active) {
            val loaded = _state.value.mode as? TopicUiState.Mode.Loaded ?: return
            maybeSchedulePrefetch(loaded.topic.totalPages, returning)
        } else {
            attemptedRevalidation = false
            cancelNeighbours(keepWarmups = true)
        }
    }

    /** The page GET carries the session and marks the topic read: a late probe waits for the return. */
    private suspend fun awaitPageNotHidden() {
        pageActive.first { it != false }
    }

    /** One job per physical neighbour across cache + network emissions, even if the tail grows. */
    private fun maybeSchedulePrefetch(totalPages: Int, returning: Boolean = false) {
        val state = _state.value
        if (pageActive.value != true || state.needsRevalidation || ownerGeneration == invalidSnapshotOwner) return
        val source = request
        val loaded = state.mode as? TopicUiState.Mode.Loaded
        if (loaded == null || loaded.fromSearch || loaded.topic.page != source.page) return
        val pages = listOf(source.page - 1, source.page + 1).filter { it in 1..totalPages }
        for (page in neighbourJobs.keys - pages.toSet()) {
            neighbourJobs.remove(page)?.cancel()
            _state.update { it.copy(cachedNeighbours = it.cachedNeighbours - page) }
        }
        for (page in pages) {
            neighbourJobs.getOrPut(page) {
                val warm = page !in completedWarmups && state.refreshKind != TopicRefreshKind.Revalidation
                viewModelScope.launch {
                    // Subscribe independently: a hot row is useful immediately, a cold one on Room invalidation.
                    launch { observeNeighbour(source, page) }
                    if (warm) {
                        if (returning) delay(WARMUP_RETURN_DELAY_MS)
                        topicRepository.prefetch(source.cat, source.post, page)
                        ensureActive()
                        completedWarmups += page
                    }
                }
            }
        }
    }

    private suspend fun observeNeighbour(source: TopicRequest, page: Int) {
        topicRepository.observeCachedTopicPage(source.cat, source.post, page)
            .catch { emit(null) }
            .collect { row ->
                currentCoroutineContext().ensureActive()
                val slot = row?.takeIf {
                    it.topic.cat == source.cat && it.topic.post == source.post && it.topic.page == page
                }
                _state.update { state ->
                    val slots = state.cachedNeighbours
                    state.copy(cachedNeighbours = if (slot == null) slots - page else slots + (page to slot))
                }
            }
    }

    private fun cancelNeighbours(keepWarmups: Boolean = false) {
        if (!keepWarmups) completedWarmups.clear()
        neighbourJobs.values.forEach { it.cancel() }
        neighbourJobs.clear()
        _state.update { it.copy(cachedNeighbours = emptyMap()) }
    }

    /**
     * #292 — deletes one of the user's own posts. The screen confirms first; this runs only after
     * the user accepts. We resolve `subcat` from the loaded topic (the route carries only
     * `cat`/`post`/`page`) and guard the [EditPostContext] invariants before calling the repository.
     * On success we force-refresh the current page so the removed post disappears (unless HFR
     * removed the whole topic — a defensive branch the UI doesn't reach today, since delete is only
     * offered on normal posts). `deletingNumreponse` gates the affordance and blocks a double-submit.
     */
    @Suppress("ComplexCondition") // one conjunction guarding a destructive action; each clause distinct.
    private fun deletePost(numreponse: Int) {
        if (_state.value.deletingNumreponse != null) return
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded
        val topic = loaded?.takeIf { it.cachedLayout == null }?.topic ?: return
        // Re-validate server-side, never trust the UI gate alone for a HFR-mutating delete: a stale
        // or buggy intent could carry the first post, a non-editable / foreign post, or arrive after
        // logout. We refuse to POST unless the post is present on the page, editable, the topic is
        // postable, the session is authenticated, and it is NOT the first post (deleting that removes
        // the whole topic — out of scope today). `subcat == 0` is a valid HFR value (cat without a
        // sub-category, cf. EditPostContext), so only the SUBCAT_UNKNOWN sentinel (-1) is rejected.
        val post = topic.posts.firstOrNull { it.numreponse == numreponse }
        val isFirstPost = topic.page == 1 && numreponse == topic.posts.firstOrNull()?.numreponse
        val ownedPost = post != null &&
            (post.isEditable || isOwnPostBySession(post, _state.value.connectedPseudo))
        if (ownedPost && !isFirstPost && topic.canReply &&
            _state.value.isAuthenticated && topic.subcat >= 0
        ) {
            runDeletion(numreponse, topic.subcat)
        }
        // else: stale/invalid request the UI gate should have prevented — silently no-op, no POST.
    }

    private fun runDeletion(numreponse: Int, subcat: Int) {
        val submittingAccount = _state.value.connectedPseudo?.let(::canonicalizePseudo)
        val context = EditPostContext(
            cat = request.cat,
            subcat = subcat,
            topicId = request.post,
            page = request.page,
            numreponse = numreponse,
        )
        _state.update { it.copy(deletingNumreponse = numreponse) }
        viewModelScope.launch {
            // #1144 — the POST runs on [externalScope], so a back press mid-request no longer aborts
            // a deletion the user explicitly confirmed. Everything BELOW still belongs to this
            // (cancellable) coroutine: if the screen is gone there is no state to update and no
            // snackbar to show. The outcome trail lives in DiagnosticsLog, written by the repository.
            val result = externalScope.awaitDetached { deletePostRepository.deletePost(context) }
            _state.update { it.copy(deletingNumreponse = null) }
            when (result) {
                is DeletePostResult.Success -> {
                    if (submittingAccount != null &&
                        submittingAccount == _state.value.connectedPseudo?.let(::canonicalizePseudo)
                    ) submitAcknowledgements.deleted(submittingAccount)
                    _effects.trySend(TopicEffect.PostDeleted)
                    // A normal-post delete keeps the topic alive → refresh so the post vanishes. A
                    // whole-topic delete (first post) would 404 on reload, so we skip the refetch and
                    // leave the page; the UI never offers delete on the first post today.
                    invalidatePageSnapshots()
                    if (!result.deletedWholeTopic) refreshAfterDelete()
                }
                is DeletePostResult.Failure ->
                    _effects.trySend(TopicEffect.PostDeleteFailed(result.reason.toDeleteFailureReason()))
            }
        }
    }

    /**
     * Network-first reload of the current page after a successful deletion, so the removed post is
     * gone immediately (a cache-aside reload would flash the stale cached page that still contains
     * it). On failure we fall back to the cache-aside path: the delete already succeeded, so the
     * worst case is a briefly-stale list that the normal refresh reconciles.
     *
     * Konsist guard: this function cancels the inflight prefetch AND calls `refreshTopicPage`, so it
     * carries the `konsist:bypass-prefetch-guard` marker (cf. `ArchitectureKonsistTest`).
     * The bypass is intentional: this is a deliberate authenticated refetch following an explicit
     * user-confirmed deletion, not an anonymous warmup escalating to authenticated.
     */
    private fun refreshAfterDelete() {
        becomePageOwner()
        // The list is removed below. A delivered effect may still be waiting for placement.
        deliveredLanding?.armed?.let { armLanding(it.landing, it.initialScrollTo) }
        _state.update { it.copy(mode = TopicUiState.Mode.Loading) }
        // Gate Sol PR1 r2 (bloquant 1) — ownership guard, like every other async producer.
        val generation = ownerGeneration
        loadJob = viewModelScope.launch {
            try {
                val topic = topicRepository.refreshTopicPage(request.cat, request.post, request.page)
                if (generation != ownerGeneration) return@launch
                publishPage(topic)
                dispatchPendingLanding(topic, terminal = true)
                recordSnapshot(topic)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") refreshError: Exception) {
                android.util.Log.w(LOG_TAG, "Post-delete refresh failed", refreshError)
                if (generation == ownerGeneration) loadCurrentPage(countVisit = false)
            }
        }
    }

    // ─── remove topic flag (#809) ─────────────────────────────────────────────────

    /**
     * #809 — user long-pressed the title : resolve THIS topic's drapeau, then either raise the
     * confirmation dialog ([RemoveTopicFlagState.Confirming]) or distinguish a certified absence
     * ([TopicEffect.TopicFlagNotFound]) from an unavailable lookup ([TopicEffect.TopicFlagUnavailable]).
     * The outcome rides the
     * screen's single [effects] channel like every other one-shot Toast (review finding : no parallel
     * consumable StateFlow). No-op while a lookup or a removal is already running, so a second
     * long-press during the (possibly network-bound) resolve cannot launch a duplicate.
     */
    @Suppress("TooGenericExceptionCaught") // Any resolve failure is unavailable, never certified absent;
    // cancellation is rethrown after releasing the state.
    fun requestRemoveTopicFlag() {
        val current = _removeTopicFlagState.value
        if (current is RemoveTopicFlagState.Resolving || current is RemoveTopicFlagState.Removing) return
        val account = _state.value.connectedPseudo?.lowercase() ?: return
        val authGeneration = favoriteAuthGeneration
        _removeTopicFlagState.value = RemoveTopicFlagState.Resolving
        viewModelScope.launch {
            // Gate Codex #809 — findFlag can die mid-resolve (an in-flight fetch cancelled by an
            // account switch, an unexpected runtime failure): report an unavailable lookup instead of
            // leaving the state wedged in Resolving with no event — the long-press would otherwise be
            // dead until the VM is recreated. CancellationException is rethrown (the scope is going
            // away) AFTER releasing the state.
            val flag = try {
                flagRepository.findFlag(cat = request.cat, topicId = request.post)
            } catch (cancelled: CancellationException) {
                if (authGeneration == favoriteAuthGeneration) _removeTopicFlagState.value = RemoveTopicFlagState.Idle
                throw cancelled
            } catch (_: Exception) {
                FlagLookup.Unavailable
            }
            if (authGeneration != favoriteAuthGeneration) return@launch
            when (flag) {
                is FlagLookup.Found -> _removeTopicFlagState.value = RemoveTopicFlagState.Confirming(flag.flag, account)
                FlagLookup.Absent, FlagLookup.Unavailable -> {
                    _effects.trySend(if (flag == FlagLookup.Absent) TopicEffect.TopicFlagNotFound
                        else TopicEffect.TopicFlagUnavailable)
                    _removeTopicFlagState.value = RemoveTopicFlagState.Idle
                }
            }
        }
    }

    /** #809 — user dismissed the confirmation dialog without confirming. */
    fun cancelRemoveTopicFlag() {
        if (_removeTopicFlagState.value is RemoveTopicFlagState.Confirming) {
            _removeTopicFlagState.value = RemoveTopicFlagState.Idle
        }
    }

    /**
     * #809 — user confirmed in the dialog : move to [RemoveTopicFlagState.Removing] (disables the
     * action), call the repository, then emit the one-shot outcome on [effects]. The repository owns
     * the cache reconciliation, so nothing optimistic happens here.
     */
    fun confirmRemoveTopicFlag() {
        val confirming = _removeTopicFlagState.value as? RemoveTopicFlagState.Confirming ?: return
        val (flag, account) = confirming
        val removing = RemoveTopicFlagState.Removing(flag)
        _removeTopicFlagState.value = removing
        viewModelScope.launch {
            try {
                // Review #809 — removeFlag CAN throw outside its Result (evictFlagFromCaches runs in
                // `.onSuccess`, past the internal runCatching) : fold a raw throw to Failure so the
                // user still gets feedback instead of a crash. Cancellation propagates untouched
                // (the finally below releases the lock either way) — and since #1144 that branch is
                // no longer dead code: the repository re-throws cancellation instead of folding it
                // into a failed Result.
                // #1144 — the delflag GET runs on [externalScope]: leaving the topic mid-request no
                // longer aborts a removal the user confirmed in the dialog.
                val result = runCatching { externalScope.awaitDetached { flagRepository.removeFlag(flag, account) } }
                    .getOrElse { raised ->
                        if (raised is CancellationException) throw raised
                        Result.failure(raised)
                    }
                if (_removeTopicFlagState.value === removing) {
                    _effects.trySend(
                        if (result.isSuccess) TopicEffect.TopicFlagRemoved else TopicEffect.TopicFlagRemovalFailed,
                    )
                }
            } finally {
                // #603 audit fix (fork #5) — always release the Removing lock, even if removeFlag
                // throws outside its Result (or the coroutine is cancelled). Otherwise the state stays
                // Removing forever and the anti double-tap guard wedges until the VM is recreated.
                if (_removeTopicFlagState.value === removing) _removeTopicFlagState.value = RemoveTopicFlagState.Idle
            }
        }
    }

    // ─── close poll (#1201) ───────────────────────────────────────────────────────

    /**
     * #1201 — drives the « Clore ce sondage » owner interaction. Explicit MVI state so the
     * confirmation gates the irreversible `close_sondage.php` call and the anti double-tap guard is
     * observable. The affordance itself is gated on HFR's owner-only `Poll.canClose` capability;
     * HFR remains the authority (an unauthorised close returns a [PollCloseResult.Failure]).
     */
    private val _closePollState = MutableStateFlow<ClosePollState>(ClosePollState.Idle)
    val closePollState: StateFlow<ClosePollState> = _closePollState.asStateFlow()

    /**
     * #1201/#1204 — the owner tapped « Clore » : raise the confirmation dialog. Defensive
     * fail-close guard — only from a loaded page carrying HFR's native close capability, and never
     * while a close is already in flight — so a stray intent from a non-owner or closed poll can
     * neither open a pointless dialog nor launch a duplicate call.
     */
    fun requestClosePoll() {
        if (_closePollState.value != ClosePollState.Idle) return
        if (currentPollCanClose()) {
            _closePollState.value = ClosePollState.Confirming
        }
    }

    private fun currentPollCanClose(): Boolean {
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded ?: return false
        return loaded.cachedLayout == null && loaded.topic.poll?.canClose == true
    }

    /**
     * #1201/#1204/#1206 — HFR confirmed the irreversible close; keep the displayed card and every
     * retained page snapshot for this topic terminal. A [Poll] has no stable identifier, but this
     * ViewModel and its snapshot LRU are scoped to one `(cat, post)`, which identifies the poll.
     */
    private fun markCurrentPollClosedLocally() {
        val currentTopic = (_state.value.mode as? TopicUiState.Mode.Loaded)?.topic ?: return
        if (currentTopic.poll == null) return

        sessionLayout = currentTopic.withClosedPoll().pageLayout()
        pageSnapshots.replaceAll { _, snapshot ->
            val topic = snapshot.topic
            if (
                topic.cat == currentTopic.cat &&
                topic.post == currentTopic.post &&
                topic.poll != null
            ) {
                snapshot.copy(topic = topic.withClosedPoll())
            } else {
                snapshot
            }
        }
        _state.update { state ->
            val loaded = state.mode as? TopicUiState.Mode.Loaded ?: return@update state
            state.copy(
                mode = loaded.copy(
                    topic = loaded.topic.withClosedPoll(),
                ),
                previewEpoch = state.previewEpoch + 1,
            )
        }
    }

    private fun Topic.withClosedPoll(): Topic {
        val currentPoll = poll ?: return this
        return copy(poll = currentPoll.copy(closed = true, canClose = false))
    }

    /** #1201 — the owner dismissed the confirmation dialog without closing. */
    fun cancelClosePoll() {
        if (_closePollState.value is ClosePollState.Confirming) {
            _closePollState.value = ClosePollState.Idle
        }
    }

    /**
     * #1201 — the owner confirmed : move to [ClosePollState.Closing] (disables the action), run the
     * detached GET, then emit the one-shot outcome on [effects]. On success, mark the local poll closed
     * before returning to [ClosePollState.Idle], then refresh the page to resynchronise the full model.
     * The closure is irreversible and the local terminal state is applied only after HFR confirms it,
     * so a failed refresh can never expose a second close action.
     */
    fun confirmClosePoll() {
        if (_closePollState.value != ClosePollState.Confirming) return
        // #1204 — the page may have refreshed while the confirmation dialog was open. Re-check
        // HFR's capability immediately before the irreversible network mutation.
        if (!currentPollCanClose()) {
            _closePollState.value = ClosePollState.Idle
            return
        }
        _closePollState.value = ClosePollState.Closing
        val cat = request.cat
        val topicId = request.post
        viewModelScope.launch {
            val result = try {
                // #1144 pattern — the GET runs on [externalScope] so leaving the topic mid-request no
                // longer aborts a closure the owner confirmed in the dialog.
                externalScope.awaitDetached { pollVoteRepository.closePoll(cat, topicId) }
            } catch (cancellation: CancellationException) {
                _closePollState.value = ClosePollState.Idle
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                android.util.Log.w(LOG_TAG, "Close poll failed", error)
                _effects.trySend(TopicEffect.PollCloseFailed)
                _closePollState.value = ClosePollState.Idle
                return@launch
            }
            when (result) {
                PollCloseResult.Success -> {
                    markCurrentPollClosedLocally()
                    _effects.trySend(TopicEffect.PollClosed)
                    _closePollState.value = ClosePollState.Idle
                    refreshAfterPollClosed()
                }
                PollCloseResult.Failure -> {
                    _effects.trySend(TopicEffect.PollCloseFailed)
                    _closePollState.value = ClosePollState.Idle
                }
            }
        }
    }

    /**
     * #1201 — reload the current page over the network so the freshly-closed poll surfaces its
     * server-authoritative `Poll.closed = true` (persisted by the repository cache). Mirrors the
     * generation-owned refresh of [refresh] : a page switch arriving meanwhile owns the page and the
     * late reload is dropped. A refresh failure is silent — the close already succeeded, the local poll
     * remains terminal and its toast fired ; a pull-to-refresh can resynchronise the full server model.
     */
    private fun refreshAfterPollClosed() {
        val displayed = _state.value.mode as? TopicUiState.Mode.Loaded ?: return
        if (displayed.topic.page != request.page) return
        becomePageOwner()
        removeSnapshot(request.page)
        val generation = ownerGeneration
        // konsist:bypass-prefetch-guard — deliberate authenticated refetch after the user's explicit
        // close mutation; [becomePageOwner] cancelled the anonymous warmup first.
        loadJob = viewModelScope.launch {
            try {
                val topic = topicRepository.refreshTopicPage(request.cat, request.post, request.page)
                if (generation != ownerGeneration) return@launch
                publishPage(topic)
                dispatchPendingLanding(topic, terminal = true)
                recordSnapshot(topic)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") refreshError: Exception) {
                android.util.Log.w(LOG_TAG, "Post-poll-close refresh failed", refreshError)
                settleRetainedPageLanding(generation)
            }
        }
    }

    /**
     * #986 — refresh the topic-level HFR favourite state when an eligible post menu opens. The
     * repository performs a bounded-fresh category-scoped lookup; a failure stays visibly
     * unavailable and can never degrade to the destructive `Ready(false)` path.
     */
    fun resolveFavoriteAtPostState() {
        val state = _state.value
        val pseudo = state.connectedPseudo
        val interactionInProgress = _favoriteAtPostState.value is FavoriteAtPostState.Adding ||
            _favoriteAtPostState.value is FavoriteAtPostState.ConfirmingMove
        val eligiblePseudo = pseudo?.takeIf { state.isAuthenticated }
        val canResolve = state.mode is TopicUiState.Mode.Loaded && !interactionInProgress
        if (eligiblePseudo != null && canResolve) {
            val authGeneration = favoriteAuthGeneration
            favoriteResolveJob?.cancel()
            _favoriteAtPostState.value = FavoriteAtPostState.Resolving
            favoriteResolveJob = viewModelScope.launch {
                val result = runCatching {
                    flagRepository.resolveFavorite(cat = request.cat, topicId = request.post)
                }.getOrElse { raised ->
                    if (raised is CancellationException) throw raised
                    Result.failure(raised)
                }
                (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                val stillOwned = authGeneration == favoriteAuthGeneration &&
                    _state.value.connectedPseudo.equals(eligiblePseudo, ignoreCase = true)
                if (stillOwned) {
                    _favoriteAtPostState.value = result.fold(
                        onSuccess = { FavoriteAtPostState.Ready(topicHasFavorite = it) },
                        onFailure = { FavoriteAtPostState.Unavailable },
                    )
                }
            }
        }
    }

    /**
     * #986 — first favourite adds directly; an existing favourite raises the confirmation state
     * because HFR will replace its unknown current position and offers no undo.
     */
    fun requestAddFavoriteAtPost(post: Post) {
        val ready = _favoriteAtPostState.value as? FavoriteAtPostState.Ready ?: return
        if (ready.topicHasFavorite) {
            _favoriteAtPostState.value = FavoriteAtPostState.ConfirmingMove(post)
        } else {
            startFavoriteAdd(post = post, topicHadFavorite = false)
        }
    }

    fun cancelMoveFavorite() {
        if (_favoriteAtPostState.value is FavoriteAtPostState.ConfirmingMove) {
            _favoriteAtPostState.value = FavoriteAtPostState.Ready(topicHasFavorite = true)
        }
    }

    fun confirmMoveFavorite() {
        val confirming = _favoriteAtPostState.value as? FavoriteAtPostState.ConfirmingMove ?: return
        startFavoriteAdd(post = confirming.post, topicHadFavorite = true)
    }

    /**
     * Captures the raw HFR tuple from the post currently displayed, then validates it and performs
     * the mutation inside the coroutine. [FlagAddContext] deliberately validates every field with
     * `require`; keeping its construction under [runCatching] prevents malformed cached/route data
     * from escaping synchronously through the Compose click handler.
     */
    private fun startFavoriteAdd(post: Post, topicHadFavorite: Boolean) {
        val request = favoriteAddRequest(post)
        if (request == null) {
            _favoriteAtPostState.value = FavoriteAtPostState.Ready(topicHadFavorite)
            return
        }

        val authGeneration = favoriteAuthGeneration
        _favoriteAtPostState.value = FavoriteAtPostState.Adding(topicHadFavorite)
        favoriteAddJob = viewModelScope.launch {
            try {
                val result = runCatching {
                    // [FlagAddContext]'s `require`s stay on THIS coroutine (a malformed tuple must
                    // fail here, not on the process-lifetime scope). #1144 — the final check and
                    // addflag write are detached so a back press can leave the action running.
                    val context = request.toContext()
                    externalScope.awaitDetached {
                        flagRepository.addFlag(context, request.account, allowMove = topicHadFavorite)
                    }.getOrThrow()
                }
                (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                val stillOwned = authGeneration == favoriteAuthGeneration &&
                    _state.value.connectedPseudo.equals(request.account, ignoreCase = true)
                if (stillOwned && result.exceptionOrNull() is FavoriteMoveConfirmationRequired) {
                    _favoriteAtPostState.value = FavoriteAtPostState.ConfirmingMove(post)
                } else if (stillOwned) {
                    _favoriteAtPostState.value = FavoriteAtPostState.Ready(
                        topicHasFavorite = result.isSuccess || topicHadFavorite,
                    )
                    _effects.trySend(
                        if (result.isSuccess) TopicEffect.PostFavoriteAdded else TopicEffect.PostFavoriteAddFailed,
                    )
                }
            } finally {
                if (
                    authGeneration == favoriteAuthGeneration &&
                    _favoriteAtPostState.value is FavoriteAtPostState.Adding
                ) {
                    _favoriteAtPostState.value = FavoriteAtPostState.Ready(topicHadFavorite)
                }
            }
        }
    }

    private data class FavoriteAddRequest(
        val account: String,
        val cat: Int,
        val subcat: Int?,
        val topicId: Int,
        val page: Int,
        val numreponse: Int,
        val ref: Int,
    ) {
        fun toContext(): FlagAddContext = FlagAddContext(
            cat = cat,
            subcat = subcat,
            topicId = topicId,
            page = page,
            numreponse = numreponse,
            ref = ref,
            postIndex = ref.takeIf { page == 1 },
        )
    }

    private fun favoriteAddRequest(post: Post): FavoriteAddRequest? {
        val state = _state.value
        val topic = (state.mode as? TopicUiState.Mode.Loaded)?.topic ?: return null
        val displayed = topic.posts.firstOrNull { it.numreponse == post.numreponse }
        return displayed?.quoteRef?.takeIf { it >= 1 }?.let { ref ->
            state.connectedPseudo?.takeIf { state.isAuthenticated }?.let { pseudo ->
                FavoriteAddRequest(
                    account = pseudo.lowercase(),
                    cat = state.request.cat,
                    subcat = topic.subcat.takeIf { it >= 0 },
                    topicId = state.request.post,
                    // The displayed page wins during provisional switches and search.
                    page = topic.page,
                    numreponse = displayed.numreponse,
                    ref = ref,
                )
            }
        }
    }

    // ─── intra-topic search (#546) ───────────────────────────────────────────────

    /**
     * Open the search bar. Gated on [TopicUiState.canOpenSearch] (authenticated + page on screen,
     * #877) — NOT on the transient `searchForm`, whose absence on a cache emission made the Loupe
     * vanish. When the form is missing (TTL-skip cache, provisional page), [ensureSearchForm]
     * fetches a fresh one in the background so the submit gate is usually satisfied by the time
     * the user finished typing ; a submit that still has no form fails explicitly (Toast).
     */
    private fun openSearch() {
        if (!_state.value.canOpenSearch) return
        _state.update { it.copy(search = it.search.copy(isActive = true)) }
        ensureSearchForm()
    }

    /**
     * #877 — background fetch of a fresh, authenticated page for the sole purpose of harvesting
     * its transient `searchForm` (hash_check). Never persisted beyond the normal page cache — the
     * session token itself is NEVER written to Room (cadrage : périssable + sensible). The fresh
     * page replaces the on-screen one through the single [loadedMode] seam (same page, newer
     * posts — an acceptable, even desirable, side effect). Failures are silent : the submit path
     * owns the explicit error surface.
     */
    private fun ensureSearchForm() {
        val loaded = _state.value.mode as? TopicUiState.Mode.Loaded ?: return
        // No fetch when : the form is already usable ; the page is provisional (the cache-aside
        // network refresh is in flight and will carry the form — if it fails, the terminal
        // re-emission drops `provisional` and a re-open of the bar or the submit failure path
        // retries from here) ; or a fetch is already running.
        val shouldFetch = loaded.topic.searchForm?.canSearch != true &&
            !loaded.provisional &&
            searchFormJob?.isActive != true
        if (!shouldFetch) return
        // Snapshot the request AND the generation token : `request` is a var (page changes mutate
        // it), and `request == fetchedFor` alone cannot tell two successive owners of the SAME
        // page apart (a refresh or a search taking over between our launch and our landing). Every
        // owner change bumps `ownerGeneration` (takeOverFromSearch / launchSearch), so a stale
        // form-fetch reply is dropped exactly like a stale transsearch reply (gate finding, #877).
        val fetchedFor = request
        val generation = ownerGeneration
        searchFormJob = viewModelScope.launch {
            runCatching {
                topicRepository.refreshTopicPage(fetchedFor.cat, fetchedFor.post, fetchedFor.page)
            }.onSuccess { fresh ->
                ensureActive()
                // Latest-wins : same page still on screen AND no newer owner took over.
                val stillCurrent = _state.value.mode is TopicUiState.Mode.Loaded &&
                    request == fetchedFor &&
                    generation == ownerGeneration
                if (stillCurrent) {
                    publishPage(TopicPageEmission(fresh, provisional = false, fromNetwork = true))
                    dispatchPendingLanding(fresh, terminal = true, fromNetwork = true)
                    // F2 — a fresh authenticated render of the current page is terminal : record it.
                    recordSnapshot(fresh)
                }
            }
        }
    }

    /**
     * Close the search bar and drop any active filtered view by reloading the normal current page.
     * The typed criteria are kept so re-opening restores them. We only reload when a search was
     * actually applied, including a previous batch kept on screen after a later empty search.
     */
    private fun closeSearch() {
        val current = _state.value
        val loaded = current.mode as? TopicUiState.Mode.Loaded
        _state.update {
            it.copy(search = it.search.copy(isActive = false, status = TopicSearchStatus.Idle))
        }
        // Closing an unsubmitted bar must not orphan a cache-aside load or its grace timer.
        searchFormJob?.cancel()
        when {
            loaded?.fromSearch == true -> loadCurrentPage(
                entryLanding = pageAnchors[request.page]?.let { PendingLanding.Anchor(it) },
            )
            current.search.status == TopicSearchStatus.Loading -> takeOverFromSearch()
        }
    }

    /**
     * Cancel any in-flight intra-topic search and bump [ownerGeneration] so a `transsearch` reply
     * that is still on the wire is dropped on arrival. Called at the head of every normal-load path
     * (load / refresh / force-refresh / post-delete) so a stale search result can never overwrite a
     * more recent normal page (latest-wins strict).
     *
     * Also clears a `status == Loading` left dangling by the cancelled search: bumping the generation
     * drops the reply, but [submitSearch]'s own `status = Done/Error` write is then guarded out, so
     * without this reset the search bar would spin forever after a normal load took over. We reset to
     * [TopicSearchStatus.Idle] only the Loading state — the bar stays open (`isActive` kept) with the
     * typed criteria preserved so the user can retry; we never close the bar from here.
     */
    private fun takeOverFromSearch() {
        ownerGeneration++
        excerptPreparation?.cancel()
        searchJob?.cancel()
        // #877 — a form fetch tied to the outgoing page is moot (its inject guard would drop the
        // result anyway) : cancel it so it does not waste a network round-trip.
        searchFormJob?.cancel()
        // A normal-load path owns the page now, so the result cursor history is stale: a later
        // next/prev would step from a position that no longer matches what is on screen. Reset it
        // and clear the navigation affordances. (Covers closeSearch, which routes through here.)
        resetSearchCursors()
        // Clear the prev/next affordances UNCONDITIONALLY — not just on a mid-flight Loading search:
        // after a completed (Done) search, a refresh / page change / normal load takes over the page,
        // and lingering arrows would become no-op clicks over a non-search page (Codex review). Also
        // reset a dangling Loading to Idle so the bar doesn't spin forever after the takeover.
        _state.update {
            val s = it.search
            it.copy(
                search = s.copy(
                    status = if (s.status == TopicSearchStatus.Loading) TopicSearchStatus.Idle else s.status,
                    canGoPreviousResult = false,
                    canGoNextResult = false,
                    // #879/#894 — a normal load owns the page again : the filtered-results footer,
                    // its resume cursor and the frozen criteria are stale, reset them (transverse
                    // risk : state de résultats mal remis). `sessionAnchor` deliberately SURVIVES —
                    // it describes the page being read, and the incoming load refreshes it.
                    showingFilteredResults = false,
                    resumeCursor = null,
                    resultWord = "",
                    resultSpseudo = "",
                    resultAnchor = null,
                ),
            )
        }
    }

    /**
     * #894 — refresh [TopicSearchUiState.sessionAnchor] from a rendered REAL topic page. A
     * `transsearch` response ships its form without `firstnum`, so it can never overwrite the
     * anchor of the page the user was actually reading — exactly the intended no-op.
     */
    private fun TopicSearchUiState.capturingAnchor(topic: Topic): TopicSearchUiState =
        topic.searchForm?.firstnum?.let { copy(sessionAnchor = it) } ?: this

    /** Chantier B (#546) — drop the client-side result cursor history (no search position active). */
    private fun resetSearchCursors() {
        searchCursors.clear()
        searchCursorIndex = -1
    }

    /**
     * Submit a FRESH intra-topic search : `POST transsearch.php` (authenticated) with the parsed form +
     * the typed criteria, then render the returned topic page in [TopicUiState.Mode.Loaded].
     *
     * The current page STAYS visible while the POST is in flight — only `search.status` flips to
     * [TopicSearchStatus.Loading] (the search bar shows the progress), per the documented contract
     * ([TopicEffect.SearchFailed]'s KDoc : « the current page stays on screen »). We never switch the
     * whole screen to [TopicUiState.Mode.Loading], which would blank the posts the user is reading.
     *
     * Latest-wins : a generation token is snapshotted before the POST (incremented by every normal-load
     * path AND by a fresh submit through [searchJob]'s cancellation). The result page + final status
     * are applied ONLY while that token is still current, so a slow `transsearch` reply that lost the
     * race to a more recent normal page (refresh / page change / new search) is dropped, never written.
     *
     * Chantier B (#546) — in NON-FILTERED mode (`!onlyMatches`) HFR returns the FULL page of the first
     * match anchored on `#t<currentnum>` (no highlight), so we seed the result cursor history with that
     * match and scroll to it. Filtered mode (`onlyMatches`) keeps the prior behaviour : HFR returns the
     * matches-only page, which IS the result list, so there is no per-result navigation or scroll. A
     * « no result » page surfaces as [TopicSearchStatus.NoResults] (≠ Error), never a failure Toast.
     */
    private fun submitSearch() {
        val current = _state.value
        val form = (current.mode as? TopicUiState.Mode.Loaded)?.topic?.searchForm
        // Re-validate the gate server-side: never POST without a usable (authenticated) form.
        // #877 — with the icon decoupled from the transient form, this path is reachable when the
        // fresh-form fetch has not landed yet (or failed) : fail EXPLICITLY (same Toast as a
        // network search failure) and retry the form fetch, never a silent no-op tap. The toast
        // only fires on a submittable bar — a tap with empty criteria stays inert either way.
        // #894 — resolve the anchor of a FRESH search : « depuis le début » sends an explicit 0,
        // the default sends the anchor of the page the search starts from — the on-screen form's
        // `firstnum` (a real topic page) or, from a results page (whose form carries none), the
        // frozen session anchor. A default-mode submit with NO anchor available must fail
        // explicitly (same recovery as a missing form) — silently omitting `firstnum` would run a
        // whole-topic search the user did not ask for (cadrage F1).
        val anchor = if (current.search.fromStart) 0 else form?.firstnum ?: current.search.sessionAnchor
        if (form == null || !form.canSearch || anchor == null) {
            if (current.search.canSubmit) {
                // Gate r5 — SearchFailed is a GUARANTEED functional effect : own coroutine whose
                // suspending send is its terminal (and only) operation ; the form re-fetch below
                // runs independently and never races the delivery.
                viewModelScope.launch { _effects.send(TopicEffect.SearchFailed) }
                ensureSearchForm()
            }
            return
        }
        val request = TopicSearchRequest(
            form = form,
            word = current.search.word.trim(),
            spseudo = current.search.spseudo.trim(),
            onlyMatches = current.search.onlyMatches,
            // Fresh search : no cursor (HFR re-anchors on the first match at-or-after the anchor).
            anchor = anchor,
        )
        if (!current.search.canSubmit || !request.isMeaningful) return
        resetSearchCursors()
        launchSearch(request, isFresh = true)
    }

    /**
     * #894 — fetch the NEXT batch of a FILTERED result list (« Résultats suivants » footer, web
     * parity) : HFR's scan window truncated and its response advertised a resume cursor. The
     * continuation re-POSTs the FROZEN criteria with `currentnum = resumeCursor` and NO anchor
     * (cadrage F3) ; latest-wins via the same generation token as every search. The form is
     * re-read from the page on screen (a transsearch reply carries its own form).
     */
    private fun searchNextResultsPage() {
        val current = _state.value
        val form = (current.mode as? TopicUiState.Mode.Loaded)?.topic?.searchForm?.takeIf { it.canSearch }
        // One combined gate : a batch announced (hasMore ⇒ cursor non-null) + a usable form on the
        // rendered result page.
        val cursor = current.search.resumeCursor?.takeIf { current.search.hasMoreFilteredResults }
        if (cursor == null || form == null) return
        val request = TopicSearchRequest(
            form = form,
            // Gate #879 finding 1 — the cursor belongs to the SUBMITTED search : the next batch is
            // fetched with the frozen criteria, whatever the (editable) bar currently shows.
            word = current.search.resultWord,
            spseudo = current.search.resultSpseudo,
            onlyMatches = true,
            currentNum = cursor.toString(),
        )
        if (!request.isMeaningful) return
        launchSearch(request, isFresh = false)
    }

    /**
     * Chantier B (#546) — jump to the NEXT search result (non-filtered mode). Steps HFR's `currentnum`
     * cursor forward from the current match, OMITTING `firstnum` (the repository does, keyed on
     * [TopicSearchRequest.isStep]) so HFR truly advances instead of re-anchoring on the first match.
     */
    private fun nextResult() {
        val current = _state.value
        val form = navigableSearchForm(current).takeIf { searchCursorIndex >= 0 } ?: return
        launchSearch(stepRequest(form, current.search, cursor = searchCursors[searchCursorIndex]), isFresh = false)
    }

    /**
     * Chantier B (#546) — jump to the PREVIOUS search result (non-filtered mode). HFR is forward-only,
     * so we replay the cursor history : re-issue a FRESH search to reach the first match again, or a
     * STEP from the match just before the target, then scroll to the now-current cursor.
     */
    private fun prevResult() {
        val current = _state.value
        val form = navigableSearchForm(current).takeIf { searchCursorIndex > 0 } ?: return
        val targetIndex = searchCursorIndex - 1
        val request = if (targetIndex == 0) {
            // #894 (cadrage F5) — the replay to the FIRST result re-issues the fresh search with
            // the FROZEN criteria and the FROZEN anchor of the displayed search session : the
            // on-screen response form carries no anchor, and the editable bar may have changed.
            TopicSearchRequest(
                form = form,
                word = current.search.resultWord,
                spseudo = current.search.resultSpseudo,
                onlyMatches = false,
                anchor = current.search.resultAnchor,
            )
        } else {
            stepRequest(form, current.search, cursor = searchCursors[targetIndex - 1])
        }
        launchSearch(request, isFresh = false, rewindToIndex = targetIndex)
    }

    /**
     * Chantier B (#546) — the usable (authenticated) search form of the loaded page IF result
     * navigation applies, i.e. NON-filtered mode and a loaded page whose form `canSearch`. Returns
     * `null` to short-circuit a no-op next/previous, keeping those single-exit (detekt ReturnCount).
     */
    private fun navigableSearchForm(current: TopicUiState): TopicSearchForm? {
        if (current.search.onlyMatches) return null
        return (current.mode as? TopicUiState.Mode.Loaded)?.topic?.searchForm?.takeIf { it.canSearch }
    }

    /**
     * Chantier B (#546) — a next/previous STEP request : cursor set, NO anchor (re-sending one
     * re-anchors HFR on the first match). #894 (cadrage F5) — steps re-submit the FROZEN criteria
     * of the displayed search, never the live editable bar.
     */
    private fun stepRequest(
        form: TopicSearchForm,
        search: TopicSearchUiState,
        cursor: Int,
    ): TopicSearchRequest = TopicSearchRequest(
        form = form,
        word = search.resultWord,
        spseudo = search.resultSpseudo,
        onlyMatches = false,
        currentNum = cursor.toString(),
        isStep = true,
    )

    /** Search owns its own pager. During grace its form belongs to the last readable page. */
    private fun interruptSwitchForSearch(): Int? {
        val state = _state.value
        val loaded = state.mode as? TopicUiState.Mode.Loaded ?: return null
        val interruptedTarget = request.page.takeIf { state.returnPage != null }
        state.returnPage?.let(::updateCanonicalPage)
        armLanding(null)
        _state.update { it.copy(mode = loaded.copy(provisional = false), returnPage = null) }
        return interruptedTarget
    }

    /**
     * Chantier B (#546) — shared launcher for a fresh search, a forward step or a backward replay.
     * Snapshots the generation (latest-wins), keeps the current page on screen while the POST is in
     * flight and dispatches the result to [applySearchResult]. [rewindToIndex] is non-null only for a
     * « previous » replay : it tells [applySearchResult] which existing history slot we are landing on
     * instead of appending a new one.
     */
    private fun launchSearch(request: TopicSearchRequest, isFresh: Boolean, rewindToIndex: Int? = null) {
        // Take over from any previous search; cancel the in-flight normal load / prefetch so a late
        // observeTopicPage emission cannot land on top of the page this search is about to render.
        val generation = ++ownerGeneration
        endFirstContentSectionIfNeeded()
        searchJob?.cancel()
        loadJob?.cancel()
        cancelNeighbours()
        // Gate r4 (bloquant 1) — a search takeover supersedes an in-flight pull-to-refresh too.
        reclaimRefreshState()
        val interruptedTarget = interruptSwitchForSearch()
        _state.update { it.copy(search = it.search.copy(status = TopicSearchStatus.Loading)) }
        searchJob = viewModelScope.launch {
            try {
                val topic = topicSearchRepository.searchInTopic(request)
                // Drop a stale reply: a newer normal load / refresh / search bumped the generation.
                if (generation != ownerGeneration) return@launch
                applySearchResult(
                    topic,
                    isFresh = isFresh,
                    rewindToIndex = rewindToIndex,
                    submitted = request,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (noResults: NoTopicSearchResultsException) {
                android.util.Log.i(LOG_TAG, "Intra-topic search returned no result", noResults)
                if (generation != ownerGeneration) return@launch
                if (request.onlyMatches && !isFresh) {
                    // #894 — an empty FILTERED CONTINUATION (matches deleted since the previous
                    // batch advertised the cursor) is the END of the results, never « Aucun
                    // résultat » (cadrage F6) : keep the displayed batch, drop the cursor.
                    _state.update {
                        it.copy(
                            search = it.search.copy(
                                status = TopicSearchStatus.Done,
                                resumeCursor = null,
                            ),
                        )
                    }
                    return@launch
                }
                // Same dispatch as a parsed reply with no usable landing (fresh→no results,
                // rewind→replay failure ≠ end, forward→end of results).
                signalNoLanding(isFresh, rewindToIndex)
            } catch (@Suppress("TooGenericExceptionCaught") searchError: Exception) {
                android.util.Log.w(LOG_TAG, "Intra-topic search failed", searchError)
                if (generation != ownerGeneration) return@launch
                // Mark the failed search before notifying the reader.
                _state.update { it.copy(search = it.search.copy(status = TopicSearchStatus.Error)) }
                // #913 — resuming the interrupted target cancels this job. Keep delivery independent.
                viewModelScope.launch { _effects.send(TopicEffect.SearchFailed) }
                if (interruptedTarget != null) switchToPage(interruptedTarget)
            }
        }
    }

    /**
     * Chantier B (#546) — apply a `transsearch` result page. In FILTERED mode the page IS the result
     * list (no per-result navigation), so we render it and stop. In NON-FILTERED mode HFR anchors a
     * single match : we only swap the page on screen once we know the match is USABLE (so a step past
     * the last result leaves the current match in place — « ne pas naviguer en fin »). The client
     * cursor history is maintained (fresh seeds it, forward appends/advances, backward rewinds) and we
     * scroll to the match. A cursor that is null OR no longer a post on the page means : fresh → no
     * results ; step → end of results.
     */
    private suspend fun applySearchResult(
        topic: Topic,
        isFresh: Boolean,
        rewindToIndex: Int?,
        // #894 — the request this reply answers : its criteria are frozen into the state (gate
        // #879 finding 1 — the footer/steps must never mix new bar content with old results), its
        // `onlyMatches` snapshot dispatches the branch (never the live toggle, which the user may
        // have flipped mid-flight — Codex review), and its cursor drives the anti-loop guard.
        submitted: TopicSearchRequest,
    ) {
        if (submitted.onlyMatches) {
            // #894 — the filtered page is ONE batch of the result list. HFR advertises a further
            // batch through the response form's `currentnum` (truncated scan) ; a COMPLETE list
            // carries none. Anti-loop guard (cadrage F3) : a continuation cursor that did not
            // STRICTLY advance past the one we sent would re-serve the same batch forever — treat
            // it as the end instead.
            val sentCursor = submitted.currentNum?.toIntOrNull()
            val resumeCursor = topic.searchForm?.currentNum
                ?.takeIf { sentCursor == null || it > sentCursor }
            renderSearchPage(
                topic,
                TopicSearchStatus.Done,
                canPrev = false,
                canNext = false,
                filteredResumeCursor = resumeCursor,
                showingFiltered = true,
                submitted = submitted,
            )
            // Gate #879 finding 2 — the list content was replaced in place : reposition at the top
            // so the first results of this batch are visible (fresh AND continuation alike).
            _effects.send(TopicEffect.ScrollToTopOfResults)
            return
        }
        // `landed` = the returned cursor IF it is a real post on the page. A null cursor, or one
        // absent from the page (HFR's end sentinel is lastPost+1, never a real post), means no usable
        // match here.
        val cursor = topic.searchForm?.currentNum
        val landed = cursor?.takeIf { c -> topic.posts.any { it.numreponse == c } }
        // A forward step must ADVANCE — matches are in increasing numreponse order. A cursor that did
        // not move past the current one (re-anchor / stale parse) is the end of results, not a new hit.
        val forwardNoProgress = !isFresh && rewindToIndex == null && landed != null &&
            landed <= (searchCursors.getOrNull(searchCursorIndex) ?: Int.MIN_VALUE)
        if (landed == null || forwardNoProgress) {
            signalNoLanding(isFresh, rewindToIndex)
            return
        }
        recordLanding(landed, isFresh, rewindToIndex)
        renderSearchPage(
            topic,
            TopicSearchStatus.Done,
            canPrev = searchCursorIndex > 0,
            // Forward-only HFR never reports a count up front; keep « next » enabled until a step
            // actually reports the end (onStepEnd disables it).
            canNext = true,
            // #894 (cadrage F5) — freeze the criteria + anchor for the steps and the backward
            // replay, which must never read the live editable bar.
            submitted = submitted,
        )
        _effects.send(TopicEffect.ScrollToPost(landed))
    }

    /**
     * Chantier B (#546) — record a usable match in the client cursor history. Fresh seeds it ; a
     * backward replay just repositions the index ; a forward step DROPS any history beyond the current
     * position before appending — a blind append corrupted the history when stepping back then forward
     * (e.g. `[100,200,300]` at index 1 → next would yield `[100,200,300,200]`) (Codex review).
     */
    private fun recordLanding(landed: Int, isFresh: Boolean, rewindToIndex: Int?) {
        when {
            rewindToIndex != null -> searchCursorIndex = rewindToIndex
            isFresh -> {
                searchCursors.clear()
                searchCursors += landed
                searchCursorIndex = 0
            }
            else -> {
                while (searchCursors.lastIndex > searchCursorIndex) {
                    searchCursors.removeAt(searchCursors.lastIndex)
                }
                searchCursors += landed
                searchCursorIndex = searchCursors.lastIndex
            }
        }
    }

    /**
     * Chantier B (#546) — a reply with no usable landing (null/absent cursor, end sentinel, or a
     * NoResults page). Fresh → no results ; a backward replay that failed → non-destructive failure
     * (≠ end) ; a forward step → end of results.
     */
    private suspend fun signalNoLanding(isFresh: Boolean, rewindToIndex: Int?) {
        when {
            isFresh -> onFreshNoResults()
            rewindToIndex != null -> onReplayFailed()
            else -> onStepEnd()
        }
    }

    /**
     * Chantier B (#546) — render the `transsearch` page into [TopicUiState.Mode.Loaded] with [status]
     * and the prev/next affordances, keeping the previously-known [TopicUiState.availablePages] (the
     * transsearch pager is not the canonical topic pager) and never scheduling a prefetch off it.
     */
    @Suppress("LongParameterList") // single render seam of the search state : one param per facet.
    private fun renderSearchPage(
        topic: Topic,
        status: TopicSearchStatus,
        canPrev: Boolean,
        canNext: Boolean,
        // #894 — resume cursor advertised by a FILTERED response (null = complete list).
        filteredResumeCursor: Int? = null,
        // #894 — `true` ONLY for a filtered render (the batch replaces the list on screen).
        showingFiltered: Boolean = false,
        // #879 finding 1 + #894 F5 — the request this render answers : criteria + anchor frozen
        // with the results they produced, for the continuation / steps / backward replay.
        submitted: TopicSearchRequest? = null,
    ) {
        _state.update {
            it.copy(
                // #1437 — the page itself carries its transsearch provenance.
                mode = loadedMode(topic, fromSearch = true),
                search = it.search.copy(
                    status = status,
                    canGoPreviousResult = canPrev,
                    canGoNextResult = canNext,
                    showingFilteredResults = showingFiltered,
                    resumeCursor = filteredResumeCursor,
                    resultWord = submitted?.word ?: "",
                    resultSpseudo = submitted?.spseudo ?: "",
                    // A step/continuation carries no anchor : keep the one frozen by the fresh
                    // submit — the backward replay re-anchors on it.
                    resultAnchor = submitted?.anchor ?: it.search.resultAnchor,
                ),
            )
        }
    }

    /** Chantier B (#546) — a fresh search that matched nothing : NoResults state, no navigation. */
    private fun onFreshNoResults() {
        resetSearchCursors()
        _state.update {
            it.copy(
                search = it.search.copy(
                    status = TopicSearchStatus.NoResults,
                    canGoPreviousResult = false,
                    canGoNextResult = false,
                ),
            )
        }
    }

    /**
     * Chantier B (#546) — a forward step ran past the last match. The current match STAYS on screen (we
     * never rendered the sentinel page), « next » disables, and a sober Toast is surfaced. The cursor
     * history is untouched so « previous » still walks back from the last real match.
     */
    private suspend fun onStepEnd() {
        _state.update {
            it.copy(
                search = it.search.copy(
                    status = TopicSearchStatus.Done,
                    canGoPreviousResult = searchCursorIndex > 0,
                    canGoNextResult = false,
                ),
            )
        }
        _effects.send(TopicEffect.SearchResultsEnd)
    }

    /**
     * Chantier B (#546) — a « previous » replay HFR could not honour (no-result / inconsistency).
     * Distinct from [onStepEnd] (the end of FORWARD results) : the current match stays on screen,
     * « next » is NOT disabled, and a generic search-failure Toast is surfaced (Codex review). The
     * cursor index is unchanged (the rewind never landed), so the affordances reflect the position
     * we are still on.
     */
    private suspend fun onReplayFailed() {
        _state.update {
            it.copy(
                search = it.search.copy(
                    status = TopicSearchStatus.Done,
                    canGoPreviousResult = searchCursorIndex > 0,
                    canGoNextResult = true,
                ),
            )
        }
        _effects.send(TopicEffect.SearchFailed)
    }

    @AssistedFactory
    interface Factory {
        fun create(request: TopicRequest): TopicViewModel
    }

    private fun ReplyFailureReason.toDeleteFailureReason(): DeleteFailureReason = when (this) {
        ReplyFailureReason.LoginRequired -> DeleteFailureReason.LoginRequired
        ReplyFailureReason.TopicLocked -> DeleteFailureReason.TopicLocked
        ReplyFailureReason.EmptyMessage,
        ReplyFailureReason.UnknownRecipient,
        ReplyFailureReason.InvalidHashCheck,
        ReplyFailureReason.AntiFlood,
        ReplyFailureReason.Unknown,
        -> DeleteFailureReason.Generic
    }

    private companion object {
        // Keep the section-name catalogue in lockstep with `docs/guides/profiling.md` so a
        // `TraceSectionMetric("rf2.topic.first_content")` consumer (future macrobenchmark
        // under #117 follow-up) keeps matching after refactors.
        private const val FIRST_CONTENT_SECTION = "rf2.topic.first_content"
        private const val LOG_TAG = "TopicViewModel"

        // #750 — cap on the page-resolution probe, same rationale and value as
        // SearchViewModel.RESOLVE_TIMEOUT_MS (#277): degrade to the untrusted page
        // rather than hold the first load hostage on a degraded network.
        private const val RESOLVE_TIMEOUT_MS: Long = 3_000

        // ─── #895 étape 4 — page engine ──────────────────────────────────────────

        // F2 — LRU bound : « toutes les pages est une fuite lente ; 3 est trop agressif pour les
        // allers-retours et citations » (cadrage Sol). 5 terminal pages ≈ a reading window of
        // two back-and-forths plus a quote jump.
        private const val MAX_PAGE_SNAPSHOTS = 5
        private const val SNAPSHOTS_INITIAL_CAPACITY = 8
        private const val SNAPSHOTS_LOAD_FACTOR = 0.75f

        // #782 — same cap as the historical `:app` TopicJumpStack (TOPIC_JUMP_STACK_MAX).
        private const val JUMP_STACK_MAX = 8

        /**
         * #910 — grace before a cold page switch shows the skeleton : the departed page stays on
         * screen (provisional) and a target arriving within the grace swaps Loaded→Loaded with no
         * flash. ~15 frames at 60 Hz — long enough for a Room hit or a fast network round-trip,
         * short enough that a genuinely slow load still gets its skeleton promptly (cadrage Sol :
         * initial default, to be tuned by feel/telemetry).
         */
        private const val SWITCH_GRACE_MS = 250L
        private const val WARMUP_RETURN_DELAY_MS = 300L

        // SavedStateHandle keys (F1/F3 + Sol points 4-5) — primitives only, never a Kotlin map.
        const val KEY_SUBMIT_CONSUMED_ID = "topic_submit_consumed_id"
        private const val KEY_CURRENT_PAGE = "topic.currentPage"
        private const val KEY_RESOLVED_PAGE = "topic.resolvedPage"
        private const val KEY_ANCHOR_INDEX = "topic.anchorIndex"
        private const val KEY_ANCHOR_OFFSET = "topic.anchorOffset"
        private const val KEY_ANCHOR_POST_ID = "topic.anchorPostId"
        private const val KEY_SCROLL_TO_CONSUMED = "topic.scrollToConsumed"
        private const val KEY_FORCE_REFRESH_DONE = "topic.forceRefreshDone"
    }
}

internal data class TopicExcerptTarget(val post: Post, val page: Int, val wasRevealed: Boolean)

internal data class TopicExcerptRequest(
    val selection: PostExcerptSelection?,
    val fallback: QuoteBody.Excerpt?,
    val isStillVisible: () -> Boolean,
    val onRefused: () -> Unit,
)

private const val POST_EXCERPT_SOURCE_TIMEOUT_MS = 2_000L

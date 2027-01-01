package fr.forumhfr.redface2.feature.forum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.coroutines.awaitDetached
import fr.forumhfr.redface2.core.domain.error.classifyHfrError
import fr.forumhfr.redface2.core.domain.flags.FavoriteMoveConfirmationRequired
import fr.forumhfr.redface2.core.domain.flags.FavoritePositionResolver
import fr.forumhfr.redface2.core.domain.flags.FavoriteUnreadConfirmationRequired
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.forum.FlagFilterBucket
import fr.forumhfr.redface2.core.domain.forum.ForumRepository
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionRecorder
import fr.forumhfr.redface2.core.domain.stats.recordSafely
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Category
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.SubCategory
import fr.forumhfr.redface2.core.model.TopicListPage
import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.ui.ForumRowTextSettings
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CategoryFavoriteDependencies @Inject constructor(
    internal val positions: FavoritePositionResolver,
    internal val flags: FlagRepository,
    @param:ApplicationScope internal val externalScope: CoroutineScope,
)

/**
 * ViewModel for the per-category screen. Uses [CategoryRequest] (assisted-injected by
 * Hilt) to receive the route arguments, mirroring the pattern in
 * [fr.forumhfr.redface2.feature.topic.TopicViewModel] which also takes a route-bound
 * request object.
 *
 * Subscribed to:
 * - the categories list (memory-cached in the repository) — used to derive the
 *   display name for [CategoryRequest.cat] so the screen shows "Technologies Mobiles"
 *   instead of the raw "Catégorie 23",
 * - the subcategories list of `cat` (cached in the repository, rare to change),
 * - the topic list for the current `(cat, subcat, page)` triple.
 *
 * Switching subcategories is a local UI state change — it does not push a new nav entry,
 * so the deep link `(cat, initialSubcat)` survives across switches and the back button
 * still brings the user up to the parent stack.
 *
 * `refresh()` toggles [isRefreshing] for the duration of the network round-trip so a
 * PullToRefresh indicator stays anchored over the existing content. While a refresh is
 * in flight the [TopicsUiState] / [SubcategoriesUiState] sub-states keep showing the
 * previous `Content` (via [keepContentDuringRefresh]) instead of bouncing through
 * `Loading` and wiping the list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = CategoryViewModel.Factory::class)
class CategoryViewModel @AssistedInject constructor(
    @Assisted private val request: CategoryRequest,
    private val forumRepository: ForumRepository,
    authRepository: AuthRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val favorites: CategoryFavoriteDependencies,
    private val networkActions: NetworkActionRecorder = NetworkActionRecorder.None,
) : ViewModel() {

    // #1132 — the REAL auth state, seeded `null` (still unknown) so the persisted-filter seed can
    // wait for the FIRST genuine emission instead of racing a fake `Anonymous`. Both [isAuthenticated]
    // and the hydration in `init` derive from this single shared source.
    private val authState: StateFlow<AuthState?> = authRepository.observeAuthState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialValue = null)

    private val isAuthenticated: StateFlow<Boolean> = authState
        .map { it is AuthState.Authenticated }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialValue = false)

    private val selectedSubcat: MutableStateFlow<Int?> = MutableStateFlow(request.initialSubcat)
    private val page: MutableStateFlow<Int> = MutableStateFlow(request.initialPage.coerceAtLeast(1))
    // #1130 — the query AND its open/closed mode live in ONE flow so closeSearch (empty + close)
    // is a SINGLE emission and thus truly atomic: `combine` offers no multi-flow transaction, so
    // two separate MutableStateFlows could surface an intermediate (query="", active=true) before
    // the final state. Hosted here (not in the Composable) so the open/clear/close logic is
    // unit-testable without a Compose harness. `active` is NOT derived from the query — an open,
    // empty field is a valid state.
    private val search: MutableStateFlow<SearchSlice> = MutableStateFlow(SearchSlice(query = "", active = false))
    private val isRefreshing: MutableStateFlow<Boolean> = MutableStateFlow(false)
    private val listRefreshMutex = Mutex()
    private var lastTabArrival: Long? = null

    private val _favoriteAction = MutableStateFlow<CategoryFavoriteAction>(CategoryFavoriteAction.Idle)
    internal val favoriteAction = _favoriteAction.asStateFlow()
    private val _favoriteFeedback = Channel<CategoryFavoriteFeedback>(Channel.BUFFERED)
    internal val favoriteFeedback = _favoriteFeedback.receiveAsFlow()
    private var favoriteUnreadProtection: FavoriteUnreadProtection? = null

    // Null until each shared repository cache is hydrated; observed for anonymous sessions too.
    private val menusCollapsed = MutableStateFlow<Boolean?>(null)
    private val stickyTopicsCollapsed = MutableStateFlow<Boolean?>(null)
    /**
     * #1877 — stays active, unlike [uiState] which keeps its last value once the tab is left: a style changed
     * in Drapeaux must be there from the first frame back. Both settings are global even with per-tab
     * overrides, so any flag type gives the same pair. Null until the first stored value.
     */
    val rowTextSettings: StateFlow<ForumRowTextSettings?> = userPreferencesRepository
        .observeFlagsViewSettings(FlagType.CYAN)
        .map { ForumRowTextSettings(it.textStyle, it.unreadTitles) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val layoutSearchSlice = combine(
        search, menusCollapsed, stickyTopicsCollapsed, rowTextSettings,
    ) { search, menus, sticky, text ->
        LayoutSearchSlice(search, menus, sticky, text)
    }

    // #455 — « Mes drapeaux » filter. Pushed state (not flatMapLatest) so refresh() can
    // await the bucket fetch and drive [isRefreshing] correctly, and so a refresh keeps the
    // current content instead of flashing Loading. ALL = the normal listing is the source;
    // the bucket fetch only runs for the three flag modes. Seeded ALL then REPLACED by the
    // persisted preference at hydration (#1132) — see [flagFilterHydrated] and the `init` block.
    private val flagFilter: MutableStateFlow<CategoryFlagFilter> = MutableStateFlow(CategoryFlagFilter.ALL)
    private val flagFilterTopics: MutableStateFlow<TopicsUiState> = MutableStateFlow(TopicsUiState.Loading)
    private var flagFilterJob: Job? = null

    // #1132 — `false` until the persisted filter has been resolved against the first real auth state.
    // [filterSlice] stays SILENT while this is false, so `uiState` cannot emit and thus cannot flash a
    // transient ALL selector before the persisted (possibly non-ALL) filter lands.
    private val flagFilterHydrated: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // scan keeps the last non-null name across `Loading` / `Failure` re-emissions so a
    // global refreshCategories() round-trip does not reflash the screen title back to
    // "Catégorie <id>". The seed `null` lets the screen render its fallback before the
    // first successful fetch.
    private val categoryNameState: StateFlow<String?> =
        forumRepository.observeCategories()
            .scan(null as String?) { previous, result ->
                result.toCategoryName(request.cat) ?: previous
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = null,
            )

    private val subcategoriesState: StateFlow<SubcategoriesUiState> =
        forumRepository.observeSubcategories(request.cat)
            .map { it.toSubcategoriesUiState() }
            .keepContentDuringRefresh(
                isLoading = { it is SubcategoriesUiState.Loading },
                isContent = { it is SubcategoriesUiState.Content },
            )
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = SubcategoriesUiState.Loading,
            )

    // Keep the origin of the content through the combine: navigation keys can update
    // before the previous observer's last Content has been replaced.
    private var pendingListKey: ListKey? = null
    private var filterContentKey: ListKey? = null
    private var manualRefreshKey: ListKey? = null
    private var manualRefreshPage: TopicListPage? = null
    private var displayedList: Pair<ListKey, TopicListPage>? = null

    private val topicsState: StateFlow<TopicListing> = combine(
        selectedSubcat,
        page,
    ) { subcat, currentPage -> subcat to currentPage }
        // flatMapLatest gives us a fresh upstream every time (cat, subcat, page) shifts —
        // the new flow restarts at Loading, which is the right semantics: the topics
        // we were showing are for a different (subcat, page) tuple. The refresh-keeps-
        // content trick (keepContentDuringRefresh) is applied *inside* the new upstream
        // so that a refresh of the same key keeps showing the prior topics.
        .flatMapLatest { (subcat, currentPage) ->
            val key = ListKey(subcat, currentPage, CategoryFlagFilter.ALL)
            forumRepository.observeTopicList(cat = request.cat, subcat = subcat, page = currentPage)
                .onEach { result -> acceptRefreshResult(key, result) }
                .map { it.toTopicsUiState() }
                .keepContentDuringRefresh(
                    isLoading = { it is TopicsUiState.Loading },
                    isContent = { it is TopicsUiState.Content },
                )
                .map { TopicListing(key, it) }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = TopicListing(null, TopicsUiState.Loading),
        )

    // 7 source flows total (5 core + searchQuery + isRefreshing). Kotlin's typed
    // `combine` overloads cap at 5, so we layer a second `combine` on top of the core
    // one to fold in the search query and refresh indicator. Keeps the lambda typed
    // and avoids `Array<*>` casts at the use site.
    private val coreState: Flow<CoreCategoryState> = combine(
        selectedSubcat,
        page,
        categoryNameState,
        subcategoriesState,
        topicsState,
    ) { subcat, currentPage, categoryName, subcategories, topics ->
        CoreCategoryState(subcat, currentPage, categoryName, subcategories, topics)
    }

    // Fold the flag filter (#455) into a single slice so the final `combine` stays within
    // the 5-arg typed overload (coreState already aggregates the 5 core sources). #1132 — the slice
    // emits NOTHING until [flagFilterHydrated] flips true (map to `null` + filterNotNull), so the
    // final `uiState` combine holds its initial Loading seed and never surfaces a transient ALL
    // selector before the persisted filter is applied.
    private val filterSlice: Flow<FilterSlice> = combine(
        flagFilter,
        flagFilterTopics,
        flagFilterHydrated,
    ) { filter, topics, hydrated ->
        if (hydrated) FilterSlice(filter, topics) else null
    }.filterNotNull()

    // #1303 — search and layout form one slice, preserving the five-source typed combine.
    val uiState: StateFlow<CategoryUiState> = combine(
        coreState,
        filterSlice,
        layoutSearchSlice,
        isRefreshing,
        isAuthenticated,
    ) { core, filter, layoutSearch, refreshing, authenticated ->
        val searchState = layoutSearch.search
        val filterActive = filter.flagFilter != CategoryFlagFilter.ALL
        val headerReady = layoutSearch.menusCollapsed != null && layoutSearch.stickyTopicsCollapsed != null
        CategoryUiState(
            cat = request.cat,
            categoryName = core.categoryName,
            initialSubcat = request.initialSubcat,
            selectedSubcat = core.subcat,
            page = core.page,
            // No pager in flag-filter mode: the buckets are not paginated server-side.
            pageCount = if (filterActive) 1 else core.listing.topics.pageCount(),
            subcategories = core.subcategories,
            topics = core.listing.topics,
            searchQuery = searchState.query,
            searchActive = searchState.active,
            menusCollapsed = layoutSearch.menusCollapsed ?: false,
            stickyTopicsCollapsed = layoutSearch.stickyTopicsCollapsed ?: false,
            headerPreferencesReady = headerReady,
            layoutPreferencesReady = headerReady && layoutSearch.rowTextSettings != null,
            rowTextSettings = layoutSearch.rowTextSettings ?: ForumRowTextSettings(),
            // The text search applies to whichever listing is active (bucket or normal).
            filteredTopics = if (filterActive) {
                filter.flagFilterTopics.filterTopics(searchState.query)
            } else {
                core.listing.topics.filterTopics(searchState.query)
            },
            isRefreshing = refreshing,
            canCreateTopic = authenticated,
            flagFilter = filter.flagFilter,
            flagFilterTopics = filter.flagFilterTopics,
        ).also { state ->
            favoriteUnreadProtection?.let { protection ->
                protection.observe(state.topics)
                protection.observe(state.flagFilterTopics)
            }
            recordDisplayedList(state, core.listing.key)
        }
    }.onCompletion {
        displayedList = null
        clearManualRefresh()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CategoryUiState(
            cat = request.cat,
            categoryName = null,
            initialSubcat = request.initialSubcat,
            selectedSubcat = request.initialSubcat,
            page = request.initialPage.coerceAtLeast(1),
            pageCount = 1,
            subcategories = SubcategoriesUiState.Loading,
            topics = TopicsUiState.Loading,
            searchQuery = "",
            filteredTopics = emptyList(),
            isRefreshing = false,
        ),
    )

    private var prefetchJob: Job? = null
    private var prefetchActive = false
    private var pendingPrefetch: ContentTrigger? = null

    init {
        userPreferencesRepository.observeForumCategoryMenusCollapsed()
            .onEach { menusCollapsed.value = it }
            .launchIn(viewModelScope)
        userPreferencesRepository.observeForumCategoryStickyTopicsCollapsed()
            .onEach { stickyTopicsCollapsed.value = it }
            .launchIn(viewModelScope)


        // Anonymous prefetch of `page + 1` whenever a Content lands. The trigger is
        // derived **directly from the [TopicListPage] inside `Content`** — not from
        // the separate `selectedSubcat` / `page` `MutableStateFlow`s. The earlier
        // shape `combine(selectedSubcat, page, topicsState)` had a race : when the
        // user switched subcat, the new `(subcat, page)` keys landed before the
        // upstream `flatMapLatest` had time to emit the new `Content`, so the
        // combine produced a trigger with **new keys + old Content payload** and
        // tried to prefetch the wrong (subcat, page+1).
        //
        // Reading from the Content guarantees the trigger fields are coherent. On
        // intermediate states (Loading / Error during a refresh or subcat switch)
        // we cancel any in-flight prefetch so we never warm a page the user has
        // moved past.
        topicsState
            .map { it.topics.toPrefetchTriggerOrNull() }
            .distinctUntilChanged()
            .onEach { trigger ->
                prefetchJob?.cancel()
                prefetchJob = null
                pendingPrefetch = trigger
                if (prefetchActive) startPendingPrefetch()
            }
            .launchIn(viewModelScope)

        // #455 — re-fetch the active flag bucket for the new (sub)category when the user switches
        // subcat. #1132 — `drop(1)` skips the INITIAL emission: a persisted non-ALL seed already
        // launches its own fetch at hydration, so the initial subcat value must NOT fire a second
        // (duplicate) bucket fetch. Only a genuine subcat CHANGE with a filter active refetches.
        selectedSubcat
            .drop(1)
            .onEach {
                if (flagFilter.value != CategoryFlagFilter.ALL) {
                    launchFlagFilterFetch(keepContent = false)
                }
            }
            .launchIn(viewModelScope)

        // #455 — on logout / session expiry the flag selector is hidden (anonymous has no
        // flags); reset to ALL so the screen never stays stuck on a stale filtered list with
        // no visible control to leave it (review Codex #455). The initial emission is `false`
        // while the filter is already ALL, so it is a no-op until a real logout occurs.
        isAuthenticated
            .onEach { authenticated ->
                if (!authenticated && flagFilter.value != CategoryFlagFilter.ALL) {
                    flagFilterJob?.cancel()
                    flagFilter.value = CategoryFlagFilter.ALL
                    flagFilterTopics.value = TopicsUiState.Loading
                    // #1132 — a logout is a UI safety reset, NOT a user choice: never call the setter
                    // here, so the persisted preference survives the logout untouched.
                }
            }
            .launchIn(viewModelScope)

        authState.onEach { auth ->
            val confirmation = _favoriteAction.value as? CategoryFavoriteAction.Confirming
            if (confirmation != null && confirmation.session != auth) cancelFavoriteConfirmation()
        }.launchIn(viewModelScope)

        // #1132 — hydrate the flag filter from the persisted preference, resolved against the FIRST
        // real auth state (not the `null` placeholder). Authenticated → the stored value; anonymous →
        // a LOCAL ALL that never touches DataStore (an anonymous session has no flags and must not
        // clobber the remembered preference). `take(1)` seeds exactly once: a later login on the same
        // screen does NOT restore the preference — the NEXT category does. Marking hydrated lets
        // [uiState] start emitting; a non-ALL seed launches the bucket fetch immediately so the first
        // VISIBLE state already shows the persisted filter's listing (no ALL flash).
        combine(
            userPreferencesRepository.observeForumCategoryFlagFilter(),
            authState.filterNotNull(),
        ) { persisted, auth -> persisted to auth }
            .take(1)
            .onEach { (persisted, auth) ->
                val seed = if (auth is AuthState.Authenticated) persisted else CategoryFlagFilter.ALL
                flagFilter.value = seed
                pendingListKey = listKey()
                flagFilterHydrated.value = true
                if (seed != CategoryFlagFilter.ALL) {
                    launchFlagFilterFetch(keepContent = false)
                }
            }
            .launchIn(viewModelScope)
    }

    internal fun setPrefetchActive(active: Boolean) {
        if (prefetchActive == active) return
        prefetchActive = active
        if (active) startPendingPrefetch() else prefetchJob?.cancel()
    }

    private fun startPendingPrefetch() {
        val trigger = pendingPrefetch ?: return
        val nextPage = trigger.currentPage + 1
        // pageCount unknown is not possible here — the trigger is built from a
        // Content payload that always carries a valid totalTopics / resultsPerPage.
        // We still skip when the user is on the last page (or beyond, defensive).
        if (nextPage > trigger.pageCount) return
        val retry = prefetchJob?.isCancelled == true
        prefetchJob = viewModelScope.launch {
            if (retry) delay(TAB_RETURN_DELAY_MS)
            forumRepository.prefetchTopicList(
                cat = request.cat,
                subcat = trigger.subcat,
                page = nextPage,
            )
            ensureActive()
            pendingPrefetch = null
        }
    }

    private fun TopicsUiState.toPrefetchTriggerOrNull(): ContentTrigger? = when (this) {
        is TopicsUiState.Content -> ContentTrigger(
            subcat = page.subcat,
            currentPage = page.page,
            pageCount = listingPageCount(
                totalTopics = page.totalTopics,
                resultsPerPage = page.resultsPerPage,
            ),
        )
        else -> null
    }

    private fun listKey(
        subcat: Int? = selectedSubcat.value,
        page: Int = this.page.value,
        filter: CategoryFlagFilter = flagFilter.value,
    ) = ListKey(subcat, if (filter == CategoryFlagFilter.ALL) page else 1, filter)

    private fun expectListContent(key: ListKey) {
        pendingListKey = key
        clearManualRefresh()
    }

    private fun clearManualRefresh() {
        manualRefreshKey = null
        manualRefreshPage = null
    }

    private fun acceptRefreshResult(key: ListKey, result: ForumResult<TopicListPage>) {
        if (manualRefreshKey != key || listKey() != key) return
        when (result) {
            is ForumResult.Success -> {
                manualRefreshPage = result.value
                // StateFlow can suppress a refresh whose content is identical to the visible list.
                // A different result is counted when the combined UI state publishes it.
                if (displayedList == (key to result.value)) countDisplayedList(key, result.value)
            }
            is ForumResult.Failure -> clearManualRefresh()
            ForumResult.Loading -> Unit
        }
    }

    private fun recordDisplayedList(state: CategoryUiState, unfilteredKey: ListKey?) {
        val key = listKey(state.selectedSubcat, state.page, state.flagFilter)
        val topics = if (key.filter == CategoryFlagFilter.ALL) state.topics else state.flagFilterTopics
        val contentKey = if (key.filter == CategoryFlagFilter.ALL) unfilteredKey else filterContentKey
        val content = (topics as? TopicsUiState.Content)?.page
        val currentListing = key == contentKey && key == listKey()
        if (state.layoutPreferencesReady && content != null && currentListing) {
            displayedList = key to content
            countDisplayedList(key, content)
        } else {
            displayedList = null
        }
    }

    private fun countDisplayedList(key: ListKey, content: TopicListPage) {
        val refreshed = manualRefreshKey == key && manualRefreshPage == content
        if (pendingListKey == key || refreshed) {
            pendingListKey = null
            if (refreshed) clearManualRefresh()
            networkActions.recordSafely(NetworkAction.LIST)
        }
    }

    fun selectSubcategory(subcat: Int?) {
        if (selectedSubcat.value == subcat) return
        expectListContent(listKey(subcat = subcat, page = 1))
        selectedSubcat.value = subcat
        page.value = 1
        // searchQuery preserved deliberately — see CategoryUiState.searchQuery KDoc.
    }

    fun selectPage(newPage: Int) {
        if (newPage < 1 || newPage == page.value) return
        if (flagFilter.value == CategoryFlagFilter.ALL) expectListContent(listKey(page = newPage))
        page.value = newPage
    }

    /** #1303 — a layout choice never refetches or changes the page, subcategory or search. */
    fun setMenusCollapsed(collapsed: Boolean) {
        if (menusCollapsed.value == null || menusCollapsed.value == collapsed) return
        menusCollapsed.value = collapsed
        // Enter the cache-first setter before returning, even if the route is immediately popped.
        persistLayoutPreference { userPreferencesRepository.setForumCategoryMenusCollapsed(collapsed) }
    }

    /** Independent of search: closing search reapplies this preference without writing it. */
    fun setStickyTopicsCollapsed(collapsed: Boolean) {
        if (stickyTopicsCollapsed.value == null || stickyTopicsCollapsed.value == collapsed) return
        stickyTopicsCollapsed.value = collapsed
        persistLayoutPreference { userPreferencesRepository.setForumCategoryStickyTopicsCollapsed(collapsed) }
    }

    private fun persistLayoutPreference(write: suspend () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                write()
            } catch (failure: IOException) {
                // The shared cache remains authoritative for this session if the disk is unavailable.
                // Cancellation is not an IO error: it still propagates, leaving the app-owned commit alive.
                Logger.getLogger("CategoryViewModel").log(Level.WARNING, "Could not persist category layout", failure)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        search.update { it.copy(query = query) }
    }

    /** #1130 — opens the in-page search (autofocus is driven by the field entering composition). */
    fun openSearch() {
        search.update { it.copy(active = true) }
    }

    /**
     * #1130 — leaves the search mode atomically: empties the query AND closes the field in a SINGLE
     * write to the combined [search] flow, so no intermediate (empty, still-open) state can surface.
     * Target of both the leading back arrow and the system/gesture back. Distinct from the clear
     * cross, which only empties the query via [updateSearchQuery] and keeps the mode open.
     */
    fun closeSearch() {
        search.value = SearchSlice(query = "", active = false)
    }

    /**
     * #455 — selects the « Mes drapeaux » filter. [CategoryFlagFilter.ALL] restores the
     * normal listing; any other value fetches the matching bucket for the current
     * (sub)category. No-op when the value is unchanged.
     */
    fun selectFlagFilter(filter: CategoryFlagFilter) {
        if (flagFilter.value == filter) return
        expectListContent(listKey(filter = filter))
        flagFilter.value = filter
        launchFlagFilterFetch(keepContent = false)
        // #1132 — persist the user's explicit choice AFTER the optimistic local update + fetch, so the
        // UI reacts instantly and the write happens off the critical path. The early-return above makes
        // a re-selection of the same value a no-op (neither refetch nor rewrite).
        viewModelScope.launch { userPreferencesRepository.setForumCategoryFlagFilter(filter) }
    }

    private fun launchFlagFilterFetch(keepContent: Boolean) {
        flagFilterJob?.cancel()
        flagFilterJob = viewModelScope.launch { fetchFlagFilter(keepContent) }
    }

    /**
     * Fetches the active flag bucket for the current (sub)category and pushes it into
     * [flagFilterTopics]. ALL resets the slot to `Loading` (not consumed in that case).
     * [keepContent] `true` (pull-to-refresh of the same bucket) skips the intermediate
     * `Loading` so the list does not blank; `false` (filter change / subcat switch) shows it.
     */
    private suspend fun fetchFlagFilter(keepContent: Boolean, silent: Boolean = false) {
        // Snapshot the (filter, subcat) this fetch is for so the tuple stays atomic across the
        // suspension and a concurrent change can be detected before publishing (review #455).
        val filter = flagFilter.value
        val subcat = selectedSubcat.value
        val bucket = filter.toDomainBucket()
        if (bucket == null) {
            flagFilterTopics.value = TopicsUiState.Loading
            return
        }
        if (!keepContent || flagFilterTopics.value !is TopicsUiState.Content) {
            flagFilterTopics.value = TopicsUiState.Loading
        }
        val key = listKey()
        val result = forumRepository.getFlagFilteredTopics(cat = request.cat, subcat = subcat, bucket = bucket)
        currentCoroutineContext().ensureActive()
        // Stale-guard: only publish if the active (filter, subcat) is still the one we fetched.
        if (flagFilter.value == filter && selectedSubcat.value == subcat) {
            if (silent && result is ForumResult.Failure) return
            filterContentKey = key
            flagFilterTopics.value = result.toTopicsUiState()
            if (keepContent) acceptRefreshResult(key, result)
        }
    }

    private fun CategoryFlagFilter.toDomainBucket(): FlagFilterBucket? = when (this) {
        CategoryFlagFilter.ALL -> null
        CategoryFlagFilter.PARTICIPATED -> FlagFilterBucket.PARTICIPATED
        CategoryFlagFilter.READ -> FlagFilterBucket.READ
        CategoryFlagFilter.FAVORITES -> FlagFilterBucket.FAVORITES
    }

    fun requestFavoriteOnLastPost(topic: TopicSummary) {
        val session = authState.value as? AuthState.Authenticated
        if (session == null || _favoriteAction.value != CategoryFavoriteAction.Idle) return
        val displayed = activeTopic(topic) ?: return
        val origin = listKey()
            .takeIf { it.filter == CategoryFlagFilter.ALL && (it.subcat != null || it.page != 1) }
            ?.let { FlagAddContext.ListingOrigin(subcat = it.subcat, page = it.page) }
        favoriteUnreadProtection = FavoriteUnreadProtection(displayed, origin)
        runFavoriteAction {
            // #986 — the row may predate a favourite placed from another filter or the reader.
            val existing = runCatching { favorites.flags.resolveFavorite(topic.cat, topic.topicId).getOrThrow() }
            (existing.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (authState.value != session) return@runFavoriteAction
            val current = activeTopic(topic)
            if (current == null) {
                _favoriteFeedback.send(CategoryFavoriteFeedback.AddFailed)
                return@runFavoriteAction
            }
            val move = existing.getOrNull() == true || current.flagType == FlagType.FAVORITE
            when {
                existing.isFailure -> _favoriteFeedback.send(CategoryFavoriteFeedback.FavoriteStateUnavailable)
                move -> _favoriteAction.value =
                    CategoryFavoriteAction.Confirming(current, session, move = true, marksUnreadRead = false)
                else -> addFavoriteOnLastPost(current, session, allowMove = false, unreadConfirmed = false)
            }
        }
    }

    fun cancelFavoriteConfirmation() {
        if (_favoriteAction.value is CategoryFavoriteAction.Confirming) {
            finishFavoriteAction()
        }
    }

    internal fun confirmFavorite(confirmation: CategoryFavoriteAction.Confirming) {
        if (_favoriteAction.value != confirmation) return
        val topic = activeTopic(confirmation.topic)
        when {
            authState.value != confirmation.session -> cancelFavoriteConfirmation()
            topic == null -> runFavoriteAction { _favoriteFeedback.send(CategoryFavoriteFeedback.AddFailed) }
            else -> runFavoriteAction {
                addFavoriteOnLastPost(
                    topic,
                    confirmation.session,
                    allowMove = confirmation.move,
                    unreadConfirmed = confirmation.marksUnreadRead,
                )
            }
        }
    }

    private fun activeTopic(topic: TopicSummary): TopicSummary? {
        val (_, content) = displayedList?.takeIf { it.first == listKey() } ?: return null
        return content.topics.findTopic(topic)
    }

    private fun FlagAddContext.isBeyondListing(topic: TopicSummary): Boolean {
        val targetIndex = postIndex
        return targetIndex == null || targetIndex > topic.replyCount + 1L
    }

    private fun finishFavoriteAction() {
        favoriteUnreadProtection = null
        _favoriteAction.value = CategoryFavoriteAction.Idle
    }

    private fun runFavoriteAction(action: suspend () -> Unit) {
        // Claim the action before launching, including while checking the existing favourite.
        _favoriteAction.value = CategoryFavoriteAction.Adding
        viewModelScope.launch {
            try {
                action()
            } finally {
                if (_favoriteAction.value == CategoryFavoriteAction.Adding) {
                    finishFavoriteAction()
                }
            }
        }
    }

    private suspend fun addFavoriteOnLastPost(
        topic: TopicSummary,
        session: AuthState.Authenticated,
        allowMove: Boolean,
        unreadConfirmed: Boolean,
    ) {
        val position = runCatching { favorites.positions.resolveLastPost(topic).getOrThrow() }
        (position.exceptionOrNull() as? CancellationException)?.let { throw it }
        if (authState.value != session) return
        val context = position.getOrNull()
        if (context == null) {
            _favoriteFeedback.send(CategoryFavoriteFeedback.LastPostUnavailable)
            return
        }

        currentCoroutineContext().ensureActive()
        addFavoriteAtResolvedPosition(topic, session, context, allowMove, unreadConfirmed)
    }

    private suspend fun addFavoriteAtResolvedPosition(
        topic: TopicSummary,
        session: AuthState.Authenticated,
        context: FlagAddContext,
        allowMove: Boolean,
        unreadConfirmed: Boolean,
    ) {
        val protection = favoriteUnreadProtection
        // While the row is visible, the write-time check can resolve stale unread evidence.
        // If it disappeared, keep the existing guard because there is nowhere to ask for consent.
        val hidden = activeTopic(topic) == null
        val needsConsent = protection?.needsConsentForHiddenRow(context.isBeyondListing(topic)) == true
        if (!unreadConfirmed && hidden && needsConsent) {
            _favoriteFeedback.send(CategoryFavoriteFeedback.AddFailed)
            return
        }
        writeFavorite(
            topic, session, context.copy(listingOrigin = protection?.listingOrigin), allowMove, unreadConfirmed,
        )
    }

    private suspend fun confirmFavoriteOrFail(
        topic: TopicSummary?,
        session: AuthState.Authenticated,
        move: Boolean,
        marksUnreadRead: Boolean,
    ) {
        if (topic == null) {
            _favoriteFeedback.send(CategoryFavoriteFeedback.AddFailed)
        } else {
            _favoriteAction.value = CategoryFavoriteAction.Confirming(topic, session, move, marksUnreadRead)
        }
    }

    private suspend fun writeFavorite(
        topic: TopicSummary,
        session: AuthState.Authenticated,
        context: FlagAddContext,
        allowMove: Boolean,
        unreadConfirmed: Boolean,
    ) {
        val flags = favorites.flags
        val expectedAccount = session.pseudo.lowercase()
        val result = runCatching {
            // #1144 — keep the mutation and its cache reconciliation alive after navigation.
            favorites.externalScope.awaitDetached {
                flags.addFlag(context, expectedAccount, allowMove, allowMarkUnread = unreadConfirmed)
            }.getOrThrow()
        }
        (result.exceptionOrNull() as? CancellationException)?.let { throw it }
        if (authState.value == session) {
            when (val failure = result.exceptionOrNull()) {
                is FavoriteUnreadConfirmationRequired -> confirmFavoriteOrFail(
                    activeTopic(topic),
                    session,
                    move = failure.move,
                    marksUnreadRead = true,
                )
                is FavoriteMoveConfirmationRequired -> confirmFavoriteOrFail(
                    activeTopic(topic),
                    session,
                    move = true,
                    marksUnreadRead = unreadConfirmed,
                )
                null -> {
                    _favoriteFeedback.send(CategoryFavoriteFeedback.Added)
                    refreshActiveTopicList()
                }
                else -> _favoriteFeedback.send(CategoryFavoriteFeedback.AddFailed)
            }
        }
    }

    /** Known from the first composition: the user can leave before the first resume. */
    internal fun recordFirstArrival(tabArrival: Long) {
        if (lastTabArrival == null) lastTabArrival = tabArrival
    }

    /** The screen cancels the delay if the user is just passing through this tab. */
    internal suspend fun onCategoryOpened(tabArrival: Long) {
        val previous = lastTabArrival
        if (previous == null || previous == tabArrival || listRefreshInProgress()) {
            lastTabArrival = tabArrival
            return
        }
        val key = listKey()
        val ready = if (key.filter == CategoryFlagFilter.ALL) {
            topicsState.value.key == key && topicsState.value.topics is TopicsUiState.Content
        } else {
            filterContentKey == key && flagFilterTopics.value is TopicsUiState.Content
        }
        if (ready) delay(TAB_RETURN_DELAY_MS)
        // A quick push and pop resumes this same arrival.
        lastTabArrival = tabArrival
        if (ready && key == listKey() && !listRefreshInProgress()) {
            viewModelScope.launch { refreshActiveTopicList(onTabReturn = true) }
        }
    }

    private fun listRefreshInProgress() =
        isRefreshing.value || listRefreshMutex.isLocked || flagFilterJob?.isActive == true

    /**
     * Triggers a network refresh of the subcategories AND the current topic list.
     * Toggles [isRefreshing] for the duration so the PullToRefresh indicator stays
     * anchored. The repository's refresh* methods broadcast `Loading` then the
     * fresh result through their respective shared flows; [keepContentDuringRefresh]
     * collapses the transient `Loading` so the list does not blank.
     */
    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                forumRepository.refreshSubcategories(request.cat)
                refreshActiveTopicList()
            } finally {
                isRefreshing.value = false
            }
        }
    }

    private suspend fun refreshActiveTopicList(onTabReturn: Boolean = false) = listRefreshMutex.withLock {
        val key = listKey()
        manualRefreshKey = key.takeUnless { onTabReturn }
        manualRefreshPage = null
        if (key.filter == CategoryFlagFilter.ALL) {
            forumRepository.refreshTopicList(request.cat, key.subcat, key.page, silent = onTabReturn)
        } else {
            // #455 — retain the job handle so selection changes can cancel a stale bucket fetch.
            flagFilterJob?.cancel()
            val job = viewModelScope.launch { fetchFlagFilter(keepContent = true, silent = onTabReturn) }
            flagFilterJob = job
            job.join()
        }
    }

    private fun ForumResult<List<Category>>.toCategoryName(cat: Int): String? = when (this) {
        is ForumResult.Success -> value.firstOrNull { it.id == cat }?.name
        // Loading / Failure → keep the previous name (null on first emission). The
        // screen renders "Catégorie <id>" while we wait, instead of flashing an error.
        else -> null
    }

    private fun TopicsUiState.pageCount(): Int = when (this) {
        is TopicsUiState.Content -> listingPageCount(
            totalTopics = page.totalTopics,
            resultsPerPage = page.resultsPerPage,
        )
        else -> 1
    }

    private fun TopicsUiState.filterTopics(query: String): List<TopicSummary> = when (this) {
        is TopicsUiState.Content -> page.topics.filter { matchesTopicQuery(it, query) }
        else -> emptyList()
    }

    @AssistedFactory
    interface Factory {
        fun create(request: CategoryRequest): CategoryViewModel
    }

    private data class ListKey(val subcat: Int?, val page: Int, val filter: CategoryFlagFilter)

    private class FavoriteUnreadProtection(
        private val topic: TopicSummary,
        val listingOrigin: FlagAddContext.ListingOrigin?,
    ) {
        private var wasFollowed = topic.isFollowed()
        private var sawUnread = topic.isFollowedAndUnread()

        fun needsConsentForHiddenRow(targetBeyondListing: Boolean): Boolean =
            sawUnread || (wasFollowed && targetBeyondListing)

        fun observe(topics: TopicsUiState) {
            val current = (topics as? TopicsUiState.Content)?.page?.topics?.findTopic(topic) ?: return
            wasFollowed = wasFollowed || current.isFollowed()
            sawUnread = sawUnread || current.isFollowedAndUnread()
        }
    }

    private data class TopicListing(val key: ListKey?, val topics: TopicsUiState)

    private data class CoreCategoryState(
        val subcat: Int?,
        val page: Int,
        val categoryName: String?,
        val subcategories: SubcategoriesUiState,
        val listing: TopicListing,
    )

    private data class ContentTrigger(
        val subcat: Int?,
        val currentPage: Int,
        val pageCount: Int,
    )

    private companion object {
        const val TAB_RETURN_DELAY_MS = 300L
        const val STOP_TIMEOUT_MS: Long = 5_000L
    }
}

private data class FilterSlice(
    val flagFilter: CategoryFlagFilter,
    val flagFilterTopics: TopicsUiState,
)

private data class LayoutSearchSlice(
    val search: SearchSlice,
    val menusCollapsed: Boolean?,
    val stickyTopicsCollapsed: Boolean?,
    val rowTextSettings: ForumRowTextSettings?,
)

private data class SearchSlice(
    val query: String,
    val active: Boolean,
)

private fun ForumResult<List<SubCategory>>.toSubcategoriesUiState(): SubcategoriesUiState = when (this) {
    ForumResult.Loading -> SubcategoriesUiState.Loading
    is ForumResult.Success -> SubcategoriesUiState.Content(value)
    // #324 — kind derives from the exception TYPE (5xx outage vs network cut vs other).
    is ForumResult.Failure -> SubcategoriesUiState.Error(cause.message, classifyHfrError(cause))
}

private fun ForumResult<TopicListPage>.toTopicsUiState(): TopicsUiState = when (this) {
    ForumResult.Loading -> TopicsUiState.Loading
    is ForumResult.Success -> TopicsUiState.Content(value)
    // #324 — kind derives from the exception TYPE (5xx outage vs network cut vs other).
    is ForumResult.Failure -> TopicsUiState.Error(cause.message, classifyHfrError(cause))
}

private fun List<TopicSummary>.findTopic(topic: TopicSummary): TopicSummary? =
    firstOrNull { it.cat == topic.cat && it.topicId == topic.topicId }

private fun TopicSummary.isFollowed(): Boolean = flagType != null || (lastPostReadId ?: 0L) > 0L

private fun TopicSummary.isFollowedAndUnread(): Boolean = isFollowed() && hasUnread == true

/**
 * Route arguments for [CategoryViewModel]. Plain data class so route values pass through
 * Hilt assisted injection without going through [androidx.lifecycle.SavedStateHandle].
 *
 * `initialPage` lets a deep link such as `forum1.php?cat=23&subcat=550&page=2` land on
 * page 2 instead of silently resetting to 1. The user-driven [CategoryViewModel.selectPage]
 * still mutates the page from there; switching subcategories resets to 1 by design.
 */
data class CategoryRequest(
    val cat: Int,
    val initialSubcat: Int?,
    val initialPage: Int = 1,
    /**
     * #206 workaround (« Exact post-création »). Non-null only when this listing is reached
     * right after a successful create-topic POST : carries the exact posted title so the
     * screen highlights the matching row (HFR never returns the created topic id — #214 — so
     * direct navigation is impossible). `null` on every normal nav path → no highlight.
     */
    val highlightTitle: String? = null,
)

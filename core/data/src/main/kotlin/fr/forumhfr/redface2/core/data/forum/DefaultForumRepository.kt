package fr.forumhfr.redface2.core.data.forum

import android.util.Log
import fr.forumhfr.redface2.core.data.cache.CachePolicy
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.diagnostics.FlagFetchTrace
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshGap
import fr.forumhfr.redface2.core.domain.diagnostics.FlagRefreshPhase
import fr.forumhfr.redface2.core.domain.diagnostics.HfrCatalogueTrace
import fr.forumhfr.redface2.core.domain.error.HfrRestBlockedException
import fr.forumhfr.redface2.core.domain.forum.FlagFilterBucket
import fr.forumhfr.redface2.core.domain.forum.ForumCategoriesUpdate
import fr.forumhfr.redface2.core.domain.forum.ForumRepository
import fr.forumhfr.redface2.core.domain.forum.ForumResult
import fr.forumhfr.redface2.core.model.Category
import fr.forumhfr.redface2.core.model.SubCategory
import fr.forumhfr.redface2.core.model.TopicListPage
import fr.forumhfr.redface2.core.network.HfrApiClient
import fr.forumhfr.redface2.core.network.HfrRestFlagBucket
import java.time.Clock
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Phase 1C-A REST-first implementation of [ForumRepository] (cf. ADR-003).
 *
 * Caching policy:
 * - Categories list is cached in memory after the first successful fetch — the public
 *   list is small (19 entries) and very rarely changes. [refreshCategories] re-emits
 *   `Loading` then a fresh result through the broadcast flow, and replaces the cache
 *   on success; on failure the previous cached value stays in place so the next
 *   observer can still render last-known-good data without bouncing through an Error
 *   state.
 * - Subcategory lists are cached per parent category id, same semantics:
 *   [refreshSubcategories] replaces the cache on success, keeps it on failure.
 * - Topic lists are **not** cached: pagination + freshness expectations make a memory
 *   cache more confusing than helpful in 1C-A. Re-opening a category screen refetches.
 *
 * No Room persistence in 1C-A — disk persistence for browsing is out of scope per the
 * ADR's "no fallback runtime global" + the smallness of the payloads at stake.
 */
@Singleton
class DefaultForumRepository @Inject constructor(
    private val apiClient: HfrApiClient,
    @param:ForumJson private val json: Json,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val clock: Clock,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ForumRepository {

    private val cachedCategories = MutableStateFlow<CachedEntry<List<Category>>?>(null)
    private val cachedSubcategories: MutableMap<Int, CachedEntry<List<SubCategory>>> = HashMap()
    private val subcategoriesLock = Any()
    private val subcategoryReads = mutableMapOf<Int, SubcategoryRead>()
    private val subcategoriesPermits = Semaphore(SUBCATEGORY_CONCURRENCY)
    private val subcategoryRefusals = AtomicLong()

    // Single-flight guard for the cold categories fetch. `observeCategories()` is a cold
    // `flow {}` builder with no in-flight coalescing, so two concurrent first-collectors
    // (e.g. `FlagsViewModel` grouping #179 + `DefaultFlagRepository.loadCategories()`, both
    // observing on an authenticated cold start before the Forum tab has populated the cache)
    // would each see `cachedCategories == null` and each fire `getCategories()` — two
    // redundant public REST calls. The mutex serialises the fetch path and the second
    // collector double-checks the now-warm cache instead of re-fetching.
    private val categoriesFetchMutex = Mutex()
    @Volatile private var activeCategoriesTrace: HfrCatalogueTrace? = null

    private val categoriesRefresh: MutableSharedFlow<ForumCategoriesUpdate> =
        MutableSharedFlow(replay = 0, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val subcategoriesRefresh: MutableMap<Int, MutableSharedFlow<ForumResult<List<SubCategory>>>> = HashMap()
    private val topicListRefresh: MutableMap<TopicListKey, MutableSharedFlow<ForumResult<TopicListPage>>> = HashMap()
    private val refreshFlowsLock = Any()

    override fun observeCategories(): Flow<ForumResult<List<Category>>> =
        observeCategoryUpdates().map { it.result }

    override fun observeCategoryUpdates(): Flow<ForumCategoriesUpdate> = flow {
        val cached = cachedCategories.value
        val now = clock.instant()
        if (cached != null && CachePolicy.isFresh(cached.fetchedAt, CachePolicy.categories, now)) {
            emit(ForumCategoriesUpdate(ForumResult.Success(cached.value)))
        } else {
            if (cached != null) emit(ForumCategoriesUpdate(ForumResult.Success(cached.value)))
            emit(ForumCategoriesUpdate(ForumResult.Loading))
            emit(ForumCategoriesUpdate(fetchCategoriesSingleFlight(now)))
        }
        emitAll(categoriesRefresh.asSharedFlow())
    }

    override fun observeCachedCategories(): Flow<ForumResult<List<Category>>?> =
        cachedCategories.map { cached -> cached?.let { ForumResult.Success(it.value) } }.distinctUntilChanged()

    override suspend fun getCategories(forceRefreshIfStale: Boolean): ForumResult<List<Category>> {
        val now = clock.instant()
        val cached = cachedCategories.value
        return when {
            // Fresh cache → return it, no network (same as observeCategories' fresh path).
            cached != null && CachePolicy.isFresh(cached.fetchedAt, CachePolicy.categories, now) ->
                ForumResult.Success(cached.value)
            // Stale cache but the caller tolerates staleness → hand back last-known-good cheaply.
            cached != null && !forceRefreshIfStale -> ForumResult.Success(cached.value)
            // Stale-and-force, or cold cache → fetch fresh. Reuses the single-flight guard so a
            // concurrent observeCategories() cold fetch is not duplicated. This is the #251 fix:
            // the flags fan-out asks with forceRefreshIfStale = true so a category added after the
            // 24h cache was warmed is enumerated and its drapeaux fetched.
            else -> fetchCategoriesWithFallback(now, cached)
        }
    }

    override suspend fun refreshCategories() {
        categoriesRefresh.emit(ForumCategoriesUpdate(ForumResult.Loading, isRefresh = true))
        categoriesRefresh.emit(ForumCategoriesUpdate(fetchCategories(), isRefresh = true))
    }

    override fun observeSubcategories(cat: Int): Flow<ForumResult<List<SubCategory>>> = flow {
        val cached = synchronized(subcategoriesLock) { cachedSubcategories[cat] }
        val now = clock.instant()
        if (cached != null && CachePolicy.isFresh(cached.fetchedAt, CachePolicy.subcategories, now)) {
            emit(ForumResult.Success(cached.value))
        } else {
            if (cached != null) emit(ForumResult.Success(cached.value))
            emit(ForumResult.Loading)
            emit(fetchSubcategoriesForForum(cat))
        }
        emitAll(subcategoriesFlow(cat).asSharedFlow())
    }

    override fun observeCachedSubcategories(cat: Int): Flow<ForumResult<List<SubCategory>>?> = flow {
        emit(synchronized(subcategoriesLock) { cachedSubcategories[cat] }?.let { ForumResult.Success(it.value) })
        emitAll(subcategoriesFlow(cat).asSharedFlow())
    }

    override suspend fun refreshSubcategories(cat: Int) {
        val flow = subcategoriesFlow(cat)
        flow.emit(ForumResult.Loading)
        flow.emit(fetchSubcategoriesForForum(cat))
    }

    override suspend fun refreshMissingSubcategories(cats: List<Int>) = coroutineScope {
        val wave = subcategoryRefusals.get()
        val pending = cats.distinct().filterNot(::hasCachedSubcategories)
        val next = AtomicInteger()
        repeat(minOf(pending.size, SUBCATEGORY_CONCURRENCY)) {
            launch {
                while (subcategoryRefusals.get() == wave) {
                    val cat = pending.getOrNull(next.getAndIncrement()) ?: break
                    val result = fetchSubcategories(cat, wave)
                    if (result is ForumResult.Success) subcategoriesFlow(cat).emit(result)
                }
            }
        }
    }

    private fun hasCachedSubcategories(cat: Int): Boolean =
        synchronized(subcategoriesLock) { cat in cachedSubcategories }

    override fun observeTopicList(
        cat: Int,
        subcat: Int?,
        page: Int,
    ): Flow<ForumResult<TopicListPage>> = flow {
        emit(ForumResult.Loading)
        emit(fetchTopicList(cat, subcat, page))
        emitAll(topicListFlow(cat, subcat, page).asSharedFlow())
    }

    override suspend fun refreshTopicList(cat: Int, subcat: Int?, page: Int, silent: Boolean) {
        val flow = topicListFlow(cat, subcat, page)
        if (!silent) flow.emit(ForumResult.Loading)
        val result = fetchTopicList(cat, subcat, page)
        if (!silent || result is ForumResult.Success) flow.emit(result)
    }

    /**
     * #455 — one-shot fetch of the flagged topics of a (sub)category for [bucket]. Not
     * cached (same stance as topic lists) and not paginated server-side: we request the
     * max page size so a busy category's whole bucket comes back in one call (the flag
     * buckets ignore real pagination — see [HfrApiClient.getCategoryFlagTopics]). Reuses
     * the forum mapper [RestForumMappers.toTopicListPage] so the rows are [TopicSummary],
     * NOT [fr.forumhfr.redface2.core.model.Flag] — the category screen needs the listing
     * row model (author / sticky / locked) and the same "resume at last read page" path.
     */
    override suspend fun getFlagFilteredTopics(
        cat: Int,
        subcat: Int?,
        bucket: FlagFilterBucket,
    ): ForumResult<TopicListPage> = withContext(ioDispatcher) {
        try {
            val body = apiClient.getCategoryFlagTopics(
                cat = cat,
                bucket = bucket.toRestBucket(),
                subcat = subcat,
                resultsPerPage = FLAG_FILTER_RESULTS_PER_PAGE,
                useAuth = true,
            )
            val envelope = json.decodeFromString<RestListEnvelope<RestTopic>>(body)
            ForumResult.Success(RestForumMappers.toTopicListPage(envelope, cat = cat, subcat = subcat))
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            // The flag-filter fetch runs inside a ViewModel job cancelled on filter / subcat
            // change; let cancellation propagate rather than mapping it to a Failure that would
            // clobber flagFilterTopics with an Error (review #455). Same stance as prefetchTopicList.
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            Log.w(LOG_TAG, "Flag-filter fetch failed for cat=$cat subcat=$subcat bucket=$bucket", error)
            ForumResult.Failure(error)
        }
    }

    private fun FlagFilterBucket.toRestBucket(): HfrRestFlagBucket = when (this) {
        FlagFilterBucket.PARTICIPATED -> HfrRestFlagBucket.PARTICIPATED
        FlagFilterBucket.READ -> HfrRestFlagBucket.READ
        FlagFilterBucket.FAVORITES -> HfrRestFlagBucket.FAVORITES
    }

    /**
     * Fires an unauthenticated `getTopicList` request — no cookie sent — to
     * warm HFR's edge cache for the next page the user is likely to visit.
     * The response is intentionally **discarded**: writing it into the
     * authenticated [topicListRefresh] flow would silently strip per-user
     * fields like `is_read` and `last_post_read_id` that the screen relies on,
     * which is exactly the failure mode ADR-003 § Prefetch warns against.
     *
     * Failures are swallowed (best-effort prefetch). [CancellationException]
     * is rethrown so the caller's coroutine cancellation propagates.
     */
    override suspend fun prefetchTopicList(cat: Int, subcat: Int?, page: Int) {
        withContext(ioDispatcher) {
            try {
                apiClient.getTopicList(
                    cat = cat,
                    subcat = subcat,
                    page = page,
                    resultsPerPage = DEFAULT_RESULTS_PER_PAGE,
                    useAuth = false,
                )
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                Log.w(LOG_TAG, "Prefetch failed for cat=$cat subcat=$subcat page=$page", error)
            }
        }
    }

    /**
     * Coalesces concurrent cold category fetches behind [categoriesFetchMutex]. Whoever wins
     * the lock first performs the single [fetchCategories] round-trip and warms
     * [cachedCategories]; any collector that was waiting on the lock then double-checks the
     * (now fresh) cache and returns it without a second network call. A still-cold cache after
     * the lock (the previous fetch failed and left no entry) falls through to its own fetch.
     *
     * Reached by the cold/stale path of both [observeCategories] and [getCategories] (the latter
     * with `forceRefreshIfStale = true` on a stale cache, #251). The in-lock re-check is
     * **freshness-based**, so a `forceRefreshIfStale = true` caller that loses the lock to another
     * fetcher is served that fetcher's fresh result rather than issuing a second round-trip — the
     * result is still current (the win is no duplicate network call), but this method is NOT a
     * "always hit HFR" primitive. [refreshCategories] deliberately bypasses this guard — it is an
     * explicit user refresh and must always re-hit HFR regardless of freshness.
     */
    private suspend fun fetchCategoriesSingleFlight(now: Instant): ForumResult<List<Category>> {
        val caller = currentCoroutineContext()[FlagFetchTrace]
        activeCategoriesTrace?.let { caller?.catalogue(it, wasJoined = true) }
        return categoriesFetchMutex.withLock {
            val cached = cachedCategories.value
            if (cached != null && CachePolicy.isFresh(cached.fetchedAt, CachePolicy.categories, now)) {
                cached.catalogueTrace?.let { caller?.catalogue(it, wasJoined = true) }
                ForumResult.Success(cached.value)
            } else {
                val trace = HfrCatalogueTrace()
                activeCategoriesTrace = trace
                try {
                    fetchCategories(trace)
                } finally {
                    activeCategoriesTrace = null
                }
            }
        }
    }

    private suspend fun fetchCategoriesWithFallback(
        now: Instant,
        cached: CachedEntry<List<Category>>?,
    ): ForumResult<List<Category>> = when (val fetched = fetchCategoriesSingleFlight(now)) {
        // DEGRADE on a network failure when a stale cache exists: the flags fan-out (#251)
        // prefers enumerating a slightly-stale catalogue to hard-failing the whole Drapeaux
        // screen when only the categories endpoint is momentarily down (parity with the old
        // observeCategories().first behaviour, which served last-known-good). A cold cache has
        // nothing to fall back to, so its Failure still surfaces.
        is ForumResult.Failure -> if (cached != null) {
            currentCoroutineContext()[FlagFetchTrace]?.let { trace ->
                trace.gap(FlagRefreshGap.CATALOGUE_FALLBACK)
                trace.failed(FlagRefreshPhase.CATALOGUE, fetched.cause, fatal = false)
            }
            ForumResult.Success(cached.value)
        } else {
            fetched
        }
        else -> fetched
    }

    private suspend fun fetchCategories(
        trace: HfrCatalogueTrace = HfrCatalogueTrace(),
    ): ForumResult<List<Category>> = withContext(ioDispatcher + trace) {
        currentCoroutineContext()[FlagFetchTrace]?.catalogue(trace, wasJoined = false)
        runCatching {
            val body = apiClient.getCategories(useAuth = false)
            val envelope = json.decodeFromString<RestListEnvelope<RestCategory>>(body)
            RestForumMappers.toCategories(envelope)
        }.fold(
            onSuccess = { list ->
                // An empty public catalogue cannot certify flags coverage. Let Retry fetch again
                // immediately rather than retaining this response for the 24-hour cache lifetime.
                if (list.isNotEmpty()) cachedCategories.value = CachedEntry(list, clock.instant(), trace)
                ForumResult.Success(list)
            },
            onFailure = { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(LOG_TAG, "Categories fetch failed", throwable)
                ForumResult.Failure(throwable)
            },
        )
    }

    private suspend fun fetchSubcategoriesForForum(cat: Int): ForumResult<List<SubCategory>> {
        while (true) {
            // A Flags wave can close while its shared read is waiting for a permit.
            fetchSubcategories(cat, wave = null)?.let { return it }
        }
    }

    private suspend fun fetchSubcategories(cat: Int, wave: Long?): ForumResult<List<SubCategory>>? {
        val read = synchronized(subcategoriesLock) {
            if (wave != null && (subcategoryRefusals.get() != wave || cat in cachedSubcategories)) return null
            subcategoryReads.getOrPut(cat) { startSubcategoryRead(cat, wave) }.also { it.callers++ }
        }
        try {
            return read.result.await()
        } finally {
            synchronized(subcategoriesLock) {
                if (--read.callers == 0 && subcategoryReads.remove(cat, read)) read.result.cancel()
            }
        }
    }

    private fun startSubcategoryRead(cat: Int, wave: Long?): SubcategoryRead {
        val result = applicationScope.async(start = CoroutineStart.LAZY) { readSubcategoriesWithPermit(cat, wave) }
        return SubcategoryRead(result).also { read ->
            result.invokeOnCompletion {
                synchronized(subcategoriesLock) { subcategoryReads.remove(cat, read) }
            }
        }
    }

    private suspend fun readSubcategoriesWithPermit(cat: Int, wave: Long?): ForumResult<List<SubCategory>>? =
        subcategoriesPermits.withPermit {
            if (wave != null && (subcategoryRefusals.get() != wave || hasCachedSubcategories(cat))) {
                return@withPermit null
            }
            readSubcategories(cat).also { result ->
                val blocked = (result as? ForumResult.Failure)?.cause as? HfrRestBlockedException
                if (blocked?.statusCode != null) subcategoryRefusals.incrementAndGet()
            }
        }

    private class SubcategoryRead(val result: Deferred<ForumResult<List<SubCategory>>?>, var callers: Int = 0)

    private suspend fun readSubcategories(cat: Int): ForumResult<List<SubCategory>> = withContext(ioDispatcher) {
        runCatching {
            val body = apiClient.getSubcategories(cat = cat)
            val envelope = json.decodeFromString<RestListEnvelope<RestSubcategory>>(body)
            RestForumMappers.toSubcategories(envelope, parentCategoryId = cat)
        }.fold(
            onSuccess = { list ->
                synchronized(subcategoriesLock) { cachedSubcategories[cat] = CachedEntry(list, clock.instant()) }
                ForumResult.Success(list)
            },
            onFailure = { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(LOG_TAG, "Subcategories fetch failed for cat=$cat", throwable)
                ForumResult.Failure(throwable)
            },
        )
    }

    private suspend fun fetchTopicList(
        cat: Int,
        subcat: Int?,
        page: Int,
    ): ForumResult<TopicListPage> = withContext(ioDispatcher) {
        runCatching {
            // `useAuth = true` is intentional: the topic-listing UI surfaces per-user
            // fields (`is_read`, `last_post_read_id`, the page extracted from
            // `links.posts.href`). A future prefetch path that warms a cache off
            // `/topics/last/` must instead pass `useAuth = false` — see ADR-003 §
            // "Prefetch" — otherwise it would silently mark drapeaux as read.
            val body = apiClient.getTopicList(
                cat = cat,
                subcat = subcat,
                page = page,
                resultsPerPage = DEFAULT_RESULTS_PER_PAGE,
                useAuth = true,
            )
            val envelope = json.decodeFromString<RestListEnvelope<RestTopic>>(body)
            RestForumMappers.toTopicListPage(envelope, cat = cat, subcat = subcat)
        }.fold(
            onSuccess = { ForumResult.Success(it) },
            onFailure = { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(LOG_TAG, "Topic list fetch failed for cat=$cat subcat=$subcat page=$page", throwable)
                ForumResult.Failure(throwable)
            },
        )
    }

    private fun subcategoriesFlow(cat: Int): MutableSharedFlow<ForumResult<List<SubCategory>>> =
        synchronized(refreshFlowsLock) {
            subcategoriesRefresh.getOrPut(cat) {
                MutableSharedFlow(
                    replay = 0,
                    extraBufferCapacity = 1,
                    onBufferOverflow = BufferOverflow.DROP_OLDEST,
                )
            }
        }

    private fun topicListFlow(
        cat: Int,
        subcat: Int?,
        page: Int,
    ): MutableSharedFlow<ForumResult<TopicListPage>> = synchronized(refreshFlowsLock) {
        topicListRefresh.getOrPut(TopicListKey(cat, subcat, page)) {
            MutableSharedFlow(
                replay = 0,
                extraBufferCapacity = 1,
                onBufferOverflow = BufferOverflow.DROP_OLDEST,
            )
        }
    }

    private data class TopicListKey(val cat: Int, val subcat: Int?, val page: Int)

    private data class CachedEntry<T>(
        val value: T,
        val fetchedAt: Instant,
        val catalogueTrace: HfrCatalogueTrace? = null,
    )

    private companion object {
        const val LOG_TAG = "ForumRepository"
        const val DEFAULT_RESULTS_PER_PAGE = 50
        const val SUBCATEGORY_CONCURRENCY = 2

        // #455 — flag buckets are not paginated server-side; request the max page size so a
        // busy (sub)category's whole bucket comes back in one call (HfrApiClient caps at 100).
        const val FLAG_FILTER_RESULTS_PER_PAGE = 100
    }
}

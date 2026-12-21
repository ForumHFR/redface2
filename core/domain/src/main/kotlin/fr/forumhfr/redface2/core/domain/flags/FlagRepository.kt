package fr.forumhfr.redface2.core.domain.flags

import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Read access to the user's drapeaux. Phase 1D-1 (#110) ships a REST per-category
 * implementation that walks `forums/hardwarefr/categories/{cat}/topics/{bucket}/`
 * and merges the available category sources with the account-scoped Room cache.
 * Drapeau mutations stay HTML
 * (`addflag.php` / `delflag.php`) per ADR-003.
 *
 * Flow semantics:
 * - [observe] serves available snapshots first; only complete, fresh coverage avoids revalidation.
 * - An admitted [refresh] fetches the network, updates the in-memory success cache, and
 *   broadcasts the result to active observers.
 * - [observeCacheUpdates] is invalidation-only: it never fetches and never emits an initial
 *   snapshot by itself.
 * - [clearSessionCache] must run when the auth session ends or changes user; cached
 *   drapeaux are user-private.
 * - On a fetch error, the [Result] in [FlagsResult.Failure] carries the cause; the flow
 *   does not retry on its own.
 */
interface FlagRepository {

    /**
     * Observe the user's drapeaux for the given [type]. Emits a cached success when
     * available for the current auth session; otherwise emits [FlagsResult.Loading] then
     * the initial fetch result. Subsequent emissions are produced by explicit [refresh]
     * calls.
     */
    fun observe(type: FlagType): Flow<FlagsResult>

    /**
     * Observe memory, Room and refresh publications without revalidating missing or stale data.
     * Local mutations publish cache changes. The caller owns the network refresh cadence.
     */
    fun observeCached(type: FlagType): Flow<FlagsResult>

    /**
     * Force a fresh network fetch, update the session cache, and broadcast it to current
     * observers. Active observers receive [FlagsResult.Loading] before the fresh result.
     * A cooldown rejection before admission returns a failure without replacing the snapshot.
     * When supplied, [expectedAccount] is the canonical owner of the refresh and must match
     * the sending session. A change of owner cancels the request before admission.
     * Returns the published outcome for cache-only consumers (Super). A success may carry a
     * [FlagRefreshIssue]; coverage and refresh status also survive persistence, including empty lists.
     */
    suspend fun refresh(type: FlagType, expectedAccount: String? = null): FlagsResult

    /**
     * Passive cache invalidation signal for cache-only consumers. Unlike [observe], subscribing here
     * never triggers an initial fetch; emissions only mean one of [types]' in-memory snapshots changed
     * or was invalidated.
     */
    fun observeCacheUpdates(types: Set<FlagType>): Flow<FlagType> = emptyFlow()

    /** Cache-only coverage for Super enrichment; never starts a read. */
    suspend fun cachedCoverage(): FlagCoverage = FlagCoverage()

    /** Drop all per-tab in-memory results tied to the current auth session. */
    fun clearSessionCache()

    /**
     * Remove a single drapeau (#99). Per ADR-003 the mutation stays HTML : a GET on
     * `/user/delflag.php` keyed on the flag's `(cat, subcat, topicId, owntopic, page)`
     * tuple, classified by the « Drapeau effacé avec succès » response sentence (the REST
     * layer only reads drapeaux, it does not delete them).
     *
     * On **success** the implementation drops the row from both its in-memory and Room
     * caches (logical key `cat + topicId + type`) and re-broadcasts the updated list to
     * active observers of [flag]'s [Flag.type], so the screen updates immediately without
     * a refetch. On **failure** (already removed, refused, or an unexpected page) **no**
     * cache is touched and the [Result] carries the cause. A session-expired GET surfaces
     * as a failed [Result] wrapping the underlying exception, like the read path.
     *
     * Returns [Result.success] with [Unit] on a confirmed deletion, [Result.failure]
     * otherwise — including transport / session-expiry errors. [expectedAccount]
     * is the canonical owner of the displayed row and must match the sending session.
     */
    suspend fun removeFlag(flag: Flag, expectedAccount: String): Result<Unit>

    /**
     * Add a favourite on one exact topic position (#986). Per ADR-003 the mutation stays
     * HTML : a GET on `/user/addflag.php` keyed on [context]'s
     * `(cat, subcat, topicId, page, numreponse, ref)` tuple, classified by the
     * « Favori positionné » response sentence. `addflag.php` is favourite-only :
     * `owntopic` is ignored by HFR, so callers do not choose a [FlagType].
     *
     * Mutations from this app are serialized per topic. A fresh REST lookup inside that
     * lock precedes the write. If a favourite already exists and [allowMove] is false,
     * the result carries [FavoriteMoveConfirmationRequired]. Set [allowMove] only after
     * explicit confirmation. HFR offers no conditional write, so another client can
     * still change the favourite between the lookup and the write.
     * Listing callers pass [allowMarkUnread] as false until the user confirms that
     * unread posts may be marked read. In that case the result carries
     * [FavoriteUnreadConfirmationRequired] unless the fresh lookup rules out that effect.
     * The topic reader uses the default `allowMarkUnread = true` for favourites placed on
     * posts in the open topic.
     *
     * On **success**, reconcile the topic's cached rows and leave the next inventory
     * to the normal refresh cadence.
     * On **failure** (refused or unexpected page) no cache is touched and the [Result]
     * carries the cause. A session-expired GET surfaces as a failed [Result], like [removeFlag].
     *
     * Returns [Result.success] with [Unit] on a confirmed add, [Result.failure] otherwise
     * — including transport / session-expiry errors. [expectedAccount] is
     * the canonical owner of the action and must match the sending session.
     */
    suspend fun addFlag(
        context: FlagAddContext,
        expectedAccount: String,
        allowMove: Boolean = false,
        allowMarkUnread: Boolean = true,
    ): Result<Unit>

    /**
     * Resolve whether one topic already has a server-side HFR favourite (#986). This is a
     * topic-level answer only: HFR's REST payload exposes `flag_owntopic == 3`, but never the
     * post position currently carrying the favourite.
     *
     * An absence requires a fresh, category-scoped REST lookup: a stale `false` would let
     * the UI replace an existing position without confirmation. A recent positive answer
     * may be reused to ask for confirmation. A failed or incomplete lookup is a failed
     * [Result], so callers can fail closed.
     */
    suspend fun resolveFavorite(cat: Int, topicId: Int): Result<Boolean>

    /**
     * Resolve the full [Flag] for a `(cat, topicId)` pair (#809), for surfaces OUTSIDE the Drapeaux
     * view that hold a topic identity but not the loaded [Flag] — e.g. the topic screen's long-press
     * « Retirer le drapeau ». [removeFlag] needs the complete object (its `subcat` / `type` /
     * `lastReadPage` form the `delflag.php` key), so a partial [Flag] must never be fabricated : this
     * lookup returns the real cached/fetched row or nothing.
     *
     * Present cached rows are usable. Missing rows require both bucket and sticky coverage for
     * every type; uncovered types resolve only this category, even under a global-only policy.
     * Anonymous sessions are absent. Failed/incomplete resolution is unavailable, never absent.
     */
    suspend fun findFlag(cat: Int, topicId: Int): FlagLookup

    /**
     * Cache-only best-effort lookup for legacy callers that only know `topicId` (not `cat`). Never
     * fetches cold buckets; ambiguity is resolved by the implementation's deterministic cache scan.
     */
    suspend fun findCachedFlag(topicId: Int): Flag? = null

    /**
     * Cache-only lookup for callers that know the exact `(cat, topicId)` pair but must not trigger
     * cold-bucket fetches. Returns a warm cached row or `null`.
     */
    suspend fun findCachedFlag(cat: Int, topicId: Int): Flag? = null
}

/**
 * Cache and fetch states for flags. Consumers (FlagsViewModel) map this into the
 * Compose UiState; keeping the domain layer free of Compose types makes it testable
 * without a Looper.
 */
sealed class FlagsResult {
    /** No cached snapshot or completed attempt and no active request. */
    data object NotLoaded : FlagsResult()
    data object Loading : FlagsResult()
    data class Success(
        val flags: List<Flag>,
        val issue: FlagRefreshIssue? = null,
        val coverage: FlagCoverage = FlagCoverage(),
        val refreshStatus: FlagRefreshStatus = FlagRefreshStatus.COMPLETE,
        val cachedAt: Instant? = coverage.oldestSuccessAt,
    ) : FlagsResult()
    data class Failure(val cause: Throwable) : FlagsResult()
}

/** Presentation details for missing sources; [FlagCoverage] persists their status across reloads. */
data class FlagRefreshIssue(
    val stickyCategories: List<FlagRefreshCategory> = emptyList(),
    val paginationTruncated: Boolean = false,
)

/** The catalogue already supplies the name; no extra request is made for warning labels. */
data class FlagRefreshCategory(val id: Int, val name: String?)

/** A favourite exists at write time and moving it requires user confirmation. */
class FavoriteMoveConfirmationRequired : Exception("Moving a favourite requires confirmation")

/** A last-post favourite may mark unread posts read. [move] also warns of an existing favourite. */
class FavoriteUnreadConfirmationRequired(val move: Boolean) :
    Exception("Marking unread posts read requires confirmation")

/** Absence is certified separately from an incomplete or failed lookup. */
sealed interface FlagLookup {
    data class Found(val flag: Flag) : FlagLookup
    data object Absent : FlagLookup
    data object Unavailable : FlagLookup
}

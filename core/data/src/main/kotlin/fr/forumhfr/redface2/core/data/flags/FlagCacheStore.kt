package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.data.cache.CachePolicy
import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.database.dao.FlagDao
import fr.forumhfr.redface2.core.database.entities.FetchMode
import fr.forumhfr.redface2.core.database.entities.FlagTopicEntity
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.flags.FlagRefreshStatus
import fr.forumhfr.redface2.core.domain.flags.FlagsResult
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class FlagCacheStore @Inject constructor(
    private val flagDao: FlagDao,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun load(type: FlagType, userId: String): CachedFlags? = withContext(ioDispatcher) {
        val snapshot = flagDao.getSnapshot(userId, type)
        if (snapshot.rows.isEmpty() && snapshot.coverage.none { it.lastSuccessAt != null }) {
            return@withContext null
        }
        val result = snapshot.toResult()
        CachedFlags(result, isFresh(result))
    }

    fun isFresh(result: FlagsResult.Success): Boolean = result.coverage.isComplete &&
        result.refreshStatus == FlagRefreshStatus.COMPLETE &&
        result.flags.none { it.isPositionStale } &&
        result.coverage.oldestSuccessAt?.let { CachePolicy.isFresh(it, CachePolicy.flags, clock) } == true

    internal data class Merge(val snapshot: FlagCacheSnapshot, val shouldPersist: Boolean)

    /** Builds the next snapshot before the guarded write; retained rows keep their dates. */
    internal suspend fun merge(
        userId: String,
        type: FlagType,
        batch: FlagRefreshBatch,
    ): Merge = withContext(ioDispatcher) {
        val previous = flagDao.getSnapshot(userId, type)
        val snapshot = mergeFlagSnapshot(previous, userId, type, batch)
        Merge(snapshot, shouldPersist = !batch.isEmptyGlobalSuccess || snapshot != previous)
    }

    internal suspend fun save(userId: String, type: FlagType, snapshot: FlagCacheSnapshot) {
        withContext(ioDispatcher) { flagDao.replaceSnapshot(userId, type, snapshot) }
    }

    /**
     * Removes a single cached drapeau row after a successful `delflag.php` (#99). Keyed on
     * the logical `(userId, type, cat, topicId)` tuple — see [FlagDao.deleteFlag]. No-op
     * when the row is already absent.
     */
    suspend fun delete(userId: String, type: FlagType, cat: Int, topicId: Int) {
        withContext(ioDispatcher) {
            flagDao.deleteFlag(userId = userId, type = type, cat = cat, topicId = topicId)
        }
    }

    /** Updates only an existing topic row; a later inventory resolves new bucket membership. */
    internal suspend fun updateFavoritePosition(
        userId: String,
        type: FlagType,
        context: FlagAddContext,
    ): FlagsResult.Success? = withContext(ioDispatcher) {
        val snapshot = flagDao.getSnapshot(userId, type)
        val row = snapshot.rows.firstOrNull { it.cat == context.cat && it.topicId == context.topicId }
            ?: return@withContext null
        val flag = row.toFlag().afterFavoriteAdded(context)
        val updated = row.copy(
            isFavorite = flag.isFavorite,
            hasUnread = flag.hasUnread,
            totalPages = flag.totalPages,
            replyCount = flag.replyCount,
            lastReadPage = if (flag.isPositionStale) -flag.lastReadPage else flag.lastReadPage,
            lastPosition = flag.lastPosition,
            lastPostReadId = flag.favoriteResumePostId?.let { -it.toLong() } ?: flag.lastPostReadId,
            fetchedAt = if (flag.isPositionStale) STALE_FLAG_POSITION else row.fetchedAt,
        )
        flagDao.updateFlag(updated)
        snapshot.copy(rows = snapshot.rows.map { if (it === row) updated else it }).toResult()
    }

    internal suspend fun invalidateFavorites(userId: String) {
        withContext(ioDispatcher) { flagDao.deleteForType(userId, FlagType.FAVORITE) }
    }

    internal suspend fun purgeUser(userId: String) {
        withContext(ioDispatcher) { flagDao.deleteAllForUser(userId) }
    }

    data class CachedFlags(
        val result: FlagsResult.Success,
        val isFresh: Boolean,
    )
}

// Mark only the affected row stale until an authorized refresh can replace its reading position.
internal val STALE_FLAG_POSITION: Instant = Instant.EPOCH

internal fun Flag.afterFavoriteAdded(context: FlagAddContext): Flag {
    if (cat != context.cat || topicId != context.topicId) return this
    val position = context.postIndex
    return if (isPositionStale || position == null || postsPerPage <= 0) {
        copy(
            isFavorite = true,
            isPositionStale = true,
            totalPages = maxOf(totalPages, context.page),
            lastReadPage = context.page,
            favoriteResumePostId = context.numreponse,
        )
    } else {
        val page = (position - 1) / postsPerPage + 1
        copy(
            isFavorite = true,
            hasUnread = position <= replyCount,
            totalPages = maxOf(totalPages, page),
            replyCount = maxOf(replyCount, position - 1),
            lastReadPage = page,
            lastPosition = position,
            lastPostReadId = context.numreponse.toLong(),
        )
    }
}

/** Clear obsolete reading fields and preserve the page on which the favourite was placed. */
internal fun Flag.withoutStalePosition(): Flag = if (isPositionStale) {
    copy(hasUnread = false, lastPosition = null, lastPostReadId = null)
} else {
    this
}

internal fun FlagTopicEntity.toFlag(): Flag {
    val stale = fetchedAt == STALE_FLAG_POSITION
    val resumePostId = lastPostReadId
        ?.takeIf { stale && it in -Int.MAX_VALUE.toLong()..-1L }
        ?.let { (-it).toInt() }
    // Older stale rows still carry the previous REST page as a positive value.
    val page = if (stale) -lastReadPage.coerceIn(-Int.MAX_VALUE, -1) else lastReadPage
    return Flag(
        cat = cat,
        subcat = subcat,
        topicId = topicId,
        title = title,
        totalPages = totalPages,
        replyCount = replyCount,
        type = type,
        isFavorite = isFavorite,
        hasUnread = hasUnread,
        lastReadPage = page,
        lastPostReadId = lastPostReadId.takeUnless { stale },
        lastPosition = lastPosition,
        postsPerPage = postsPerPage,
        firstPostAuthor = firstPostAuthor,
        lastReplyAuthor = lastReplyAuthor,
        lastReplyAt = lastReplyAt,
        isPositionStale = stale,
        favoriteResumePostId = resumePostId,
    )
}

internal fun Flag.toEntity(userId: String, fetchedAt: Instant, source: FlagSource): FlagTopicEntity = FlagTopicEntity(
    userId = userId,
    type = type,
    cat = cat,
    subcat = subcat,
    topicId = topicId,
    title = title,
    totalPages = totalPages,
    replyCount = replyCount,
    isFavorite = isFavorite,
    hasUnread = hasUnread,
    lastReadPage = lastReadPage,
    lastPostReadId = lastPostReadId,
    lastPosition = lastPosition,
    postsPerPage = postsPerPage,
    firstPostAuthor = firstPostAuthor,
    lastReplyAuthor = lastReplyAuthor,
    lastReplyAt = lastReplyAt,
    fetchedAt = fetchedAt,
    authMode = FetchMode.AUTHENTICATED,
    source = source,
)

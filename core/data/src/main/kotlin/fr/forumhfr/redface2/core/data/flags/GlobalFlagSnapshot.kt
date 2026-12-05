package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.database.entities.FlagCategoryCoverageEntity
import fr.forumhfr.redface2.core.database.entities.FlagTopicEntity
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import java.time.Instant

/** Global observations preserve cached membership and category coverage. */
internal fun mergeGlobalFlagSnapshot(
    old: FlagCacheSnapshot,
    userId: String,
    type: FlagType,
    batch: FlagRefreshBatch,
): FlagCacheSnapshot {
    val globalMarker = old.coverage.firstOrNull { it.isGlobalMarker() }
    val coverage = if (batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY && batch.cause == null) {
        old.coverage.filterNot { previous ->
            previous.cat > 0 && previous.failure != null && previous.lastAttemptAt <= batch.receivedAt
        }
    } else {
        old.coverage
    }
    val rows = mergeGlobalFlagRows(old.rows, userId, batch)
    // An empty success can reconcile read rows or resolve a persisted failure.
    val replaceFailedMarker = batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY && globalMarker?.failure != null
    val coverageUnchanged = coverage.size == old.coverage.size && !replaceFailedMarker
    if (batch.isEmptyGlobalSuccess && rows == old.rows && coverageUnchanged) return old
    val marker = FlagCategoryCoverageEntity(
        userId, type, GLOBAL_COVERAGE_CAT, FlagSource.GLOBAL,
        if (batch.cause == null) batch.receivedAt else globalMarker?.lastSuccessAt,
        batch.receivedAt, batch.cause?.toFlagFailureKind(),
    )
    return FlagCacheSnapshot(rows, coverage.filterNot { it.isGlobalMarker() } + marker)
}

private fun mergeGlobalFlagRows(
    old: List<FlagTopicEntity>,
    userId: String,
    batch: FlagRefreshBatch,
): List<FlagTopicEntity> {
    val response = batch.globalResponse
    if (response == null || batch.cause != null) return old
    val observations = response.observations.associateBy { it.cat to it.topicId }.toMutableMap()
    val retained = old.map { row ->
        mergeGlobalFlagRow(row, observations.remove(row.cat to row.topicId), batch)
    }
    return retained + observations.values.map { it.toEntity(userId, batch.receivedAt, FlagSource.GLOBAL) }
}

private fun mergeGlobalFlagRow(
    previous: FlagTopicEntity,
    flag: Flag?,
    batch: FlagRefreshBatch,
): FlagTopicEntity {
    val reconcileReadState = batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY
    return when {
        // The global endpoint excludes stickies. Only topics/last owns their observations.
        previous.source == FlagSource.STICKY -> previous
        reconcileReadState && previous.fetchedAt > batch.attemptedAt -> previous
        flag != null -> mergeObservedFlag(previous, flag, batch.receivedAt, reconcileReadState)
        reconcileReadState -> previous.reconcileGlobalAbsence(batch)
        else -> previous
    }
}

private fun FlagTopicEntity.reconcileGlobalAbsence(batch: FlagRefreshBatch): FlagTopicEntity {
    if (type == FlagType.FAVORITE || !hasUnread || batch.globalResponse?.covers(cat) != true) return this
    // The last known post is at replyCount + 1. Its numreponse is unavailable in this response.
    return copy(
        hasUnread = false,
        lastReadPage = totalPages,
        lastPosition = replyCount + 1,
        lastPostReadId = null,
        fetchedAt = batch.receivedAt,
    )
}

private fun mergeObservedFlag(
    previous: FlagTopicEntity,
    flag: Flag,
    receivedAt: Instant,
    reconcileReadState: Boolean,
): FlagTopicEntity {
    val grown = previous.copy(
        totalPages = maxOf(previous.totalPages, flag.totalPages),
        replyCount = maxOf(previous.replyCount, flag.replyCount),
        lastReplyAt = maxOf(previous.lastReplyAt, flag.lastReplyAt),
        lastReplyAuthor = if (flag.lastReplyAt > previous.lastReplyAt) {
            flag.lastReplyAuthor
        } else {
            previous.lastReplyAuthor
        },
    )
    return if (reconcileReadState) {
        grown.copy(
            hasUnread = flag.hasUnread,
            isFavorite = flag.isFavorite,
            lastReadPage = flag.lastReadPage,
            lastPosition = flag.lastPosition,
            lastPostReadId = flag.lastPostReadId,
            postsPerPage = flag.postsPerPage,
            fetchedAt = receivedAt,
        )
    } else {
        // The global-first preview only adds signals until the category refresh reconciles them.
        grown.copy(
            hasUnread = previous.hasUnread || flag.hasUnread,
            isFavorite = previous.isFavorite || flag.isFavorite,
        )
    }
}

/** Read both in-memory GLOBAL and its rollback-compatible persisted encoding. */
internal fun FlagCategoryCoverageEntity.isGlobalMarker(): Boolean =
    source == FlagSource.GLOBAL || (cat == GLOBAL_COVERAGE_CAT && source == FlagSource.LEGACY_UNKNOWN)

/** Positive observations (or failures with retained content) survive process death as unverified. */
private const val GLOBAL_COVERAGE_CAT = 0

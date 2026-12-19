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
    val reconcileReadState = batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY && response.sessionOwner == userId
    val observations = response.observations.associateBy { it.cat to it.topicId }.toMutableMap()
    val retained = old.map { row ->
        mergeGlobalFlagRow(row, observations.remove(row.cat to row.topicId), batch, reconcileReadState)
    }
    return retained + observations.values.map { it.toEntity(userId, batch.receivedAt, FlagSource.GLOBAL) }
}

private fun mergeGlobalFlagRow(
    previous: FlagTopicEntity,
    flag: Flag?,
    batch: FlagRefreshBatch,
    reconcileReadState: Boolean,
): FlagTopicEntity = when {
    // The global endpoint excludes stickies. Only topics/last owns their observations.
    previous.source == FlagSource.STICKY -> previous
    reconcileReadState && previous.fetchedAt > batch.attemptedAt -> previous
    reconcileReadState && flag != null -> previous.reconcileGlobalObservation(flag, batch.receivedAt)
    flag != null -> previous.mergeGlobalObservation(flag)
    reconcileReadState -> previous.reconcileGlobalAbsence(batch)
    else -> previous
}

private fun FlagTopicEntity.reconcileGlobalAbsence(batch: FlagRefreshBatch): FlagTopicEntity {
    // An omitted topic cannot supply a replacement for a locally invalidated position.
    val coveredUnread = hasUnread && batch.globalResponse?.covers(cat) == true
    if (type == FlagType.FAVORITE || fetchedAt == STALE_FLAG_POSITION || !coveredUnread) return this
    // The last known post is at replyCount + 1. Its numreponse is unavailable in this response.
    return copy(
        hasUnread = false,
        lastReadPage = totalPages,
        lastPosition = replyCount + 1,
        lastPostReadId = null,
        fetchedAt = batch.receivedAt,
    )
}

private fun FlagTopicEntity.reconcileGlobalObservation(flag: Flag, receivedAt: Instant): FlagTopicEntity = copy(
    hasUnread = flag.hasUnread,
    isFavorite = flag.isFavorite,
    lastReadPage = flag.lastReadPage,
    lastPosition = flag.lastPosition,
    lastPostReadId = flag.lastPostReadId,
    postsPerPage = flag.postsPerPage,
    totalPages = flag.totalPages,
    replyCount = flag.replyCount,
    lastReplyAt = flag.lastReplyAt,
    lastReplyAuthor = flag.lastReplyAuthor,
    fetchedAt = receivedAt,
)

/** A preview can add signals and growth while keeping the cached reading anchors and receipt date. */
private fun FlagTopicEntity.mergeGlobalObservation(flag: Flag): FlagTopicEntity = copy(
    hasUnread = hasUnread || flag.hasUnread,
    isFavorite = isFavorite || flag.isFavorite,
    totalPages = maxOf(totalPages, flag.totalPages),
    replyCount = maxOf(replyCount, flag.replyCount),
    lastReplyAt = maxOf(lastReplyAt, flag.lastReplyAt),
    lastReplyAuthor = if (flag.lastReplyAt > lastReplyAt) {
        flag.lastReplyAuthor
    } else {
        lastReplyAuthor
    },
)

/** Read both in-memory GLOBAL and its rollback-compatible persisted encoding. */
internal fun FlagCategoryCoverageEntity.isGlobalMarker(): Boolean =
    source == FlagSource.GLOBAL || (cat == GLOBAL_COVERAGE_CAT && source == FlagSource.LEGACY_UNKNOWN)

/** Positive observations (or failures with retained content) survive process death as unverified. */
private const val GLOBAL_COVERAGE_CAT = 0

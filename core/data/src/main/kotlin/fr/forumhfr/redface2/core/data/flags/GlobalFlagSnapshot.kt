package fr.forumhfr.redface2.core.data.flags

import fr.forumhfr.redface2.core.database.dao.FlagCacheSnapshot
import fr.forumhfr.redface2.core.database.entities.FlagCategoryCoverageEntity
import fr.forumhfr.redface2.core.database.entities.FlagTopicEntity
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import java.time.Instant

/** Never removes an absent row, updates an absent position, or certifies a bucket/sticky source. */
internal fun mergeGlobalFlagSnapshot(
    old: FlagCacheSnapshot,
    userId: String,
    type: FlagType,
    batch: FlagRefreshBatch,
): FlagCacheSnapshot {
    val globalMarker = old.coverage.firstOrNull { it.isGlobalMarker() }
    val coverage = if (batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY && batch.cause == null) {
        old.coverage.filterNot { previous ->
            previous.cat > 0 && previous.failure != null && previous.lastAttemptAt <= batch.attemptedAt
        }
    } else {
        old.coverage
    }
    // Empty successes only change the snapshot when they resolve a persisted failure.
    val replaceFailedMarker = batch.strategy == FlagsRefreshStrategy.GLOBAL_ONLY && globalMarker?.failure != null
    if (batch.isEmptyGlobalSuccess && coverage.size == old.coverage.size && !replaceFailedMarker) return old
    val incoming = batch.observations.map { flag ->
        val previous = old.rows.find { it.cat == flag.cat && it.topicId == flag.topicId }
        mergeGlobalFlagRow(previous, flag, userId, batch.attemptedAt)
    }
    val marker = FlagCategoryCoverageEntity(
        userId, type, GLOBAL_COVERAGE_CAT, FlagSource.GLOBAL,
        if (batch.cause == null) batch.attemptedAt else globalMarker?.lastSuccessAt,
        batch.attemptedAt, batch.cause?.toFlagFailureKind(),
    )
    val rows = (old.rows + incoming).associateBy { it.cat to it.topicId }.values.toList()
    return FlagCacheSnapshot(rows, coverage.filterNot { it.isGlobalMarker() } + marker)
}

private fun mergeGlobalFlagRow(
    previous: FlagTopicEntity?,
    flag: Flag,
    userId: String,
    attemptedAt: Instant,
): FlagTopicEntity = when {
    previous == null -> flag.toEntity(userId, attemptedAt, FlagSource.GLOBAL)
    // The global endpoint excludes stickies. Only topics/last owns their observations.
    previous.source == FlagSource.STICKY -> previous
    // Keep the category refresh's reading anchors, identity, provenance and receipt date.
    else -> previous.copy(
        hasUnread = previous.hasUnread || flag.hasUnread,
        isFavorite = previous.isFavorite || flag.isFavorite,
        totalPages = maxOf(previous.totalPages, flag.totalPages),
        replyCount = maxOf(previous.replyCount, flag.replyCount),
        lastReplyAt = maxOf(previous.lastReplyAt, flag.lastReplyAt),
        lastReplyAuthor = if (flag.lastReplyAt > previous.lastReplyAt) {
            flag.lastReplyAuthor
        } else {
            previous.lastReplyAuthor
        },
    )
}

/** Read both in-memory GLOBAL and its rollback-compatible persisted encoding. */
internal fun FlagCategoryCoverageEntity.isGlobalMarker(): Boolean =
    source == FlagSource.GLOBAL || (cat == GLOBAL_COVERAGE_CAT && source == FlagSource.LEGACY_UNKNOWN)

/** Positive observations (or failures with retained content) survive process death as unverified. */
private const val GLOBAL_COVERAGE_CAT = 0

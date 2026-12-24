package fr.forumhfr.redface2.core.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import fr.forumhfr.redface2.core.model.FlagSource
import fr.forumhfr.redface2.core.model.FlagType
import java.time.Instant

/**
 * One row of the user's drapeaux page persisted to disk.
 *
 * Isolation by account is enforced by including [userId] (HFR pseudo, lowercase)
 * in the primary key. A different account opening the app sees a disjoint row
 * set; on logout we wipe the table by [userId] (cf. CacheInvalidator).
 *
 * The shape is deliberately a flat 1:1 of the domain [fr.forumhfr.redface2.core.model.Flag]
 * — no normalization. Drapeaux pages are at most ~150 entries; relational
 * splits (eg. a `topics` join table) would multiply queries for zero data
 * savings.
 */
@Entity(
    tableName = "flag_topics",
    primaryKeys = ["userId", "type", "cat", "topicId"],
    indices = [
        Index(value = ["userId", "type"]),
        Index(value = ["userId", "fetchedAt"]),
    ],
)
data class FlagTopicEntity(
    /** Lowercased HFR pseudo of the account that owns this row. */
    val userId: String,
    val type: FlagType,
    val cat: Int,
    val subcat: Int?,
    val topicId: Int,
    val title: String,
    val totalPages: Int,
    val replyCount: Int,
    /**
     * Favori/étoile decoration (REST `flag_owntopic == 3`), independent of [type] (the bucket).
     * Drives the yellow dot of a favorited topic listed under another bucket (« Mes sujets »).
     * `defaultValue` matches the v9 migration's `DEFAULT 0` so the exported schema and a
     * migrated database agree.
     */
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    val hasUnread: Boolean,
    /** On a stale row, a negative page encodes where the new favourite was placed. */
    val lastReadPage: Int,
    /**
     * `numreponse` of the **last post the user read** (REST `last_post_read_id`).
     * Stored as `Long` for forward-compat with the legacy `numreponse` size; current
     * production values fit in `Int`. May be null when REST omits the field on a
     * given row. Narrowing to `Int` happens at the navigation boundary, not at
     * persistence.
     * On a row marked stale (`fetchedAt` at the epoch), a negative value encodes the
     * new favourite's post ID. A positive value on such a row is an obsolete REST anchor.
     */
    val lastPostReadId: Long?,
    /**
     * #638 — REST `last_position`, the 1-based GLOBAL index of the last post read in the topic.
     * Nullable on disk: pre-v16 rows backfill to `NULL`, and anonymous rows never carry it.
     * See [fr.forumhfr.redface2.core.model.Flag.lastPosition].
     */
    val lastPosition: Int? = null,
    /**
     * #638 — `results_per_page` of the topic's REST `posts` href. `defaultValue` matches the v16
     * migration's `DEFAULT 40` so the exported schema and a migrated database agree.
     */
    @ColumnInfo(defaultValue = "40")
    val postsPerPage: Int = 40,
    val firstPostAuthor: String,
    val lastReplyAuthor: String,
    /**
     * Raw HFR-printed timestamp (`YYYY-MM-DD HH:mm`, REST format) — see
     * [fr.forumhfr.redface2.core.model.Flag.lastReplyAt]. Lexicographic order matches
     * chronological order, so [FlagDao.getFlags] sorts on this column directly.
     */
    val lastReplyAt: String,
    val fetchedAt: Instant,
    val authMode: FetchMode,
    @ColumnInfo(defaultValue = "'LEGACY_UNKNOWN'")
    val source: FlagSource = FlagSource.LEGACY_UNKNOWN,
)

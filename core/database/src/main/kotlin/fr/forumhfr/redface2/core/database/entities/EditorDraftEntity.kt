package fr.forumhfr.redface2.core.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Cached in-progress editor content (#405). One row per (account, edit context); [draftKey] is
 * `"<ownerId>|<contextKey>"` so it stays globally unique while embedding the owning account.
 * The `|` separator is safe: HFR pseudos use the charset `[a-zA-Z0-9 _-]`, so a pseudo can never
 * contain `|`.
 *
 * Privacy: [ownerId] (HFR pseudo, lowercase) lets the logout/account-switch purge wipe a single
 * account's drafts exactly (CacheInvalidator), without a LIKE-prefix scan. [isPrivate] rows are
 * MP drafts — their content is wiped on the same transition (an MP draft reveals a recipient +
 * message); only durable attempt metadata survives, still bound to its owner. Public
 * post drafts survive logout but are bounded by the 30-day retention purge run on app start,
 * which never ages out a row whose send is still IN_PROGRESS or UNCERTAIN.
 * Stored content is never logged or sent to diagnostics (#405).
 */
@Entity(tableName = "editor_drafts")
data class EditorDraftEntity(
    /** Row key: `"<ownerId>|<contextKey>"` ([EditorDraftKey] context prefixed with [ownerId]). */
    @PrimaryKey val draftKey: String,
    /** Lowercased HFR pseudo of the account that owns this draft (purge by user). */
    val ownerId: String,
    /** Raw editor body (BBCode) — never logged. */
    val body: String,
    /** Raw subject for the editors that have one (new topic, edit first post, MP compose). */
    val subject: String?,
    /** Raw recipient list — only the new-MP composer fills it; private, purged on logout. */
    val recipients: String?,
    /** Epoch millis of last write, stamped from the clock. */
    val updatedAt: Long,
    /** True for MP drafts (`mpreply`/`mpnew`): wiped on logout/account switch. */
    val isPrivate: Boolean,
    /** ED-170: CAS generation; incremented by each content write, including explicit new sessions. */
    @ColumnInfo(defaultValue = "0") val contentVersion: Long = 0,
    /** ED-170: nullable for ordinary drafts written before or after a certain failure. */
    val attemptId: String? = null,
    val attemptVersion: Long? = null,
    /** ED-170: IN_PROGRESS, PUBLISHED or UNCERTAIN; no content is encoded in this marker. */
    val attemptState: String? = null,
    /** #1553: versioned request and selected BBCode encoded by :core:data, never card content or HFR credentials. */
    val pendingInlineQuoteRequest: String? = null,
    /** ED-89/121: versioned private provenance, encoded by :core:data, never put in a Bundle. */
    val bodyProvenance: String? = null,
)

package fr.forumhfr.redface2.core.domain.auth

import java.io.IOException

/**
 * An authenticated HFR read returned a login page or received a REST Forbidden envelope on a flag bucket.
 * Callers must treat this as a stale session, not as an empty flags/MP/topic payload.
 */
class SessionExpiredException(
    val finalUrl: String,
) : IOException("HFR session expired; final URL was $finalUrl")

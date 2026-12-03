package fr.forumhfr.redface2.core.domain.auth

import java.io.IOException

/**
 * Authenticated HFR endpoint returned a login page or a REST Forbidden envelope.
 * Callers must treat this as a stale session, not as an empty flags/MP/topic payload.
 */
class SessionExpiredException(
    val finalUrl: String,
) : IOException("HFR session expired; final URL was $finalUrl")

package fr.forumhfr.redface2.core.domain.flags

/** Process-local clock for the flags cadence. Wall time is used only to display a retry time. */
class FlagRefreshClock(private val elapsedNanos: () -> Long) {
    fun nowNanos(): Long = elapsedNanos()
}

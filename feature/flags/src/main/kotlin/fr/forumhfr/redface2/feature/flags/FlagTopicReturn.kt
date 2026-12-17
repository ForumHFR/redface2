package fr.forumhfr.redface2.feature.flags

import javax.inject.Inject
import javax.inject.Singleton

/** Pending navigation from a Flags topic or DT conversation, shared across ViewModels on the main thread. */
@Singleton
class FlagTopicReturn @Inject constructor() {
    internal var pending: Origin? = null

    /** A replacement of the Flags stack discards the pending reader return. */
    fun onStackReplaced() {
        pending = null
    }

    internal fun take(): Origin? = pending.also { pending = null }

    internal data class Origin(val account: String, val tab: FlagTab) {
        val isForumTopic: Boolean get() = tab != FlagTab.Dt
    }
}

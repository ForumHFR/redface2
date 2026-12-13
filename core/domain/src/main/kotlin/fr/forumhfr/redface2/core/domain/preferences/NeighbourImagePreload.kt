package fr.forumhfr.redface2.core.domain.preferences

/** Applies only to message images. An unknown or absent default network always fails closed. */
enum class NeighbourImagePreload {
    NEVER,
    UNMETERED,
    ALWAYS,
    ;

    fun allows(metered: Boolean?): Boolean = when (this) {
        NEVER -> false
        UNMETERED -> metered == false
        ALWAYS -> metered != null
    }

    companion object {
        val DEFAULT = UNMETERED
    }
}

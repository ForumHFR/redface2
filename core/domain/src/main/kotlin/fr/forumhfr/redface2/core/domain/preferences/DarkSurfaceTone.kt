package fr.forumhfr.redface2.core.domain.preferences

/** Dark-theme surface policy applied after dynamic or seeded chromatic roles are resolved. */
sealed interface DarkSurfaceTone {
    /** Older releases only have an AMOLED switch. Level zero uses their black palette with either tint. */
    val amoledEnabled: Boolean
        get() = this == Amoled || (this is Adjustable && level == 0)

    data object MaterialTinted : DarkSurfaceTone
    data object Amoled : DarkSurfaceTone

    /** [level] is an sRGB grey byte. Zero keeps the AMOLED palette and remembers [tinted]. */
    data class Adjustable(val level: Int, val tinted: Boolean) : DarkSurfaceTone {
        init {
            require(level in 0..MAX_LEVEL) { "Dark surface level must be in 0..$MAX_LEVEL" }
        }

        companion object {
            const val MAX_LEVEL = 0x22
        }
    }

    companion object {
        // A singleton can trigger interface initialisation before its own JVM instance is assigned.
        val MATERIAL_TINTED: DarkSurfaceTone get() = MaterialTinted
        val AMOLED: DarkSurfaceTone get() = Amoled
    }
}

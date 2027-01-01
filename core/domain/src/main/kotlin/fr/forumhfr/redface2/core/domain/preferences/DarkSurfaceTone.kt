package fr.forumhfr.redface2.core.domain.preferences

/** Dark-theme surface policy applied after dynamic or seeded chromatic roles are resolved. */
sealed interface DarkSurfaceTone {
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
        val MATERIAL_TINTED: DarkSurfaceTone = MaterialTinted
        val AMOLED: DarkSurfaceTone = Amoled
    }
}

package fr.forumhfr.redface2.core.data.preferences

import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable

internal object DarkSurfaceToneCodec {
    const val TONE_KEY = "dark_surface_tone"
    const val AMOLED_KEY = "amoled_enabled"

    private val adjustable = Regex("ADJUSTABLE:(0|[1-9][0-9]?):([01])")

    fun encode(tone: DarkSurfaceTone): String = when (tone) {
        DarkSurfaceTone.MaterialTinted -> "MATERIAL_TINTED"
        DarkSurfaceTone.Amoled -> "AMOLED"
        is Adjustable -> "ADJUSTABLE:${tone.level}:${if (tone.tinted) 1 else 0}"
    }

    fun decode(value: String?): DarkSurfaceTone? = when (value) {
        null -> null
        "MATERIAL_TINTED" -> DarkSurfaceTone.MaterialTinted
        "AMOLED" -> DarkSurfaceTone.Amoled
        else -> adjustable.matchEntire(value)?.let { match ->
            val level = match.groupValues[1].toInt()
            if (level <= Adjustable.MAX_LEVEL) Adjustable(level, match.groupValues[2] == "1") else null
        }
    }

    fun resolve(value: String?, amoledEnabled: Boolean?): DarkSurfaceTone {
        // Both keys are written together. A mismatch means an older release changed only the switch
        // after a downgrade, so the encoded tone is stale.
        val tone = decode(value)
        if (tone != null && (amoledEnabled == null || tone.amoledEnabled == amoledEnabled)) return tone
        return if (amoledEnabled == true) DarkSurfaceTone.Amoled else DarkSurfaceTone.MaterialTinted
    }
}

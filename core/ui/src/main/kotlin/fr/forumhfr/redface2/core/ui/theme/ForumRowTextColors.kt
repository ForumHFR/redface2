package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle

/** Text colours of a forum-list row: its title, and the author and date below. */
internal data class ForumRowTextColors(val title: Color, val metadata: Color)

internal fun forumRowTextColors(
    faded: Boolean,
    scheme: ColorScheme,
    style: ForumRowTextStyle,
): ForumRowTextColors {
    if (style == ForumRowTextStyle.STANDARD) return standardRowTextColors(faded, scheme)

    val surface = scheme.surface
    val dark = surface.luminance() < DARK_SURFACE_LUMINANCE
    val title = if (dark) Color.White else scheme.onSurface
    val metadata = scheme.onSurfaceVariant
    val metadataTarget = when {
        faded -> 4.6f
        dark -> 7f
        else -> 6f
    }
    return ForumRowTextColors(
        title = if (faded) title.copy(alpha = opacityForContrast(title, surface, 4.75f)) else title,
        metadata = metadata.copy(alpha = opacityForContrast(metadata, surface, metadataTarget)),
    )
}

internal data class ForumRowColors(val plain: ForumRowTextColors, val faded: ForumRowTextColors)

internal fun standardDarkRows(scheme: ColorScheme, level: Int): ForumRowColors {
    val surface = scheme.surface
    val original = standardRowTextColors(faded = true, scheme)
    if (level == 0) return ForumRowColors(standardRowTextColors(faded = false, scheme), original)
    // Aim a little above 4.5:1 for the real rendering and keep the historical opacity as a floor.
    fun readable(ink: Color, minimum: Float) = ink.copy(
        alpha = maxOf(minimum, opacityForContrast(ink, surface, 4.6f)),
    )
    val faded = ForumRowTextColors(
        title = readable(scheme.onSurface, original.title.alpha),
        metadata = readable(scheme.onSurfaceVariant, original.metadata.alpha),
    )
    // At #222222 onSurface alone cannot sustain both 4.5:1 for read and 2.9:1 between states.
    val title = interpolateDarkColor(scheme.onSurface, Color.White, level)
        .adjustedForContrast(faded.title.compositeOver(surface), 2.9f)
    return ForumRowColors(ForumRowTextColors(title, scheme.onSurfaceVariant), faded)
}

/** Lowest representable opacity reaching [target] over [background], or full opacity if unreachable. */
internal fun opacityForContrast(color: Color, background: Color, target: Float): Float {
    if (contrast(color, background) < target) return 1f
    return minimumOpacity(if (color.colorSpace.isSrgb) 255 else 1023) { alpha ->
        contrast(color.copy(alpha = alpha).compositeOver(background), background) >= target
    }
}

/** Keep passing ink intact, otherwise mix in just enough of a readable colour in sRGB. */
internal fun Color.adjustedForContrast(
    background: Color,
    target: Float,
    opacity: Float = 1f,
    towards: Color = Color.White,
): Color {
    fun readable(ink: Color) = contrast(ink.copy(alpha = opacity).compositeOver(background), background) >= target
    if (readable(this)) return this
    fun mix(alpha: Float) = towards.copy(alpha = alpha).compositeOver(this)
    return mix(minimumOpacity(255) { readable(mix(it)) })
}

// Search stored alpha steps so rounding cannot undo a passing contrast.
private inline fun minimumOpacity(steps: Int, enough: (Float) -> Boolean): Float {
    var low = 0
    var high = steps
    while (low < high) {
        val mid = (low + high) / 2
        if (enough(mid.toFloat() / steps)) high = mid else low = mid + 1
    }
    return low.toFloat() / steps
}

/**
 * #1824 — a [faded] row (already read) recedes as one block. The opacities are set per text, on the
 * colour: a single one for both would leave the smaller line under the readable contrast. The dark
 * schemes need their own, because the same opacity separates light text on black less.
 */
private fun standardRowTextColors(faded: Boolean, scheme: ColorScheme): ForumRowTextColors {
    if (!faded) return ForumRowTextColors(title = scheme.onSurface, metadata = scheme.onSurfaceVariant)
    val dark = scheme.surface.luminance() < DARK_SURFACE_LUMINANCE
    return ForumRowTextColors(
        title = scheme.onSurface.copy(alpha = if (dark) READ_TITLE_ALPHA_DARK else READ_TITLE_ALPHA_LIGHT),
        metadata = scheme.onSurfaceVariant.copy(
            alpha = if (dark) READ_METADATA_ALPHA_DARK else READ_METADATA_ALPHA_LIGHT,
        ),
    )
}

private const val DARK_SURFACE_LUMINANCE = 0.5f

private const val READ_TITLE_ALPHA_LIGHT = 0.63f
private const val READ_TITLE_ALPHA_DARK = 0.53f
private const val READ_METADATA_ALPHA_LIGHT = 0.80f
private const val READ_METADATA_ALPHA_DARK = 0.62f

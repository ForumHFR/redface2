package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Text colours of a forum-list row: its title, and the author and date below. */
internal data class ForumRowTextColors(val title: Color, val metadata: Color)

/**
 * #1824 — a [faded] row (already read) recedes as one block. The opacities are set per text, on the
 * colour: a single one for both would leave the smaller line under the readable contrast. The dark
 * schemes need their own, because the same opacity separates light text on black less.
 */
internal fun forumRowTextColors(faded: Boolean, scheme: ColorScheme): ForumRowTextColors {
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

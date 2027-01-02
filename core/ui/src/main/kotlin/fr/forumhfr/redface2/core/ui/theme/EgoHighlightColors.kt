package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Opaque containers used by the EgoQuote and EgoPost reading highlights. */
@Immutable
data class EgoHighlightColors(
    val quoteContainer: Color,
    val postContainer: Color,
)

/** The same RGB surface can belong to Material or to a user-selected grey. */
@Composable
fun egoHighlightColors(): EgoHighlightColors {
    LocalAdjustableDarkSurface.current?.let { return it.ego }
    val surface = MaterialTheme.colorScheme.surface
    return remember(surface) { egoHighlightColors(surface = surface) }
}

internal fun egoHighlightColors(surface: Color, level: Int? = null): EgoHighlightColors = when {
    surface.usesAmoledBase(level) -> EgoHighlightColors(
        quoteContainer = interpolateDarkColor(EgoQuoteContainerAmoled, EgoQuoteContainerMax, level),
        postContainer = interpolateDarkColor(EgoPostContainerAmoled, EgoPostContainerMax, level),
    )
    surface.luminance() < DARK_SURFACE_LUMINANCE -> EgoHighlightColors(
        quoteContainer = EgoQuoteContainerDark,
        postContainer = EgoPostContainerDark,
    )
    else -> EgoHighlightColors(
        quoteContainer = EgoQuoteContainerLight,
        postContainer = EgoPostContainerLight,
    )
}

/**
 * Canonical pseudo of the authenticated reader when EgoQuote is enabled, otherwise `null`.
 * Topic bodies and MP threads provide it; signatures and editor previews keep the safe `null`
 * default. Static like every other reading local of this module
 * ([fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors],
 * [fr.forumhfr.redface2.core.ui.theme.LocalFoldLongQuotes]): the value only flips on
 * login/logout or a preference toggle, and reads are scoped to quote frames. A static local
 * invalidates the provider's content on a flip, which RECOMPOSES it — it does not recreate the
 * subtree, so `rememberSaveable` fold state survives either way.
 */
val LocalEgoQuotePseudo = staticCompositionLocalOf<String?> { null }

// #874 — opaque EgoPost/EgoQuote containers. They live here rather than in `Color.kt` for the same
// reason as `FlagPalette` and `CreatorHighlight`: these are optional feature surfaces, not semantic
// Material roles consumed app-wide, and the file that owns the resolution owns the values. Opaque
// on purpose — a raw alpha would composite differently over the card and over the full-width
// background, so the same highlight would not match between the two display modes.
private val EgoPostContainerLight = Color(0xFFE4EDFF)
private val EgoQuoteContainerLight = Color(0xFFEDE7FF)
private val EgoPostContainerDark = Color(0xFF16233A)
private val EgoQuoteContainerDark = Color(0xFF241C3D)
private val EgoPostContainerAmoled = Color(0xFF1B2C4A)
private val EgoQuoteContainerAmoled = Color(0xFF2D234D)

// The two highlights need to stay distinct from both a raised card and the full-width surface.
internal val EgoPostContainerMax = Color(0xFF30466A)
private val EgoQuoteContainerMax = Color(0xFF493E70)

private const val DARK_SURFACE_LUMINANCE = 0.5f

package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook

/** The dye of the seasonal look when one is on, else `null`. Resolved once by `RedfaceTheme`. */
internal val LocalSeasonalDye = staticCompositionLocalOf<SeasonalDye?> { null }

/** One dye per look and brightness, used by every bar so the screen never mixes several reds or blues. */
@Suppress("LongParameterList") // A dye is a plain list of colours.
internal enum class SeasonalDye(
    val look: SeasonalLook,
    val dark: Boolean,
    val bar: Color,
    val deep: Color,
    val shade: Color,
    /** Titles and icons on the bar, then its quieter lines. */
    val onBar: Color,
    val onBarSoft: Color,
    /** Post headers and category bands: the green of the trees, the pale blue of the night. */
    val band: Color,
    val onBand: Color,
    /** Vivid post headers, white on the same colour in light and dark. */
    val vividBand: Color,
    /** Header of the post the reader landed on: related to the others, but not mistaken for them. */
    val landed: Color,
    val onLanded: Color,
    /** Icons and accent strips of a band drawn on the page background. */
    val bandAccent: Color,
) {
    SWEATER_LIGHT(
        look = SeasonalLook.CHRISTMAS,
        dark = false,
        bar = Color(0xFFA81D26),
        deep = Color(0xFF8A151D),
        shade = Color(0xFF6E1118),
        onBar = Wool,
        onBarSoft = WoolSoft,
        band = Color(0xFFCBE6D2),
        onBand = Color(0xFF0E3A22),
        vividBand = VividFir,
        landed = Color(0xFFDDE8B0),
        onLanded = Color(0xFF2A3408),
        bandAccent = Color(0xFF1B6B3F),
    ),
    SWEATER_DARK(
        look = SeasonalLook.CHRISTMAS,
        dark = true,
        bar = Color(0xFF8E1821),
        deep = Color(0xFF74131A),
        shade = Color(0xFF560D13),
        onBar = Wool,
        onBarSoft = WoolSoft,
        band = Color(0xFF174A2E),
        onBand = Color(0xFFD9F2DF),
        vividBand = VividFir,
        landed = Color(0xFF44521F),
        onLanded = Color(0xFFEDF5CF),
        bandAccent = Color(0xFF8FD6A8),
    ),
    MIDNIGHT_LIGHT(
        look = SeasonalLook.NEW_YEAR,
        dark = false,
        bar = Color(0xFF132653),
        deep = Color(0xFF1D3872),
        shade = Color(0xFF0B1739),
        onBar = Ivory,
        onBarSoft = Champagne,
        band = Color(0xFFE0E9FB),
        onBand = Color(0xFF172F61),
        vividBand = VividMidnight,
        landed = Color(0xFFFFEBBD),
        onLanded = Color(0xFF523405),
        bandAccent = Color(0xFF264C97),
    ),
    MIDNIGHT_DARK(
        look = SeasonalLook.NEW_YEAR,
        dark = true,
        bar = Color(0xFF0C1937),
        deep = Color(0xFF152A56),
        shade = Color(0xFF060D20),
        onBar = Ivory,
        onBarSoft = Champagne,
        band = Color(0xFF203355),
        onBand = Color(0xFFDEEAFF),
        vividBand = VividMidnight,
        landed = Color(0xFF4B391D),
        onLanded = Color(0xFFFFE8AE),
        bandAccent = Color(0xFFFFDA90),
    ),
    ;

    companion object {
        fun of(look: SeasonalLook, dark: Boolean): SeasonalDye = entries.first { it.look == look && it.dark == dark }
    }
}

internal val Wool = Color(0xFFFFFFFF)
internal val WoolSoft = Color(0xFFF9D5D2)
internal val Ivory = Color(0xFFFFF7DD)
internal val Champagne = Color(0xFFFFDA90)
private val VividFir = Color(0xFF1B6B3F)
private val VividMidnight = Color(0xFF264C97)

/**
 * A generated red family turns brown on the neutral surfaces, so every chromatic role is dyed with the
 * look's own colours. Backgrounds and reading surfaces keep the tone the user chose.
 */
internal fun ColorScheme.dyed(dye: SeasonalDye): ColorScheme = when (dye) {
    SeasonalDye.SWEATER_LIGHT -> copy(
        primary = dye.bar,
        onPrimary = Wool,
        primaryContainer = Color(0xFFFFDAD6),
        onPrimaryContainer = dye.shade,
        secondary = dye.deep,
        onSecondary = Wool,
        secondaryContainer = Color(0xFFFFDAD6),
        onSecondaryContainer = dye.shade,
    )
    SeasonalDye.SWEATER_DARK -> copy(
        primary = Color(0xFFFFB4AB),
        onPrimary = dye.shade,
        primaryContainer = dye.bar,
        onPrimaryContainer = Wool,
        secondary = Color(0xFFF2B8B5),
        onSecondary = dye.shade,
        secondaryContainer = Color(0xFF4A1519),
        onSecondaryContainer = Color(0xFFFFDAD6),
    )
    SeasonalDye.MIDNIGHT_LIGHT -> copy(
        primary = dye.bandAccent,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFEBBF),
        onPrimaryContainer = Color(0xFF563800),
        secondary = dye.bandAccent,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFEBBF),
        onSecondaryContainer = Color(0xFF563800),
    )
    SeasonalDye.MIDNIGHT_DARK -> copy(
        primary = Champagne,
        onPrimary = dye.bar,
        primaryContainer = Color(0xFF52401D),
        onPrimaryContainer = Color(0xFFFFEBBF),
        secondary = Champagne,
        onSecondary = dye.bar,
        secondaryContainer = Color(0xFF52401D),
        onSecondaryContainer = Color(0xFFFFEBBF),
    )
}

/** A coherent scheme for what sits on the bar: title, icons, page pill, search field and menus. */
internal fun ColorScheme.onBar(dye: SeasonalDye): ColorScheme = copy(
    primary = dye.onBar,
    onPrimary = dye.shade,
    primaryContainer = dye.shade,
    onPrimaryContainer = dye.onBar,
    secondaryContainer = dye.shade,
    onSecondaryContainer = dye.onBar,
    background = dye.bar,
    onBackground = dye.onBar,
    surface = dye.bar,
    onSurface = dye.onBar,
    surfaceVariant = dye.deep,
    onSurfaceVariant = dye.onBarSoft,
    surfaceContainerLowest = dye.deep,
    surfaceContainerLow = dye.deep,
    surfaceContainer = dye.deep,
    surfaceContainerHigh = dye.shade,
    surfaceContainerHighest = dye.shade,
    outline = dye.onBarSoft,
    outlineVariant = dye.onBarSoft,
    error = dye.onBar,
    surfaceTint = Color.Transparent,
)

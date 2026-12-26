package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.graphics.Color

/** One dye per brightness, used by every bar so the screen never mixes several reds. */
@Suppress("LongParameterList") // A dye is a plain list of colours.
internal enum class SweaterYarn(
    val bar: Color,
    val deep: Color,
    val shade: Color,
    /** Post headers and category bands: the green of the trees. */
    val fir: Color,
    val onFir: Color,
    /** Header of the post the reader landed on: still green, but not the green of the others. */
    val moss: Color,
    val onMoss: Color,
    /** Icons and accent strips of a band drawn on the page background. */
    val firAccent: Color,
) {
    LIGHT(
        bar = Color(0xFFA81D26),
        deep = Color(0xFF8A151D),
        shade = Color(0xFF6E1118),
        fir = Color(0xFFCBE6D2),
        onFir = Color(0xFF0E3A22),
        moss = Color(0xFFDDE8B0),
        onMoss = Color(0xFF2A3408),
        firAccent = Color(0xFF1B6B3F),
    ),
    DARK(
        bar = Color(0xFF8E1821),
        deep = Color(0xFF74131A),
        shade = Color(0xFF560D13),
        fir = Color(0xFF174A2E),
        onFir = Color(0xFFD9F2DF),
        moss = Color(0xFF44521F),
        onMoss = Color(0xFFEDF5CF),
        firAccent = Color(0xFF8FD6A8),
    ),
}

/** Vivid post headers, the same green in light and dark. */
internal val VividFir = Color(0xFF1B6B3F)

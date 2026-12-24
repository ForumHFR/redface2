package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.graphics.Color

/** One dye per brightness, used by every bar so the screen never mixes several reds. */
internal enum class SweaterYarn(val bar: Color, val deep: Color, val shade: Color) {
    LIGHT(bar = Color(0xFFA81D26), deep = Color(0xFF8A151D), shade = Color(0xFF6E1118)),
    DARK(bar = Color(0xFF8E1821), deep = Color(0xFF74131A), shade = Color(0xFF560D13)),
}

package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.viewer.LocalViewerBarsIntent

/** Whether the seasonal « pull moche » look is on right now. Resolved once by `RedfaceTheme`. */
internal val LocalChristmasSweater = staticCompositionLocalOf { false }

/** For a screen that must adapt its layering to the opaque seasonal bar. */
@Composable
@ReadOnlyComposable
fun isChristmasSweaterOn(): Boolean = LocalChristmasSweater.current

/** Background of a floating top bar: the knitted band in season, else the screen's own [brush]. */
@Composable
@ReadOnlyComposable
fun Modifier.topBarBackground(brush: Brush): Modifier =
    if (LocalChristmasSweater.current) christmasSweater() else background(brush)

const val CHRISTMAS_SWEATER_HEM_TAG = "christmas_sweater_hem"
const val CHRISTMAS_STATUS_BAR_TAG = "christmas_status_bar"

private val SweaterRed = Color(0xFFA81D26)
private val SweaterRedDeep = Color(0xFF8A151D)
private val SweaterRedDark = Color(0xFF6E1118)
private val SweaterAccentDark = Color(0xFFFF8A80)
private val SweaterWool = Color(0xFFFFFFFF)
private val SweaterWoolSoft = Color(0xFFF9D5D2)

private val TreeMotif = listOf(
    "....1....",
    "...111...",
    "..11111..",
    "...111...",
    "..11111..",
    ".1111111.",
    "....1....",
)
private val FlakeMotif = listOf(
    "1...1...1",
    ".1..1..1.",
    "..1.1.1..",
    "111111111",
    "..1.1.1..",
    ".1..1..1.",
    "1...1...1",
)

private const val MOTIF_COLUMNS = 9
private const val MOTIF_STRIDE = 12
private const val STITCH_FILL = 0.86f
private val MotifStitch = 4.dp
private val HemStitch = 3.dp
private const val HEM_ROWS = 3
private val HemHeight = HemStitch * HEM_ROWS

/** Flat, static knitting: no animation, one cached path per wool colour. */
private fun Modifier.christmasSweater(): Modifier = drawWithCache {
    val stitch = MotifStitch.toPx()
    val knit = Size(stitch * STITCH_FILL, stitch * STITCH_FILL)
    val trees = Path()
    val flakes = Path()
    // Anchored to the bottom: the status bar above the band stays plain, so its icons stay readable.
    val top = size.height - stitch * (TreeMotif.size + 2)
    val count = (size.width / (stitch * MOTIF_STRIDE)).toInt()
    val inset = (size.width - count * stitch * MOTIF_STRIDE + stitch * (MOTIF_STRIDE - MOTIF_COLUMNS)) / 2
    repeat(count) { index ->
        val motif = if (index % 2 == 0) TreeMotif else FlakeMotif
        val target = if (index % 2 == 0) trees else flakes
        val left = inset + index * stitch * MOTIF_STRIDE
        motif.forEachIndexed { row, line ->
            line.forEachIndexed { column, mark ->
                if (mark == '1') {
                    target.addRect(Rect(Offset(left + column * stitch, top + row * stitch), knit))
                }
            }
        }
    }
    onDrawBehind {
        drawRect(SweaterRed)
        drawPath(trees, SweaterWool)
        drawPath(flakes, SweaterWoolSoft)
    }
}

/** Two offset rows of white stitches closing a plain red bar. */
@Composable
private fun ChristmasSweaterHem() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(HemHeight)
            .testTag(CHRISTMAS_SWEATER_HEM_TAG)
            .drawBehind {
                drawRect(SweaterRed)
                val stitch = HemStitch.toPx()
                val knit = Size(stitch * STITCH_FILL, stitch * STITCH_FILL)
                val columns = (size.width / stitch).toInt()
                for (column in 0..columns) {
                    drawRect(SweaterWool, Offset(column * stitch, (column % 2) * stitch), knit)
                }
            },
    )
}

/**
 * Wraps a screen's top app bar. Off, it is the bar itself. On, the bar is composed under a coherent
 * red scheme, so its title, icons, page pill and menus stay readable without any per-colour override.
 */
@Composable
fun ChristmasTopBar(content: @Composable () -> Unit) {
    if (!LocalChristmasSweater.current) {
        content()
        return
    }
    Column {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.onSweater(),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content,
        )
        ChristmasSweaterHem()
    }
}

/** The generated red family turns brown on the neutral surfaces; the sweater wants its wool red. */
internal fun ColorScheme.withSweaterAccent(darkTheme: Boolean): ColorScheme = if (darkTheme) {
    copy(primary = SweaterAccentDark, onPrimary = SweaterRedDark)
} else {
    copy(primary = SweaterRed, onPrimary = SweaterWool)
}

private fun ColorScheme.onSweater(): ColorScheme = copy(
    primary = SweaterWool,
    onPrimary = SweaterRedDark,
    primaryContainer = SweaterRedDark,
    onPrimaryContainer = SweaterWool,
    secondaryContainer = SweaterRedDark,
    onSecondaryContainer = SweaterWool,
    background = SweaterRed,
    onBackground = SweaterWool,
    surface = SweaterRed,
    onSurface = SweaterWool,
    surfaceVariant = SweaterRedDeep,
    onSurfaceVariant = SweaterWoolSoft,
    surfaceContainerLowest = SweaterRedDeep,
    surfaceContainerLow = SweaterRedDeep,
    surfaceContainer = SweaterRedDeep,
    surfaceContainerHigh = SweaterRedDark,
    surfaceContainerHighest = SweaterRedDark,
    outline = SweaterWoolSoft,
    outlineVariant = SweaterWoolSoft,
    error = SweaterWool,
    surfaceTint = Color.Transparent,
)

/**
 * Paints the status bar red over EVERY screen, including those without a top app bar, because the
 * window has a single icon contrast for all of them (light icons, see `SystemBarsOwnerEffect`). The
 * fullscreen image viewer keeps its own black backdrop.
 */
@Composable
fun ChristmasStatusBar(viewerRouteActive: Boolean, modifier: Modifier = Modifier) {
    if (!LocalChristmasSweater.current || viewerRouteActive || LocalViewerBarsIntent.current.active) return
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .background(SweaterRed)
            .testTag(CHRISTMAS_STATUS_BAR_TAG),
    )
}

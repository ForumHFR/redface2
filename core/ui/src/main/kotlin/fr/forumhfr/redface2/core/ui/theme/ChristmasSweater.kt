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

/** The seasonal « pull moche » look when it is on, else `null`. Resolved once by `RedfaceTheme`. */
internal val LocalChristmasSweater = staticCompositionLocalOf<SweaterYarn?> { null }

/** For a screen that must adapt its layering to the opaque seasonal bar. */
@Composable
@ReadOnlyComposable
fun isChristmasSweaterOn(): Boolean = LocalChristmasSweater.current != null

/**
 * Background of a floating top bar: plain wool in season, else the screen's own [brush]. [alpha] is read
 * while drawing, so animating it redraws the bar without recomposing its content.
 */
@Composable
@ReadOnlyComposable
fun Modifier.topBarBackground(brush: Brush, alpha: () -> Float = { 1f }): Modifier =
    LocalChristmasSweater.current?.let { yarn -> background(yarn.bar) }
        ?: drawBehind { drawRect(brush, alpha = alpha()) }

const val CHRISTMAS_SWEATER_BAND_TAG = "christmas_sweater_band"
const val CHRISTMAS_STATUS_BAR_TAG = "christmas_status_bar"

private val Wool = Color(0xFFFFFFFF)
private val WoolSoft = Color(0xFFF9D5D2)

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

// One stitched row, a gap, the motifs, a gap, one stitched row.
private const val MOTIF_TOP_ROW = 2
private const val LAST_ROW = 10
private const val BAND_ROWS = 11
private val Stitch = 2.dp
private val BandHeight = Stitch * BAND_ROWS

/**
 * The knitted band closing a red top bar. Nothing is ever laid over it, so no motif is cut. Flat and
 * static: two cached paths, no animation. Draws nothing when the look is off.
 */
@Composable
fun ChristmasSweaterBand() {
    val yarn = LocalChristmasSweater.current ?: return
    Box(
        Modifier
            .fillMaxWidth()
            .height(BandHeight)
            .testTag(CHRISTMAS_SWEATER_BAND_TAG)
            .drawWithCache {
                val white = Path()
                val soft = Path()
                val stitch = Stitch.toPx()
                val columns = (size.width / stitch).toInt()
                for (column in 0 until columns step 2) {
                    white.addStitch(column, 0, stitch)
                    white.addStitch(column, LAST_ROW, stitch)
                }
                val motifs = (columns + MOTIF_STRIDE - MOTIF_COLUMNS) / MOTIF_STRIDE
                val inset = (columns - (motifs * MOTIF_STRIDE - (MOTIF_STRIDE - MOTIF_COLUMNS))) / 2
                repeat(motifs) { index ->
                    val tree = index % 2 == 0
                    (if (tree) white else soft).addMotif(
                        motif = if (tree) TreeMotif else FlakeMotif,
                        column = inset + index * MOTIF_STRIDE,
                        stitch = stitch,
                    )
                }
                onDrawBehind {
                    drawRect(yarn.bar)
                    drawPath(white, Wool)
                    drawPath(soft, WoolSoft)
                }
            },
    )
}

private fun Path.addMotif(motif: List<String>, column: Int, stitch: Float) {
    motif.forEachIndexed { row, line ->
        line.forEachIndexed { offset, mark ->
            if (mark == '1') addStitch(column + offset, MOTIF_TOP_ROW + row, stitch)
        }
    }
}

private fun Path.addStitch(column: Int, row: Int, stitch: Float) {
    val side = stitch * STITCH_FILL
    addRect(Rect(Offset(column * stitch, row * stitch), Size(side, side)))
}

/**
 * Wraps a screen's top app bar. Off, it is the bar itself. On, the bar is composed under a coherent
 * red scheme, so its title, icons, page pill and menus stay readable without any per-colour override.
 */
@Composable
fun ChristmasTopBar(content: @Composable () -> Unit) {
    val yarn = LocalChristmasSweater.current
    if (yarn == null) {
        content()
        return
    }
    Column {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.onSweater(yarn),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content,
        )
        ChristmasSweaterBand()
    }
}

/**
 * The generated red family turns brown on the neutral surfaces, so every chromatic role is dyed with
 * the bar's own wool. Backgrounds and reading surfaces keep the tone the user chose.
 */
internal fun ColorScheme.dyed(yarn: SweaterYarn): ColorScheme = when (yarn) {
    SweaterYarn.LIGHT -> copy(
        primary = yarn.bar,
        onPrimary = Wool,
        primaryContainer = Color(0xFFFFDAD6),
        onPrimaryContainer = yarn.shade,
        secondary = yarn.deep,
        onSecondary = Wool,
        secondaryContainer = Color(0xFFFFDAD6),
        onSecondaryContainer = yarn.shade,
    )
    SweaterYarn.DARK -> copy(
        primary = Color(0xFFFFB4AB),
        onPrimary = yarn.shade,
        primaryContainer = yarn.bar,
        onPrimaryContainer = Wool,
        secondary = Color(0xFFF2B8B5),
        onSecondary = yarn.shade,
        secondaryContainer = Color(0xFF4A1519),
        onSecondaryContainer = Color(0xFFFFDAD6),
    )
}

/** Turns the accents of a category band fir green in season; off, it is [content] itself. */
@Composable
fun ChristmasFirBand(content: @Composable () -> Unit) {
    val yarn = LocalChristmasSweater.current
    if (yarn == null) {
        content()
        return
    }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = yarn.firAccent,
            secondaryContainer = yarn.fir,
            onSecondaryContainer = yarn.onFir,
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}

private fun ColorScheme.onSweater(yarn: SweaterYarn): ColorScheme = copy(
    primary = Wool,
    onPrimary = yarn.shade,
    primaryContainer = yarn.shade,
    onPrimaryContainer = Wool,
    secondaryContainer = yarn.shade,
    onSecondaryContainer = Wool,
    background = yarn.bar,
    onBackground = Wool,
    surface = yarn.bar,
    onSurface = Wool,
    surfaceVariant = yarn.deep,
    onSurfaceVariant = WoolSoft,
    surfaceContainerLowest = yarn.deep,
    surfaceContainerLow = yarn.deep,
    surfaceContainer = yarn.deep,
    surfaceContainerHigh = yarn.shade,
    surfaceContainerHighest = yarn.shade,
    outline = WoolSoft,
    outlineVariant = WoolSoft,
    error = Wool,
    surfaceTint = Color.Transparent,
)

/**
 * Paints the status bar red over EVERY screen, including those without a top app bar, because the
 * window has a single icon contrast for all of them (light icons, see `SystemBarsOwnerEffect`). The
 * fullscreen image viewer keeps its own black backdrop.
 */
@Composable
fun ChristmasStatusBar(viewerRouteActive: Boolean, modifier: Modifier = Modifier) {
    val yarn = LocalChristmasSweater.current
    if (yarn == null || viewerRouteActive || LocalViewerBarsIntent.current.active) return
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .background(yarn.bar)
            .testTag(CHRISTMAS_STATUS_BAR_TAG),
    )
}

package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp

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

/** The motifs, their two stitched rows and the gaps between them. */
internal val SweaterBandHeight = Stitch * BAND_ROWS

/**
 * The knitted band closing a red top bar. Nothing is ever laid over it, so no motif is cut. Flat and
 * static: two cached paths, no animation.
 */
internal fun Modifier.sweaterBand(dye: SeasonalDye): Modifier = drawWithCache {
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
        drawRect(dye.bar)
        drawPath(white, Wool)
        drawPath(soft, WoolSoft)
    }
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

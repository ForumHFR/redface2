package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WAVE_SECONDS = 2.1f
private const val RAIN_SECONDS = 4.4f

/**
 * The twelve strokes of midnight below the bar: each sends a wave from the clock, in big pixels on the left
 * and as a fine line on the right, finer at every stroke. Then gold rains over the screen.
 */
internal fun DrawScope.drawTwelveStrokes(seconds: Float, top: Float, dark: Boolean) {
    val t = scoreTime(seconds)
    if (t < FIRST_STROKE) return
    scale(density, Offset.Zero) {
        val stage = StrokesArea(size.width / density, size.height / density, top / density + RESTING_BAR)
        if (stage.unit < SMALLEST_UNIT) return@scale
        val tones = if (dark) NightTones else DayTones
        clipRect(0f, stage.top, stage.width, stage.height) {
            for (k in 0 until STROKES) drawWave(stage, k, (t - strokeAt(k)) / WAVE_SECONDS, tones[k % 2])
            tones.forEachIndexed { tone, color -> drawRain(stage, t - LAST_ECHO, tone, color) }
        }
    }
}

/** In dp, below a bar at rest that ends at [top]. */
private class StrokesArea(val width: Float, val height: Float, val top: Float) {
    val room = height - top
    val unit = min(width / 360, room / 500)
    val clock = Offset(width / 2, top - CLOCK_CENTRE)
}

private fun DrawScope.drawWave(area: StrokesArea, stroke: Int, progress: Float, color: Color) {
    if (progress <= 0 || progress >= 1) return
    val radius = 20 + progress.pow(0.8f) * area.room * 0.86f
    val alpha = 0.75f * min(1f, progress * 6) * (1 - progress).pow(1.2f)
    val pixel = (9 - 7f * stroke / (STROKES - 1)) * area.unit
    val step = pixel * 2.2f / radius
    fill(color, alpha) {
        generateSequence(step / 2) { it + step }.takeWhile { it < PI / 2 }.map { angle ->
            (sin(angle) * radius / pixel).roundToInt() to (cos(angle) * radius / pixel).roundToInt()
        }.distinct().forEach { (column, row) ->
            val x = area.clock.x - (column + 0.5f) * pixel
            box(x, area.clock.y + (row - 0.5f) * pixel, pixel * 0.86f, pixel * 0.86f)
        }
    }
    line(color, width = (if (stroke == STROKES - 1) 2.2f else 1.5f) * area.unit, alpha = alpha) {
        addArc(Rect(area.clock, radius), 0f, 90f)
    }
}

/** One drop: where its head is and how long its trail. */
private class Drop(val x: Float, val y: Float, val trail: Float)

/** Gold drops, a blue one out of four, in three showers that spread from the clock to the edges. */
private fun DrawScope.drawRain(area: StrokesArea, seconds: Float, tone: Int, color: Color) {
    val fade = 1 - smooth((seconds - RAIN_SECONDS) / 1.2f)
    if (seconds <= -RAIN_LEAD || fade <= 0) return
    val columns = (area.width / 22).roundToInt() * 2
    val drops = (0 until columns).filter { (it % 4 == 3) == (tone == 1) }.flatMap { column ->
        (0 until SHOWERS).mapNotNull { shower -> area.dropAt(column, columns, shower, seconds + RAIN_LEAD) }
    }
    val (pixels, lines) = drops.partition { it.x < area.clock.x }
    for (head in listOf(false, true)) {
        val alpha = fade * if (head) 0.8f else 0.4f
        val stroke = Stroke((if (head) 1.7f else 1f) * area.unit, cap = StrokeCap.Round)
        val dots = Path().apply { pixels.forEach { squares(it, area, head) } }
        drawPath(dots, color, alpha)
        drawPath(dots, color, alpha, stroke)
        val threads = Path().apply {
            lines.forEach {
                moveTo(it.x, it.y - it.trail * if (head) 0.45f else 1f)
                lineTo(it.x, it.y)
            }
        }
        drawPath(threads, color, alpha, stroke)
    }
    fill(color, alpha = fade * 0.95f) {
        lines.forEachIndexed { i, drop -> star(drop.x, drop.y, (if (i % 3 != 0) 3.6f else 5.6f) * area.unit) }
    }
}

private const val SHOWERS = 3
private const val RAIN_LEAD = 0.1f

private fun StrokesArea.dropAt(column: Int, columns: Int, shower: Int, seconds: Float): Drop? {
    val x = (column + 0.5f) * width / columns
    val away = abs(x - clock.x) / clock.x
    val age = (seconds - away * 0.7f - scatter(column * 3.3 + shower) * 0.9f - shower * 1.25f) / 2.1f
    // The pixel side is sparser: every other column rains only once.
    val skipped = x < clock.x && column % 2 == 1 && shower != 1
    if (age <= 0 || age >= 1.25f || skipped) return null
    val length = (70 + 70 * scatter(column * 2.2 + shower)) * unit
    val y = top + (room + length) * (age * 0.55f + age * age * 0.35f)
    return Drop(x, y, trail = length * min(1f, age * 4))
}

/** A dotted trail behind a small cross. */
private fun Path.squares(drop: Drop, area: StrokesArea, head: Boolean) {
    val pixel = (3 + 2 * (1 - drop.x / area.clock.x)) * area.unit
    val x = (drop.x / pixel).roundToInt() * pixel
    val row = (drop.y / pixel).roundToInt()
    val side = pixel * 0.84f
    if (head) {
        box(x, row * pixel, side, side)
        box(x - pixel, (row - 1) * pixel, pixel * 2.84f, side)
        return
    }
    var k = 0
    while (k * pixel * 2 < drop.trail * 0.8f) {
        box(x, (row - 2 - k * 2) * pixel, side, side)
        k++
    }
}

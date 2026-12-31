package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

internal const val FIREWORKS_SECONDS = 5f

private const val TURN = 2 * PI.toFloat()
private const val FADE_SECONDS = 0.7f

/** Gold then blue, dark enough to be seen on a light page. */
internal val DayTones = listOf(Color(0xFFA86600), Color(0xFF2450A4))
internal val NightTones = listOf(Color(0xFFFFD575), Color(0xFF8DC5FF))

/**
 * One firework. [x] and [y] are fractions of the room below the bar, [radius] and [pixel] are in dp on a
 * phone; a [pixel] of 0 means fine lines. [blueFirst] swaps the tones, [mixed] alternates them.
 */
@Suppress("LongParameterList") // A plain description, always written with named arguments.
private class Burst(
    val start: Float,
    val x: Float,
    val y: Float,
    val radius: Float,
    val branches: Int,
    val short: Float,
    val life: Float,
    val trail: Float,
    val fall: Float,
    val pixel: Float = 0f,
    val mixed: Boolean = false,
    val blueFirst: Boolean = false,
    val crossed: Boolean = false,
    val sparkle: Float = 1f,
) {
    fun tone(branch: Int): Int {
        val first = if (blueFirst) 1 else 0
        return if (!mixed || branch % 2 == 0) first else 1 - first
    }
}

/** The same firework four times, each one higher, wider and finer than the last. */
private val Rising = listOf(
    Burst(0.22f, 0.25f, 0.735f, 60f, branches = 8, short = 1f, life = 1.3f, trail = 0.24f, fall = 0.3f, pixel = 9.5f),
    Burst(
        0.98f, 0.74f, 0.545f, 78f,
        branches = 16, short = 0.6f, life = 1.35f, trail = 0.34f, fall = 0.28f, pixel = 5.5f,
    ),
    Burst(
        1.74f, 0.27f, 0.365f, 96f,
        branches = 20, short = 0.72f, life = 1.35f, trail = 0.38f, fall = 0.26f, pixel = 2.9f,
        mixed = true, crossed = true,
    ),
    Burst(
        2.55f, 0.5f, 0.29f, 158f,
        branches = 32, short = 0.8f, life = 2.6f, trail = 1.25f, fall = 0.11f, sparkle = 1.15f,
    ),
)

/** The finale: a blue heart in the large one, then two companions. */
private val Finale = listOf(
    Burst(
        2.8f, 0.5f, 0.29f, 84f,
        branches = 14, short = 0.7f, life = 2.3f, trail = 0.8f, fall = 0.16f, blueFirst = true, sparkle = 0.9f,
    ),
    Burst(
        3.05f, 0.2f, 0.68f, 66f,
        branches = 18, short = 0.66f, life = 2f, trail = 0.75f, fall = 0.2f,
        mixed = true, blueFirst = true, sparkle = 0.85f,
    ),
    Burst(
        3.3f, 0.8f, 0.62f, 72f,
        branches = 18, short = 0.66f, life = 2f, trail = 0.75f, fall = 0.2f, mixed = true, sparkle = 0.85f,
    ),
)

/** The definitions the fireworks go through, one per rising burst. */
private val Definitions = listOf("320x200", "640x480", "1024x768", "3840x2160")

private fun fadeAt(seconds: Float) = unit(min(seconds, FIREWORKS_SECONDS - seconds) / FADE_SECONDS)

/** Symmetric rounding: a burst made of pixels stays square around its centre. */
private fun snap(v: Float): Int = (sign(v) * floor(abs(v) + 0.5f)).toInt()

/** Draws the show at [seconds] over the screen, below a bar resting under a [top] pixels tall status bar. */
internal fun DrawScope.drawFireworks(seconds: Float, top: Float, dark: Boolean) {
    val fade = fadeAt(seconds)
    if (fade <= 0f) return
    scale(density, Offset.Zero) {
        val width = size.width / density
        val height = size.height / density
        val bar = top / density + RESTING_BAR
        val sky = ShowSky(width, height, bar, fade, if (dark) NightTones else DayTones)
        if (sky.unit < SMALLEST_UNIT) return@scale
        Rising.forEachIndexed { i, burst ->
            val from = if (i > 0) sky.centre(Rising[i - 1]) else Offset(0.42f * width, height)
            drawSpark(sky, from, burst, (seconds - burst.start + SPARK_SECONDS) / SPARK_SECONDS)
            drawBurst(sky, burst, seconds - burst.start)
        }
        Finale.forEach { drawBurst(sky, it, seconds - it.start) }
    }
}

/** The top app bar and the row of the city below it. */
internal const val RESTING_BAR = 86f
/** Below fifty dp or so under the bar, there is no room for a show. */
internal const val SMALLEST_UNIT = 0.1f
private const val SPARK_SECONDS = 0.5f

private class ShowSky(val width: Float, val height: Float, val bar: Float, val fade: Float, val tones: List<Color>) {
    /** Sizes are drawn for a 360 dp phone and follow the smaller side. */
    val unit = min(width / 360, (height - bar) / 500)

    fun centre(burst: Burst) = Offset(burst.x * width, bar + burst.y * (height - bar))
}

/** One branch, from its burst's centre: where it goes and how much it falls. */
private class Branch(val reach: Offset, val fall: Float, val tone: Int)

private fun DrawScope.drawBurst(sky: ShowSky, burst: Burst, age: Float) {
    if (age <= 0 || age >= burst.life) return
    val alpha = sky.fade * min(1f, age * 7) * smooth((burst.life - age) / (burst.life * 0.42f))
    val radius = burst.radius * sky.unit
    val centre = sky.centre(burst)
    val fine = burst.pixel == 0f
    val branches = List(burst.branches) { i ->
        val angle = i * TURN / burst.branches
        val irregular = if (fine) 1 + 0.05f * sin(i * 17 + centre.x) else 1f
        val reach = radius * (if (i % 2 == 1) burst.short else 1f) * irregular
        val fall = burst.fall * radius * if (fine) 1 + 0.18f * cos(i * 13f) else 1f
        Branch(Offset(sin(angle), -cos(angle)) * reach, fall, burst.tone(i))
    }
    val lag = if (fine) 0.1f + 0.8f * age else 0.02f + 0.45f * age
    val tail = max(0f, age - min(burst.trail, lag))
    translate(centre.x, centre.y) {
        if (fine) {
            drawFine(sky, burst, branches, tail..age, alpha)
        } else {
            drawPixels(sky, burst, branches, tail..age, alpha)
        }
    }
}

// Fine lines.

private class Stroke3(val from: Float, val width: Float, val alpha: Float)

/** Tapered: the whole branch, then its last parts, heavier and heavier. */
private val Tapers = listOf(Stroke3(0f, 1f, 0.42f), Stroke3(0.45f, 1.5f, 0.5f), Stroke3(0.75f, 2.1f, 0.75f))

private fun DrawScope.drawFine(
    sky: ShowSky,
    burst: Burst,
    branches: List<Branch>,
    span: ClosedFloatingPointRange<Float>,
    alpha: Float,
) {
    val speed = if (burst.radius > 120) 2.6f else 3.1f
    fun Branch.at(time: Float): Offset {
        val spread = 1.06f * (1 - exp(-speed * time))
        return Offset(reach.x * spread, reach.y * spread + fall * time * time)
    }
    val age = span.endInclusive
    branches.groupBy { it.tone }.forEach { (tone, group) ->
        val color = sky.tones[tone]
        Tapers.forEach { taper ->
            val from = span.start + (age - span.start) * taper.from
            val lines = Path()
            group.forEach { lines.arc(it.at(from), it.at((from + age) / 2), it.at(age)) }
            drawPath(lines, color, alpha * taper.alpha, Stroke(taper.width * sky.unit, cap = StrokeCap.Round))
        }
        val stars = Path()
        group.forEachIndexed { i, branch ->
            val tip = branch.at(age)
            stars.star(tip.x, tip.y, (if (i % 3 != 0) 3.4f else 5.4f) * sky.unit * burst.sparkle)
        }
        drawPath(stars, color, alpha)
    }
}

/** A parabola through three points. */
private fun Path.arc(from: Offset, middle: Offset, to: Offset) {
    moveTo(from.x, from.y)
    quadraticTo(2 * middle.x - (from.x + to.x) / 2, 2 * middle.y - (from.y + to.y) / 2, to.x, to.y)
}

// Pixels.

private typealias Cell = Pair<Int, Int>

private val CrossCells = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

private fun DrawScope.drawPixels(
    sky: ShowSky,
    burst: Burst,
    branches: List<Branch>,
    span: ClosedFloatingPointRange<Float>,
    alpha: Float,
) {
    val pixel = burst.pixel * sky.unit
    val age = span.endInclusive
    // Big pixels: the whole branch falls cell by cell and stays straight. The curve comes with the definition.
    fun Branch.cell(time: Float): Cell {
        val spread = 1.06f * (1 - exp(-3.8f * time))
        val row = if (burst.pixel > 4) {
            snap(reach.y * spread / pixel) + snap(fall * age * age / pixel)
        } else {
            snap((reach.y * spread + fall * time * time) / pixel)
        }
        return snap(reach.x * spread / pixel) to row
    }
    // The first colour to reach a cell keeps it, heads before trails.
    val cells = LinkedHashMap<Cell, Int>()
    branches.forEachIndexed { i, branch ->
        val head = branch.cell(age)
        cells.putIfAbsent(head, branch.tone)
        if (burst.crossed && i % 2 == 0) {
            CrossCells.forEach { cells.putIfAbsent(head.first + it.first to head.second + it.second, branch.tone) }
        }
    }
    val steps = ceil(burst.radius / burst.pixel * 1.5f).toInt()
    branches.forEach { branch ->
        for (k in steps downTo 0) {
            cells.putIfAbsent(branch.cell(span.start + (age - span.start) * k / steps), branch.tone)
        }
    }
    cells.entries.groupBy({ it.value }, { it.key }).forEach { (tone, group) ->
        drawCells(group, pixel, sky.tones[tone], alpha)
    }
}

/** The bigger the pixel, the more it is a mere outline: the page stays readable through it. */
private fun DrawScope.drawCells(cells: Collection<Cell>, pixel: Float, color: Color, alpha: Float) {
    val coarse = unit((pixel - 2.5f) / 6)
    val squares = Path()
    cells.forEach { (column, row) ->
        val corner = Offset((column - 0.44f) * pixel, (row - 0.44f) * pixel)
        squares.addRect(Rect(corner, Size(pixel * 0.88f, pixel * 0.88f)))
    }
    drawPath(squares, color, alpha * (0.9f - 0.72f * unit(coarse * 1.5f)))
    if (coarse > 0.2f) drawPath(squares, color, alpha, Stroke(1.2f, join = StrokeJoin.Round))
}

// Spark.

/** Rises from the heart of the previous burst to the next one, drawn at the definition of the latter. */
private fun DrawScope.drawSpark(sky: ShowSky, from: Offset, target: Burst, progress: Float) {
    if (progress <= 0 || progress >= 1) return
    val to = sky.centre(target)
    fun at(time: Float): Offset {
        val u = unit(time)
        return Offset(from.x + (to.x - from.x) * u, from.y + (to.y - from.y) * (1 - (1 - u).pow(1.8f)))
    }
    val alpha = sky.fade * min(1f, progress * 5)
    val color = sky.tones[0]
    val pixel = target.pixel * sky.unit
    if (pixel > 0) {
        val cells = (0..24).map { k -> (at(progress - k / 24f * 0.34f) - to) / pixel }.map { snap(it.x) to snap(it.y) }
        translate(to.x, to.y) { drawCells(cells.distinct(), pixel, color, alpha) }
        return
    }
    for (taper in listOf(Stroke3(0.42f, 1f, 0.45f), Stroke3(0.2f, 1.8f, 0.8f))) {
        val line = Path()
        for (k in 0..8) {
            val point = at(progress - taper.from + taper.from * k / 8)
            if (k == 0) line.moveTo(point.x, point.y) else line.lineTo(point.x, point.y)
        }
        drawPath(line, color, alpha * taper.alpha, Stroke(taper.width * sky.unit, cap = StrokeCap.Round))
    }
    drawPath(Path().apply { at(progress).let { star(it.x, it.y, 6 * sky.unit) } }, color, alpha)
}

// Definition.

/** Digits on 3 x 5 cells, one row per number (4, 2, 1 from left to right); the last one is the « x ». */
private val Digits = listOf(
    listOf(7, 5, 5, 5, 7), listOf(2, 6, 2, 2, 7), listOf(7, 1, 7, 4, 7), listOf(7, 1, 7, 1, 7),
    listOf(5, 5, 7, 1, 1), listOf(7, 4, 7, 1, 7), listOf(7, 4, 7, 5, 7), listOf(7, 1, 1, 2, 2),
    listOf(7, 5, 7, 5, 7), listOf(7, 5, 7, 1, 7), listOf(0, 5, 2, 5, 0),
)
private const val DIGIT_CELL = 2f
private const val PLATE_CENTRE = 0.77f
private const val PLATE_TOP = 21f
private const val PLATE_HEIGHT = 20f

/** The current definition, on a small plate to the right of the clock, never two at once. */
internal fun DrawScope.drawDefinition(seconds: Float, dye: SeasonalDye, left: Float, width: Float) {
    Definitions.forEachIndexed { i, text ->
        val appears = if (i > 0) smooth((seconds - Rising[i].start + 0.1f) / 0.2f) else 1f
        val leaves = if (i < Definitions.lastIndex) smooth((seconds - Rising[i + 1].start + 0.2f) / 0.15f) else 0f
        val alpha = fadeAt(seconds) * appears * (1 - leaves)
        if (alpha > 0) {
            translate(left + width * PLATE_CENTRE, size.height - PLATE_TOP.dp.toPx()) {
                scale(density, Offset.Zero) { drawPlate(text, dye, alpha) }
            }
        }
    }
}

private fun DrawScope.drawPlate(text: String, dye: SeasonalDye, alpha: Float) {
    val length = text.length * 4 * DIGIT_CELL - DIGIT_CELL
    val corner = Offset(-length / 2 - 7, 0f)
    drawRect(dye.bar, corner, Size(length + 14, PLATE_HEIGHT), alpha)
    drawRect(
        color = dye.onBarSoft,
        topLeft = corner + Offset(0.5f, 0.5f),
        size = Size(length + 13, PLATE_HEIGHT - 1),
        alpha = alpha,
        style = Stroke(1f),
    )
    val digits = Path()
    text.forEachIndexed { i, char ->
        Digits[if (char == 'x') Digits.lastIndex else char.digitToInt()].forEachIndexed { row, bits ->
            for (column in 0 until 3) if (bits and (4 shr column) != 0) {
                val cell = Offset(-length / 2 + (i * 4 + column) * DIGIT_CELL, 5 + row * DIGIT_CELL)
                digits.addRect(Rect(cell, Size(DIGIT_CELL, DIGIT_CELL)))
            }
        }
    }
    drawPath(digits, dye.onBar, alpha)
}

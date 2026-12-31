package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Seconds the city takes to light up when the app is opened. */
internal const val LIGHTING_SECONDS = 9.4f

/** Seconds of the twelve strokes, counted from [MIDNIGHT_LEAD_SECONDS] before midnight. */
internal const val MIDNIGHT_SECONDS = 11.4f
internal const val MIDNIGHT_LEAD_SECONDS = 1f

/** What the city is doing. */
internal enum class CityScene {
    /** Lit and motionless: in an editor, or when the system removes animations. */
    STILL,

    /** Goes out, then lights up from the clock to the edges. */
    LIGHTING,

    /** Lit; windows go out, others come on, and now and then a new firework opens in the sky. */
    LIVING,

    /** Goes out, then one twelfth lights up at each stroke of midnight. */
    MIDNIGHT,
}

/**
 * The lights of the city at one instant, all from 0 to 1. The front row is gold up to [gold], a share of
 * the half width measured from the clock; [oldGold] is what is left of the gold it had before going out.
 * [ring] is the halo of a stroke; [bursts] the age of the fireworks in the sky, where [OPEN_BURST] is the
 * one of the still picture.
 */
@Suppress("LongParameterList") // A plain list of levels.
internal class CityLights(
    val gold: Float,
    val oldGold: Float = 0f,
    val rays: Float = 1f,
    val walls: Float = 0f,
    val ring: Float? = null,
    val bursts: List<Pair<SkyBurst, Float>>,
    val window: (CityWindow) -> Float,
)

/** A city living for [seconds]. It was [awake] at once after a show, and wakes up from the still picture. */
internal data class CityLife(val seconds: Float, val awake: Boolean)

/**
 * The lights of [scene] after [seconds], or `null` when the still picture says it all. [before] is the life
 * the scene took over from, `null` for the still picture: no light may jump at that instant.
 */
internal fun MidnightCity.lightsAt(scene: CityScene, seconds: Float, before: CityLife? = null): CityLights? =
    when (scene) {
        CityScene.STILL -> null
        CityScene.LIGHTING -> lighting(seconds, lightsBefore(before))
        CityScene.LIVING -> living(CityLife(seconds, awake = before != null))
        CityScene.MIDNIGHT -> midnight(seconds, lightsBefore(before))
    }

private fun MidnightCity.lightsBefore(life: CityLife?): CityLights =
    if (life != null) {
        living(life)
    } else {
        // Far away, the still picture has lit façades instead of windows.
        CityLights(1f, walls = 1f, bursts = bursts.map { it to OPEN_BURST }) { if (it.front && it.lit) 1f else 0f }
    }

/** The lit picture is already on screen when this starts: it goes out first, instead of vanishing. */
private const val DIM_SECONDS = 0.4f

private fun MidnightCity.lighting(seconds: Float, before: CityLights): CityLights {
    val t = seconds - DIM_SECONDS
    val old = 1 - smooth(seconds / DIM_SECONDS)
    return CityLights(
        gold = smooth(t / 6) * FULL_WIDTH,
        oldGold = old,
        rays = max(old, smooth((t - 1) / 4)),
        walls = old * before.walls,
        bursts = if (t < 0) {
            before.dyingBursts(1 - old)
        } else {
            bursts.mapIndexed { i, burst -> burst to OPEN_BURST * smooth((t - 5.6f - burstDelay(i)) / 2.2f) }
        },
    ) { window ->
        val start = 0.6f + window.distance / half * 4.6f + scatter(window.index * 9.1) * 1.8f
        when {
            t < 0 -> old * before.window(window)
            !window.lit -> 0f
            else -> smooth((t - start) / 0.7f)
        }
    }
}

/** The end of the fireworks in the sky, whatever their age, [progress] going from 0 to 1. */
private fun CityLights.dyingBursts(progress: Float) = bursts.map { (burst, age) -> burst to age + (1 - age) * progress }

/** The second firework opens less than a second after the first, however many there are. */
private fun MidnightCity.burstDelay(index: Int) = 0.9f * index / max(1, bursts.size - 1)

/** A little more than the half width, so that the last column is reached. */
private const val FULL_WIDTH = 1.02f

// region The twelve strokes.

internal const val STROKES = 12
internal const val FIRST_STROKE = 1.6f
private const val STROKE_GAP = 0.36f
internal const val LAST_ECHO = FIRST_STROKE + (STROKES - 1) * STROKE_GAP + 0.55f
private const val SCORE_END = MIDNIGHT_SECONDS - MIDNIGHT_LEAD_SECONDS + FIRST_STROKE

internal fun strokeAt(index: Int) = FIRST_STROKE + index * STROKE_GAP

/** The score was written with a longer dark; it is played faster until the first stroke, which is midnight. */
internal fun scoreTime(seconds: Float): Float =
    if (seconds < MIDNIGHT_LEAD_SECONDS) {
        seconds / MIDNIGHT_LEAD_SECONDS * FIRST_STROKE
    } else {
        seconds - MIDNIGHT_LEAD_SECONDS + FIRST_STROKE
    }

private fun MidnightCity.midnight(seconds: Float, before: CityLights): CityLights {
    val t = scoreTime(seconds)
    val stroke = floor((t - FIRST_STROKE) / STROKE_GAP).toInt()
    val struck = (0 until STROKES).map { smooth((t - strokeAt(it)) / 0.3f) }
    return CityLights(
        gold = struck.sum() / STROKES * FULL_WIDTH,
        oldGold = 1 - smooth((t - 0.3f) / 0.9f),
        rays = 1 - smooth((t - 0.2f) / 0.9f) + smooth((t - LAST_ECHO) / 1.2f),
        walls = before.walls * (1 - smooth((t - 0.2f) / 0.9f)),
        ring = ((t - strokeAt(stroke)) / STROKE_GAP).takeIf { stroke in 0 until STROKES },
        bursts = if (t < FIRST_STROKE) before.dyingBursts(smooth((t - 0.1f) / 1.2f)) else midnightBursts(t),
    ) { window ->
        if (t < FIRST_STROKE) {
            before.window(window) * (1 - smooth((t - 0.15f - scatter(window.index * 9.1) * 0.7f) / 0.4f))
        } else {
            struckWindow(window, t, struck)
        }
    }
}

private fun MidnightCity.struckWindow(window: CityWindow, t: Float, struck: List<Float>): Float {
    val district = min(STROKES - 1, floor(window.distance / half * STROKES).toInt())
    val late = if (scatter(window.index * 1.7) > 0.35) smooth((t - LAST_ECHO) / 0.6f) else 0f
    val festive = struck[district] * if (window.front || window.lit) 1f else late
    // The whole city is lit for the show, then settles into its usual lights.
    val settled = smooth(t - SCORE_END + 1)
    return festive + ((if (window.lit) 1f else 0f) - festive) * settled
}

/** The fireworks of the sky died with the old year; they come back after the last stroke with two more. */
private fun MidnightCity.midnightBursts(t: Float): List<Pair<SkyBurst, Float>> {
    val guests = listOf(SkyBurst(0.9f * half, 97f, 16f, 12), SkyBurst(0.45f * half, 91f, 18f, 14))
    return bursts.mapIndexed { i, burst ->
        burst to min(OPEN_BURST, (t - LAST_ECHO - i * 0.16f) / 4)
    } + guests.mapIndexed { i, burst -> burst to (t - LAST_ECHO - (i + 2) * 0.16f) / 4 }
}

// endregion

// region The living city.

/** The lit city moves by short turns, [LIVING_TURN_SECONDS] apart, and rests in between. */
internal const val LIVING_TURN_SECONDS = 4f
private const val WINDOWS_MOVE_SECONDS = 1.5f
private const val SKY_MOVE_SECONDS = 3f

/** The windows move at each turn, the sky every other one. */
internal fun skyMoves(turn: Int) = turn % 2 == 1

internal fun livingMove(turn: Int) = if (skyMoves(turn)) SKY_MOVE_SECONDS else WINDOWS_MOVE_SECONDS

/** Seconds the lit façades of the still picture take to become windows. */
private const val WAKING_SECONDS = 0.6f

private fun MidnightCity.living(life: CityLife): CityLights {
    val seconds = life.seconds
    val woken = if (life.awake) 1f else smooth(seconds / WAKING_SECONDS)
    return CityLights(1f, walls = 1 - woken, bursts = livingBursts(seconds)) { window ->
        livingWindow(window, seconds) * if (window.front) 1f else woken
    }
}

/** Seconds a firework takes to fall, before the next one opens for the rest of the move. */
private const val FALL_SECONDS = 0.9f

/** One after the other, the fireworks of the sky fall and open again a little further. */
private fun MidnightCity.livingBursts(seconds: Float): List<Pair<SkyBurst, Float>> {
    val turn = floor(seconds / LIVING_TURN_SECONDS).toInt()
    val t = seconds - turn * LIVING_TURN_SECONDS
    val skyTurns = (turn + 1) / 2
    return bursts.mapIndexed { i, burst ->
        val opened = (skyTurns - 1 - i + bursts.size) / bursts.size
        when {
            !skyMoves(turn) || (skyTurns - 1) % bursts.size != i -> moved(burst, opened) to OPEN_BURST
            t < FALL_SECONDS -> moved(burst, opened - 1) to OPEN_BURST + (1 - OPEN_BURST) * t / FALL_SECONDS
            else -> moved(burst, opened) to
                OPEN_BURST * unit((t - FALL_SECONDS) / (SKY_MOVE_SECONDS - FALL_SECONDS))
        }
    }
}

/** Where [burst] stands the [time]th time it opens: at first, where the still picture has it. */
private fun MidnightCity.moved(burst: SkyBurst, time: Int): SkyBurst {
    val shift = if (time == 0) 0f else (scatter(time * 3.7 + burst.x) - 0.5f) * 0.2f * half
    // Never further out of the picture than it was.
    val x = burst.x + if (shift > 0 && burst.x + shift + burst.radius > half) -shift else shift
    return SkyBurst(x, burst.y, burst.radius, burst.branches)
}

// endregion

// region The windows.

/** [distance] from the clock and height [y] above the ground, both in dp; [lit] when the city is at rest. */
@Suppress("LongParameterList") // A plain description.
internal class CityWindow(
    val distance: Float,
    val y: Float,
    val index: Int,
    val front: Boolean,
    val color: Color?,
    val lit: Boolean,
)

private val WindowLights = listOf(Color(0xFFFFC85B), Ivory, Color(0xFFA9B8D6))

internal fun cityWindows(half: Float): List<CityWindow> = buildList {
    var index = 0
    Front.forEachBuilding(half) { building, offset ->
        for (u in listOf(0.24f, 0.5f, 0.76f)) for (floor in 0 until 3) {
            index++
            val d = offset + building.at(u)
            val y = 6 + floor * 5.5f
            val roof = Front.heightAt(d + if (u == 0.5f) 1.4f else 0f)
            if (d < half - 2 && y + 4 < roof) {
                val color = WindowLights[(scatter(index * 3.0) * 2.99f).toInt()]
                add(CityWindow(d, y, index, front = true, color = color, lit = scatter(index.toDouble()) > 0.3))
            }
        }
    }
    for ((skyline, foot) in listOf(Far to 30f, Middle to 26f)) skyline.forEachBuilding(half) { building, offset ->
        for (u in listOf(0.36f, 0.5f, 0.64f)) {
            val d = offset + building.at(u)
            val top = skyline.heightAt(d + if (u == 0.5f) 1.6f else 0f) - 7
            var y = foot
            while (d <= half && y < top) {
                index++
                val hidden = d <= TOWER_FOOT + 2 || (skyline === Far && y < Middle.heightAt(d) + 3)
                // No colour of its own: a far window is as dim as the roofs, the title is written over it.
                if (!hidden) {
                    add(CityWindow(d, y, index, front = false, color = null, lit = scatter(index * 1.7) > 0.52))
                }
                y += 5
            }
        }
    }
}

private fun Building.at(u: Float) = start + (end - start) * u

/** A fixed scatter from 0 to 1: the same windows are lit every time. */
internal fun scatter(n: Double): Float {
    val v = sin(n * 127.1 + 11.7) * 43_758.5453
    return (v - floor(v)).toFloat()
}

/** Each window changes its mind every 5 to 12 seconds. */
private fun livingWindow(window: CityWindow, seconds: Float): Float {
    val turn = floor(seconds / LIVING_TURN_SECONDS)
    val before = window.stateAt((turn - 1) * LIVING_TURN_SECONDS)
    val after = window.stateAt(turn * LIVING_TURN_SECONDS)
    if (before == after) return after
    val start = turn * LIVING_TURN_SECONDS + scatter(window.index * 9.1) * 0.5f
    return before + (after - before) * smooth(seconds - start)
}

private fun CityWindow.stateAt(seconds: Float): Float {
    val period = 5 + 7 * scatter(index * 2.3)
    val changes = floor(seconds / period + scatter(index * 4.1)).toInt()
    val on = if (changes < 1) lit else scatter(index * 1.3 + changes * 7.7) > if (front) 0.3 else 0.52
    return if (on) 1f else 0f
}

/** Draws the windows from the middle of a picture [height] dp tall: squares on the left, slits on the right. */
internal fun DrawScope.drawWindows(
    windows: List<CityWindow>,
    height: Float,
    ink: CityInk,
    level: (CityWindow) -> Float,
) {
    val lots = HashMap<Pair<Color, Int>, Path>()
    windows.forEach { window ->
        val step = (level(window).coerceIn(0f, 1f) * LEVELS).roundToInt()
        if (step > 0) lots.getOrPut((window.color ?: ink.gold) to step) { Path() }.window(window, height - window.y)
    }
    lots.forEach { (lot, path) -> drawPath(path, lot.first, alpha = lot.second / LEVELS) }
}

private const val LEVELS = 8f

private fun Path.window(window: CityWindow, y: Float) {
    val d = window.distance
    if (window.front) {
        box(-(d / 5).roundToInt() * 5 - 1.5f, y - 1.5f, 3f, 3f)
        box(d - 1.3f, y - 2, 0.9f, 4f)
        box(d + 0.4f, y - 2, 0.9f, 4f)
    } else {
        box(-(d / 4).roundToInt() * 4 - 1.3f, y - 2.3f, 2.6f, 2.6f)
        box(d - 0.6f, y - 2.6f, 1.2f, 3.2f)
    }
}

// endregion

// region The fireworks of the sky, the same on both sides.

/** Centre [x] from the clock and [y] above the ground: a taller status bar only adds sky. */
internal class SkyBurst(val x: Float, val y: Float, val radius: Float, val branches: Int)

/** The age, from 0 to 1, at which a sky firework is wide open: the one of the still picture. */
internal const val OPEN_BURST = 0.55f

private const val WIDE_HALF = 260f
private const val BURST_PIXEL = 3.6f
private const val TURN = 2 * PI.toFloat()

internal fun skyBursts(half: Float): List<SkyBurst> =
    if (half < WIDE_HALF) {
        listOf(SkyBurst(half * 0.64f, 84f, 30f, 20), SkyBurst(half * 0.27f, 97f, 15f, 12))
    } else {
        generateSequence(half * 0.3f) { it + 150 }
            .takeWhile { it < half + 20 }
            .map { SkyBurst(it, 84f, 30f, 20) }
            .toList()
    }

/** One firework at [age] in a picture [height] dp tall: it opens, hangs, then falls. */
internal fun DrawScope.drawSkyBurst(burst: SkyBurst, age: Float, ink: CityInk, height: Float) {
    if (age <= 0 || age >= 1) return
    val alpha = min(1f, age * 9) * (1 - smooth((age - 0.72f) / 0.28f))
    val open = 1 - (1 - (age * 2.1f).coerceIn(0f, 1f)).pow(3)
    val inner = 0.2f + 0.72f * smooth((age - 0.6f) / 0.36f)
    val fall = (0.16f + 0.5f * max(0f, age - OPEN_BURST)) / burst.radius
    val centre = Offset(burst.x, height - burst.y)
    for (parity in listOf(1, 0)) {
        val color = if (parity == 1) ink.blue else ink.gold
        val reach = burst.radius * open * if (parity == 1) 0.66f else 1f
        val branches = (parity until burst.branches step 2).map { i ->
            SkyBranch(i * TURN / burst.branches, inner * reach, reach, fall)
        }
        fill(color, alpha) {
            branches.flatMap { it.cells() }.distinct().forEach { (column, row) ->
                val left = -centre.x + (column - 0.5f) * BURST_PIXEL
                box(left, centre.y + (row - 0.5f) * BURST_PIXEL, BURST_PIXEL * 0.84f, BURST_PIXEL * 0.84f)
            }
        }
        line(color, width = if (parity == 1) 1f else 1.4f, cap = StrokeCap.Round, alpha = alpha) {
            branches.forEach { it.trace(this, centre) }
        }
        fill(color, alpha) {
            branches.forEach { branch ->
                val tip = centre + branch.at(reach)
                star(tip.x, tip.y, if (parity == 1) 2.6f else 4.4f)
            }
        }
    }
}

private class SkyBranch(
    private val angle: Float,
    private val from: Float,
    private val to: Float,
    private val fall: Float,
) {
    fun at(reach: Float) = Offset(sin(angle) * reach, -cos(angle) * reach + reach * reach * fall)

    fun cells(): List<Pair<Int, Int>> =
        generateSequence(from) { it + BURST_PIXEL * 0.8f }.takeWhile { it <= to + 0.01f }.map { reach ->
            val point = at(reach) / BURST_PIXEL
            point.x.roundToInt() to point.y.roundToInt()
        }.toList()

    fun trace(path: Path, centre: Offset) {
        val start = centre + at(from)
        val end = centre + at(to)
        val middle = (from + to) / 2
        // The control point that makes the curve go through both ends along the parabola.
        val control = centre + Offset(sin(angle) * middle, -cos(angle) * middle + from * to * fall)
        path.moveTo(start.x, start.y)
        path.quadraticTo(control.x, control.y, end.x, end.y)
    }
}

// endregion

/** The halo of a stroke, around the upper half of the clock and never as high as the title. */
internal fun DrawScope.drawRing(progress: Float, height: Float) {
    val radius = CLOCK_CENTRE + progress * 7
    val centre = height - CLOCK_CENTRE
    clipRect(-RING_REACH, height - RING_CEILING, RING_REACH, height) {
        line(Champagne, width = 1.2f, alpha = 0.8f * (1 - progress)) {
            addArc(Rect(-radius, centre - radius, radius, centre + radius), 180f, 180f)
        }
    }
}

private const val RING_REACH = 40f
private const val RING_CEILING = 26f

internal fun unit(v: Float) = v.coerceIn(0f, 1f)

internal fun smooth(v: Float) = unit(v).let { it * it * (3 - 2 * it) }

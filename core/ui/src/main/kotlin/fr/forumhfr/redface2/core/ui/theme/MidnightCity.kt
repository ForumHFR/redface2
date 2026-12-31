package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The front row of the city, with its clock, stands on the lower edge of the bar. */
internal val CityFrontHeight = 30.dp

private const val TURN = 2 * PI.toFloat()

/** Everything behind the titles stays dark enough for them; gold and ivory are kept for the front row. */
@Suppress("LongParameterList") // A plain list of colours.
internal enum class CityInk(
    val horizon: Color,
    val ray: Color,
    val far: Color,
    val middle: Color,
    val tower: Color,
    val middleWall: Color,
    val farWall: Color,
    val front: Color,
    val gold: Color,
    val silver: Color,
    val blue: Color,
) {
    LIGHT(
        horizon = Color(0xFF2B4A88),
        ray = Color(0xFF1B3266),
        far = Color(0xFF2D4A85),
        middle = Color(0xFF1D3872),
        tower = Color(0xFF142A5C),
        middleWall = Color(0xFF3F4358),
        farWall = Color(0xFF3A5792),
        front = Color(0xFF0B1739),
        gold = Color(0xFF7A5A22),
        silver = Color(0xFF4C6088),
        blue = Color(0xFF405D8E),
    ),
    DARK(
        horizon = Color(0xFF1C3365),
        ray = Color(0xFF14264F),
        far = Color(0xFF233D72),
        middle = Color(0xFF152A56),
        tower = Color(0xFF101F44),
        middleWall = Color(0xFF363748),
        farWall = Color(0xFF2E4A80),
        front = Color(0xFF060D20),
        gold = Color(0xFF74561F),
        silver = Color(0xFF43557A),
        blue = Color(0xFF35507F),
    ),
}

/**
 * An Art Deco city at midnight, the same on both sides of its clock: big pixels on the left, fine lines
 * on the right. Painted once per width, then only copied. [hung] hangs from the top of the window and
 * [standing] rests on the lower edge of the bar, so a folding bar slides one over the other.
 */
internal class MidnightCity(val width: Int, val height: Int, density: Density, val dye: SeasonalDye) {
    val ink = if (dye.dark) CityInk.DARK else CityInk.LIGHT
    val half = width / density.density / 2
    val frontHeight = with(density) { CityFrontHeight.roundToPx() }

    /** Both heights again, in dp like everything painted here. */
    val restHeight = height / density.density
    val standHeight = frontHeight / density.density

    /** Every window that can be lit, the front row and the far façades. */
    val frontWindows: List<CityWindow>
    val farWindows: List<CityWindow>
    val bursts: List<SkyBurst> = skyBursts(half)

    init {
        val (front, far) = cityWindows(half).partition { it.front }
        frontWindows = front
        farWindows = far
    }

    /** The whole picture at rest: nothing else is painted unless something moves. */
    val hung: ImageBitmap = paintHung(density) {
        drawSky()
        drawRays()
        bursts.forEach { drawSkyBurst(it, OPEN_BURST, ink, restHeight) }
        drawRoofs()
        drawWalls()
    }
    val standing: ImageBitmap = paintStanding(density) {
        drawFront(gold = true)
        drawWindows(frontWindows, standHeight, ink) { if (it.lit) 1f else 0f }
    }

    // The same picture in layers, for the few seconds when it moves.
    val sky by lazy { paintHung(density) { drawSky() } }
    val rays by lazy { paintHung(density) { drawRays() } }
    val roofs by lazy { paintHung(density) { drawRoofs() } }
    val walls by lazy { paintHung(density) { drawWalls() } }
    val darkFront by lazy { paintStanding(density) { drawFront(gold = false) } }
    val goldFront by lazy { paintStanding(density) { drawFront(gold = true) } }

    /** Until then the city can only be drawn still: the layers would be painted by the main thread. */
    var layered by mutableStateOf(false)
        private set

    fun paintLayers() {
        listOf(sky, rays, roofs, walls, darkFront, goldFront)
        layered = true
    }

    private fun paintHung(density: Density, content: DrawScope.() -> Unit) = paint(width, height, density, content)

    private fun paintStanding(density: Density, content: DrawScope.() -> Unit) =
        paint(width, frontHeight, density, content)

    private fun DrawScope.drawSky() {
        val sky = Brush.verticalGradient(listOf(dye.bar, ink.horizon), startY = 0f, endY = restHeight)
        drawRect(sky, Offset(-half, 0f), Size(half * 2, restHeight))
    }

    private fun DrawScope.drawRays() {
        for (i in 0 until RAYS) {
            val from = (i + 0.35f) / RAYS * 1.5f
            drawRay(from, from + 0.11f, restHeight - 14, half, ink.ray)
        }
    }

    private fun DrawScope.drawRoofs() {
        drawSkyline(half, restHeight, Far, Edge(ink.far, ink.silver, FAR_LINE))
        drawSkyline(half, restHeight, Middle, Edge(ink.middle, ink.gold, MIDDLE_LINE))
        drawTower(restHeight, ink)
    }

    private fun DrawScope.drawWalls() {
        drawWalls(half, restHeight, Far, ink.farWall, FAR_WALL_FOOT)
        drawWalls(half, restHeight, Middle, ink.middleWall, MIDDLE_WALL_FOOT)
    }

    private fun DrawScope.drawFront(gold: Boolean) {
        val edge = if (gold) Champagne else ink.gold
        drawSkyline(half, standHeight, Front, Edge(ink.front, edge, FRONT_LINE))
        drawRect(edge, Offset(-half, standHeight - GROUND_LINE), Size(half * 2, GROUND_LINE))
        translate(top = standHeight - CLOCK_CENTRE) { drawClock(ink.front) }
    }
}

/** Half the width of the tower's foot, for a bar taller than the backdrop. */
internal const val TOWER_FOOT = 25f

private const val FAR_LINE = 0.8f
private const val MIDDLE_LINE = 1f
private const val FRONT_LINE = 1f
private const val FAR_WALL_FOOT = 20f
private const val MIDDLE_WALL_FOOT = 24f
private const val GROUND_LINE = 1.5f
internal const val CLOCK_CENTRE = 13.5f

/** Paints in dp, from the middle of the picture. */
private fun paint(
    width: Int,
    height: Int,
    density: Density,
    content: DrawScope.() -> Unit,
): ImageBitmap {
    val bitmap = ImageBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
    val size = Size(width.toFloat(), height.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size) {
        scale(density.density, Offset.Zero) {
            translate(left = width / density.density / 2) { content() }
        }
    }
    return bitmap
}

internal inline fun DrawScope.fill(color: Color, alpha: Float = 1f, build: Path.() -> Unit) =
    drawPath(Path().apply(build), color, alpha)

internal inline fun DrawScope.line(
    color: Color,
    width: Float,
    alpha: Float = 1f,
    cap: StrokeCap = StrokeCap.Butt,
    build: Path.() -> Unit,
) = drawPath(Path().apply(build), color, alpha, Stroke(width, cap = cap, join = StrokeJoin.Miter))

internal fun Path.box(x: Float, y: Float, width: Float, height: Float) = addRect(Rect(x, y, x + width, y + height))

/** A four-pointed star. */
internal fun Path.star(x: Float, y: Float, radius: Float, waist: Float = 0.3f) {
    moveTo(x, y - radius)
    for (i in 1 until 8) {
        val angle = i * TURN / 8
        val reach = if (i % 2 == 1) radius * waist else radius
        lineTo(x + reach * sin(angle), y - reach * cos(angle))
    }
    close()
}

// region The skylines: a profile given by the distance to the clock, repeated to any width.

internal fun interface Roof {
    /** Height of the roof at [u] (0 to 1) across a building [height] tall. */
    fun at(u: Float, height: Float): Float
}

private fun edge(u: Float) = abs(u - 0.5f) * 2

private val Stepped = Roof { u, height ->
    val e = edge(u)
    height * when {
        e < 0.07f -> 1.14f
        e < 0.3f -> 1f
        e < 0.56f -> 0.88f
        e < 0.8f -> 0.75f
        else -> 0.6f
    }
}
private val Crown = Roof { u, height ->
    val e = edge(u)
    height * when {
        e < 0.06f -> 1.22f
        e < 0.6f -> 0.62f + 0.4f * (1 - e / 0.6f).pow(1.7f)
        e < 0.84f -> 0.58f
        else -> 0.46f
    }
}
private val Dome = Roof { u, height ->
    val e = edge(u)
    height * when {
        e < 0.07f -> 1.2f
        e < 0.66f -> 0.62f + 0.36f * sqrt(1 - (e / 0.66f).pow(2))
        else -> 0.56f
    }
}
private val Blocks = Roof { u, height ->
    height * when {
        u < 0.16f -> 0.72f
        u < 0.58f -> 1f
        u < 0.8f -> 0.84f
        else -> 0.66f
    }
}

internal class Building(val start: Float, val end: Float, val height: Float, val roof: Roof)

internal class Skyline(val stride: Float, val ground: Float, val buildings: List<Building>) {
    val first = buildings.first().start

    fun heightAt(distance: Float): Float {
        val d = (distance - first).mod(stride) + first
        return buildings.filter { d >= it.start && d < it.end }
            .fold(ground) { height, b -> max(height, b.roof.at((d - b.start) / (b.end - b.start), b.height)) }
    }

    /** A detail thinner than the pixel disappears: median of three points. */
    fun pixelHeightAt(distance: Float, pixel: Float): Float {
        val samples = listOf(0.2f, 0.5f, 0.8f).map { heightAt(distance + pixel * it) }.sorted()
        return (samples[1] / pixel).roundToInt() * pixel
    }

    /** Every building up to [half], with the offset of its repetition. */
    inline fun forEachBuilding(half: Float, action: (Building, Float) -> Unit) {
        var offset = 0f
        while (offset < half) {
            buildings.forEach { if (it.start - first < stride) action(it, offset) }
            offset += stride
        }
    }
}

internal val Far = Skyline(
    stride = 204f,
    ground = 20f,
    buildings = listOf(
        Building(26f, 46f, 62f, Stepped), Building(48f, 66f, 45f, Blocks), Building(68f, 90f, 70f, Crown),
        Building(92f, 112f, 44f, Dome), Building(114f, 136f, 60f, Stepped), Building(138f, 154f, 50f, Blocks),
        Building(156f, 178f, 74f, Crown), Building(180f, 204f, 52f, Stepped), Building(206f, 230f, 62f, Stepped),
    ),
)
internal val Middle = Skyline(
    stride = 198f,
    ground = 19f,
    buildings = listOf(
        Building(30f, 48f, 40f, Blocks), Building(50f, 76f, 51f, Stepped), Building(80f, 104f, 38f, Dome),
        Building(108f, 128f, 54f, Crown), Building(130f, 152f, 36f, Blocks), Building(156f, 182f, 48f, Stepped),
        Building(186f, 208f, 40f, Dome), Building(208f, 228f, 40f, Blocks),
    ),
)
internal val Front = Skyline(
    stride = 192f,
    ground = 7f,
    buildings = listOf(
        Building(20f, 38f, 16f, Blocks), Building(41f, 59f, 21f, Stepped), Building(63f, 83f, 16f, Dome),
        Building(86f, 104f, 20.5f, Crown), Building(108f, 128f, 15f, Blocks), Building(131f, 150f, 20f, Stepped),
        Building(154f, 174f, 16f, Dome), Building(177f, 195f, 20f, Crown), Building(199f, 212f, 16f, Blocks),
    ),
)

/** Pixels grow from 2 near the clock to 5 at the edge. */
private inline fun forEachColumn(half: Float, action: (distance: Float, pixel: Float) -> Unit) {
    var distance = 0f
    while (distance < half) {
        val pixel = 2f + min(3, floor(distance / half * 4).toInt())
        action(distance, pixel)
        distance += pixel
    }
}

private class Edge(val fill: Color, val line: Color, val width: Float)

private fun DrawScope.drawSkyline(half: Float, height: Float, skyline: Skyline, edge: Edge) {
    fill(edge.fill) {
        forEachColumn(half) { d, pixel ->
            val top = skyline.pixelHeightAt(d, pixel)
            if (top > 0) box(-d - pixel, height - top, pixel + 0.3f, top)
        }
    }
    fill(edge.line) {
        val thick = edge.width * 1.5f
        var previous = 0f
        forEachColumn(half) { d, pixel ->
            val top = skyline.pixelHeightAt(d, pixel)
            if (top > 0) box(-d - pixel, height - top, pixel + 0.3f, thick)
            if (d > 0 && abs(top - previous) > pixel / 2) {
                box(-d - thick / 2, height - max(top, previous), thick, abs(top - previous) + thick)
            }
            previous = top
        }
    }
    val profile = Path().apply {
        moveTo(0f, height - skyline.heightAt(0f))
        for (i in 1..((half + 1) / PROFILE_STEP).toInt()) {
            lineTo(i * PROFILE_STEP, height - skyline.heightAt(i * PROFILE_STEP))
        }
    }
    val body = Path().apply {
        addPath(profile)
        lineTo(half + 1, height)
        lineTo(0f, height)
        close()
    }
    drawPath(body, edge.fill)
    drawPath(profile, edge.line, style = Stroke(edge.width, join = StrokeJoin.Miter))
}

private const val PROFILE_STEP = 0.25f

/** Flutes of the façades: square dots on the left, fine lines on the right. */
private fun DrawScope.drawWalls(half: Float, height: Float, skyline: Skyline, color: Color, foot: Float) = fill(color) {
    skyline.forEachBuilding(half) { building, offset ->
        for (u in listOf(0.36f, 0.5f, 0.64f)) {
            val d = offset + building.start + (building.end - building.start) * u
            val top = skyline.heightAt(d + if (u == 0.5f) 1.6f else 0f) - 7
            if (d <= half && top >= foot + 4) wall(d, height, foot, top)
        }
    }
}

private fun Path.wall(d: Float, height: Float, foot: Float, top: Float) {
    box(d - 0.35f, height - top, 0.7f, top - foot)
    val x = (d / 4).roundToInt() * 4f
    var y = foot + 2
    while (y < top) {
        box(-x - 1, height - y - 2, 2f, 2f)
        y += 5
    }
}

// endregion

// region The rays behind the tower, tone on tone.

private const val RAYS = 7
private const val SKY_PIXEL = 5f

private fun DrawScope.drawRay(from: Float, to: Float, ground: Float, half: Float, color: Color) {
    val reach = half * 1.6f + 60
    fill(color, alpha = 0.75f) {
        moveTo(0f, ground)
        lineTo(sin(from) * reach, ground - cos(from) * reach)
        lineTo(sin(to) * reach, ground - cos(to) * reach)
        close()
    }
    fill(color, alpha = 0.75f) {
        var y = 0f
        while (y < ground) {
            val rise = ground - y - SKY_PIXEL / 2
            val x1 = (tan(from) * rise / SKY_PIXEL).roundToInt() * SKY_PIXEL
            val x2 = max(x1 + SKY_PIXEL, (tan(to) * rise / SKY_PIXEL).roundToInt() * SKY_PIXEL)
            if (x1 < half) box(-x2, y, x2 - x1, SKY_PIXEL + 0.2f)
            y += SKY_PIXEL
        }
    }
}

// endregion

// region The clock tower, astride the middle.

private val TowerSteps =
    listOf(Offset(1.5f, 113f), Offset(7f, 88f), Offset(12.5f, 74f), Offset(18.5f, 58f), Offset(TOWER_FOOT, 40f))
private val TowerDots = listOf(Offset(3.4f, 83f), Offset(7.8f, 70f), Offset(12.5f, 54f), Offset(18f, 37f))
private const val TOWER_PIXEL = 3

private fun DrawScope.drawTower(height: Float, ink: CityInk) {
    val pixelSteps = TowerSteps.map { Offset(max(2f, (it.x / TOWER_PIXEL).roundToInt() * TOWER_PIXEL.toFloat()), it.y) }
    val right = Path().apply {
        moveTo(0f, height - TowerSteps[0].y)
        lineTo(1.1f, height - 100)
        quadraticTo(1.8f, height - 90, 7f, height - 86)
        for (i in 1 until TowerSteps.size) {
            lineTo(TowerSteps[i].x, height - TowerSteps[i].y)
            lineTo(TowerSteps[i].x, height - (TowerSteps.getOrNull(i + 1)?.y ?: 0f))
        }
    }
    fill(ink.tower) {
        addPath(right)
        lineTo(0f, height)
        close()
    }
    fill(ink.tower) { pixelSteps.forEach { box(-it.x, height - it.y, it.x + 0.3f, it.y) } }
    drawPath(right, ink.gold, style = Stroke(1.1f, join = StrokeJoin.Miter))
    fill(ink.gold) {
        pixelSteps.forEachIndexed { i, step ->
            val inner = pixelSteps.getOrNull(i - 1)?.x ?: 0f
            val below = pixelSteps.getOrNull(i + 1)?.y ?: 0f
            box(-step.x, height - step.y, step.x - inner + 1.6f, 1.6f)
            box(-step.x, height - step.y, 1.6f, step.y - below)
        }
    }
    fill(ink.silver) {
        TowerDots.forEach { dot ->
            box(dot.x - 0.4f, height - dot.y, 0.8f, dot.y - 26)
            val x = -(dot.x / 4 + 0.4f).roundToInt() * 4 - 0.2f
            for (k in 26 until dot.y.toInt() step 5) box(x, height - k - 2, 2f, 2f)
        }
    }
}

internal const val CLOCK_RADIUS = 12f
private const val CLOCK_PIXEL = 2.4f

/** Midnight: left half in pixels, right half in fine lines, both hands on the twelve. */
private fun DrawScope.drawClock(face: Color) {
    fill(face) {
        addArc(circle(CLOCK_RADIUS + CLOCK_PIXEL), -90f, 180f)
        for (k in -6 until 6) {
            val half = (sqrt(1 - ((k + 0.5f) / 6.4f).pow(2)) * 6.4f).roundToInt() * CLOCK_PIXEL
            box(-half, k * CLOCK_PIXEL, half + 0.2f, CLOCK_PIXEL + 0.1f)
        }
    }
    line(Champagne, 1.7f) { addArc(circle(CLOCK_RADIUS), -90f, 180f) }
    line(Color(0xFFA9B8D6), 0.7f) { addArc(circle(CLOCK_RADIUS - 2.6f), -90f, 180f) }
    fill(Champagne) {
        List(91) { a ->
            val angle = PI.toFloat() * (1 + a / 90f)
            floor(sin(angle) * CLOCK_RADIUS / CLOCK_PIXEL).toInt() to
                (-cos(angle) * CLOCK_RADIUS / CLOCK_PIXEL).roundToInt()
        }.distinct().filter { it.first < 0 }.forEach { (x, y) ->
            box(x * CLOCK_PIXEL, (y - 0.5f) * CLOCK_PIXEL, CLOCK_PIXEL + 0.1f, CLOCK_PIXEL + 0.1f)
        }
    }
    val mark = Color(0xFFDFE8F7)
    for (hour in 1 until 6) {
        val length = if (hour % 3 == 0) 2.8f else 1.8f
        rotate(hour * 30f, Offset.Zero) { drawRect(mark, Offset(-0.45f, -8f), Size(0.9f, length)) }
    }
    fill(mark) {
        box(-7.4f, -1f, 2f, 2f)
        box(-6.4f, -5f, 2f, 2f)
        box(-6.4f, 3f, 2f, 2f)
        box(-1f, 5.6f, 2f, 2f)
    }
    fill(Ivory) {
        moveTo(0f, -9.2f)
        lineTo(1.2f, -3.5f)
        lineTo(0.6f, 3f)
        lineTo(0f, 3f)
        close()
        box(-2f, -6f, 2.1f, 4f)
        box(-1f, -8.8f, 1.1f, 11.8f)
    }
}

private fun circle(radius: Float) = Rect(-radius, -radius, radius, radius)

// endregion

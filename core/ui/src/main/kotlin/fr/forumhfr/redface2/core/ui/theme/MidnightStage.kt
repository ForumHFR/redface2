package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** The top app bar at rest, without its status bar or the band below it. */
private val BarHeight = 64.dp

/** What the bars and the fireworks share: the painted city, its scene and the clocks. Read while drawing. */
@Stable
internal class MidnightStage {
    /** Seconds since the fireworks started, negative when there are none. */
    var seconds by mutableFloatStateOf(NO_SHOW)

    /** What the city does, and for how long. The twelve strokes also cover the screen. */
    var scene by mutableStateOf(CityScene.STILL)
    var sceneSeconds by mutableFloatStateOf(0f)

    /** What the scene took over from. It changes with the scene only. */
    private var before: CityLife? = null

    private val cities = ArrayDeque<MidnightCity>()

    /** How many cities were ever painted: a new width or a new theme asks for another one. */
    private var paintedCities by mutableIntStateOf(0)

    /** The city of a window [width] pixels wide under a status bar of [statusBar] pixels. */
    fun city(width: Int, statusBar: Int, density: Density, dye: SeasonalDye): MidnightCity {
        val height = statusBar + with(density) { (BarHeight + SweaterBandHeight).roundToPx() }
        return cities.firstOrNull { it.width == width && it.height == height && it.dye == dye }
            // A copy: a drawing scope has no density of its own once the drawing is over.
            ?: MidnightCity(width, height, Density(density.density, density.fontScale), dye).also {
                if (cities.size == KEPT_CITIES) cities.removeFirst()
                cities.addLast(it)
                // Called while drawing: the picture must not depend on this count.
                Snapshot.withoutReadObservation { paintedCities++ }
            }
    }

    /** The pictures weigh several megabytes: none is kept once the look is gone. */
    fun forgetCities() = cities.clear()

    /** What [city] shows now, `null` for the still picture. */
    fun lightsOf(city: MidnightCity): CityLights? =
        if (scene != CityScene.STILL && city.layered) city.lightsAt(scene, sceneSeconds, before) else null

    /** Paints the layers of every city that shows up, away from the main thread: it would freeze. */
    suspend fun paintLayers() = snapshotFlow { paintedCities }.collect {
        val bare = cities.filterNot { it.layered }
        if (bare.isNotEmpty()) withContext(Dispatchers.Default) { bare.forEach(MidnightCity::paintLayers) }
    }

    /** Waits until the cities drawn so far can move. One that is waited for may be replaced meanwhile. */
    suspend fun awaitLayers() {
        snapshotFlow { paintedCities to cities.all { it.layered } }.first { (_, ready) -> ready }
    }

    private fun enter(next: CityScene, seconds: Float) {
        before = when (scene) {
            CityScene.STILL -> null
            CityScene.LIVING -> CityLife(sceneSeconds, awake = before != null)
            // Both end on the city as it is when it starts living.
            CityScene.LIGHTING, CityScene.MIDNIGHT -> CityLife(0f, awake = true)
        }
        sceneSeconds = seconds
        scene = next
    }

    /** Plays [next] for [duration] seconds, starting [from] seconds into it. */
    suspend fun play(next: CityScene, duration: Float, from: () -> Float = { 0f }) {
        val start = withFrameMillis { frame ->
            enter(next, from())
            frame - (sceneSeconds * SECOND_MS).toLong()
        }
        while (sceneSeconds < duration) withFrameMillis { sceneSeconds = (it - start) / SECOND_MS }
    }

    /** The lit city, for as long as it is on screen: nothing is drawn between two turns. */
    suspend fun live() {
        enter(CityScene.LIVING, seconds = 0f)
        for (turn in generateSequence(0) { it + 1 }) {
            val start = withFrameMillis { it }
            val move = livingMove(turn)
            var moved = 0f
            while (moved < move) {
                delay(if (skyMoves(turn)) SKY_STEP_MS else WINDOWS_STEP_MS)
                moved = withFrameMillis { (it - start) / SECOND_MS }
                sceneSeconds = turn * LIVING_TURN_SECONDS + moved.coerceAtMost(move)
            }
            delay(((LIVING_TURN_SECONDS - move) * SECOND_MS).toLong())
        }
    }

    fun rest() {
        scene = CityScene.STILL
    }

    companion object {
        const val SECOND_MS = 1_000f

        /** A window fades by eighths of a second: no need for every frame. A firework takes one in two. */
        private const val WINDOWS_STEP_MS = 80L
        private const val SKY_STEP_MS = 20L
        const val NO_SHOW = -1f

        /** Portrait and landscape. */
        private const val KEPT_CITIES = 2
    }
}

internal val LocalMidnightStage = staticCompositionLocalOf { MidnightStage() }

/**
 * The night city behind a top bar. Its sky hangs from the top, like the strip of [midnightSky] painted
 * over the status bar, so both make one picture whatever the bar's height; its front row follows the lower
 * edge. A narrower bar shows its own part of the window's picture: a navigation rail stands on its left, the
 * system buttons of a phone in landscape on its right.
 */
@Composable
internal fun Modifier.midnightCity(dye: SeasonalDye): Modifier {
    val stage = LocalMidnightStage.current
    val statusBar = WindowInsets.statusBars
    val buttons = WindowInsets.navigationBars
    val window = LocalWindowInfo.current.containerSize.width
    return clipToBounds().drawBehind {
        val width = maxOf(window, size.width.toInt())
        val city = stage.city(width, statusBar.getTop(this), this, dye)
        val missing = width - size.width
        val left = min(missing, buttons.getRight(this, layoutDirection).toFloat()) - missing
        val lights = stage.lightsOf(city)
        drawHung(city, left, lights)
        drawFootings(city, left)
        drawStanding(city, left, lights)
        if (stage.seconds >= 0) drawDefinition(stage.seconds, dye, left = left, width = width.toFloat())
    }
}

/** The top of the same city, for the status bar. */
@Composable
internal fun Modifier.midnightSky(dye: SeasonalDye): Modifier {
    val stage = LocalMidnightStage.current
    val statusBar = WindowInsets.statusBars
    return clipToBounds().drawBehind {
        val city = stage.city(size.width.toInt(), statusBar.getTop(this), this, dye)
        drawHung(city, left = 0f, stage.lightsOf(city))
    }
}

/** Everything behind the titles, from the top of the window. */
internal fun DrawScope.drawHung(city: MidnightCity, left: Float, lights: CityLights?) {
    val corner = Offset(left, 0f)
    if (lights == null) {
        drawImage(city.hung, topLeft = corner)
        return
    }
    drawImage(city.sky, topLeft = corner)
    drawImage(city.rays, topLeft = corner, alpha = unit(lights.rays))
    fromMiddle(city, corner) {
        lights.bursts.forEach { (burst, age) -> drawSkyBurst(burst, age, city.ink, city.restHeight) }
    }
    drawImage(city.roofs, topLeft = corner)
    if (lights.walls > 0) drawImage(city.walls, topLeft = corner, alpha = lights.walls)
    fromMiddle(city, corner) { drawWindows(city.farWindows, city.restHeight, city.ink, lights.window) }
}

/** The front row and its clock, on the lower edge of the bar. */
internal fun DrawScope.drawStanding(city: MidnightCity, left: Float, lights: CityLights?) {
    val corner = Offset(left, size.height - city.frontHeight)
    if (lights == null) {
        drawImage(city.standing, topLeft = corner)
        return
    }
    drawImage(city.darkFront, topLeft = corner)
    if (lights.oldGold > 0) drawImage(city.goldFront, topLeft = corner, alpha = lights.oldGold)
    if (lights.gold > 0) {
        val reach = (lights.gold * city.half / GOLD_STEP).roundToInt() * GOLD_STEP * density
        val middle = left + city.width / 2f
        clipRect(left = middle - reach, right = middle + reach) { drawImage(city.goldFront, topLeft = corner) }
    }
    fromMiddle(city, corner) {
        drawWindows(city.frontWindows, city.standHeight, city.ink, lights.window)
        lights.ring?.let { drawRing(it, city.standHeight) }
    }
}

/** The gold advances by small squares, in dp. */
private const val GOLD_STEP = 3f

/** Draws in dp from the top middle of a picture whose corner is given, as when it was painted. */
private inline fun DrawScope.fromMiddle(city: MidnightCity, corner: Offset, content: DrawScope.() -> Unit) =
    translate(corner.x + city.width / 2f, corner.y) { scale(density, Offset.Zero) { content() } }

/** A title on several lines makes the bar taller than the picture: its walls go on down. */
private fun DrawScope.drawFootings(city: MidnightCity, left: Float) {
    val below = city.height.toFloat()
    if (size.height <= below) return
    drawRect(city.ink.middle, Offset(0f, below), Size(size.width, size.height - below))
    // The pixel side of the tower is one dp narrower.
    val foot = Offset(left + city.width / 2f - (TOWER_FOOT - 1) * density, below)
    drawRect(city.ink.tower, foot, Size((TOWER_FOOT * 2 - 1) * density, size.height - below))
}

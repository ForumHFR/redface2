package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import fr.forumhfr.redface2.core.ui.motion.rememberScreenAnimationsEnabled
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

const val CHRISTMAS_SNOWFALL_TAG = "christmas_snowfall"

private const val SNOWFALL_MS = 5_000L
private const val FADE_MS = 700f
private const val FLAKE_COUNT = 44
private const val FLAKE_SEED = 24
private const val FLAKE_ALPHA = 0.9f
private const val SECOND_MS = 1_000f

/** White wool disappears on a light page, so light themes get a cold grey-blue flake. */
private val FlakeOnLight = Color(0xFF8FA9C2)
private val FlakeOnDark = Color(0xFFFFFFFF)

private val FlakeStitches = listOf("10101", "01110", "11111", "01110", "10101")

/** Fractions are relative to the screen, so the same flakes fit any size. */
private class Flake(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val stitch = 0.8f + random.nextFloat() * 1.2f
    val speed = 0.10f + random.nextFloat() * 0.12f
    val phase = random.nextFloat() * 2f * PI.toFloat()
}

/**
 * Five seconds of falling flakes the first time each view is shown, tracked by [viewKey]; a `null` key
 * (editors, image viewer) never starts one. Drawn only: it takes no touch and no semantics. Nothing is
 * composed when the look is off, when the system removes animations, or once the flakes are gone.
 */
@Composable
fun ChristmasSnowfall(viewKey: String?) {
    val dye = LocalSeasonalDye.current?.takeIf { it.look == SeasonalLook.CHRISTMAS } ?: return
    if (rememberScreenAnimationsEnabled()) {
        Snowfall(viewKey, color = if (dye.dark) FlakeOnDark else FlakeOnLight)
    }
}

@Composable
private fun Snowfall(viewKey: String?, color: Color) {
    var seen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var end by remember { mutableLongStateOf(0L) }
    var falling by remember { mutableStateOf(false) }

    LaunchedEffect(viewKey) {
        if (viewKey == null || viewKey in seen) {
            falling = false
        } else {
            seen = seen + viewKey
            // A new view opened mid-fall prolongs the same flakes instead of restarting them.
            if (!falling) elapsed = 0L
            end = elapsed + SNOWFALL_MS
            falling = true
        }
    }
    if (!falling) return
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it } - elapsed
        while (elapsed < end) withFrameMillis { elapsed = it - start }
        falling = false
    }
    val flakes = remember { Random(FLAKE_SEED).let { random -> List(FLAKE_COUNT) { Flake(random) } } }
    Canvas(Modifier.fillMaxSize().testTag(CHRISTMAS_SNOWFALL_TAG)) {
        val fade = (minOf(elapsed, end - elapsed) / FADE_MS).coerceIn(0f, 1f)
        flakes.forEach { drawFlake(it, elapsed / SECOND_MS, color.copy(alpha = fade * FLAKE_ALPHA)) }
    }
}

private fun DrawScope.drawFlake(flake: Flake, seconds: Float, color: Color) {
    val stitch = flake.stitch.dp.toPx()
    val side = stitch * FlakeStitches.size
    val sway = sin(seconds * 2f + flake.phase) * side
    val left = flake.x * size.width + sway
    val top = (flake.y + flake.speed * seconds) % 1f * (size.height + side) - side
    FlakeStitches.forEachIndexed { row, line ->
        line.forEachIndexed { column, mark ->
            if (mark == '1') {
                drawRect(color, Offset(left + column * stitch, top + row * stitch), Size(stitch, stitch))
            }
        }
    }
}

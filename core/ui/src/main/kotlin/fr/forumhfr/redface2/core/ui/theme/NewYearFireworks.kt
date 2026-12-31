package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import fr.forumhfr.redface2.core.domain.preferences.isNewYearDay
import fr.forumhfr.redface2.core.ui.motion.rememberScreenAnimationsEnabled
import fr.forumhfr.redface2.core.ui.viewer.LocalViewerBarsIntent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val NEW_YEAR_FIREWORKS_TAG = "new_year_fireworks"

/** What was already shown. Survives a rotation; a new launch of the app starts afresh. */
internal class NewYearMemory : ViewModel() {
    val seen = mutableSetOf<String>()
    var cityLit = false

    fun forget() {
        seen.clear()
        cityLit = false
    }
}

/**
 * New Year on the move, never before the last second of December 31st. With the app on screen, that second
 * puts the city out and midnight strikes twelve. Otherwise the first launch or return of January 1st lights
 * the city up under five seconds of fireworks, which then greet each new view once, tracked by [viewKey]. A
 * `null` key (editors, image viewer) starts nothing and stops everything. Drawn only: it takes no touch and
 * no semantics, and nothing runs when the system removes animations.
 */
@Composable
fun NewYearFireworks(viewKey: String?, today: LocalDate, clock: Clock = Clock.system(ZoneId.of("Europe/Paris"))) {
    val dye = LocalSeasonalDye.current?.takeIf { it.look == SeasonalLook.NEW_YEAR } ?: return
    val stage = LocalMidnightStage.current
    DisposableEffect(stage) { onDispose(stage::forgetCities) }
    // The viewer fades out after its route has gone.
    val shownView = viewKey.takeUnless { LocalViewerBarsIntent.current.active }
    if (rememberScreenAnimationsEnabled()) NewYearShow(shownView, today, clock, dark = dye.dark)
}

@Composable
private fun NewYearShow(viewKey: String?, today: LocalDate, clock: Clock, dark: Boolean) {
    val memory = viewModel { NewYearMemory() }
    val stage = LocalMidnightStage.current
    CityEffect(onStage = viewKey != null, today, clock, memory)

    var playing by remember { mutableStateOf(false) }
    val newYearDay = isNewYearDay(today)
    LaunchedEffect(viewKey, newYearDay) {
        if (viewKey == null || !newYearDay) {
            playing = false
        } else if (stage.scene == CityScene.MIDNIGHT) {
            // The twelve strokes stand for the fireworks of the view midnight was seen from.
            if (!memory.cityLit) memory.seen.add(viewKey)
            memory.cityLit = true
        } else if (!playing && memory.seen.add(viewKey)) {
            // A view opened during a show keeps its own for the next time.
            playing = true
        }
    }
    if (playing) FireworksEffect(stage) { playing = false }
    if (playing || stage.scene == CityScene.MIDNIGHT) FireworksCanvas(stage, dark)
}

/** Lights the city up once, at midnight or on the first launch or return that follows, then keeps it alive. */
@Composable
private fun CityEffect(onStage: Boolean, today: LocalDate, clock: Clock, memory: NewYearMemory) {
    val stage = LocalMidnightStage.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val day by rememberUpdatedState(today)
    LaunchedEffect(onStage) {
        if (!onStage) return@LaunchedEffect
        try {
            // The phone's date can be set back: everything stops and waits for midnight again.
            while (true) {
                while (!isNewYearDay(day)) {
                    memory.forget()
                    val midnight = day.plusDays(1).atStartOfDay(clock.zone).toInstant()
                    stage.strikeMidnight(midnight, clock, lifecycle)
                    if (clock.instant() >= midnight) snapshotFlow { isNewYearDay(day) }.first { it }
                }
                val city = launch {
                    if (!memory.cityLit) stage.lightUp(lifecycle) { memory.cityLit = true }
                    stage.live()
                }
                snapshotFlow { isNewYearDay(day) }.first { !it }
                city.cancelAndJoin()
                stage.rest()
            }
        } finally {
            stage.rest()
        }
    }
}

/**
 * Waits for the last second before [midnight], then plays the twelve strokes, unless the app came back too
 * late. Leaving the app ends them: they are not to be found again hours later.
 */
private suspend fun MidnightStage.strikeMidnight(
    midnight: Instant,
    clock: Clock,
    lifecycle: Lifecycle,
) = coroutineScope {
    val lastSecond = midnight.minusMillis((MIDNIGHT_LEAD_SECONDS * MidnightStage.SECOND_MS).toLong())
    lifecycle.awaitOnScreen(lastSecond.minusSeconds(PAINT_AHEAD_SECONDS), clock)
    paintAhead(this)
    lifecycle.awaitOnScreen(lastSecond, clock)
    if (clock.instant() >= midnight) return@coroutineScope
    val strokes = launch {
        play(CityScene.MIDNIGHT, MIDNIGHT_SECONDS) {
            Duration.between(lastSecond, clock.instant()).toMillis() / MidnightStage.SECOND_MS
        }
    }
    val departure = launch {
        lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) }
        strokes.cancelAndJoin()
        rest()
    }
    strokes.join()
    if (!strokes.isCancelled) departure.cancel()
}

private suspend fun MidnightStage.lightUp(lifecycle: Lifecycle, onStart: () -> Unit) = coroutineScope {
    lifecycle.withResumed {}
    // A bar asks for its city when it is first drawn.
    repeat(2) { withFrameMillis {} }
    paintAhead(this)
    delay(PAINT_MS)
    onStart()
    play(CityScene.LIGHTING, LIGHTING_SECONDS)
}

private const val PAINT_AHEAD_SECONDS = 10L
private const val PAINT_MS = 300L

/**
 * Waits until [instant] is reached or past with the app on screen, starting over at each return since a
 * sleeping phone stops counting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun Lifecycle.awaitOnScreen(instant: Instant, clock: Clock) {
    currentStateFlow.map { it.isAtLeast(Lifecycle.State.RESUMED) }.distinctUntilChanged().mapLatest { onScreen ->
        while (onScreen && clock.instant() < instant) {
            delay(Duration.between(clock.instant(), instant).toMillis().coerceAtLeast(1))
        }
        onScreen
    }.first { it }
}

@Composable
private fun FireworksEffect(stage: MidnightStage, onEnd: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        try {
            lifecycle.withResumed {}
            val start = withFrameMillis { it }
            stage.seconds = 0f
            while (stage.seconds < FIREWORKS_SECONDS) {
                withFrameMillis { stage.seconds = (it - start) / MidnightStage.SECOND_MS }
            }
        } finally {
            stage.seconds = MidnightStage.NO_SHOW
        }
        onEnd()
    }
}

@Composable
internal fun FireworksCanvas(stage: MidnightStage, dark: Boolean) {
    val statusBar = WindowInsets.statusBars
    Canvas(Modifier.fillMaxSize().testTag(NEW_YEAR_FIREWORKS_TAG)) {
        val top = statusBar.getTop(this).toFloat()
        if (stage.scene == CityScene.MIDNIGHT) {
            drawTwelveStrokes(stage.sceneSeconds, top, dark)
        } else if (stage.seconds >= 0) {
            drawFireworks(stage.seconds, top, dark)
        }
    }
}

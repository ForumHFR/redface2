package fr.forumhfr.redface2.core.ui.theme

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class NewYearFireworksTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var view by mutableStateOf<String?>("flags")
    private var today by mutableStateOf(NewYearDay)
    private var activity by mutableStateOf(NewActivity())
    private var recreations by mutableIntStateOf(0)
    private var taps = 0
    private lateinit var stage: MidnightStage
    private lateinit var clock: Clock
    private lateinit var opened: Instant
    private var origin = 0L

    @Test
    fun `on December 31st the city lights up at launch, then lives until its last second`() {
        openOnNewYearEve(secondsToMidnight = 40)
        assertEquals(CityScene.LIGHTING, stage.scene)

        advance(AFTER_THE_LIGHTING_MS)
        assertEquals(CityScene.LIVING, stage.scene)
        val before = stage.sceneSeconds
        advance(A_TURN_MS)
        assertTrue(stage.sceneSeconds > before)

        assertNoShowUntilTheLastSecond()
    }

    @Test
    fun `the screen below the bar waits for the last second of December 31st`() {
        openOnNewYearEve(secondsToMidnight = 15)
        show("topic")

        assertNoShowUntilTheLastSecond()
        assertPlaying(true)
    }

    @Test
    fun `opened just before midnight, the city does not start a lighting it cannot finish`() {
        openOnNewYearEve(secondsToMidnight = 5)
        assertEquals(CityScene.LIVING, stage.scene)

        assertNoShowUntilTheLastSecond()
    }

    @Test
    fun `on December 31st the city lights up once per launch, whatever is opened`() {
        openOnNewYearEve(secondsToMidnight = 3_600)
        advance(AFTER_THE_LIGHTING_MS)

        show("topic")
        assertEquals(CityScene.LIVING, stage.scene)

        show(null)
        assertStill()
        show("topic")
        assertEquals(CityScene.LIVING, stage.scene)

        change { recreations++ }
        assertEquals(CityScene.LIVING, stage.scene)

        change { activity.moveTo(Lifecycle.State.CREATED) }
        change { activity.moveTo(Lifecycle.State.RESUMED) }
        assertEquals(CityScene.LIVING, stage.scene)

        change { activity = NewActivity() }
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertNoShow()
    }

    @Test
    fun `the app left open on December 31st lights up again at the first return of the year`() {
        openOnNewYearEve(secondsToMidnight = 60)
        advance(AFTER_THE_LIGHTING_MS)
        change { activity.moveTo(Lifecycle.State.CREATED) }

        advance(60_000)
        assertNoShow()

        change {
            today = NewYearDay
            activity.moveTo(Lifecycle.State.RESUMED)
        }
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertPlaying(true)
    }

    @Test
    fun `the first of the twelve strokes falls at midnight`() {
        openOnNewYearEve(secondsToMidnight = 3)

        advance(Duration.between(clock.instant(), Midnight).toMillis())

        assertEquals(FIRST_STROKE, scoreTime(stage.sceneSeconds), 0.05f)
        assertTrue(!clock.instant().isBefore(Midnight))
    }

    @Test
    fun `the twelve strokes stand for the fireworks, then the city stays alive`() {
        openOnNewYearEve(secondsToMidnight = 2)
        advance(3_000)

        change { today = NewYearDay }
        assertEquals(CityScene.MIDNIGHT, stage.scene)
        assertEquals(MidnightStage.NO_SHOW, stage.seconds)

        advance(AFTER_THE_STROKES_MS)
        assertEquals(CityScene.LIVING, stage.scene)
        assertPlaying(false)

        show("topic")
        assertPlaying(true)
        assertEquals(CityScene.LIVING, stage.scene)
    }

    @Test
    fun `the app left in the background at midnight lights up at the first return`() {
        openOnNewYearEve(secondsToMidnight = 5)
        change { activity.moveTo(Lifecycle.State.CREATED) }

        advance(60_000)
        assertNoShow()

        change {
            today = NewYearDay
            activity.moveTo(Lifecycle.State.RESUMED)
        }
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertPlaying(true)
        advance(AFTER_THE_LIGHTING_MS)

        change { activity.moveTo(Lifecycle.State.CREATED) }
        change { activity.moveTo(Lifecycle.State.RESUMED) }
        assertEquals(CityScene.LIVING, stage.scene)
        assertPlaying(false)
    }

    @Test
    fun `midnight does not disturb an editor, the show waits for the way out`() {
        view = null
        openOnNewYearEve(secondsToMidnight = 3)

        advance(20_000)
        change { today = NewYearDay }
        assertStill()

        show("topic")
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertPlaying(true)
    }

    @Test
    fun `opened on January 1st, it plays once, then once per new view`() {
        mount()
        assertPlaying(true)
        assertEquals(CityScene.LIGHTING, stage.scene)
        advance(AFTER_THE_SHOW_MS)
        assertPlaying(false)
        assertEquals(CityScene.LIGHTING, stage.scene)
        advance(AFTER_THE_LIGHTING_MS)

        show("topic")
        assertPlaying(true)
        assertEquals(CityScene.LIVING, stage.scene)
        advance(AFTER_THE_SHOW_MS)

        show("flags")
        assertPlaying(false)
    }

    @Test
    fun `a view opened during the show does not extend it and keeps its own for the next time`() {
        mount()
        advance(HALF_THE_SHOW_MS)
        show("topic")
        assertPlaying(true)

        advance(HALF_THE_SHOW_MS)
        assertPlaying(false)

        show("flags")
        assertPlaying(false)
        show("topic")
        assertPlaying(true)
    }

    @Test
    fun `an editor opened in the last second leaves the whole show for the way out`() {
        openOnNewYearEve(secondsToMidnight = 1)
        assertEquals(CityScene.MIDNIGHT, stage.scene)

        show(null)
        advance(60_000)
        change { today = NewYearDay }
        assertStill()

        show("flags")
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertPlaying(true)
    }

    @Test
    fun `the app left in the last second lights up at the return, hours later`() {
        openOnNewYearEve(secondsToMidnight = 1)
        assertEquals(CityScene.MIDNIGHT, stage.scene)

        change { activity.moveTo(Lifecycle.State.CREATED) }
        assertStill()
        advance(60_000)

        change {
            today = NewYearDay
            activity.moveTo(Lifecycle.State.RESUMED)
        }
        assertEquals(CityScene.LIGHTING, stage.scene)
        assertPlaying(true)
    }

    @Test
    fun `a date set back to December 31st stops the fireworks until midnight`() {
        mount()
        assertPlaying(true)

        assertNoShowUntilTheNewMidnight()
    }

    @Test
    fun `a date set back during the twelve strokes makes them wait for midnight again`() {
        openOnNewYearEve(secondsToMidnight = 1)
        advance(2_000)
        change { today = NewYearDay }
        assertEquals(CityScene.MIDNIGHT, stage.scene)

        change { activity.moveTo(Lifecycle.State.CREATED) }

        assertNoShowUntilTheNewMidnight()
    }

    private fun assertNoShowUntilTheNewMidnight() {
        change {
            opened = Midnight.minusSeconds(10)
            origin = composeTestRule.mainClock.currentTime
            today = NewYearDay.minusDays(1)
            activity.moveTo(Lifecycle.State.RESUMED)
        }
        assertNoShowUntilTheLastSecond()
    }

    private fun assertNoShowUntilTheLastSecond() {
        while (clock.instant() < LastSecond) {
            assertNoShow()
            composeTestRule.mainClock.advanceTimeByFrame()
        }
        advance(A_FEW_FRAMES_MS)

        assertEquals(CityScene.MIDNIGHT, stage.scene)
    }

    @Test
    fun `a rotation does not replay it, a new launch does`() {
        mount()
        advance(AFTER_THE_SHOW_MS)

        change { recreations++ }
        assertPlaying(false)
        assertEquals(CityScene.LIVING, stage.scene)

        change { activity = NewActivity() }
        assertPlaying(true)
        assertEquals(CityScene.LIGHTING, stage.scene)
    }

    @Test
    fun `an editor stops it`() {
        mount()

        show(null)

        assertStill()
    }

    @Test
    fun `the living city rests between two turns`() {
        mount()
        advance(AFTER_THE_LIGHTING_MS)

        val drawn = buildSet {
            repeat(LIVING_FRAMES) {
                composeTestRule.mainClock.advanceTimeByFrame()
                add(stage.sceneSeconds)
            }
        }

        // Every frame would make as many instants as frames.
        assertTrue("${drawn.size}", drawn.size in 10..LIVING_FRAMES / 4)
    }

    @Test
    fun `it lets touches through`() {
        mount()

        composeTestRule.onNodeWithText("Tap").performTouchInput { click() }

        assertPlaying(true)
        assertEquals(1, taps)
    }

    @Test
    fun `a refused look plays nothing, at midnight either`() {
        openOnNewYearEve(secondsToMidnight = 2, ThemeColorPreferences(christmasSweater = false))

        advance(5_000)
        assertStill()

        change { today = NewYearDay }
        assertStill()
    }

    @Test
    fun `without system animations the city stays still, at midnight either`() {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        openOnNewYearEve(secondsToMidnight = 2)

        advance(5_000)
        assertStill()

        change { today = NewYearDay }
        assertStill()
    }

    @Test
    fun `no flake falls on the night city`() {
        mount()

        composeTestRule.onNodeWithTag(CHRISTMAS_SNOWFALL_TAG).assertDoesNotExist()
    }

    @Test
    fun `the sweater chosen for January 2nd brings its flakes back, not the fireworks`() {
        today = NewYearDay.plusDays(1)
        mount(ThemeColorPreferences(christmasSweater = true))

        assertPlaying(false)
        composeTestRule.onNodeWithTag(CHRISTMAS_SNOWFALL_TAG).assertExists()
    }

    private fun openOnNewYearEve(
        secondsToMidnight: Long,
        preferences: ThemeColorPreferences = ThemeColorPreferences(),
    ) {
        today = NewYearDay.minusDays(1)
        mount(preferences, opened = Midnight.minusSeconds(secondsToMidnight))
    }

    private fun mount(
        preferences: ThemeColorPreferences = ThemeColorPreferences(),
        opened: Instant = Midnight.plusSeconds(36_000),
    ) {
        this.opened = opened
        origin = composeTestRule.mainClock.currentTime
        clock = object : Clock() {
            override fun getZone(): ZoneId = Paris
            override fun withZone(zone: ZoneId): Clock = error("The forum has one zone")
            override fun instant(): Instant =
                this@NewYearFireworksTest.opened.plusMillis(composeTestRule.mainClock.currentTime - origin)
        }
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalViewModelStoreOwner provides activity,
                LocalLifecycleOwner provides activity,
            ) {
                key(recreations, activity) {
                    RedfaceTheme(themeColorPreferences = preferences, today = today) {
                        stage = LocalMidnightStage.current
                        Box(Modifier.fillMaxSize()) {
                            Button(onClick = { taps++ }) { Text("Tap") }
                            ChristmasSnowfall(view)
                            NewYearFireworks(view, today, clock)
                        }
                    }
                }
            }
        }
        advance(A_FEW_FRAMES_MS)
    }

    private fun show(next: String?) = change { view = next }

    private fun change(block: () -> Unit) {
        composeTestRule.runOnUiThread(block)
        // Nothing is animating between two shows: let the state write land before moving the clock.
        composeTestRule.waitForIdle()
        advance(A_FEW_FRAMES_MS)
    }

    private fun advance(millis: Long) {
        composeTestRule.mainClock.advanceTimeBy(millis)
        composeTestRule.waitForIdle()
    }

    private fun assertPlaying(expected: Boolean) {
        val node = composeTestRule.onNodeWithTag(NEW_YEAR_FIREWORKS_TAG)
        if (expected) node.assertExists() else node.assertDoesNotExist()
    }

    private fun assertStill() {
        assertNoShow()
        assertEquals(CityScene.STILL, stage.scene)
    }

    /** The city may live in the bar, nothing is drawn over the screen. */
    private fun assertNoShow() {
        assertPlaying(false)
        assertNotEquals(CityScene.MIDNIGHT, stage.scene)
        assertEquals(MidnightStage.NO_SHOW, stage.seconds)
    }

    private class NewActivity : ViewModelStoreOwner, LifecycleOwner {
        override val viewModelStore = ViewModelStore()
        override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }

        fun moveTo(state: Lifecycle.State) {
            lifecycle.currentState = state
        }
    }

    private companion object {
        val Paris: ZoneId = ZoneId.of("Europe/Paris")
        val NewYearDay: LocalDate = LocalDate.of(2027, 1, 1)
        val Midnight: Instant = NewYearDay.atStartOfDay(Paris).toInstant()
        val LastSecond: Instant = Instant.parse("2026-12-31T22:59:59Z")
        const val A_FEW_FRAMES_MS = 500L
        const val HALF_THE_SHOW_MS = 2_700L
        const val AFTER_THE_SHOW_MS = 5_500L
        const val AFTER_THE_LIGHTING_MS = 10_000L
        const val AFTER_THE_STROKES_MS = 12_000L
        const val A_TURN_MS = 4_000L

        /** Two turns. */
        const val LIVING_FRAMES = 500
    }
}

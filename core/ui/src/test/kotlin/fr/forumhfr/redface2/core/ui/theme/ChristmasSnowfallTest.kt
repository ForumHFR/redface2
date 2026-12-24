package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class ChristmasSnowfallTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var view by mutableStateOf<String?>("flags")
    private var taps = 0

    @Test
    fun `flakes stop after five seconds and come back only for a new view`() {
        mount(sweater = true)
        assertSnowing(true)

        advance(AFTER_THE_FALL_MS)
        assertSnowing(false)

        show("topic")
        assertSnowing(true)
        advance(AFTER_THE_FALL_MS)

        show("flags")
        assertSnowing(false)
    }

    @Test
    fun `going back to a view already seen stops the fall`() {
        mount(sweater = true)
        show("topic")
        assertSnowing(true)

        show("flags")

        assertSnowing(false)
    }

    @Test
    fun `flakes let touches through`() {
        mount(sweater = true)

        composeTestRule.onNodeWithText("Tap").performTouchInput { click() }

        assertSnowing(true)
        assertEquals(1, taps)
    }

    @Test
    fun `an editor clears the flakes`() {
        mount(sweater = true)

        show(null)

        assertSnowing(false)
    }

    @Test
    fun `nothing falls without the sweater`() {
        mount(sweater = false)

        assertSnowing(false)
    }

    private fun mount(sweater: Boolean) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            RedfaceTheme(
                themeColorPreferences = ThemeColorPreferences(christmasSweater = sweater),
                today = LocalDate.of(2026, 12, 24),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Button(onClick = { taps++ }) { Text("Tap") }
                    ChristmasSnowfall(view)
                }
            }
        }
        advance(A_FEW_FRAMES_MS)
    }

    private fun show(next: String?) {
        composeTestRule.runOnUiThread { view = next }
        // Nothing is animating between two falls: let the state write land before moving the clock.
        composeTestRule.waitForIdle()
        advance(A_FEW_FRAMES_MS)
    }

    private fun advance(millis: Long) {
        composeTestRule.mainClock.advanceTimeBy(millis)
        composeTestRule.waitForIdle()
    }

    private fun assertSnowing(expected: Boolean) {
        val node = composeTestRule.onNodeWithTag(CHRISTMAS_SNOWFALL_TAG)
        if (expected) node.assertExists() else node.assertDoesNotExist()
    }

    private companion object {
        const val A_FEW_FRAMES_MS = 100L
        const val AFTER_THE_FALL_MS = 5_500L
    }
}

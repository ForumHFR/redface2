package fr.forumhfr.redface2.core.ui.loader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.testing.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** #738 — the pull puck at three moments of the gesture, over-pull included, then while refreshing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class RedfacePullPuckRoborazziTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun light() = capture(darkTheme = false, amoledTheme = false, name = "light")

    @Test
    fun dark() = capture(darkTheme = true, amoledTheme = false, name = "dark")

    @Test
    fun amoled() = capture(darkTheme = true, amoledTheme = true, name = "amoled")

    private fun capture(darkTheme: Boolean, amoledTheme: Boolean, name: String) {
        // The refresh ring never stops: a still clock keeps its first frame.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RedfaceTheme(darkTheme = darkTheme, amoledTheme = amoledTheme) {
                Surface(modifier = Modifier.testTag(SHEET_TAG), color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf(0.3f, 0.7f, 1.2f).forEach { pull -> RedfacePullPuck(progress = { pull }) }
                        RedfacePullPuck(progress = { 1f }, refreshing = true)
                    }
                }
            }
        }
        compose.onNodeWithTag(SHEET_TAG).captureRoboImage("src/test/screenshots/pull_puck_$name.png")
    }

    private companion object {
        const val SHEET_TAG = "pull_puck_sheet"
    }
}

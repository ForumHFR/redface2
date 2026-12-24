package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.topBarBackground
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class PullPuckLayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `the puck shows through the usual transparent bar`() {
        mount(sweater = false)

        assertEquals(Color.Blue, centrePixel())
    }

    @Test
    fun `the puck is drawn above the opaque knitted bar`() {
        mount(sweater = true)

        assertEquals(Color.Blue, centrePixel())
    }

    private fun mount(sweater: Boolean) {
        composeTestRule.setContent {
            RedfaceTheme(
                darkTheme = false,
                themeColorPreferences = ThemeColorPreferences(christmasSweater = sweater),
                today = LocalDate.of(2026, 12, 24),
            ) {
                PullPuckHost(Modifier.size(200.dp, 60.dp).testTag(HOST_TAG)) {
                    Box(
                        Modifier
                            .zIndex(1f)
                            .fillMaxWidth()
                            .height(60.dp)
                            .topBarBackground(SolidColor(Color.Transparent)),
                    )
                    PullPuckSlot {
                        Box(Modifier.align(Alignment.Center).size(40.dp).background(Color.Blue))
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun centrePixel(): Color {
        val pixels = composeTestRule.onNodeWithTag(HOST_TAG).captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }

    private companion object {
        const val HOST_TAG = "pull_puck_host"
    }
}

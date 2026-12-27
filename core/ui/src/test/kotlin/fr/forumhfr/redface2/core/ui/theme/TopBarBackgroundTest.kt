package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** #738 — an alpha applied while drawing gives the same fade as a gradient rebuilt with that alpha. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class TopBarBackgroundTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the drawn alpha matches a gradient built with it`() {
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                Row {
                    alphas.forEach { alpha ->
                        Column {
                            Box(Modifier.size(20.dp, 60.dp).background(Color.Red).testTag("rebuilt-$alpha")) {
                                Box(Modifier.fillMaxSize().background(scrim(alpha)))
                            }
                            Box(Modifier.size(20.dp, 60.dp).background(Color.Red).testTag("drawn-$alpha")) {
                                Box(Modifier.fillMaxSize().topBarBackground(scrim(1f)) { alpha })
                            }
                        }
                    }
                }
            }
        }

        alphas.forEach { alpha ->
            val rebuilt = pixels("rebuilt-$alpha")
            val drawn = pixels("drawn-$alpha")
            assertEquals("same height", rebuilt.height, drawn.height)
            for (y in 0 until rebuilt.height) {
                val expected = rebuilt[rebuilt.width / 2, y]
                val actual = drawn[drawn.width / 2, y]
                assertEquals("alpha $alpha, row $y, red", expected.red, actual.red, ROUNDING)
                assertEquals("alpha $alpha, row $y, green", expected.green, actual.green, ROUNDING)
                assertEquals("alpha $alpha, row $y, blue", expected.blue, actual.blue, ROUNDING)
            }
        }
    }

    private fun scrim(alpha: Float) = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = alpha),
        0.5f to Color.White.copy(alpha = alpha),
        1.0f to Color.White.copy(alpha = 0f),
    )

    private fun pixels(tag: String): PixelMap = compose.onNodeWithTag(tag).captureToImage().toPixelMap()

    private companion object {
        val alphas = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

        /** Two 8-bit steps: both paths round on their own. */
        const val ROUNDING = 2.1f / 255f
    }
}

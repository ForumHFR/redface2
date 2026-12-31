package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.icon.RedfaceVectorIcon
import fr.forumhfr.redface2.core.ui.loader.RedfaceFace
import fr.forumhfr.redface2.core.ui.post.ReadingPostHeaderColors
import fr.forumhfr.redface2.core.ui.post.highlightedPostHeaderColors
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.testing.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class NewYearRoborazziTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun cityOnALightTheme() = capture("new_year_light")

    @Test
    fun cityOnAnAmoledTheme() = capture(
        name = "new_year_amoled",
        preferences = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.AMOLED),
        darkTheme = true,
    )

    @Test
    @Config(sdk = [34], qualifiers = "w840dp-h400dp-xhdpi")
    fun cityOnATablet() = capture("new_year_tablet")

    /** Folded by scrolling, then a title on several lines: the front row follows the lower edge. */
    @Test
    fun cityOfAFoldedAndOfATallBar() {
        composeTestRule.setContent {
            RedfaceTheme(today = LocalDate.of(2026, 12, 31)) {
                Column(
                    Modifier.fillMaxWidth().testTag(SAMPLE_TAG),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SeasonalTopBar {}
                    SeasonalTopBar { Box(Modifier.height(112.dp)) }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SAMPLE_TAG).captureRoboImage("src/test/screenshots/new_year_heights.png")
    }

    /** Pixels on the third firework, fine lines on the finale. */
    @Test
    fun fireworksInPixels() = capture("new_year_fireworks_pixels", seconds = 2.2f)

    @Test
    fun fireworksInFineLines() = capture("new_year_fireworks_fine", darkTheme = true, seconds = 3.7f)

    /** The lights have left the clock and not reached the edges. */
    @Test
    fun cityLightingUp() = capture("new_year_lighting", scene = CityScene.LIGHTING, seconds = 3.4f)

    /** A new firework opens in the sky, up to the status bar, among other windows than at rest. */
    @Test
    fun cityLiving() = capture("new_year_living", scene = CityScene.LIVING, seconds = 21.9f)

    /** Five strokes in, the waves are still made of pixels on the left. */
    @Test
    fun strokesOfMidnight() = capture("new_year_strokes", scene = CityScene.MIDNIGHT, seconds = 2.8f)

    @Test
    fun goldRainAfterTheLastStroke() =
        capture("new_year_rain", darkTheme = true, scene = CityScene.MIDNIGHT, seconds = 6.9f)

    /** [seconds] into the fireworks, or into [scene] when it is given. */
    private fun capture(
        name: String,
        preferences: ThemeColorPreferences = ThemeColorPreferences(),
        darkTheme: Boolean = false,
        scene: CityScene = CityScene.STILL,
        seconds: Float = MidnightStage.NO_SHOW,
    ) {
        composeTestRule.setContent {
            RedfaceTheme(
                darkTheme = darkTheme,
                themeColorPreferences = preferences,
                today = LocalDate.of(2026, 12, 31),
            ) {
                val stage = LocalMidnightStage.current
                val dye = LocalSeasonalDye.current!!
                val density = LocalDensity.current
                val width = LocalWindowInfo.current.containerSize.width
                SideEffect {
                    // Nobody paints the layers here, and without them the bar stays still.
                    if (scene != CityScene.STILL) stage.city(width, statusBar = 0, density, dye).paintLayers()
                    stage.scene = scene
                    if (scene == CityScene.STILL) stage.seconds = seconds else stage.sceneSeconds = seconds
                }
                Box(Modifier.fillMaxSize().testTag(SAMPLE_TAG)) {
                    Sample()
                    if (seconds >= 0) FireworksCanvas(stage, dark = darkTheme)
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SAMPLE_TAG).captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable
    private fun Sample() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeasonalTopBar {
                    TopAppBar(
                        colors = seasonalTopAppBarColors(),
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        title = {
                            Column {
                                Text("[Blabla] Bonne année HFR", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Page 2027 / 2027",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        actions = { RedfaceVectorIcon(resId = R.drawable.ic_search) },
                    )
                }
                RedfaceFace(Modifier.size(96.dp))
                Header("lecteur42", postHeaderColors(PostHeaderEmphasis.SUBTLE))
                Header("Dernier message lu", highlightedPostHeaderColors())
                Header("En-tête vif", postHeaderColors(PostHeaderEmphasis.VIVID))
                Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Répondre", Modifier.padding(16.dp))
                }
                Text("Accent", color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    @Composable
    private fun Header(text: String, colors: ReadingPostHeaderColors) {
        Surface(Modifier.fillMaxWidth(), color = colors.containerColor, contentColor = colors.contentColor) {
            Text(text, Modifier.padding(12.dp))
        }
    }

    private companion object {
        const val SAMPLE_TAG = "new_year_sample"
    }
}

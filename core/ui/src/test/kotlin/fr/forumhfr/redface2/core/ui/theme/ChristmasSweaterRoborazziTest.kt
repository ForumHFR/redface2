package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.icon.RedfaceVectorIcon
import fr.forumhfr.redface2.core.ui.loader.RedfaceFace
import fr.forumhfr.redface2.testing.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class ChristmasSweaterRoborazziTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sweater = ThemeColorPreferences(christmasSweater = true)

    @Test
    fun sweaterOnALightTheme() {
        mount(sweater, darkTheme = false, today = InSeason)

        composeTestRule.onNodeWithTag(CHRISTMAS_SWEATER_HEM_TAG).assertExists()
        composeTestRule.onNodeWithTag(SAMPLE_TAG).captureRoboImage("src/test/screenshots/christmas_sweater_light.png")
    }

    @Test
    fun sweaterOnAnAmoledTheme() {
        mount(sweater.copy(darkSurfaceTone = DarkSurfaceTone.AMOLED), darkTheme = true, today = InSeason)

        composeTestRule.onNodeWithTag(SAMPLE_TAG).captureRoboImage("src/test/screenshots/christmas_sweater_amoled.png")
    }

    @Test
    fun nothingIsDecoratedOnceTheSeasonIsOver() {
        mount(sweater, darkTheme = false, today = LocalDate.of(2027, 1, 7))

        composeTestRule.onNodeWithTag(CHRISTMAS_SWEATER_HEM_TAG).assertDoesNotExist()
    }

    @Test
    fun nothingIsDecoratedWithoutTheOptIn() {
        mount(ThemeColorPreferences(), darkTheme = false, today = InSeason)

        composeTestRule.onNodeWithTag(CHRISTMAS_SWEATER_HEM_TAG).assertDoesNotExist()
    }

    private fun mount(preferences: ThemeColorPreferences, darkTheme: Boolean, today: LocalDate) {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = darkTheme, themeColorPreferences = preferences, today = today) { Sample() }
        }
        composeTestRule.waitForIdle()
    }

    @Composable
    private fun Sample() {
        Surface(Modifier.fillMaxWidth().testTag(SAMPLE_TAG), color = MaterialTheme.colorScheme.background) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChristmasTopBar {
                    TopAppBar(
                        title = {
                            Column {
                                Text("Cuire une dinde sans four", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Page 12 / 12",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        actions = { RedfaceVectorIcon(resId = R.drawable.ic_search) },
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .topBarBackground(SolidColor(Color.Transparent)),
                )
                RedfaceFace(Modifier.size(96.dp))
                Text("Accent", color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    private companion object {
        const val SAMPLE_TAG = "christmas_sample"
        val InSeason: LocalDate = LocalDate.of(2026, 12, 24)
    }
}

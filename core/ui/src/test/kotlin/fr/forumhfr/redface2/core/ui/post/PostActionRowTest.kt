package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostActionRowTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `footer text has the same pixels in every gesture mode`() =
        assertGestureParity(format = PostActionFormat.TEXT, inHeader = false)

    @Test
    fun `header text has the same pixels in every gesture mode`() =
        assertGestureParity(format = PostActionFormat.TEXT, inHeader = true)

    @Test
    fun `icons have the same pixels in every gesture mode`() =
        assertGestureParity(format = PostActionFormat.ICONS, inHeader = true)

    private fun assertGestureParity(format: PostActionFormat, inHeader: Boolean) {
        val live = PostActions(onQuote = {}, onToggleMultiQuote = {}, onEdit = {})
        val actions = mutableStateOf(live)
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Surface {
                    PostActionRow(
                        actions = actions.value,
                        format = format,
                        modifier = Modifier.fillMaxWidth().testTag("actions"),
                        inHeader = inHeader,
                    )
                }
            }
        }

        val row = compose.onNodeWithTag("actions")
        val idle = row.captureToImage().asAndroidBitmap()
        compose.runOnIdle { actions.value = live.copy(interactive = false) }
        assertTrue("Projected buttons preserve the live pixels", idle.sameAs(row.captureToImage().asAndroidBitmap()))
        compose.runOnIdle { actions.value = live.copy(quoteLongPress = PostQuoteLongPress("Open editor") {}) }
        assertTrue("Long press preserves the live pixels", idle.sameAs(row.captureToImage().asAndroidBitmap()))
    }
}

package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.PseudoSheen
import fr.forumhfr.redface2.core.ui.theme.pseudoSheenColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #221 — render contract of the shared leaf that applies `rememberCreatorPseudoBrush` to a pseudo. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreatorPseudoTextTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `creator pseudo renders through the shared gold-sheen leaf`() {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CreatorPseudoText(author = "XaTriX")
            }
        }

        composeTestRule.onNodeWithTag(CREATOR_PSEUDO_TEXT_TAG).assertIsDisplayed()
        val pseudo = composeTestRule.onNodeWithText("XaTriX").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        val readLayout = requireNotNull(
            pseudo.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action,
        )
        assertTrue("the Text layout must be readable", readLayout(layouts))
        assertNotNull(
            "the shared creator leaf must apply the gold-sheen brush",
            layouts.single().layoutInput.style.brush,
        )
    }

    @Test
    fun `colour override is opaque and removes the gold brush`() {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CreatorPseudoText(author = "XaTriX", colorOverride = Color.White)
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        val readLayout = requireNotNull(
            composeTestRule.onNodeWithText("XaTriX")
                .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action,
        )
        assertTrue("the Text layout must be readable", readLayout(layouts))
        val style = layouts.single().layoutInput.style
        assertEquals(Color.White, style.color)
        assertEquals(1f, style.color.alpha, 0f)
        assertNull("a brush would override the requested moderation colour", style.brush)
    }

    @Test
    fun `the metal painted on a band is the one computed for that band`() {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        val previousScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val bands = listOf(Color(0xFF1B6B3F), Color(0xFFFFB3B1))
        var band by mutableStateOf(bands.first())
        try {
            // Without motion the brush is a fixed base, highlight, base gradient that can be compared.
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            composeTestRule.setContent {
                RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                    PostIdentityBand(containerColor = band, contentColor = Color.White) {
                        CreatorPseudoText(author = "XaTriX")
                    }
                }
            }

            bands.forEach { expected ->
                composeTestRule.runOnIdle { band = expected }
                composeTestRule.waitForIdle()
                val metal = pseudoSheenColors(PseudoSheen.GOLD, expected)
                val layouts = mutableListOf<TextLayoutResult>()
                val readLayout = requireNotNull(
                    composeTestRule.onNodeWithText("XaTriX")
                        .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action,
                )
                assertTrue(readLayout(layouts))
                assertEquals(
                    Brush.linearGradient(listOf(metal.base, metal.highlight, metal.base)),
                    layouts.single().layoutInput.style.brush,
                )
            }
        } finally {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
        }
    }
}

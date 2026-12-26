package fr.forumhfr.redface2.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.testing.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class SettingsPostActionsRoborazziTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun bothTextAt360Dp() {
        val state = mutableStateOf(SettingsState(postActions = PostActionPreferences(PostActionPlacement.BOTH)))
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Column(
                    Modifier.testTag(SETTINGS_TAG).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PostActionsSettings(state.value) { intent ->
                        val preferences = state.value.postActions
                        val updated = when (intent) {
                            is SettingsIntent.PostActionPlacementChanged ->
                                preferences.copy(placement = intent.placement)
                            is SettingsIntent.PostActionFormatChanged ->
                                preferences.copy(format = intent.format)
                            is SettingsIntent.QuotesReplaceReplyChanged ->
                                preferences.copy(quotesReplaceReply = intent.enabled)
                            else -> preferences
                        }
                        state.value = state.value.copy(postActions = updated)
                    }
                }
            }
        }
        val previewQuote = hasText("Citer") and hasAnyAncestor(hasTestTag(SETTINGS_TAG))
        val actions = compose.onAllNodes(previewQuote, useUnmergedTree = true)
        actions.assertCountEquals(2)
        val clickable = hasClickAction()
        compose.onAllNodes(previewQuote and (clickable or hasAnyAncestor(clickable)), useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onNodeWithText("Icônes").performClick().assertIsSelected()
        actions.assertCountEquals(0)
        compose.onNodeWithText("Texte").performClick().assertIsSelected()
        actions.assertCountEquals(2)
        compose.onNodeWithText("En haut").performClick().assertIsSelected()
        actions.assertCountEquals(1)
        compose.onNodeWithText("Les deux").performClick().assertIsSelected()
        actions.assertCountEquals(2)
        listOf("Modifier", "+ Citer", "Citer").forEach { label ->
            val buttons = compose.onAllNodes(
                hasText(label) and hasAnyAncestor(hasTestTag(SETTINGS_TAG)),
                useUnmergedTree = true,
            )
            buttons.assertCountEquals(2)
            assertEquals(
                buttons[0].getUnclippedBoundsInRoot().left,
                buttons[1].getUnclippedBoundsInRoot().left,
            )
        }

        compose.onNodeWithTag(SETTINGS_TAG)
            .captureRoboImage(filePath = "src/test/screenshots/settings_post_actions_both_text_360dp.png")
    }

    @Test
    fun `the preview date uses the content colour of a vivid header`() {
        var expected = Color.Unspecified
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                expected = postHeaderColors(PostHeaderEmphasis.VIVID).contentColor
                Column {
                    PostActionsSettings(
                        SettingsState(
                            themeColorPreferences = ThemeColorPreferences(
                                postHeaderEmphasis = PostHeaderEmphasis.VIVID,
                            ),
                        ),
                    ) {}
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        val date = compose.onNodeWithText("29/12 12", substring = true, useUnmergedTree = true)
        requireNotNull(date.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action)(layouts)
        assertEquals(expected, layouts.single().layoutInput.style.color)
    }

    private companion object {
        const val SETTINGS_TAG = "post_actions_settings"
    }
}

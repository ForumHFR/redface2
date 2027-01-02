package fr.forumhfr.redface2.feature.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
class SettingsDisplayPostLineSpacingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `the preview follows the pending choice and rolls back with the group on failure`() {
        val commit = CompletableDeferred<Unit>()
        val repository = SettingsViewModelTest.FakeUserPreferencesRepository()
        repository.emitFontScale(FontScalePreference.S)
        repository.postLineSpacingCommitGate = commit
        val viewModel = SettingsViewModel(
            userPreferencesRepository = repository,
            topicCacheMaintenance = mockk(),
            imageCacheMaintenance = mockk(),
            privateMessageContentCache = mockk {
                every { observeEnabled() } returns flowOf(false)
                every { observePurgePending() } returns flowOf(false)
            },
            launcherIconController = mockk(),
        )
        try {
            compose.setContent {
                RedfaceTheme(reading = ReadingDisplaySettings(fontScale = FontScalePreference.S)) {
                    SettingsDisplayScreen(onBack = {}, viewModel = viewModel)
                }
            }
            compose.onNodeWithText("Normal").performScrollTo().assertIsSelected()
            val normal = preview()
            assertTrue(normal.lineCount >= 3)
            assertEquals(18.sp, normal.layoutInput.style.lineHeight)
            val text = normal.layoutInput.text.text
            compose.onAllNodesWithContentDescription("Exemple de message. $text").assertCountEquals(1)
            compose.onNodeWithText(text).assertDoesNotExist()

            compose.onNodeWithText("Aéré").performClick().assertIsSelected()
            for (choice in listOf("Serré", "Normal", "Aéré")) {
                compose.onNodeWithText(choice).assertIsNotEnabled()
            }
            assertEquals(listOf(PostLineSpacing.AIRY), repository.postLineSpacingWrites)
            assertEquals(PostLineSpacing.NORMAL, repository.postLineSpacing.value)
            val airy = preview()
            assertEquals((18f * 1.15f).sp, airy.layoutInput.style.lineHeight)
            assertTrue(airy.size.height > normal.size.height)

            compose.runOnIdle { commit.completeExceptionally(IllegalStateException("Write failed")) }
            compose.onNodeWithText("Impossible de mémoriser l'interligne. Réessayez.").assertExists()
            compose.onNodeWithText("Normal").assertIsEnabled().assertIsSelected()
            assertEquals(normal.size, preview().size)

            repository.postLineSpacingCommitGate = null
            compose.onNodeWithText("Serré").performClick().assertIsSelected()
            assertTrue(preview().size.height < normal.size.height)
            assertEquals(PostLineSpacing.TIGHT, repository.postLineSpacing.value)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    private fun preview(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Bonjour à tous", substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

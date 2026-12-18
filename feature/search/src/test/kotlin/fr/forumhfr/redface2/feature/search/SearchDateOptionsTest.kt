package fr.forumhfr.redface2.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w412dp-h900dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class SearchDateOptionsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `cancelling an edited date keeps the selected chip and emits no intent`() {
        val intents = mutableListOf<SearchIntent>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchContent(
                    state = SearchUiState(dateFilter = SearchDateFilter.From(LocalDate.of(2025, 1, 1))),
                    onIntent = { intents.add(it) },
                    onOpenTopic = {},
                )
            }
        }

        val chip = compose.onNodeWithContentDescription("Date de publication : À partir du 01/01/2025")
        compose.onNodeWithText("À partir du 01/01/2025").assertExists()
        chip.assertIsSelected().performClick()
        compose.onNodeWithText("15 janvier", substring = true).performClick()
        compose.onNodeWithText("Annuler").performClick()

        chip.assertIsSelected()
        compose.runOnIdle { assertTrue(intents.isEmpty()) }
    }

    @Test
    fun `the calendar disables future days and confirmation updates the chip`() {
        compose.setContent {
            var filter by remember { mutableStateOf<SearchDateFilter>(SearchDateFilter.All) }
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchDateOptions(
                    dateFilter = filter,
                    onDateFilterSelected = { filter = it },
                    today = LocalDate.of(2025, 1, 15),
                )
            }
        }

        compose.onNodeWithText("Le…").performClick()
        compose.onNodeWithText("16 janvier", substring = true).assertIsNotEnabled()
        compose.onNodeWithText("14 janvier", substring = true).assertIsEnabled().performClick()
        compose.onNodeWithText("Valider").performClick()

        compose.onNodeWithText("Le 14/01/2025").assertExists()
        compose.onNodeWithContentDescription("Date de publication : Le 14/01/2025").assertIsSelected()
    }
}

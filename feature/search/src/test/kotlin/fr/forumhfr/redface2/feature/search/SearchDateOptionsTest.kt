package fr.forumhfr.redface2.feature.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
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
    fun `cancelling an edited date closes the dialog and restores the original date on reopen`() {
        val initialFilter = SearchDateFilter.From(LocalDate.of(2025, 1, 1))
        val intents = mutableListOf<SearchIntent>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchContent(
                    state = SearchUiState(dateFilter = initialFilter),
                    onIntent = { intents.add(it) },
                    onOpenTopic = {},
                )
            }
        }

        val chip = compose.onNodeWithContentDescription("Date de publication : À partir du 01/01/2025")
        chip.assertIsSelected().performClick()
        val dialog = compose.onNode(isDialog())
        dialog.assertExists()
        compose.onNodeWithText("15 janvier", substring = true).performClick()
        compose.onNodeWithText("Annuler").performClick()

        dialog.assertDoesNotExist()
        chip.assertIsSelected()
        compose.runOnIdle { assertTrue(intents.isEmpty()) }

        chip.performClick()
        dialog.assertExists()
        compose.onNodeWithText("Valider").performClick()

        compose.runOnIdle {
            assertEquals(listOf(SearchIntent.DateFilterSelected(initialFilter)), intents)
        }
    }

    @Test
    fun `the calendar disables future days and confirmation updates the chip`() {
        compose.setContent {
            var filter by remember { mutableStateOf<SearchDateFilter>(SearchDateFilter.All) }
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchDateOptions(
                    dateFilter = filter,
                    onDateFilterSelected = { filter = it },
                    clock = Clock.fixed(Instant.parse("2025-01-15T12:00:00Z"), ZoneOffset.UTC),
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

    @Test
    fun `midnight in Paris updates the open calendar without resetting the selected day`() {
        var now = Instant.parse("2025-01-15T22:59:59Z")
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId): Clock = Clock.fixed(instant(), zone)
            override fun instant(): Instant = now
        }
        val selections = mutableListOf<SearchDateFilter>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchDateOptions(
                    dateFilter = SearchDateFilter.All,
                    onDateFilterSelected = { selections.add(it) },
                    clock = clock,
                )
            }
        }

        val dayChip = compose.onNodeWithText("Le…")
        dayChip.performClick()
        val january16 = compose.onNodeWithText("16 janvier", substring = true)
        january16.assertIsNotEnabled()
        compose.onNodeWithText("14 janvier", substring = true).performClick()
        compose.runOnIdle { now = Instant.parse("2025-01-15T23:00:00Z") }
        compose.mainClock.advanceTimeBy(1_100)

        january16.assertIsEnabled()
        compose.onNodeWithText("17 janvier", substring = true).assertIsNotEnabled()
        compose.onNodeWithText("Valider").performClick()

        compose.runOnIdle {
            assertEquals(listOf(SearchDateFilter.On(LocalDate.of(2025, 1, 14))), selections)
        }
        dayChip.performClick()
        january16.assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "fr-rFR-w760dp-h360dp-land-xxhdpi")
    fun `the date filter is reachable by scrolling the compact form at a large font scale`() {
        val intents = mutableListOf<SearchIntent>()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
                RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                    SearchContent(
                        state = SearchUiState(),
                        onIntent = { intents.add(it) },
                        onOpenTopic = {},
                    )
                }
            }
        }

        val dateChip = compose.onNodeWithContentDescription("Date de publication : Toutes dates")
        dateChip.assertIsNotDisplayed()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performTouchInput { swipeUp() }
        dateChip.assertIsDisplayed().performClick()

        compose.runOnIdle {
            assertEquals(listOf(SearchIntent.DateFilterSelected(SearchDateFilter.All)), intents)
        }
    }
}

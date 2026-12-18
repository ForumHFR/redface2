package fr.forumhfr.redface2.feature.search

import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.model.search.SearchPivotCategory
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class SearchContentTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "fr-rFR-w360dp-h640dp-xxhdpi")
    fun `the date chip can be scrolled above the open keyboard`() {
        val intents = mutableListOf<SearchIntent>()
        lateinit var hostView: View
        lateinit var density: Density
        var imeBottom = 0
        compose.setContent {
            val view = LocalView.current
            val currentDensity = LocalDensity.current
            val keyboardBottom = WindowInsets.ime.getBottom(currentDensity)
            SideEffect {
                hostView = view
                density = currentDensity
                imeBottom = keyboardBottom
            }
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchContent(SearchUiState(), { intents.add(it) }, onOpenTopic = {})
            }
        }

        val field = compose.onNodeWithText("Mot-clé recherché")
        field.performClick().assertIsFocused()
        val keyboardHeight = 360.dp
        val keyboardHeightPx = with(density) { keyboardHeight.roundToPx() }
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals(360.dp, root.width)
        assertEquals(640.dp, root.height)
        compose.runOnIdle {
            ViewCompat.dispatchApplyWindowInsets(
                hostView,
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardHeightPx))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build(),
            )
        }
        compose.runOnIdle { assertEquals(keyboardHeightPx, imeBottom) }
        assertEquals(root, compose.onRoot().getUnclippedBoundsInRoot())

        val keyboardTop = root.bottom - keyboardHeight
        val form = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        assertTrue("The IME must bound the form's viewport", form.getUnclippedBoundsInRoot().bottom <= keyboardTop)
        val dateChip = compose.onNodeWithContentDescription("Date de publication : Toutes dates").assertIsNotDisplayed()
        // The chip's nearest scrollable ancestor is horizontal. Swipe the form to reveal the date row.
        form.performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals("Scrolling must keep the IME open", keyboardHeightPx, imeBottom) }
        val chipBounds = dateChip.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals("The whole chip must be visible", chipBounds, dateChip.getBoundsInRoot())
        assertTrue("The chip must fit above the IME", chipBounds.bottom <= keyboardTop)
        dateChip.performTouchInput { click() }

        compose.runOnIdle { assertEquals(listOf(SearchIntent.DateFilterSelected(SearchDateFilter.All)), intents) }
    }

    @Test
    fun `the pivot keeps its scroll across form modes and reveals the selection after a new search`() {
        val hardware = SearchPivotCategory(1, "Hardware", isSelected = true)
        val discussions = SearchPivotCategory(12, "Discussions", isSelected = false)
        val categories = listOf(hardware) +
            (2..11).map { SearchPivotCategory(it, "Category $it", isSelected = false) } +
            discussions
        val state = mutableStateOf(
            SearchUiState(
                query = "android",
                selectedCategory = hardware,
                pivotCategories = categories,
                hasSearched = true,
                formCollapsed = true,
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchContent(
                    state = state.value,
                    onIntent = { intent ->
                        state.value = when (intent) {
                            SearchIntent.EditCriteria -> state.value.copy(formCollapsed = false)
                            SearchIntent.CategorySelected(discussions) -> state.value.copy(
                                selectedCategory = discussions,
                                formCollapsed = true,
                            )
                            else -> error("Unexpected intent: $intent")
                        }
                    },
                    onOpenTopic = {},
                )
            }
        }

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performScrollToIndex(categories.lastIndex)
        val lastChip = compose.onNodeWithText(discussions.label).assertIsDisplayed()
        compose.onNodeWithText("Modifier").performClick()
        lastChip.assertIsDisplayed().performClick()
        compose.onNodeWithText("Modifier").assertIsDisplayed()
        lastChip.assertIsDisplayed()

        // A fast global search can replace the result without rendering the loading state.
        compose.runOnIdle {
            state.value = state.value.copy(query = "kotlin", selectedCategory = hardware)
        }
        compose.onNodeWithText(hardware.label).assertIsDisplayed()
    }

    @Test
    fun `resubmitting the same global search reveals the scrolled away selection`() {
        val hardware = SearchPivotCategory(1, "Hardware", isSelected = true)
        val categories = listOf(hardware) +
            (2..12).map { SearchPivotCategory(it, "Category $it", isSelected = false) }
        val state = mutableStateOf(
            SearchUiState(
                query = "android",
                selectedCategory = hardware,
                pivotCategories = categories,
                hasSearched = true,
                formCollapsed = true,
            ),
        )
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SearchContent(
                    state = state.value,
                    onIntent = { intent ->
                        state.value = when (intent) {
                            SearchIntent.EditCriteria -> state.value.copy(formCollapsed = false)
                            // Deliver the identical result directly, skipping the loading frame.
                            SearchIntent.Submit -> state.value.copy(formCollapsed = true)
                            else -> error("Unexpected intent: $intent")
                        }
                    },
                    onOpenTopic = {},
                )
            }
        }

        val selectedChip = compose.onNodeWithText(hardware.label).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performTouchInput { swipeLeft() }
        selectedChip.assertIsNotDisplayed()

        compose.onNodeWithText("Modifier").performClick()
        selectedChip.assertIsNotDisplayed()
        compose.onNodeWithText("Rechercher").performClick()
        compose.onNodeWithText("Modifier").assertIsDisplayed()
        selectedChip.assertIsDisplayed()
    }
}

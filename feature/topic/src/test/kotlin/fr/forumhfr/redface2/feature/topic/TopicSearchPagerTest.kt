package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A search launched on page 3 can display its occurrence on page 40 while the canonical page
 * stays 3. The pager controls describe and step from the page on screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalMaterial3Api::class)
class TopicSearchPagerTest {

    @get:Rule
    val compose = createComposeRule()

    private val occurrence = TopicUiState.Mode.Loaded(
        topic = Topic(
            cat = 23,
            post = 35421,
            subcat = 550,
            title = "Un sujet",
            posts = emptyList(),
            page = 40,
            totalPages = 50,
            isFirstPostOwner = false,
            poll = null,
        ),
        fromSearch = true,
    )
    private val state = TopicUiState(
        request = TopicRequest(cat = 23, post = 35421, page = 3, scrollTo = null),
        mode = occurrence,
        availablePages = (1..50).toList(),
    )

    @Test
    fun `the page buttons step from the search occurrence`() {
        val opened = mutableListOf<Int>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicBottomActionsHost(
                    state = state,
                    loaded = occurrence,
                    bottomActionsVisible = true,
                    multiQuoteSelection = emptyList(),
                    onOpenPage = { opened += it },
                    onReply = { _, _ -> },
                    onMultiQuote = { _, _ -> },
                    onClearMultiQuote = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Page suivante").performClick()
        compose.onNodeWithContentDescription("Page précédente").performClick()

        assertEquals(listOf(41, 39), opened)
    }

    @Test
    fun `the next button reaches a page the topic gained since the search started`() {
        // Launched on 3 / 40. The occurrence is served as 40 / 41.
        val grown = occurrence.copy(topic = occurrence.topic.copy(totalPages = 41))
        val stale = state.copy(mode = grown, availablePages = (1..40).toList())
        val opened = mutableListOf<Int>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicBottomActionsHost(
                    state = stale,
                    loaded = grown,
                    bottomActionsVisible = true,
                    multiQuoteSelection = emptyList(),
                    onOpenPage = { opened += it },
                    onReply = { _, _ -> },
                    onMultiQuote = { _, _ -> },
                    onClearMultiQuote = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Page suivante").performClick()

        assertEquals(listOf(41), opened)
    }

    @Test
    fun `an armed basket takes the place of the reply button`() {
        val writable = occurrence.copy(topic = occurrence.topic.copy(canReply = true))
        var basket by mutableStateOf(listOf(12, 14))
        val tapped = mutableListOf<String>()
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicBottomActionsHost(
                    state = state.copy(mode = writable, isAuthenticated = true),
                    loaded = writable,
                    bottomActionsVisible = true,
                    multiQuoteSelection = basket,
                    onOpenPage = {},
                    onReply = { _, _ -> tapped += "reply" },
                    onMultiQuote = { _, _ -> tapped += "quotes" },
                    onClearMultiQuote = { basket = emptyList() },
                )
            }
        }

        val quotes = compose.onNodeWithContentDescription("Citer 2 messages sélectionnés")
        compose.onNodeWithContentDescription("Répondre").assertDoesNotExist()
        quotes.performClick()
        quotes.performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Répondre").performClick()

        assertEquals(listOf("quotes", "reply"), tapped)
    }

    // Real fonts: the write button is as wide as its label.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `arming the basket never moves the page buttons`() {
        val writable = occurrence.copy(topic = occurrence.topic.copy(canReply = true))
        var basket by mutableStateOf(emptyList<Int>())
        var replaces by mutableStateOf(true)
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                // Right-anchored like the reader's FAB slot, so a width change shows as a shift.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                    TopicBottomActionsHost(
                        state = state.copy(
                            mode = writable,
                            isAuthenticated = true,
                            postActions = PostActionPreferences(quotesReplaceReply = replaces),
                        ),
                        loaded = writable,
                        bottomActionsVisible = true,
                        multiQuoteSelection = basket,
                        onOpenPage = {},
                        onReply = { _, _ -> },
                        onMultiQuote = { _, _ -> },
                        onClearMultiQuote = {},
                    )
                }
            }
        }
        fun pages() = listOf("Page précédente", "Page suivante").map {
            compose.onNodeWithContentDescription(it).getUnclippedBoundsInRoot()
        }
        for (mode in listOf(true, false)) {
            compose.runOnIdle { replaces = mode; basket = emptyList() }
            val before = pages()
            compose.runOnIdle { basket = listOf(12) }
            assertEquals("replaces=$mode", before, pages())
            val quotes = compose.onNodeWithContentDescription("Citer 1 message sélectionné")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            val expectedSide = if (mode) quotes.left >= before.last().right else quotes.right <= before.first().left
            assertTrue("replaces=$mode", expectedSide)
            compose.onAllNodesWithContentDescription("Répondre").assertCountEquals(if (mode) 0 else 1)
        }
    }

    @Test
    fun `the page picker marks the search occurrence`() {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicTopBar(
                    state = state,
                    barTitle = "Un sujet",
                    barPageIndicator = topicBarPageIndicator(state, occurrence),
                    backLabel = "Retour",
                    scrollBehavior = null,
                    onBack = {},
                    onIntent = {},
                    loaded = occurrence,
                )
            }
        }

        compose.onNodeWithText("page 40 / 50").performClick()

        // The pill and the picker's own position line.
        compose.onAllNodesWithText("page 40 / 50").assertCountEquals(2)
        compose.onNodeWithText("page 3 / 50").assertDoesNotExist()
    }
}

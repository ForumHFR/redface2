package fr.forumhfr.redface2.feature.forum

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import fr.forumhfr.redface2.core.model.TopicListPage
import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ForumCategoryFavoriteActionsTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var favoriteLabel: String

    @Test
    fun `long presses during the write open neither the actions nor the topic even after logout`() {
        val action = mutableStateOf<CategoryFavoriteAction>(CategoryFavoriteAction.Idle)
        val canCreateTopic = mutableStateOf(true)
        val opened = mutableListOf<TopicSummary>()
        val favoriteRequests = mutableListOf<TopicSummary>()
        compose.setContent {
            CategoryContent(
                callbacks = ForumCategoryCallbacks(onOpenTopic = { opened += it }),
                favorite = CategoryFavoriteControls(
                    action = action.value,
                    onRequest = {
                        favoriteRequests += it
                        action.value = CategoryFavoriteAction.Adding
                    },
                ),
                canCreateTopic = canCreateTopic.value,
            )
        }

        compose.onNodeWithText(TOPIC.title).performTouchInput { longClick() }
        compose.onNodeWithText(favoriteLabel).performClick()
        compose.onNodeWithText(favoriteLabel).assertDoesNotExist()
        compose.onNodeWithText(TOPIC.title).performTouchInput { longClick() }
        compose.onNodeWithText(favoriteLabel).assertDoesNotExist()
        compose.runOnIdle { canCreateTopic.value = false }
        compose.onNodeWithText(TOPIC.title)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            .performTouchInput { longClick() }
        compose.onNodeWithText(favoriteLabel).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf(TOPIC), favoriteRequests)
            assertEquals(emptyList<TopicSummary>(), opened)
        }

        compose.onNodeWithText(TOPIC.title).performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(TOPIC), opened) }
    }

    @Test
    fun `recreating the content restores the actions for the selected topic`() {
        val restoration = StateRestorationTester(compose)
        val favoriteRequests = mutableListOf<TopicSummary>()
        restoration.setContent {
            CategoryContent(
                callbacks = ForumCategoryCallbacks(),
                favorite = CategoryFavoriteControls(onRequest = { favoriteRequests += it }),
            )
        }

        compose.onNodeWithText(TOPIC.title).performTouchInput { longClick() }
        compose.onNodeWithText(favoriteLabel).assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(favoriteLabel).performClick()
        compose.runOnIdle { assertEquals(listOf(TOPIC), favoriteRequests) }
    }

    @Composable
    private fun CategoryContent(
        callbacks: ForumCategoryCallbacks,
        favorite: CategoryFavoriteControls,
        canCreateTopic: Boolean = true,
    ) {
        val label = stringResource(R.string.category_favorite_last_post)
        SideEffect { favoriteLabel = label }
        RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
            ForumCategoryContent(
                state = CategoryUiState(
                    cat = TOPIC.cat,
                    categoryName = null,
                    initialSubcat = null,
                    selectedSubcat = null,
                    page = 1,
                    pageCount = 1,
                    subcategories = SubcategoriesUiState.Content(emptyList()),
                    topics = TopicsUiState.Content(TopicListPage(TOPIC.cat, null, 1, 50, 1, listOf(TOPIC))),
                    searchQuery = "",
                    layoutPreferencesReady = true,
                    filteredTopics = listOf(TOPIC),
                    isRefreshing = false,
                    canCreateTopic = canCreateTopic,
                ),
                highlightTitle = null,
                callbacks = callbacks,
                favorite = favorite,
            )
        }
    }

    private companion object {
        val TOPIC = TopicSummary(
            cat = 23,
            subcat = 550,
            topicId = 42,
            title = "A topic",
            author = "Author",
            lastReplyAuthor = "Author",
            lastReplyAt = "",
            replyCount = 0,
            totalPages = 1,
            isSticky = false,
            isLocked = false,
            hasUnread = null,
            lastReadPage = null,
            lastPostReadId = null,
            flagType = null,
        )
    }
}

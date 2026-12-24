package fr.forumhfr.redface2.feature.forum

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.FlagType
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
    fun `the actions sheet explains that the topic will be marked read`() {
        compose.setContent {
            CategoryContent(callbacks = ForumCategoryCallbacks(), favorite = CategoryFavoriteControls())
        }

        compose.onNodeWithText(TOPIC.title).performTouchInput { longClick() }

        compose.onNodeWithText(favoriteLabel).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.category_favorite_last_post_supporting)).assertIsDisplayed()
    }

    @Test
    fun `the move confirmation only describes moving the favourite`() {
        showConfirmation(move = true, marksUnreadRead = false)

        assertConfirmation(
            title = R.string.category_favorite_move_title,
            message = string(R.string.category_favorite_move_message),
            confirm = R.string.category_favorite_move_confirm,
        )
    }

    @Test
    fun `the unread confirmation only describes marking messages read`() {
        showConfirmation(move = false, marksUnreadRead = true)

        assertConfirmation(
            title = R.string.category_favorite_add_title,
            message = string(R.string.category_favorite_mark_read_message),
            confirm = R.string.category_favorite_add_confirm,
        )
    }

    @Test
    fun `the combined confirmation describes both effects in one message`() {
        showConfirmation(move = true, marksUnreadRead = true)
        val moveMessage = string(R.string.category_favorite_move_message)
        val markReadMessage = string(R.string.category_favorite_mark_read_message)

        assertConfirmation(
            title = R.string.category_favorite_move_title,
            message = "$moveMessage $markReadMessage",
            confirm = R.string.category_favorite_move_confirm,
        )
    }

    @Test
    fun `the confirmation buttons dispatch the displayed confirmation and cancellation`() {
        val confirmation = CategoryFavoriteAction.Confirming(
            topic = TOPIC.copy(flagType = FlagType.FAVORITE, hasUnread = true),
            session = AuthState.Authenticated("xat"),
            move = true,
            marksUnreadRead = true,
        )
        val confirmed = mutableListOf<CategoryFavoriteAction.Confirming>()
        var cancellations = 0
        compose.setContent {
            CategoryContent(
                callbacks = ForumCategoryCallbacks(),
                favorite = CategoryFavoriteControls(
                    action = confirmation,
                    onConfirm = { confirmed += it },
                    onCancel = { cancellations++ },
                ),
            )
        }

        compose.onNodeWithText(string(R.string.category_favorite_move_confirm)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(confirmation), confirmed)
            assertEquals(0, cancellations)
        }

        compose.onNodeWithText(string(R.string.category_favorite_cancel)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(confirmation), confirmed)
            assertEquals(1, cancellations)
        }
    }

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

    private fun showConfirmation(move: Boolean, marksUnreadRead: Boolean) {
        val flag = if (move) FlagType.FAVORITE else FlagType.CYAN
        val topic = TOPIC.copy(flagType = flag, hasUnread = marksUnreadRead)
        val action = CategoryFavoriteAction.Confirming(topic, AuthState.Authenticated("xat"), move, marksUnreadRead)
        compose.setContent {
            CategoryContent(callbacks = ForumCategoryCallbacks(), favorite = CategoryFavoriteControls(action = action))
        }
    }

    private fun assertConfirmation(title: Int, message: String, confirm: Int) {
        compose.onNodeWithText(string(title)).assertIsDisplayed()
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText(string(confirm)).assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText(string(R.string.category_favorite_cancel)).assertHasClickAction().assertIsDisplayed()
    }

    private fun string(id: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(id)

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

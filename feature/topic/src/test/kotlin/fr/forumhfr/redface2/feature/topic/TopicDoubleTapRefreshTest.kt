package fr.forumhfr.redface2.feature.topic

import android.content.Context
import android.widget.Magnifier
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.R as UiR
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.PostCardShellContainerColorKey
import fr.forumhfr.redface2.core.ui.post.PostListScaffold
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    qualifiers = "w360dp-h780dp-xxhdpi",
    shadows = [NoopTopicShadowMagnifier::class],
)
class TopicDoubleTapRefreshTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `double tap on selectable post text is consumed and never refreshes`() {
        var refreshCount = 0
        mountPost(textPost(), onRefresh = { refreshCount += 1 })

        compose.onNodeWithText(BODY_TEXT).performTouchInput { doubleClick() }

        // ReadingPostCard's SelectionContainer consumes word selection before the list detector.
        assertEquals(0, refreshCount)
    }

    @Test
    fun `cited post header consumes double tap and never refreshes`() {
        var refreshCount = 0
        val citedTargets = mutableListOf<Pair<Int, Int>>()
        val post = textPost()
        val quote = PostBlock.Quote(author = "Bob", numreponse = 99, page = 2, content = post.content)
        mountPost(
            post = post.copy(content = PostContent(listOf(quote))),
            onRefresh = { refreshCount += 1 },
            onGoToCitedPost = { page, numreponse -> citedTargets += page to numreponse },
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.onNodeWithText(context.getString(UiR.string.post_quote_author, "Bob"))
            .performTouchInput { doubleClick() }

        assertEquals(0, refreshCount)
        assertEquals(listOf(2 to 99), citedTargets)
    }

    @Test
    fun `projected topic actions consume double taps and allow a drag to scroll the list`() {
        val post = textPost()
        val posts = listOf(post) + List(6) { post.copy(numreponse = post.numreponse + it + 1, author = "Author $it") }
        val topic = fakeTopic(page = 2, totalPages = 2, posts = posts).copy(canReply = false)
        val state = TopicUiState(
            request = TopicRequest(topic.cat, topic.post, topic.page, null),
            mode = TopicUiState.Mode.Loaded(
                topic,
                provisional = true,
                cachedLayout = TopicPageLayout(canReply = true, poll = null, vote = null, avatars = emptyMap()),
            ),
            availablePages = listOf(1, 2),
            isAuthenticated = true,
            connectedPseudo = post.author,
            postActions = PostActionPreferences(placement = PostActionPlacement.BOTH),
        )
        val listState = LazyListState()
        var refreshCount = 0
        var actionCount = 0
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                TopicPostList(
                    state = state,
                    listState = listState,
                    pollManualExpanded = null,
                    multiQuoteSelection = emptyList(),
                    listModifier = Modifier.topicDoubleTapRefresh { refreshCount++ },
                    userScrollEnabled = true,
                    onQuoteRequested = { actionCount++ },
                    onToggleMultiQuote = { actionCount++ },
                    onEdit = { _, _, _ -> actionCount++ },
                )
            }
        }

        val card = SemanticsMatcher.keyIsDefined(PostCardShellContainerColorKey) and
            hasAnyDescendant(hasText(post.author))
        val clickable = hasClickAction()
        for (row in listOf(TOPIC_POST_IDENTITY_BAND_TAG, TOPIC_POST_ACTIONS_ROW_TAG)) {
            val inRow = hasAnyAncestor(card) and hasAnyAncestor(hasTestTag(row))
            for (label in listOf("Citer", "+ Citer", "Modifier")) {
                compose.onNode(inRow and hasText(label), useUnmergedTree = true)
                    .assertIsDisplayed()
                    .assert(!(clickable or hasAnyAncestor(clickable)))
                    .performTouchInput { doubleClick() }
            }
        }
        assertEquals(0, actionCount)
        assertEquals(0, refreshCount)

        compose.onNodeWithText(post.author).performTouchInput { doubleClick() }
        assertEquals(1, refreshCount)

        val footer = hasAnyAncestor(card) and hasAnyAncestor(hasTestTag(TOPIC_POST_ACTIONS_ROW_TAG))
        val dragStart = compose.onNode(footer and hasText("Citer"), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { swipe(dragStart, dragStart - Offset(0f, 90.dp.toPx())) }
        compose.runOnIdle {
            assertTrue(listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            assertEquals(1, refreshCount)
            assertEquals(0, actionCount)
        }
    }

    private fun mountPost(
        post: Post,
        onRefresh: () -> Unit,
        onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
    ) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                PostListScaffold(
                    listState = LazyListState(),
                    contentPadding = topicListContentPadding(fullWidthPosts = false),
                    verticalArrangement = topicListArrangement(fullWidthPosts = false),
                    listModifier = Modifier.topicDoubleTapRefresh(onDoubleTapRefresh = onRefresh),
                ) {
                    item { }
                    item(key = POST_NUMREPONSE) {
                        TopicPostCard(
                            post = post,
                            citedCount = 0,
                            onQuote = null,
                            onEdit = null,
                            onGoToCitedPost = onGoToCitedPost,
                        )
                    }
                }
            }
        }
    }

    private fun textPost(): Post = Post(
        numreponse = POST_NUMREPONSE,
        author = "Alice",
        date = Instant.EPOCH,
        content = PostContent(
            blocks = listOf(
                PostBlock.Paragraph(inlines = listOf(PostInline.Text(BODY_TEXT))),
            ),
        ),
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
    )

    private companion object {
        const val POST_NUMREPONSE = 42
        const val BODY_TEXT = "Corps sélectionnable du sujet"
    }
}

/** Robolectric has no real Surface for the platform text-selection magnifier popup. */
@Implements(Magnifier::class)
class NoopTopicShadowMagnifier {

    @Implementation
    @Suppress("UnusedParameter")
    fun show(sourceCenterX: Float, sourceCenterY: Float) = Unit

    @Implementation
    @Suppress("UnusedParameter")
    fun show(sourceCenterX: Float, sourceCenterY: Float, magnifierCenterX: Float, magnifierCenterY: Float) = Unit

    @Implementation
    fun update() = Unit

    @Implementation
    fun dismiss() = Unit
}

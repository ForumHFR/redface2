package fr.forumhfr.redface2.feature.topic

import android.content.Context
import android.widget.Magnifier
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.R as UiR
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.PostListScaffold
import java.time.Instant
import org.junit.Assert.assertEquals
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

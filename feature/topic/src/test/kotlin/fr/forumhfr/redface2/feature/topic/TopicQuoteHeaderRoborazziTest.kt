package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.Instant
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
class TopicQuoteHeaderRoborazziTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun quoteHeaderLight() = capture(darkTheme = false, fileName = "topic_quote_header_light.png")

    @Test
    fun quoteHeaderDark() = capture(darkTheme = true, fileName = "topic_quote_header_dark.png")

    private fun capture(darkTheme: Boolean, fileName: String) {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = darkTheme, amoledTheme = false, dynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TopicPostCard(
                            post = post(1, "NuageBleu"),
                            citedCount = 0,
                            quoteActionsInHeader = true,
                            onQuote = {},
                            onToggleMultiQuote = {},
                            onEdit = null,
                            onOpenProfile = {},
                            onOpenMenu = {},
                        )
                        TopicPostCard(
                            post = post(2, "PlumeVerte").copy(editedAt = Instant.parse("2026-08-02T14:30:00Z")),
                            citedCount = 3,
                            quoteActionsInHeader = true,
                            onQuote = {},
                            onToggleMultiQuote = {},
                            onEdit = {},
                            onOpenProfile = {},
                            onOpenMenu = {},
                            multiQuoteSelected = true,
                        )
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$fileName")
    }

    private fun post(numreponse: Int, author: String): Post = Post(
        numreponse = numreponse,
        author = author,
        date = Instant.parse("2026-08-01T10:15:00Z"),
        content = PostContent(
            blocks = listOf(PostBlock.Paragraph(inlines = listOf(PostInline.Text("A sample topic post.")))),
        ),
        avatarUrl = null,
        isEditable = numreponse == 2,
        isOwnPost = numreponse == 2,
        quotedAuthors = emptyList(),
        postIndex = null,
        quoteRef = numreponse,
    )
}

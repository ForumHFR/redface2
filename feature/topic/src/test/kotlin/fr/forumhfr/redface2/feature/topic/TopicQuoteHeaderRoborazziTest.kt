package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.LocalPostDateClock
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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

    @Test
    fun bothTextAt360Dp() {
        setContentIn2026 {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                        Column(Modifier.padding(12.dp)) {
                            TopicPostCard(
                                post = post(2, "UnPseudoParticulièrementLongÀAfficherSurUneSeuleLigne"),
                                citedCount = 0,
                                postActions = PostActionPreferences(placement = PostActionPlacement.BOTH),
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
        }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/topic_post_actions_both_text_360dp.png",
        )
    }

    /** Post headers leave out the current year: without a pinned clock the captures would change in January. */
    private fun setContentIn2026(content: @Composable () -> Unit) {
        val clock = Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalPostDateClock provides clock, content = content)
        }
    }

    private fun capture(darkTheme: Boolean, fileName: String) {
        setContentIn2026 {
            RedfaceTheme(darkTheme = darkTheme, amoledTheme = false, dynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TopicPostCard(
                            post = post(1, "NuageBleu"),
                            citedCount = 0,
                            postActions = HEADER_ICONS,
                            onQuote = {},
                            onToggleMultiQuote = {},
                            onEdit = null,
                            onOpenProfile = {},
                            onOpenMenu = {},
                        )
                        TopicPostCard(
                            post = post(2, "PlumeVerte").copy(editedAt = Instant.parse("2026-08-02T14:30:00Z")),
                            citedCount = 3,
                            postActions = HEADER_ICONS,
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

    private companion object {
        val HEADER_ICONS = PostActionPreferences(PostActionPlacement.TOP, PostActionFormat.ICONS)
    }
}

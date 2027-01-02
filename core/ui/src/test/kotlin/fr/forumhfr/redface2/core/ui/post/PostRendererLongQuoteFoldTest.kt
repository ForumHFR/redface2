package fr.forumhfr.redface2.core.ui.post

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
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
 * #784 — a folded long quote (#332) shows a bounded PREVIEW of its body instead of a bare header
 * line, and the gesture contract is desambiguated: tapping the body/preview UNFOLDS, tapping the
 * « Citation de X » header still JUMPS to the cited post (#699) without toggling the fold. The pure
 * sizing/clip decisions are pinned separately in [PostRendererQuoteDepthTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class PostRendererLongQuoteFoldTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // Well over LONG_QUOTE_CHAR_THRESHOLD (280) so the quote folds by default.
    private val wallOfText = "Mur de texte volontairement long pour déclencher le repli. ".repeat(12)

    private fun longQuote(): PostBlock.Quote = PostBlock.Quote(
        author = "Lt Ripley",
        numreponse = 74749781,
        page = 8270,
        content = PostContent(
            blocks = listOf(PostBlock.Paragraph(inlines = listOf(PostInline.Text(wallOfText)))),
        ),
    )

    private fun setPost(onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null) {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    PostRenderer(
                        content = PostContent(blocks = listOf(longQuote())),
                        onGoToCitedPost = onGoToCitedPost,
                    )
                }
            }
        }
    }

    @Test
    fun `a long quote folds to a preview - body visible, Déplier offered`() {
        setPost()

        // #784 vs #332: the folded state now RENDERS the beginning of the body (bounded preview)
        // instead of hiding it entirely.
        composeTestRule.onNodeWithText("Mur de texte", substring = true).assertExists()
        composeTestRule.onNodeWithText("Déplier").assertExists()
        composeTestRule.onNodeWithText("Replier").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [29, 34], qualifiers = "w360dp-h780dp-xxhdpi")
    fun `the folded preview scales the converted cap and keeps a similar number of lines`() {
        val post = PostContent(listOf(longQuote()))
        var settings by mutableStateOf(PostTextCase.all.first())
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, settings.zoom)) {
                RedfaceTheme(reading = settings.reading) { PostRenderer(post) }
            }
        }

        for (cases in PostTextCase.all.groupBy { it.zoom to it.preset }.values) {
            val visible = cases.associate { case ->
                settings = case
                case.spacing to visibleQuoteLines(case)
            }
            val normal = visible.getValue(PostLineSpacing.NORMAL)
            assertTrue(normal > 0)
            for ((spacing, count) in visible) {
                val case = settings.copy(spacing = spacing)
                assertTrue("$case, lines=$visible", count in (normal - 1)..(normal + 1))
            }
        }
    }

    private fun visibleQuoteLines(case: PostTextCase): Int {
        val preview = composeTestRule.onNodeWithTag(LONG_QUOTE_PREVIEW_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()
        val body = composeTestRule.onNodeWithText(wallOfText, useUnmergedTree = true).fetchSemanticsNode()
        val layout = body.postTextLayout()
        case.assertBody(layout)
        val expectedHeight = with(layout.layoutInput.density) {
            val originalCap = (20f * case.preset.factor * 5).sp.toDp()
            (originalCap * case.spacing.factor).roundToPx()
        }
        assertEquals(case.toString(), expectedHeight, preview.size.height)
        val bottom = preview.positionInRoot.y + preview.size.height - body.positionInRoot.y
        return (0 until layout.lineCount).count { layout.getLineBottom(it) <= bottom }
    }

    @Test
    fun `tapping the preview body expands, tapping Replier collapses back`() {
        setPost()

        // Tap INSIDE the visible part of the preview body (top-left corner of the text node: the
        // node's own bounds may extend past the clip, but its top is always visible). Plain text
        // carries no click handler of its own, so the tap reaches the frame's fold toggle.
        composeTestRule.onNodeWithText("Mur de texte", substring = true)
            .performTouchInput { click(Offset(10f, 10f)) }
        composeTestRule.onNodeWithText("Replier").assertExists()
        composeTestRule.onNodeWithText("Déplier").assertDoesNotExist()

        composeTestRule.onNodeWithText("Replier").performClick()
        composeTestRule.onNodeWithText("Déplier").assertExists()
        composeTestRule.onNodeWithText("Replier").assertDoesNotExist()
    }

    @Test
    fun `tapping the header jumps to the cited post without toggling the fold`() {
        var jumpedTo: Pair<Int, Int>? = null
        setPost(onGoToCitedPost = { page, numreponse -> jumpedTo = page to numreponse })

        composeTestRule.onNodeWithText("Citation de Lt Ripley").performClick()

        // #699 contract untouched: the header's clickable consumed the tap for the jump…
        assertEquals(8270 to 74749781, jumpedTo)
        // …and the frame's fold toggle never fired (still folded, still offering « Déplier »).
        composeTestRule.onNodeWithText("Déplier").assertExists()
        composeTestRule.onNodeWithText("Replier").assertDoesNotExist()
    }
}

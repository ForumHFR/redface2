package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.parser.BbcodeContentParser
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.editor.NoopBbcodeTextFieldShadowMagnifier
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    qualifiers = "w360dp-h780dp-xxhdpi",
    shadows = [NoopBbcodeTextFieldShadowMagnifier::class],
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostRendererSelectionTest {

    private val previewParser = BbcodePreviewParser(BbcodeContentParser()::parse)

    @get:Rule
    val compose = createComposeRule()

    private lateinit var selection: SelectionState
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val longQuoteBody = "The beginning of the quoted message.\n".repeat(10) + QUOTE_TAIL

    @Test
    fun `quote spoiler and code expose only their body text to selection`() {
        val quoteBody = "Quoted text"
        val spoilerBody = "Revealed text"
        val code = "val answer = 42\nprintln(answer)"
        val post = PostContent(
            listOf(
                quote("Author", paragraph(quoteBody)),
                PostBlock.Spoiler(label = "Spoiler title", content = PostContent(listOf(paragraph(spoilerBody)))),
                PostBlock.CodeBlock(text = code, language = "Kotlin"),
            ),
        )
        var target: Pair<Int, Int>? = null
        setSelectableContent {
            PostRenderer(post, onGoToCitedPost = { page, numreponse -> target = page to numreponse })
        }

        compose.onNodeWithText(context.getString(R.string.post_quote_author, "Author")).performTouchInput { click() }
        assertEquals(1 to 42, target)
        compose.onNodeWithTag(POST_RENDERER_SPOILER_CONTAINER_TAG).performClick()
        compose.onNodeWithText(context.getString(R.string.post_spoiler_hide)).assertExists()
        compose.onNodeWithText("Kotlin").assertExists()

        compose.runOnIdle { selection.select(TextRange(0, quoteBody.length)) }
        assertSelected(quoteBody)
        selectAll()
        assertSelected(quoteBody, spoilerBody, code)
    }

    @Test
    fun `selected ranges retain block provenance links and clipped smileys`() {
        val linkUrl = "https://example.test/linked"
        val smileyUrl = "https://example.test/smiley.gif"
        val ledger = MediaAttemptLedger().apply {
            settleFailure(
                smileyUrl, generation = 0, kind = MediaAttemptKind.PAINTER, nowMillis = System.currentTimeMillis(),
            )
        }
        val prose = PostBlock.Paragraph(
            listOf(
                PostInline.Link(linkUrl, listOf(PostInline.Text("a link"))),
                PostInline.Text(" then "),
                PostInline.Smiley(SmileyKind.Builtin(":jap:"), smileyUrl),
            ),
        )
        val spoiler = PostBlock.Spoiler(label = null, content = PostContent(listOf(prose)))
        val post = PostContent(
            listOf(quote("Author", spoiler, PostBlock.Fixed("fixed"), PostBlock.CodeBlock("code", "Kotlin"))),
        )
        setSelectableContent {
            CompositionLocalProvider(LocalMediaAttemptLedger provides ledger) {
                PostRenderer(post)
            }
        }
        compose.onNodeWithTag(POST_RENDERER_SPOILER_CONTAINER_TAG).performClick()

        val quote = PostSelectionFrame("/q0", PostSelectionTag.Quote)
        val spoilerFrame = PostSelectionFrame("/q0/s0", PostSelectionTag.Spoiler)
        val proseBlock = PostSelectionBlock("/q0/s0/0", listOf(quote, spoilerFrame))
        compose.runOnIdle { selection.select(TextRange(2, "a link then :".length)) }
        compose.runOnIdle {
            val clipped = selection.selectedTexts.single()
            assertEquals("link then :", clipped.text)
            assertEquals(proseBlock, clipped.postSelectionBlock())
            val link = clipped.getLinkAnnotations(0, clipped.length).single()
            assertEquals(linkUrl, (link.item as LinkAnnotation.Url).url)
            assertEquals(0 to 4, link.start to link.end)
            val smiley = clipped.postSmileys().single()
            assertEquals(":jap:", smiley.item)
            assertEquals(clipped.length - 1 to clipped.length, smiley.start to smiley.end)
            assertEquals(
                SelectedPostBbcode.Success("[quote][spoiler]link then :jap:[/spoiler][/quote]"),
                selectedPostBbcode(selection.selectedTexts, previewParser),
            )
        }

        selectAll()
        compose.runOnIdle {
            val texts = selection.selectedTexts
            assertEquals(listOf("a link then :jap:", "fixed", "code"), texts.map { it.text })
            assertEquals(
                listOf(
                    proseBlock,
                    PostSelectionBlock("/q0/1", listOf(quote, PostSelectionFrame("/q0/1", PostSelectionTag.Fixed))),
                    PostSelectionBlock("/q0/2", listOf(quote, PostSelectionFrame("/q0/2", PostSelectionTag.Code))),
                ),
                texts.map { it.postSelectionBlock() },
            )
            assertEquals(":jap:", texts.first().postSmileys().single().item)
            val fullLink = texts.first().getLinkAnnotations(0, texts.first().length).single()
            assertEquals(linkUrl, (fullLink.item as LinkAnnotation.Url).url)
        }

        val reverseEnd = "a link then :jap:".length + "fixed".length + "cod".length
        compose.runOnIdle { selection.select(TextRange(reverseEnd, 2)) }
        compose.runOnIdle {
            assertEquals(listOf("link then :jap:", "fixed", "cod"), selection.selectedTexts.map { it.text })
            assertEquals(
                SelectedPostBbcode.Success(
                    "[quote][spoiler]link then :jap:[/spoiler]\n" +
                        "[fixed]fixed[/fixed]\n[cpp]cod[/cpp][/quote]",
                ),
                selectedPostBbcode(selection.selectedTexts, previewParser),
            )
        }
    }

    @Test
    fun `a backwards selection of a complete two line link keeps its target`() {
        val target = "https://example.test/guide"
        val prefix = "See "
        val label = "First line\nSecond line"
        val prose = PostBlock.Paragraph(listOf(
            PostInline.Text(prefix),
            PostInline.Link(target, listOf(
                PostInline.Text("First line"), PostInline.LineBreak, PostInline.Text("Second line"),
            )),
            PostInline.Text(" here"),
        ))
        setSelectableContent { PostRenderer(PostContent(listOf(prose))) }

        compose.runOnIdle { selection.select(TextRange(prefix.length + label.length, prefix.length)) }
        compose.runOnIdle {
            assertEquals(SelectedPostBbcode.Success("[url=$target]$label[/url]"),
                selectedPostBbcode(selection.selectedTexts, previewParser))
        }
    }

    @Test
    fun `folded long quote contributes no text until expanded`() {
        setLongQuote()

        val preview = compose.onNodeWithTag(LONG_QUOTE_PREVIEW_TAG, useUnmergedTree = true)
        preview.assertExists()
        selectAll()
        assertSelected("Reply")

        compose.onNodeWithText(context.getString(R.string.post_quote_expand))
            .performSemanticsAction(SemanticsActions.OnClick)
        preview.assertDoesNotExist()
        selectAll()
        assertSelected("Reply", longQuoteBody)
    }

    @Test
    fun `separate taps on the same quote header both navigate`() {
        val targets = mutableListOf<Pair<Int, Int>>()
        val post = PostContent(listOf(quote("Author", paragraph("Quoted text"))))
        setSelectableContent {
            PostRenderer(post, onGoToCitedPost = { page, numreponse -> targets += page to numreponse })
        }
        val header = compose.onNodeWithText(context.getString(R.string.post_quote_author, "Author"))

        header.performTouchInput { click() }
        assertEquals(listOf(1 to 42), targets)

        header.performTouchInput {
            advanceEventTime(viewConfiguration.doubleTapTimeoutMillis + 1)
            click()
        }
        assertEquals(listOf(1 to 42, 1 to 42), targets)
    }

    @Test
    fun `double tapping spoiler labels toggles once in each direction`() {
        val body = "Spoiler body"
        val spoiler = PostBlock.Spoiler(label = null, content = PostContent(listOf(paragraph(body))))
        setSelectableContent { PostRenderer(PostContent(listOf(spoiler))) }

        compose.onNodeWithText(context.getString(R.string.post_spoiler_show), useUnmergedTree = true)
            .performTouchInput { doubleClick() }
        compose.onNodeWithText(body).assertExists()
        assertSelected()

        compose.onNodeWithText(context.getString(R.string.post_spoiler_hide), useUnmergedTree = true)
            .performTouchInput {
                // Start a new gesture while the revealed text can still count consecutive taps.
                advanceEventTime(viewConfiguration.doubleTapTimeoutMillis / 2)
                doubleClick()
            }
        compose.onNodeWithText(body).assertDoesNotExist()
        assertSelected()
    }

    @Test
    fun `long pressing the revealed spoiler body selects a word without hiding it`() {
        val body = "Spoiler"
        val spoiler = PostBlock.Spoiler(label = "Label", content = PostContent(listOf(paragraph(body))))
        setSelectableContent { PostRenderer(PostContent(listOf(spoiler))) }
        compose.onNodeWithTag(POST_RENDERER_SPOILER_CONTAINER_TAG).performClick()

        compose.onNodeWithText(body, useUnmergedTree = true).performTouchInput { longClick() }

        compose.onNodeWithText(context.getString(R.string.post_spoiler_hide)).assertExists()
        assertSelected(body)
    }

    @Test
    fun `double tapping long quote labels toggles once in each direction`() {
        setLongQuote()
        val preview = compose.onNodeWithTag(LONG_QUOTE_PREVIEW_TAG, useUnmergedTree = true)

        compose.onNodeWithText(context.getString(R.string.post_quote_expand), useUnmergedTree = true)
            .performTouchInput { doubleClick() }
        preview.assertDoesNotExist()
        assertSelected()

        compose.onNodeWithText(context.getString(R.string.post_quote_collapse), useUnmergedTree = true)
            .performTouchInput { doubleClick() }
        preview.assertExists()
        assertSelected()
    }

    @Test
    fun `double tapping the folded preview expands the quote once`() {
        setLongQuote()
        val preview = compose.onNodeWithTag(LONG_QUOTE_PREVIEW_TAG, useUnmergedTree = true)

        preview.performTouchInput { doubleClick() }

        preview.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.post_quote_collapse)).assertExists()
        assertSelected()
    }

    @Test
    fun `double tapping a depth fold label reveals the quote once`() {
        val body = "Deep quote body"
        setSelectableContent { PostRenderer(PostContent(listOf(depthFold(body)))) }

        compose.onNodeWithText(context.getString(R.string.post_quote_collapsed), useUnmergedTree = true)
            .performTouchInput { doubleClick() }

        compose.onNodeWithText(body).assertExists()
        assertSelected()

        compose.onNodeWithText(context.getString(R.string.post_quote_hide), useUnmergedTree = true)
            .performTouchInput { doubleClick() }
        compose.onNodeWithText(body).assertDoesNotExist()
        assertSelected()
    }

    @Test
    fun `double tapping a blocked quote label reveals the quote once`() {
        val body = "Blocked quote body"
        setSelectableContent {
            CompositionLocalProvider(LocalBlockedQuoteAuthors provides setOf("muted")) {
                PostRenderer(PostContent(listOf(quote("Muted", paragraph(body)))))
            }
        }

        compose.onNodeWithText(context.getString(R.string.post_quote_blocked_author, "Muted"), useUnmergedTree = true)
            .performTouchInput { doubleClick() }

        compose.onNodeWithText(body).assertExists()
        assertSelected()

        compose.onNodeWithText(context.getString(R.string.post_quote_hide), useUnmergedTree = true)
            .performTouchInput { doubleClick() }
        compose.onNodeWithText(body).assertDoesNotExist()
        assertSelected()
    }

    @Test
    fun `toggling a standalone long quote clears the current selection on both transitions`() {
        setLongQuote()
        assertLongQuoteToggleClearsSelection()
    }

    @Test
    fun `toggling a session long quote clears the current selection on both transitions`() {
        setLongQuote(inSession = true)
        assertLongQuoteToggleClearsSelection()
    }

    @Test
    fun `depth and blocked quote labels stay outside the selection in both states`() {
        val nested = depthFold("Deep quote body")
        val blocked = quote("Muted", paragraph("Blocked quote body"))
        setSelectableContent {
            CompositionLocalProvider(LocalBlockedQuoteAuthors provides setOf("muted")) {
                PostRenderer(PostContent(listOf(paragraph("Reply"), nested, blocked)))
            }
        }

        selectAll()
        assertSelected("Reply")
        compose.onNodeWithText(context.getString(R.string.post_quote_collapsed)).performClick()
        compose.onNodeWithText(context.getString(R.string.post_quote_blocked_author, "Muted")).performClick()
        selectAll()
        assertSelected("Reply", "Deep quote body", "Blocked quote body")
    }

    @Test
    fun `block image error stays visible and outside the selection`() {
        setSelectableContent {
            Column {
                PostRenderer(PostContent(listOf(paragraph("Reply"))))
                Box(Modifier.size(120.dp)) { ImageBlockError(description = "Photo") }
            }
        }

        compose.onNodeWithText(context.getString(R.string.post_image_error_with_alt, "Photo")).assertExists()
        selectAll()
        assertSelected("Reply")
    }

    @Test
    fun `a failed smiley contributes its token only once`() {
        val url = "https://example.test/smiley.gif"
        val ledger = MediaAttemptLedger().apply {
            settleFailure(url, generation = 0, kind = MediaAttemptKind.PAINTER, nowMillis = System.currentTimeMillis())
        }
        val smiley = PostInline.Smiley(kind = SmileyKind.Builtin(":jap:"), imageUrl = url)
        val post = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text("Reply "), smiley))))
        setSelectableContent {
            CompositionLocalProvider(LocalMediaAttemptLedger provides ledger) {
                PostRenderer(post)
            }
        }

        selectAll()
        assertSelected("Reply :jap:")
    }

    @Test
    fun `sharing restores the smiley cut at the end of a selection`() {
        val url = "https://example.test/smiley.gif"
        val ledger = MediaAttemptLedger().apply {
            settleFailure(url, generation = 0, kind = MediaAttemptKind.PAINTER, nowMillis = System.currentTimeMillis())
        }
        val post = PostContent(
            listOf(
                PostBlock.Paragraph(
                    listOf(PostInline.Text("beta then "), PostInline.Smiley(SmileyKind.Builtin(":o"), url)),
                ),
            ),
        )
        setSelectableContent {
            CompositionLocalProvider(LocalMediaAttemptLedger provides ledger) {
                PostRenderer(post)
            }
        }

        compose.runOnIdle { selection.select(TextRange(0, "beta then :".length)) }
        compose.runOnIdle {
            assertEquals("beta then :", selection.selectedTexts.single().text)
            assertEquals("beta then :o", selectedPostPlainText(selection.selectedTexts))
        }
    }

    @Test
    fun `first long press exposes the selected word without moving either handle`() {
        val line = "An excerpt follows"
        setSelectableContent { PostRenderer(PostContent(listOf(paragraph(line)))) }

        val text = compose.onNodeWithText(line)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val position = layouts.single().getBoundingBox(line.indexOf("excerpt")).center
        text.performTouchInput { longClick(position) }

        compose.waitForIdle()
        assertSelected("excerpt")
    }

    private fun setSelectableContent(content: @Composable () -> Unit) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                ResettableSelectionContainer(selectionEpoch = 0) {
                    val state = requireNotNull(LocalPostSelectionState.current)
                    SideEffect { selection = state }
                    content()
                }
            }
        }
    }

    private fun selectAll() {
        compose.runOnIdle { selection.selectAll() }
    }

    private fun setLongQuote(inSession: Boolean = false) {
        val post = PostContent(listOf(paragraph("Reply"), quote("Author", paragraph(longQuoteBody))))
        setSelectableContent {
            if (inSession) {
                PostFoldSession(owner = "test post") { PostRenderer(post) }
            } else {
                PostRenderer(post)
            }
        }
    }

    private fun assertLongQuoteToggleClearsSelection() {
        compose.runOnIdle { selection.select(TextRange(0, "Reply".length)) }
        assertSelected("Reply")

        // Invoke the fold without a pointer event, which would clear selection in Foundation.
        compose.onNodeWithText(context.getString(R.string.post_quote_expand))
            .performSemanticsAction(SemanticsActions.OnClick)
        assertSelected()
        compose.runOnIdle {
            val texts = selection.getSelectableTexts()
            val quoteStart = texts.takeWhile { it.text != longQuoteBody }.sumOf { it.length }
            val quoteEnd = quoteStart + longQuoteBody.length
            selection.select(TextRange(quoteEnd - QUOTE_TAIL.length, quoteEnd))
        }
        assertSelected(QUOTE_TAIL)

        compose.onNodeWithText(context.getString(R.string.post_quote_collapse))
            .performSemanticsAction(SemanticsActions.OnClick)
        assertSelected()
    }

    private fun assertSelected(vararg texts: String) {
        compose.runOnIdle { assertEquals(texts.toList(), selection.selectedTexts.map { it.text }) }
    }

    private fun quote(author: String, vararg blocks: PostBlock): PostBlock.Quote =
        PostBlock.Quote(author = author, numreponse = 42, page = 1, content = PostContent(blocks.toList()))

    private fun depthFold(body: String): PostBlock.Quote =
        (1..MAX_VISIBLE_QUOTE_DEPTH).fold(quote("Deep author", paragraph(body))) { inner, level ->
            quote("Author $level", inner)
        }

    private fun paragraph(text: String): PostBlock.Paragraph =
        PostBlock.Paragraph(listOf(PostInline.Text(text)))

    private companion object {
        const val QUOTE_TAIL = "Hidden tail"
    }
}

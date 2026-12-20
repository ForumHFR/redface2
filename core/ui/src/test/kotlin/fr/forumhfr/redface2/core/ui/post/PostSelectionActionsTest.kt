package fr.forumhfr.redface2.core.ui.post

import android.app.Application
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.parser.BbcodeContentParser
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.editor.NoopBbcodeTextFieldShadowMagnifier
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    qualifiers = "w360dp-h780dp-xxhdpi",
    shadows = [NoopBbcodeTextFieldShadowMagnifier::class],
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostSelectionActionsTest {

    @get:Rule
    val compose = createComposeRule()

    private val toolbar = RecordingSelectionMenu()
    private val dropdown = RecordingSelectionMenu()
    private val previewParser = BbcodePreviewParser(BbcodeContentParser()::parse)
    private val application: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `selection menu appends share and web search and shares only the selected text`() {
        selectExcerpt()

        compose.runOnIdle {
            val share = toolbar.item(application.getString(R.string.post_image_menu_share))
            val search = toolbar.item(application.getString(R.string.post_selection_web_search))
            assertMenuOrder(
                toolbar,
                TextContextMenuKeys.CopyKey,
                TextContextMenuKeys.SelectAllKey,
                share.key,
                search.key,
            )

            share.onClick(toolbar)
            assertTrue(toolbar.isClosed)
            share.onClick(toolbar)
        }

        val activities = shadowOf(application)
        val chooser = requireNotNull(activities.nextStartedActivity)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = requireNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals(EXCERPT, send.getStringExtra(Intent.EXTRA_TEXT))
        assertNull(activities.nextStartedActivity)
    }

    @Test
    fun `touch toolbar puts quote first and captures the selected word before closing`() {
        val quotes = mutableListOf<QuoteBody.Excerpt>()
        setMenuContent {
            PostRenderer(PostContent(listOf(paragraph(PARTIAL_SELECTION_LINE))), selectable = true,
                leadingSelectionActions = quoteSelectionActions {
                    assertFalse(toolbar.isClosed)
                    quotes += it
                })
        }
        longPressExcerpt(PARTIAL_SELECTION_LINE)

        compose.runOnIdle {
            val quote = toolbar.item(application.getString(R.string.post_header_quote))
            assertEquals(quote.key, toolbar.firstComponentKey)
            assertMenuOrder(
                toolbar,
                quote.key,
                TextContextMenuKeys.CopyKey,
                TextContextMenuKeys.SelectAllKey,
                toolbar.item(application.getString(R.string.post_image_menu_share)).key,
                toolbar.item(application.getString(R.string.post_selection_web_search)).key,
            )
            quote.onClick(toolbar)
            assertTrue(toolbar.isClosed)
        }
        assertEquals(listOf(QuoteBody.Excerpt("Excerpt")), quotes)
    }

    @Test
    fun `quote action is omitted when the preview parser is unavailable`() {
        setMenuContent(previewParser = null) {
            PostRenderer(PostContent(listOf(paragraph(PARTIAL_SELECTION_LINE))), selectable = true,
                leadingSelectionActions = quoteSelectionActions { error("Unverified selection opened the editor") })
        }
        longPressExcerpt(PARTIAL_SELECTION_LINE)

        compose.runOnIdle {
            val labels = toolbar.items.map { it.label }
            assertFalse(application.getString(R.string.post_header_quote) in labels)
            assertMenuOrder(
                toolbar,
                TextContextMenuKeys.CopyKey,
                TextContextMenuKeys.SelectAllKey,
                toolbar.item(application.getString(R.string.post_image_menu_share)).key,
                toolbar.item(application.getString(R.string.post_selection_web_search)).key,
            )
        }
    }

    @Test
    fun `rich quote freezes the selection at the click and parses the fallback off the UI thread`() {
        val captures = mutableListOf<PostSelectionQuoteCapture>()
        var parsingThread: Thread? = null
        val parser = BbcodePreviewParser {
            parsingThread = Thread.currentThread()
            previewParser.parsePreview(it)
        }
        setMenuContent(previewParser = parser) {
            PostRenderer(
                PostContent(listOf(paragraph(PARTIAL_SELECTION_LINE))),
                selectable = true,
                leadingSelectionActions = richQuoteSelectionActions(captures::add, onRenderedQuote = null),
            )
        }
        longPressExcerpt(PARTIAL_SELECTION_LINE)

        val uiThread = compose.runOnIdle {
            assertTrue(captures.isEmpty())
            toolbar.item(application.getString(R.string.post_header_quote)).onClick(toolbar)
            assertNull(parsingThread)
            assertTrue(toolbar.isClosed)
            Thread.currentThread()
        }
        val capture = runBlocking { captures.single().prepare() }
        val start = PARTIAL_SELECTION_LINE.indexOf("Excerpt")
        assertEquals(listOf(PostExcerptRange("/0", start, start + "Excerpt".length)), capture.selection?.ranges)
        assertEquals(QuoteBody.Excerpt("Excerpt"), capture.fallback)
        assertTrue(checkNotNull(parsingThread) !== uiThread)
        compose.runOnIdle { assertTrue(capture.isStillVisible()) }
    }

    @Test
    fun `rich quote refuses the four selected spaces in a fixed block as empty`() {
        val text = "Texte \u00a0 à chasse \u00a0 \u00a0fixe\n\u00a0 indenté"
        val captures = mutableListOf<PostSelectionQuoteCapture>()
        lateinit var selection: SelectionState
        setMenuContent {
            ResettableSelectionContainer(
                selectionEpoch = 0,
                leadingSelectionActions = richQuoteSelectionActions(captures::add, onRenderedQuote = null),
            ) {
                val state = requireNotNull(LocalPostSelectionState.current)
                SideEffect { selection = state }
                val fixed = PostSelectionBlock("/4", listOf(PostSelectionFrame("/4", PostSelectionTag.Fixed)))
                Text(AnnotatedString(text).withPostSelectionBlock(fixed))
            }
        }
        longPressExcerpt(text)

        compose.runOnIdle {
            selection.select(TextRange(16, 20))
            assertEquals(" \u00a0 \u00a0", selection.selectedTexts.single().text)
            toolbar.item(application.getString(R.string.post_header_quote)).onClick(toolbar)
        }
        val capture = runBlocking { captures.single().prepare() }
        assertNull(capture.selection)
        assertNull(capture.fallback)
        compose.runOnIdle { capture.showRefusal() }
        assertEquals(application.getString(R.string.post_selection_quote_empty), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `secondary click keeps quote between the native and other post actions`() {
        setMenuContent {
            PostRenderer(
                PostContent(listOf(paragraph(PARTIAL_SELECTION_LINE))),
                selectable = true,
                leadingSelectionActions = quoteSelectionActions {},
            )
        }
        longPressExcerpt(PARTIAL_SELECTION_LINE)
        compose.onNodeWithText(PARTIAL_SELECTION_LINE).performMouseInput { rightClick() }
        awaitMenu(dropdown)

        compose.runOnIdle {
            assertMenuOrder(
                dropdown,
                TextContextMenuKeys.CopyKey,
                TextContextMenuKeys.SelectAllKey,
                dropdown.item(application.getString(R.string.post_header_quote)).key,
                dropdown.item(application.getString(R.string.post_image_menu_share)).key,
                dropdown.item(application.getString(R.string.post_selection_web_search)).key,
            )
        }
    }

    @Test
    fun `native copy keeps the inline image alternative with quote available`() {
        val url = "https://example.test/diagram.png"
        val alternative = "A diagram"
        val inlines = listOf(PostInline.Text("$EXCERPT "), PostInline.InlineImage(url, alternative))
        val post = PostContent(listOf(PostBlock.Paragraph(inlines)))
        val ledger = MediaAttemptLedger().apply {
            val now = System.currentTimeMillis()
            settleFailure(url, generation = 0, kind = MediaAttemptKind.PROBE, nowMillis = now)
            settleFailure(url, generation = 0, kind = MediaAttemptKind.PAINTER, nowMillis = now)
        }
        setMenuContent {
            CompositionLocalProvider(LocalMediaAttemptLedger provides ledger) {
                PostRenderer(post, selectable = true, leadingSelectionActions = quoteSelectionActions {})
            }
        }
        val expected = "$EXCERPT $alternative"
        longPressExcerpt(expected)

        compose.runOnIdle {
            toolbar.items.single { it.key == TextContextMenuKeys.SelectAllKey }.onClick(toolbar)
            toolbar.items.single { it.key == TextContextMenuKeys.CopyKey }.onClick(toolbar)
            val clipboard = application.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals(expected, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertTrue(toolbar.isClosed)
        }
    }

    @Test
    fun `ambiguous BBCode refuses citation without calling the editor callback`() {
        val literal = "[b]"
        setMenuContent {
            PostRenderer(PostContent(listOf(paragraph(literal))), selectable = true,
                leadingSelectionActions = quoteSelectionActions { error("Refused selection opened the editor") })
        }
        longPressExcerpt(literal)
        compose.runOnIdle {
            requireNotNull(toolbar.items.singleOrNull { it.key == TextContextMenuKeys.SelectAllKey }).onClick(toolbar)
            toolbar.item(application.getString(R.string.post_header_quote)).onClick(toolbar)
        }
        assertEquals(application.getString(R.string.post_selection_quote_refused), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `web search launches with the selected text as its query`() {
        selectExcerpt()

        compose.runOnIdle {
            toolbar.item(application.getString(R.string.post_selection_web_search)).onClick(toolbar)
            assertTrue(toolbar.isClosed)
        }

        val search = requireNotNull(shadowOf(application).nextStartedActivity)
        assertEquals(Intent.ACTION_WEB_SEARCH, search.action)
        assertEquals(EXCERPT, search.getStringExtra(SearchManager.QUERY))
        assertNull(search.`package`)
        assertNull(search.component)
    }

    @Test
    fun `web search keeps the selection when no activity handles the query`() {
        assertRefusedLaunch(
            R.string.post_selection_web_search,
            R.string.post_selection_web_search_failed,
            ActivityNotFoundException(),
        )
    }

    @Test
    fun `web search keeps the selection when Android denies the launch`() {
        assertRefusedLaunch(
            R.string.post_selection_web_search,
            R.string.post_selection_web_search_failed,
            SecurityException(),
        )
    }

    @Test
    fun `share keeps the selection when Android denies the chooser launch`() {
        assertRefusedLaunch(
            R.string.post_image_menu_share,
            R.string.post_selection_share_failed,
            SecurityException(),
        )
    }

    @Test
    fun `web search keeps an oversized selection and clears it after a successful retry`() {
        val limit = 512
        val text = "$EXCERPT " + "a".repeat(limit - EXCERPT.length)
        val selection = selectPlainText(text)
        val label = application.getString(R.string.post_selection_web_search)
        val activities = shadowOf(application)

        compose.runOnIdle {
            selection.select(TextRange(0, text.length))
            toolbar.item(label).onClick(toolbar)
            assertEquals(
                application.getString(R.string.post_selection_web_search_too_long, limit),
                ShadowToast.getTextOfLatestToast(),
            )
            assertNull(activities.nextStartedActivity)
            assertEquals(text, selection.selectedTexts.singleOrNull()?.text)
            assertFalse(toolbar.isClosed)

            selection.select(TextRange(0, limit))
            toolbar.item(label).onClick(toolbar)
            assertTrue(selection.selectedTexts.isEmpty())
            assertTrue(toolbar.isClosed)
        }

        val search = requireNotNull(activities.nextStartedActivity)
        assertEquals(Intent.ACTION_WEB_SEARCH, search.action)
        assertEquals(text.take(limit), search.getStringExtra(SearchManager.QUERY))
        assertNull(activities.nextStartedActivity)
    }

    @Test
    fun `caller actions stay in supplied order ahead of share and receive the raw selection`() {
        val captured = mutableListOf<AnnotatedString>()
        val first = PostSelectionAction("first", "First action") { captured += it }
        val second = PostSelectionAction("second", "Second action") {}
        selectExcerpt(listOf(first, second))

        compose.runOnIdle {
            val share = toolbar.item(application.getString(R.string.post_image_menu_share))
            val keys = toolbar.items.map { it.key }
            val firstIndex = keys.indexOf(first.key)
            val secondIndex = keys.indexOf(second.key)
            assertTrue(firstIndex in 0 until secondIndex)
            assertTrue(secondIndex < keys.indexOf(share.key))

            toolbar.item(first.label).onClick(toolbar)
            val excerpt = captured.single()
            assertEquals(EXCERPT, excerpt.text)
            assertEquals(PostSelectionBlock("/0"), excerpt.postSelectionBlock())
            assertTrue(toolbar.isClosed)
        }
    }

    @Test
    fun `share cannot send a quote removed by a post refresh`() {
        var post by mutableStateOf(quotedPost())
        setMenuContent { PostRenderer(post, selectable = true) }

        assertShareInvalidated { post = PostContent(listOf(paragraph(EXCERPT))) }
    }

    @Test
    fun `share cannot send a quote hidden by a blacklist update`() {
        var blocked by mutableStateOf(emptySet<String>())
        val post = quotedPost()
        setMenuContent {
            CompositionLocalProvider(LocalBlockedQuoteAuthors provides blocked) {
                PostRenderer(post, selectable = true)
            }
        }

        assertShareInvalidated { blocked = setOf("author") }
    }

    @Test
    fun `secondary click without selection omits post actions`() {
        val leading = PostSelectionAction("first", "First action") {}
        setMenuContent(toolbarProvider = null) {
            PostRenderer(
                PostContent(listOf(paragraph(EXCERPT))),
                selectable = true,
                leadingSelectionActions = listOf(leading),
            )
        }

        compose.onNodeWithText(EXCERPT).performMouseInput { rightClick() }
        awaitMenu(dropdown)

        compose.runOnIdle {
            assertEquals(1, dropdown.openCount)
            assertTrue(dropdown.items.any { it.key == TextContextMenuKeys.SelectAllKey })
            assertFalse(dropdown.items.any { it.key == leading.key })
            assertNoPlainTextActions(dropdown)
        }
    }

    @Test
    fun `open menu omits plain text actions for whitespace and image alternatives`() {
        val text = buildAnnotatedString {
            append(EXCERPT)
            append("  ")
            appendPostInlineImage("image", "[image]")
        }
        lateinit var selection: SelectionState
        setMenuContent {
            ResettableSelectionContainer(
                selectionEpoch = 0,
                leadingSelectionActions = quoteSelectionActions { error("Empty selection opened the editor") },
            ) {
                val state = requireNotNull(LocalPostSelectionState.current)
                SideEffect { selection = state }
                Text(text)
            }
        }
        longPressExcerpt(text.text)

        compose.runOnIdle {
            toolbar.item(application.getString(R.string.post_image_menu_share))
            selection.select(TextRange(EXCERPT.length, EXCERPT.length + 2))
            assertEquals("  ", selection.selectedTexts.single().text)
            assertNoPlainTextActions()
            selection.select(TextRange(EXCERPT.length, text.length))
            assertEquals("  [image]", selection.selectedTexts.single().text)
            assertNoPlainTextActions()
            toolbar.item(application.getString(R.string.post_header_quote)).onClick(toolbar)
        }
        assertEquals(application.getString(R.string.post_selection_quote_empty), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `duplicate and built in action keys are rejected`() {
        selectExcerpt()

        compose.runOnIdle {
            val share = toolbar.item(application.getString(R.string.post_image_menu_share))
            val search = toolbar.item(application.getString(R.string.post_selection_web_search))
            val duplicate = PostSelectionAction("first", "First action") {}
            assertThrows(IllegalArgumentException::class.java) {
                requireUniquePostSelectionKeys(listOf(duplicate, PostSelectionAction(duplicate.key, "Duplicate") {}))
            }
            listOf(share.key, search.key).forEach { key ->
                assertThrows(IllegalArgumentException::class.java) {
                    requireUniquePostSelectionKeys(listOf(PostSelectionAction(key, "Reserved key") {}))
                }
            }
        }
    }

    @Test
    fun `sharing accepts its limit from an application context and rejects longer text`() {
        val excerpt = "a".repeat(65_536)
        val activities = shadowOf(application)
        compose.runOnUiThread {
            application.sharePostSelection(excerpt)
            application.sharePostSelection(excerpt + "b")
            assertEquals(
                application.getString(R.string.post_selection_share_too_long, excerpt.length),
                ShadowToast.getTextOfLatestToast(),
            )
        }

        val chooser = requireNotNull(activities.nextStartedActivity)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        val send = requireNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(excerpt, send.getStringExtra(Intent.EXTRA_TEXT))
        assertNull(activities.nextStartedActivity)
    }

    @Test
    fun `web search accepts its lower limit from an application context and rejects longer text`() {
        val excerpt = "a".repeat(512)
        val activities = shadowOf(application)
        compose.runOnUiThread {
            application.searchPostSelection(excerpt)
            application.searchPostSelection(excerpt + "b")
            assertEquals(
                application.getString(R.string.post_selection_web_search_too_long, excerpt.length),
                ShadowToast.getTextOfLatestToast(),
            )
        }

        val search = requireNotNull(activities.nextStartedActivity)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, search.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        assertEquals(excerpt, search.getStringExtra(SearchManager.QUERY))
        assertNull(activities.nextStartedActivity)
    }

    private fun assertRefusedLaunch(@StringRes action: Int, @StringRes message: Int, failure: RuntimeException) {
        val context = object : ContextWrapper(application) {
            override fun startActivity(intent: Intent) {
                throw failure
            }
        }
        val selection = selectPlainText(EXCERPT, context)

        compose.runOnIdle {
            toolbar.item(application.getString(action)).onClick(toolbar)
            assertEquals(application.getString(message), ShadowToast.getTextOfLatestToast())
            assertEquals(EXCERPT, selection.selectedTexts.singleOrNull()?.text)
            assertFalse(toolbar.isClosed)
        }
    }

    private fun selectPlainText(text: String, context: Context = application): SelectionState {
        lateinit var selection: SelectionState
        setMenuContent {
            CompositionLocalProvider(LocalContext provides context) {
                ResettableSelectionContainer(selectionEpoch = 0) {
                    val state = requireNotNull(LocalPostSelectionState.current)
                    SideEffect { selection = state }
                    Text(text)
                }
            }
        }
        longPressExcerpt(text)
        return selection
    }

    private fun assertShareInvalidated(change: () -> Unit) {
        compose.onNodeWithText(QUOTE_BODY).assertExists()
        longPressExcerpt()
        val staleShare = compose.runOnIdle {
            toolbar.items.single { it.key == TextContextMenuKeys.SelectAllKey }.onClick(toolbar)
            assertFalse(toolbar.items.any { it.key == TextContextMenuKeys.SelectAllKey })
            toolbar.item(application.getString(R.string.post_image_menu_share))
        }
        compose.runOnIdle { change() }
        compose.onNodeWithText(QUOTE_BODY).assertDoesNotExist()
        compose.runOnIdle { staleShare.onClick(toolbar) }
        assertNull(shadowOf(application).nextStartedActivity)
    }

    private fun assertNoPlainTextActions(menu: RecordingSelectionMenu = toolbar) {
        val labels = menu.items.map { it.label }
        assertFalse(application.getString(R.string.post_image_menu_share) in labels)
        assertFalse(application.getString(R.string.post_selection_web_search) in labels)
    }

    private fun assertMenuOrder(menu: RecordingSelectionMenu, vararg expectedKeys: Any) {
        assertEquals(expectedKeys.asList(), menu.items.map { it.key }.filter { it in expectedKeys })
    }

    private fun selectExcerpt(leadingActions: List<PostSelectionAction> = emptyList()) {
        val blocks = listOf(paragraph(EXCERPT), paragraph("Another paragraph"))
        setMenuContent {
            PostRenderer(PostContent(blocks), selectable = true, leadingSelectionActions = leadingActions)
        }
        longPressExcerpt()
    }

    private fun setMenuContent(
        previewParser: BbcodePreviewParser? = this.previewParser,
        toolbarProvider: TextContextMenuProvider? = toolbar,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalQuoteSelectionPreviewParser provides previewParser,
                    LocalTextContextMenuToolbarProvider provides toolbarProvider,
                    LocalTextContextMenuDropdownProvider provides dropdown,
                    content = content,
                )
            }
        }
    }

    private fun longPressExcerpt(line: String = EXCERPT) {
        val text = compose.onNodeWithText(line)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val position = layouts.single().getBoundingBox(0).center
        text.performTouchInput { longClick(position) }
        awaitMenu()
    }

    private fun awaitMenu(menu: RecordingSelectionMenu = toolbar) {
        compose.waitUntil(timeoutMillis = 5_000) { menu.hasOpened }
    }

    private fun quotedPost() = PostContent(
        listOf(
            paragraph(EXCERPT),
            PostBlock.Quote(
                author = "Author",
                numreponse = 42,
                page = 1,
                content = PostContent(listOf(paragraph(QUOTE_BODY))),
            ),
        ),
    )

    private fun paragraph(text: String) = PostBlock.Paragraph(listOf(PostInline.Text(text)))

    private class RecordingSelectionMenu : TextContextMenuProvider, TextContextMenuSession {
        private val closed = CompletableDeferred<Unit>()
        val isClosed: Boolean get() = closed.isCompleted

        @Volatile
        private var provider: TextContextMenuDataProvider? = null
        val hasOpened: Boolean get() = provider != null
        var openCount = 0
            private set
        val firstComponentKey: Any get() = requireNotNull(provider).data().components.first().key
        val items: List<TextContextMenuItem>
            get() = requireNotNull(provider).data().components.filterIsInstance<TextContextMenuItem>()

        override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
            openCount += 1
            provider = dataProvider
            closed.await()
        }

        override fun close() {
            closed.complete(Unit)
        }

        fun item(label: String): TextContextMenuItem = items.single { it.label == label }
    }

    private companion object {
        const val EXCERPT = "Excerpt"
        const val PARTIAL_SELECTION_LINE = "$EXCERPT then more"
        const val QUOTE_BODY = "Selected quote"
    }
}

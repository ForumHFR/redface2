package fr.forumhfr.redface2.feature.topic

import android.content.Context
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsClock
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.domain.editor.EditorDraftKey
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.Draft
import fr.forumhfr.redface2.core.domain.editor.EditorSessionResources
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.VersionedEditorDraftStore
import fr.forumhfr.redface2.core.domain.media.PostImageSaver
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.write.TopicReplyQuoteMaterializer
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.LocalQuoteSelectionPreviewParser
import fr.forumhfr.redface2.core.ui.post.PostCardShellContainerColorKey
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import fr.forumhfr.redface2.core.ui.R as UiR

/**
 * #436 — the per-post « + » multi-quote affordance in [TopicPostCard]'s footer (RF1 quote+/quote-
 * parity). The card already received the SELECTED state (border, #436 lot 1 ; the dynamic pill was
 * dropped by #882 P1 — cf. [TopicPostActionsRowTest]) ; this proves
 * the new ACTION: it shows under the same gate as « Citer », flips its label/contentDescription on
 * membership, and fires the toggle on tap. Pure UI behaviour — the visibility gate itself
 * (`shouldShowQuoteAction`) is unit-tested in [TopicActionGatesTest] ; here we pin the wiring that
 * turns that gate into a tappable control.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi", shadows = [NoopTopicShadowMagnifier::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class TopicPostCardMultiQuoteTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `unselected post shows the add affordance and a tap fires the toggle`() {
        var toggles = 0
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicPostCard(
                    post = samplePost(),
                    citedCount = 0,
                    onQuote = {},
                    onEdit = null,
                    multiQuoteSelected = false,
                    onToggleMultiQuote = { toggles++ },
                )
            }
        }

        // Visible label = the « add » short form ; TalkBack reads the long menu label.
        composeTestRule.onNodeWithText(ADD_LABEL, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(ADD_DESC)
            .assertHasClickAction()
            // #436 — a11y : the toggle exposes its state, not just the action verb.
            .assertIsNotSelected()
            .performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun `selected post flips the label and contentDescription to remove`() {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicPostCard(
                    post = samplePost(),
                    citedCount = 0,
                    onQuote = {},
                    onEdit = null,
                    multiQuoteSelected = true,
                    onToggleMultiQuote = {},
                )
            }
        }

        composeTestRule.onNodeWithText(REMOVE_LABEL, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(REMOVE_DESC)
            // #436 — a11y : TalkBack hears « sélectionné », not only the « Retirer » verb.
            .assertIsSelected()
        // The add state must be gone — the control is a single toggle, not two buttons.
        composeTestRule.onNodeWithText(ADD_LABEL).assertDoesNotExist()
    }

    @Test
    fun `quote actions move into the identity band and keep their callbacks and selection`() {
        val inHeader = mutableStateOf(false)
        val selected = mutableStateOf(false)
        val events = mutableListOf<String>()
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicPostCard(
                    post = samplePost().copy(editedAt = Instant.EPOCH),
                    citedCount = 2,
                    postActions = if (inHeader.value) HEADER_ICONS else PostActionPreferences(),
                    onQuote = { events += "quote" },
                    onQuoteLongPress = { events += "full editor" },
                    onEdit = { events += "edit" },
                    multiQuoteSelected = selected.value,
                    onToggleMultiQuote = {
                        events += if (selected.value) "remove" else "add"
                        selected.value = !selected.value
                    },
                )
            }
        }

        val footer = hasAnyAncestor(hasTestTag(TOPIC_POST_ACTIONS_ROW_TAG))
        val header = hasAnyAncestor(hasTestTag(TOPIC_POST_IDENTITY_BAND_TAG))
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeTestRule.onNodeWithContentDescription("Citer").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(ADD_DESC).assert(footer).performClick()
        composeTestRule.onNodeWithContentDescription(REMOVE_DESC).assert(footer).assertIsSelected()
        composeTestRule.onNodeWithText("Citer").assert(footer).performClick()

        composeTestRule.runOnIdle { inHeader.value = true }

        composeTestRule.onNodeWithText("Citer").assertDoesNotExist()
        composeTestRule.onNodeWithText(REMOVE_LABEL).assertDoesNotExist()
        composeTestRule.onNodeWithText(ADD_LABEL).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Modifier").assert(header).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithContentDescription("01/01/1970 01:00:00, édité").assert(header).assertIsDisplayed()
        composeTestRule.onNodeWithText("cité 2 fois").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(REMOVE_DESC)
            .assert(header and button)
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeTestRule.onNodeWithContentDescription(ADD_DESC)
            .assert(header and button)
            .assertIsNotSelected()
            .performClick()
        val quote = composeTestRule.onNodeWithContentDescription("Citer")
        quote.assert(header and button).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        quote.performClick()
        quote.performTouchInput { longClick() }

        assertEquals(listOf("add", "quote", "edit", "remove", "add", "quote", "full editor"), events)
    }

    @Test
    fun `all placement and format combinations show the same three eligible topic actions`() {
        val preferences = mutableStateOf(PostActionPreferences())
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicPostCard(
                    post = samplePost(),
                    citedCount = 0,
                    postActions = preferences.value,
                    onQuote = {},
                    onEdit = {},
                    onToggleMultiQuote = {},
                )
            }
        }

        for (placement in PostActionPlacement.entries) {
            for (format in PostActionFormat.entries) {
                composeTestRule.runOnIdle { preferences.value = PostActionPreferences(placement, format) }
                assertTopicActions(placement, format)
            }
        }
    }

    private fun assertTopicActions(placement: PostActionPlacement, format: PostActionFormat) {
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        val actions = listOf(
            if (format == PostActionFormat.TEXT) hasText("Citer") else hasContentDescription("Citer"),
            if (format == PostActionFormat.TEXT) hasText("Modifier") else hasContentDescription("Modifier"),
            hasContentDescription(ADD_DESC),
        )
        for (action in actions) {
            composeTestRule.onAllNodes(button and action and hasAnyAncestor(hasTestTag(TOPIC_POST_IDENTITY_BAND_TAG)))
                .assertCountEquals(if (placement.showsTop) 1 else 0)
            composeTestRule.onAllNodes(button and action and hasAnyAncestor(hasTestTag(TOPIC_POST_ACTIONS_ROW_TAG)))
                .assertCountEquals(if (placement.showsBottom) 1 else 0)
        }
    }

    @Test
    fun `both action rows target their own topic post`() {
        val posts = listOf(
            samplePost().copy(numreponse = 101, author = "Alice", quoteRef = 7, isEditable = true),
            samplePost().copy(numreponse = 205, author = "Bob", quoteRef = 19, isEditable = true),
        )
        val topic = fakeTopic(page = 2, totalPages = 2, posts = posts)
        val state = TopicUiState(
            request = TopicRequest(topic.cat, topic.post, topic.page, null),
            mode = TopicUiState.Mode.Loaded(topic),
            availablePages = listOf(1, 2),
            isAuthenticated = true,
            postActions = PostActionPreferences(placement = PostActionPlacement.BOTH),
        )
        val quotes = mutableListOf<QuoteLocator>()
        val fullEditorQuotes = mutableListOf<QuoteLocator>()
        val toggles = mutableListOf<QuoteLocator>()
        val edits = mutableListOf<Triple<Int, Int, Int>>()
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false) {
                TopicPostList(
                    state = state,
                    listState = rememberLazyListState(),
                    pollManualExpanded = null,
                    multiQuoteSelection = emptyList(),
                    onQuoteRequested = { quotes += it.locator },
                    onQuoteFullEditorRequested = { fullEditorQuotes += it.locator },
                    onToggleMultiQuote = { toggles += it.locator },
                    onEdit = { subcat, page, id -> edits += Triple(subcat, page, id) },
                )
            }
        }

        for (post in posts) {
            val card = SemanticsMatcher.keyIsDefined(PostCardShellContainerColorKey) and
                hasAnyDescendant(hasText(post.author))
            for (row in listOf(TOPIC_POST_IDENTITY_BAND_TAG, TOPIC_POST_ACTIONS_ROW_TAG)) {
                val inRow = hasAnyAncestor(card) and hasAnyAncestor(hasTestTag(row))
                val quote = composeTestRule.onNode(inRow and hasText("Citer")).assertIsDisplayed()
                quote.performClick()
                quote.performTouchInput { longClick() }
                composeTestRule.onNode(inRow and hasContentDescription(ADD_DESC)).assertIsDisplayed().performClick()
                composeTestRule.onNode(inRow and hasText("Modifier")).assertIsDisplayed().performClick()
            }
        }

        val locators = posts.flatMap { post -> List(2) { QuoteLocator(topic.page, post.numreponse, post.quoteRef) } }
        assertEquals(locators, quotes)
        assertEquals(locators, fullEditorQuotes)
        assertEquals(locators, toggles)
        assertEquals(posts.flatMap { post -> List(2) { Triple(topic.subcat, topic.page, post.numreponse) } }, edits)
    }

    @Test
    fun `both text rows share selection and keep their targets below the long pseudo at large font scale`() {
        val selected = mutableStateOf(true)
        val author = "A deliberately very long author name for the narrow header"
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    TopicPostCard(
                        post = samplePost().copy(author = author),
                        citedCount = 0,
                        postActions = PostActionPreferences(placement = PostActionPlacement.BOTH),
                        onQuote = {},
                        onEdit = {},
                        onOpenMenu = {},
                        onToggleMultiQuote = { selected.value = !selected.value },
                        multiQuoteSelected = selected.value,
                    )
                }
            }
        }

        val header = hasAnyAncestor(hasTestTag(TOPIC_POST_IDENTITY_BAND_TAG))
        val footer = hasAnyAncestor(hasTestTag(TOPIC_POST_ACTIONS_ROW_TAG))
        val authorNode = composeTestRule.onNodeWithText(author)
        val layouts = mutableListOf<TextLayoutResult>()
        authorNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertTrue(layouts.single().isLineEllipsized(0))
        val firstRowBottom = composeTestRule.onNodeWithContentDescription("Options du post")
            .fetchSemanticsNode().boundsInRoot.bottom

        for (action in listOf(hasText("Modifier"), hasText("Citer"), hasContentDescription(REMOVE_DESC))) {
            val node = composeTestRule.onNode(header and action)
            node.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            assertTrue(node.fetchSemanticsNode().boundsInRoot.top >= firstRowBottom)
        }
        composeTestRule.onAllNodes(hasText(REMOVE_LABEL)).assertCountEquals(0)
        composeTestRule.onAllNodes(hasText(REMOVE_LABEL), useUnmergedTree = true).assertCountEquals(2)
        composeTestRule.onNode(header and hasContentDescription(REMOVE_DESC)).assertIsSelected().performClick()
        composeTestRule.onNode(header and hasContentDescription(ADD_DESC)).assertIsNotSelected()
        composeTestRule.onNode(footer and hasContentDescription(ADD_DESC)).assertIsNotSelected().performClick()
        composeTestRule.onAllNodes(hasContentDescription(REMOVE_DESC)).assertCountEquals(2)
    }

    @Test
    fun `the topic header quotes a recap in a writable session and follows the existing gates`() {
        val recap = samplePost().copy(quoteRef = 0)
        val topic = fakeTopic(page = 2, totalPages = 2, posts = listOf(recap))
        val initialState = TopicUiState(
            request = TopicRequest(cat = topic.cat, post = topic.post, page = topic.page, scrollTo = null),
            mode = TopicUiState.Mode.Loaded(topic),
            availablePages = listOf(1, 2),
            isAuthenticated = true,
            postActions = HEADER_ICONS,
        )
        val state = mutableStateOf(initialState)
        val locators = mutableListOf<QuoteLocator>()
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicPostList(
                    state = state.value,
                    listState = rememberLazyListState(),
                    pollManualExpanded = null,
                    multiQuoteSelection = emptyList(),
                    onQuoteRequested = { locators += it.locator },
                    onToggleMultiQuote = { locators += it.locator },
                )
            }
        }

        val quote = composeTestRule.onNodeWithContentDescription("Citer")
        val add = composeTestRule.onNodeWithContentDescription(ADD_DESC)
        quote.performClick()
        add.performClick()
        val locator = QuoteLocator(page = 2, numreponse = recap.numreponse, ref = 0)
        assertEquals(listOf(locator, locator), locators)

        composeTestRule.runOnIdle {
            state.value = initialState.copy(mode = TopicUiState.Mode.Loaded(topic.copy(canReply = false)))
        }
        quote.assertDoesNotExist()
        add.assertDoesNotExist()

        composeTestRule.runOnIdle { state.value = initialState.copy(isAuthenticated = false) }
        quote.assertDoesNotExist()
        add.assertDoesNotExist()
    }

    @Test
    @Config(shadows = [NoopTopicShadowMagnifier::class, TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `selecting text in a revealed blocked post follows the same routing as the quote tap`() {
        val text = "Selected"
        val post = samplePost().copy(content = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text(text))))))
        val topic = fakeTopic(page = 2, totalPages = 2, posts = listOf(post))
        val loaded = TopicUiState.Mode.Loaded(topic, hiddenNumreponses = setOf(post.numreponse))
        val initial = TopicUiState(
            request = TopicRequest(cat = topic.cat, post = topic.post, page = topic.page, scrollTo = null),
            mode = loaded,
            isAuthenticated = true,
            availablePages = listOf(1, 2),
            writingSurfacePreset = WritingSurfacePreset.FULL_EDITOR,
        )
        val state = mutableStateOf(initial)
        val full = mutableListOf<QuoteSelection>()
        val quick = mutableListOf<QuoteSelection>()
        var menu: TextContextMenuDataProvider? = null
        val previewParser = BbcodePreviewParser { bbcode ->
            assertEquals("[quotemsg=1,1,1]$text[/quotemsg]", bbcode)
            PostContent(listOf(PostBlock.Quote(null, 1, 1, post.content)))
        }
        val toolbar = object : TextContextMenuProvider {
            override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                menu = dataProvider
                awaitCancellation()
            }
        }
        val session = object : TextContextMenuSession {
            override fun close() = Unit
        }
        composeTestRule.setContent {
            rememberImageActionsModel()
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalTextContextMenuToolbarProvider provides toolbar,
                    LocalQuoteSelectionPreviewParser provides previewParser,
                ) {
                    TopicContent(
                        state = state.value, listState = rememberLazyListState(),
                        onIntent = {}, onBack = {}, onReply = { _, _, quotes -> full += quotes },
                        prepareSheetQuotes = { quotes, _ -> quick += quotes },
                        onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> },
                        onOpenPage = {}, onCitingPostClick = {},
                    )
                }
            }
        }
        val body = composeTestRule.onNodeWithText(text)
        body.assertDoesNotExist()
        composeTestRule.onNodeWithText("Afficher").performClick()
        val layouts = mutableListOf<TextLayoutResult>()
        body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val point = layouts.single().getBoundingBox(0).center
        fun quoteAction(): TextContextMenuItem? = checkNotNull(menu).data().components
            .filterIsInstance<TextContextMenuItem>().singleOrNull { it.label == "Citer" }

        composeTestRule.onNodeWithText("Citer").performClick()
        assertEquals(post.toQuoteSelection(topic.page), full.single())
        composeTestRule.runOnIdle { full.clear() }
        body.performTouchInput { longClick(point) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) { menu != null }
        composeTestRule.runOnIdle {
            assertTrue(full.isEmpty())
            state.value = initial.copy(isAuthenticated = false)
        }
        composeTestRule.runOnIdle {
            assertEquals(null, quoteAction())
            state.value = initial.copy(mode = loaded.copy(topic = topic.copy(canReply = false)))
        }
        composeTestRule.runOnIdle {
            assertEquals(null, quoteAction())
            state.value = initial
        }
        composeTestRule.runOnIdle { checkNotNull(quoteAction()).onClick(session) }
        assertEquals("Selected", (full.single().body as QuoteBody.Excerpt).bbcode)
        assertTrue(quick.isEmpty())

        composeTestRule.runOnIdle { state.value = initial.copy(writingSurfacePreset = WritingSurfacePreset.SHEET) }
        composeTestRule.onNodeWithText("Citer").performClick()
        assertEquals(post.toQuoteSelection(topic.page), quick.single())
        composeTestRule.runOnIdle { quick.clear() }
        body.performTouchInput { longClick(point) }
        composeTestRule.runOnIdle { checkNotNull(quoteAction()).onClick(session) }
        assertEquals(full, quick)
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `an older excerpt cannot consume the card basket before its successful send`() {
        val post = samplePost()
        val topic = fakeTopic(page = 2, totalPages = 2, posts = listOf(post))
        val basket = listOf(post.toQuoteSelection(topic.page))
        val state = TopicUiState(
            request = TopicRequest(topic.cat, topic.post, topic.page, null),
            mode = TopicUiState.Mode.Loaded(topic),
            availablePages = listOf(1, 2),
            isAuthenticated = true,
            writingSurfacePreset = WritingSurfacePreset.SHEET,
        )
        val drafts = VersionedEditorDraftStore()
        val key = EditorDraftKey.reply(topic.cat, topic.post)
        val pending = PendingInlineQuoteRequest(topic.cat, topic.post, listOf(
            PendingInlineQuoteRequest.Quote(post.numreponse, topic.page, post.quoteRef, QuoteBody.Excerpt("part")),
        ))
        drafts.preload(key, Draft("", pendingInlineQuoteRequest = pending))
        val full = "[quotemsg=${post.numreponse}]full[/quotemsg]"
        val excerpt = full.replace("]full", "]part")
        val replies = FakeQuickReplyRepository(quotePrefills = mapOf(post.numreponse to full))
        val request = QuickReplyRequest(topic.cat, topic.subcat, topic.post, topic.page)
        var consumed = 0
        lateinit var sheet: QuickReplyViewModel
        composeTestRule.setContent {
            sheet = viewModel {
                QuickReplyViewModel(
                    request, SavedStateHandle(), replies, TopicReplyQuoteMaterializer(replies),
                    EditorSessionResources(
                        drafts, FakeUserPreferencesRepository(quoteCardsEnabled = true),
                        quickReplyAuthRepository(), DiagnosticsClock { System.nanoTime() }, DiagnosticsLog(),
                    ),
                )
            }
            rememberImageActionsModel()
            RedfaceTheme(darkTheme = false) {
                TopicContent(
                    state = state, listState = rememberLazyListState(),
                    onIntent = {}, onBack = {}, onReply = { _, _, _ -> },
                    onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> },
                    onOpenPage = {}, onCitingPostClick = {},
                    multiQuoteSelections = basket,
                    onQuickReplyBasketConsumed = { _, _ -> consumed++ },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Citer 1 message sélectionné").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            assertEquals("$excerpt\n", drafts.saved[key]?.body)
            assertEquals(basket, sheet.state.value.quotes)
            assertEquals(0, consumed)
        }
        composeTestRule.onNodeWithText("Envoyer").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, consumed)
        assertEquals(listOf("$full\n\n$excerpt\n"), replies.submittedBodies)
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `a revealed blocked post offers quote actions in the footer and menu`() {
        assertRevealedPostQuoteActions(inHeader = false)
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `a revealed blocked post offers quote actions in the header and menu`() {
        assertRevealedPostQuoteActions(inHeader = true)
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `blocking an author again on the same page collapses the post and clears its selection`() {
        val post = samplePost()
        val initial = blockedTopicState(post)
        val loaded = initial.mode as TopicUiState.Mode.Loaded
        val state = mutableStateOf(initial)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        mountQuoteTopic(state, basket) { intent ->
            if (intent is TopicIntent.SetAuthorBlocked) {
                assertEquals(post.author, intent.author)
                val hidden = if (intent.blocked) loaded.hiddenNumreponses else emptySet()
                state.value = initial.copy(mode = loaded.copy(hiddenNumreponses = hidden))
            }
        }

        val reveal = composeTestRule.onNodeWithText(context.getString(UiR.string.post_hidden_reveal))
        val menu = composeTestRule.onNodeWithContentDescription(context.getString(R.string.topic_post_menu_action))
        val quoteFab = singleQuoteFab()
        reveal.assertIsDisplayed().performClick()
        composeTestRule.onNodeWithContentDescription(ADD_DESC).performClick()
        quoteFab.assertIsDisplayed()

        menu.performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.topic_post_menu_unblock_author))
            .performScrollTo().performClick()
        reveal.assertDoesNotExist()
        quoteFab.assertIsDisplayed()

        menu.performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.topic_post_menu_block_author))
            .performScrollTo().performClick()
        reveal.assertIsDisplayed()
        quoteFab.assertDoesNotExist()
        composeTestRule.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `returning to a page collapses its previously revealed post and clears its selection`() {
        val post = samplePost()
        val initial = blockedTopicState(post, totalPages = 3)
        val loaded = initial.mode as TopicUiState.Mode.Loaded
        val nextPost = post.copy(numreponse = post.numreponse + 1, author = "Bob")
        val nextTopic = loaded.topic.copy(page = 3, posts = listOf(nextPost))
        val next = initial.copy(
            request = initial.request.copy(page = nextTopic.page),
            mode = TopicUiState.Mode.Loaded(nextTopic),
        )
        val state = mutableStateOf(initial)
        val basket = mutableStateOf(emptyList<QuoteSelection>())
        mountQuoteTopic(state, basket)

        val reveal = composeTestRule.onNodeWithText(context.getString(UiR.string.post_hidden_reveal))
        val quoteFab = singleQuoteFab()
        reveal.assertIsDisplayed().performClick()
        composeTestRule.onNodeWithContentDescription(ADD_DESC).performClick()
        quoteFab.assertIsDisplayed()

        composeTestRule.runOnIdle { state.value = next }
        composeTestRule.onNodeWithText(nextPost.author).assertIsDisplayed()
        quoteFab.assertIsDisplayed()

        composeTestRule.runOnIdle { state.value = initial }
        reveal.assertIsDisplayed()
        quoteFab.assertDoesNotExist()
        composeTestRule.runOnIdle { assertTrue(basket.value.isEmpty()) }
    }

    private fun assertRevealedPostQuoteActions(inHeader: Boolean) {
        val post = samplePost()
        val preferences = if (inHeader) HEADER_ICONS else PostActionPreferences()
        val initial = blockedTopicState(post).copy(postActions = preferences)
        val basket = mutableStateOf(listOf(post.toQuoteSelection(initial.request.page)))
        mountQuoteTopic(mutableStateOf(initial), basket)

        val footerQuote = composeTestRule.onNodeWithText("Citer")
        val headerQuote = composeTestRule.onNodeWithContentDescription("Citer")
        val addLabel = composeTestRule.onNodeWithText(ADD_LABEL, useUnmergedTree = true)
        val add = composeTestRule.onNodeWithContentDescription(ADD_DESC)
        val menu = composeTestRule.onNodeWithContentDescription("Options du post")
        val quoteFab = singleQuoteFab()
        footerQuote.assertDoesNotExist()
        headerQuote.assertDoesNotExist()
        addLabel.assertDoesNotExist()
        add.assertDoesNotExist()
        menu.assertDoesNotExist()
        quoteFab.assertDoesNotExist()

        composeTestRule.onNodeWithText("Afficher").performClick()
        val actionBand = if (inHeader) TOPIC_POST_IDENTITY_BAND_TAG else TOPIC_POST_ACTIONS_ROW_TAG
        val inActionBand = hasAnyAncestor(hasTestTag(actionBand))
        val quote = if (inHeader) {
            addLabel.assertDoesNotExist()
            headerQuote
        } else {
            addLabel.assertIsDisplayed()
            footerQuote
        }
        quote.assert(inActionBand).assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        add.assert(inActionBand).assertIsDisplayed().performClick()
        quoteFab.assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(REMOVE_DESC).assert(inActionBand).performClick()

        menu.performClick()
        composeTestRule.onNodeWithText("Citer le début").assertHasClickAction()
        composeTestRule.onNodeWithText("Ne plus masquer cet utilisateur").assertExists()
        composeTestRule.onNodeWithText(ADD_DESC).assertHasClickAction().performClick()
        quoteFab.assertIsDisplayed()
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun singleQuoteFab() = composeTestRule.onNodeWithContentDescription(
        context.resources.getQuantityString(R.plurals.topic_fab_multi_quote, 1, 1),
    )

    private fun blockedTopicState(post: Post, totalPages: Int = 2): TopicUiState {
        val topic = fakeTopic(page = 2, totalPages = totalPages, posts = listOf(post))
        return TopicUiState(
            request = TopicRequest(topic.cat, topic.post, topic.page, null),
            mode = TopicUiState.Mode.Loaded(topic, hiddenNumreponses = setOf(post.numreponse)),
            availablePages = (1..totalPages).toList(),
            isAuthenticated = true,
        )
    }

    private fun mountQuoteTopic(
        state: MutableState<TopicUiState>,
        basket: MutableState<List<QuoteSelection>>,
        onIntent: (TopicIntent) -> Unit = {},
    ) {
        composeTestRule.setContent {
            rememberImageActionsModel()
            RedfaceTheme(darkTheme = false) {
                TopicContent(
                    state = state.value,
                    listState = rememberLazyListState(), onIntent = onIntent, onBack = {}, onReply = { _, _, _ -> },
                    onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> }, onOpenPage = {}, onCitingPostClick = {},
                    multiQuoteSelections = basket.value,
                    onToggleMultiQuote = { selection ->
                        basket.value = if (basket.value.any { it.numreponse == selection.numreponse }) {
                            basket.value.filterNot { it.numreponse == selection.numreponse }
                        } else {
                            basket.value + selection
                        }
                    },
                )
            }
        }
    }

    @Composable
    private fun rememberImageActionsModel() {
        viewModel {
            PostImageActionsViewModel(object : PostImageSaver {
                override suspend fun save(url: String) = error("Unexpected image action")
            })
        }
    }

    private fun samplePost(): Post = Post(
        numreponse = 16244,
        author = "XaTriX",
        date = Instant.EPOCH,
        content = PostContent(blocks = emptyList()),
        avatarUrl = null,
        isEditable = false,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
        quoteRef = 1,
        profileId = null,
    )

    private companion object {
        val HEADER_ICONS = PostActionPreferences(PostActionPlacement.TOP, PostActionFormat.ICONS)
        const val ADD_LABEL = "+ Citer"
        const val REMOVE_LABEL = "✓ Cité"
        const val ADD_DESC = "Ajouter à la citation multiple"
        const val REMOVE_DESC = "Retirer de la citation multiple"
    }
}

package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsClock
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.editor.EditorDraftKey
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.Draft
import fr.forumhfr.redface2.core.domain.editor.EditorSessionResources
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.VersionedEditorDraftStore
import fr.forumhfr.redface2.core.domain.media.PostImageSaver
import fr.forumhfr.redface2.core.domain.write.ReplyRepository
import fr.forumhfr.redface2.core.domain.write.TopicReplyQuoteMaterializer
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyContext
import fr.forumhfr.redface2.core.model.write.ReplyForm
import fr.forumhfr.redface2.core.model.write.ReplySubmitResult
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.LocalQuoteSelectionPreviewParser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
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
        composeTestRule.onNodeWithText(ADD_LABEL).assertIsDisplayed()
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

        composeTestRule.onNodeWithText(REMOVE_LABEL).assertIsDisplayed()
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
                    quoteActionsInHeader = inHeader.value,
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
        composeTestRule.onNodeWithText("Modifier").assert(footer).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("édité").assert(header).assertIsDisplayed()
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

        assertEquals(listOf("add", "quote", "remove", "add", "quote", "full editor"), events)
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
            quoteActionsInHeader = true,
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
    fun `selected quote uses the same full editor and quick reply routing as the tap`() {
        val text = "Selected"
        val post = samplePost().copy(content = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text(text))))))
        val topic = fakeTopic(page = 2, totalPages = 2, posts = listOf(post))
        val initial = TopicUiState(
            request = TopicRequest(cat = topic.cat, post = topic.post, page = topic.page, scrollTo = null),
            mode = TopicUiState.Mode.Loaded(topic),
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
        val layouts = mutableListOf<TextLayoutResult>()
        body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val point = layouts.single().getBoundingBox(0).center
        fun quoteAction(): TextContextMenuItem? = checkNotNull(menu).data().components
            .filterIsInstance<TextContextMenuItem>().singleOrNull { it.label == "Citer" }

        composeTestRule.onNodeWithText("Citer").performClick()
        assertEquals(post.toQuoteSelection(topic.page), full.single())
        composeTestRule.runOnIdle { full.clear() }
        body.performTouchInput { longClick(point) }
        composeTestRule.runOnIdle {
            assertTrue(full.isEmpty())
            state.value = initial.copy(isAuthenticated = false)
        }
        composeTestRule.runOnIdle {
            assertEquals(null, quoteAction())
            state.value = initial.copy(mode = TopicUiState.Mode.Loaded(topic.copy(canReply = false)))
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
        val replies = mockk<ReplyRepository>()
        coEvery { replies.fetchReplyForm(any()) } coAnswers {
            val context = firstArg<ReplyContext>()
            ReplyForm("hash", "topic", emptyMap(), false, full.takeIf { context.quotedNumreponse != null }.orEmpty())
        }
        coEvery { replies.submitReply(any(), any(), any(), any()) } returns ReplySubmitResult.Success(null, null)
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
        coVerify(exactly = 1) { replies.submitReply(any(), any(), "$full\n\n$excerpt\n", any()) }
    }

    @Test
    @Config(shadows = [TopicLandingAlignmentComposeTest.ImageMenuFactory::class])
    fun `a revealed blocked post keeps its menu without quote actions`() {
        val post = samplePost()
        val topic = fakeTopic(page = 2, totalPages = 2, posts = listOf(post))
        composeTestRule.setContent {
            rememberImageActionsModel()
            RedfaceTheme(darkTheme = false) {
                TopicContent(
                    state = TopicUiState(
                        request = TopicRequest(topic.cat, topic.post, topic.page, null),
                        mode = TopicUiState.Mode.Loaded(topic, hiddenNumreponses = setOf(post.numreponse)),
                        availablePages = listOf(1, 2), isAuthenticated = true,
                    ),
                    listState = rememberLazyListState(), onIntent = {}, onBack = {}, onReply = { _, _, _ -> },
                    onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> }, onOpenPage = {},
                    onCitingPostClick = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Afficher").performClick()
        composeTestRule.onNodeWithText("Citer").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Options du post").performClick()
        composeTestRule.onNodeWithText("Citer le début").assertDoesNotExist()
        composeTestRule.onNodeWithText(ADD_DESC).assertDoesNotExist()
        composeTestRule.onNodeWithText("Ne plus masquer cet utilisateur").assertExists()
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
        const val ADD_LABEL = "+ Citer"
        const val REMOVE_LABEL = "✓ Cité"
        const val ADD_DESC = "Ajouter à la citation multiple"
        const val REMOVE_DESC = "Retirer de la citation multiple"
    }
}

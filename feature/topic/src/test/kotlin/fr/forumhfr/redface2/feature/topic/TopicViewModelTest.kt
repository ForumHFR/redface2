package fr.forumhfr.redface2.feature.topic

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import fr.forumhfr.redface2.core.domain.author.AuthorRoleRepository
import fr.forumhfr.redface2.core.domain.auth.AuthRepository
import fr.forumhfr.redface2.core.domain.blacklist.BlacklistRepository
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsClock
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.error.HfrErrorKind
import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.editor.EditorDraftKey
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore
import fr.forumhfr.redface2.core.domain.editor.EditorSessionResources
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.VersionedEditorDraftStore
import fr.forumhfr.redface2.core.domain.flags.FavoriteMoveConfirmationRequired
import fr.forumhfr.redface2.core.domain.flags.FlagLookup
import fr.forumhfr.redface2.core.domain.flags.FlagRepository
import fr.forumhfr.redface2.core.domain.flags.FlagsResult
import fr.forumhfr.redface2.core.domain.preferences.AppLauncherIcon
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostImageCorners
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.domain.preferences.SmileyPickerDecoration
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.ProxyConfig
import fr.forumhfr.redface2.core.domain.preferences.StartScreenPreference
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.search.SearchRepository
import fr.forumhfr.redface2.core.domain.topic.NoTopicSearchResultsException
import fr.forumhfr.redface2.core.domain.topic.PostSourceRepository
import fr.forumhfr.redface2.core.domain.topic.PostSourceResult
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.domain.topic.TopicSearchRepository
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionRecorder
import fr.forumhfr.redface2.core.model.TopicSearchForm
import fr.forumhfr.redface2.core.model.write.FlagAddContext
import fr.forumhfr.redface2.core.model.TopicSearchRequest
import fr.forumhfr.redface2.core.model.search.SearchRequest
import fr.forumhfr.redface2.core.model.search.SearchResultPage
import fr.forumhfr.redface2.core.domain.upload.UploadProviderId
import fr.forumhfr.redface2.core.model.editor.EditorImageInsert
import fr.forumhfr.redface2.core.model.editor.EditorPreviewKey
import fr.forumhfr.redface2.core.model.editor.EditorShortcut
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.domain.write.ModerationRepository
import fr.forumhfr.redface2.core.model.write.ModerationAlertState
import fr.forumhfr.redface2.core.model.write.ModerationAlertOutcome
import fr.forumhfr.redface2.core.domain.write.DeletePostRepository
import fr.forumhfr.redface2.core.domain.write.DeletePostResult
import fr.forumhfr.redface2.core.domain.write.PollVoteRepository
import fr.forumhfr.redface2.core.domain.write.TopicReplyQuoteMaterializer
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.model.blacklist.BlacklistEntry
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.write.EditPostContext
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.PostExcerptRange
import fr.forumhfr.redface2.core.model.write.PostExcerptResult
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection
import fr.forumhfr.redface2.core.model.write.ReplyContext
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.PostSubmitOperation
import fr.forumhfr.redface2.core.model.write.ReplyFailureReason
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.PollOption
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.write.PollCloseResult
import fr.forumhfr.redface2.core.model.write.PollVoteChoice
import fr.forumhfr.redface2.core.model.write.PollVoteFailureReason
import fr.forumhfr.redface2.core.model.write.PollVoteForm
import fr.forumhfr.redface2.core.model.write.PollVoteResult
import java.io.IOException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TopicViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `full editor waits for the durable request and coalesces duplicate taps`() = runTest {
        val drafts = VersionedEditorDraftStore()
        val returned = CompletableDeferred<Unit>()
        drafts.saveReturnGate = returned
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
        )
        val quotes = listOf(QuoteSelection(
            QuoteLocator(1, 101, null), "alice", "preview",
        ))
        val openings = mutableListOf<List<QuoteSelection>>()
        model.prepareEditorQuotes(quotes, openings::add)
        runCurrent()
        model.prepareEditorQuotes(quotes, openings::add)
        assertTrue(openings.isEmpty())
        val entry = drafts.entries[EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)]
        assertEquals(listOf(101), entry?.draft?.pendingInlineQuoteRequest?.quotes?.map { it.numreponse })
        returned.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(emptyList<QuoteSelection>()), openings)
        assertEquals(1, drafts.writes)
        destroyViewModel(model)
    }

    @Test
    fun `edit opens while an ordinary inline quote is still writing`() = runTest {
        val enqueueReturned = CompletableDeferred<Unit>()
        val drafts = VersionedEditorDraftStore().apply { saveReturnGate = enqueueReturned }
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            userPreferencesRepository = FakeUserPreferencesRepository(quoteCardsEnabled = false),
            draftStore = drafts,
        )
        var routeCurrent = true
        var quoteOpenings = 0
        val quote = QuoteSelection(QuoteLocator(1, 101, null), "alice", "preview")
        model.prepareEditorQuotes(listOf(quote)) {
            if (routeCurrent) quoteOpenings++
        }
        runCurrent()
        assertEquals(1, drafts.writes)
        assertEquals(0, quoteOpenings)

        model.prepareEditorOpening {
            routeCurrent = false // Navigation makes the topic route inactive.
            model.onTopicRouteLeft()
        }
        val editedDuringWrite = !routeCurrent
        enqueueReturned.complete(Unit)
        runCurrent()

        assertTrue(editedDuringWrite)
        assertEquals(0, quoteOpenings)
        destroyViewModel(model)
    }

    @Test
    fun `selected quote is stored inline even with cards enabled`() = runTest {
        val drafts = VersionedEditorDraftStore()
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            userPreferencesRepository = FakeUserPreferencesRepository(quoteCardsEnabled = true),
            draftStore = drafts,
        )
        val body = QuoteBody.Excerpt("[b]part[/b]")
        val selected = QuoteSelection(QuoteLocator(2, 101, null), "alice", "preview", body)
        val openings = mutableListOf<List<QuoteSelection>>()
        model.prepareEditorQuotes(listOf(selected), openings::add)
        advanceUntilIdle()
        assertEquals(listOf(emptyList<QuoteSelection>()), openings)
        val key = EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)
        assertEquals(body, drafts.entries[key]?.draft?.pendingInlineQuoteRequest?.quotes?.single()?.body)
        model.prepareEditorQuotes(listOf(selected.copy(body = QuoteBody.Full)), openings::add)
        advanceUntilIdle()
        assertEquals(listOf(selected.copy(body = QuoteBody.Full)), openings.last())
        destroyViewModel(model)
    }

    @Test
    fun `a revealed blocked post is resolved at the click and only the enrichment is persisted`() = runTest {
        val post = fakePost(101, author = "Alice")
        val source = CompletableDeferred<PostSourceResult>()
        val repository = TestPostSourceRepository { source.await() }
        val fallback = QuoteBody.Excerpt("part")
        val enriched = QuoteBody.Excerpt("[b]part[/b]")
        val target = TopicExcerptTarget(post, page = 1, wasRevealed = true)
        val excerpt = selectionRequest(fallback) { error("Expected enrichment") }
        val capture = CompletableDeferred<TopicExcerptRequest>()
        val drafts = VersionedEditorDraftStore()
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(post))))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            blacklistRepository = FakeBlacklistRepository(setOf("alice")),
            draftStore = drafts,
            postSourceRepository = repository,
            bbcodePreviewParser = object : BbcodePreviewParser {
                override fun parsePreview(bbcode: String): PostContent = error("No preview requested")

                override suspend fun resolveExcerpt(
                    source: String?,
                    displayed: PostContent,
                    selection: PostExcerptSelection,
                ): PostExcerptResult {
                    assertEquals("[b]part[/b]", source)
                    assertEquals(post.content, displayed)
                    assertEquals(excerpt.selection, selection)
                    return PostExcerptResult.Enriched(enriched)
                }
            },
        )
        runCurrent()
        assertTrue(repository.calls.isEmpty())
        val hidden = target.copy(wasRevealed = false)
        model.prepareSelectionQuote(hidden, { true }, { error("Hidden post") }) { _, _ -> error("Hidden post") }
        runCurrent()
        assertTrue(repository.calls.isEmpty())
        var opened = false
        model.prepareSelectionQuote(target, { true }, { capture.await() }) { _, _ -> opened = true }
        runCurrent()
        assertTrue(repository.calls.isEmpty())
        capture.complete(excerpt)
        runCurrent()
        assertEquals(listOf(SAMPLE_CAT to post.numreponse), repository.calls)
        assertTrue(drafts.entries.isEmpty())
        assertFalse(opened)

        source.complete(PostSourceResult.Found("[b]part[/b]"))
        advanceUntilIdle()
        assertEquals(enriched, drafts.pendingSelectionBody())
        assertTrue(opened)
        destroyViewModel(model)
    }

    @Test
    fun `source timeout stores the fallback and the ordinary quote form supplies the shell`() = runTest {
        val post = fakePost(101)
        val repository = TestPostSourceRepository { awaitCancellation() }
        val fallback = QuoteBody.Excerpt("part")
        val formRepository = FakeQuickReplyRepository(
            quotePrefills = mapOf(101 to "[quotemsg=101,43,9]body[/quotemsg]"),
        )
        val drafts = VersionedEditorDraftStore()
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(post))))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
            postSourceRepository = repository,
        )
        runCurrent()
        var opened = false
        model.prepareSelectionQuote(TopicExcerptTarget(post, 1, false), { true }, {
            selectionRequest(fallback) { error("Expected fallback") }
        }) { _, _ ->
            opened = true
        }
        runCurrent()
        assertEquals(0, formRepository.fetchCalls)
        assertFalse(opened)

        advanceUntilIdle()
        assertEquals(1, repository.cancelled)
        assertTrue(opened)
        val savedBody = checkNotNull(drafts.pendingSelectionBody())
        assertEquals(fallback, savedBody)
        val context = ReplyContext(SAMPLE_CAT, SAMPLE_SUBCAT, SAMPLE_POST, 1, quotedNumreponse = 101)
        val prepared = TopicReplyQuoteMaterializer(formRepository).fetchFormWithQuotes(
            context, listOf(post.toQuoteSelection(1, savedBody)),
        )
        assertEquals(listOf(101), formRepository.fetchedQuotedNumreponses)
        assertEquals("[quotemsg=101,43,9]part[/quotemsg]", prepared.initialContent)
        destroyViewModel(model)
    }

    @Test
    fun `reply waits for a delayed selection quote and saves the typed draft`() = runTest {
        val post = fakePost(101)
        val source = CompletableDeferred<PostSourceResult>()
        val sourceRepository = TestPostSourceRepository { source.await() }
        val enqueueReturned = CompletableDeferred<Unit>()
        val drafts = VersionedEditorDraftStore().apply { saveReturnGate = enqueueReturned }
        val key = EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)
        val auth = FakeAuthRepository(AuthState.Authenticated("tester"))
        val preferences = FakeUserPreferencesRepository(quoteCardsEnabled = false)
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(post))))),
            authRepository = auth,
            userPreferencesRepository = preferences,
            draftStore = drafts,
            postSourceRepository = sourceRepository,
        )
        val repository = FakeQuickReplyRepository()
        val sheet = QuickReplyViewModel(
            QuickReplyRequest(SAMPLE_CAT, SAMPLE_SUBCAT, SAMPLE_POST, 1),
            SavedStateHandle(),
            repository,
            TopicReplyQuoteMaterializer(repository),
            EditorSessionResources(drafts, preferences, auth, DiagnosticsClock { 0L }, DiagnosticsLog()),
        )
        runCurrent()
        var quoteOpenings = 0
        model.prepareSelectionQuote(TopicExcerptTarget(post, 1, false), { true }, {
            selectionRequest(QuoteBody.Excerpt("part")) { error("Expected fallback") }
        }) { _, _ ->
            quoteOpenings++
        }
        runCurrent()
        assertEquals(listOf(SAMPLE_CAT to 101), sourceRepository.calls)

        var supersededOpenings = 0
        model.prepareEditorOpening { supersededOpenings++ }
        var replyOpenings = 0
        model.prepareEditorQuotes(emptyList()) { cards ->
            replyOpenings++
            sheet.onSheetAttached(1, cards, restored = false)
        }
        runCurrent()
        assertEquals(0, replyOpenings)
        assertEquals(0, drafts.writes)

        source.complete(PostSourceResult.Found("part"))
        runCurrent()
        assertEquals(QuoteBody.Excerpt("part"), drafts.pendingSelectionBody())
        assertEquals(0, replyOpenings)
        enqueueReturned.complete(Unit)
        runCurrent()
        assertEquals(1, replyOpenings)
        assertEquals(0, supersededOpenings)
        assertEquals(0, quoteOpenings)
        val quotedBody = "[quotemsg=101]part[/quotemsg]\n"
        assertEquals(quotedBody, sheet.state.value.text.text)
        assertTrue(sheet.state.value.pendingQuotes.isEmpty())
        val delivered = checkNotNull(drafts.entries[key])
        assertNull(delivered.draft.pendingInlineQuoteRequest)

        val typedBody = quotedBody + "My reply"
        sheet.onTextChanged(TextFieldValue(typedBody))
        sheet.effects.test {
            sheet.onDismissed()
            assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
            cancelAndIgnoreRemainingEvents()
        }
        val saved = checkNotNull(drafts.entries[key])
        assertEquals(delivered.version + 1, saved.version)
        assertEquals(typedBody, saved.draft.body)
        assertNull(saved.draft.pendingInlineQuoteRequest)
        destroyViewModel(sheet)
        destroyViewModel(model)
    }

    @Test
    fun `reply on a retained route reads the selection committed after leaving`() = runTest {
        val post = fakePost(101)
        val enqueueStarted = CompletableDeferred<Unit>()
        val allowEnqueue = CompletableDeferred<Unit>()
        val drafts = object : VersionedEditorDraftStore() {
            override suspend fun enqueueInlineQuoteRequest(
                owner: String?, key: String, request: PendingInlineQuoteRequest, expectedVersion: Long,
            ): EditorDraftStore.StoreWriteResult {
                enqueueStarted.complete(Unit)
                allowEnqueue.await()
                return super.enqueueInlineQuoteRequest(owner, key, request, expectedVersion)
            }
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("tester"))
        val preferences = FakeUserPreferencesRepository(quoteCardsEnabled = false)
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(post))))),
            authRepository = auth,
            userPreferencesRepository = preferences,
            draftStore = drafts,
            postSourceRepository = TestPostSourceRepository { PostSourceResult.Found("part") },
        )
        val repository = FakeQuickReplyRepository()
        val sheet = QuickReplyViewModel(
            QuickReplyRequest(SAMPLE_CAT, SAMPLE_SUBCAT, SAMPLE_POST, 1),
            SavedStateHandle(),
            repository,
            TopicReplyQuoteMaterializer(repository),
            EditorSessionResources(drafts, preferences, auth, DiagnosticsClock { 0L }, DiagnosticsLog()),
        )
        runCurrent()
        var quoteOpenings = 0
        model.prepareSelectionQuote(TopicExcerptTarget(post, 1, false), { true }, {
            selectionRequest(QuoteBody.Excerpt("part")) { error("Expected fallback") }
        }) { _, _ -> quoteOpenings++ }
        runCurrent()
        assertTrue(enqueueStarted.isCompleted)
        model.onTopicRouteLeft()
        runCurrent()

        // The same ViewModel receives the next gesture when its route returns to the foreground.
        var replyOpenings = 0
        model.prepareEditorQuotes(emptyList()) { cards ->
            replyOpenings++
            sheet.onSheetAttached(1, cards, restored = false)
        }
        runCurrent()
        assertEquals(0, drafts.writes)
        assertEquals(0, replyOpenings)

        allowEnqueue.complete(Unit)
        runCurrent()
        assertEquals(1, replyOpenings)
        assertEquals(0, quoteOpenings)
        val quotedBody = "[quotemsg=101]part[/quotemsg]\n"
        assertEquals(quotedBody, sheet.state.value.text.text)
        val delivered = checkNotNull(drafts.entries[EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)])
        assertEquals(2L, delivered.version)
        assertEquals(quotedBody, delivered.draft.body)
        assertNull(delivered.draft.pendingInlineQuoteRequest)
        destroyViewModel(sheet)
        destroyViewModel(model)
    }

    @Test
    fun `leaving a retained route during the source GET abandons the quote`() = runTest {
        assertExcerptCancelled { model, _ -> model.onTopicRouteLeft() }
    }

    @Test
    fun `switching pages during the source GET abandons the quote`() = runTest {
        assertExcerptCancelled { model, _ -> model.switchToPage(2) }
    }

    @Test
    fun `switching accounts during the source GET leaves the draft alone`() = runTest {
        assertExcerptCancelled { _, auth -> auth.emit(AuthState.Authenticated("other")) }
    }

    @Test
    fun `draft owner changing ahead of the visible account prevents a write`() = runTest {
        val post = fakePost(101)
        val drafts = VersionedEditorDraftStore().apply { activeOwner = "other" }
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(post))))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
            postSourceRepository = TestPostSourceRepository { PostSourceResult.NotFound },
        )
        runCurrent()
        model.prepareSelectionQuote(TopicExcerptTarget(post, 1, false), { true }, {
            selectionRequest(QuoteBody.Excerpt("part")) { error("Refused") }
        }) { _, _ ->
            error("A different account owns the draft")
        }
        advanceUntilIdle()
        assertEquals(0, drafts.writes)
        destroyViewModel(model)
    }

    private fun TestScope.assertExcerptCancelled(leave: (TopicViewModel, FakeAuthRepository) -> Unit) {
        val post = fakePost(101)
        val source = CompletableDeferred<PostSourceResult>()
        val repository = TestPostSourceRepository { source.await() }
        val drafts = VersionedEditorDraftStore()
        val auth = FakeAuthRepository(AuthState.Authenticated("tester"))
        val key = EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)
        drafts.preload(key, EditorDraftStore.Draft("existing text"))
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(
                flowOf(fakeTopic(1, 2, posts = listOf(post))),
                flowOf(fakeTopic(2, 2)),
            )),
            authRepository = auth,
            draftStore = drafts,
            postSourceRepository = repository,
        )
        runCurrent()
        model.prepareSelectionQuote(TopicExcerptTarget(post, 1, false), { true }, {
            selectionRequest(QuoteBody.Excerpt("part")) { error("Refused") }
        }) { _, _ ->
            error("Stale quote opened the editor")
        }
        runCurrent()
        assertEquals(1, repository.calls.size)
        leave(model, auth)
        runCurrent()
        source.complete(PostSourceResult.Found("part"))
        advanceUntilIdle()
        assertEquals(1, repository.cancelled)
        assertEquals("existing text", drafts.entries[key]?.draft?.body)
        assertNull(drafts.pendingSelectionBody())
        destroyViewModel(model)
    }

    private fun VersionedEditorDraftStore.pendingSelectionBody(): QuoteBody? =
        entries[EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)]?.draft?.pendingInlineQuoteRequest?.quotes?.single()?.body

    private fun selectionRequest(fallback: QuoteBody.Excerpt, onRefused: () -> Unit) =
        TopicExcerptRequest(
            PostExcerptSelection(listOf(PostExcerptRange("/0", 0, 4))),
            fallback,
            isStillVisible = { true },
            onRefused = onRefused,
        )

    @Test
    fun `failed quote storage keeps the editor closed and reports a controlled failure`() = runTest {
        val drafts = VersionedEditorDraftStore().apply { saveFailure = IOException("disk") }
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
        )
        val quote = QuoteSelection(
            QuoteLocator(1, 101, null), "alice", "preview",
        )
        model.effects.test {
            model.prepareEditorQuotes(listOf(quote)) { error("failed persistence must not navigate") }
            assertEquals(TopicEffect.QuotePreparationFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(drafts.entries.isEmpty())
        destroyViewModel(model)
    }

    @Test
    fun `M6 invalid inline coordinates produce a controlled preparation failure`() = runTest {
        val drafts = VersionedEditorDraftStore()
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
        )
        for (locator in listOf(QuoteLocator(0, 101, null), QuoteLocator(1, 0, null), QuoteLocator(1, 101, -1))) {
            model.effects.test {
                model.prepareEditorQuotes(listOf(QuoteSelection(locator, "alice", "preview"))) {
                    error("Invalid coordinates must not open an editor")
                }
                assertEquals(TopicEffect.QuotePreparationFailed, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
        assertTrue(drafts.entries.isEmpty())
        destroyViewModel(model)
    }

    @Test
    fun `M9 quote entry retries once after a closing sheet flush and preserves its last keystrokes`() = runTest {
        var calls = 0
        val drafts = object : VersionedEditorDraftStore() {
            override suspend fun enqueueInlineQuoteRequest(
                owner: String?, key: String, request: fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest,
                expectedVersion: Long,
            ): EditorDraftStore.StoreWriteResult {
                calls++
                if (calls == 1) {
                    super.saveIfVersion(owner, key, EditorDraftStore.Draft("closing sheet tail"), expectedVersion)
                }
                return super.enqueueInlineQuoteRequest(owner, key, request, expectedVersion)
            }
        }
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            draftStore = drafts,
        )
        val opened = mutableListOf<List<QuoteSelection>>()
        model.prepareEditorQuotes(listOf(QuoteSelection(QuoteLocator(1, 101, null), "alice", "preview")), opened::add)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(listOf(emptyList<QuoteSelection>()), opened)
        val row = checkNotNull(drafts.entries[EditorDraftKey.reply(SAMPLE_CAT, SAMPLE_POST)])
        assertEquals("closing sheet tail", row.draft.body)
        assertEquals(listOf(101), row.draft.pendingInlineQuoteRequest?.quotes?.map { it.numreponse })
        destroyViewModel(model)
    }

    @Test
    fun `card preference carries previews without creating an inline request`() = runTest {
        val drafts = VersionedEditorDraftStore()
        val model = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("tester")),
            userPreferencesRepository = FakeUserPreferencesRepository(quoteCardsEnabled = true),
            draftStore = drafts,
        )
        val quotes = listOf(QuoteSelection(
            QuoteLocator(1, 101, null), "alice", "preview",
        ))
        val openings = mutableListOf<List<QuoteSelection>>()
        model.prepareEditorQuotes(quotes, openings::add)
        advanceUntilIdle()
        assertEquals(listOf(quotes), openings)
        assertTrue(drafts.entries.isEmpty())
        destroyViewModel(model)
    }

    @Test
    fun `flow emitting one topic exposes loaded state with derived available pages`() = runTest {
        val topic = fakeTopic(page = 2, totalPages = 5)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.state.test {
            val loaded = awaitItem()
            val mode = assertMode<TopicUiState.Mode.Loaded>(loaded)
            assertEquals(topic, mode.topic)
            assertEquals(listOf(1, 2, 3, 4, 5), loaded.availablePages)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.calls)
        assertEquals(
            "anonymous prefetch warms both neighbours once the topic is loaded",
            listOf(1, 3).map { Triple(SAMPLE_CAT, SAMPLE_POST, it) },
            repository.prefetches,
        )
    }

    @Test
    fun `cited badge opens Idle then Loading and exposes returned posts without recounting`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 4)
        val citingPosts = listOf(fakePost(801, author = "Alice"), fakePost(802, author = "Bob"))
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1, posts = listOf(target))))).apply {
            citingResult = Result.success(citingPosts)
            citingGate = gate
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        assertEquals(
            CitingPostsSheetContent.Idle,
            CitingPostsSheetState(numreponse = target.numreponse, citedCount = 4).content,
        )

        viewModel.send(TopicIntent.OnCitedBadgeClick(target))

        val loading = requireNotNull(viewModel.state.value.citingPostsSheet)
        assertEquals(target.numreponse, loading.numreponse)
        assertEquals(4, loading.citedCount)
        assertEquals(CitingPostsSheetContent.Loading, loading.content)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, target.numreponse)), repository.citingCalls)

        gate.complete(Unit)
        advanceUntilIdle()

        val loaded = requireNotNull(viewModel.state.value.citingPostsSheet)
        assertEquals(CitingPostsSheetContent.Loaded(citingPosts), loaded.content)
        assertEquals("the title keeps the badge count, not the distinct row count", 4, loaded.citedCount)
    }

    @Test
    fun `citing-post failure maps the typed error and dismiss cancels a pending read`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 2)
        val failureGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))).apply {
            citingResult = Result.failure(HfrServerException(503, "https://forum.hardware.fr"))
            citingGate = failureGate
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        assertEquals(CitingPostsSheetContent.Loading, viewModel.state.value.citingPostsSheet?.content)
        failureGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            CitingPostsSheetContent.Error(HfrErrorKind.ServerDown),
            viewModel.state.value.citingPostsSheet?.content,
        )

        val dismissGate = CompletableDeferred<Unit>()
        repository.citingResult = Result.success(listOf(fakePost(900)))
        repository.citingGate = dismissGate
        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        viewModel.send(TopicIntent.OnDismissCitingSheet)
        assertEquals(null, viewModel.state.value.citingPostsSheet)
        dismissGate.complete(Unit)
        advanceUntilIdle()
        assertEquals("a cancelled read must not reopen the sheet", null, viewModel.state.value.citingPostsSheet)
    }

    @Test
    fun `same-page citing-post click returns to the tap anchor after landing`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 2)
        val citer = fakePost(numreponse = 801, author = "Alice")
        val departure = TopicScrollAnchor(index = 3, offset = 17)
        val arrival = TopicScrollAnchor(index = 9, offset = 31)
        val probeGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 1, posts = listOf(target, citer)))),
        ).apply {
            citingResult = Result.success(listOf(citer))
        }
        val search = FakeSearchRepository(pageToResolve = 1, resolveGate = probeGate)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = search,
        )
        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        advanceUntilIdle()
        viewModel.reportPageAnchor(departure)

        viewModel.effects.test {
            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            assertEquals(null, viewModel.state.value.citingPostsSheet)
            assertEquals(
                listOf(Triple(SAMPLE_CAT, SAMPLE_POST, citer.numreponse)),
                search.resolveCalls,
            )
            expectNoEvents()
            // A later settle during the probe must not replace the tap-time departure.
            viewModel.reportPageAnchor(TopicScrollAnchor(index = 5, offset = 4))
            probeGate.complete(Unit)
            advanceUntilIdle()
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertTrue(viewModel.state.value.canReturnFromJump)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToAnchor(departure, page = 1), awaitItem())
            assertEquals(1, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(1, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cross-page citing-post click returns to the departure page and anchor`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 1)
        val citer = fakePost(numreponse = 900, author = "Alice")
        val departure = TopicScrollAnchor(index = 3, offset = 17)
        val arrival = TopicScrollAnchor(index = 8, offset = 29)
        val origin = fakeTopic(2, 4, posts = listOf(target))
        val repository = FakeTopicRepository(
            listOf(flowOf(origin), flowOf(fakeTopic(4, 4, posts = listOf(citer))), flowOf(origin)),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = FakeSearchRepository(pageToResolve = 4),
        )
        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        advanceUntilIdle()
        // The stored position deliberately differs from the tap-time departure.
        viewModel.reportPageAnchor(TopicScrollAnchor(index = 1, offset = 5))

        viewModel.effects.test {
            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertEquals(4, viewModel.state.value.request.page)
            assertTrue(viewModel.state.value.canReturnFromJump)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToAnchor(departure, page = 2), awaitItem())
            assertEquals(2, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(2, 4, 2), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deep-link landing without an anchor report returns to the badge post after a cross-page jump`() = runTest {
        val target = fakePost(numreponse = 2805153, citedCount = 1)
        val citer = fakePost(numreponse = 2805200)
        val origin = fakeTopic(94, 95, posts = listOf(fakePost(100), fakePost(200), target, fakePost(300)))
        val repository = FakeTopicRepository(
            listOf(flowOf(origin), flowOf(fakeTopic(95, 95, posts = listOf(citer))), flowOf(origin)),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val handle = SavedStateHandle()
        val alignment = TopicListAlignment()
        val viewModel = topicViewModel(
            request = topicRequest(page = 94, scrollTo = target.numreponse),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = FakeSearchRepository(pageToResolve = 95),
            savedStateHandle = handle,
        )

        viewModel.effects.test {
            val entry = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(target.numreponse), entry)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 94, isLoaded = true)
            assertFalse(alignment.shouldPersist(canonicalPage = 94, isLoaded = true))
            // The deep-link scroll is applied and acknowledged, without a manual scroll settle.
            viewModel.onLandingApplied(entry)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 94, isLoaded = true)
            val departure = TopicScrollAnchor(index = 3, offset = 0).takeIf {
                alignment.shouldPersist(canonicalPage = 94, isLoaded = true)
            }
            assertEquals(TopicScrollAnchor(index = 3, offset = 0), departure)
            assertNull(handle.get<Int>("topic.anchorIndex"))
            assertNull(handle.get<Int>("topic.anchorOffset"))
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertEquals(95, viewModel.state.value.request.page)
            viewModel.onLandingApplied(landing)

            // No reportPageAnchor at entry or arrival: only the tap-time anchor can restore Q.
            assertTrue(viewModel.returnFromJump(TopicScrollAnchor(index = 1, offset = 0)))
            val returned = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(requireNotNull(departure), page = 94), returned)
            val anchor = (returned as TopicEffect.ScrollToAnchor).anchor
            assertEquals(target.numreponse, origin.posts[anchor.index - 1].numreponse)
            assertEquals(origin, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(94, viewModel.state.value.request.page)
            viewModel.onLandingApplied(returned)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(94, 95, 94), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `same-page citing-post return from reordered filtered results targets the badge post`() = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(801)
        val departure = TopicScrollAnchor(index = 1, offset = 17)
        val arrival = TopicScrollAnchor(index = 4, offset = 31)
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val canonical = fakeTopic(1, 1, posts = listOf(fakePost(100), fakePost(200), target, citer), searchForm = form)
        val results = canonical.copy(
            posts = listOf(target, fakePost(100)),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(listOf(flowOf(canonical), flowOf(canonical))).apply {
            citingResult = Result.success(listOf(citer))
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 1),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            // Item 0 is the header : the same raw index points at different posts in these lists.
            assertEquals(target, results.posts[departure.index - 1])
            assertEquals(100, canonical.posts[departure.index - 1].numreponse)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()
            viewModel.reportPageAnchor(departure)

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertEquals(canonical, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToPost(target.numreponse), awaitItem())
            assertEquals(1, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(1, 1), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cross-page citing-post return from filtered results targets the badge post on the canonical page`() = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(900)
        val departure = TopicScrollAnchor(index = 1, offset = 17)
        val arrival = TopicScrollAnchor(index = 1, offset = 29)
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val origin = fakeTopic(2, 4, posts = listOf(fakePost(100), target), searchForm = form)
        val results = origin.copy(
            posts = listOf(target, fakePost(100)),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(
            listOf(flowOf(origin), flowOf(fakeTopic(4, 4, posts = listOf(citer))), flowOf(origin)),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 4),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            assertEquals(target, results.posts[departure.index - 1])
            assertEquals(100, origin.posts[departure.index - 1].numreponse)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()
            viewModel.reportPageAnchor(departure)

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertEquals(4, viewModel.state.value.request.page)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToPost(target.numreponse), awaitItem())
            assertEquals(origin, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(2, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(2, 4, 2), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cross-page filtered citing-post return waits for the badge post absent from its snapshot`() = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(900)
        val departure = TopicScrollAnchor(index = 1, offset = 17)
        val arrival = TopicScrollAnchor(index = 1, offset = 29)
        val reply = CompletableDeferred<Unit>()
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(2, 4, posts = listOf(fakePost(100)), searchForm = form)
        val fresh = cached.copy(posts = cached.posts + target)
        val results = cached.copy(
            posts = listOf(target, fakePost(100)),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(
            listOf(
                flowOf(cached),
                flowOf(fakeTopic(4, 4, posts = listOf(citer))),
                flow {
                    reply.await()
                    emit(fresh)
                },
            ),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 4),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()
            viewModel.reportPageAnchor(departure)

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            val snapshot = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(2, viewModel.state.value.request.page)
            assertEquals(cached, snapshot.topic)
            // A historical terminal snapshot is still transient for the new landing owner.
            assertFalse(snapshot.provisional)
            assertFalse(viewModel.state.value.canReturnFromJump)
            expectNoEvents()

            reply.complete(Unit)
            advanceUntilIdle()
            val returned = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(target.numreponse), returned)
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(pending, viewModel.state.value.landing)
            viewModel.onLandingApplied(returned)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            assertEquals(listOf(2, 4, 2), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cross-page filtered citing-post return falls back to top only after a terminal badge miss`() = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(900)
        val departure = TopicScrollAnchor(index = 1, offset = 17)
        val arrival = TopicScrollAnchor(index = 1, offset = 29)
        val reply = CompletableDeferred<Unit>()
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(2, 4, posts = listOf(fakePost(100)), searchForm = form)
        val fresh = cached.copy(posts = cached.posts + fakePost(200))
        val results = cached.copy(
            posts = listOf(target, fakePost(100)),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(
            listOf(
                flowOf(cached),
                flowOf(fakeTopic(4, 4, posts = listOf(citer))),
                flow {
                    reply.await()
                    emit(fresh)
                },
            ),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 4),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()
            viewModel.reportPageAnchor(departure)

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            val snapshot = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(2, viewModel.state.value.request.page)
            assertEquals(cached, snapshot.topic)
            assertFalse(snapshot.provisional)
            assertFalse(viewModel.state.value.canReturnFromJump)
            expectNoEvents()

            reply.complete(Unit)
            advanceUntilIdle()
            val returned = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(page = 2), returned)
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(pending, viewModel.state.value.landing)
            viewModel.onLandingApplied(returned)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            assertEquals(listOf(2, 4, 2), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cross-page filtered citing-post return settles on its snapshot after a load failure`() {
        assertFilteredCitingReturnWithoutEmission(failLoad = true)
    }

    @Test
    fun `cross-page filtered citing-post return settles on its snapshot after an empty load`() {
        assertFilteredCitingReturnWithoutEmission(failLoad = false)
    }

    private fun assertFilteredCitingReturnWithoutEmission(failLoad: Boolean) = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(900)
        val reply = CompletableDeferred<Unit>()
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(2, 4, posts = listOf(fakePost(100)), searchForm = form)
        val results = cached.copy(
            posts = listOf(target),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(
            listOf(
                flowOf(cached),
                flowOf(fakeTopic(4, 4, posts = listOf(citer))),
                flow {
                    reply.await()
                    if (failLoad) throw IOException("offline before any emission")
                },
            ),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val handle = SavedStateHandle()
        val alignment = TopicListAlignment()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 4),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
            savedStateHandle = handle,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = TopicScrollAnchor(1, 17)))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            viewModel.onLandingApplied(landing)
            assertTrue(viewModel.returnFromJump(TopicScrollAnchor(1, 29)))
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(2, viewModel.state.value.request.page)
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            alignment.synchronizeLanding(pending, canonicalPage = 2, isLoaded = true)
            assertFalse(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            expectNoEvents()

            reply.complete(Unit)
            advanceUntilIdle()
            val returned = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(page = 2), returned)
            val retained = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(cached, retained.topic)
            assertFalse(retained.provisional)
            assertEquals(pending, viewModel.state.value.landing)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            assertFalse(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            viewModel.onLandingApplied(returned)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            val anchor = TopicScrollAnchor(index = 0, offset = 0).takeIf {
                alignment.shouldPersist(canonicalPage = 2, isLoaded = true)
            }
            assertEquals(TopicScrollAnchor(index = 0, offset = 0), anchor)
            anchor?.let(viewModel::reportPageAnchor)
            assertEquals(0, handle.get<Int>("topic.anchorIndex"))
            assertEquals(0, handle.get<Int>("topic.anchorOffset"))
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(2, 4, 2), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `same-page filtered citing-post return falls back to top when the badge post is absent`() = runTest {
        val target = fakePost(700, citedCount = 1)
        val citer = fakePost(801)
        val departure = TopicScrollAnchor(index = 1, offset = 17)
        val arrival = TopicScrollAnchor(index = 2, offset = 31)
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val canonical = fakeTopic(1, 1, posts = listOf(fakePost(100), citer), searchForm = form)
        val results = canonical.copy(
            posts = listOf(target),
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(listOf(flowOf(canonical), flowOf(canonical))).apply {
            citingResult = Result.success(listOf(citer))
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 1),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            viewModel.send(TopicIntent.OnCitedBadgeClick(target))
            advanceUntilIdle()
            viewModel.reportPageAnchor(departure)

            viewModel.send(TopicIntent.OnCitingPostClick(citer, departureAnchor = departure))
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(citer.numreponse), landing)
            assertEquals(canonical, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            val returned = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(page = 1), returned)
            viewModel.onLandingApplied(returned)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(listOf(1, 1), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `leaving the tab during a citing-post probe navigates on return only`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 2)
        val citer = fakePost(numreponse = 801, author = "Alice")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(1, 5, posts = listOf(target))) },
                flow { emit(fakeTopic(2, 5, posts = listOf(citer))) },
            ),
        ).apply { citingResult = Result.success(listOf(citer)) }
        val gate = CompletableDeferred<Unit>()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 2, resolveGate = gate),
        )
        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        advanceUntilIdle()
        viewModel.send(TopicIntent.OnCitingPostClick(citer))

        viewModel.setPageActive(false)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(1), repository.calls.map { it.third })

        viewModel.setPageActive(true)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), repository.calls.map { it.third })
        destroyViewModel(viewModel)
    }

    @Test
    fun `a page switch during a citing-post probe drops the late navigation (#1188)`() = runTest {
        val target = fakePost(numreponse = 700, citedCount = 2)
        val citer = fakePost(numreponse = 801, author = "Alice")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(1, 5, posts = listOf(target, citer))) },
                flow { emit(fakeTopic(2, 5, posts = listOf(citer))) },
            ),
        ).apply {
            citingResult = Result.success(listOf(citer))
        }
        // The probe hangs until [probeGate] fires : the user switches page WHILE it is in flight.
        val probeGate = CompletableDeferred<Unit>()
        val resolveCalls = mutableListOf<Triple<Int, Int, Int>>()
        val gatedSearch = object : SearchRepository {
            override suspend fun search(request: SearchRequest): SearchResultPage =
                throw UnsupportedOperationException("TopicViewModel never searches")

            override suspend fun resolveSearchResultPage(cat: Int, post: Int, numreponse: Int): Int? {
                resolveCalls += Triple(cat, post, numreponse)
                probeGate.await()
                // Resolves to the page we switched TO : without the fix the late goToPost would
                // land here (target page == current page) and emit a ScrollToPost, ripping the
                // user off the page they just chose.
                return 2
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = gatedSearch,
        )
        viewModel.send(TopicIntent.OnCitedBadgeClick(target))
        advanceUntilIdle()

        viewModel.effects.test {
            // Tap a citer : the probe starts and suspends on the gate — no navigation yet.
            viewModel.send(TopicIntent.OnCitingPostClick(citer))
            assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, citer.numreponse)), resolveCalls)
            expectNoEvents()

            // The user changes page mid-probe : this bumps the owner generation AND cancels the
            // citing-post navigation job (becomePageOwner, #1188). Its own landing is the only
            // legitimate effect.
            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToTop(2), awaitItem())

            // The probe replies LATE : the resolved goToPost must be dropped, never emitted.
            probeGate.complete(Unit)
            advanceUntilIdle()
            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `staff directory is requested once and merged into the loaded mode`() = runTest {
        val staffRepository = FakeAuthorRoleRepository(
            staff = mapOf("ernestor" to AuthorRole.MODERATOR),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            authorRoleRepository = staffRepository,
        )

        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(mapOf("ernestor" to AuthorRole.MODERATOR), loaded.staffByPseudo)
        assertEquals(1, staffRepository.calls)
    }

    @Test
    fun `a suspended staff lookup never blocks the topic load`() = runTest {
        val gate = CompletableDeferred<Map<String, AuthorRole>>()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 1)))),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            authorRoleRepository = FakeAuthorRoleRepository(gate = gate),
        )

        val loadedBeforeStaff = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(emptyMap<String, AuthorRole>(), loadedBeforeStaff.staffByPseudo)

        gate.complete(emptyMap())
        advanceUntilIdle()
    }

    @Test
    fun `a late staff success is fused into the loaded page without losing provenance`() = runTest {
        val gate = CompletableDeferred<Map<String, AuthorRole>>()
        val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1).apply {
            tryEmit(TopicPageEmission(fakeTopic(1, 1), provisional = true))
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeStreamingEmissionTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            authorRoleRepository = FakeAuthorRoleRepository(gate = gate),
        )

        val beforeStaff = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertTrue(beforeStaff.provisional)
        gate.complete(mapOf("antp" to AuthorRole.SUPER_ADMIN))
        advanceUntilIdle()

        val afterStaff = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(mapOf("antp" to AuthorRole.SUPER_ADMIN), afterStaff.staffByPseudo)
        assertTrue("staff fusion must preserve the cache provenance", afterStaff.provisional)
    }

    @Test
    fun `a staff lookup failure is silent and leaves the loaded topic untouched`() = runTest {
        val topic = fakeTopic(1, 1)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(listOf(flowOf(topic))),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            authorRoleRepository = FakeAuthorRoleRepository(error = IOException("staff offline")),
        )

        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(topic, loaded.topic)
        assertEquals(emptyMap<String, AuthorRole>(), loaded.staffByPseudo)
    }

    @Test
    fun `manual refresh retries the best effort staff lookup`() = runTest {
        val staffRepository = FakeAuthorRoleRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flowOf(fakeTopic(1, 1))),
                refreshTopicsToReturn = listOf(fakeTopic(1, 1)),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            authorRoleRepository = staffRepository,
        )

        viewModel.send(TopicIntent.Refresh)
        advanceUntilIdle()

        assertEquals(2, staffRepository.calls)
    }

    @Test
    fun `returning resumes Room and only unfinished warmups (#108)`() = runTest {
        val cancelled = mutableSetOf<Int>()
        val topic = fakeTopic(page = 2, totalPages = 5)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))
        repository.prefetchHook = { _, _, page ->
            if (page == 3) {
                try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    cancelled += page
                }
            }
        }
        val vm = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        vm.state.test {
            assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(
            "prefetch should have been launched on Loaded(page=2)",
            listOf(1, 3).map { Triple(SAMPLE_CAT, SAMPLE_POST, it) },
            repository.prefetches,
        )

        vm.setPageActive(false)
        assertEquals(setOf(3), cancelled)
        assertEquals(setOf(1, 3), repository.cached.keys)
        assertTrue(repository.cached.values.all { it.subscriptionCount.value == 0 })
        repository.prefetchHook = null
        vm.setPageActive(true)
        vm.setPageActive(false)
        vm.setPageActive(true)
        assertTrue(repository.cached.values.all { it.subscriptionCount.value == 1 })
        assertEquals(listOf(1, 3), repository.prefetches.map { it.third })
        advanceTimeBy(301)
        vm.setPageActive(false)
        vm.setPageActive(true)
        advanceTimeBy(301)
        assertEquals(listOf(1, 3, 3), repository.prefetches.map { it.third })
        assertEquals(topic, assertMode<TopicUiState.Mode.Loaded>(vm.state.value).topic)
        destroyViewModel(vm)
    }

    @Test
    fun `a moderator keeps the member page in the pane and throughout a slow revalidation`() = runTest {
        val member = fakeTopic(2, 3, posts = listOf(fakePost(41, isEditable = true, author = "Other")))
        val room = CompletableDeferred<Unit>()
        val repo = FakeTopicRepository(listOf(flowOf(member), flowOf(fakeTopic(3, 3))))
        val model = topicViewModel(topicRequest(2), repo, FakeAuthRepository(AuthState.Authenticated("Reader")))
        model.switchToPage(3)
        val preview = requireNotNull(model.previewForPage(2)).loaded
        assertTrue(preview.displayTopic.posts.single().isEditable)
        repo.observeResponder = { _, _ ->
            flow {
                room.await()
                emit(TopicPageEmission(member, provisional = true))
                kotlinx.coroutines.awaitCancellation()
            }
        }
        model.switchToPage(2)
        val ram = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertEquals(preview, ram)
        assertNull(ram.cachedLayout)
        room.complete(Unit)
        val stale = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertTrue(stale.provisional)
        assertNull(stale.cachedLayout)
        assertEquals(member, stale.displayTopic)
        destroyViewModel(model)
    }

    @Test
    fun `a member row in Room keeps moderator controls before the first visit`() = runTest {
        val member = fakeTopic(1, 3, posts = listOf(fakePost(11, isEditable = true, author = "Other")))
        val repo = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 3))))
        val model = topicViewModel(topicRequest(2), repo, FakeAuthRepository(AuthState.Authenticated("Reader")))
        repo.cache(member, anonymous = false)
        val preview = requireNotNull(model.previewForPage(1)).loaded
        assertNull(model.peekPageSnapshot(1))
        assertNull(preview.cachedLayout)
        assertEquals(member, preview.displayTopic)
        repo.observeResponder = { _, _ -> flow { kotlinx.coroutines.awaitCancellation() } }
        model.switchToPage(1)
        assertEquals(preview, model.state.value.mode)
        destroyViewModel(model)
    }

    @Test
    fun `guest avatars use canonical authors across pages and expire with the session`() = runTest {
        val avatar = "https://example.invalid/alice.png"
        val alice = fakePost(10, author = "Alice").copy(avatarUrl = avatar, profileId = 42)
        val first = fakeTopic(1, 3, posts = listOf(alice))
        val guest = fakeTopic(
            3, 3,
            posts = listOf(fakePost(30, author = " ALICE "), fakePost(31, author = "Bob")),
        ).copy(canReply = false)
        val repo = FakeTopicRepository(listOf(flowOf(first), flowOf(fakeTopic(2, 3))))
        val auth = FakeAuthRepository(AuthState.Authenticated("Reader"))
        val model = topicViewModel(topicRequest(1), repo, auth)
        model.switchToPage(2)
        repo.cache(guest)
        val preview = requireNotNull(model.previewForPage(3)).loaded
        assertEquals(guest, preview.topic)
        assertEquals(listOf(avatar, null), preview.displayTopic.posts.map { it.avatarUrl })
        assertNull(preview.displayTopic.posts.first().profileId)

        auth.emit(AuthState.Authenticated("Other"))
        repo.observeResponder = { _, _ -> flowOf(TopicPageEmission(fakeTopic(1, 3), false)) }
        model.switchToPage(1)
        repo.cache(guest.copy(page = 2))
        val cleared = requireNotNull(model.previewForPage(2)).loaded
        assertTrue(cleared.displayTopic.posts.all { it.avatarUrl == null })
        destroyViewModel(model)
    }

    @Test
    fun `anonymous landing borrows layout only until the session changes`() = runTest {
        val vote = fakePollVoteForm()
        val source = fakeTopic(2, 3, poll = fakeClosablePoll(vote), pollVoteForm = vote)
        val posts = listOf(fakePost(41, isEditable = true), fakePost(42, author = "Reader"))
        val guest = fakeTopic(1, 3, posts = posts, subcat = Topic.SUBCAT_UNKNOWN).copy(canReply = false)
        val repo = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                if (page == 2) {
                    flowOf(TopicPageEmission(source, false))
                } else {
                    flow {
                        emit(TopicPageEmission(guest, provisional = true, anonymousCache = true))
                        kotlinx.coroutines.awaitCancellation()
                    }
                }
            }
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("Reader"))
        val votes = FakePollVoteRepository()
        val deletes = FakeDeletePostRepository()
        val model = topicViewModel(
            topicRequest(2), repo, auth, pollVoteRepository = votes, deletePostRepository = deletes,
        )
        repo.cache(guest)
        val preview = requireNotNull(model.previewForPage(1)).loaded
        val display = preview.displayTopic
        assertTrue(display.canReply)
        assertFalse(shouldShowEditAction(display, display.posts.first(), true, "Reader"))
        assertTrue(shouldShowEditAction(display, display.posts.last(), true, "Reader"))
        assertEquals(source.poll, display.poll)
        val form = requireNotNull(preview.cachedLayout?.vote)
        assertTrue(form.hashCheck.isEmpty())
        assertTrue(form.hiddenFields.isEmpty())
        model.switchToPage(1)
        val landing = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertEquals(preview, landing)
        assertEquals(guest, landing.topic)
        assertNull(landing.pollVote)
        model.send(TopicIntent.SubmitBlankPollVote)
        model.send(TopicIntent.CloseTopicPoll)
        model.send(TopicIntent.DeletePost(42))
        assertTrue(votes.blankCalls.isEmpty())
        assertTrue(votes.closeCalls.isEmpty())
        assertTrue(deletes.calls.isEmpty())

        val generation = model.state.value.sessionGeneration
        auth.emit(AuthState.Authenticated("Other"))
        auth.emit(AuthState.Authenticated("Reader"))
        assertTrue(model.state.value.sessionGeneration > generation)
        val cleared = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertNull(cleared.cachedLayout)
        assertFalse(cleared.displayTopic.canReply)
        destroyViewModel(model)
    }

    @Test
    fun `a late authenticated page cannot rearm controls after an account round trip`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("Reader"))
        val pages = MutableSharedFlow<Topic>(replay = 1)
        val model = topicViewModel(topicRequest(2), FakeStreamingTopicRepository(pages), auth)
        auth.emit(AuthState.Authenticated("Other"))
        auth.emit(AuthState.Authenticated("Reader"))
        val vote = fakePollVoteForm()
        pages.emit(
            fakeTopic(2, 3, posts = listOf(fakePost(5, true)), poll = fakeClosablePoll(vote), pollVoteForm = vote),
        )
        val late = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertFalse(late.displayTopic.canReply)
        assertFalse(late.topic.posts.single().isEditable)
        assertFalse(requireNotNull(late.topic.poll).canClose)
        assertNull(late.pollVote)
        assertNull(model.peekPageSnapshot(2))
        destroyViewModel(model)
    }

    @Test
    fun `offline guest fallback settles the page without replacing the session layout`() = runTest {
        val source = fakeTopic(2, 3)
        val guest = fakeTopic(1, 3).copy(canReply = false, subcat = Topic.SUBCAT_UNKNOWN)
        val cached = TopicPageEmission(guest, provisional = true, anonymousCache = true)
        val repo = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                if (page == 2) flowOf(TopicPageEmission(source, false))
                else flowOf(cached, cached.copy(provisional = false))
            }
        }
        val model = topicViewModel(topicRequest(2), repo, FakeAuthRepository(AuthState.Authenticated("Reader")))
        repo.cache(guest)
        model.switchToPage(1)
        val settled = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
        assertFalse(settled.provisional)
        assertTrue(settled.displayTopic.canReply)
        assertFalse(settled.topic.canReply)
        assertTrue(requireNotNull(model.previewForPage(2)).loaded.displayTopic.canReply)
        model.switchToPage(2)
        val offline = requireNotNull(model.previewForPage(1)).loaded
        assertFalse(offline.provisional)
        assertTrue(offline.displayTopic.canReply)
        assertFalse(offline.topic.canReply)
        destroyViewModel(model)
    }

    @Test
    fun `a locked topic overrides stale cached reply controls`() = runTest {
        val locked = fakeTopic(2, 3).copy(canReply = false)
        val repo = FakeTopicRepository(listOf(flowOf(locked)))
        val model = topicViewModel(topicRequest(2), repo, FakeAuthRepository(AuthState.Authenticated("Reader")))
        repo.cache(fakeTopic(3, 3))
        val display = requireNotNull(model.previewForPage(3)).loaded.displayTopic
        assertFalse(shouldEnableReply(display, true))
        assertFalse(shouldShowQuoteAction(display, true))
        destroyViewModel(model)
    }

    @Test
    fun `anonymous neighbours become visible without visits or anchors and selection uses one foreground read`() =
        runTest {
            val previous = fakeTopic(1, 3, posts = listOf(fakePost(11, author = "Alice"), fakePost(12)))
            val next = fakeTopic(3, 3, posts = listOf(fakePost(31)))
            val blocked = FakeBlacklistRepository().apply { block("ALICE") }
            val repo = FakeTopicRepository(emptyList()).apply {
                observeResponder = { page, _ ->
                    if (page == 2) {
                        val topic = fakeTopic(2, 3)
                        flowOf(TopicPageEmission(topic, true), TopicPageEmission(topic, false))
                    } else {
                        flow {
                            emit(TopicPageEmission(previous, provisional = true, anonymousCache = true))
                            kotlinx.coroutines.awaitCancellation()
                        }
                    }
                }
            }
            val model = topicViewModel(
                topicRequest(2), repo, FakeAuthRepository(AuthState.Authenticated("Reader")),
                blacklistRepository = blocked,
            )
            assertEquals(listOf(1, 3), repo.prefetches.map { it.third })
            assertNull(model.previewForPage(1))
            repo.cache(previous.copy(post = 0))
            assertNull(model.previewForPage(1))
            repo.cache(previous)
            repo.cache(next)
            val preview = requireNotNull(model.previewForPage(1))
            assertEquals(setOf(11), preview.loaded.hiddenNumreponses)
            assertEquals(TopicScrollAnchor(2, 0), preview.position)
            assertEquals(TopicScrollAnchor(0, 0), model.previewForPage(3)?.position)
            assertNull(model.peekPageSnapshot(1))
            assertNull(model.peekPageSnapshot(3))
            assertEquals(listOf(2), repo.calls.map { it.third })
            assertTrue(repo.refreshCalls.isEmpty())
            model.effects.test {
                model.switchToPage(1)
                assertEquals(TopicEffect.ScrollToEndOfPage(1), awaitItem())
                val first = assertMode<TopicUiState.Mode.Loaded>(model.state.value)
                assertEquals(preview.loaded, first)
                assertEquals(listOf(2, 1), repo.calls.map { it.third })
                assertTrue(repo.refreshCalls.isEmpty())
                assertNull(model.peekPageSnapshot(1))
                assertEquals(0, repo.cached.getValue(3).subscriptionCount.value)
                expectNoEvents()
            }
            destroyViewModel(model)
        }

    @Test
    fun `a switch cancels both warmups and a visited page wins over the Room slot`() = runTest {
        val cancelled = mutableSetOf<Int>()
        val repo = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 4)), flowOf(fakeTopic(3, 4))))
        repo.prefetchHook = { _, _, page ->
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                cancelled += page
            }
        }
        val model = topicViewModel(topicRequest(2), repo, FakeAuthRepository(AuthState.Anonymous))
        model.switchToPage(3, TopicScrollAnchor(1, 88))
        assertEquals(setOf(1, 3), cancelled)
        repo.cache(fakeTopic(2, 4, title = "Room"))
        assertEquals(model.peekPageSnapshot(2), model.previewForPage(2)?.loaded?.topic)
        destroyViewModel(model)
    }

    @Test
    fun `last page does not trigger an out-of-range prefetch`() = runTest {
        val topic = fakeTopic(page = 5, totalPages = 5)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))

        topicViewModel(
            request = topicRequest(page = 5),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        ).state.test {
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 4)), repository.prefetches)
    }


    @Test
    fun `cache emission lands before fresh emission in observable state sequence`() = runTest {
        val cached = fakeTopic(page = 1, totalPages = 3, title = "cached")
        val fresh = fakeTopic(page = 1, totalPages = 3, title = "fresh")
        // SharedFlow with no replay so we control exactly when each emission lands and can
        // observe the sequence Loading → Loaded(cached) → Loaded(fresh) with Turbine instead
        // of asserting only the final state (which would pass even if cache-first was broken).
        val controlled = MutableSharedFlow<Topic>(replay = 0)
        val repository = FakeStreamingTopicRepository(controlled)

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loading>(awaitItem())

            controlled.emit(cached)
            val cachedState = awaitItem()
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(cachedState).topic)

            controlled.emit(fresh)
            val freshState = awaitItem()
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(freshState).topic)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `#877 provisional cache emission is exposed then settles on the network emission`() = runTest {
        val cached = fakeTopic(page = 1, totalPages = 3, title = "cached")
        val fresh = fakeTopic(page = 1, totalPages = 5, title = "fresh")
        val controlled = MutableSharedFlow<TopicPageEmission>(replay = 0)
        val repository = FakeStreamingEmissionTopicRepository(controlled)
        val actions = mutableListOf<NetworkAction>()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            networkActions = NetworkActionRecorder { action, _, _ -> actions += action },
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loading>(awaitItem())
            assertTrue(actions.isEmpty())

            controlled.emit(TopicPageEmission(cached, provisional = true))
            val provisional = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals("cached", provisional.topic.title)
            assertTrue("the cache emission must surface as provisional", provisional.provisional)

            controlled.emit(TopicPageEmission(fresh, provisional = false))
            val settled = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals("fresh", settled.topic.title)
            assertFalse("the network emission must settle the page", settled.provisional)

            cancelAndIgnoreRemainingEvents()
        }
        advanceUntilIdle()
        assertEquals(listOf(2), repository.prefetches)
        assertEquals(listOf(NetworkAction.TOPIC_PAGE), actions)
        viewModel.switchToPage(2)
        assertEquals(listOf(NetworkAction.TOPIC_PAGE), actions)
        controlled.emit(TopicPageEmission(fakeTopic(page = 2, totalPages = 5), provisional = false))
        assertEquals(listOf(NetworkAction.TOPIC_PAGE, NetworkAction.TOPIC_PAGE), actions)
    }

    @Test
    fun `failed and superseded topic loads count only the page that reaches the screen`() = runTest {
        var attempts = 0
        var retryCancelled = false
        val repository = FakeStreamingEmissionTopicRepository(flow {
            when (++attempts) {
                1 -> throw IOException("offline")
                2 -> try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    retryCancelled = true
                }
                else -> emit(TopicPageEmission(fakeTopic(page = 2, totalPages = 5), provisional = false))
            }
        })
        val actions = mutableListOf<NetworkAction>()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            networkActions = NetworkActionRecorder { action, _, _ -> actions += action },
        )
        assertMode<TopicUiState.Mode.Error>(viewModel.state.value)
        assertTrue(actions.isEmpty())

        viewModel.send(TopicIntent.Retry)
        assertMode<TopicUiState.Mode.Loading>(viewModel.state.value)
        assertTrue(actions.isEmpty())
        viewModel.switchToPage(2)

        assertTrue(retryCancelled)
        assertEquals(2, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.page)
        assertEquals(listOf(NetworkAction.TOPIC_PAGE), actions)
    }

    @Test
    fun `#877 live blacklist re-filter preserves the provisional flag`() = runTest {
        // Gate finding : loadedMode() defaults provisional=false, and the independent blacklist
        // collector rebuilds Mode.Loaded from the page ON SCREEN. Landing between the provisional
        // cache emission and the settled one, it must carry the provenance over — not fake-settle.
        val cached = fakeTopic(
            page = 1,
            totalPages = 3,
            title = "cached",
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val controlled = MutableSharedFlow<TopicPageEmission>(replay = 0)
        val blacklist = FakeBlacklistRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeStreamingEmissionTopicRepository(controlled),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = blacklist,
        )

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loading>(awaitItem())
            controlled.emit(TopicPageEmission(cached, provisional = true))
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(awaitItem()).provisional)

            blacklist.block("alice")
            val refiltered = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals(setOf(100), refiltered.hiddenNumreponses)
            assertTrue("the local re-filter must NOT fake-settle the page", refiltered.provisional)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `#877 a stale form fetch is dropped after a newer owner took the same page`() = runTest {
        // Gate finding : `request == fetchedFor` cannot tell two successive owners of the SAME page
        // apart — the generation token must drop the late form-fetch reply, like a stale transsearch.
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val gate = CompletableDeferred<Unit>()
        var gated = true
        val repo = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, title = "no-form")) }),
            // Consumed in COMPLETION order : the (ungated) pull-to-refresh takes the first item,
            // the released form fetch takes the second.
            refreshTopicsToReturn = listOf(
                fakeTopic(1, 3, title = "refreshed"),
                fakeTopic(1, 3, title = "late-form", searchForm = form),
            ),
        )
        repo.refreshHook = { _, _, _ ->
            if (gated) {
                gated = false
                gate.await()
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repo,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.OpenSearch) // ensureSearchForm suspends on the gate
        viewModel.send(TopicIntent.Refresh) // same page, NEW owner → bumps the generation
        assertEquals("refreshed", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)

        gate.complete(Unit) // the late form fetch lands — and must be dropped

        assertEquals(
            "the stale form fetch must not clobber the newer owner",
            "refreshed",
            assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title,
        )
    }

    @Test
    fun `flow failing without prior emission exposes error mode`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { throw IOException("network") }),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        val mode = assertMode<TopicUiState.Mode.Error>(viewModel.state.value)
        assertEquals("network", mode.message)
    }

    @Test
    fun `flow failing with an HFR 5xx exposes the ServerDown error kind`() = runTest {
        // #324 — an HFR outage (HfrServerException 5xx) must be distinguishable from a
        // local network cut by the screen, via the type-derived kind on the Error mode.
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { throw HfrServerException(code = 500, url = "https://forum.hardware.fr/forum2.php") },
            ),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        val mode = assertMode<TopicUiState.Mode.Error>(viewModel.state.value)
        assertEquals(HfrErrorKind.ServerDown, mode.kind)
    }

    @Test
    fun `flow failing with a transport IOException exposes the Network error kind`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { throw UnknownHostException("forum.hardware.fr") }),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        val mode = assertMode<TopicUiState.Mode.Error>(viewModel.state.value)
        assertEquals(HfrErrorKind.Network, mode.kind)
    }

    @Test
    fun `flow failing after a cached emission keeps the cached Loaded state`() = runTest {
        val cached = fakeTopic(page = 1, totalPages = 3, title = "cached")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow {
                    emit(cached)
                    throw IOException("refresh failed")
                },
            ),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        val mode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals(cached, mode.topic)
    }

    @Test
    fun `scrollTo emits a single ScrollToPost effect when the target post is in the loaded page`() = runTest {
        val target = 12_345
        val topic = fakeTopic(
            page = 3,
            totalPages = 5,
            posts = listOf(fakePost(numreponse = target)),
        )
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))

        val viewModel = topicViewModel(
            request = topicRequest(page = 3, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            val effect = awaitItem() as TopicEffect.ScrollToPost
            assertEquals(target, effect.numreponse)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `scrollTo resolves without a scroll when the target is missing from the terminal page`() = runTest {
        val topic = fakeTopic(page = 1, totalPages = 1, posts = listOf(fakePost(numreponse = 555)))
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))

        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 999),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 1), awaitItem())
            assertNull(viewModel.state.value.entryReadMarker)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `scrollTo emits at most once even when the page reloads`() = runTest {
        val target = 7_777
        val topic = fakeTopic(page = 2, totalPages = 5, posts = listOf(fakePost(numreponse = target)))
        // Two emissions in a row simulate cache + fresh ; the effect must fire only on the
        // first one so the user does not get re-snapped after they have scrolled away.
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow {
                emit(topic)
                emit(topic.copy(title = "fresh"))
            }),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            val first = awaitItem() as TopicEffect.ScrollToPost
            assertEquals(target, first.numreponse)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `canGoPrevious is false on page 1 and true otherwise`() = runTest {
        val topic = fakeTopic(page = 1, totalPages = 3)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        assertEquals(false, viewModel.state.value.canGoPrevious)
        assertEquals(true, viewModel.state.value.canGoNext)
    }

    @Test
    fun `canGoNext is false on the last page`() = runTest {
        val topic = fakeTopic(page = 5, totalPages = 5)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 5),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        assertEquals(true, viewModel.state.value.canGoPrevious)
        assertEquals(false, viewModel.state.value.canGoNext)
    }

    @Test
    fun `retry after error replays the current page and succeeds`() = runTest {
        val topic = fakeTopic(page = 2, totalPages = 4)
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { throw IllegalStateException("boom") },
                flow { emit(topic) },
            ),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        assertMode<TopicUiState.Mode.Error>(viewModel.state.value)

        viewModel.send(TopicIntent.Retry)

        val loadedMode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals(topic, loadedMode.topic)
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.calls,
        )
    }

    @Test
    fun `state isAuthenticated reflects the auth repository (#220)`() = runTest {
        val authed = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        assertEquals(true, authed.state.value.isAuthenticated)

        val anon = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        assertEquals(false, anon.state.value.isAuthenticated)
    }

    @Test
    fun `login while hidden restores reply and quote once on the current page without a new landing`() = runTest {
        val auth = FakeAuthRepository(AuthState.Anonymous)
        val member = fakeTopic(2, 3, posts = listOf(fakePost(42)))
        val guest = member.copy(canReply = false)
        val repo = FakeTopicRepository(listOf(flowOf(guest)), listOf(member))
        val vm = topicViewModel(topicRequest(2, scrollTo = 42), repo, auth)
        vm.effects.test {
            vm.onLandingApplied(awaitItem(), TopicScrollAnchor(1, 37, 42))
            vm.onTopicRouteLeft()
            vm.setPageActive(false)
            auth.emit(AuthState.Authenticated("reader"))
            assertTrue(repo.refreshCalls.isEmpty())
            val gate = CompletableDeferred<Unit>()
            repo.refreshHook = { _, _, _ -> gate.await() }
            vm.setPageActive(true)
            vm.revalidateIfNeeded()
            assertEquals(guest, assertMode<TopicUiState.Mode.Loaded>(vm.state.value).topic)
            assertFalse(vm.state.value.isRefreshing)
            gate.complete(Unit)
            runCurrent()
            val state = vm.state.value
            val loaded = assertMode<TopicUiState.Mode.Loaded>(state)
            assertTrue(shouldEnableReply(loaded.topic, state.isAuthenticated))
            assertTrue(shouldShowQuoteAction(loaded.topic, state.isAuthenticated))
            vm.onTopicRouteLeft()
            vm.revalidateIfNeeded()
            assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repo.refreshCalls)
            assertEquals(listOf(1, 3), repo.prefetches.map { it.third })
            // Revalidation restored Room only. Resume deferred warmups once on return.
            repeat(2) {
                vm.setPageActive(false)
                vm.setPageActive(true)
                advanceTimeBy(301)
            }
            assertEquals(listOf(1, 3, 1, 3), repo.prefetches.map { it.third })
            expectNoEvents()
        }
    }

    @Test
    fun `a failed login revalidation stays silent and waits for the next activation`() = runTest {
        val auth = FakeAuthRepository(AuthState.Anonymous)
        val member = fakeTopic(1, 1)
        val guest = member.copy(canReply = false)
        val repo = FakeTopicRepository(listOf(flowOf(guest)), listOf(member))
        val vm = topicViewModel(topicRequest(1), repo, auth)
        auth.emit(AuthState.Authenticated("reader"))
        repo.refreshHook = { _, _, _ -> throw IOException("offline") }
        vm.effects.test {
            vm.revalidateIfNeeded()
            runCurrent()
            assertTrue(vm.state.value.needsRevalidation)
            assertEquals(guest, assertMode<TopicUiState.Mode.Loaded>(vm.state.value).topic)
            vm.revalidateIfNeeded()
            assertEquals(1, repo.refreshCalls.size)
            expectNoEvents()

            repo.refreshHook = null
            vm.setPageActive(false)
            vm.setPageActive(true)
            vm.revalidateIfNeeded()
            assertEquals(2, repo.refreshCalls.size)
            assertFalse(vm.state.value.needsRevalidation)
            assertEquals(member, vm.peekPageSnapshot(1))
            expectNoEvents()
        }
    }

    @Test
    fun `a retry after login covers the pending read only once its network page arrives`() = runTest {
        val auth = FakeAuthRepository(AuthState.Anonymous)
        val repo = FakeTopicRepository(listOf(flow { throw IOException("offline") }))
        val vm = topicViewModel(topicRequest(1), repo, auth)
        assertMode<TopicUiState.Mode.Error>(vm.state.value)
        auth.emit(AuthState.Authenticated("reader"))
        val member = fakeTopic(1, 1)
        val gate = CompletableDeferred<Unit>()
        repo.observeResponder = { _, _ ->
            flow {
                emit(TopicPageEmission(member.copy(canReply = false), provisional = true))
                gate.await()
                emit(TopicPageEmission(member, provisional = false, fromNetwork = true))
            }
        }
        vm.send(TopicIntent.Retry)
        assertTrue(vm.state.value.needsRevalidation)
        vm.revalidateIfNeeded()
        gate.complete(Unit)
        runCurrent()
        vm.revalidateIfNeeded()
        assertTrue(repo.refreshCalls.isEmpty())
        assertEquals(member, vm.peekPageSnapshot(1))
        assertFalse(vm.state.value.needsRevalidation)
    }

    @Test
    fun `isAuthenticated flips when the session changes while the topic is open (#220)`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"))
        val vm = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = auth,
        )
        assertEquals(true, vm.state.value.isAuthenticated)

        auth.emit(AuthState.Anonymous) // logout while the topic is on screen → gates must close
        assertEquals(false, vm.state.value.isAuthenticated)

        auth.emit(AuthState.Authenticated("xaat")) // log back in → gates reopen
        assertEquals(true, vm.state.value.isAuthenticated)
    }

    @Test
    fun `state carries the connected pseudo for the ownership fallback (#545)`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"))
        val vm = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = auth,
        )
        assertEquals("xaat", vm.state.value.connectedPseudo)

        auth.emit(AuthState.Anonymous) // logout → the fallback must stop matching anything
        assertEquals(null, vm.state.value.connectedPseudo)
    }

    @Test
    fun `DeletePost proceeds for an own-by-pseudo post without an edit link (#545)`() = runTest {
        // affichoutils=0 : the toolbar (and its edit link) is absent, so isEditable=false even on
        // the user's own post. Ownership-by-pseudo must let the deletion through.
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = false, author = "xaat")),
        )
        val refreshed = fakeTopic(page = 2, totalPages = 3, title = "refreshed")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        val deleteRepo = FakeDeletePostRepository(DeletePostResult.Success(deletedWholeTopic = false))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.DeletePost(777))
            assertEquals(TopicEffect.PostDeleted, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(777, deleteRepo.calls.single().numreponse)
    }

    @Test
    fun `state topBarAutoHide reflects the user preference (build 89)`() = runTest {
        val on = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicTopBarAutoHide = true),
        )
        assertEquals(true, on.state.value.topBarAutoHide)

        val off = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicTopBarAutoHide = false),
        )
        assertEquals(false, off.state.value.topBarAutoHide)
    }

    @Test
    fun `state showPageFabs reflects the user preference (#383)`() = runTest {
        val hidden = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicPageFabs = false),
        )
        assertEquals(false, hidden.state.value.showPageFabs)

        val shown = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicPageFabs = true),
        )
        assertEquals(true, shown.state.value.showPageFabs)
    }

    @Test
    fun `state pollsExpandedDefault reflects the user preference (#456)`() = runTest {
        val collapsed = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicPollsExpanded = false),
        )
        assertEquals(false, collapsed.state.value.pollsExpandedDefault)

        val expanded = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicPollsExpanded = true),
        )
        assertEquals(true, expanded.state.value.pollsExpandedDefault)
    }

    @Test
    fun `state expandUnansweredPolls reflects its independent user preference (#1170)`() = runTest {
        val disabled = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(
                topicPollsExpanded = true,
                topicUnansweredPollsExpanded = false,
            ),
        )
        assertEquals(false, disabled.state.value.expandUnansweredPolls)

        val enabled = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(
                topicPollsExpanded = false,
                topicUnansweredPollsExpanded = true,
            ),
        )
        assertEquals(true, enabled.state.value.expandUnansweredPolls)
    }

    @Test
    fun `state showSignatures reflects the user preference (#330)`() = runTest {
        val hidden = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicSignatures = false),
        )
        assertEquals(false, hidden.state.value.showSignatures)

        val shown = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicSignatures = true),
        )
        assertEquals(true, shown.state.value.showSignatures)
    }

    @Test
    fun `state fullWidthPosts reflects the user preference (#884)`() = runTest {
        val inset = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicFullWidthPosts = false),
        )
        assertEquals(false, inset.state.value.fullWidthPosts)

        val fullWidth = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(topicFullWidthPosts = true),
        )
        assertEquals(true, fullWidth.state.value.fullWidthPosts)
    }

    @Test
    fun `quote placement tracks the preference while reading a topic`() = runTest {
        val preferences = FakeUserPreferencesRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = preferences,
        )
        assertEquals(PostActionPreferences(), viewModel.state.value.postActions)

        preferences.setPostActionPlacement(PostActionPlacement.BOTH)
        preferences.setPostActionFormat(PostActionFormat.ICONS)
        runCurrent()

        assertEquals(
            PostActionPreferences(PostActionPlacement.BOTH, PostActionFormat.ICONS),
            viewModel.state.value.postActions,
        )
    }

    @Test
    fun `state keeps the two Ego preferences independent (#874)`() = runTest {
        val quoteOnly = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(
                topicEgoQuoteEnabled = true,
                topicEgoPostEnabled = false,
            ),
        )
        assertEquals(true, quoteOnly.state.value.egoQuoteEnabled)
        assertEquals(false, quoteOnly.state.value.egoPostEnabled)

        val postOnly = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(
                topicEgoQuoteEnabled = false,
                topicEgoPostEnabled = true,
            ),
        )
        assertEquals(false, postOnly.state.value.egoQuoteEnabled)
        assertEquals(true, postOnly.state.value.egoPostEnabled)
    }

    @Test
    fun `state writingSurfacePreset reflects the user preference (#806)`() = runTest {
        val fullEditor = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(
                writingSurfacePreset = WritingSurfacePreset.FULL_EDITOR,
            ),
        )
        assertEquals(WritingSurfacePreset.FULL_EDITOR, fullEditor.state.value.writingSurfacePreset)

        val default = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            userPreferencesRepository = FakeUserPreferencesRepository(),
        )
        assertEquals(WritingSurfacePreset.FULL_EDITOR, default.state.value.writingSurfacePreset)
    }

    @Test
    fun `DeletePost success emits PostDeleted and force-refreshes the current page (#292)`() = runTest {
        // Page 2 so the editable post 777 is NOT the first post (the FP lives on page 1 and is
        // excluded from deletion). Editable + authenticated + canReply → the VM gate lets it through.
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = true)),
        )
        val refreshed = fakeTopic(page = 2, totalPages = 3, title = "refreshed", posts = listOf(fakePost(778)))
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        val deleteRepo = FakeDeletePostRepository(DeletePostResult.Success(deletedWholeTopic = false))
        val viewModel = topicViewModel(
            request = flagResumeRequest(page = 2, scrollTo = 777),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            val entry = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777, lastRead = true), entry)
            viewModel.onLandingApplied(entry)
            viewModel.send(TopicIntent.DeletePost(777))
            assertEquals(TopicEffect.PostDeleted, awaitItem())
            runCurrent()
            assertNull(viewModel.state.value.entryReadMarker)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, deleteRepo.calls.size)
        assertEquals(777, deleteRepo.calls.single().numreponse)
        assertEquals(SAMPLE_SUBCAT, deleteRepo.calls.single().subcat)
        assertEquals(
            "a successful delete force-refreshes the current page so the post disappears",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.refreshCalls,
        )
        assertEquals("only the initial load warms neighbours", listOf(1, 3), repository.prefetches.map { it.third })
    }

    @Test
    fun `DeletePost failure emits PostDeleteFailed with the mapped reason and does not refresh (#292)`() =
        runTest {
            val loaded = fakeTopic(
                page = 2,
                totalPages = 3,
                posts = listOf(fakePost(numreponse = 777, isEditable = true)),
            )
            val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(loaded) }))
            val deleteRepo = FakeDeletePostRepository(
                DeletePostResult.Failure(ReplyFailureReason.TopicLocked),
            )
            val viewModel = topicViewModel(
                request = topicRequest(page = 2),
                topicRepository = repository,
                authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
                deletePostRepository = deleteRepo,
            )

            viewModel.effects.test {
                viewModel.send(TopicIntent.DeletePost(777))
                val effect = awaitItem() as TopicEffect.PostDeleteFailed
                assertEquals(DeleteFailureReason.TopicLocked, effect.reason)
                cancelAndIgnoreRemainingEvents()
            }
            assertTrue("a failed delete must not force-refresh", repository.refreshCalls.isEmpty())
        }

    @Test
    fun `DeletePost refuses the first post and never POSTs (#292)`() = runTest {
        // Page 1, single post → it IS the first post. Even editable, the VM must refuse (deleting the
        // FP removes the whole topic, out of scope) and never reach the repository.
        val loaded = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(numreponse = 100, isEditable = true)),
        )
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(loaded) }))
        val deleteRepo = FakeDeletePostRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.DeletePost(100))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue("the first post must never be deleted", deleteRepo.calls.isEmpty())
    }

    @Test
    fun `DeletePost refuses a non-editable post and never POSTs (#292)`() = runTest {
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = false)),
        )
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(loaded) }))
        val deleteRepo = FakeDeletePostRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.DeletePost(777))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue("a non-editable post must never be deleted", deleteRepo.calls.isEmpty())
    }

    @Test
    fun `DeletePost refuses when the session is not authenticated and never POSTs (#292)`() = runTest {
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = true)),
        )
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(loaded) }))
        val deleteRepo = FakeDeletePostRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.DeletePost(777))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue("a logged-out session must never delete", deleteRepo.calls.isEmpty())
    }

    @Test
    fun `DeletePost proceeds for a subcat-0 topic (cat without sub-category) (#292)`() = runTest {
        // #292 Codex review: subcat=0 is a valid HFR value (cat without sub-category), so the VM must
        // NOT block it — only the SUBCAT_UNKNOWN sentinel (-1) is rejected.
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = true)),
            subcat = 0,
        )
        val refreshed = fakeTopic(page = 2, totalPages = 3, subcat = 0, title = "refreshed")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        val deleteRepo = FakeDeletePostRepository(DeletePostResult.Success(deletedWholeTopic = false))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.DeletePost(777))
            assertEquals(TopicEffect.PostDeleted, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("subcat=0 must reach the repository", 1, deleteRepo.calls.size)
        assertEquals(0, deleteRepo.calls.single().subcat)
    }

    @Test
    fun `forceRefresh from the request is forwarded to observeTopicPage (#231)`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) }))
        topicViewModel(
            request = topicRequest(page = 1).copy(forceRefresh = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        assertEquals(
            "a flag-open request must force the topic cache to refresh",
            true,
            repository.lastForceRefresh,
        )
    }

    @Test
    fun `a flag missing from cache lands exactly once on the network anchor`() = runTest {
        val missing = fakeTopic(2, 5, posts = listOf(fakePost(50), fakePost(60)))
        val exact = missing.copy(posts = listOf(fakePost(55), fakePost(60)))
        val networkReady = CompletableDeferred<Unit>()
        val model = topicViewModel(
            flagResumeRequest(2, 55), flagRevalidation(missing, exact, networkReady),
            FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            expectNoEvents()
            assertNull(model.state.value.entryReadMarker)
            networkReady.complete(Unit)
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), awaitItem())
            assertTrue(requireNotNull(model.state.value.entryReadMarker).exact)
            expectNoEvents()
        }
    }

    @Test
    fun `a flag lands on the exact cache anchor and network confirmation keeps that delivery`() = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(55), fakePost(60)))
        val fresh = cached.copy(posts = listOf(fakePost(50)) + cached.posts)
        val networkReady = CompletableDeferred<Unit>()
        val repository = flagRevalidation(cached, fresh, networkReady)
        val model = topicViewModel(flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous))

        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(model.state.value).provisional)
            assertEquals(true, repository.lastForceRefresh)
            val pending = model.state.value.landing as TopicUiState.Landing.Pending
            assertTrue(pending.flagRead)
            val marker = TopicUiState.EntryReadMarker(cached.cat, cached.post, cached.page, pending.id, 55, 55)
            assertEquals(marker, model.state.value.entryReadMarker)

            networkReady.complete(Unit)
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic)
            assertEquals(pending, model.state.value.landing)
            assertEquals(marker, model.state.value.entryReadMarker)
            assertTrue(model.ownsLanding(effect))
            model.onLandingApplied(effect)
            assertEquals(TopicUiState.Landing.Applied(pending.id, 2), model.state.value.landing)
            expectNoEvents()
        }
    }

    @Test
    fun `a remount recovers a flag handed to a collector cancelled before it could run`() = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(55)))
        val fresh = cached.copy()
        val cacheReady = CompletableDeferred<Unit>()
        val networkReady = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    cacheReady.await()
                    emit(TopicPageEmission(cached, provisional = true))
                    networkReady.await()
                    emit(TopicPageEmission(fresh, provisional = false, fromNetwork = true))
                }
            }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )
        val received = mutableListOf<TopicEffect>()
        val collector = launch(StandardTestDispatcher(testScheduler)) { model.effects.collect { received += it } }
        runCurrent()

        cacheReady.complete(Unit)
        assertTrue(assertMode<TopicUiState.Mode.Loaded>(model.state.value).provisional)
        collector.cancelAndJoin()
        assertTrue(received.isEmpty())
        networkReady.complete(Unit)
        assertFalse(assertMode<TopicUiState.Mode.Loaded>(model.state.value).provisional)

        model.effects.test {
            val effect = awaitItem()
            val marker = requireNotNull(model.state.value.entryReadMarker)
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            model.onLandingApplied(effect)
            assertEquals(TopicUiState.Landing.Applied(marker.landingId, 2), model.state.value.landing)
            expectNoEvents()
        }
    }

    @Test
    fun `a terminal flag landing reaches an existing collector after the one shot buffer drains`() = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(50)))
        val fresh = cached.copy(posts = listOf(fakePost(55)))
        val networkReady = CompletableDeferred<Unit>()
        val model = topicViewModel(
            flagResumeRequest(2, 55), flagRevalidation(cached, fresh, networkReady),
            FakeAuthRepository(AuthState.Anonymous),
            userPreferencesRepository = FakeUserPreferencesRepository(quoteCardsEnabled = true),
        )
        val drain = CompletableDeferred<Unit>()
        val landed = CompletableDeferred<TopicEffect>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            landed.complete(model.effects.first { effect ->
                if (effect == TopicEffect.QuotePreparationFailed) drain.await()
                effect is TopicEffect.ScrollToPost
            })
        }
        val quotes = listOf(QuoteSelection(QuoteLocator(1, 101, null), "alice", "preview"))
        repeat(128) {
            model.prepareEditorQuotes(quotes) { throw IllegalArgumentException("Quote preparation failed") }
        }
        networkReady.complete(Unit)
        assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic)
        assertFalse(landed.isCompleted)
        drain.complete(Unit)

        val effect = withTimeout(1_000) { landed.await() }
        assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
        model.onLandingApplied(effect)
        assertTrue(model.state.value.landing is TopicUiState.Landing.Applied)
        collector.join()
    }

    @Test
    fun `a deleted cache anchor yields to a new successor landing before acknowledgement`() = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(55), fakePost(60)))
        val fresh = cached.copy(posts = listOf(fakePost(50), fakePost(60)))
        val networkReady = CompletableDeferred<Unit>()
        val model = topicViewModel(
            flagResumeRequest(2, 55), flagRevalidation(cached, fresh, networkReady),
            FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val exact = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), exact)
            val oldMarker = requireNotNull(model.state.value.entryReadMarker)
            networkReady.complete(Unit)

            val fallback = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), fallback)
            val marker = requireNotNull(model.state.value.entryReadMarker)
            assertTrue(marker.landingId > oldMarker.landingId)
            assertEquals(oldMarker.copy(landingId = marker.landingId, targetId = 60), marker)
            assertTrue(marker.beforePost)
            assertFalse(model.ownsLanding(exact))
            model.onLandingApplied(exact)
            assertTrue(model.ownsLanding(fallback))
            model.onLandingApplied(fallback)
            assertEquals(TopicUiState.Landing.Applied(marker.landingId, 2), model.state.value.landing)
            expectNoEvents()
        }
    }

    @Test
    fun `a deleted applied cache anchor moves the marker to the successor without another effect`() =
        assertAppliedFlagRevalidation(listOf(50, 60, 70), target = 60)

    @Test
    fun `a deleted applied cache anchor at the end moves the marker below the last post`() =
        assertAppliedFlagRevalidation(listOf(45, 50), target = 50)

    private fun assertAppliedFlagRevalidation(postIds: List<Int>, target: Int) = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(50), fakePost(55)))
        val fresh = cached.copy(posts = postIds.map { fakePost(it) })
        val networkReady = CompletableDeferred<Unit>()
        val model = topicViewModel(
            flagResumeRequest(2, 55), flagRevalidation(cached, fresh, networkReady),
            FakeAuthRepository(AuthState.Anonymous),
        )
        model.effects.test {
            val exact = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), exact)
            val marker = requireNotNull(model.state.value.entryReadMarker)
            model.onLandingApplied(exact)
            networkReady.complete(Unit)

            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic)
            assertEquals(marker.copy(targetId = target), model.state.value.entryReadMarker)
            assertEquals(TopicUiState.Landing.Applied(marker.landingId, 2), model.state.value.landing)
            expectNoEvents()
        }
    }

    private fun flagRevalidation(cached: Topic, fresh: Topic, networkReady: CompletableDeferred<Unit>) =
        FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    emit(TopicPageEmission(cached, provisional = true))
                    networkReady.await()
                    emit(TopicPageEmission(fresh, provisional = false, fromNetwork = true))
                }
            }
        }

    @Test
    fun `a clamped response re-arms an already applied cache flag on the effective page`() = runTest {
        val cached = fakeTopic(3, 3, posts = listOf(fakePost(55)))
        val corrected = fakeTopic(2, 2, posts = listOf(fakePost(50)))
        val networkReady = CompletableDeferred<Unit>()
        val model = topicViewModel(
            flagResumeRequest(3, 55), flagRevalidation(cached, corrected, networkReady),
            FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val exact = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), exact)
            val originalId = requireNotNull(model.state.value.entryReadMarker).landingId
            model.onLandingApplied(exact)
            networkReady.complete(Unit)

            assertEquals(TopicEffect.ScrollToPost(50, lastRead = true), awaitItem())
            assertEquals(2, model.state.value.request.page)
            val marker = requireNotNull(model.state.value.entryReadMarker)
            assertTrue(marker.matches(corrected))
            assertTrue(marker.landingId > originalId)
            expectNoEvents()
        }
    }

    @Test
    fun `process restore retries a corrected flag page until that page is acknowledged`() = runTest {
        val request = flagResumeRequest(3, 55)
        val cached = fakeTopic(3, 3, posts = listOf(fakePost(55)))
        val corrected = fakeTopic(2, 2, posts = listOf(fakePost(50)))
        val networkReady = CompletableDeferred<Unit>()
        val handle = SavedStateHandle()
        val entry = topicViewModel(
            request, flagRevalidation(cached, corrected, networkReady),
            FakeAuthRepository(AuthState.Anonymous), savedStateHandle = handle,
        )
        entry.effects.test {
            entry.onLandingApplied(awaitItem(), TopicScrollAnchor(1, 0, 55))
            networkReady.complete(Unit)
            assertEquals(TopicEffect.ScrollToPost(50, lastRead = true), awaitItem())
        }
        destroyViewModel(entry)

        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(corrected, false, fromNetwork = true)) }
        }
        fun recreate() = topicViewModel(
            request, repository, FakeAuthRepository(AuthState.Anonymous), savedStateHandle = handle,
        )
        val retried = recreate()
        val correctedAnchor = TopicScrollAnchor(1, 12, 50)
        retried.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(50, lastRead = true), effect)
            assertEquals(2, retried.state.value.request.page)
            assertEquals(true, repository.lastForceRefresh)
            retried.onLandingApplied(effect, correctedAnchor)
        }
        destroyViewModel(retried)

        recreate().effects.test {
            assertEquals(TopicEffect.ScrollToAnchor(correctedAnchor, 2), awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `a clamped response cannot resurrect a resume superseded by an applied citation`() = runTest {
        val cached = fakeTopic(3, 3, posts = listOf(fakePost(70)))
        val corrected = fakeTopic(2, 2, posts = listOf(fakePost(60), fakePost(70)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    emit(TopicPageEmission(cached, provisional = true))
                    networkReady.await()
                    emit(TopicPageEmission(corrected, provisional = false, fromNetwork = true))
                }
            }
        }
        val model = topicViewModel(flagResumeRequest(3, 55), repository, FakeAuthRepository(AuthState.Anonymous))
        model.effects.test {
            model.goToPost(3, 70)
            val citation = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(70), citation)
            model.onLandingApplied(citation)

            networkReady.complete(Unit)
            assertEquals(TopicEffect.ScrollToTop(2), awaitItem())
            assertEquals(2, model.state.value.request.page)
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `terminal offline cache resolves a missing flag without claiming a resume point`() = runTest {
        val repository = FakeTopicRepository(listOf(flow { emit(fakeTopic(2, 5, posts = listOf(fakePost(60)))) }))
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(2), effect)
            assertNull(model.state.value.entryReadMarker)
            model.onLandingApplied(effect)
            assertTrue(model.state.value.landing is TopicUiState.Landing.Applied)
            expectNoEvents()
        }
    }

    @Test
    fun `a clamped network page uses its last predecessor including a repeated boundary post`() = runTest {
        val boundary = fakePost(50).copy(quoteRef = 40)
        val previousPage = fakeTopic(1, 2, posts = listOf(fakePost(49), boundary))
        val recap = boundary.copy(quoteRef = 0)
        val effectivePage = fakeTopic(2, 2, posts = listOf(recap))
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                val response = if (page == 1) previousPage else effectivePage
                flowOf(TopicPageEmission(response, provisional = false, fromNetwork = true))
            }
        }
        val model = topicViewModel(
            flagResumeRequest(3, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(50, lastRead = true), landing)
            assertEquals(2, model.state.value.request.page)
            assertEquals(recap, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts.first())
            val marker = requireNotNull(model.state.value.entryReadMarker)
            assertTrue(marker.matches(effectivePage))
            assertEquals(50, marker.targetId)
            assertFalse(marker.exact)
            assertFalse(marker.beforePost)
            assertEquals(3, repository.calls.single().third)
            model.onLandingApplied(landing)

            model.switchToPage(1)
            assertEquals(TopicEffect.ScrollToEndOfPage(1), awaitItem())
            assertEquals(boundary, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts.last())
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `an empty network page settles the flag landing without a marker`() = runTest {
        val page = fakeTopic(2, 5, posts = emptyList())
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(page, false, fromNetwork = true)) }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(2), awaitItem())
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `refresh finding the flag anchor again clears the fallback without a second landing`() = runTest {
        val missing = fakeTopic(2, 5, posts = listOf(fakePost(60)))
        val exact = missing.copy(posts = listOf(fakePost(55), fakePost(60)))
        val repository = FakeTopicRepository(emptyList(), refreshTopicsToReturn = listOf(exact)).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(missing, false, fromNetwork = true)) }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), effect)
            requireNotNull(model.state.value.entryReadMarker)
            val anchor = TopicScrollAnchor(1, 23)
            model.onLandingApplied(effect, anchor)
            val applied = model.state.value.landing
            model.send(TopicIntent.Refresh)
            assertNull(model.state.value.entryReadMarker)
            assertEquals(applied, model.state.value.landing)
            expectNoEvents()
        }
    }

    @Test
    fun `fetching a search form clears the resume marker when it finds the original anchor`() = runTest {
        val missing = fakeTopic(2, 5, posts = listOf(fakePost(60)))
        val fresh = missing.copy(
            posts = listOf(fakePost(55), fakePost(60)),
            searchForm = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 55),
        )
        val repository = FakeTopicRepository(emptyList(), refreshTopicsToReturn = listOf(fresh)).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(missing, provisional = false, fromNetwork = true)) }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), effect)
            model.onLandingApplied(effect)
            val applied = model.state.value.landing
            assertFalse(requireNotNull(model.state.value.entryReadMarker).exact)

            model.send(TopicIntent.OpenSearch)
            assertEquals(fresh.posts, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts)
            assertTrue(model.state.value.canSearchInTopic)
            assertNull(model.state.value.entryReadMarker)
            assertEquals(applied, model.state.value.landing)
            expectNoEvents()
        }
    }

    @Test
    fun `search form recovery supersedes an unacknowledged fallback even after remount`() = runTest {
        val missing = fakeTopic(2, 5, posts = listOf(fakePost(60)))
        val fresh = missing.copy(
            posts = listOf(fakePost(55), fakePost(60)),
            searchForm = TopicSearchForm("tok", SAMPLE_POST, SAMPLE_CAT, firstnum = 55),
        )
        val repository = FakeTopicRepository(emptyList(), refreshTopicsToReturn = listOf(fresh)).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(missing, provisional = false, fromNetwork = true)) }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        lateinit var fallback: TopicEffect
        model.effects.test {
            fallback = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), fallback)
            assertFalse(requireNotNull(model.state.value.entryReadMarker).exact)
            assertTrue(model.ownsLanding(fallback))

            model.send(TopicIntent.OpenSearch)
            assertEquals(fresh.posts, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts)
            assertFalse(model.ownsLanding(fallback))
            model.onLandingApplied(fallback)
            assertTrue(model.state.value.landing is TopicUiState.Landing.Pending)
            cancelAndIgnoreRemainingEvents()
        }
        model.effects.test {
            val exact = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), exact)
            assertTrue(requireNotNull(model.state.value.entryReadMarker).exact)
            assertTrue(model.ownsLanding(exact))
            model.onLandingApplied(exact)
            expectNoEvents()
        }
    }

    @Test
    fun `returning to a flag before the first response resumes reading on the same entry`() = runTest {
        val page = fakeTopic(2, 5, posts = listOf(fakePost(50), fakePost(55), fakePost(60)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    networkReady.await()
                    emit(TopicPageEmission(page, provisional = false, fromNetwork = true))
                }
            }
        }
        val handle = SavedStateHandle()
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Authenticated("xaat")),
            savedStateHandle = handle,
        )

        model.effects.test {
            assertMode<TopicUiState.Mode.Loading>(model.state.value)
            model.onTopicRouteLeft()
            expectNoEvents()
        }
        model.effects.test {
            networkReady.complete(Unit)
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            assertEquals(55, model.state.value.entryReadMarker?.targetId)
            assertNull(handle.get<Boolean>("topic.scrollToConsumed"))
            model.onLandingApplied(effect)
            assertEquals(true, handle.get<Boolean>("topic.scrollToConsumed"))
            model.onTopicRouteLeft()
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
        model.effects.test { expectNoEvents() }
    }

    @Test
    fun `an account switch invalidates an unacknowledged fallback and its redelivery`() = runTest {
        val missing = fakeTopic(2, 5, posts = listOf(fakePost(60)))
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(missing, provisional = false, fromNetwork = true)) }
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("first"))
        val model = topicViewModel(flagResumeRequest(2, 55), repository, auth)

        lateinit var fallback: TopicEffect
        model.effects.test {
            fallback = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), fallback)
            assertTrue(model.ownsLanding(fallback))
            assertEquals(60, model.state.value.entryReadMarker?.targetId)
        }
        auth.emit(AuthState.Authenticated("second"))
        assertEquals("second", model.state.value.connectedPseudo)
        assertEquals(1, model.state.value.sessionGeneration)
        assertFalse(model.ownsLanding(fallback))
        assertNull(model.state.value.entryReadMarker)

        model.effects.test {
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(2), resolution)
            model.onLandingApplied(resolution)
            expectNoEvents()
        }
    }

    @Test
    fun `an account switch before the flag response blocks the old account fallback`() = runTest {
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(55), fakePost(60)))
        val missing = cached.copy(posts = listOf(fakePost(60)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    emit(TopicPageEmission(cached, provisional = true))
                    networkReady.await()
                    emit(TopicPageEmission(missing, provisional = false, fromNetwork = true))
                }
            }
        }
        val auth = FakeAuthRepository(AuthState.Authenticated("first"))
        val handle = SavedStateHandle()
        val model = topicViewModel(flagResumeRequest(2, 55), repository, auth, savedStateHandle = handle)

        model.effects.test {
            assertTrue(model.state.value.landing is TopicUiState.Landing.Pending)
            val exact = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), exact)
            auth.emit(AuthState.Authenticated("second"))
            assertEquals(1, model.state.value.sessionGeneration)
            assertFalse(model.ownsLanding(exact))
            assertFalse((model.state.value.landing as TopicUiState.Landing.Pending).flagRead)
            networkReady.complete(Unit)
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(2), awaitItem())
            assertEquals(missing.posts, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts)
            assertNull(model.state.value.entryReadMarker)
            assertEquals(true, handle.get<Boolean>("topic.scrollToConsumed"))
            expectNoEvents()
        }
    }

    @Test
    fun `process restore retries a flag until acknowledgement then restores its saved position`() = runTest {
        val request = flagResumeRequest(2, 55)
        val page = fakeTopic(2, 5, posts = listOf(fakePost(50), fakePost(60)))
        val handle = SavedStateHandle()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(page, false, fromNetwork = true)) }
        }
        fun recreate() = topicViewModel(
            request, repository, FakeAuthRepository(AuthState.Anonymous), savedStateHandle = handle,
        )
        val entry = recreate()
        entry.effects.test { assertEquals(TopicEffect.ScrollToPost(60), awaitItem()) }
        val retried = recreate()
        assertEquals(true, repository.lastForceRefresh)
        val anchor = TopicScrollAnchor(2, 21)
        retried.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), effect)
            retried.onLandingApplied(effect, anchor)
        }
        val restored = recreate()
        assertEquals(false, repository.lastForceRefresh)
        restored.effects.test {
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 2), awaitItem())
            assertNull(restored.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `process restore replaces a deleted flag anchor with its successor at zero offset`() = runTest {
        val request = flagResumeRequest(2, 55)
        val cached = fakeTopic(2, 5, posts = listOf(fakePost(47), fakePost(50), fakePost(55), fakePost(60)))
        val fresh = cached.copy(posts = listOf(fakePost(50), fakePost(60), fakePost(65)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = flagRevalidation(cached, fresh, networkReady)
        val handle = SavedStateHandle()
        fun recreate() = topicViewModel(
            request, repository, FakeAuthRepository(AuthState.Authenticated("xaat")), savedStateHandle = handle,
        )

        val entry = recreate()
        entry.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(entry.state.value).provisional)
            entry.onLandingApplied(effect, TopicScrollAnchor(index = 3, offset = 1200, postId = 55))
            assertEquals(true, handle.get<Boolean>("topic.scrollToConsumed"))
        }
        destroyViewModel(entry)

        val restored = recreate()
        assertEquals(true, repository.lastForceRefresh)
        restored.effects.test {
            networkReady.complete(Unit)
            val effect = awaitItem()
            val successor = TopicScrollAnchor(index = 2, offset = 0, postId = 60)
            assertEquals(TopicEffect.ScrollToAnchor(successor, page = 2), effect)
            assertNull(restored.state.value.entryReadMarker)
            restored.onLandingApplied(effect, successor)
            expectNoEvents()
        }
    }

    @Test
    fun `process restore resolves the saved flag anchor on the page corrected by HFR`() = runTest {
        val request = flagResumeRequest(3, 55)
        val cached = fakeTopic(3, 3, posts = listOf(fakePost(55), fakePost(65)))
        val corrected = fakeTopic(2, 2, posts = listOf(fakePost(50), fakePost(60), fakePost(70)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = flagRevalidation(cached, corrected, networkReady)
        val handle = SavedStateHandle()
        fun recreate() = topicViewModel(
            request, repository, FakeAuthRepository(AuthState.Authenticated("xaat")), savedStateHandle = handle,
        )

        val entry = recreate()
        entry.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            entry.onLandingApplied(effect)
            entry.reportPageAnchor(TopicScrollAnchor(index = 2, offset = 120, postId = 65))
        }
        destroyViewModel(entry)

        val restored = recreate()
        val successor = TopicScrollAnchor(index = 3, offset = 0, postId = 70)
        restored.effects.test {
            expectNoEvents()
            networkReady.complete(Unit)
            assertEquals(TopicEffect.ScrollToAnchor(successor, page = 2), awaitItem())
            assertEquals(2, restored.state.value.request.page)
            assertNull(restored.state.value.entryReadMarker)
        }
        destroyViewModel(restored)

        // The corrected page was saved, but its landing had not reached the list yet.
        repository.observeResponder = { _, _ -> flowOf(TopicPageEmission(corrected, false, fromNetwork = true)) }
        val retried = recreate()
        retried.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(successor, page = 2), effect)
            retried.onLandingApplied(effect, successor)
            assertEquals(70, handle.get<Int>("topic.anchorPostId"))
            expectNoEvents()
        }
    }

    @Test
    fun `a flag-tap entry lands with lastRead so the screen may align on the marker (#1137)`() = runTest {
        val target = 55
        val page = fakeTopic(2, 5, posts = listOf(fakePost(target)))
        val viewModel = topicViewModel(
            request = flagResumeRequest(page = 2, scrollTo = target),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(page) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(target, lastRead = true), awaitItem())
            assertTrue(requireNotNull(viewModel.state.value.entryReadMarker).exact)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an explicit flag page uses the cached exact anchor without falling back after revalidation`() = runTest {
        val page = fakeTopic(2, 5, posts = listOf(fakePost(55), fakePost(60)))
        val fresh = page.copy(posts = listOf(fakePost(60)))
        val networkReady = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { _, _ ->
                flow {
                    emit(TopicPageEmission(page, provisional = true))
                    networkReady.await()
                    emit(TopicPageEmission(fresh, provisional = false, fromNetwork = true))
                }
            }
        }
        val model = topicViewModel(
            topicRequest(2, 55, forceRefresh = true), repository, FakeAuthRepository(AuthState.Anonymous),
        )
        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(55, lastRead = true), effect)
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(model.state.value).provisional)
            model.onLandingApplied(effect)
            networkReady.complete(Unit)
            assertEquals(fresh.posts, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic.posts)
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `a same-page cited jump to the flag's own scrollTo is not a last-read landing (#1137)`() = runTest {
        // The request still carries forceRefresh + scrollTo after the entry (#953/F4 : the engine
        // preserves them), so deriving the alignment from the request would re-apply the marker
        // alignment here. The PRODUCER decides : only the flag entry is « last read » ; a cited jump
        // to the very same numreponse lands top-of-post.
        val target = 55
        val page = fakeTopic(2, 5, posts = listOf(fakePost(target), fakePost(56)))
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(page) }))
        val viewModel = topicViewModel(
            request = flagResumeRequest(page = 2, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(target, lastRead = true), awaitItem())
            viewModel.goToPost(targetPage = 2, numreponse = target)
            assertEquals(TopicEffect.ScrollToPost(target, lastRead = false), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("a visible same-page target needs no reload", 1, repository.calls.size)
    }

    // Construction seam: the ViewModel now also takes a UserPreferencesRepository (for the build 89
    // top-bar auto-hide preference) which none of these tests exercise, so it defaults to a no-op
    // fake. Keeps every existing call site unchanged bar the constructor → helper rename.
    @Test
    fun `blacklisted authors posts are reported hidden by numreponse, others are not`() = runTest {
        val topic = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(
                fakePost(100, author = "Alice"),
                fakePost(101, author = "Bob"),
                // canonical match is case/whitespace-insensitive: "alice" matches the "Alice" rule.
                fakePost(102, author = "  alice  "),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = FakeBlacklistRepository(blockedCanonicals = setOf("alice")),
        )

        viewModel.state.test {
            val mode = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals(setOf(100, 102), mode.hiddenNumreponses)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `empty blacklist hides nothing`() = runTest {
        val topic = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.state.test {
            val mode = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals(emptySet<Int>(), mode.hiddenNumreponses)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `blocking an author after load hides their posts live`() = runTest {
        val topic = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val blacklist = FakeBlacklistRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = blacklist,
        )

        viewModel.state.test {
            assertEquals(emptySet<Int>(), assertMode<TopicUiState.Mode.Loaded>(awaitItem()).hiddenNumreponses)
            blacklist.block("alice")
            assertEquals(setOf(100), assertMode<TopicUiState.Mode.Loaded>(awaitItem()).hiddenNumreponses)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `SetAuthorBlocked intent blocks then unblocks the author live`() = runTest {
        val topic = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = FakeBlacklistRepository(),
        )

        viewModel.state.test {
            assertEquals(emptySet<Int>(), assertMode<TopicUiState.Mode.Loaded>(awaitItem()).hiddenNumreponses)
            viewModel.send(TopicIntent.SetAuthorBlocked("Alice", blocked = true))
            assertEquals(setOf(100), assertMode<TopicUiState.Mode.Loaded>(awaitItem()).hiddenNumreponses)
            viewModel.send(TopicIntent.SetAuthorBlocked("Alice", blocked = false))
            assertEquals(emptySet<Int>(), assertMode<TopicUiState.Mode.Loaded>(awaitItem()).hiddenNumreponses)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the canonical blocked set is exposed for quote masking and re-filters live (#785)`() = runTest {
        // #785 — the screen provides Loaded.blockedQuoteAuthors to the quote renderer
        // (LocalBlockedQuoteAuthors), so the set must (a) land with the initial load — even when the
        // blocked author has NO post on the page, only citations of them — and (b) follow live
        // blacklist changes through the same seam as hiddenNumreponses (loadedMode).
        val topic = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val blacklist = FakeBlacklistRepository(blockedCanonicals = setOf("charlie"))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = blacklist,
        )

        viewModel.state.test {
            val initial = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            // charlie posts nothing on this page (hiddenNumreponses empty), yet the canonical set is
            // exposed so a CITATION of charlie in Alice/Bob's posts can be masked by the renderer.
            assertEquals(setOf("charlie"), initial.blockedQuoteAuthors)
            assertEquals(emptySet<Int>(), initial.hiddenNumreponses)

            blacklist.block("Alice")
            val refiltered = assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            assertEquals(setOf("charlie", "alice"), refiltered.blockedQuoteAuthors)
            assertEquals(setOf(100), refiltered.hiddenNumreponses)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `blocking an author after a pull-to-refresh hides their posts live (#509 beta)`() = runTest {
        // Beta regression: the blacklist used to be collected only inside loadCurrentPage's combine, so
        // a refresh (which cancels loadJob and runs a one-shot refetch) FROZE the live re-filter — a
        // block after a pull did nothing until the next page change. The independent init collector now
        // owns the re-filter so it applies on the refreshed page too.
        val loaded = fakeTopic(
            page = 1,
            totalPages = 1,
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val refreshed = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "refreshed",
            posts = listOf(fakePost(100, author = "Alice"), fakePost(101, author = "Bob")),
        )
        val blacklist = FakeBlacklistRepository()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = blacklist,
        )

        viewModel.send(TopicIntent.Refresh)
        assertEquals(
            "the refreshed page is on screen with nothing hidden yet",
            "refreshed",
            assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title,
        )
        assertEquals(emptySet<Int>(), assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).hiddenNumreponses)

        viewModel.send(TopicIntent.SetAuthorBlocked("Alice", blocked = true))

        // Live re-filter on the refreshed page — NOT only after a page change.
        val mode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("refreshed", mode.topic.title)
        assertEquals(setOf(100), mode.hiddenNumreponses)
    }

    @Test
    fun `a post-submit landing hides authors already blacklisted before the force refresh (#509 beta)`() =
        runTest {
            // Beta regression (#509), re-anchored on the engine (#895 PR 2) : the post-submit
            // landing is built by performSubmitRefresh through loadedMode(), which must see the
            // blacklist seeded by the init collector — an already-blocked author is hidden on the
            // freshly force-fetched page too, not only on cache-aside loads.
            val stale = fakeTopic(
                page = 2,
                totalPages = 2,
                posts = listOf(fakePost(1, author = "Bob")),
            )
            val fresh = fakeTopic(
                page = 2,
                totalPages = 2,
                posts = listOf(fakePost(900, author = "Alice"), fakePost(901, author = "Bob")),
            )
            val repository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(stale) }),
                refreshTopicsToReturn = listOf(fresh),
            )
            val viewModel = topicViewModel(
                request = topicRequest(page = 2),
                topicRepository = repository,
                authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
                // Alice is ALREADY blacklisted when the VM is constructed.
                blacklistRepository = FakeBlacklistRepository(blockedCanonicals = setOf("alice")),
            )

            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)

            val mode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(fresh, mode.topic)
            assertEquals(
                "an already-blacklisted author must be hidden on the force-refresh landing page",
                setOf(900),
                mode.hiddenNumreponses,
            )
            assertEquals(
                "the landing went through the force-refresh path",
                listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
                repository.refreshCalls,
            )
        }

    @Test
    fun `blocking an author while a search result page is shown hides them live (#509 beta)`() = runTest {
        // Beta regression: a transsearch result page is rendered outside loadCurrentPage (launchSearch),
        // so the frozen combine never re-filtered it. The init collector now re-filters whatever page is
        // on screen, including a search result page.
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val resultForm = form.copy(currentNum = 100)
        val resultTopic = fakeTopic(
            page = 1, totalPages = 1, title = "search-result",
            posts = listOf(fakePost(100, author = "Alice"), fakePost(200, author = "Bob")),
            searchForm = resultForm,
        )
        val searchRepo = FakeTopicSearchRepository(result = resultTopic)
        val blacklist = FakeBlacklistRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            blacklistRepository = blacklist,
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(
            "the search result page is on screen",
            "search-result",
            assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title,
        )

        viewModel.send(TopicIntent.SetAuthorBlocked("Alice", blocked = true))

        val mode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("search-result", mode.topic.title)
        assertEquals(setOf(100), mode.hiddenNumreponses)
    }

    // ─── intra-topic search (#546) ───────────────────────────────────────────────

    @Test
    fun `#877 OpenSearch without a form opens the bar and fetches a fresh form`() = runTest {
        // The TTL-skip cache path serves a settled page WITHOUT a searchForm (transient, never
        // cached). Pre-#877 the Loupe simply vanished ; now the bar opens (auth + page on screen)
        // and ensureSearchForm harvests a fresh form in the background.
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val repo = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, title = "no-form")) }),
            refreshTopicsToReturn = listOf(fakeTopic(1, 3, title = "fresh-form", searchForm = form)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repo,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        assertEquals(true, viewModel.state.value.canOpenSearch)
        viewModel.send(TopicIntent.OpenSearch)

        assertEquals(true, viewModel.state.value.search.isActive)
        assertEquals("the fresh-form fetch must fire", 1, repo.refreshCalls.size)
        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("fresh-form", loaded.topic.title)
        assertEquals("the harvested form makes submit usable", true, viewModel.state.value.canSearchInTopic)
    }

    @Test
    fun `#877 OpenSearch stays a no-op when logged out`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.send(TopicIntent.OpenSearch)

        assertEquals(false, viewModel.state.value.canOpenSearch)
        assertEquals(false, viewModel.state.value.search.isActive)
    }

    @Test
    fun `#877 SubmitSearch without a form fails explicitly and retries the form fetch`() = runTest {
        // Both refresh fetches come back formless (e.g. session lost server-side) : the submit
        // must surface an explicit SearchFailed Toast — never a silent no-op tap — and retry.
        val repo = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, title = "no-form")) }),
            refreshTopicsToReturn = listOf(
                fakeTopic(1, 3, title = "still-no-form"),
                fakeTopic(1, 3, title = "still-no-form-2"),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repo,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.send(TopicIntent.OpenSearch) // consumes refresh #1, lands formless
        viewModel.send(TopicIntent.SearchWordChanged("betatest"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.SearchFailed, awaitItem())
        }
        assertEquals("submit must retry the form fetch", 2, repo.refreshCalls.size)
    }

    @Test
    fun `#894 non-filtered SubmitSearch without a firstnum anchor fails explicitly, never whole-topic`() = runTest {
        // The page on screen is a transsearch RESPONSE : its form has NO firstnum anchor (live
        // contract). A fresh NON-FILTERED submit from there must fail explicitly and refetch the
        // form — silently omitting firstnum would run a whole-topic search the user did not ask for.
        val responseForm = TopicSearchForm(
            hashCheck = "tok",
            topicId = SAMPLE_POST,
            cat = SAMPLE_CAT,
            firstnum = null,
            currentNum = 4242,
        )
        val repo = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, searchForm = responseForm)) }),
            refreshTopicsToReturn = listOf(fakeTopic(1, 3, searchForm = responseForm)),
        )
        val searchRepo = FakeTopicSearchRepository(result = fakeTopic(1, 1))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repo,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("betatest"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.SearchFailed, awaitItem())
        }
        assertEquals("the anchorless submit must never reach the network", 0, searchRepo.requests.size)
    }

    @Test
    fun `SubmitSearch posts the parsed form plus criteria and renders the returned page`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val resultTopic = fakeTopic(page = 1, totalPages = 1, title = "filtered", searchForm = form)
        val searchRepo = FakeTopicSearchRepository(result = resultTopic)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        assertEquals(true, viewModel.state.value.search.isActive)
        viewModel.send(TopicIntent.SearchWordChanged("betatest"))
        viewModel.send(TopicIntent.SearchPseudoChanged("XaTriX"))
        viewModel.send(TopicIntent.SubmitSearch)

        assertEquals(1, searchRepo.requests.size)
        val request = searchRepo.requests.single()
        assertEquals("betatest", request.word)
        assertEquals("XaTriX", request.spseudo)
        assertEquals(true, request.onlyMatches)
        assertEquals(form, request.form)
        assertEquals(null, request.currentNum)
        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("filtered", loaded.topic.title)
        assertEquals(TopicSearchStatus.Done, viewModel.state.value.search.status)
    }

    @Test
    fun `#894 a truncated filtered reply exposes the resume cursor and fetches the next batch`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        // Batch 1 : HFR truncated its scan → the response form advertises the resume cursor.
        // Batch 2 : complete list → no cursor.
        val batch1 = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results-b1",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val batch2 = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results-b2",
            searchForm = form.copy(firstnum = null, currentNum = null),
        )
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = { req -> if (req.currentNum == "500") batch2 else batch1 }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)

        // The truncated reply advertises a further batch — canonical pager intact.
        assertEquals("results-b1", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
        assertEquals(true, viewModel.state.value.search.showingFilteredResults)
        assertEquals(500, viewModel.state.value.search.resumeCursor)
        assertEquals(true, viewModel.state.value.search.hasMoreFilteredResults)
        assertEquals(listOf(1, 2, 3, 4, 5), viewModel.state.value.availablePages)
        // The fresh submit anchored on the current page (web parity, #894).
        assertEquals(999, searchRepo.requests.single().anchor)

        viewModel.send(TopicIntent.SearchNextResultsPage)

        assertEquals(2, searchRepo.requests.size)
        val continuation = searchRepo.requests.last()
        assertEquals("the footer must re-submit the resume cursor", "500", continuation.currentNum)
        assertEquals("a continuation never re-sends an anchor", null, continuation.anchor)
        assertEquals(true, continuation.onlyMatches)
        assertEquals("results-b2", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
        assertEquals("a complete batch ends the continuation", null, viewModel.state.value.search.resumeCursor)
        assertEquals(false, viewModel.state.value.search.hasMoreFilteredResults)
    }

    @Test
    fun `#879 the footer re-submits the FROZEN criteria, not the edited bar (gate finding 1)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val results = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)

        // The user edits the bar WITHOUT re-submitting, then taps the footer.
        viewModel.send(TopicIntent.SearchWordChanged("autre chose"))
        viewModel.send(TopicIntent.SearchNextResultsPage)

        assertEquals(2, searchRepo.requests.size)
        assertEquals(
            "the next batch must belong to the SUBMITTED search, never the edited bar",
            "iwds",
            searchRepo.requests.last().word,
        )
        assertEquals("500", searchRepo.requests.last().currentNum)
    }

    @Test
    fun `#879 every filtered render repositions at the top of the results (gate finding 2)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val results = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            viewModel.send(TopicIntent.SearchNextResultsPage)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
        }
    }

    @Test
    fun `#879 a failed continuation keeps the cursor so the footer stays as retry (gate finding 3)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val batch1 = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results-b1",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = { req ->
            if (req.currentNum != null) throw IOException("boom") else batch1
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(true, viewModel.state.value.search.hasMoreFilteredResults)

        viewModel.send(TopicIntent.SearchNextResultsPage)

        // The fetch failed : the cursor is untouched — the « more » card doubles as retry.
        assertEquals(500, viewModel.state.value.search.resumeCursor)
        assertEquals(true, viewModel.state.value.search.hasMoreFilteredResults)
        assertEquals(true, viewModel.state.value.search.showingFilteredResults)
    }

    @Test
    fun `#894 anti-loop — a continuation cursor that did not advance ends the results`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        // HFR mis-reports : the continuation re-advertises the SAME cursor it was sent — following
        // it would re-serve the same batch forever.
        val batch = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results-b1",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository(result = batch)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(true, viewModel.state.value.search.hasMoreFilteredResults)

        viewModel.send(TopicIntent.SearchNextResultsPage)

        // A non-advancing cursor is treated as the end : footer gone, no infinite loop.
        assertEquals(null, viewModel.state.value.search.resumeCursor)
        assertEquals(false, viewModel.state.value.search.hasMoreFilteredResults)
        assertEquals(true, viewModel.state.value.search.showingFilteredResults)
    }

    @Test
    fun `#894 an EMPTY filtered continuation is the end of results, never « Aucun résultat »`() = runTest {
        // Cadrage F6 — the matches behind the advertised cursor were deleted meanwhile : HFR
        // answers its « aucune réponse n'a été trouvée » page. The displayed batch must STAY on
        // screen, the status settle on Done (not NoResults) and the cursor drop so the footer
        // becomes the end card.
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val batch1 = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results-b1",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = { req ->
            if (req.currentNum != null) throw NoTopicSearchResultsException() else batch1
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(true, viewModel.state.value.search.hasMoreFilteredResults)

        viewModel.send(TopicIntent.SearchNextResultsPage)

        assertEquals(TopicSearchStatus.Done, viewModel.state.value.search.status)
        assertEquals(null, viewModel.state.value.search.resumeCursor)
        assertEquals(false, viewModel.state.value.search.hasMoreFilteredResults)
        assertEquals(true, viewModel.state.value.search.showingFilteredResults)
        assertEquals(
            "the displayed batch must stay on screen",
            "results-b1",
            assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title,
        )
    }

    @Test
    fun `#879 a normal load resets the filtered results state`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val results = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val searchRepo = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(1, 5, searchForm = form)) },
                    flow { emit(fakeTopic(1, 5, title = "normal-again", searchForm = form)) },
                ),
                refreshTopicsToReturn = listOf(fakeTopic(1, 5, title = "refreshed", searchForm = form)),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(true, viewModel.state.value.search.showingFilteredResults)

        viewModel.send(TopicIntent.Refresh)

        // A normal-load owner reset the results state : footer gone, no stale « résultats suivants ».
        assertEquals(false, viewModel.state.value.search.showingFilteredResults)
        assertEquals(null, viewModel.state.value.search.resumeCursor)
        assertEquals(false, viewModel.state.value.search.hasMoreFilteredResults)
    }

    @Test
    fun `a missing same-page quote leaves filtered results before loading its canonical page (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val canonical = cached.copy(title = "canonical", posts = listOf(fakePost(100), fakePost(777)))
        val results = cached.copy(
            title = "filtered",
            searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = FakeTopicRepository(flowsToReturn = listOf(flowOf(cached), flowOf(canonical)))
        val searchRepository = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepository,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            assertEquals(500, viewModel.state.value.search.resumeCursor)

            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            assertEquals(canonical, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            val search = viewModel.state.value.search
            assertFalse(search.showingFilteredResults)
            assertNull(search.resumeCursor)
            assertFalse(search.hasMoreFilteredResults)
            assertFalse(search.canGoPreviousResult)
            assertFalse(search.canGoNextResult)
            assertEquals("", search.resultWord)
            assertEquals("", search.resultSpseudo)
            assertNull(search.resultAnchor)
            assertTrue("the navigation keeps the search bar open", search.isActive)
            assertEquals("iwds", search.word)
            viewModel.onLandingApplied(landing)
            viewModel.send(TopicIntent.SearchNextResultsPage)
            viewModel.send(TopicIntent.NextResult)
            viewModel.send(TopicIntent.PrevResult)
            assertEquals(1, searchRepository.requests.size)
            assertEquals(listOf(1, 1), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed search-exit reload settles the missing same-page landing (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val results = cached.copy(title = "filtered", posts = listOf(fakePost(200)))
        val failure = CompletableDeferred<Unit>()
        val handle = SavedStateHandle()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(cached),
                flow {
                    failure.await()
                    // Models Ignore topic cache: the network fails before any cache emission.
                    throw IOException("offline")
                },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, forceRefresh = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
            savedStateHandle = handle,
        )
        val alignment = TopicListAlignment().apply { onLandingApplied(page = 1) }
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            assertTrue(viewModel.state.value.search.showingFilteredResults)
            assertEquals(true, handle.get<Boolean>("topic.forceRefreshDone"))

            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            alignment.synchronizeLanding(pending, canonicalPage = 1, isLoaded = true)
            assertFalse(alignment.shouldPersist(canonicalPage = 1, isLoaded = true))
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            expectNoEvents()

            failure.complete(Unit)
            advanceUntilIdle()
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 1), resolution)
            assertEquals(pending, viewModel.state.value.landing)
            viewModel.onLandingApplied(resolution)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 1), viewModel.state.value.landing)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 1, isLoaded = true)
            assertTrue(alignment.shouldPersist(canonicalPage = 1, isLoaded = true))
            viewModel.reportPageAnchor(TopicScrollAnchor(index = 4, offset = 23))
            assertEquals(4, handle.get<Int>("topic.anchorIndex"))
            assertEquals(23, handle.get<Int>("topic.anchorOffset"))
            assertFalse(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            assertEquals(listOf(1, 1), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a search-exit missing-post reload bypasses a fresh canonical cache once (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val fresh = cached.copy(posts = cached.posts + fakePost(777))
        val results = cached.copy(title = "filtered", posts = listOf(fakePost(200)))
        val network = CompletableDeferred<Unit>()
        val observedForces = mutableListOf<Boolean>()
        val repository = FakeTopicRepository(flowsToReturn = emptyList()).apply {
            observeResponder = { _, forceRefresh ->
                observedForces += forceRefresh
                flow {
                    // A fresh cache is terminal without forceRefresh; only a forced read reaches HFR.
                    emit(TopicPageEmission(cached, provisional = forceRefresh))
                    if (forceRefresh) {
                        network.await()
                        emit(TopicPageEmission(fresh, provisional = false))
                        emit(TopicPageEmission(fresh, provisional = false))
                    }
                }
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(listOf(false, true), observedForces)
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            expectNoEvents()

            network.complete(Unit)
            advanceUntilIdle()
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(pending, viewModel.state.value.landing)
            viewModel.onLandingApplied(landing)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 1), viewModel.state.value.landing)
            assertEquals(listOf(false, true), observedForces)
            assertEquals(listOf(1, 1), repository.calls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a search-exit quote in the canonical snapshot keeps its unforced reload (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = votingTopic().copy(posts = listOf(fakePost(100), fakePost(777)), searchForm = form)
        val results = cached.copy(title = "filtered", posts = listOf(fakePost(100)))
        val reload = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(cached),
                flow {
                    reload.await()
                    emit(cached)
                },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            assertEquals(
                cached.copy(pollVoteForm = null),
                assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic,
            )
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            viewModel.onLandingApplied(landing)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(false, repository.lastForceRefresh)
            assertEquals(2, repository.calls.size)
            expectNoEvents()

            reload.complete(Unit)
            advanceUntilIdle()
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a search-exit missing-post reload also forces a read without a canonical snapshot (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val fresh = cached.copy(posts = cached.posts + fakePost(777))
        val initialLoad = CompletableDeferred<Unit>()
        var observations = 0
        val repository = FakeTopicRepository(flowsToReturn = emptyList()).apply {
            observeResponder = { _, _ ->
                observations++
                if (observations == 1) {
                    flow {
                        emit(TopicPageEmission(cached, provisional = true))
                        initialLoad.await()
                    }
                } else {
                    flowOf(TopicPageEmission(fresh, provisional = false))
                }
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = cached.copy(title = "filtered")),
        )
        assertTrue(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            assertEquals(true, repository.lastForceRefresh)
            assertEquals(fresh, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            viewModel.onLandingApplied(landing)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(2, observations)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a missing same-page quote fences a late filtered continuation (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val canonical = cached.copy(title = "canonical", posts = listOf(fakePost(777)))
        val results = cached.copy(title = "filtered", searchForm = form.copy(firstnum = null, currentNum = 500))
        val late = CompletableDeferred<Unit>()
        val searchRepository = FakeTopicSearchRepository(result = results)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flowOf(cached), flowOf(canonical)))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepository,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            searchRepository.gate = { late.await() }
            searchRepository.ignoreCancellation = true
            viewModel.send(TopicIntent.SearchNextResultsPage)
            assertEquals(TopicSearchStatus.Loading, viewModel.state.value.search.status)

            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            viewModel.onLandingApplied(landing)
            late.complete(Unit)
            advanceUntilIdle()
            assertEquals("canonical", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
            assertEquals(TopicSearchStatus.Idle, viewModel.state.value.search.status)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            assertNull(viewModel.state.value.search.resumeCursor)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(2, searchRepository.requests.size)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a missing same-page quote fences a search still waiting for its first results (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val cached = fakeTopic(1, 3, posts = listOf(fakePost(100)), searchForm = form)
        val canonical = cached.copy(title = "canonical", posts = listOf(fakePost(777)))
        val late = CompletableDeferred<Unit>()
        val searchRepository = FakeTopicSearchRepository(result = cached.copy(title = "late-filtered")).apply {
            gate = { late.await() }
            ignoreCancellation = true
        }
        val repository = FakeTopicRepository(flowsToReturn = listOf(flowOf(cached), flowOf(canonical)))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepository,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertFalse(viewModel.state.value.search.showingFilteredResults)
        assertEquals(TopicSearchStatus.Loading, viewModel.state.value.search.status)

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            viewModel.onLandingApplied(landing)
            late.complete(Unit)
            advanceUntilIdle()
            assertEquals("canonical", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
            assertEquals(TopicSearchStatus.Idle, viewModel.state.value.search.status)
            assertFalse(viewModel.state.value.search.showingFilteredResults)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a same-page quote already in filtered results keeps scrolling within those results (#1447)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val results = fakeTopic(
            1, 1, posts = listOf(fakePost(777)), searchForm = form.copy(firstnum = null, currentNum = 500),
        )
        val repository = searchableRepo(form)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = results),
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            val search = viewModel.state.value.search
            viewModel.goToPost(targetPage = 1, numreponse = 777)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(777), landing)
            viewModel.onLandingApplied(landing)
            assertEquals(search, viewModel.state.value.search)
            assertEquals(results, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(1, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `#894 from-start submits an explicit 0 anchor, default anchors the current page`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val results = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results",
            searchForm = form.copy(firstnum = null, currentNum = null),
        )
        val searchRepo = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SearchFromStartChanged(true))
        viewModel.send(TopicIntent.SubmitSearch)

        assertEquals("« depuis le début » = explicit 0", 0, searchRepo.requests.last().anchor)

        viewModel.send(TopicIntent.SearchFromStartChanged(false))
        viewModel.send(TopicIntent.SubmitSearch)

        assertEquals("default anchors the current page", 999, searchRepo.requests.last().anchor)
    }

    @Test
    fun `#894 a fresh submit from a results page reuses the frozen session anchor`() = runTest {
        // The on-screen page is a transsearch RESPONSE (form without anchor) : a new fresh submit
        // must reuse the session anchor captured from the last REAL topic page, never fail and
        // never silently search the whole topic.
        val pageForm = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 777)
        val results = fakeTopic(
            page = 1,
            totalPages = 1,
            title = "results",
            searchForm = pageForm.copy(firstnum = null, currentNum = null),
        )
        val searchRepo = FakeTopicSearchRepository(result = results)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = pageForm)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("iwds"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(777, searchRepo.requests.last().anchor)

        // Second fresh submit FROM the rendered results page (its form has no firstnum).
        viewModel.send(TopicIntent.SearchWordChanged("autre"))
        viewModel.send(TopicIntent.SubmitSearch)

        assertEquals(2, searchRepo.requests.size)
        assertEquals("the session anchor survives the results render", 777, searchRepo.requests.last().anchor)
    }

    @Test
    fun `SubmitSearch does not POST when neither term nor author is set`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val searchRepo = FakeTopicSearchRepository(result = fakeTopic(1, 1))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 1, searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SubmitSearch)

        assertEquals(0, searchRepo.requests.size)
    }

    @Test
    fun `SubmitSearch failure keeps the current page and emits SearchFailed`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val searchRepo = FakeTopicSearchRepository(error = IllegalStateException("boom"))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                // A single flow: the failure path never switches to Mode.Loading and never reloads the
                // page — the page on screen is kept as-is, so observeTopicPage is collected only once.
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, title = "loaded", searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.OpenSearch)
            viewModel.send(TopicIntent.SearchWordChanged("x"))
            viewModel.send(TopicIntent.SubmitSearch)

            assertEquals(TopicEffect.SearchFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // The page the user was reading stays on screen (never stranded on Loading, never reloaded).
        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("loaded", loaded.topic.title)
        // #546 finding #4 — the search bar reflects the failure and stays open so the user can retry
        // or close it; the status settles on Error rather than back to Idle / Loading.
        assertEquals(TopicSearchStatus.Error, viewModel.state.value.search.status)
        assertTrue(
            "the search bar stays open after a failure so the user can retry",
            viewModel.state.value.search.isActive,
        )
    }

    @Test
    fun `a stale SubmitSearch reply never clobbers a more recent normal page (#546)`() = runTest {
        // #546 finding #1 (latest-wins) — a search POST is on the wire when the user pulls to refresh.
        // The refresh (a normal-load path) bumps the search generation, so when the slow transsearch
        // reply finally lands it must be DROPPED, never overwrite the freshly-refreshed page.
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val loaded = fakeTopic(page = 1, totalPages = 3, title = "loaded", searchForm = form)
        val refreshed = fakeTopic(page = 1, totalPages = 3, title = "refreshed", searchForm = form)
        // The (now stale) search result, would-be title if the guard were missing.
        val staleSearch = fakeTopic(page = 1, totalPages = 1, title = "stale-search", searchForm = form)
        val searchRepo = FakeTopicSearchRepository(result = staleSearch)
        val gate = CompletableDeferred<Unit>()
        searchRepo.gate = { gate.await() }
        // Non-cooperative wait: cancelling searchJob (the refresh taking over) must NOT cut the await,
        // so the fake truly DELIVERS staleSearch after the refresh. This is what forces the result
        // through the `generation` guard — with a cancellable await the reply would never be produced
        // and the test would stay green even if the guard were deleted.
        searchRepo.ignoreCancellation = true
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SubmitSearch) // suspends in the gate → search in flight
        assertEquals(TopicSearchStatus.Loading, viewModel.state.value.search.status)

        // A normal-load path takes over while the search is still on the wire.
        viewModel.send(TopicIntent.Refresh)
        assertEquals(
            "the refresh wins, not the stale search",
            "refreshed",
            (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title,
        )
        // Fix 1 — the takeover clears the dangling Loading spinner instead of leaving it stuck (the
        // search reply will be guarded out, so submitSearch never writes its own Done/Error status).
        assertEquals(
            "the dangling search spinner is cleared by the takeover, not left spinning",
            TopicSearchStatus.Idle,
            viewModel.state.value.search.status,
        )

        // Release the slow search reply: it IS produced (non-cancellable await) but the generation
        // moved on, so the guard discards it. Without `generation != searchGeneration` the line below
        // would clobber the refreshed page with "stale-search" and flip the status back to Done.
        gate.complete(Unit)
        val finalMode = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("the stale search reply must not clobber the refreshed page", "refreshed", finalMode.topic.title)
        // The stale reply must not rewrite the search status either (it stays at the takeover's Idle,
        // never re-flipped to Done by the dropped reply).
        assertEquals(
            "the dropped stale reply must not rewrite the search status",
            TopicSearchStatus.Idle,
            viewModel.state.value.search.status,
        )
    }

    // ──────────────────────────────────────────────────────────────────────
    // Chantier B (#546) — non-filtered result navigation (next / previous)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `fresh non-filtered search scrolls to the first match and marks Done (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        // The transsearch reply: full page anchored on match 100 (currentNum=100), 100 present.
        val resultForm = form.copy(currentNum = 100)
        val resultTopic = fakeTopic(
            page = 1, totalPages = 1, title = "match-1",
            posts = listOf(fakePost(100), fakePost(200)), searchForm = resultForm,
        )
        val searchRepo = FakeTopicSearchRepository(result = resultTopic)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.OpenSearch)
            viewModel.send(TopicIntent.SearchWordChanged("x"))
            viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))
            viewModel.send(TopicIntent.SubmitSearch)

            assertEquals(TopicEffect.ScrollToPost(100), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        val request = searchRepo.requests.single()
        assertEquals(false, request.isStep)
        assertEquals(null, request.currentNum)
        assertEquals(TopicSearchStatus.Done, viewModel.state.value.search.status)
        assertEquals(false, viewModel.state.value.search.canGoPreviousResult)
        assertEquals(true, viewModel.state.value.search.canGoNextResult)
    }

    @Test
    fun `NextResult steps the cursor forward without firstnum and scrolls to the new match (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 7)
        val first = fakeTopic(1, 1, posts = listOf(fakePost(100)), searchForm = form.copy(currentNum = 100))
        val second = fakeTopic(1, 1, posts = listOf(fakePost(200)), searchForm = form.copy(currentNum = 200))
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = { req -> if (req.isStep) second else first }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToPost(100), awaitItem()) // fresh first match
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.ScrollToPost(200), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        val step = searchRepo.requests.last()
        assertEquals(true, step.isStep)
        assertEquals("100", step.currentNum)
        assertEquals(true, viewModel.state.value.search.canGoPreviousResult)
        assertEquals(true, viewModel.state.value.search.canGoNextResult)
    }

    @Test
    fun `NextResult past the last match keeps the page and signals the end (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 7)
        val first = fakeTopic(
            1, 1, title = "match-1", posts = listOf(fakePost(100)), searchForm = form.copy(currentNum = 100),
        )
        // The end sentinel: currentNum points at a post NOT present on the returned page.
        val sentinel = fakeTopic(
            1, 1, title = "sentinel", posts = listOf(fakePost(100)), searchForm = form.copy(currentNum = 999),
        )
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = { req -> if (req.isStep) sentinel else first }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToPost(100), awaitItem()) // fresh first match
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.SearchResultsEnd, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // The current match's page stays on screen (the sentinel page was NOT rendered).
        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("match-1", loaded.topic.title)
        assertEquals(false, viewModel.state.value.search.canGoNextResult)
    }

    @Test
    fun `PrevResult replays the cursor history and scrolls back to the earlier match (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 7)
        val first = fakeTopic(1, 1, posts = listOf(fakePost(100)), searchForm = form.copy(currentNum = 100))
        val second = fakeTopic(1, 1, posts = listOf(fakePost(200)), searchForm = form.copy(currentNum = 200))
        val searchRepo = FakeTopicSearchRepository()
        // Fresh and the prev-replay (back to index 0) are fresh requests → first; step → second.
        searchRepo.responder = { req -> if (req.isStep) second else first }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToPost(100), awaitItem()) // fresh first match (index 0)
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.ScrollToPost(200), awaitItem()) // now on match 200 (index 1)
            viewModel.send(TopicIntent.PrevResult)
            assertEquals(TopicEffect.ScrollToPost(100), awaitItem()) // back to match 100
            cancelAndIgnoreRemainingEvents()
        }
        // Going back to the first match: the replay re-issues a FRESH request (index 0).
        assertEquals(false, searchRepo.requests.last().isStep)
        assertEquals(false, viewModel.state.value.search.canGoPreviousResult)
    }

    @Test
    fun `a fresh search with no match settles on NoResults, not Error (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val searchRepo = FakeTopicSearchRepository(error = NoTopicSearchResultsException())
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(1, 3, title = "loaded", searchForm = form)) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.OpenSearch)
            viewModel.send(TopicIntent.SearchWordChanged("topic"))
            viewModel.send(TopicIntent.SubmitSearch)
            // No-result is NOT a failure: no SearchFailed effect is emitted.
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(TopicSearchStatus.NoResults, viewModel.state.value.search.status)
        // The page the user was reading stays on screen.
        assertEquals("loaded", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
        assertEquals(true, viewModel.state.value.search.isActive)
    }

    @Test
    fun `NextResult after stepping back re-walks history without corrupting it (#546)`() = runTest {
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 7)
        val m100 = fakeTopic(1, 1, posts = listOf(fakePost(100)), searchForm = form.copy(currentNum = 100))
        val m200 = fakeTopic(1, 1, posts = listOf(fakePost(200)), searchForm = form.copy(currentNum = 200))
        val m300 = fakeTopic(1, 1, posts = listOf(fakePost(300)), searchForm = form.copy(currentNum = 300))
        val searchRepo = FakeTopicSearchRepository()
        // Fresh → 100 ; STEP advances by the cursor sent (100→200, 200→300). A « previous » replay is
        // a step from the predecessor, so it also resolves through this map.
        searchRepo.responder = { req ->
            when {
                !req.isStep -> m100
                req.currentNum == "100" -> m200
                req.currentNum == "200" -> m300
                else -> error("unexpected step from ${req.currentNum}")
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = searchableRepo(form),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )

        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))

        viewModel.effects.test {
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToPost(100), awaitItem())
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.ScrollToPost(200), awaitItem())
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.ScrollToPost(300), awaitItem())
            // Step back to 200, then forward again: history must stay [100,200,300], so the next
            // forward lands on 300 and a further « previous » walks back to 200 — NOT a corrupted
            // [100,200,300,200] that would send « previous » back to 300 (Codex review).
            viewModel.send(TopicIntent.PrevResult)
            assertEquals(TopicEffect.ScrollToPost(200), awaitItem())
            viewModel.send(TopicIntent.NextResult)
            assertEquals(TopicEffect.ScrollToPost(300), awaitItem())
            viewModel.send(TopicIntent.PrevResult)
            assertEquals(TopicEffect.ScrollToPost(200), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Chantier B (#546) — a topic repo that loads a 5-page topic carrying [form] (keeps lines short). */
    // ──────────────────────────────────────────────────────────────────────
    // #809 — long-press flag removal from the topic top bar
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `requestRemoveTopicFlag resolves then moves to Confirming when a flag is found (#809)`() = runTest {
        val flag = fakeFlag()
        // Gate the lookup so the Resolving frame is observable (an instant findFlag would be conflated
        // by the StateFlow before the collector reads it).
        val gate = CompletableDeferred<Unit>()
        val flagRepo = FakeFlagRepository(flagToFind = flag).apply { findFlagGate = gate }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.removeTopicFlagState.test {
            assertEquals(RemoveTopicFlagState.Idle, awaitItem())
            viewModel.send(TopicIntent.RequestRemoveTopicFlag)
            assertEquals(RemoveTopicFlagState.Resolving, awaitItem())
            gate.complete(Unit)
            val confirming = awaitItem() as RemoveTopicFlagState.Confirming
            assertEquals(flag, confirming.flag)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, flagRepo.findFlagCalls)
    }

    @Test
    fun `requestRemoveTopicFlag emits NotFound and returns to Idle when no flag is found (#809)`() = runTest {
        val flagRepo = FakeFlagRepository(flagToFind = null)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)

        viewModel.effects.test {
            assertEquals(TopicEffect.TopicFlagNotFound, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
        assertTrue(
            "a NotFound resolution must never reach the confirmation dialog",
            viewModel.removeTopicFlagState.value !is RemoveTopicFlagState.Confirming,
        )
    }

    @Test
    fun `requestRemoveTopicFlag folds a resolve failure into NotFound and returns to Idle (#809)`() = runTest {
        // Gate Codex #809 — a findFlag that dies mid-resolve (cancelled in-flight fetch after an
        // account switch, runtime failure) must not wedge the state in Resolving with no event :
        // it folds to NotFound and the long-press stays usable.
        val flagRepo = FakeFlagRepository(flagToFind = fakeFlag()).apply {
            findFlagError = RuntimeException("resolve died")
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)

        viewModel.effects.test {
            assertEquals(TopicEffect.TopicFlagUnavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)

        // The guard is released : a next long-press resolves again instead of being wedged.
        flagRepo.findFlagError = null
        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        assertTrue(
            "after a failed resolve, a retry must reach Confirming",
            viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Confirming,
        )
    }

    @Test
    fun `detached removal keeps the account that confirmed the dialog`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("Alice"))
        val flags = FakeFlagRepository(flagToFind = fakeFlag())
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = auth,
            flagRepository = flags,
            externalScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
        )

        viewModel.requestRemoveTopicFlag()
        viewModel.confirmRemoveTopicFlag()
        assertTrue(viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Removing)
        auth.emit(AuthState.Authenticated("Bob"))
        advanceUntilIdle()

        assertEquals("alice", flags.lastRemoveAccount)
        assertEquals(0, flags.removeFlagCalls)
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
    }

    @Test
    fun `requestRemoveTopicFlag ignores a second press while Resolving (#809)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val flagRepo = FakeFlagRepository(flagToFind = fakeFlag()).apply { findFlagGate = gate }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag) // → Resolving, awaiting the gate
        viewModel.send(TopicIntent.RequestRemoveTopicFlag) // ignored while Resolving

        assertEquals(RemoveTopicFlagState.Resolving, viewModel.removeTopicFlagState.value)
        assertEquals("the second long-press must not launch a duplicate lookup", 1, flagRepo.findFlagCalls)
        gate.complete(Unit)
    }

    @Test
    fun `requestRemoveTopicFlag ignores a press while a removal is in flight (#809)`() = runTest {
        val removeGate = CompletableDeferred<Unit>()
        val flagRepo = FakeFlagRepository(flagToFind = fakeFlag()).apply { removeFlagGate = removeGate }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag) // resolves instantly → Confirming
        viewModel.confirmRemoveTopicFlag() // → Removing, awaiting the removal gate
        assertTrue(viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Removing)

        viewModel.send(TopicIntent.RequestRemoveTopicFlag) // ignored while Removing

        assertEquals("no re-resolution while a removal is in flight", 1, flagRepo.findFlagCalls)
        assertTrue(viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Removing)
        removeGate.complete(Unit)
    }

    @Test
    fun `confirmRemoveTopicFlag success emits Success and resets to Idle (#809)`() = runTest {
        val flag = fakeFlag(title = "Redface 2")
        val flagRepo = FakeFlagRepository(flagToFind = flag, removeResult = Result.success(Unit))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        assertTrue(viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Confirming)
        viewModel.confirmRemoveTopicFlag()

        viewModel.effects.test {
            assertEquals(TopicEffect.TopicFlagRemoved, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
        assertEquals(1, flagRepo.removeFlagCalls)
        assertEquals(flag, flagRepo.lastRemovedFlag)
    }

    @Test
    fun `confirmRemoveTopicFlag failure emits Failure and resets to Idle (#809)`() = runTest {
        val flag = fakeFlag(title = "Redface 2")
        val flagRepo = FakeFlagRepository(
            flagToFind = flag,
            removeResult = Result.failure(IllegalStateException("delflag refused")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        viewModel.confirmRemoveTopicFlag()

        viewModel.effects.test {
            assertEquals(TopicEffect.TopicFlagRemovalFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // The Removing lock is always released in the finally block (#603 fork 5 lesson).
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
    }

    @Test
    fun `confirmRemoveTopicFlag folds a raw removeFlag throw into RemovalFailed (#809)`() = runTest {
        // Review #809 — removeFlag CAN throw outside its Result (evictFlagFromCaches runs in
        // `.onSuccess`, past the internal runCatching) : the user still gets the failure toast
        // and the Removing lock is released, instead of an app crash with no feedback.
        val flagRepo = FakeFlagRepository(flagToFind = fakeFlag()).apply {
            removeFlagError = IllegalStateException("evict blew up")
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        viewModel.confirmRemoveTopicFlag()

        viewModel.effects.test {
            assertEquals(TopicEffect.TopicFlagRemovalFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
    }

    @Test
    fun `cancelRemoveTopicFlag dismisses the confirmation without removing (#809)`() = runTest {
        val flagRepo = FakeFlagRepository(flagToFind = fakeFlag())
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        assertTrue(viewModel.removeTopicFlagState.value is RemoveTopicFlagState.Confirming)
        viewModel.cancelRemoveTopicFlag()

        assertEquals(RemoveTopicFlagState.Idle, viewModel.removeTopicFlagState.value)
        assertEquals("cancelling must never call delflag", 0, flagRepo.removeFlagCalls)
    }

    // ─── close poll (#1201) ───────────────────────────────────────────────

    @Test
    fun `CloseTopicPoll with native capability moves to Confirming on page 2 (#1206)`() = runTest {
        val form = fakePollVoteForm()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(2, 2, poll = fakeClosablePoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.CloseTopicPoll)

        assertEquals(ClosePollState.Confirming, viewModel.closePollState.value)
    }

    @Test
    fun `CloseTopicPoll is a no-op on an open poll without native capability (#1204)`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(2, 2, poll = fakePollResults()))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.CloseTopicPoll)

        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
    }

    @Test
    fun `CloseTopicPoll is a no-op on an already-closed poll (#1201)`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakePollResults().copy(closed = true)))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.CloseTopicPoll)

        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
    }

    @Test
    fun `logout and account switch revoke poll close capability and dismiss confirmation (#1204)`() = runTest {
        listOf(AuthState.Anonymous, AuthState.Authenticated("bob")).forEach { nextAuth ->
            val form = fakePollVoteForm()
            val auth = FakeAuthRepository(AuthState.Authenticated("alice"))
            val viewModel = topicViewModel(
                request = topicRequest(page = 1),
                topicRepository = FakeTopicRepository(
                    listOf(flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form))),
                ),
                authRepository = auth,
            )
            viewModel.send(TopicIntent.CloseTopicPoll)
            assertEquals(ClosePollState.Confirming, viewModel.closePollState.value)

            auth.emit(nextAuth)
            runCurrent()

            val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
            assertEquals(false, loaded.topic.poll?.canClose)
            assertEquals(null, loaded.topic.pollVoteForm)
            assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        }
    }

    @Test
    fun `confirmClosePoll fails closed when native capability disappears (#1204)`() = runTest {
        val form = fakePollVoteForm()
        val emissions = MutableSharedFlow<Topic>(replay = 1).apply {
            tryEmit(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form))
        }
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeStreamingTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        assertEquals(ClosePollState.Confirming, viewModel.closePollState.value)

        emissions.emit(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))
        runCurrent()
        viewModel.confirmClosePoll()

        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        assertTrue("revoked native capability must block close_sondage", pollRepository.closeCalls.isEmpty())
    }

    @Test
    fun `confirmClosePoll closes then refreshes to the closed poll and emits PollClosed (#1201)`() =
        runTest {
            val form = fakePollVoteForm()
            val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success)
            val topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form)),
                ),
                refreshTopicsToReturn = listOf(fakeTopic(1, 1, poll = fakePollResults().copy(closed = true))),
            )
            val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            val viewModel = topicViewModel(
                request = topicRequest(page = 1),
                topicRepository = topicRepository,
                authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
                pollVoteRepository = pollRepository,
                externalScope = appScope,
            )

            viewModel.send(TopicIntent.CloseTopicPoll)
            assertEquals(ClosePollState.Confirming, viewModel.closePollState.value)
            viewModel.confirmClosePoll()

            viewModel.effects.test {
                assertEquals(TopicEffect.PollClosed, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            advanceUntilIdle()

            assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
            assertEquals(listOf(SAMPLE_CAT to SAMPLE_POST), pollRepository.closeCalls)
            assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 1)), topicRepository.refreshCalls)
            val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
            assertTrue("the refresh must surface the server-closed poll", loaded.topic.poll?.closed == true)
        }

    @Test
    fun `successful close stays locally terminal when refresh fails and cannot repeat (#1204)`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success)
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form)),
            ),
            refreshErrorToThrow = IOException("closed results offline"),
        )
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()
        advanceUntilIdle()

        val poll = (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.poll
        assertTrue("a confirmed close must be reflected locally", poll?.closed == true)
        assertFalse("a confirmed close must revoke the close capability", poll?.canClose == true)
        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()
        advanceUntilIdle()
        assertEquals("the irreversible close must never be repeated", 1, pollRepository.closeCalls.size)
    }

    @Test
    fun `successful close keeps retained page snapshots terminal (#1204 slash #1206)`() = runTest {
        val form = fakePollVoteForm()
        val pageOneReloadGate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success)
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 2, poll = fakeClosablePoll(form), pollVoteForm = form)),
                flowOf(fakeTopic(2, 2, poll = fakeClosablePoll(form), pollVoteForm = form)),
                flow {
                    pageOneReloadGate.await()
                    emit(fakeTopic(1, 2, poll = fakePollResults().copy(closed = true)))
                },
            ),
            refreshErrorToThrow = IOException("closed results offline"),
        )
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.switchToPage(2)
        advanceUntilIdle()

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()
        advanceUntilIdle()
        viewModel.switchToPage(1)
        runCurrent()

        val snapshotMode = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals("the retained page snapshot must activate before its reload", 1, snapshotMode.topic.page)
        assertFalse("the retained page must not be the departed provisional page", snapshotMode.provisional)
        val snapshotPoll = snapshotMode.topic.poll
        assertTrue("the retained page must expose the locally-closed poll", snapshotPoll?.closed == true)
        assertFalse("the retained page must not restore the close action", snapshotPoll?.canClose == true)

        pageOneReloadGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `confirmClosePoll failure emits PollCloseFailed and does not refresh (#1201)`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Failure)
        val topicRepository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form))),
        )
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()

        viewModel.effects.test {
            assertEquals(TopicEffect.PollCloseFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        advanceUntilIdle()
        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        assertTrue("a failed close must never refresh the page", topicRepository.refreshCalls.isEmpty())
    }

    @Test
    fun `confirmClosePoll folds a transport error into PollCloseFailed (#1201)`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(closeError = IOException("offline"))
        val topicRepository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form))),
        )
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()

        viewModel.effects.test {
            assertEquals(TopicEffect.PollCloseFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        advanceUntilIdle()
        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        assertTrue(topicRepository.refreshCalls.isEmpty())
    }

    @Test
    fun `confirmClosePoll moves through Closing while the detached call is in flight (#1201)`() = runTest {
        val form = fakePollVoteForm()
        val closeGate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success).apply {
            this.closeGate = closeGate
        }
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form)),
            ),
            refreshTopicsToReturn = listOf(fakeTopic(1, 1, poll = fakePollResults().copy(closed = true))),
        )
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        viewModel.confirmClosePoll()
        runCurrent()

        assertEquals(ClosePollState.Closing, viewModel.closePollState.value)
        assertEquals(1, pollRepository.closeCalls.size)

        // A second tap while Closing must not launch a duplicate close.
        viewModel.send(TopicIntent.CloseTopicPoll)
        assertEquals(ClosePollState.Closing, viewModel.closePollState.value)
        assertEquals(1, pollRepository.closeCalls.size)

        closeGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        assertEquals(1, pollRepository.completedCloseCalls.size)
    }

    @Test
    fun `cancelClosePoll dismisses the confirmation without closing (#1201)`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(closeResult = PollCloseResult.Success)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeClosablePoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
        )

        viewModel.send(TopicIntent.CloseTopicPoll)
        assertEquals(ClosePollState.Confirming, viewModel.closePollState.value)
        viewModel.cancelClosePoll()

        assertEquals(ClosePollState.Idle, viewModel.closePollState.value)
        assertTrue("cancelling must never call close_sondage", pollRepository.closeCalls.isEmpty())
    }

    // ──────────────────────────────────────────────────────────────────────
    // #895 étape 4 — in-ViewModel page engine (switch / LRU / anchors / landing
    // priorities / submit result / consumable entry intentions). Unbranched in
    // production until the navigation switch-over PR : these tests ARE its harness.
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `switchToPage without a snapshot holds the departed page then loads the target (#895 slash #910)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                flow { emit(fakeTopic(3, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            viewModel.effects.test {
                viewModel.switchToPage(3)
                assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            val emitted = cancelAndConsumeRemainingEvents()
                .mapNotNull { (it as? app.cash.turbine.Event.Item)?.value }
            assertTrue(
                "an unvisited page bridges with the departed page held provisional (#910) — " +
                    "a snapshot hit would swap Loaded(non-provisional) directly",
                emitted.any { (it.mode as? TopicUiState.Mode.Loaded)?.provisional == true },
            )
        }
        assertEquals(3, viewModel.state.value.request.page)
        assertEquals(3, (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.page)
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 3)),
            repository.calls,
        )
    }

    @Test
    fun `a revisit activates the LRU snapshot with no Loading and lands on the saved anchor (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, title = "first-visit")) },
                flow { emit(fakeTopic(3, 5)) },
                // The revisit's in-place refresh settles with fresher content.
                flow { emit(fakeTopic(2, 5, title = "refreshed")) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        val departure = TopicScrollAnchor(index = 12, offset = 34)

        viewModel.effects.test {
            viewModel.switchToPage(3, departureAnchor = departure)
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            viewModel.state.test {
                assertMode<TopicUiState.Mode.Loaded>(awaitItem())
                viewModel.switchToPage(2)
                val emitted = cancelAndConsumeRemainingEvents()
                    .mapNotNull { (it as? app.cash.turbine.Event.Item)?.value }
                assertTrue(
                    "the revisit must never pass through Loading",
                    emitted.none { it.mode is TopicUiState.Mode.Loading },
                )
            }
            assertEquals(TopicEffect.ScrollToAnchor(departure, 2), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // The snapshot bridged the switch, then the cache-aside refresh settled in place.
        assertEquals("refreshed", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
        assertEquals(2, viewModel.state.value.request.page)
    }

    @Test
    fun `a remounted flag landing persists the current anchor before a page round trip (#1300)`() = runTest {
        val target = 220
        val successor = 225
        val entryAnchor = TopicScrollAnchor(index = 2, offset = 8)
        val currentAnchor = TopicScrollAnchor(index = 14, offset = 31)
        val repository = FakeTopicRepository(emptyList())
        repository.observeResponder = { page, _ ->
            val topic = fakeTopic(page, 3, posts = listOf(fakePost(successor)))
            flowOf(TopicPageEmission(topic, provisional = false, fromNetwork = true))
        }
        val viewModel = topicViewModel(
            request = flagResumeRequest(page = 2, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            val entryLanding = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(successor), entryLanding)
            val firstComposition = TopicListAlignment().apply { onLandingApplied(page = 2) }
            viewModel.onLandingApplied(entryLanding)
            if (firstComposition.shouldPersist(canonicalPage = 2, isLoaded = true)) {
                viewModel.reportPageAnchor(entryAnchor)
            }

            // #1300 — the screen is mounted again with the SAME ViewModel and LazyListState.
            // The one-shot ScrollToPost is gone, so only the acknowledged landing can reopen the
            // real alignment gate and let the swipe capture the coordinates visible right now.
            val remountedComposition = TopicListAlignment().apply {
                synchronizeLanding(
                    landing = viewModel.state.value.landing,
                    canonicalPage = 2,
                    isLoaded = true,
                )
            }
            val departure = currentAnchor.takeIf {
                remountedComposition.shouldPersist(canonicalPage = 2, isLoaded = true)
            }
            assertEquals(currentAnchor, departure)

            viewModel.switchToPage(3, departureAnchor = departure)
            val nextLanding = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(3), nextLanding)
            viewModel.onLandingApplied(nextLanding)

            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToAnchor(currentAnchor, 2), awaitItem())
            assertNull(viewModel.state.value.entryReadMarker)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an unacknowledged landing is redelivered to the next collector (#1300)`() = runTest {
        val target = 220
        val successor = 225
        val viewModel = topicViewModel(
            request = flagResumeRequest(page = 2, scrollTo = target),
            topicRepository = FakeTopicRepository(emptyList()).apply {
                observeResponder = { _, _ ->
                    val page = fakeTopic(2, 3, posts = listOf(fakePost(successor)))
                    flowOf(TopicPageEmission(page, false, fromNetwork = true))
                }
            },
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        lateinit var interruptedLanding: TopicEffect

        viewModel.effects.test {
            interruptedLanding = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(successor), interruptedLanding)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Pending)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.effects.test {
            val redeliveredLanding = awaitItem()
            assertSame(interruptedLanding, redeliveredLanding)
            viewModel.onLandingApplied(redeliveredLanding)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `returning to the entry page invalidates an unacknowledged resume effect`() = runTest {
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                val loaded = fakeTopic(page, 3, posts = listOf(fakePost(60)))
                flowOf(TopicPageEmission(loaded, provisional = false, fromNetwork = true))
            }
        }
        val model = topicViewModel(
            flagResumeRequest(2, 55), repository, FakeAuthRepository(AuthState.Anonymous),
        )

        model.effects.test {
            val interrupted = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(60), interrupted)
            model.switchToPage(3)
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            model.switchToPage(2)
            assertEquals(TopicEffect.ScrollToEndOfPage(2), awaitItem())
            assertFalse(model.ownsLanding(interrupted))
            assertNull(model.state.value.entryReadMarker)
            expectNoEvents()
        }
    }

    @Test
    fun `the snapshot map is an LRU bounded to 5 terminal pages (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = buildList {
                add(flow { emit(fakeTopic(1, 9)) })
                (2..6).forEach { page -> add(flow { emit(fakeTopic(page, 9)) }) }
                // Page 1 was evicted (6 terminal pages > 5) : the return re-loads it.
                add(flow { emit(fakeTopic(1, 9)) })
            },
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        (2..6).forEach { viewModel.switchToPage(it) }

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            viewModel.switchToPage(1)
            val emitted = cancelAndConsumeRemainingEvents()
                .mapNotNull { (it as? app.cash.turbine.Event.Item)?.value }
            assertTrue(
                "page 1 was evicted from the LRU : the return is a COLD switch (provisional hold, " +
                    "#910) — a surviving snapshot would swap Loaded(non-provisional) atomically",
                emitted.any { (it.mode as? TopicUiState.Mode.Loaded)?.provisional == true },
            )
        }
        assertEquals(7, repository.calls.size)
    }

    @Test
    fun `a rapid A to B to C switch applies nothing from the abandoned target (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                // Page 3's load hangs — the user switches again before it lands.
                flow { kotlinx.coroutines.awaitCancellation() },
                flow { emit(fakeTopic(4, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.switchToPage(3)
        viewModel.switchToPage(4)

        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("the abandoned page 3 must never land", 4, loaded.topic.page)
        assertEquals(4, viewModel.state.value.request.page)
    }

    @Test
    fun `a blacklist change while a page is memorized re-filters at reactivation (#895)`() = runTest {
        val blockedPost = fakePost(numreponse = 501, author = "troll")
        val blacklist = FakeBlacklistRepository()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, posts = listOf(blockedPost, fakePost(502)))) },
                flow { emit(fakeTopic(3, 5)) },
                flow { kotlinx.coroutines.awaitCancellation() },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            blacklistRepository = blacklist,
        )
        viewModel.switchToPage(3)
        // Blocked while page 2 lives only as a memory snapshot.
        blacklist.block("troll")

        viewModel.switchToPage(2)

        // The snapshot activation (the refresh is held in flight) already hides the blocked post :
        // the raw Topic was stored, the filter is recomputed through loadedMode (cadrage F2).
        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals(2, loaded.topic.page)
        assertEquals(setOf(501), loaded.hiddenNumreponses)
    }

    @Test
    fun `tail growth offers a destination without claiming the published page`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6, posts = listOf(fakePost(640)))),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 640, listOf(640))
        runCurrent()
        val ack = viewModel.submitAcknowledgements.feedback.value!!
        assertEquals(TopicAcknowledgement.Kind.Published, ack.kind)
        assertEquals(6, ack.lastPage)
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(listOf(2), repository.refreshCalls.map { it.third })
    }

    @Test
    fun `slow quote on page two offers the fresh tail once without navigating`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6, posts = listOf(fakePost(640)))),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 640, listOf(640))
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val id = requireNotNull(viewModel.submitAcknowledgements.feedback.value).id
        viewModel.submitAcknowledgements.presented(id, 4_000)
        gate.complete(Unit)
        runCurrent()
        assertEquals(6, viewModel.submitAcknowledgements.feedback.value?.lastPage)
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(listOf(2), repository.refreshCalls.map { it.third })
        viewModel.submitAcknowledgements.presented(id, 10_000)
        assertEquals(6, viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        assertNull(viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        destroyViewModel(viewModel)
    }

    @Test
    fun `slow full editor quote creating a page offers it once despite duplicate handoff`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 2))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 3, posts = listOf(fakePost(640)))),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        val result = TopicSubmitResult(42, 2, 640, listOf(640), account = "xaat")
        viewModel.applySubmitResult(result)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val id = requireNotNull(viewModel.submitAcknowledgements.feedback.value).id
        viewModel.submitAcknowledgements.presented(id, 4_000)
        gate.complete(Unit)
        runCurrent()
        viewModel.applySubmitResult(result)
        assertEquals(3, viewModel.submitAcknowledgements.feedback.value?.lastPage)
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(listOf(2), repository.refreshCalls.map { it.third })
        viewModel.submitAcknowledgements.presented(id, 10_000)
        assertEquals(3, viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        assertNull(viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        destroyViewModel(viewModel)
    }

    @Test
    fun `slow plain reply from an older page offers the fresh tail without navigating`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6)),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, null)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val id = requireNotNull(viewModel.submitAcknowledgements.feedback.value).id
        viewModel.submitAcknowledgements.presented(id, 4_000)
        gate.complete(Unit)
        runCurrent()
        assertEquals(6, viewModel.submitAcknowledgements.feedback.value?.lastPage)
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(listOf(2), repository.refreshCalls.map { it.third })
        viewModel.submitAcknowledgements.presented(id, 10_000)
        assertEquals(6, viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        assertNull(viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        destroyViewModel(viewModel)
    }

    @Test
    fun `late failed quote refresh warns without offering the cached tail`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 6)), flowOf(fakeTopic(2, 6))),
            refreshErrorToThrow = IOException("offline"),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 640, listOf(640))
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val id = requireNotNull(viewModel.submitAcknowledgements.feedback.value).id
        viewModel.submitAcknowledgements.presented(id, 4_000)
        gate.complete(Unit)
        runCurrent()
        val warning = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(TopicAcknowledgement.Kind.RefreshWarning, warning.kind)
        assertNull(warning.lastPage)
        assertNull(viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
        destroyViewModel(viewModel)
    }

    @Test
    fun `slow plain reply from an older page offers the known tail with its single acknowledgement`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6)),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, null)
        assertNull("the one-second bound still gates it", viewModel.submitAcknowledgements.feedback.value)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val confirmation = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(TopicAcknowledgement.Kind.Published, confirmation.kind)
        assertEquals(5, confirmation.lastPage)
        assertEquals(0, confirmation.revision)
        viewModel.submitAcknowledgements.presented(confirmation.id, 10_000, confirmation.revision)
        val presented = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        gate.complete(Unit)
        runCurrent()
        // Same id, same revision, same expiry: nothing for the host to present a second time.
        assertEquals(presented.copy(lastPage = 6), viewModel.submitAcknowledgements.feedback.value)
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(listOf(2), repository.refreshCalls.map { it.third })
        assertEquals(6, viewModel.submitAcknowledgements.takeOffer(confirmation.id, "xaat", confirmation.revision))
        destroyViewModel(viewModel)
    }

    @Test
    fun `late shrinking pager withdraws the predicted offer without navigating`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 2)),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.effects.test {
            viewModel.applySubmitResult(2, null)
            advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
            runCurrent()
            val offer = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
            assertEquals(5, offer.lastPage)
            viewModel.submitAcknowledgements.presented(offer.id, 10_000, offer.revision)
            gate.complete(Unit)
            runCurrent()
            assertNull(viewModel.submitAcknowledgements.feedback.value)
            assertNull(viewModel.submitAcknowledgements.takeOffer(offer.id, "xaat", offer.revision))
            assertEquals(2, viewModel.state.value.request.page)
            assertEquals(listOf(1, 2), viewModel.state.value.availablePages)
            assertEquals(listOf(2), repository.refreshCalls.map { it.third })
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        destroyViewModel(viewModel)
    }

    @Test
    fun `quote from transsearch results neither predicts nor gains an offer after search takeover`() = runTest {
        repeat(2) { filtered ->
            val gate = CompletableDeferred<Unit>()
            val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
            val results = fakeTopic(
                1, 1, posts = listOf(fakePost(640)), searchForm = form.copy(firstnum = null, currentNum = 640),
            )
            val repository = FakeTopicRepository(
                flowsToReturn = listOf(flowOf(fakeTopic(1, 5, searchForm = form))),
                refreshTopicsToReturn = listOf(fakeTopic(1, 6, posts = listOf(fakePost(640)), searchForm = form)),
            ).apply { refreshHook = { _, _, _ -> gate.await() } }
            val viewModel = topicViewModel(
                request = topicRequest(1), topicRepository = repository,
                authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
                topicSearchRepository = FakeTopicSearchRepository(result = results),
            )
            viewModel.effects.test {
                viewModel.send(TopicIntent.OpenSearch)
                viewModel.send(TopicIntent.SearchWordChanged("iwds"))
                viewModel.send(TopicIntent.SearchOnlyMatchesChanged(filtered == 1))
                viewModel.send(TopicIntent.SubmitSearch)
                assertEquals(
                    if (filtered == 1) TopicEffect.ScrollToTopOfResults else TopicEffect.ScrollToPost(640),
                    awaitItem(),
                )
                assertEquals((1..5).toList(), viewModel.state.value.availablePages)
                viewModel.applySubmitResult(1, 640, listOf(640))
                advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
                runCurrent()
                val confirmation = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
                assertNull("search results must not predict the canonical tail", confirmation.lastPage)
                assertFalse(viewModel.state.value.search.showingFilteredResults)
                viewModel.submitAcknowledgements.presented(confirmation.id, 4_000, confirmation.revision)
                gate.complete(Unit)
                runCurrent()
                assertEquals(TopicEffect.ScrollToPost(640), awaitItem())
                assertNull(
                    "the frozen plan must also exclude late enrichment",
                    viewModel.submitAcknowledgements.feedback.value,
                )
                assertNull(viewModel.submitAcknowledgements.takeOffer(confirmation.id, "xaat"))
                assertEquals(1, viewModel.state.value.request.page)
                assertEquals(listOf(1), repository.refreshCalls.map { it.third })
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
            destroyViewModel(viewModel)
        }
    }

    @Test
    fun `quote from an unfiltered transsearch page kept by an empty search never gets the canonical tail`() = runTest {
        // Astra r2 (A): an empty fresh search clears cursor history, keeping the displayed transsearch page.
        // The filter stays false because both searches explicitly run without filtering.
        repeat(2) { pass ->
            val refreshedBeforeBound = pass == 1
            val gate = CompletableDeferred<Unit>()
            val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
            val results = fakeTopic(
                1, 1, title = "results", posts = listOf(fakePost(640)),
                searchForm = form.copy(firstnum = null, currentNum = 640),
            )
            val repository = FakeTopicRepository(
                flowsToReturn = listOf(flowOf(fakeTopic(1, 5, searchForm = form))),
                refreshTopicsToReturn = listOf(fakeTopic(1, 6, posts = listOf(fakePost(640)), searchForm = form)),
            ).apply { refreshHook = { _, _, _ -> gate.await() } }
            val searchRepo = FakeTopicSearchRepository()
            searchRepo.responder = {
                if (searchRepo.requests.size == 1) results else throw NoTopicSearchResultsException()
            }
            val viewModel = topicViewModel(
                request = topicRequest(1), topicRepository = repository,
                authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
                topicSearchRepository = searchRepo,
            )
            viewModel.effects.test {
                viewModel.send(TopicIntent.OpenSearch)
                viewModel.send(TopicIntent.SearchWordChanged("iwds"))
                viewModel.send(TopicIntent.SearchOnlyMatchesChanged(false))
                viewModel.send(TopicIntent.SubmitSearch)
                assertEquals(TopicEffect.ScrollToPost(640), awaitItem())
                assertTrue(viewModel.state.value.search.canGoNextResult)
                viewModel.send(TopicIntent.SearchWordChanged("nothing"))
                viewModel.send(TopicIntent.SubmitSearch)
                runCurrent()
                val search = viewModel.state.value.search
                assertEquals(2, searchRepo.requests.size)
                assertEquals(TopicSearchStatus.NoResults, search.status)
                assertFalse(search.onlyMatches)
                assertFalse(search.showingFilteredResults)
                assertFalse(search.canGoPreviousResult)
                assertFalse(search.canGoNextResult)
                val displayed = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
                assertEquals("results", displayed.topic.title)
                assertTrue("the displayed page keeps its transsearch provenance", displayed.fromSearch)
                assertEquals((1..5).toList(), viewModel.state.value.availablePages)

                if (refreshedBeforeBound) gate.complete(Unit)
                viewModel.applySubmitResult(1, 640, listOf(640))
                runCurrent()
                advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
                runCurrent()
                val confirmation = viewModel.submitAcknowledgements.feedback.value
                assertNull("a kept transsearch page must not predict the canonical tail", confirmation?.lastPage)
                if (!refreshedBeforeBound) {
                    val shown = requireNotNull(confirmation)
                    viewModel.submitAcknowledgements.presented(shown.id, 4_000, shown.revision)
                    gate.complete(Unit)
                    runCurrent()
                    assertNull(
                        "the frozen plan must also exclude late enrichment",
                        viewModel.submitAcknowledgements.feedback.value?.lastPage,
                    )
                    assertNull(viewModel.submitAcknowledgements.takeOffer(shown.id, "xaat"))
                }
                assertFalse(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).fromSearch)
                assertEquals(1, viewModel.state.value.request.page)
                assertEquals(listOf(1), repository.refreshCalls.map { it.third })
                cancelAndIgnoreRemainingEvents()
            }
            destroyViewModel(viewModel)
        }
    }

    @Test
    fun `back on a canonical page after two transsearch results the prediction is allowed again`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 999)
        val canonical = fakeTopic(1, 5, title = "canonical", posts = listOf(fakePost(640)), searchForm = form)
        val repository = FakeTopicRepository(
            flowsToReturn = emptyList(),
            refreshTopicsToReturn = listOf(fakeTopic(1, 6, posts = listOf(fakePost(640)), searchForm = form)),
        ).apply {
            observeResponder = { _, _ -> flowOf(TopicPageEmission(canonical, provisional = false)) }
            refreshHook = { _, _, _ -> gate.await() }
        }
        val searchRepo = FakeTopicSearchRepository()
        searchRepo.responder = {
            val hit = if (searchRepo.requests.size == 1) 640 else 700
            fakeTopic(
                1, 1, title = "results $hit", posts = listOf(fakePost(hit)),
                searchForm = form.copy(firstnum = null, currentNum = hit),
            )
        }
        val viewModel = topicViewModel(
            request = topicRequest(1), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = searchRepo,
        )
        viewModel.effects.test {
            viewModel.send(TopicIntent.OpenSearch)
            viewModel.send(TopicIntent.SearchWordChanged("iwds"))
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            viewModel.send(TopicIntent.SearchWordChanged("other"))
            viewModel.send(TopicIntent.SubmitSearch)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            val results = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals("results 700", results.topic.title)
            assertTrue(results.fromSearch)
            assertEquals(listOf(2), repository.prefetches.map { it.third })
            assertTrue(viewModel.state.value.cachedNeighbours.isEmpty())
            assertNull(viewModel.previewForPage(2))

            viewModel.send(TopicIntent.CloseSearch)
            runCurrent()
            val restored = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals("canonical", restored.topic.title)
            assertFalse("a canonical page replaced the transsearch one", restored.fromSearch)

            viewModel.applySubmitResult(1, 640, listOf(640))
            advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
            runCurrent()
            val confirmation = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
            assertEquals("the canonical pager predicts again", 5, confirmation.lastPage)
            gate.complete(Unit)
            runCurrent()
            cancelAndIgnoreRemainingEvents()
        }
        destroyViewModel(viewModel)
    }

    @Test
    fun `slow plain reply from the last page acknowledges once without any offer`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 2))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 2)),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, null)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val confirmation = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(TopicAcknowledgement.Kind.Published, confirmation.kind)
        assertNull(confirmation.lastPage)
        viewModel.submitAcknowledgements.presented(confirmation.id, 4_000, confirmation.revision)
        gate.complete(Unit)
        runCurrent()
        assertNull(viewModel.submitAcknowledgements.feedback.value)
        assertNull(viewModel.submitAcknowledgements.takeOffer(confirmation.id, "xaat"))
        destroyViewModel(viewModel)
    }

    @Test
    fun `a page only the slow refresh reveals replaces the short confirmation exactly once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 2))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 3, posts = listOf(fakePost(640)))),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 640, listOf(640))
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val confirmation = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertNull("nothing known at acceptance proved a later page", confirmation.lastPage)
        viewModel.submitAcknowledgements.presented(confirmation.id, 4_000, confirmation.revision)
        gate.complete(Unit)
        runCurrent()
        val offer = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(confirmation.id, offer.id)
        assertEquals(3, offer.lastPage)
        assertEquals(confirmation.revision + 1, offer.revision)
        destroyViewModel(viewModel)
    }

    @Test
    fun `fast reply from an older page settles one acknowledgement with the refreshed tail`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, null)
        runCurrent()
        val ack = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(6, ack.lastPage)
        assertEquals(0, ack.revision)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS + 1)
        runCurrent()
        assertEquals(ack, viewModel.submitAcknowledgements.feedback.value)
        destroyViewModel(viewModel)
    }

    @Test
    fun `slow edit on an older page never predicts a destination`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            refreshTopicsToReturn = listOf(fakeTopic(2, 6, posts = listOf(fakePost(777)))),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 777, operation = PostSubmitOperation.Edit)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val ack = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
        assertEquals(TopicAcknowledgement.Kind.Edited, ack.kind)
        assertNull(ack.lastPage)
        viewModel.submitAcknowledgements.presented(ack.id, 4_000, ack.revision)
        gate.complete(Unit)
        runCurrent()
        assertNull(viewModel.submitAcknowledgements.feedback.value)
        destroyViewModel(viewModel)
    }

    @Test
    fun `duplicate full editor handoff refreshes and acknowledges only once`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 2)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        val result = TopicSubmitResult(42, 2, null, account = "xaat")
        viewModel.applySubmitResult(result)
        viewModel.applySubmitResult(result)
        runCurrent()
        assertEquals(1, repository.refreshCalls.size)
        assertEquals(TopicAcknowledgement.Kind.Published, viewModel.submitAcknowledgements.feedback.value?.kind)
    }

    @Test
    fun `consumed handoff restores its pending acknowledgement while the refresh was suspended`() = runTest {
        val saved = SavedStateHandle()
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2)))).apply {
            refreshHook = { _, _, _ -> gate.await() }
        }
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")), savedStateHandle = saved,
        )
        val result = TopicSubmitResult(42, 2, 777, operation = PostSubmitOperation.Edit, account = "xaat")
        viewModel.applySubmitResult(result)
        assertNull(viewModel.submitAcknowledgements.feedback.value)
        val restoredHandle = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        destroyViewModel(viewModel)
        val restoredRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2))))
        val restored = topicViewModel(
            request = topicRequest(2), topicRepository = restoredRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")), savedStateHandle = restoredHandle,
        )
        restored.applySubmitResult(result)
        assertTrue("a consumed relay must not start another submit refresh", restoredRepository.refreshCalls.isEmpty())
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val ack = requireNotNull(restored.submitAcknowledgements.feedback.value)
        assertEquals(TopicAcknowledgement.Kind.Edited, ack.kind)
        assertEquals("xaat", ack.account)
        restored.submitAcknowledgements.presented(ack.id, 4_000)
        destroyViewModel(restored)
        val afterPresentation = TopicAcknowledgements(
            SavedStateHandle(restoredHandle.keys().associateWith { restoredHandle.get<Any?>(it) }), backgroundScope,
        )
        assertNull(afterPresentation.feedback.value)
    }

    @Test
    fun `slow refresh acknowledges at the bound and late completion cannot confirm again`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 2, posts = listOf(fakePost(777)))),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, 777, operation = PostSubmitOperation.Edit)
        advanceTimeBy(TOPIC_SUBMIT_ACK_WAIT_MILLIS)
        runCurrent()
        val ack = viewModel.submitAcknowledgements.feedback.value!!
        assertEquals(TopicAcknowledgement.Kind.Edited, ack.kind)
        assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)
        viewModel.submitAcknowledgements.presented(ack.id, 4_000)
        gate.complete(Unit)
        runCurrent()
        assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
        assertNull(viewModel.submitAcknowledgements.feedback.value)
    }

    @Test
    fun `a handoff owned by another account never refreshes or acknowledges`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("other")),
        )
        viewModel.applySubmitResult(TopicSubmitResult(42, 2, null, account = "xaat"))
        assertTrue(repository.refreshCalls.isEmpty())
        assertNull(viewModel.submitAcknowledgements.feedback.value)
    }

    @Test
    fun `leaving the offered page clears the saved action before a late click`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) }, flow { emit(fakeTopic(3, 5)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 5)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.applySubmitResult(2, null)
        runCurrent()
        val id = viewModel.submitAcknowledgements.feedback.value!!.id
        viewModel.submitAcknowledgements.presented(id, 10_000)
        viewModel.switchToPage(3)
        assertNull(viewModel.submitAcknowledgements.feedback.value)
        assertNull(viewModel.submitAcknowledgements.takeOffer(id, "xaat"))
    }

    @Test
    fun `applySubmitResult falls back on the canonical page and lands at the bottom (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 3)) },
                flow { emit(fakeTopic(3, 3)) },
            ),
            // The canonical page IS the tail (a plain reply lands there) : no #226 redirect.
            refreshTopicsToReturn = listOf(fakeTopic(3, 3, title = "fresh")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.effects.test {
            // The user switched pages after the route was created : the canonical page is 3, not 2.
            viewModel.switchToPage(3)
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            viewModel.applySubmitResult(targetPage = null, scrollTo = null)
            assertEquals(TopicEffect.ScrollToEndOfPage(3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(
            "the submit refresh must force-fetch the CANONICAL page (Sol point 1)",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 3)),
            repository.refreshCalls,
        )
        assertEquals("fresh", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
    }

    @Test
    fun `applySubmitResult with a scrollTo lands on the freshly-published post (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 5, posts = listOf(fakePost(777)))),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = 777)
            assertEquals(TopicEffect.ScrollToPost(777), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `same-page submit exposes PostSubmit until fresh content settles (#1301)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2, title = "stale")) }),
            refreshTopicsToReturn = listOf(
                fakeTopic(2, 2, title = "fresh", posts = listOf(fakePost(777))),
            ),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.applySubmitResult(targetPage = 2, scrollTo = 777)

        assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)
        assertFalse("post-submit must not drive the pull spinner", viewModel.state.value.isRefreshing)
        assertEquals("stale", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
        assertEquals("fresh", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
        assertEquals("submit must not restart prefetch", listOf(1), repository.prefetches.map { it.third })
    }

    @Test
    fun `post-submit refresh stays active across the single overflow redirect (#1301 #226)`() = runTest {
        val firstPageGate = CompletableDeferred<Unit>()
        val redirectedPageGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(fakeTopic(2, 3), fakeTopic(3, 3)),
        ).apply {
            refreshHook = { _, _, page ->
                if (page == 2) firstPageGate.await() else redirectedPageGate.await()
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
        assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)

        firstPageGate.complete(Unit)
        runCurrent()

        assertEquals(listOf(2, 3), repository.refreshCalls.map { it.third })
        assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)

        redirectedPageGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
        assertEquals(3, viewModel.state.value.request.page)
    }

    @Test
    fun `plain submit on a provisional same-page refresh lands after the fresh emission (#1250)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2, title = "cached", posts = listOf(fakePost(100)))
        val fresh = fakeTopic(
            page = 2,
            totalPages = 2,
            title = "fresh",
            posts = listOf(fakePost(100), fakePost(200)),
        )
        val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1)
        assertTrue(emissions.tryEmit(TopicPageEmission(cached, provisional = true)))
        val repository = FakeStreamingEmissionTopicRepository(
            source = emissions,
            refreshTopicsToReturn = listOf(fresh),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        advanceUntilIdle()
        assertTrue(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            assertEquals(TopicEffect.ScrollToEndOfPage(2), awaitItem())
            val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals("fresh", loaded.topic.title)
            assertFalse(loaded.provisional)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a plain submit from a delayed origin refreshes only that page and offers the tail (#1243)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(page = 2, totalPages = 5, title = "loaded")) }),
            refreshTopicsToReturn = listOf(fakeTopic(page = 2, totalPages = 5, title = "refreshed")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            runCurrent()
            assertEquals(5, viewModel.submitAcknowledgements.feedback.value?.lastPage)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, viewModel.state.value.request.page)
        assertEquals("refreshed", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.refreshCalls)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.calls)
        assertFalse("the tail must not be warmed or fetched without a user action", repository.prefetches.any {
            it.third == 5
        })
    }

    @Test
    fun `the submitted-elsewhere action opens the offered page at the bottom (#1243)`() = runTest {
        val actionRefreshGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(page = 2, totalPages = 5, title = "loaded")) },
            ),
            refreshTopicsToReturn = listOf(
                fakeTopic(page = 2, totalPages = 5, title = "refreshed"),
                fakeTopic(page = 5, totalPages = 5, title = "tail"),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            runCurrent()
            assertEquals(5, viewModel.submitAcknowledgements.feedback.value?.lastPage)

            repository.refreshHook = { _, _, page ->
                if (page == 5) actionRefreshGate.await()
            }
            viewModel.openSubmittedPostPage(page = 5, departureAnchor = TopicScrollAnchor(index = 3, offset = 12))
            assertEquals(TopicRefreshKind.PostSubmitJump, viewModel.state.value.refreshKind)
            assertFalse("a submitted-post jump must not drive pull-to-refresh", viewModel.state.value.isRefreshing)

            actionRefreshGate.complete(Unit)
            assertEquals(TopicEffect.ScrollToEndOfPage(5), awaitItem())
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(5, viewModel.state.value.request.page)
        assertEquals("tail", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 5)),
            repository.refreshCalls,
        )
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.calls,
        )
    }

    @Test
    fun `last-page action resolves tail growth once without chasing subsequent growth`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5, posts = listOf(fakePost(640))))),
            refreshTopicsToReturn = listOf(
                fakeTopic(2, 5, posts = listOf(fakePost(640))), fakeTopic(5, 6), fakeTopic(6, 7),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.effects.test {
            viewModel.applySubmitResult(2, 640, listOf(640))
            runCurrent()
            val offer = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
            assertEquals(5, offer.lastPage)
            assertEquals(2, viewModel.state.value.request.page)
            assertEquals(listOf(2), repository.refreshCalls.map { it.third })
            val citedLanding = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(640), citedLanding)
            viewModel.onLandingApplied(citedLanding)
            expectNoEvents()
            viewModel.submitAcknowledgements.presented(offer.id, 10_000)
            val page = requireNotNull(viewModel.submitAcknowledgements.takeOffer(offer.id, "xaat"))
            viewModel.openSubmittedPostPage(page)
            assertEquals(TopicEffect.ScrollToEndOfPage(6), awaitItem())
            assertEquals(6, viewModel.state.value.request.page)
            assertEquals(listOf(2, 5, 6), repository.refreshCalls.map { it.third })
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            assertNull(viewModel.submitAcknowledgements.feedback.value)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `last-page action resolves tail shrinkage once and aligns a normalized final response`() = runTest {
        val saved = SavedStateHandle()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 5))),
            // The tail shrinks from 5 to 2, then to 1 during our one allowed redirect.
            refreshTopicsToReturn = listOf(fakeTopic(2, 2), fakeTopic(1, 1)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(2), topicRepository = repository, savedStateHandle = saved,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.effects.test {
            viewModel.openSubmittedPostPage(5)
            assertEquals(TopicEffect.ScrollToEndOfPage(1), awaitItem())
            assertEquals(listOf(5, 2), repository.refreshCalls.map { it.third })
            assertEquals(1, viewModel.state.value.request.page)
            assertEquals(1, saved.get<Int>("topic.currentPage"))
            assertEquals(1, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.page)
            assertEquals(listOf(1), viewModel.state.value.availablePages)
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            assertNull(viewModel.submitAcknowledgements.feedback.value)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        destroyViewModel(viewModel)
    }

    @Test
    fun `the submitted-elsewhere action refreshes the offered page before landing (#1252)`() = runTest {
        val staleTail = fakeTopic(page = 5, totalPages = 5, title = "stale-tail", posts = listOf(fakePost(500)))
        val freshTail = fakeTopic(
            page = 5,
            totalPages = 5,
            title = "fresh-tail",
            posts = listOf(fakePost(500), fakePost(999)),
        )
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(page = 2, totalPages = 5, title = "loaded")) },
                flow { emit(staleTail) },
            ),
            refreshTopicsToReturn = listOf(
                fakeTopic(page = 2, totalPages = 5, title = "refreshed"),
                freshTail,
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            runCurrent()
            assertEquals(5, viewModel.submitAcknowledgements.feedback.value?.lastPage)

            viewModel.openSubmittedPostPage(page = 5)
            assertEquals(TopicEffect.ScrollToEndOfPage(5), awaitItem())
            val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
            assertEquals("fresh-tail", loaded.topic.title)
            assertEquals(listOf(500, 999), loaded.topic.posts.map { it.numreponse })
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 5)),
            repository.refreshCalls,
        )
        assertEquals(
            "the stale Room-shaped observe flow must not drive the snackbar landing",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.calls,
        )
    }

    @Test
    fun `a plain submit from an unknown page count stays on the source page (#1243)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { }),
            refreshTopicsToReturn = listOf(fakeTopic(page = 2, totalPages = 5, title = "refreshed")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            runCurrent()
            assertEquals(5, viewModel.submitAcknowledgements.feedback.value?.lastPage)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, viewModel.state.value.request.page)
        assertEquals("refreshed", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.refreshCalls)
    }

    @Test
    fun `a plain submit from the known tail still follows a legitimate overflow (#1243)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(page = 2, totalPages = 2)) }),
            refreshTopicsToReturn = listOf(
                fakeTopic(page = 2, totalPages = 3),
                fakeTopic(page = 3, totalPages = 3),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            assertEquals(TopicEffect.ScrollToEndOfPage(3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(3, viewModel.state.value.request.page)
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 3)),
            repository.refreshCalls,
        )
    }

    @Test
    fun `a quick-reply submit from a delayed origin uses the same stay-in-place rule (#1243)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(page = 3, totalPages = 7, title = "loaded")) }),
            refreshTopicsToReturn = listOf(fakeTopic(page = 3, totalPages = 7, title = "refreshed")),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 3),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 3, scrollTo = null)
            runCurrent()
            assertEquals(7, viewModel.submitAcknowledgements.feedback.value?.lastPage)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(3, viewModel.state.value.request.page)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 3)), repository.refreshCalls)
    }

    @Test
    fun `a submit with a quote lands on the cited post when it is on the landing page (#974)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            // The refreshed page carries the cited post (640) AND the fresh reply (777) after it.
            refreshTopicsToReturn = listOf(
                fakeTopic(2, 2, posts = listOf(fakePost(600), fakePost(640), fakePost(777))),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            // HFR anchors a quote success on the cited post (`#t{numreponse_cité}`), so scrollTo
            // carries it too : the reading resumes on the cited post, never at the bottom.
            viewModel.applySubmitResult(targetPage = 2, scrollTo = 640, quotedNumreponses = listOf(640))
            assertEquals(TopicEffect.ScrollToPost(640), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a multi-quote submit lands on the highest cited post (#974)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(
                fakeTopic(2, 2, posts = listOf(fakePost(600), fakePost(640), fakePost(655), fakePost(777))),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            // Card order is citation order (640 first) and HFR anchors on the FIRST cited post ;
            // the landing is the cited post closest to the end of the page (655), where the
            // reading resumes.
            viewModel.applySubmitResult(targetPage = 2, scrollTo = 640, quotedNumreponses = listOf(640, 655, 600))
            assertEquals(TopicEffect.ScrollToPost(655), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a quote whose cited post is not on the landing page keeps the current position (#974 #1243)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) }),
            // The reply landed on page 3 ; the cited post (640) lives on page 2. No cross-page
            // navigation, and no bottom fallback : preserve the reader's position (#1243).
            refreshTopicsToReturn = listOf(fakeTopic(3, 3, posts = listOf(fakePost(900), fakePost(901)))),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 3, scrollTo = 640, quotedNumreponses = listOf(640))
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 3), awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3, viewModel.state.value.request.page)
    }

    @Test
    fun `a cards-off quote submit from the tail stays on the cited post after an overflow (#974 #1243)`() = runTest {
        // Production default : cards OFF materialises `[quotemsg]` in the field and HFR answers
        // with `#bas` (scrollTo null). The submit still carries quotedNumreponses, so it must not
        // chase the freshly-created tail page.
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(
                fakeTopic(2, 3, posts = listOf(fakePost(640))),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null, quotedNumreponses = listOf(640))
            assertEquals(TopicEffect.ScrollToPost(640), awaitItem())
            runCurrent()
            assertEquals(3, viewModel.submitAcknowledgements.feedback.value?.lastPage)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, viewModel.state.value.request.page)
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.refreshCalls,
        )
    }

    @Test
    fun `the internal overflow redirect fires once and never chases a moving tail (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(2, 2)) }),
            refreshTopicsToReturn = listOf(
                // The plain reply overflowed : page 2 now reports 3 pages.
                fakeTopic(2, 3),
                // A concurrent poster pushed totalPages further DURING our redirect refresh :
                // the landing is terminal, no second redirect (anti-chase, Sol point 3).
                fakeTopic(3, 4),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            assertEquals(TopicEffect.ScrollToEndOfPage(3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 3)),
            repository.refreshCalls,
        )
        assertEquals(3, viewModel.state.value.request.page)
    }

    @Test
    fun `goToPost pushes the jump chain and returnFromJump lands back on the departure anchor (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                flow { emit(fakeTopic(4, 5, posts = listOf(fakePost(900)))) },
                flow { emit(fakeTopic(2, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        val departure = TopicScrollAnchor(index = 3, offset = 10)

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 4, numreponse = 900, departureAnchor = departure)
            assertEquals(TopicEffect.ScrollToPost(900), awaitItem())
            assertTrue(viewModel.returnFromJump())
            assertEquals(TopicEffect.ScrollToAnchor(departure, 2), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, viewModel.state.value.request.page)
        assertFalse("the chain is unwound : back must leave the topic", viewModel.returnFromJump())
    }

    @Test
    fun `same-page quote jump returns to its tap anchor after the arrival is persisted (#782)`() = runTest {
        val departure = TopicScrollAnchor(index = 3, offset = 17)
        val arrival = TopicScrollAnchor(index = 9, offset = 31)
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(900))))))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 900, departureAnchor = departure)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(900), landing)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToAnchor(departure, page = 2), awaitItem())
            assertEquals(2, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(1, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `same-page return without a tap anchor falls back to top instead of the arrival`() = runTest {
        val arrival = TopicScrollAnchor(index = 9, offset = 31)
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(900))))))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        viewModel.reportPageAnchor(TopicScrollAnchor(index = 3, offset = 17))

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 900)
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(900), landing)
            viewModel.onLandingApplied(landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToTop(page = 2), awaitItem())
            assertFalse(viewModel.state.value.canReturnFromJump)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a manual page switch clears the jump chain (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                flow { emit(fakeTopic(4, 5, posts = listOf(fakePost(900)))) },
                flow { emit(fakeTopic(5, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.goToPost(targetPage = 4, numreponse = 900)
        viewModel.switchToPage(5)

        assertFalse(
            "a manual navigation invalidates the quote-jump returns (browser-like, #782)",
            viewModel.returnFromJump(),
        )
    }

    @Test
    fun `passive reads neither load nor promote and eviction preserves the exact anchor`() = runTest {
        val repository = FakeTopicRepository((1..6).map { flowOf(fakeTopic(it, 6)) } + flowOf(fakeTopic(1, 6)))
        val model = topicViewModel(topicRequest(1), repository, FakeAuthRepository(AuthState.Anonymous))
        val anchor = TopicScrollAnchor(2, 1345)
        model.effects.test {
            for (page in 2..5) {
                model.switchToPage(page, departureAnchor = anchor)
                awaitItem()
            }
            val requests = repository.calls.toList()
            val prefetches = repository.prefetches.toList()
            repeat(3) {
                assertEquals(1, model.previewForPage(1)?.page)
                assertNull(model.previewForPage(6))
            }
            assertEquals(requests, repository.calls)
            assertEquals(prefetches, repository.prefetches)
            expectNoEvents()
            model.switchToPage(6)
            awaitItem()
            assertNull(model.peekPageSnapshot(1))
            assertEquals(2, model.peekPageSnapshot(2)?.page)
            model.switchToPage(1)
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 1), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a reply to a neighbouring page revokes its projected snapshot before refresh`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 2)), flowOf(fakeTopic(2, 2))),
            refreshTopicsToReturn = listOf(fakeTopic(1, 2)),
        ).apply { refreshHook = { _, _, _ -> gate.await() } }
        val model = topicViewModel(topicRequest(1), repository, FakeAuthRepository(AuthState.Anonymous))
        model.switchToPage(2)
        assertEquals(1, model.previewForPage(1)?.page)
        val epoch = model.state.value.previewEpoch
        model.applySubmitResult(targetPage = 1, scrollTo = null)
        assertNull(model.peekPageSnapshot(1))
        assertTrue(model.state.value.previewEpoch > epoch)
        gate.complete(Unit)
    }

    @Test
    fun `snapshots are re-filtered before projection and discarded on account change`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("Reader"))
        val blocks = FakeBlacklistRepository()
        val secret = PostContent(listOf(PostBlock.Fixed("secret")))
        val content = PostContent(
            listOf(
                PostBlock.Quote("Alice", 5, 1, secret),
                PostBlock.Spoiler(null, secret),
                PostBlock.Paragraph(listOf(PostInline.Text("visible"))),
                PostBlock.Image("https://example.invalid/a.png", null),
            ),
        )
        val posts = listOf(fakePost(5, author = "Alice").copy(content = secret), fakePost(6).copy(content = content))
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(1, 2, posts = posts)), flowOf(fakeTopic(2, 2))))
        val model = topicViewModel(topicRequest(1), repository, auth, blacklistRepository = blocks)
        model.switchToPage(2)
        assertEquals(secret, model.previewForPage(1)?.loaded?.topic?.posts?.first()?.content)
        blocks.block("ALICE")
        val preview = requireNotNull(model.previewForPage(1))
        assertEquals(setOf(5), preview.loaded.hiddenNumreponses)
        assertEquals(setOf("alice"), preview.loaded.blockedQuoteAuthors)
        assertEquals(content, preview.loaded.topic.posts.last().content)
        assertEquals(TopicScrollAnchor(posts.size, 0), preview.position)
        val epoch = model.state.value.previewEpoch
        auth.emit(AuthState.Authenticated("SomeoneElse"))
        assertNull(model.peekPageSnapshot(1))
        assertNull(model.previewForPage(1))
        assertTrue(model.state.value.previewEpoch > epoch)
        auth.emit(AuthState.Authenticated("Reader"))
        assertNull(model.previewForPage(1))
    }

    @Test
    fun `deletion during a cold switch lands on the remaining page and releases the return action`() = runTest {
        val deleted = CompletableDeferred<Unit>()
        val delete = FakeDeletePostRepository().apply { gate = deleted }
        val source = fakeTopic(3, 4, posts = listOf(fakePost(81), fakePost(82, isEditable = true)))
        val remaining = fakeTopic(3, 3, posts = listOf(fakePost(81)))
        val repository = FakeTopicRepository(
            listOf(flowOf(source), flow { kotlinx.coroutines.awaitCancellation() }),
            refreshTopicsToReturn = listOf(remaining),
        )
        val model = topicViewModel(
            topicRequest(3), repository, FakeAuthRepository(AuthState.Authenticated("Alice")),
            deletePostRepository = delete,
        )
        val anchor = TopicScrollAnchor(1, 25)
        model.effects.test {
            model.send(TopicIntent.DeletePost(82))
            model.switchToPage(4, anchor)
            assertEquals(3, model.state.value.returnPage)
            deleted.complete(Unit)
            assertEquals(TopicEffect.PostDeleted, awaitItem())
            assertEquals(3, model.state.value.request.page)
            assertNull(model.state.value.returnPage)
            assertEquals(remaining, assertMode<TopicUiState.Mode.Loaded>(model.state.value).topic)
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 3), effect)
            model.onLandingApplied(effect)
            val state = model.state.value
            assertTrue(canRevealTarget(state, state.placement()))
            expectNoEvents()
        }
    }

    @Test
    fun `manual refresh can correct a provisional switch after the first landing was delivered`() = runTest {
        val repository = FakeTopicRepository(emptyList(), refreshTopicsToReturn = listOf(fakeTopic(3, 3))).apply {
            observeResponder = { page, _ ->
                flow {
                    emit(TopicPageEmission(fakeTopic(page, 4), provisional = page == 4))
                    if (page == 4) kotlinx.coroutines.awaitCancellation()
                }
            }
        }
        val model = topicViewModel(topicRequest(3), repository, FakeAuthRepository(AuthState.Anonymous))
        val anchor = TopicScrollAnchor(1, 32)
        model.effects.test {
            model.switchToPage(4, anchor)
            val stale = awaitItem()
            model.send(TopicIntent.Refresh)
            assertEquals(3, model.state.value.request.page)
            assertFalse(model.ownsLanding(stale))
            val current = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 3), current)
            model.onLandingApplied(current)
            val state = model.state.value
            assertNull(state.returnPage)
            assertTrue(canRevealTarget(state, state.placement()))
            expectNoEvents()
        }
    }

    @Test
    fun `a search submitted during grace replaces the switch even when results have another pager`() = runTest {
        val form = TopicSearchForm(hashCheck = "token", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 81)
        val results = fakeTopic(1, 1, posts = listOf(fakePost(100)), searchForm = form)
        val repository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(3, 4, searchForm = form)), flow { kotlinx.coroutines.awaitCancellation() }),
        )
        val model = topicViewModel(
            topicRequest(3), repository, FakeAuthRepository(AuthState.Authenticated("Alice")),
            topicSearchRepository = FakeTopicSearchRepository(results),
        )
        model.send(TopicIntent.OpenSearch)
        model.send(TopicIntent.SearchWordChanged("query"))
        model.switchToPage(4, TopicScrollAnchor(1, 25))
        model.send(TopicIntent.SubmitSearch)
        advanceTimeBy(300)
        runCurrent()
        val state = model.state.value
        assertEquals(TopicSearchStatus.Done, state.search.status)
        assertEquals(results, assertMode<TopicUiState.Mode.Loaded>(state).topic)
        assertEquals(3, state.request.page)
        assertNull(state.returnPage)
        assertEquals(TopicUiState.Landing.None, state.landing)
        assertTrue(canRevealTarget(state, state.placement()))
    }

    @Test
    fun `closing an unsubmitted search leaves the provisional switch owned until its correction`() = runTest {
        val terminal = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                flow {
                    emit(TopicPageEmission(fakeTopic(page, 4), provisional = page == 4))
                    if (page == 4) {
                        terminal.await()
                        emit(TopicPageEmission(fakeTopic(3, 3), provisional = false))
                    }
                }
            }
        }
        val model = topicViewModel(topicRequest(3), repository, FakeAuthRepository(AuthState.Authenticated("Alice")))
        model.switchToPage(4)
        model.send(TopicIntent.OpenSearch)
        model.send(TopicIntent.CloseSearch)
        terminal.complete(Unit)
        val state = model.state.value
        assertEquals(3, state.request.page)
        assertFalse(assertMode<TopicUiState.Mode.Loaded>(state).provisional)
    }

    @Test
    fun `a RAM revisit is readable at once and an empty revalidation keeps the retained page`() = runTest {
        val terminal = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(2, 4)), flowOf(fakeTopic(3, 4)), flow { terminal.await() }),
        )
        val model = topicViewModel(topicRequest(2), repository, FakeAuthRepository(AuthState.Anonymous))
        model.effects.test {
            model.switchToPage(3)
            model.onLandingApplied(awaitItem())
            model.switchToPage(2)
            model.onLandingApplied(awaitItem())
            val transient = model.state.value
            assertEquals(2, assertMode<TopicUiState.Mode.Loaded>(transient).topic.page)
            assertTrue(canRevealTarget(transient, transient.placement()))
            terminal.complete(Unit)
            val settled = model.state.value
            assertEquals(2, assertMode<TopicUiState.Mode.Loaded>(settled).topic.page)
            assertTrue(canRevealTarget(settled, settled.placement()))
            assertNull(settled.returnPage)
            expectNoEvents()
        }
    }

    @Test
    fun `closing results after a grace takeover restores the source anchor once`() = runTest {
        val form = TopicSearchForm("token", SAMPLE_POST, SAMPLE_CAT, firstnum = 81)
        val source = fakeTopic(3, 4, posts = listOf(fakePost(81)), searchForm = form)
        val repository = FakeTopicRepository(
            listOf(flowOf(source), flow { kotlinx.coroutines.awaitCancellation() }, flowOf(source)),
        )
        val searchGate = CompletableDeferred<Unit>()
        val search = FakeTopicSearchRepository(source.copy(page = 1, totalPages = 1)).apply {
            gate = { searchGate.await() }
        }
        val model = topicViewModel(
            topicRequest(3), repository, FakeAuthRepository(AuthState.Authenticated("Alice")),
            topicSearchRepository = search,
        )
        val anchor = TopicScrollAnchor(1, 25)
        model.effects.test {
            model.send(TopicIntent.OpenSearch)
            model.send(TopicIntent.SearchWordChanged("query"))
            model.switchToPage(4, anchor)
            model.send(TopicIntent.SubmitSearch)
            advanceTimeBy(300)
            val waiting = model.state.value
            assertEquals(TopicSearchStatus.Loading, waiting.search.status)
            assertTrue(canRevealTarget(waiting, waiting.placement()))
            searchGate.complete(Unit)
            assertEquals(TopicEffect.ScrollToTopOfResults, awaitItem())
            model.send(TopicIntent.CloseSearch)
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 3), effect)
            model.onLandingApplied(effect)
            assertEquals(listOf(3, 4, 3), repository.calls.map { it.third })
            val restored = model.state.value
            assertTrue(canRevealTarget(restored, restored.placement()))
            assertNull(restored.returnPage)
            expectNoEvents()
        }
    }

    @Test
    fun `a clamped cold switch recomputes the landing on the effective page`() = runTest {
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(3, 5)), flowOf(fakeTopic(2, 2))))
        val model = topicViewModel(topicRequest(3), repository, FakeAuthRepository(AuthState.Anonymous))
        model.effects.test {
            model.switchToPage(4)
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToEndOfPage(2), effect)
            assertEquals(2, model.state.value.request.page)
            model.onLandingApplied(effect)
            assertEquals(2, (model.state.value.landing as TopicUiState.Landing.Applied).page)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a correction after the cache invalidates its outstanding landing even on the source page`() = runTest {
        val terminal = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(emptyList()).apply {
            observeResponder = { page, _ ->
                flow {
                    emit(TopicPageEmission(fakeTopic(page, 4), provisional = page == 4))
                    if (page == 4) {
                        terminal.await()
                        emit(TopicPageEmission(fakeTopic(3, 3), provisional = false))
                    }
                }
            }
        }
        val model = topicViewModel(topicRequest(3), repository, FakeAuthRepository(AuthState.Anonymous))
        val anchor = TopicScrollAnchor(2, 97)
        model.effects.test {
            model.switchToPage(4, anchor)
            val stale = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(4), stale)
            assertNull(model.peekPageSnapshot(4))
            terminal.complete(Unit)
            val current = awaitItem()
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 3), current)
            model.onLandingApplied(stale)
            assertTrue(model.ownsLanding(current))
            assertEquals(3, model.state.value.request.page)
            model.onLandingApplied(current)
            assertTrue(model.state.value.landing is TopicUiState.Landing.Applied)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an entry deep link still targets its explicit post after HFR corrects the page`() = runTest {
        val repository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(83))))))
        val model = topicViewModel(topicRequest(5, scrollTo = 83), repository, FakeAuthRepository(AuthState.Anonymous))
        model.effects.test {
            val effect = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(83), effect)
            assertEquals(2, model.state.value.request.page)
            model.onLandingApplied(effect)
            assertTrue(model.state.value.landing is TopicUiState.Landing.Applied)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a corrected citation keeps its explicit target and returns to the departure anchor`() = runTest {
        val repository = FakeTopicRepository(
            listOf(
                flowOf(fakeTopic(3, 5)),
                flowOf(fakeTopic(2, 3, posts = listOf(fakePost(77)))),
                flowOf(fakeTopic(3, 3)),
            ),
        )
        val model = topicViewModel(topicRequest(3), repository, FakeAuthRepository(AuthState.Anonymous))
        val anchor = TopicScrollAnchor(1, 723)
        model.effects.test {
            model.goToPost(4, 77, anchor)
            assertEquals(TopicEffect.ScrollToPost(77), awaitItem())
            assertEquals(2, model.state.value.request.page)
            assertTrue(model.returnFromJump())
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `failure before content retains the source and retry does not overwrite its anchor`() = runTest {
        val repository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(2, 5)), flow { throw IOException() }, flow { }, flowOf(fakeTopic(2, 5))),
        )
        val model = topicViewModel(topicRequest(2), repository, FakeAuthRepository(AuthState.Anonymous))
        val anchor = TopicScrollAnchor(4, 1982)
        model.effects.test {
            model.switchToPage(3, anchor)
            assertMode<TopicUiState.Mode.Error>(model.state.value)
            assertEquals(2, model.state.value.returnPage)
            model.send(TopicIntent.Retry)
            assertMode<TopicUiState.Mode.Error>(model.state.value)
            model.switchToPage(requireNotNull(model.state.value.returnPage))
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 2), awaitItem())
            assertNull(model.state.value.returnPage)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a strict page-minus-one switch lands at the bottom (#412 via engine)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(3, 5)) },
                flow { emit(fakeTopic(2, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 3),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToEndOfPage(2), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `prefetch re-arms on the switched page (#895)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 6)) },
                flow { emit(fakeTopic(4, 6)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        viewModel.switchToPage(4)

        assertEquals(
            listOf(1, 3, 3, 5).map { Triple(SAMPLE_CAT, SAMPLE_POST, it) },
            repository.prefetches,
        )
    }

    @Test
    fun `process restore adopts the switched page and its anchor over the route (#895)`() = runTest {
        val handle = SavedStateHandle()
        val first = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5)) },
                    flow { emit(fakeTopic(3, 5)) },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        first.switchToPage(3)
        first.reportPageAnchor(TopicScrollAnchor(index = 7, offset = 42))

        // Process death : a NEW ViewModel from the SAME route + the SAME handle.
        val restoredRepo = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(3, 5)) }))
        val restored = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = restoredRepo,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )

        assertEquals(
            "SavedState wins over the route's initial page (Sol F1)",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 3)),
            restoredRepo.calls,
        )
        assertEquals(3, restored.state.value.request.page)
        restored.effects.test {
            assertEquals(TopicEffect.ScrollToAnchor(TopicScrollAnchor(7, 42), 3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an initial scrollTo is consumed once and never replays after process death (#895)`() = runTest {
        val handle = SavedStateHandle()
        val page = fakeTopic(2, 5, posts = listOf(fakePost(55)))
        val first = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 55),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(page) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        first.effects.test {
            assertEquals(TopicEffect.ScrollToPost(55), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val restored = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 55),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(page) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        restored.effects.test {
            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `a consumed forceRefresh does not replay after process death (#231 via engine)`() = runTest {
        val handle = SavedStateHandle()
        val firstRepo = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) }))
        topicViewModel(
            request = TopicRequest(
                cat = SAMPLE_CAT,
                post = SAMPLE_POST,
                page = 2,
                scrollTo = null,
                forceRefresh = true,
            ),
            topicRepository = firstRepo,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        assertEquals(true, firstRepo.lastForceRefresh)

        val restoredRepo = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) }))
        topicViewModel(
            request = TopicRequest(
                cat = SAMPLE_CAT,
                post = SAMPLE_POST,
                page = 2,
                scrollTo = null,
                forceRefresh = true,
            ),
            topicRepository = restoredRepo,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        assertEquals(
            "the terminal fresh emission consumed the #231 catch-up : no TTL bypass on restore",
            false,
            restoredRepo.lastForceRefresh,
        )
    }

    @Test
    fun `a deletion invalidates every memory snapshot (#895)`() = runTest {
        val deletable = fakePost(numreponse = 610, isEditable = true)
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, posts = listOf(fakePost(600)))) },
                flow { emit(fakeTopic(3, 5, posts = listOf(deletable))) },
                flow { emit(fakeTopic(2, 5, posts = listOf(fakePost(600)))) },
            ),
            refreshTopicsToReturn = listOf(fakeTopic(3, 5)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.switchToPage(3)
        // Page 2 lives as a snapshot ; the deletion (on page 3) may shift the whole pagination.
        viewModel.send(TopicIntent.DeletePost(610))

        viewModel.state.test {
            assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            viewModel.switchToPage(2)
            val emitted = cancelAndConsumeRemainingEvents()
                .mapNotNull { (it as? app.cash.turbine.Event.Item)?.value }
            assertTrue(
                "post-delete, the stale page-2 snapshot must not serve : the return is a COLD " +
                    "switch (provisional hold, #910), never an atomic snapshot swap",
                emitted.any { (it.mode as? TopicUiState.Mode.Loaded)?.provisional == true },
            )
        }
    }

    @Test
    fun `an interrupted page resolution replays after process death (#750 via engine)`() = runTest {
        val handle = SavedStateHandle()
        val hangingSearch = object : SearchRepository {
            override suspend fun search(request: SearchRequest): SearchResultPage =
                error("unused by TopicViewModel")

            override suspend fun resolveSearchResultPage(cat: Int, post: Int, numreponse: Int): Int? =
                kotlinx.coroutines.awaitCancellation()
        }
        topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            // The probe never resolves (virtual time expires the #750 timeout → degraded
            // fallback on the untrusted page 1) : that fallback load must succeed…
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 40)) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = hangingSearch,
            savedStateHandle = handle,
        )

        // …but the UNRESOLVED page is deliberately never persisted as canonical (gate Sol PR1
        // bloquant 1) : after process death the restored ViewModel re-runs the resolution.
        val restoredSearch = FakeSearchRepository(pageToResolve = 37)
        val restoredRepo = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(37, 40)) }))
        val restored = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            topicRepository = restoredRepo,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = restoredSearch,
            savedStateHandle = handle,
        )

        assertEquals("the restore must re-probe", 1, restoredSearch.resolveCalls.size)
        assertEquals(37, restored.state.value.request.page)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 37)), restoredRepo.calls)
    }

    @Test
    fun `a superseded landing never fires on the new page (#895 gate)`() = runTest {
        val reload = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                flow {
                    reload.await()
                    emit(fakeTopic(2, 5, posts = listOf(fakePost(999))))
                },
                flow { emit(fakeTopic(3, 5, posts = listOf(fakePost(999)))) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            // #1447 — the absent target starts one reload; its landing stays pending meanwhile.
            viewModel.goToPost(targetPage = 2, numreponse = 999)
            expectNoEvents()
            // Manual switch to page 3 — which happens to CONTAIN numreponse 999. The stale
            // Post landing is superseded by the switch's own landing and must never fire.
            viewModel.switchToPage(3)
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            reload.complete(Unit)
            advanceUntilIdle()
            expectNoEvents()
            cancel()
        }
    }

    @Test
    fun `a late manual-refresh reply never overwrites a newer page (#895 gate r2)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, title = "page-2")) },
                flow { emit(fakeTopic(3, 5, title = "page-3")) },
            ),
            refreshTopicsToReturn = listOf(fakeTopic(2, 5, title = "late-refresh")),
        )
        // NonCancellable : the switch cancels the refresh job, but the reply still LANDS —
        // the only setup that actually exercises the generation belt (cf. the transsearch twin).
        repository.refreshHook = { _, _, _ -> withContext(NonCancellable) { gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.send(TopicIntent.Refresh)
        viewModel.switchToPage(3)
        gate.complete(Unit)

        val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("the stale refresh reply must be dropped", "page-3", loaded.topic.title)
    }

    @Test
    fun `a search takeover reclaims an in-flight refresh spinner (#895 gate r4)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }),
            refreshTopicsToReturn = listOf(fakeTopic(1, 5, searchForm = form)),
        )
        repository.refreshHook = { _, _, _ -> withContext(NonCancellable) { gate.await() } }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(result = fakeTopic(1, 5, searchForm = form)),
        )

        viewModel.send(TopicIntent.Refresh)
        assertTrue(viewModel.state.value.isRefreshing)
        // launchSearch takes the page over WITHOUT going through becomePageOwner : it must
        // reclaim the spinner itself, or the superseded refresh's generation-guarded finally
        // leaves it stuck forever (and `refresh()` gates on it, blocking every future pull).
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("plop"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertFalse("the search takeover must reclaim the spinner", viewModel.state.value.isRefreshing)

        gate.complete(Unit)
        assertFalse(
            "the superseded refresh must not resurrect or re-clear a newer owner's spinner",
            viewModel.state.value.isRefreshing,
        )
    }

    @Test
    fun `a switch persists the target's known anchor for process restore (#895 gate r2)`() = runTest {
        val handle = SavedStateHandle()
        val anchor = TopicScrollAnchor(index = 5, offset = 17)
        val first = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5)) },
                    flow { emit(fakeTopic(3, 5)) },
                    flow { emit(fakeTopic(2, 5)) },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        first.switchToPage(3, departureAnchor = anchor)
        // The return targets a page whose anchor lives in RAM : it must be persisted AT the
        // switch — a process death before any reportPageAnchor would otherwise lose it.
        first.switchToPage(2)

        val restored = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 5)) })),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        restored.effects.test {
            assertEquals(TopicEffect.ScrollToAnchor(anchor, 2), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // #910 — stale-while-switching (cold-switch grace)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `a fast cold switch keeps the departed page then swaps without any skeleton (#910)`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5, title = "departed")) },
                    // The target lands fast but not synchronously (50 ms — well within the grace).
                    flow {
                        kotlinx.coroutines.delay(50)
                        emit(fakeTopic(3, 5, title = "target"))
                    },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.switchToPage(3)
        // Mid-grace : the departed page is held on screen, flagged provisional, canonical = 3.
        val held = viewModel.state.value
        val heldMode = assertMode<TopicUiState.Mode.Loaded>(held)
        assertEquals("the departed page stays on screen during the grace", "departed", heldMode.topic.title)
        assertTrue("the hold is flagged provisional (hairline, honest pill)", heldMode.provisional)
        assertEquals(3, held.request.page)

        // Record every state from here : the swap must be Loaded→Loaded, never Loading.
        val states = mutableListOf<TopicUiState>()
        val recorder = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect { states.add(it) }
        }
        advanceTimeBy(60)
        runCurrent()
        recorder.cancel()

        assertTrue(
            "the skeleton must never show on a fast cold switch",
            states.none { it.mode is TopicUiState.Mode.Loading },
        )
        assertEquals("target", assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic.title)
    }

    @Test
    fun `a slow cold switch posts the skeleton only after the grace (#910)`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5, title = "departed")) },
                    flow { kotlinx.coroutines.awaitCancellation() },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        viewModel.switchToPage(3)

        val held = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("departed", held.topic.title)
        assertTrue(held.provisional)

        // Just under the grace : still holding.
        advanceTimeBy(200)
        runCurrent()
        assertTrue(viewModel.state.value.mode is TopicUiState.Mode.Loaded)

        // Past the grace with no emission : the skeleton is now legitimate.
        advanceTimeBy(100)
        runCurrent()
        assertTrue(
            "a genuinely slow load still gets its skeleton after the grace",
            viewModel.state.value.mode is TopicUiState.Mode.Loading,
        )
    }

    @Test
    fun `a failed cold switch surfaces the error instead of a stale hold (#910)`() = runTest {
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5, title = "departed")) },
                    flow { throw IOException("switch load failed") },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        viewModel.switchToPage(3)

        // A durable « displayed ≠ canonical » hold is forbidden (#907 gates) : the failed target
        // surfaces Error (Retry reloads it) instead of silently keeping the departed page.
        assertTrue(viewModel.state.value.mode is TopicUiState.Mode.Error)
        // And the cancelled grace never stomps the error with a late skeleton.
        advanceTimeBy(300)
        runCurrent()
        assertTrue(viewModel.state.value.mode is TopicUiState.Mode.Error)
    }

    @Test
    fun `a cold switch whose flow completes empty terminalizes in Error, never a stuck hold (#910)`() = runTest {
        // Gate r1 : a NORMAL completion with no emission used to leave the grace orphaned —
        // skeleton (or provisional hold) forever. The empty completion must terminalize.
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(2, 5, title = "departed")) },
                    flow { /* completes without emitting */ },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        viewModel.switchToPage(3)

        assertTrue(
            "an empty completion surfaces Error for the target (Retry reloads it)",
            viewModel.state.value.mode is TopicUiState.Mode.Error,
        )
        // The cancelled grace never repaints a skeleton over the error.
        advanceTimeBy(300)
        runCurrent()
        assertTrue(viewModel.state.value.mode is TopicUiState.Mode.Error)
    }

    @Test
    fun `closing a failed search after a transition takeover reloads the canonical page (#913)`() = runTest {
        // Verdict Sol (loupe/#910) : loupe tapped during the grace, search submitted during the
        // transition (takeover kills the switch load), search FAILS, bar closed → the target must
        // be reloaded ; the old « no results → no reload » path left the departed page displayed
        // with the canonical page elsewhere and NO load in flight (the #907-forbidden state).
        val form = TopicSearchForm(hashCheck = "tok", topicId = SAMPLE_POST, cat = SAMPLE_CAT, firstnum = 1)
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, title = "departed", searchForm = form)) },
                flow { kotlinx.coroutines.awaitCancellation() },
                flow { emit(fakeTopic(3, 5, title = "target")) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            topicSearchRepository = FakeTopicSearchRepository(error = IllegalStateException("boom")),
        )

        viewModel.switchToPage(3)
        // Mid-grace : departed page displayed (Loaded provisional), canonical = 3, loupe active.
        viewModel.send(TopicIntent.OpenSearch)
        viewModel.send(TopicIntent.SearchWordChanged("x"))
        viewModel.send(TopicIntent.SubmitSearch)
        assertEquals(TopicSearchStatus.Error, viewModel.state.value.search.status)

        viewModel.send(TopicIntent.CloseSearch)

        val landed = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        assertEquals("closing the failed search reloaded the CANONICAL page", "target", landed.topic.title)
        assertEquals(3, viewModel.state.value.request.page)
    }

    @Test
    fun `pull-to-refresh is a no-op while the displayed page is not the canonical one (#910)`() = runTest {
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5, title = "departed")) },
                flow { kotlinx.coroutines.awaitCancellation() },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.switchToPage(3)

        // Mid-grace : the displayed Loaded is page 2, the canonical page is 3. A pull here must
        // not refresh the page the user is leaving (nor fight the in-flight switch load).
        viewModel.send(TopicIntent.Refresh)
        assertEquals(emptyList<Triple<Int, Int, Int>>(), repository.refreshCalls)
        assertEquals(false, viewModel.state.value.isRefreshing)
    }

    private fun searchableRepo(form: TopicSearchForm): FakeTopicRepository =
        FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 5, searchForm = form)) }))

    // ──────────────────────────────────────────────────────────────────────
    // #1144 — HFR mutations must outlive the ViewModel that started them
    //
    // Since #1083 every HfrClient call is genuinely cancellable, so a write left on
    // `viewModelScope` has its socket cut the moment the screen is popped. Each test below holds the
    // repository call in flight, DESTROYS the ViewModel through `ViewModelStore.clear()` (the very
    // path the framework takes on screen leave), and only THEN releases the call — asserting it ran
    // to completion. `…Calls` alone would prove nothing here: it is already incremented before the
    // gate, i.e. by an aborted request too. The `…Completions` counters are what carry the proof.
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `a confirmed post deletion outlives the ViewModel destroyed mid-request (#1144)`() = runTest {
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val deleteRepo = FakeDeletePostRepository().apply { this.gate = gate }
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = true)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(loaded) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
            externalScope = appScope,
        )
        advanceUntilIdle()

        viewModel.send(TopicIntent.DeletePost(777))
        advanceUntilIdle()
        assertEquals("the POST is in flight, held by the gate", 1, deleteRepo.calls.size)
        assertTrue("nothing has reached HFR yet", deleteRepo.completedCalls.isEmpty())

        // The user presses back : the entry leaves the back stack and the ViewModel is cleared.
        destroyViewModel(viewModel)
        advanceUntilIdle()

        // Only now does the server answer — with no ViewModel left to receive it.
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            "the deletion the user confirmed must still reach HFR after the screen is gone",
            listOf(777),
            deleteRepo.completedCalls.map { it.numreponse },
        )
    }

    @Test
    fun `a confirmed topic-flag removal outlives the ViewModel destroyed mid-request (#1144)`() = runTest {
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val flag = fakeFlag(title = "Redface 2")
        val flagRepo = FakeFlagRepository(flagToFind = flag).apply { removeFlagGate = gate }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
            externalScope = appScope,
        )
        advanceUntilIdle()

        viewModel.send(TopicIntent.RequestRemoveTopicFlag)
        advanceUntilIdle()
        viewModel.confirmRemoveTopicFlag()
        advanceUntilIdle()
        assertEquals("the delflag GET is in flight", 1, flagRepo.removeFlagCalls)
        assertEquals("and has not landed yet", 0, flagRepo.removeFlagCompletions)

        destroyViewModel(viewModel)
        advanceUntilIdle()

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            "the removal the user confirmed in the dialog must still reach HFR",
            1,
            flagRepo.removeFlagCompletions,
        )
    }

    @Test
    fun `an added favourite outlives the ViewModel destroyed mid-request (#1144)`() = runTest {
        // The reported scenario: post menu → « Ajouter aux favoris » → immediate back press.
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val flagRepo = FakeFlagRepository().apply { addFlagGate = gate }
        val anchoredPost = fakePost(numreponse = 4242).copy(quoteRef = 24)
        val viewModel = topicViewModel(
            request = topicRequest(page = 7),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(7, 9, posts = listOf(anchoredPost))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
            externalScope = appScope,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(anchoredPost)
        advanceUntilIdle()
        assertEquals("the addflag GET is in flight", 1, flagRepo.addFlagCalls)
        assertEquals("and has not landed yet", 0, flagRepo.addFlagCompletions)

        destroyViewModel(viewModel)
        advanceUntilIdle()

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            "the favourite must be created even though the user left immediately",
            1,
            flagRepo.addFlagCompletions,
        )
        assertEquals(4242, flagRepo.lastAddContext?.numreponse)
    }

    // ─── #779 — Topic poll vote slice ───────────────────────────────────────────

    @Test
    fun `single-choice selection is exclusive`() = runTest {
        val form = fakePollVoteForm()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[1], selected = true))

        assertEquals(setOf(form.choices[1]), loadedPollVote(viewModel).selectedChoices)
    }

    @Test
    fun `single-choice selected option can be deselected for a blank vote`() = runTest {
        val form = fakePollVoteForm()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = false))

        assertTrue(loadedPollVote(viewModel).selectedChoices.isEmpty())
    }

    @Test
    fun `multiple-choice selection refuses additions past the known limit`() = runTest {
        val form = fakePollVoteForm(multipleChoice = true, maxSelections = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        form.choices.forEach { choice ->
            viewModel.send(TopicIntent.UpdatePollSelection(choice, selected = true))
        }
        assertEquals(form.choices.take(2).toSet(), loadedPollVote(viewModel).selectedChoices)

        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = false))
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[2], selected = true))
        assertEquals(setOf(form.choices[1], form.choices[2]), loadedPollVote(viewModel).selectedChoices)
    }

    @Test
    fun `blank vote is refused while a choice remains selected`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()

        assertTrue(pollRepository.blankCalls.isEmpty())
        assertEquals(setOf(form.choices[0]), loadedPollVote(viewModel).selectedChoices)
        assertEquals(PollVotePhase.Idle, loadedPollVote(viewModel).phase)
    }

    @Test
    fun `blank vote uses the shared submitting refreshing and resync phases`() = runTest {
        val form = fakePollVoteForm()
        val submitGate = CompletableDeferred<Unit>()
        val refreshGate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply {
            gate = submitGate
        }
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form)),
            ),
            refreshTopicsToReturn = listOf(fakeTopic(1, 1, poll = fakePollResults())),
        ).apply {
            refreshHook = { _, _, _ -> refreshGate.await() }
        }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )

        viewModel.send(TopicIntent.SubmitBlankPollVote)
        runCurrent()

        assertEquals(1, pollRepository.blankCalls.size)
        assertTrue(pollRepository.calls.isEmpty())
        assertEquals(PollVotePhase.Submitting, loadedPollVote(viewModel).phase)

        submitGate.complete(Unit)
        runCurrent()

        assertEquals(PollVotePhase.Refreshing, loadedPollVote(viewModel).phase)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 1)), topicRepository.refreshCalls)

        refreshGate.complete(Unit)
        advanceUntilIdle()

        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(null, loaded.pollVote)
        assertTrue(loaded.topic.poll?.resultsAvailable == true)
        assertEquals(1, pollRepository.completedBlankCalls.size)
    }

    @Test
    fun `double submit starts one detached POST only`() = runTest {
        val form = fakePollVoteForm()
        val gate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository().apply { this.gate = gate }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        viewModel.send(TopicIntent.SubmitPollVote)
        runCurrent()

        assertEquals(1, pollRepository.calls.size)
        assertEquals(PollVotePhase.Submitting, loadedPollVote(viewModel).phase)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, pollRepository.completedCalls.size)
    }

    @Test
    fun `Accepted refreshes once to results and never reposts`() = runTest {
        val form = fakePollVoteForm().let { it.copy(choices = it.choices.take(2)) }
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted)
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form)),
            ),
            refreshTopicsToReturn = listOf(fakeTopic(1, 1, poll = fakePollResults())),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            userPreferencesRepository = FakeUserPreferencesRepository(topicUnansweredPollsExpanded = true),
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        advanceUntilIdle()

        assertEquals(1, pollRepository.calls.size)
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 1)), topicRepository.refreshCalls)
        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(null, loaded.pollVote)
        assertTrue(loaded.topic.poll?.resultsAvailable == true)
        assertTrue(loaded.pollJustVoted)
        assertTrue(pollRevealed(viewModel))
        assertFalse(pollRevealed(viewModel, manualExpanded = false))
    }

    @Test
    fun `AlreadyVoted refreshes once to results and never reposts`() = runTest {
        val form = fakePollVoteForm().let { it.copy(choices = it.choices.take(2)) }
        val pollRepository = FakePollVoteRepository(PollVoteResult.AlreadyVoted)
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form)),
            ),
            refreshTopicsToReturn = listOf(fakeTopic(1, 1, poll = fakePollResults())),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            userPreferencesRepository = FakeUserPreferencesRepository(topicUnansweredPollsExpanded = true),
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        advanceUntilIdle()

        assertEquals(1, pollRepository.calls.size)
        assertEquals(1, topicRepository.refreshCalls.size)
        assertEquals(null, (viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollVote)
        assertTrue((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertTrue(pollRevealed(viewModel))
        assertFalse(pollRevealed(viewModel, manualExpanded = false))
    }

    @Test
    fun `voted poll collapses on page change and stays collapsed on snapshot revisit`() = runTest {
        val results = fakeTopic(1, 2, poll = fakePollResults())
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(votingTopic()),
                flowOf(results.copy(page = 2)),
                flow { kotlinx.coroutines.awaitCancellation() },
            ),
            refreshTopicsToReturn = listOf(results),
        )
        val viewModel = pollVisitViewModel(repository)
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()
        assertTrue(pollRevealed(viewModel))

        viewModel.switchToPage(2)
        advanceUntilIdle()
        assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertFalse(pollRevealed(viewModel))
        viewModel.switchToPage(1)
        runCurrent()
        assertEquals(1, (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.page)
        assertFalse(pollRevealed(viewModel))
    }

    @Test
    fun `leaving during page grace cannot restore just voted on a quick return`() = runTest {
        val results = fakeTopic(1, 2, poll = fakePollResults())
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(
                flowsToReturn = listOf(
                    flowOf(votingTopic()),
                    flow { kotlinx.coroutines.awaitCancellation() },
                    flowOf(results),
                ),
                refreshTopicsToReturn = listOf(results),
            ),
        )
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()
        assertTrue(pollRevealed(viewModel))

        viewModel.switchToPage(2)
        runCurrent()
        val held = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(1, held.topic.page)
        assertFalse(held.pollJustVoted)
        viewModel.switchToPage(1)
        advanceUntilIdle()
        assertFalse(pollRevealed(viewModel))
    }

    @Test
    fun `explicit refresh clears just voted before GET even when GET fails`() = runTest {
        for (fails in listOf(false, true)) {
            val results = fakeTopic(1, 2, poll = fakePollResults())
            val repository = FakeTopicRepository(
                flowsToReturn = listOf(flowOf(votingTopic())),
                refreshTopicsToReturn = listOf(results, results),
            )
            val viewModel = pollVisitViewModel(repository)
            viewModel.send(TopicIntent.SubmitBlankPollVote)
            advanceUntilIdle()
            assertTrue(pollRevealed(viewModel))
            val refreshGate = CompletableDeferred<Unit>()
            repository.refreshHook = { _, _, _ ->
                refreshGate.await()
                if (fails) throw IOException("manual refresh offline")
            }

            viewModel.send(TopicIntent.Refresh)
            runCurrent()
            assertTrue(viewModel.state.value.isRefreshing)
            assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
            assertFalse(pollRevealed(viewModel))
            refreshGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(pollRevealed(viewModel))
            assertEquals(2, repository.refreshCalls.size)
        }
    }

    @Test
    fun `explicit refresh during a vote clears the visit without duplicating the results GET`() = runTest {
        for (phase in listOf(PollVotePhase.Submitting, PollVotePhase.Refreshing)) {
            val submitGate = CompletableDeferred<Unit>()
            val refreshGate = CompletableDeferred<Unit>()
            val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply { gate = submitGate }
            val repository = FakeTopicRepository(
                listOf(flowOf(votingTopic())),
                refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = fakePollResults())),
            ).apply { refreshHook = { _, _, _ -> refreshGate.await() } }
            val viewModel = pollVisitViewModel(repository, pollRepository = pollRepository)
            viewModel.send(TopicIntent.SubmitBlankPollVote)
            if (phase == PollVotePhase.Refreshing) submitGate.complete(Unit)
            runCurrent()
            assertEquals(phase, loadedPollVote(viewModel).phase)

            viewModel.send(TopicIntent.Refresh)
            runCurrent()

            assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
            assertEquals("explicit refresh must not interrupt the vote", phase, loadedPollVote(viewModel).phase)
            submitGate.complete(Unit)
            runCurrent()
            assertEquals(PollVotePhase.Refreshing, loadedPollVote(viewModel).phase)
            assertFalse(pollRevealed(viewModel))
            refreshGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(pollRevealed(viewModel))
            assertEquals(1, pollRepository.completedBlankCalls.size)
            assertEquals(1, repository.refreshCalls.size)
        }
    }

    @Test
    fun `numbered results preserve option labels that themselves start with a number`() = runTest {
        val initial = votingTopic()
        val form = requireNotNull(initial.pollVoteForm).let { original ->
            original.copy(choices = original.choices.map { it.copy(label = "1. ${it.label}") })
        }
        val results = fakePollResults().copy(
            options = listOf(
                PollOption("1. 1. Kotlin", votes = 8, percentage = 80f),
                PollOption("2. 1. Java", votes = 2, percentage = 20f),
            ),
        )
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(
                listOf(flowOf(initial.copy(poll = fakeVotingPoll(form), pollVoteForm = form))),
                refreshTopicsToReturn = listOf(initial.copy(poll = results, pollVoteForm = null)),
            ),
        )

        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()

        assertTrue((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertTrue(pollRevealed(viewModel))
    }

    @Test
    fun `replacement or disappearance of the poll clears just voted on the same page`() = runTest {
        val results = fakePollResults()
        val replacements = listOf(
            results.copy(question = "Un autre sondage ?"),
            results.copy(options = results.options.map { it.copy(text = "${it.text} changed") }),
            null,
        )
        for (poll in replacements) {
            val viewModel = pollVisitViewModel(
                FakeTopicRepository(
                    listOf(flowOf(votingTopic())),
                    refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = poll)),
                ),
            )

            viewModel.send(TopicIntent.SubmitBlankPollVote)
            advanceUntilIdle()

            assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
            assertFalse(pollRevealed(viewModel))
        }
    }

    @Test
    fun `account change clears just voted results`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"))
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(
                listOf(flowOf(votingTopic())),
                refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = fakePollResults())),
            ),
            authRepository = auth,
        )
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()
        assertTrue(pollRevealed(viewModel))

        auth.emit(AuthState.Authenticated("bob"))
        advanceUntilIdle()

        assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertFalse(pollRevealed(viewModel))
    }

    @Test
    fun `leaving a retained topic route clears just voted and a new route starts collapsed`() = runTest {
        val results = fakeTopic(1, 2, poll = fakePollResults())
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(listOf(flowOf(votingTopic())), refreshTopicsToReturn = listOf(results)),
        )
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()
        assertTrue(pollRevealed(viewModel))

        viewModel.onTopicRouteLeft()
        assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertFalse(pollRevealed(viewModel))
        val reopened = pollVisitViewModel(FakeTopicRepository(listOf(flowOf(results))))
        assertFalse(pollRevealed(reopened))
    }

    @Test
    fun `acceptance after leaving a retained route cannot restore just voted`() = runTest {
        val submitGate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply { gate = submitGate }
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(
                listOf(flowOf(votingTopic())),
                refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = fakePollResults())),
            ),
            pollRepository = pollRepository,
        )
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        runCurrent()
        viewModel.onTopicRouteLeft()
        submitGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, pollRepository.completedBlankCalls.size)
        assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertFalse(pollRevealed(viewModel))
    }

    @Test
    fun `accepted vote stays revealed during its refresh but leaving still wins over the late GET`() = runTest {
        val refreshGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            listOf(flowOf(votingTopic())),
            refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = fakePollResults())),
        ).apply {
            refreshHook = { _, _, _ -> refreshGate.await() }
        }
        val viewModel = pollVisitViewModel(repository)
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        runCurrent()

        assertEquals(PollVotePhase.Refreshing, loadedPollVote(viewModel).phase)
        assertTrue(loadedPollVote(viewModel).form.hashCheck.isBlank())
        assertTrue((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertTrue(pollRevealed(viewModel))
        viewModel.onTopicRouteLeft()
        refreshGate.complete(Unit)
        advanceUntilIdle()

        assertFalse((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertFalse(pollRevealed(viewModel))
    }

    @Test
    fun `local refilter keeps just voted results on the same page`() = runTest {
        val blacklist = FakeBlacklistRepository()
        val viewModel = pollVisitViewModel(
            FakeTopicRepository(
                listOf(flowOf(votingTopic())),
                refreshTopicsToReturn = listOf(fakeTopic(1, 2, poll = fakePollResults())),
            ),
            blacklistRepository = blacklist,
        )
        viewModel.send(TopicIntent.SubmitBlankPollVote)
        advanceUntilIdle()
        blacklist.block("troll")
        advanceUntilIdle()

        assertTrue((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertTrue(pollRevealed(viewModel))
    }

    @Test
    fun `typed vote failure keeps the selection and exposes its UI error`() = runTest {
        val form = fakePollVoteForm(multipleChoice = true)
        val pollRepository = FakePollVoteRepository(
            PollVoteResult.Failed(PollVoteFailureReason.TooManySelections),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        advanceUntilIdle()

        val pollVote = loadedPollVote(viewModel)
        assertEquals(setOf(form.choices[0]), pollVote.selectedChoices)
        assertEquals(PollVotePhase.Idle, pollVote.phase)
        assertEquals(PollVoteUiError.TooManySelections, pollVote.error)
    }

    @Test
    fun `network vote failure keeps the selection and exposes a network error`() = runTest {
        val form = fakePollVoteForm()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = FakePollVoteRepository(error = IOException("offline")),
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[1], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        advanceUntilIdle()

        val pollVote = loadedPollVote(viewModel)
        assertEquals(setOf(form.choices[1]), pollVote.selectedChoices)
        assertEquals(PollVoteUiError.Network, pollVote.error)
    }

    @Test
    fun `poll POST outlives a ViewModel destroyed mid-request`() = runTest {
        val form = fakePollVoteForm()
        val gate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply { this.gate = gate }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val topicRepository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))
        viewModel.send(TopicIntent.SubmitPollVote)
        runCurrent()
        assertEquals(1, pollRepository.calls.size)

        destroyViewModel(viewModel)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, pollRepository.completedCalls.size)
        assertTrue("a dead VM cannot start the result refresh", topicRepository.refreshCalls.isEmpty())
    }

    @Test
    fun `late vote result is ignored after a page change`() = runTest {
        val form = fakePollVoteForm()
        val gate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply { this.gate = gate }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 2, poll = fakeVotingPoll(form), pollVoteForm = form)),
                flowOf(fakeTopic(2, 2, title = "page two")),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))
        viewModel.send(TopicIntent.SubmitPollVote)
        runCurrent()

        viewModel.switchToPage(2)
        gate.complete(Unit)
        advanceUntilIdle()

        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(2, loaded.topic.page)
        assertEquals("page two", loaded.topic.title)
        assertEquals(null, loaded.pollVote)
        assertTrue(topicRepository.refreshCalls.isEmpty())
    }

    @Test
    fun `late vote result is ignored after an account change`() = runTest {
        val form = fakePollVoteForm()
        val gate = CompletableDeferred<Unit>()
        val auth = FakeAuthRepository(AuthState.Authenticated("alice"))
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted).apply { this.gate = gate }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val topicRepository = FakeTopicRepository(
            listOf(flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form))),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = auth,
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))
        viewModel.send(TopicIntent.SubmitPollVote)
        runCurrent()

        auth.emit(AuthState.Authenticated("bob"))
        gate.complete(Unit)
        advanceUntilIdle()

        val loaded = viewModel.state.value.mode as TopicUiState.Mode.Loaded
        assertEquals(null, loaded.pollVote)
        assertEquals(null, loaded.topic.pollVoteForm)
        assertTrue(topicRepository.refreshCalls.isEmpty())
    }

    @Test
    fun `background emission preserves selection when choice wire identities are unchanged`() = runTest {
        val initialForm = fakePollVoteForm()
        val emissions = MutableSharedFlow<Topic>(replay = 1).apply {
            tryEmit(fakeTopic(1, 1, poll = fakeVotingPoll(initialForm), pollVoteForm = initialForm))
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeStreamingTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        viewModel.send(TopicIntent.UpdatePollSelection(initialForm.choices[0], selected = true))

        val refreshedForm = initialForm.copy(
            hashCheck = "fedcba9876543210fedcba9876543210",
            choices = initialForm.choices.map { it.copy(id = "fresh-${it.id}", label = "${it.label} !") },
        )
        emissions.emit(fakeTopic(1, 1, poll = fakeVotingPoll(refreshedForm), pollVoteForm = refreshedForm))
        runCurrent()

        assertEquals(setOf(refreshedForm.choices[0]), loadedPollVote(viewModel).selectedChoices)

        val changedForm = refreshedForm.copy(
            choices = refreshedForm.choices.mapIndexed { index, choice ->
                if (index == 0) choice.copy(value = "changed") else choice
            },
        )
        emissions.emit(fakeTopic(1, 1, poll = fakeVotingPoll(changedForm), pollVoteForm = changedForm))
        runCurrent()
        assertTrue(loadedPollVote(viewModel).selectedChoices.isEmpty())
    }

    @Test
    fun `background emission does not erase an owned submitting phase`() = runTest {
        val initialForm = fakePollVoteForm()
        val emissions = MutableSharedFlow<Topic>(replay = 1).apply {
            tryEmit(fakeTopic(1, 1, poll = fakeVotingPoll(initialForm), pollVoteForm = initialForm))
        }
        val gate = CompletableDeferred<Unit>()
        val pollRepository = FakePollVoteRepository().apply { this.gate = gate }
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeStreamingTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
            externalScope = appScope,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(initialForm.choices[0], selected = true))
        viewModel.send(TopicIntent.SubmitPollVote)
        runCurrent()

        val refreshedForm = initialForm.copy(
            hashCheck = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            choices = initialForm.choices.map { it.copy(id = "new-${it.id}") },
        )
        emissions.emit(fakeTopic(1, 1, poll = fakeVotingPoll(refreshedForm), pollVoteForm = refreshedForm))
        runCurrent()

        val duringSubmit = loadedPollVote(viewModel)
        assertEquals(PollVotePhase.Submitting, duringSubmit.phase)
        assertEquals(setOf(refreshedForm.choices[0]), duringSubmit.selectedChoices)
        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `refresh failure after Accepted reports a stale view not a rejected vote`() = runTest {
        val form = fakePollVoteForm()
        val pollRepository = FakePollVoteRepository(PollVoteResult.Accepted)
        val topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(1, 1, poll = fakeVotingPoll(form), pollVoteForm = form)),
            ),
            refreshErrorToThrow = IOException("results offline"),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = topicRepository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            pollVoteRepository = pollRepository,
        )
        viewModel.send(TopicIntent.UpdatePollSelection(form.choices[0], selected = true))

        viewModel.send(TopicIntent.SubmitPollVote)
        advanceUntilIdle()

        val pollVote = loadedPollVote(viewModel)
        assertEquals(PollVotePhase.Idle, pollVote.phase)
        assertEquals(PollVoteUiError.RefreshFailedAfterAccepted, pollVote.error)
        assertTrue((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollJustVoted)
        assertEquals(setOf(form.choices[0]), pollVote.selectedChoices)
        assertTrue("the consumed form can never repost", pollVote.form.hashCheck.isBlank())
        assertEquals(1, pollRepository.calls.size)
        assertEquals(1, topicRepository.refreshCalls.size)
    }

    @Test
    fun `a moderationAlertFor request opens the alert once the entry page is loaded`() = runTest {
        val pages = MutableSharedFlow<Topic>()
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { loadGate = gate }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = FakeStreamingTopicRepository(pages),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
        )
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())

        pages.emit(fakeTopic(2, 2, posts = listOf(fakePost(42))))
        runCurrent()
        assertEquals(ModerationAlertUi.Loading, viewModel.state.value.moderationAlert)
        assertEquals(listOf(listOf(SAMPLE_CAT, SAMPLE_POST, 42, 2)), repository.loads)
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            ModerationAlertUi.Form(repository.alert as ModerationAlertState.Form),
            viewModel.state.value.moderationAlert,
        )
        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(42), awaitItem())
            expectNoEvents()
        }
        assertTrue(repository.sends.isEmpty())
        assertTrue(repository.joins.isEmpty())
    }

    @Test
    fun `moderationAlertFor is consumed after the first entry load`() = runTest {
        val entry = fakeTopic(2, 3, posts = listOf(fakePost(42)))
        val pages = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(entry), flowOf(entry.copy(page = 3)), flowOf(entry)),
            refreshTopicsToReturn = listOf(entry),
        )
        val repository = FakeModerationRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = pages,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
        )
        assertTrue(viewModel.state.value.moderationAlert is ModerationAlertUi.Form)
        viewModel.send(TopicIntent.DismissModerationAlert)

        viewModel.send(TopicIntent.Refresh)
        runCurrent()
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.switchToPage(3)
        runCurrent()
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.switchToPage(2)
        runCurrent()

        assertEquals(listOf(2, 3, 2), pages.calls.map { it.third })
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), pages.refreshCalls)
        assertNull(viewModel.state.value.moderationAlert)
        assertEquals(1, repository.loads.size)
    }

    @Test
    fun `moderationAlertFor with anonymous session lands on the post and emits the sign-in snackbar`() = runTest {
        val auth = FakeAuthRepository(AuthState.Anonymous)
        val repository = FakeModerationRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(42)))))),
            authRepository = auth,
            moderationRepository = repository,
        )

        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(42), awaitItem())
            assertEquals(TopicEffect.ModerationAlertSignInRequired, awaitItem())
            auth.emit(AuthState.Authenticated("xaat"))
            runCurrent()
            expectNoEvents()
        }
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())
    }

    @Test
    fun `moderationAlertFor whose post is absent from the page opens nothing`() = runTest {
        val pages = MutableSharedFlow<Topic>(replay = 1).apply {
            tryEmit(fakeTopic(2, 2, posts = listOf(fakePost(43))))
        }
        val repository = FakeModerationRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = FakeStreamingTopicRepository(pages),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
        )
        viewModel.effects.test {
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            viewModel.onLandingApplied(resolution)
            expectNoEvents()
        }
        assertNull(viewModel.state.value.moderationAlert)

        // The first terminal representation consumed both the absent landing and the alert trigger.
        pages.emit(fakeTopic(2, 2, posts = listOf(fakePost(42))))
        runCurrent()
        viewModel.effects.test {
            expectNoEvents()
        }
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())
    }

    @Test
    fun `moderationAlertFor loads the form with the resolved entry page`() = runTest {
        val repository = FakeModerationRepository()
        val search = FakeSearchRepository(pageToResolve = 76)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 42, resolveScrollToPage = true, moderationAlertFor = 42),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(76, 76, posts = listOf(fakePost(42)))))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
            searchRepository = search,
        )

        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 42)), search.resolveCalls)
        assertEquals(76, viewModel.state.value.request.page)
        assertEquals(listOf(listOf(SAMPLE_CAT, SAMPLE_POST, 42, 76)), repository.loads)
        assertTrue(viewModel.state.value.moderationAlert is ModerationAlertUi.Form)
    }

    @Test
    fun `moderationAlertFor is superseded by a page switch before the entry loads`() = runTest {
        val entryGate = CompletableDeferred<Unit>()
        val entry = fakeTopic(2, 3, posts = listOf(fakePost(42)))
        val repository = FakeModerationRepository()
        val pages = FakeTopicRepository(
            listOf(
                flow {
                    entryGate.await()
                    emit(entry)
                },
                flowOf(entry.copy(page = 3)),
                flowOf(entry),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = pages,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
        )

        viewModel.switchToPage(3)
        entryGate.complete(Unit)
        runCurrent()
        assertEquals(3, viewModel.state.value.request.page)
        viewModel.switchToPage(2)
        runCurrent()

        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())
    }

    @Test
    fun `moderationAlertFor on a cached page waits for the initial session`() = runTest {
        val authGate = CompletableDeferred<Unit>()
        val auth = object : AuthRepository by FakeAuthRepository(AuthState.Anonymous) {
            override fun observeAuthState(): Flow<AuthState> = flow {
                authGate.await()
                emit(AuthState.Authenticated("xaat"))
            }
        }
        val repository = FakeModerationRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(42)))))),
            authRepository = auth,
            moderationRepository = repository,
        )
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())
        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(42), awaitItem())
            expectNoEvents()
            authGate.complete(Unit)
            runCurrent()
            expectNoEvents()
        }

        assertTrue(viewModel.state.value.moderationAlert is ModerationAlertUi.Form)
        assertEquals(1, repository.loads.size)
    }

    @Test
    fun `moderationAlertFor waiting for auth cannot open on a newer page owner`() = runTest {
        val authGate = CompletableDeferred<Unit>()
        val auth = object : AuthRepository by FakeAuthRepository(AuthState.Anonymous) {
            override fun observeAuthState(): Flow<AuthState> = flow {
                authGate.await()
                emit(AuthState.Authenticated("xaat"))
            }
        }
        val entry = fakeTopic(2, 3, posts = listOf(fakePost(42)))
        val repository = FakeModerationRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = 42, moderationAlertFor = 42),
            topicRepository = FakeTopicRepository(listOf(flowOf(entry), flowOf(entry.copy(page = 3)))),
            authRepository = auth,
            moderationRepository = repository,
        )

        viewModel.switchToPage(3)
        authGate.complete(Unit)
        runCurrent()

        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(42), awaitItem())
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            expectNoEvents()
        }
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.loads.isEmpty())
    }

    @Test
    fun `moderationAlertFor supplies the entry target when scrollTo is absent`() = runTest {
        val repository = FakeModerationRepository()
        val search = FakeSearchRepository(pageToResolve = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, resolveScrollToPage = true, moderationAlertFor = 42),
            topicRepository = FakeTopicRepository(listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(42)))))),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            moderationRepository = repository,
            searchRepository = search,
        )

        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 42)), search.resolveCalls)
        assertTrue(viewModel.state.value.moderationAlert is ModerationAlertUi.Form)
        viewModel.effects.test {
            assertEquals(TopicEffect.ScrollToPost(42), awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `moderation load moves from loading to form with the displayed post context`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { loadGate = gate }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(ModerationAlertUi.Loading, viewModel.state.value.moderationAlert)
        gate.complete(Unit)
        runCurrent()
        assertEquals(
            ModerationAlertUi.Form(repository.alert as ModerationAlertState.Form),
            viewModel.state.value.moderationAlert,
        )
        assertEquals(listOf(listOf(SAMPLE_CAT, SAMPLE_POST, 42, 2)), repository.loads)
    }

    @Test
    fun `moderation submit sends draft once then closes and emits sent`() = runTest {
        val repository = FakeModerationRepository()
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertEquals(listOf(repository.alert to "Insultes"), repository.sends)
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test {
            assertEquals(
                TopicEffect.ModerationAlertCompleted(
                    ModerationAlertOutcome.Sent(FakeModerationRepository.SENT_MESSAGE),
                ),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `moderation join prompt confirms joins and closes`() = runTest {
        val prompt = ModerationAlertState.JoinPrompt("modo.php?cat=13", "join-token", null)
        val repository = FakeModerationRepository().apply {
            alert = prompt
            outcome = ModerationAlertOutcome.Joined(FakeModerationRepository.JOINED_MESSAGE)
        }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(ModerationAlertUi.JoinPrompt(prompt), viewModel.state.value.moderationAlert)
        viewModel.send(TopicIntent.JoinModerationAlert)
        assertEquals(listOf(prompt), repository.joins)
        assertTrue(repository.sends.isEmpty())
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test {
            assertEquals(
                TopicEffect.ModerationAlertCompleted(
                    ModerationAlertOutcome.Joined(FakeModerationRepository.JOINED_MESSAGE),
                ),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `moderation pending treated and unknown pages only expose information`() = runTest {
        val cases = listOf(
            // #293 — the UI carries HFR's own sentence verbatim, no string-resource mapping.
            ModerationAlertState.PendingMine(PENDING_MINE) to ModerationAlertUi.Info(PENDING_MINE),
            ModerationAlertState.PendingJoined(PENDING_JOINED) to ModerationAlertUi.Info(PENDING_JOINED),
            ModerationAlertState.TreatedMine(TREATED_MINE, "2026-09-05 17:27:28") to
                ModerationAlertUi.Info(TREATED_MINE, "2026-09-05 17:27:28"),
            ModerationAlertState.TreatedJoined(TREATED_JOINED, "2026-09-05 17:27:28") to
                ModerationAlertUi.Info(TREATED_JOINED, "2026-09-05 17:27:28"),
            ModerationAlertState.Unknown("unrelated page text") to ModerationAlertUi.Info("unrelated page text"),
        )
        for ((alert, expected) in cases) {
            val repository = FakeModerationRepository().apply { this.alert = alert }
            val viewModel = moderationViewModel(repository)
            viewModel.send(TopicIntent.RequestModerationAlert(42))
            assertEquals(expected, viewModel.state.value.moderationAlert)
            viewModel.send(TopicIntent.SubmitModerationAlert)
            viewModel.send(TopicIntent.JoinModerationAlert)
            assertTrue(repository.sends.isEmpty() && repository.joins.isEmpty())
        }
    }

    @Test
    fun `moderation network load error closes and emits topic feedback`() = runTest {
        val repository = FakeModerationRepository().apply { loadError = IOException("offline") }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test {
            assertEquals(TopicEffect.ModerationAlertFailed(HfrErrorKind.Network), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `moderation submit network error preserves the draft and clears busy state`() = runTest {
        val repository = FakeModerationRepository().apply { submitError = IOException("offline") }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertEquals(
            ModerationAlertUi.Form(repository.alert as ModerationAlertState.Form, "Insultes"),
            viewModel.state.value.moderationAlert,
        )
        viewModel.effects.test {
            assertEquals(TopicEffect.ModerationAlertFailed(HfrErrorKind.Network), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `moderation blank reason cannot submit`() = runTest {
        val repository = FakeModerationRepository()
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        viewModel.send(TopicIntent.UpdateModerationReason(" \n\t"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertTrue(repository.sends.isEmpty())
    }

    @Test
    fun `moderation dismissal cancels loading without reopening the sheet`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { loadGate = gate }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(ModerationAlertUi.Loading, viewModel.state.value.moderationAlert)
        assertEquals(1, repository.loads.size)
        viewModel.send(TopicIntent.DismissModerationAlert)
        assertNull(viewModel.state.value.moderationAlert)
        gate.complete(Unit)
        runCurrent()
        assertTrue(repository.loadCancelled)
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test { expectNoEvents() }
    }

    @Test
    fun `late noncancellable moderation GET cannot reopen a dismissed initial load`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { loadGate = gate }
        val noncancellable = object : ModerationRepository by repository {
            override suspend fun loadAlert(cat: Int, topicId: Int, numreponse: Int, page: Int): ModerationAlertState =
                withContext(NonCancellable) { repository.loadAlert(cat, topicId, numreponse, page) }
        }
        val viewModel = moderationViewModel(noncancellable)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(ModerationAlertUi.Loading, viewModel.state.value.moderationAlert)
        assertEquals(1, repository.loads.size)
        viewModel.send(TopicIntent.DismissModerationAlert)
        gate.complete(Unit)
        runCurrent()
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test { expectNoEvents() }
    }

    @Test
    fun `moderation double submit and reopening during a dismissed POST cannot duplicate it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { submitGate = gate }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertTrue((viewModel.state.value.moderationAlert as ModerationAlertUi.Form).submitting)
        viewModel.send(TopicIntent.DismissModerationAlert)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(1, repository.loads.size)
        assertEquals(1, repository.sends.size)
        gate.complete(Unit)
        runCurrent()
        assertNull(viewModel.state.value.moderationAlert)
        viewModel.effects.test { expectNoEvents() }
    }

    @Test
    fun `moderation form is discarded on account switch`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("xaat"))
        val repository = FakeModerationRepository()
        val viewModel = moderationViewModel(repository, auth)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        auth.emit(AuthState.Authenticated("other"))
        runCurrent()
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertNull(viewModel.state.value.moderationAlert)
        assertTrue(repository.sends.isEmpty())
    }

    @Test
    fun `moderation rejects anonymous and absent post intents but allows locked topics`() = runTest {
        val repository = FakeModerationRepository()
        val anonymous = moderationViewModel(repository, FakeAuthRepository(AuthState.Anonymous))
        anonymous.send(TopicIntent.RequestModerationAlert(42))
        val connected = moderationViewModel(repository)
        connected.send(TopicIntent.RequestModerationAlert(43))
        assertTrue(repository.loads.isEmpty())
        connected.send(TopicIntent.RequestModerationAlert(42))
        assertEquals(1, repository.loads.size)
    }

    @Test
    fun `moderation rejection becomes a terminal result without a success effect`() = runTest {
        val repository = FakeModerationRepository().apply { outcome = ModerationAlertOutcome.Rejected("Refus") }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        assertEquals(ModerationAlertUi.Result(repository.outcome), viewModel.state.value.moderationAlert)
        viewModel.effects.test { expectNoEvents() }
    }

    @Test
    fun `confirmed moderation POST survives destroying the viewmodel`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeModerationRepository().apply { submitGate = gate }
        val viewModel = moderationViewModel(repository)
        viewModel.send(TopicIntent.RequestModerationAlert(42))
        viewModel.send(TopicIntent.UpdateModerationReason("Insultes"))
        viewModel.send(TopicIntent.SubmitModerationAlert)
        destroyViewModel(viewModel)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, repository.submissionsCompleted)
        viewModel.effects.test { expectNoEvents() }
    }

    private fun moderationViewModel(
        repository: ModerationRepository,
        auth: AuthRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
    ): TopicViewModel = topicViewModel(
        request = topicRequest(page = 2),
        topicRepository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(fakeTopic(2, 2, posts = listOf(fakePost(42))).copy(canReply = false))),
        ),
        authRepository = auth,
        moderationRepository = repository,
    )

    private fun votingTopic(): Topic {
        val form = fakePollVoteForm().let { it.copy(choices = it.choices.take(2)) }
        return fakeTopic(1, 2, poll = fakeVotingPoll(form), pollVoteForm = form)
    }

    private fun pollVisitViewModel(
        repository: TopicRepository,
        pollRepository: PollVoteRepository = FakePollVoteRepository(PollVoteResult.Accepted),
        blacklistRepository: BlacklistRepository = FakeBlacklistRepository(),
        authRepository: AuthRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
    ): TopicViewModel = topicViewModel(
        request = topicRequest(page = 1),
        topicRepository = repository,
        authRepository = authRepository,
        pollVoteRepository = pollRepository,
        blacklistRepository = blacklistRepository,
        userPreferencesRepository = FakeUserPreferencesRepository(topicUnansweredPollsExpanded = true),
    )

    private fun pollRevealed(viewModel: TopicViewModel, manualExpanded: Boolean? = null): Boolean {
        val state = viewModel.state.value
        val loaded = state.mode as TopicUiState.Mode.Loaded
        return resolvePollRevealed(
            PollRevealInputs(
                manualExpanded = manualExpanded,
                pollsExpandedDefault = state.pollsExpandedDefault,
                expandUnansweredPolls = state.expandUnansweredPolls,
                pollVoteForm = loaded.topic.pollVoteForm,
                pollClosed = loaded.topic.poll?.closed == true,
                justVoted = loaded.pollJustVoted,
            ),
        )
    }

    private fun loadedPollVote(viewModel: TopicViewModel): PollVoteUiState =
        requireNotNull((viewModel.state.value.mode as TopicUiState.Mode.Loaded).pollVote)

    @Suppress("LongParameterList") // test factory mirroring the ViewModel's injected dependencies.
    private fun topicViewModel(
        request: TopicRequest,
        topicRepository: TopicRepository,
        authRepository: AuthRepository,
        userPreferencesRepository: UserPreferencesRepository = FakeUserPreferencesRepository(),
        deletePostRepository: DeletePostRepository = FakeDeletePostRepository(),
        moderationRepository: ModerationRepository = FakeModerationRepository(),
        pollVoteRepository: PollVoteRepository = FakePollVoteRepository(),
        blacklistRepository: BlacklistRepository = FakeBlacklistRepository(),
        authorRoleRepository: AuthorRoleRepository = FakeAuthorRoleRepository(),
        topicSearchRepository: TopicSearchRepository = FakeTopicSearchRepository(),
        searchRepository: SearchRepository = FakeSearchRepository(),
        flagRepository: FlagRepository = FakeFlagRepository(),
        draftStore: EditorDraftStore = VersionedEditorDraftStore(),
        postSourceRepository: PostSourceRepository = TestPostSourceRepository { error("Unexpected source request") },
        bbcodePreviewParser: BbcodePreviewParser = BbcodePreviewParser { error("Unexpected preview request") },
        // #1144 — stands in for the @ApplicationScope singleton. Its own SupervisorJob is NEVER
        // cancelled by the tests, exactly like the process-lifetime scope it mirrors, so a test that
        // destroys the ViewModel really does leave the detached mutation running.
        externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher()),
        // #895 étape 4 — a fresh handle per test ; the process-restore tests pass the SAME handle
        // to a second ViewModel to simulate death + recreation.
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        networkActions: NetworkActionRecorder = NetworkActionRecorder.None,
    ): TopicViewModel = TopicViewModel(
        request = request,
        savedStateHandle = savedStateHandle,
        topicRepository = topicRepository,
        authRepository = authRepository,
        userPreferencesRepository = userPreferencesRepository,
        deletePostRepository = deletePostRepository,
        moderationRepository = moderationRepository,
        pollVoteRepository = pollVoteRepository,
        blacklistRepository = blacklistRepository,
        authorRoleRepository = authorRoleRepository,
        topicSearchRepository = topicSearchRepository,
        searchRepository = searchRepository,
        flagRepository = flagRepository.also {
            if (it is FakeFlagRepository) it.auth = authRepository
        },
        draftStore = draftStore,
        postSourceRepository = postSourceRepository,
        bbcodePreviewParser = bbcodePreviewParser,
        externalScope = externalScope,
        networkActions = networkActions,
    ).also { it.setPageActive(true) }

    /**
     * #1144 — destroys [viewModel] the way the framework does when the screen leaves for good:
     * `ViewModelStore.clear()` is the public entry point that cancels `viewModelScope` and calls
     * `onCleared()`.
     */
    private fun destroyViewModel(viewModel: ViewModel) {
        val store = ViewModelStore()
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel as T
            },
        ).get(viewModel::class.java)
        store.clear()
    }

    private fun topicRequest(
        page: Int,
        scrollTo: Int? = null,
        forceRefresh: Boolean = false,
        resolveScrollToPage: Boolean = false,
        moderationAlertFor: Int? = null,
    ): TopicRequest = TopicRequest(
        cat = SAMPLE_CAT,
        post = SAMPLE_POST,
        page = page,
        scrollTo = scrollTo,
        forceRefresh = forceRefresh,
        resolveScrollToPage = resolveScrollToPage,
        moderationAlertFor = moderationAlertFor,
    )

    private fun flagResumeRequest(page: Int, scrollTo: Int): TopicRequest =
        topicRequest(page, scrollTo, forceRefresh = true).copy(resumeFlagReading = true)

    // ──────────────────────────────────────────────────────────────────────
    // #750 — untrusted-page resolution before the first load (email deep links)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `resolveScrollToPage resolves the real page before the first load (#750)`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(37, 39)) }))
        val search = FakeSearchRepository(pageToResolve = 37)
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = search,
        )
        // The probe must carry the full (cat, post, numreponse) tuple (numreponse is per-category).
        assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 4242)), search.resolveCalls)
        // The load targets the RESOLVED page, never the untrusted page=1 from the email link…
        assertEquals(37, repository.calls.single().third)
        // …and the resolved page becomes the real request everywhere (indicator, retry, highlight).
        assertEquals(37, viewModel.state.value.request.page)
        assertEquals(4242, viewModel.state.value.request.scrollTo)
    }

    @Test
    fun `resolveScrollToPage falls back to the link page when the probe fails (#750)`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 39)) }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = FakeSearchRepository(pageToResolve = null),
        )
        // Failed probe (null) → pre-#750 behaviour: the link's own page loads, nothing worse.
        assertEquals(1, repository.calls.single().third)
        assertEquals(1, viewModel.state.value.request.page)
    }

    @Test
    fun `leaving the tab during a link resolution loads the page on return only`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(39, 39)) }))
        val gate = CompletableDeferred<Unit>()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            searchRepository = FakeSearchRepository(pageToResolve = 39, resolveGate = gate),
        )

        viewModel.setPageActive(false)
        gate.complete(Unit)
        advanceUntilIdle()
        // The page GET carries the session and marks the topic read: never while the topic is hidden.
        assertTrue(repository.calls.isEmpty())

        viewModel.setPageActive(true)
        advanceUntilIdle()
        assertEquals(39, repository.calls.single().third)
        assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
        destroyViewModel(viewModel)
    }

    @Test
    fun `resolveScrollToPage without scrollTo is a plain load, no probe (#750)`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 1)) }))
        val search = FakeSearchRepository(pageToResolve = 5)
        topicViewModel(
            request = topicRequest(page = 1, resolveScrollToPage = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = search,
        )
        assertEquals(emptyList<Triple<Int, Int, Int>>(), search.resolveCalls)
        assertEquals(1, repository.calls.single().third)
    }

    @Test
    fun `resolveScrollToPage times out on a hung probe and falls back to the link page (#750)`() = runTest {
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(1, 39)) }))
        val hungSearch = object : SearchRepository {
            override suspend fun search(request: SearchRequest): SearchResultPage =
                throw UnsupportedOperationException("TopicViewModel never searches")

            override suspend fun resolveSearchResultPage(cat: Int, post: Int, numreponse: Int): Int? {
                // Degraded network: the probe never answers. withTimeoutOrNull(3 s) must cut it
                // (instantaneous under runTest's virtual clock) and degrade to the link page.
                kotlinx.coroutines.awaitCancellation()
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = 4242, resolveScrollToPage = true),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = hungSearch,
        )
        testScheduler.advanceUntilIdle()
        assertEquals(1, repository.calls.single().third)
        assertEquals(1, viewModel.state.value.request.page)
    }

    // ──────────────────────────────────────────────────────────────────────
    // #335 — manual pull-to-refresh
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `Refresh re-fetches in place, toggles isRefreshing, emits no nav-or-scroll effect (#335)`() = runTest {
        val loaded = fakeTopic(page = 2, totalPages = 5, title = "loaded")
        val refreshed = fakeTopic(page = 2, totalPages = 5, title = "refreshed")
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        repository.refreshHook = { _, _, _ -> gate.await() }

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.Refresh)
            assertTrue("the spinner shows while the refresh is in flight", viewModel.state.value.isRefreshing)
            assertEquals(TopicRefreshKind.Manual, viewModel.state.value.refreshKind)
            gate.complete(Unit)
            // A successful manual refresh keeps the reading position: no ScrollToEndOfPage and no
            // NavigateToLastPage (those are post-submit concerns, #200/#226).
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
        assertEquals("refreshed", (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title)
        assertEquals(1, repository.refreshCalls.size)
    }

    @Test
    fun same_page_missing_post_resolves_and_persists_the_new_anchor() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 3, posts = listOf(fakePost(100)))
        val oldAnchor = TopicScrollAnchor(index = 2, offset = 8)
        val newAnchor = TopicScrollAnchor(index = 14, offset = 31)
        val handle = SavedStateHandle()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(cached), flowOf(cached), flowOf(fakeTopic(3, 3)), flowOf(cached)),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            savedStateHandle = handle,
        )
        val alignment = TopicListAlignment().apply { onLandingApplied(page = 2) }
        viewModel.reportPageAnchor(oldAnchor)

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            alignment.synchronizeLanding(pending, canonicalPage = 2, isLoaded = true)
            assertFalse(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            assertEquals(2, repository.calls.size)
            assertEquals(true, repository.lastForceRefresh)

            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            viewModel.onLandingApplied(resolution)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            alignment.synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            val departure = newAnchor.takeIf { alignment.shouldPersist(canonicalPage = 2, isLoaded = true) }
            assertEquals(newAnchor, departure)
            departure?.let(viewModel::reportPageAnchor)
            assertEquals(newAnchor.index, handle.get<Int>("topic.anchorIndex"))
            assertEquals(newAnchor.offset, handle.get<Int>("topic.anchorOffset"))

            viewModel.switchToPage(3, departureAnchor = departure)
            val nextLanding = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(page = 3), nextLanding)
            viewModel.onLandingApplied(nextLanding)
            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToAnchor(newAnchor, page = 2), awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(2, 2, 3, 2), repository.calls.map { it.third })
    }

    @Test
    fun `a same-page citing post absent from cache returns to the tap anchor after reload (#1447)`() = runTest {
        val target = fakePost(777)
        val departure = TopicScrollAnchor(index = 3, offset = 17)
        val arrival = TopicScrollAnchor(index = 14, offset = 31)
        val reply = CompletableDeferred<Unit>()
        val cached = fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100, citedCount = 1)))
        val fresh = cached.copy(posts = cached.posts + target)
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(cached),
                flow {
                    reply.await()
                    emit(fresh)
                    emit(fresh)
                },
            ),
        ).apply { citingResult = Result.success(listOf(target)) }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
            searchRepository = FakeSearchRepository(pageToResolve = 2),
        )
        viewModel.send(TopicIntent.OnCitedBadgeClick(cached.posts.single()))
        advanceUntilIdle()
        viewModel.reportPageAnchor(departure)

        viewModel.effects.test {
            viewModel.send(TopicIntent.OnCitingPostClick(target, departureAnchor = departure))
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(2, repository.calls.size)
            assertEquals(true, repository.lastForceRefresh)
            expectNoEvents()
            reply.complete(Unit)
            advanceUntilIdle()
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(target.numreponse), landing)
            assertEquals(pending, viewModel.state.value.landing)
            viewModel.onLandingApplied(landing)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            viewModel.reportPageAnchor(arrival)

            assertTrue(viewModel.returnFromJump(arrival))
            assertEquals(TopicEffect.ScrollToAnchor(departure, page = 2), awaitItem())
            assertEquals(2, viewModel.state.value.request.page)
            assertFalse(viewModel.state.value.canReturnFromJump)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed same-page missing-post reload resolves against the retained page (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100)))
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flowOf(cached), flow { throw IOException("offline") }),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertEquals(2, repository.calls.size)
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            viewModel.onLandingApplied(resolution)
            val alignment = TopicListAlignment().apply {
                synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            }
            assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a same-page missing-post reload that throws after cache emission still settles (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2)
        var observations = 0
        val repository = FakeStreamingEmissionTopicRepository(
            source = flow {
                observations++
                emit(TopicPageEmission(cached, provisional = observations > 1))
                if (observations > 1) throw IOException("offline")
            },
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertEquals(2, observations)
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            assertFalse(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            viewModel.onLandingApplied(resolution)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(2, observations)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed manual refresh settles the missing-post reload it interrupted before cache (#1447)`() =
        assertFailedManualRefreshSettlesMissingPostReload(provisionalCache = false)

    @Test
    fun `a failed manual refresh settles the missing-post reload it interrupted after cache (#1447)`() =
        assertFailedManualRefreshSettlesMissingPostReload(provisionalCache = true)

    private fun assertFailedManualRefreshSettlesMissingPostReload(provisionalCache: Boolean) = runTest {
        val cached = fakeTopic(page = 2, totalPages = 3, posts = listOf(fakePost(100)))
        val reload = CompletableDeferred<Unit>()
        val refresh = CompletableDeferred<Unit>()
        var observations = 0
        var reloadCancelled = false
        val repository = FakeStreamingEmissionTopicRepository(
            source = flow {
                observations++
                if (observations == 1) {
                    emit(TopicPageEmission(cached, provisional = false))
                } else {
                    try {
                        if (provisionalCache) emit(TopicPageEmission(cached, provisional = true))
                        reload.await()
                        emit(TopicPageEmission(cached.copy(posts = listOf(fakePost(777))), provisional = false))
                    } finally {
                        reloadCancelled = true
                    }
                }
            },
        ).apply {
            refreshHook = { _, _, _ ->
                refresh.await()
                throw IOException("manual refresh offline")
            }
        }
        val handle = SavedStateHandle()
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            savedStateHandle = handle,
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(2, observations)
            assertEquals(provisionalCache, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            viewModel.send(TopicIntent.Refresh)
            assertTrue(reloadCancelled)
            assertEquals(pending, viewModel.state.value.landing)
            assertEquals(TopicRefreshKind.Manual, viewModel.state.value.refreshKind)
            expectNoEvents()

            refresh.complete(Unit)
            runCurrent()
            assertEquals(TopicEffect.RefreshFailed, awaitItem())
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(cached, loaded.topic)
            assertFalse(loaded.provisional)
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            viewModel.onLandingApplied(resolution)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            val alignment = TopicListAlignment().apply {
                synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            }
            assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            viewModel.reportPageAnchor(TopicScrollAnchor(index = 14, offset = 31))
            assertEquals(14, handle.get<Int>("topic.anchorIndex"))
            assertEquals(31, handle.get<Int>("topic.anchorOffset"))
            reload.complete(Unit)
            advanceUntilIdle()
            assertEquals(2, observations)
            assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.refreshCalls)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed submit refresh settles an interrupted missing-post reload before cache (#1447)`() =
        assertFailedSubmitRefreshSettlesMissingPostReload(provisionalCache = false)

    @Test
    fun `a failed submit refresh settles an interrupted missing-post reload after cache (#1447)`() =
        assertFailedSubmitRefreshSettlesMissingPostReload(provisionalCache = true)

    private fun assertFailedSubmitRefreshSettlesMissingPostReload(provisionalCache: Boolean) = runTest {
        val cached = fakeTopic(page = 2, totalPages = 3, posts = listOf(fakePost(100)))
        val reload = CompletableDeferred<Unit>()
        val refresh = CompletableDeferred<Unit>()
        var observations = 0
        var reloadCancelled = false
        val repository = FakeStreamingEmissionTopicRepository(
            source = flow {
                observations++
                when (observations) {
                    1 -> emit(TopicPageEmission(cached, provisional = false))
                    2 -> {
                        try {
                            if (provisionalCache) emit(TopicPageEmission(cached, provisional = true))
                            reload.await()
                            emit(TopicPageEmission(cached.copy(posts = listOf(fakePost(777))), provisional = false))
                        } finally {
                            reloadCancelled = true
                        }
                    }
                    else -> {
                        emit(TopicPageEmission(cached, provisional = true))
                        throw IOException("fallback offline")
                    }
                }
            },
        ).apply {
            refreshHook = { _, _, _ ->
                refresh.await()
                throw IOException("submit refresh offline")
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            val interrupted = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(2, observations)
            viewModel.applySubmitResult(targetPage = 2, scrollTo = 888)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertTrue("the submit replaces the jump landing", pending.id != interrupted.id)
            assertTrue(reloadCancelled)
            assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)
            expectNoEvents()

            refresh.complete(Unit)
            runCurrent()
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            val loaded = assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value)
            assertEquals(cached, loaded.topic)
            assertFalse("the failed fallback must release its provisional cache", loaded.provisional)
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            val acknowledgement = requireNotNull(viewModel.submitAcknowledgements.feedback.value)
            assertEquals(TopicAcknowledgement.Kind.Published, acknowledgement.kind)
            assertTrue(acknowledgement.refreshFailed)
            assertNull(acknowledgement.lastPage)
            viewModel.onLandingApplied(resolution)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            val alignment = TopicListAlignment().apply {
                synchronizeLanding(viewModel.state.value.landing, canonicalPage = 2, isLoaded = true)
            }
            assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
            reload.complete(Unit)
            advanceUntilIdle()
            assertEquals(3, observations)
            assertEquals(listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)), repository.refreshCalls)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a late failed replacement refresh cannot settle a newer same-page owner (#1447)`() = runTest {
        val refresh = CompletableDeferred<Unit>()
        val nextLoad = CompletableDeferred<Unit>()
        val cached = fakeTopic(2, 3, posts = listOf(fakePost(100)))
        var observations = 0
        val repository = FakeStreamingEmissionTopicRepository(
            source = flow {
                observations++
                when (observations) {
                    1 -> emit(TopicPageEmission(cached, provisional = false))
                    2 -> CompletableDeferred<Unit>().await()
                    else -> {
                        emit(TopicPageEmission(cached, provisional = true))
                        nextLoad.await()
                        emit(TopicPageEmission(cached.copy(posts = listOf(fakePost(888))), provisional = false))
                    }
                }
            },
        ).apply {
            refreshHook = { _, _, _ ->
                withContext(NonCancellable) { refresh.await() }
                throw IOException("obsolete manual refresh")
            }
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            viewModel.send(TopicIntent.Refresh)
            viewModel.send(TopicIntent.Retry)
            viewModel.goToPost(targetPage = 2, numreponse = 888)
            val pending = viewModel.state.value.landing
            refresh.complete(Unit)
            runCurrent()
            assertTrue(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            assertEquals(pending, viewModel.state.value.landing)
            expectNoEvents()
            nextLoad.complete(Unit)
            advanceUntilIdle()
            assertEquals(TopicEffect.ScrollToPost(888), awaitItem())
            assertEquals(3, observations)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a late missing-post reload failure cannot terminalize a newer owner (#1447)`() = runTest {
        val obsolete = CompletableDeferred<Unit>()
        val nextPage = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(fakeTopic(2, 3)),
                flow {
                    withContext(NonCancellable) { obsolete.await() }
                    throw IOException("offline")
                },
                flow {
                    nextPage.await()
                    emit(fakeTopic(3, 3))
                },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertEquals(2, repository.calls.size)
            viewModel.switchToPage(3)
            val pending = viewModel.state.value.landing
            advanceTimeBy(300)
            runCurrent()
            assertMode<TopicUiState.Mode.Loading>(viewModel.state.value)
            obsolete.complete(Unit)
            runCurrent()
            assertMode<TopicUiState.Mode.Loading>(viewModel.state.value)
            assertEquals(pending, viewModel.state.value.landing)
            expectNoEvents()
            nextPage.complete(Unit)
            advanceUntilIdle()
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToTop(page = 3), landing)
            viewModel.onLandingApplied(landing)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an empty same-page missing-post reload resolves once without retrying (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2)
        val repository = FakeTopicRepository(flowsToReturn = listOf(flowOf(cached), flow { }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertEquals(2, repository.calls.size)
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            viewModel.onLandingApplied(resolution)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(cached, assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).topic)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a same-page missing post waits for an existing provisional load (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100)))
        val reply = CompletableDeferred<Unit>()
        var observations = 0
        val repository = FakeStreamingEmissionTopicRepository(
            source = flow {
                observations++
                emit(TopicPageEmission(cached, provisional = true))
                reply.await()
                emit(TopicPageEmission(cached.copy(posts = listOf(fakePost(777))), provisional = false))
            },
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertTrue(viewModel.state.value.landing is TopicUiState.Landing.Pending)
            assertEquals(1, observations)
            expectNoEvents()
            reply.complete(Unit)
            advanceUntilIdle()
            assertEquals(TopicEffect.ScrollToPost(777), awaitItem())
            assertEquals(1, observations)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a same-page missing post waits for the LRU owner's first emission (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 3, posts = listOf(fakePost(100)))
        val reply = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(cached),
                flowOf(fakeTopic(3, 3)),
                flow {
                    reply.await()
                    emit(cached.copy(posts = listOf(fakePost(777))))
                },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.switchToPage(3)
            assertEquals(TopicEffect.ScrollToTop(page = 3), awaitItem())
            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToEndOfPage(page = 2), awaitItem())
            assertFalse(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            assertEquals(3, repository.calls.size)
            expectNoEvents()
            reply.complete(Unit)
            advanceUntilIdle()
            assertEquals(TopicEffect.ScrollToPost(777), awaitItem())
            assertEquals(3, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a newer same-page jump shares the pending reload without replaying the old landing (#1447)`() = runTest {
        val cached = fakeTopic(page = 2, totalPages = 2)
        val reply = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flowOf(cached),
                flow {
                    reply.await()
                    emit(cached.copy(posts = listOf(fakePost(777), fakePost(888))))
                },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.goToPost(targetPage = 2, numreponse = 777)
            viewModel.goToPost(targetPage = 2, numreponse = 888)
            val pending = viewModel.state.value.landing as TopicUiState.Landing.Pending
            assertEquals(2, repository.calls.size)
            reply.complete(Unit)
            advanceUntilIdle()
            val landing = awaitItem()
            assertEquals(TopicEffect.ScrollToPost(888), landing)
            viewModel.onLandingApplied(landing)
            assertEquals(TopicUiState.Landing.Applied(pending.id, page = 2), viewModel.state.value.landing)
            assertEquals(2, repository.calls.size)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a missing post stays pending provisionally then scrolls exactly once when terminal contains it (#1300)`() =
        runTest {
            val target = 777
            val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1).apply {
                tryEmit(
                    TopicPageEmission(
                        fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100))),
                        provisional = true,
                    ),
                )
            }
            val viewModel = topicViewModel(
                request = topicRequest(page = 2, scrollTo = target),
                topicRepository = FakeStreamingEmissionTopicRepository(emissions),
                authRepository = FakeAuthRepository(AuthState.Anonymous),
            )
            advanceUntilIdle()

            viewModel.effects.test {
                expectNoEvents()
                emissions.emit(
                    TopicPageEmission(
                        fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100), fakePost(target))),
                        provisional = false,
                    ),
                )
                assertEquals(TopicEffect.ScrollToPost(target), awaitItem())
                emissions.emit(
                    TopicPageEmission(
                        fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(target))),
                        provisional = false,
                    ),
                )
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a terminal page without the pending post resolves once without scrolling (#1300)`() = runTest {
        val target = 777
        val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1).apply {
            tryEmit(
                TopicPageEmission(
                    fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100))),
                    provisional = false,
                ),
            )
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = target),
            topicRepository = FakeStreamingEmissionTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        advanceUntilIdle()

        viewModel.effects.test {
            val resolution = awaitItem()
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), resolution)
            viewModel.onLandingApplied(resolution)
            val applied = viewModel.state.value.landing as TopicUiState.Landing.Applied
            assertEquals(2, applied.page)
            emissions.emit(
                TopicPageEmission(
                    fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100))),
                    provisional = false,
                ),
            )
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an LRU snapshot missing the post is transient for the new landing owner (#1300)`() = runTest {
        val target = 777
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(page = 1, totalPages = 2)) },
                flow { emit(fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(200)))) },
                flow { emit(fakeTopic(page = 1, totalPages = 2)) },
                flow { emit(fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(target)))) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.switchToPage(2)
            assertEquals(TopicEffect.ScrollToTop(2), awaitItem())
            viewModel.switchToPage(1)
            assertEquals(TopicEffect.ScrollToEndOfPage(1), awaitItem())

            // Page 2 activates its settled historical snapshot first. Its missing target must not
            // resolve the NEW owner: only the following terminal repository emission may decide.
            viewModel.goToPost(targetPage = 2, numreponse = target)
            assertEquals(TopicEffect.ScrollToPost(target), awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed refresh terminal cache emission resolves an absent landing (#1300)`() = runTest {
        val target = 777
        val cached = fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100)))
        val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1).apply {
            tryEmit(TopicPageEmission(cached, provisional = true))
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = target),
            topicRepository = FakeStreamingEmissionTopicRepository(emissions),
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )
        advanceUntilIdle()

        viewModel.effects.test {
            expectNoEvents()
            // The repository re-emits this cache row as terminal after the refresh failure.
            emissions.emit(TopicPageEmission(cached, provisional = false))
            assertEquals(TopicEffect.LandingResolvedWithoutScroll(page = 2), awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `navigation supersedes an absent landing before its terminal page arrives (#1300)`() = runTest {
        val staleReply = CompletableDeferred<Unit>()
        val target = 777
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow {
                    staleReply.await()
                    emit(fakeTopic(page = 2, totalPages = 3, posts = listOf(fakePost(100))))
                },
                flow { emit(fakeTopic(page = 3, totalPages = 3, posts = listOf(fakePost(target)))) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Anonymous),
        )

        viewModel.effects.test {
            viewModel.switchToPage(3)
            assertEquals(TopicEffect.ScrollToTop(3), awaitItem())
            staleReply.complete(Unit)
            advanceUntilIdle()
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a landing pending on a provisional page is dispatched by a manual refresh`() = runTest {
        val target = 777
        val emissions = MutableSharedFlow<TopicPageEmission>(replay = 1)
        assertTrue(
            emissions.tryEmit(
                TopicPageEmission(
                    fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100))),
                    provisional = true,
                ),
            ),
        )
        val repository = FakeStreamingEmissionTopicRepository(
            source = emissions,
            refreshTopicsToReturn = listOf(
                fakeTopic(page = 2, totalPages = 2, posts = listOf(fakePost(100), fakePost(target))),
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2, scrollTo = target),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        advanceUntilIdle()
        assertTrue(assertMode<TopicUiState.Mode.Loaded>(viewModel.state.value).provisional)

        viewModel.effects.test {
            viewModel.send(TopicIntent.Refresh)
            assertEquals(TopicEffect.ScrollToPost(target), awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a second Refresh while one is in flight is collapsed to a single network call (#335)`() = runTest {
        val loaded = fakeTopic(page = 2, totalPages = 5, title = "loaded")
        val refreshed = fakeTopic(page = 2, totalPages = 5, title = "refreshed")
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        repository.refreshHook = { _, _, _ -> gate.await() }

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.Refresh) // suspends in the hook → isRefreshing = true
        viewModel.send(TopicIntent.Refresh) // must be ignored: a refresh is already running
        assertEquals("the in-flight guard collapses a double pull to one fetch", 1, repository.refreshCalls.size)

        gate.complete(Unit)
        assertFalse(viewModel.state.value.isRefreshing)
    }

    @Test
    fun `Refresh failure keeps the current page and emits RefreshFailed (#335)`() = runTest {
        val loaded = fakeTopic(page = 2, totalPages = 5, title = "loaded")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshErrorToThrow = IOException("network"),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.Refresh)
            assertEquals(TopicEffect.RefreshFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(
            "the page on screen is unchanged after a failed refresh",
            "loaded",
            (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title,
        )
    }

    @Test
    fun `Refresh is a no-op while the page is still loading (#335)`() = runTest {
        // observeTopicPage never emits → state stays Loading; a pull-to-refresh must not fire.
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { }))
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.send(TopicIntent.Refresh)

        assertTrue("no refresh call while not loaded", repository.refreshCalls.isEmpty())
        assertFalse(viewModel.state.value.isRefreshing)
    }

    @Test
    fun `Refresh revealing a new page updates availablePages but emits no navigation effect (#335)`() = runTest {
        // A manual refresh must surface a grown page count WITHOUT yanking the user to the last page
        // (#226 NavigateToLastPage is a post-submit concern only).
        val loaded = fakeTopic(page = 2, totalPages = 5, title = "loaded")
        val refreshed = fakeTopic(page = 2, totalPages = 6, title = "refreshed")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.send(TopicIntent.Refresh)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals((1..6).toList(), viewModel.state.value.availablePages)
    }

    @Test
    fun `a delete cancelling an in-flight refresh clears isRefreshing (#335)`() = runTest {
        // The `finally { isRefreshing = false }` in refresh() exists precisely so another path
        // cancelling the refresh job mid-flight never strands the spinner. DeletePost →
        // refreshAfterDelete() does exactly that (loadJob?.cancel()). Pin that guarantee.
        val loaded = fakeTopic(
            page = 2,
            totalPages = 3,
            posts = listOf(fakePost(numreponse = 777, isEditable = true)),
        )
        val afterDelete = fakeTopic(page = 2, totalPages = 3, title = "after-delete")
        val gate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(afterDelete),
        )
        repository.refreshHook = { _, _, _ -> gate.await() }
        val deleteRepo = FakeDeletePostRepository(DeletePostResult.Success(deletedWholeTopic = false))

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            deletePostRepository = deleteRepo,
        )

        viewModel.send(TopicIntent.Refresh)
        assertTrue("the spinner shows while the manual refresh is in flight", viewModel.state.value.isRefreshing)

        // Let the post-delete refetch run to completion instead of suspending on the same gate.
        // The gated refresh recorded its call but never reached the refreshQueue dequeue, so the
        // `afterDelete` topic is still queued for refreshAfterDelete().
        repository.refreshHook = null
        viewModel.send(TopicIntent.DeletePost(777))

        assertFalse(
            "a delete cancelling the refresh must clear isRefreshing (finally guard)",
            viewModel.state.value.isRefreshing,
        )
        assertEquals(
            "the post-delete refetch lands the fresh page",
            "after-delete",
            (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.title,
        )
    }

    @Test
    fun `Refresh re-arms both adjacent prefetches (#335)`() = runTest {
        val loaded = fakeTopic(page = 2, totalPages = 5, title = "loaded")
        val refreshed = fakeTopic(page = 2, totalPages = 5, title = "refreshed")
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(loaded) }),
            refreshTopicsToReturn = listOf(refreshed),
        )

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        assertEquals(
            "the initial load warms both neighbours once",
            listOf(1, 3).map { Triple(SAMPLE_CAT, SAMPLE_POST, it) },
            repository.prefetches,
        )

        viewModel.send(TopicIntent.Refresh)

        assertEquals(
            "a manual refresh re-arms both warmups",
            listOf(1, 3, 1, 3).map { Triple(SAMPLE_CAT, SAMPLE_POST, it) },
            repository.prefetches,
        )
    }

    @Test
    fun `normal entry load does not emit ScrollToEndOfPage`() = runTest {
        // Regression guard: the bottom landing belongs to the post-submit path
        // (applySubmitResult). A normal navigation (cache-aside) must never emit it, even
        // when scrollTo is null, otherwise we would snap to the bottom on every back navigation.
        val topic = fakeTopic(page = 1, totalPages = 1, posts = listOf(fakePost(1)))
        val repository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(topic) }))

        val viewModel = topicViewModel(
            request = topicRequest(page = 1, scrollTo = null),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.state.test {
            // wait for Loaded so the effect channel had a chance to receive anything
            assertMode<TopicUiState.Mode.Loaded>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // The effects channel is BUFFERED ; if anything had been sent it would still be
        // there. tryReceive() is non-blocking so the assertion is deterministic.
        viewModel.effects.test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `applySubmitResult refresh failure falls back to the cache-aside path`() = runTest {
        // Resilience: a transient network blip on the post-submit force refresh must not strand
        // the user on an error screen. The ViewModel retains a failed-refresh acknowledgement (HFR
        // DID accept the post) then falls back to observeTopicPage so the cached page is shown
        // (without the new post — but with a Retry affordance) and must NOT re-emit a bottom
        // landing on that stale cache (post 100 is the pre-submit last post).
        val cachedTopic = fakeTopic(
            page = 2,
            totalPages = 5,
            posts = listOf(fakePost(100)),
        )
        val refreshGate = CompletableDeferred<Unit>()
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(flow { emit(cachedTopic) }, flow { emit(cachedTopic) }),
            refreshErrorToThrow = IOException("force refresh transient failure"),
        ).apply { refreshHook = { _, _, _ -> refreshGate.await() } }

        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )

        viewModel.effects.test {
            viewModel.applySubmitResult(targetPage = 2, scrollTo = null)
            assertEquals(TopicRefreshKind.PostSubmit, viewModel.state.value.refreshKind)

            refreshGate.complete(Unit)
            runCurrent()
            assertTrue(viewModel.submitAcknowledgements.feedback.value!!.refreshFailed)
            assertEquals(TopicRefreshKind.None, viewModel.state.value.refreshKind)
            // A bottom landing on the stale cache would surface here — nothing must.
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.state.test {
            val loaded = awaitItem()
            val mode = assertMode<TopicUiState.Mode.Loaded>(loaded)
            assertEquals(cachedTopic, mode.topic)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(
            "Refresh attempted once before falling back",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.refreshCalls,
        )
        assertEquals(
            "Entry load then the post-failure fallback both ride observeTopicPage",
            listOf(Triple(SAMPLE_CAT, SAMPLE_POST, 2), Triple(SAMPLE_CAT, SAMPLE_POST, 2)),
            repository.calls,
        )
    }

    @Test
    fun `canReturnFromJump mirrors the jump chain across push, unwind and manual switch (#782)`() = runTest {
        // #895 étape 4 (PR 2) — the screen's BackHandler is driven by this flag: enabled while
        // the in-VM jump chain has frames to unwind, disabled once it is empty or a MANUAL page
        // change invalidated it (browser-like).
        val repository = FakeTopicRepository(
            flowsToReturn = listOf(
                flow { emit(fakeTopic(2, 5)) },
                flow { emit(fakeTopic(3, 5)) },
                flow { emit(fakeTopic(2, 5)) },
                flow { emit(fakeTopic(3, 5)) },
                flow { emit(fakeTopic(4, 5)) },
            ),
        )
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = repository,
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
        )
        assertEquals(false, viewModel.state.value.canReturnFromJump)

        viewModel.goToPost(targetPage = 3, numreponse = 42)
        assertEquals(true, viewModel.state.value.canReturnFromJump)

        assertEquals(true, viewModel.returnFromJump())
        assertEquals(false, viewModel.state.value.canReturnFromJump)
        assertEquals("the unwind landed back on the departure page", 2, viewModel.state.value.request.page)

        // Re-arm a jump, then a MANUAL switch drops the whole chain (#782 browser-like rule).
        viewModel.goToPost(targetPage = 3, numreponse = 42)
        assertEquals(true, viewModel.state.value.canReturnFromJump)
        viewModel.switchToPage(4)
        assertEquals(false, viewModel.state.value.canReturnFromJump)
        assertEquals(false, viewModel.returnFromJump())
    }

    // ─── #986 — poser un favori sur un post ──────────────────────────────────────

    @Test
    fun `favorite state resolves before the menu can offer add or move (#986)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val flagRepo = FakeFlagRepository(favoriteResult = Result.success(true)).apply {
            resolveFavoriteGate = gate
        }
        val onPage = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.favoriteAtPostState.test {
            assertEquals(FavoriteAtPostState.Unknown, awaitItem())
            viewModel.resolveFavoriteAtPostState()
            assertEquals(FavoriteAtPostState.Resolving, awaitItem())
            gate.complete(Unit)
            assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, flagRepo.resolveFavoriteCalls)
    }

    @Test
    fun `existing favorite requires confirmation and cancel never calls addflag (#986)`() = runTest {
        val flagRepo = FakeFlagRepository(favoriteResult = Result.success(true))
        val onPage = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        assertEquals(FavoriteAtPostState.ConfirmingMove(onPage), viewModel.favoriteAtPostState.value)
        assertEquals(0, flagRepo.addFlagCalls)

        viewModel.cancelMoveFavorite()
        assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = true), viewModel.favoriteAtPostState.value)
        assertEquals(0, flagRepo.addFlagCalls)
    }

    @Test
    fun `confirming an existing favorite is the only path that calls addflag (#986)`() = runTest {
        val flagRepo = FakeFlagRepository(favoriteResult = Result.success(true))
        val onPage = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        viewModel.confirmMoveFavorite()
        advanceUntilIdle()

        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAdded, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, flagRepo.addFlagCalls)
        assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = true), viewModel.favoriteAtPostState.value)
    }

    @Test
    fun `failed favorite resolve stays unavailable and cannot call addflag (#986)`() = runTest {
        val flagRepo = FakeFlagRepository(favoriteResult = Result.failure(IOException("offline")))
        val onPage = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.Unavailable, viewModel.favoriteAtPostState.value)
        viewModel.requestAddFavoriteAtPost(onPage)
        assertEquals(0, flagRepo.addFlagCalls)
    }

    @Test
    fun `account change resets and cancels an in-flight favorite resolution (#986)`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val auth = FakeAuthRepository(AuthState.Authenticated("first"))
        val flagRepo = FakeFlagRepository(favoriteResult = Result.success(true)).apply {
            resolveFavoriteGate = gate
        }
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(flowsToReturn = listOf(flow { emit(fakeTopic(2, 3)) })),
            authRepository = auth,
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        assertEquals(FavoriteAtPostState.Resolving, viewModel.favoriteAtPostState.value)
        auth.emit(AuthState.Authenticated("second"))
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.Unknown, viewModel.favoriteAtPostState.value)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            "the first account result must stay ignored",
            FavoriteAtPostState.Unknown,
            viewModel.favoriteAtPostState.value,
        )
    }

    @Test
    fun `account change resets and ignores an in-flight favorite mutation (#986)`() = runTest {
        val addGate = CompletableDeferred<Unit>()
        val auth = FakeAuthRepository(AuthState.Authenticated("first"))
        val flagRepo = FakeFlagRepository().apply { addFlagGate = addGate }
        val onPage = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = auth,
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        assertEquals(FavoriteAtPostState.Adding(topicHadFavorite = false), viewModel.favoriteAtPostState.value)

        auth.emit(AuthState.Authenticated("second"))
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.Unknown, viewModel.favoriteAtPostState.value)
        addGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(FavoriteAtPostState.Unknown, viewModel.favoriteAtPostState.value)
        viewModel.effects.test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `detached favourite keeps the account that tapped add`() = runTest {
        val auth = FakeAuthRepository(AuthState.Authenticated("Alice"))
        val flags = FakeFlagRepository()
        val post = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(post))) }),
            ),
            authRepository = auth,
            flagRepository = flags,
            externalScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
        )
        advanceUntilIdle()
        viewModel.resolveFavoriteAtPostState()
        viewModel.requestAddFavoriteAtPost(post)
        assertEquals(FavoriteAtPostState.Adding(topicHadFavorite = false), viewModel.favoriteAtPostState.value)

        auth.emit(AuthState.Authenticated("Bob"))
        advanceUntilIdle()

        assertEquals("alice", flags.lastAddAccount)
        assertEquals(0, flags.addFlagCalls)
        assertEquals(FavoriteAtPostState.Unknown, viewModel.favoriteAtPostState.value)
    }

    @Test
    fun `post menu asks to move a favourite that appeared after opening it`() = runTest {
        val flags = FakeFlagRepository()
        val post = fakePost(numreponse = 42).copy(quoteRef = 2)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(post))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flags,
        )
        advanceUntilIdle()
        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = false), viewModel.favoriteAtPostState.value)

        flags.favoriteAtWrite = true
        viewModel.requestAddFavoriteAtPost(post)
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.ConfirmingMove(post), viewModel.favoriteAtPostState.value)
        assertEquals(0, flags.addFlagCalls)

        viewModel.confirmMoveFavorite()
        advanceUntilIdle()
        assertEquals(1, flags.addFlagCalls)
        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAdded, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `first favorite adds directly with the position HFR expects and emits Added (#986)`() = runTest {
        val flagRepo = FakeFlagRepository()
        val anchoredPost = fakePost(numreponse = 4242).copy(quoteRef = 24)
        val viewModel = topicViewModel(
            request = topicRequest(page = 7),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(7, 9, posts = listOf(anchoredPost))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        // quoteRef is HFR's OWN 1-based rank of this post inside its page: it is forwarded as-is,
        // never re-derived from a list index (the « Reprise du message précédent » recap that opens
        // pages 2+ is numbered ref=0 by HFR and consumes no rank).
        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = false), viewModel.favoriteAtPostState.value)
        viewModel.requestAddFavoriteAtPost(anchoredPost)
        advanceUntilIdle()

        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAdded, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, flagRepo.addFlagCalls)
        val context = flagRepo.lastAddContext
        assertEquals(4242, context?.numreponse)
        assertEquals(24, context?.ref)
        // The DISPLAYED topic's page, not request.page — see the ViewModel's comment.
        assertEquals(7, context?.page)
    }

    @Test
    fun `addFavoriteAtPost emits Failed when the repository refuses (#986)`() = runTest {
        val flagRepo = FakeFlagRepository(addResult = Result.failure(IllegalStateException("nope")))
        val onPage = fakePost(numreponse = 1).copy(quoteRef = 3)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        advanceUntilIdle()

        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAddFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `addFavoriteAtPost does nothing without a parseable ref (#986)`() = runTest {
        // Obfuscated md_*cryptlink toolbar or anonymous read: no rank, so no position to name.
        // The UI already hides the entry; the ViewModel refuses too rather than guessing.
        val flagRepo = FakeFlagRepository()
        val noRefPost = fakePost(numreponse = 1)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(noRefPost))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(noRefPost)
        advanceUntilIdle()

        assertEquals(0, flagRepo.addFlagCalls)
    }

    @Test
    fun `addFavoriteAtPost survives the SUBCAT_UNKNOWN sentinel instead of crashing (#986)`() = runTest {
        // Topic.subcat can be -1 (logged-out / prefetch row, or a cache predating subcat
        // persistence). FlagAddContext validates `subcat >= 0` with `require`, so building it
        // unprotected would throw IllegalArgumentException straight out of the coroutine. The
        // sentinel must degrade to a null subcat — HFR gets an empty `subcat=`, like delflag does.
        val flagRepo = FakeFlagRepository()
        val onPage = fakePost(numreponse = 77).copy(quoteRef = 5)
        val viewModel = topicViewModel(
            request = topicRequest(page = 4),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(4, 6, subcat = -1, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        advanceUntilIdle()

        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAdded, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(null, flagRepo.lastAddContext?.subcat)
    }

    @Test
    fun `addFavoriteAtPost contains invalid context construction inside the coroutine (#986)`() = runTest {
        val flagRepo = FakeFlagRepository()
        val onPage = fakePost(numreponse = 77).copy(quoteRef = 5)
        val viewModel = topicViewModel(
            // TopicRequest is fed by external routes and has no validation. A zero topic id must
            // become a failed add effect, never an exception escaping requestAddFavoriteAtPost.
            request = topicRequest(page = 4).copy(post = 0),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(4, 6, posts = listOf(onPage))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(onPage)
        advanceUntilIdle()

        viewModel.effects.test {
            assertEquals(TopicEffect.PostFavoriteAddFailed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, flagRepo.addFlagCalls)
        assertEquals(FavoriteAtPostState.Ready(topicHasFavorite = false), viewModel.favoriteAtPostState.value)
    }

    @Test
    fun `addFavoriteAtPost refuses a recap post, numbered ref 0 by HFR (#986)`() = runTest {
        // Pages 2+ open on a « Reprise du message précédent » recap that HFR numbers ref=0. A
        // favourite cannot be anchored on it, and FlagAddContext refuses ref < 1 — so the action must
        // never even reach the repository (gate Sol: the entry was offered and failed as a Toast).
        val flagRepo = FakeFlagRepository()
        val recap = fakePost(numreponse = 9).copy(quoteRef = 0)
        val viewModel = topicViewModel(
            request = topicRequest(page = 2),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(flow { emit(fakeTopic(2, 3, posts = listOf(recap))) }),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(recap)
        advanceUntilIdle()

        assertEquals(0, flagRepo.addFlagCalls)
    }

    @Test
    fun `addFavoriteAtPost refuses a post left over from a previous page (#986)`() = runTest {
        // Gate Sol r2 (BLOQUANT) : the menu sheet's selected post survives a Loaded→Loaded swap. If
        // the page changes while the sheet is open, acting would pair a STALE post with the CURRENT
        // page — a favourite filed at a position matching neither. The post is therefore resolved
        // inside the displayed page, and abandoned when absent. This test performs a real switch.
        val stalePost = fakePost(numreponse = 111).copy(quoteRef = 4)
        val freshPost = fakePost(numreponse = 222).copy(quoteRef = 1)
        val flagRepo = FakeFlagRepository()
        val viewModel = topicViewModel(
            request = topicRequest(page = 1),
            topicRepository = FakeTopicRepository(
                flowsToReturn = listOf(
                    flow { emit(fakeTopic(1, 5, posts = listOf(stalePost))) },
                    flow { emit(fakeTopic(2, 5, posts = listOf(freshPost))) },
                ),
            ),
            authRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
            flagRepository = flagRepo,
        )
        advanceUntilIdle()

        viewModel.switchToPage(2)
        advanceUntilIdle()
        assertEquals(2, (viewModel.state.value.mode as TopicUiState.Mode.Loaded).topic.page)

        // The sheet still holds page 1's post: the action must do nothing at all.
        viewModel.resolveFavoriteAtPostState()
        advanceUntilIdle()
        viewModel.requestAddFavoriteAtPost(stalePost)
        advanceUntilIdle()
        assertEquals(0, flagRepo.addFlagCalls)

        // A post of the page actually displayed goes through, anchored on that page.
        viewModel.requestAddFavoriteAtPost(freshPost)
        advanceUntilIdle()
        assertEquals(1, flagRepo.addFlagCalls)
        assertEquals(2, flagRepo.lastAddContext?.page)
        assertEquals(222, flagRepo.lastAddContext?.numreponse)
    }

    private fun fakePollVoteForm(
        multipleChoice: Boolean = false,
        maxSelections: Int? = if (multipleChoice) 2 else 1,
        hashCheck: String = "0123456789abcdef0123456789abcdef",
        choices: List<PollVoteChoice> = listOf(
            PollVoteChoice("sond1", "reponse", "1", "Kotlin"),
            PollVoteChoice("sond2", "reponse", "2", "Java"),
            PollVoteChoice("sond3", "reponse", "3", "Rust"),
        ),
    ): PollVoteForm = PollVoteForm(
        hashCheck = hashCheck,
        hiddenFields = mapOf("cat" to "$SAMPLE_CAT", "page" to "1", "numeropost" to "$SAMPLE_POST"),
        choices = if (multipleChoice) {
            choices.mapIndexed { index, choice -> choice.copy(name = "reponse${index + 1}", value = "1") }
        } else {
            choices
        },
        multipleChoice = multipleChoice,
        maxSelections = maxSelections,
    )

    private fun fakeVotingPoll(form: PollVoteForm): Poll = Poll(
        question = "Quel langage préférez-vous ?",
        options = form.choices.map { PollOption(it.label, votes = 0, percentage = 0f) },
        multipleChoice = form.multipleChoice,
        totalVotes = 0,
        hasVoted = false,
        resultsAvailable = false,
        maxSelections = form.maxSelections,
    )

    private fun fakeClosablePoll(form: PollVoteForm): Poll = fakeVotingPoll(form).copy(canClose = true)

    private fun fakePollResults(): Poll = Poll(
        question = "Quel langage préférez-vous ?",
        // HFR's RESULTS labels keep their ordinal; FORM labels do not (TopicPageParserTest).
        options = listOf(
            PollOption("1. Kotlin", votes = 8, percentage = 80f),
            PollOption("2. Java", votes = 2, percentage = 20f),
        ),
        multipleChoice = false,
        totalVotes = 10,
        hasVoted = true,
        resultsAvailable = true,
        maxSelections = 1,
    )

    private fun fakePost(
        numreponse: Int,
        isEditable: Boolean = false,
        author: String = "tester",
        citedCount: Int? = null,
    ): Post = Post(
        numreponse = numreponse,
        author = author,
        date = java.time.Instant.parse("2026-05-04T12:00:00Z"),
        content = PostContent(blocks = emptyList()),
        avatarUrl = null,
        isEditable = isEditable,
        isOwnPost = false,
        quotedAuthors = emptyList(),
        postIndex = null,
        citedCount = citedCount,
    )

    // #809 — a full drapeau for the SAMPLE topic, as FlagRepository.findFlag would resolve it.
    private fun fakeFlag(title: String = "fake flag"): Flag = Flag(
        cat = SAMPLE_CAT,
        subcat = SAMPLE_SUBCAT,
        topicId = SAMPLE_POST,
        title = title,
        totalPages = 10,
        replyCount = 42,
        type = FlagType.CYAN,
        hasUnread = true,
        lastReadPage = 7,
        lastPostReadId = 1234L,
        firstPostAuthor = "XaT",
        lastReplyAuthor = "XaTelitte",
        lastReplyAt = "2026-05-03 12:00",
    )

    private inline fun <reified T : TopicUiState.Mode> assertMode(state: TopicUiState): T {
        val mode = state.mode
        assertTrue("expected mode ${T::class.simpleName} but was ${mode::class.simpleName}", mode is T)
        return mode as T
    }

    companion object {
        // #293 — HFR's own sentences, as the parser hands them over.
        private const val PENDING_MINE =
            "Votre demande de modération sur ce message n'est pas encore traitée"
        private const val PENDING_JOINED =
            "La demande de modération sur ce message à laquelle vous vous êtes joint n'est pas encore traitée"
        private const val TREATED_MINE =
            "Votre demande de modération sur ce message a été traitée le 2026-09-05 17:27:28"
        private const val TREATED_JOINED =
            "Une demande de modération sur ce message a été traitée le 2026-09-05 17:27:28"
    }
}

private const val SAMPLE_CAT = 13
private const val SAMPLE_POST = 84_540
private const val SAMPLE_SUBCAT = 432

/** Share the complete Topic builder with the submit-feedback integration tests. */
@Suppress("LongParameterList") // test builder mirroring the Topic model's optional fields.
internal fun fakeTopic(
    page: Int,
    totalPages: Int,
    title: String = "fake",
    posts: List<Post> = emptyList(),
    subcat: Int = SAMPLE_SUBCAT,
    searchForm: TopicSearchForm? = null,
    poll: Poll? = null,
    pollVoteForm: PollVoteForm? = null,
): Topic = Topic(
    cat = SAMPLE_CAT,
    post = SAMPLE_POST,
    subcat = subcat,
    title = title,
    posts = posts,
    page = page,
    totalPages = totalPages,
    isFirstPostOwner = false,
    // Postable by default: the #292 delete gate requires it, and no VM test exercises a
    // read-only topic (the previous default was the Topic model's `false`, never asserted here).
    canReply = true,
    poll = poll,
    pollVoteForm = pollVoteForm,
    searchForm = searchForm,
)

/** Share the existing domain fakes with Compose tests of the real ViewModel-to-presenter path. */
internal fun submitFeedbackTestViewModel(
    repository: TopicRepository,
    searchResult: Topic? = null,
    request: TopicRequest = TopicRequest(cat = 13, post = 84_540, page = 2, scrollTo = null),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    authRepository: AuthRepository = FakeAuthRepository(AuthState.Authenticated("xaat")),
) = TopicViewModel(
    request = request,
    savedStateHandle = savedStateHandle,
    topicRepository = repository,
    authRepository = authRepository,
    userPreferencesRepository = FakeUserPreferencesRepository(),
    deletePostRepository = FakeDeletePostRepository(),
    moderationRepository = FakeModerationRepository(),
    pollVoteRepository = FakePollVoteRepository(),
    blacklistRepository = FakeBlacklistRepository(),
    authorRoleRepository = FakeAuthorRoleRepository(),
    topicSearchRepository = FakeTopicSearchRepository(searchResult),
    searchRepository = FakeSearchRepository(),
    flagRepository = FakeFlagRepository(),
    draftStore = VersionedEditorDraftStore(),
    postSourceRepository = TestPostSourceRepository { error("Unexpected source request") },
    bbcodePreviewParser = BbcodePreviewParser { error("Unexpected preview request") },
    externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
)

/**
 * #750 — canned page-resolution probe. [pageToResolve] null simulates a failed probe (network
 * error / timeout / unparsable redirect); [resolveCalls] records the exact tuples asked for.
 * `search` is unused by TopicViewModel and fails loudly if something starts calling it.
 */
private class FakeSearchRepository(
    private val pageToResolve: Int? = null,
    private val resolveGate: CompletableDeferred<Unit>? = null,
) : SearchRepository {
    val resolveCalls: MutableList<Triple<Int, Int, Int>> = mutableListOf()

    override suspend fun search(request: SearchRequest): SearchResultPage =
        throw UnsupportedOperationException("TopicViewModel never searches")

    override suspend fun resolveSearchResultPage(cat: Int, post: Int, numreponse: Int): Int? {
        resolveCalls += Triple(cat, post, numreponse)
        resolveGate?.await()
        return pageToResolve
    }
}

internal class FakeAuthRepository(initial: AuthState) : AuthRepository {
    private val state = MutableStateFlow(initial)

    /** Simulate a live auth change (login / logout) after the ViewModel has subscribed. */
    fun emit(value: AuthState) {
        state.value = value
    }

    override fun observeAuthState() = state.asStateFlow()
    override suspend fun login(pseudo: String, password: String) =
        error("login is not exercised by TopicViewModelTest")

    override suspend fun logout() = error("logout is not exercised by TopicViewModelTest")
}

private class FakeAuthorRoleRepository(
    private val staff: Map<String, AuthorRole> = emptyMap(),
    private val gate: CompletableDeferred<Map<String, AuthorRole>>? = null,
    private val error: Throwable? = null,
) : AuthorRoleRepository {
    var calls: Int = 0
        private set

    override suspend fun getStaff(): Map<String, AuthorRole> {
        calls++
        error?.let { throw it }
        return gate?.await() ?: staff
    }

    override suspend fun getRole(profileId: Int): AuthorRole? = null
}

private class FakeTopicRepository(
    flowsToReturn: List<Flow<Topic>>,
    private val refreshTopicsToReturn: List<Topic> = emptyList(),
    private val refreshErrorToThrow: Throwable? = null,
) : TopicRepository {
    private val queue = ArrayDeque(flowsToReturn)
    private val refreshQueue = ArrayDeque(refreshTopicsToReturn)
    val calls: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    val refreshCalls: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    val prefetches: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    val citingCalls: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    var citingResult: Result<List<Post>> = Result.success(emptyList())
    var citingGate: CompletableDeferred<Unit>? = null

    /**
     * Optional hook to suspend or fail inside `prefetch(...)`. Tests that need to
     * observe the in-flight prefetch (cancellation, hung network) install this
     * to gate the suspend until they're ready to assert. Default keeps the fake
     * fast: `prefetch` returns immediately after recording the call.
     */
    var prefetchHook: (suspend (cat: Int, post: Int, page: Int) -> Unit)? = null

    val cached = mutableMapOf<Int, MutableStateFlow<TopicPageEmission?>>()

    fun cache(topic: Topic, anonymous: Boolean = true) {
        cached.getValue(topic.page).value = TopicPageEmission(topic, provisional = true, anonymousCache = anonymous)
    }

    override fun observeCachedTopicPage(cat: Int, post: Int, page: Int): Flow<TopicPageEmission?> =
        cached.getOrPut(page) { MutableStateFlow(null) }

    var lastForceRefresh: Boolean? = null
        private set

    /** Optional cache/TTL model whose emissions depend on the actual forceRefresh argument. */
    var observeResponder: ((page: Int, forceRefresh: Boolean) -> Flow<TopicPageEmission>)? = null

    /**
     * Optional hook to suspend or fail inside `refreshTopicPage(...)` — symmetric with
     * [prefetchHook]. #335 pull-to-refresh tests install a `CompletableDeferred`-backed hook to
     * observe the in-flight `isRefreshing` window and assert anti-double-trigger (a second refresh
     * while the first is suspended must not issue a second call). Default keeps the fake fast.
     */
    var refreshHook: (suspend (cat: Int, post: Int, page: Int) -> Unit)? = null

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean): Flow<TopicPageEmission> {
        calls += Triple(cat, post, page)
        lastForceRefresh = forceRefresh
        val responder = observeResponder
        return if (responder != null) {
            responder(page, forceRefresh)
        } else {
            val flow = queue.removeFirstOrNull() ?: error("No more flows queued")
            // #877 — ordinary queued topics are terminal; provenance/TTL tests use the responder
            // or [FakeStreamingEmissionTopicRepository] to provide explicit emission flags.
            flow.map { TopicPageEmission(it, provisional = false) }
        }
    }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic {
        refreshCalls += Triple(cat, post, page)
        refreshHook?.invoke(cat, post, page)
        refreshErrorToThrow?.let { throw it }
        return refreshQueue.removeFirstOrNull()
            ?: error("No more refresh topics queued (issue #200 post-submit force fetch path)")
    }

    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> {
        citingCalls += Triple(cat, post, numreponse)
        citingGate?.await()
        return citingResult
    }

    override suspend fun prefetch(cat: Int, post: Int, page: Int) {
        prefetches += Triple(cat, post, page)
        prefetchHook?.invoke(cat, post, page)
    }
}

private class FakeDeletePostRepository(
    private val result: DeletePostResult = DeletePostResult.Success(deletedWholeTopic = false),
) : DeletePostRepository {
    val calls = mutableListOf<EditPostContext>()

    /** #1144 — when set, holds the POST in flight so a test can destroy the ViewModel mid-request. */
    var gate: CompletableDeferred<Unit>? = null

    /**
     * #1144 — contexts whose deletion ran PAST [gate], i.e. reached HFR instead of being aborted.
     * [calls] only says the call STARTED; this says it finished. That difference is the whole point:
     * a cancelled caller records an entry in [calls] and none here.
     */
    val completedCalls = mutableListOf<EditPostContext>()

    override suspend fun deletePost(context: EditPostContext): DeletePostResult {
        calls += context
        gate?.await()
        completedCalls += context
        return result
    }
}

/** #779 — one-shot detached poll mutation fake with an optional in-flight gate. */
private class FakePollVoteRepository(
    private val result: PollVoteResult = PollVoteResult.Failed(PollVoteFailureReason.UnexpectedResponse),
    private val error: Throwable? = null,
    // #1201 — outcome / gate / error for closePoll, independent of the vote knobs above.
    private val closeResult: PollCloseResult = PollCloseResult.Success,
    private val closeError: Throwable? = null,
) : PollVoteRepository {
    val calls = mutableListOf<Pair<PollVoteForm, Set<PollVoteChoice>>>()
    val completedCalls = mutableListOf<Pair<PollVoteForm, Set<PollVoteChoice>>>()
    val blankCalls = mutableListOf<PollVoteForm>()
    val completedBlankCalls = mutableListOf<PollVoteForm>()
    var gate: CompletableDeferred<Unit>? = null

    // #1201 — closePoll call log + gate so a test can observe the Closing frame.
    val closeCalls = mutableListOf<Pair<Int, Int>>()
    val completedCloseCalls = mutableListOf<Pair<Int, Int>>()
    var closeGate: CompletableDeferred<Unit>? = null

    override suspend fun submitPollVote(
        form: PollVoteForm,
        selectedChoices: Set<PollVoteChoice>,
    ): PollVoteResult {
        val call = form to selectedChoices
        calls += call
        gate?.await()
        error?.let { throw it }
        completedCalls += call
        return result
    }

    override suspend fun submitBlankVote(form: PollVoteForm): PollVoteResult {
        blankCalls += form
        gate?.await()
        error?.let { throw it }
        completedBlankCalls += form
        return result
    }

    override suspend fun closePoll(cat: Int, topicId: Int): PollCloseResult {
        val call = cat to topicId
        closeCalls += call
        closeGate?.await()
        closeError?.let { throw it }
        completedCloseCalls += call
        return closeResult
    }
}

/**
 * #809 — canned FlagRepository for the topic ViewModel. [flagToFind] is what `findFlag` resolves
 * (null = not flagged / anonymous), [removeResult] the removal outcome. Optional [findFlagGate] /
 * [removeFlagGate] hold the respective call in flight so a test can observe the Resolving / Removing
 * states and their anti double-press guard. The read APIs (`observe` / `refresh` / `clearSessionCache`)
 * fail loudly — the topic ViewModel must never touch them.
 */
private class FakeFlagRepository(
    private val flagToFind: Flag? = null,
    private val removeResult: Result<Unit> = Result.success(Unit),
    private val addResult: Result<Unit> = Result.success(Unit),
    var favoriteResult: Result<Boolean> = Result.success(false),
) : FlagRepository {
    lateinit var auth: AuthRepository
    var lastAddAccount: String? = null
    var lastRemoveAccount: String? = null
    var favoriteAtWrite = false
    var findFlagCalls = 0
    var removeFlagCalls = 0
    var lastRemovedFlag: Flag? = null
    var addFlagCalls = 0
    var lastAddContext: FlagAddContext? = null
    var resolveFavoriteCalls = 0
    var findFlagGate: CompletableDeferred<Unit>? = null
    var removeFlagGate: CompletableDeferred<Unit>? = null
    var resolveFavoriteGate: CompletableDeferred<Unit>? = null
    var addFlagGate: CompletableDeferred<Unit>? = null

    /**
     * #1144 — how many add / remove calls ran PAST their gate, i.e. actually reached HFR. The
     * `…Calls` counters above only prove the call STARTED; these prove it was not aborted mid-flight
     * when the ViewModel died.
     */
    var addFlagCompletions = 0
    var removeFlagCompletions = 0

    /** Gate #809 — when set, [findFlag] throws instead of returning (resolve failure path). */
    var findFlagError: Throwable? = null

    /** Review #809 — when set, [removeFlag] throws RAW (outside its Result contract). */
    var removeFlagError: Throwable? = null

    var resolveFavoriteError: Throwable? = null

    override fun observe(type: FlagType): Flow<FlagsResult> =
        error("TopicViewModel must not observe flags")

    override fun observeCached(type: FlagType): Flow<FlagsResult> =
        error("TopicViewModel must not observe cached flags")

    override suspend fun refresh(type: FlagType, expectedAccount: String?) =
        error("TopicViewModel must not refresh flags")

    override fun clearSessionCache() = error("TopicViewModel must not clear the flags cache")

    override suspend fun findFlag(cat: Int, topicId: Int): FlagLookup {
        findFlagCalls++
        findFlagGate?.await()
        findFlagError?.let { throw it }
        return flagToFind?.let(FlagLookup::Found) ?: FlagLookup.Absent
    }

    override suspend fun resolveFavorite(cat: Int, topicId: Int): Result<Boolean> {
        resolveFavoriteCalls++
        resolveFavoriteGate?.await()
        resolveFavoriteError?.let { throw it }
        return favoriteResult
    }

    override suspend fun addFlag(
        context: FlagAddContext,
        expectedAccount: String,
        allowMove: Boolean,
        allowMarkUnread: Boolean,
    ): Result<Unit> {
        lastAddAccount = expectedAccount
        if (!ownsMutation(expectedAccount)) return Result.failure(IllegalStateException("Account changed"))
        return if (favoriteAtWrite && !allowMove) {
            Result.failure(FavoriteMoveConfirmationRequired())
        } else {
            addFlagCalls++
            lastAddContext = context
            addFlagGate?.await()
            addFlagCompletions++
            addResult
        }
    }

    override suspend fun removeFlag(flag: Flag, expectedAccount: String): Result<Unit> {
        lastRemoveAccount = expectedAccount
        if (!ownsMutation(expectedAccount)) return Result.failure(IllegalStateException("Account changed"))
        removeFlagCalls++
        lastRemovedFlag = flag
        removeFlagGate?.await()
        removeFlagCompletions++
        removeFlagError?.let { throw it }
        return removeResult
    }

    private suspend fun ownsMutation(expectedAccount: String): Boolean =
        (auth.observeAuthState().first() as? AuthState.Authenticated)?.pseudo?.lowercase() == expectedAccount
}

private class FakeBlacklistRepository(
    blockedCanonicals: Set<String> = emptySet(),
) : BlacklistRepository {
    private val canonicals = MutableStateFlow(blockedCanonicals)

    override fun observeEntries(): Flow<List<BlacklistEntry>> =
        MutableStateFlow(canonicals.value.map { BlacklistEntry(it, it, 0L) })

    override fun observeBlockedCanonicals(): Flow<Set<String>> = canonicals

    // Mirror the real repository: the stored/observed keys are canonical, so block/unblock/isBlocked
    // canonicalise their raw-pseudo argument (a post author like "Alice" → "alice").
    override suspend fun isBlocked(pseudo: String): Boolean = canonicalizePseudo(pseudo) in canonicals.value

    override suspend fun block(pseudo: String) {
        canonicals.value = canonicals.value + canonicalizePseudo(pseudo)
    }

    override suspend fun unblock(pseudo: String) {
        canonicals.value = canonicals.value - canonicalizePseudo(pseudo)
    }
}

/**
 * Chantier C/B (#546) — intra-topic search fake. Returns [result] on `searchInTopic`, or throws
 * [error] when set, and records the request for assertions. For the next/previous navigation tests, a
 * [responder] (set after construction) maps each request to the reply (or throws), so a sequence of
 * fresh → step → step → end can be scripted from the request's `isStep` / `currentNum`.
 */
private class FakeTopicSearchRepository(
    private val result: Topic? = null,
    private val error: Throwable? = null,
) : TopicSearchRepository {
    val requests = mutableListOf<TopicSearchRequest>()

    /**
     * Optional per-request responder for the navigation tests. When set, it fully drives the reply
     * (returns a [Topic] or throws), letting a test script fresh/step/end from the request shape.
     */
    var responder: ((TopicSearchRequest) -> Topic)? = null

    /**
     * Optional gate to suspend inside `searchInTopic` so a test can hold the `transsearch` reply
     * in flight, drive a competing normal-load path, then release it to prove the stale-write guard.
     */
    var gate: (suspend () -> Unit)? = null

    /**
     * When `true`, the [gate] wait is run under [NonCancellable] so that cancelling [searchJob] (a
     * normal-load path taking over) does NOT short-circuit the await. The fake then truly returns its
     * (now stale) [result] AFTER the competing refresh — the only setup that actually exercises the
     * `generation != searchGeneration` guard in `submitSearch`. Without this the await is cancellable,
     * the reply is never produced, and the test would pass even with the guard removed.
     */
    var ignoreCancellation: Boolean = false

    override suspend fun searchInTopic(request: TopicSearchRequest): Topic {
        requests += request
        gate?.let { g -> if (ignoreCancellation) withContext(NonCancellable) { g() } else g() }
        responder?.let { return it(request) }
        error?.let { throw it }
        return result ?: error("FakeTopicSearchRepository has no result configured")
    }
}

private class FakeStreamingTopicRepository(
    private val source: Flow<Topic>,
) : TopicRepository {
    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean): Flow<TopicPageEmission> =
        source.map { TopicPageEmission(it, provisional = false) }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic {
        error("refreshTopicPage not used by ViewModel under test")
    }

    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        Result.success(emptyList())

    override suspend fun prefetch(cat: Int, post: Int, page: Int) {
        // no-op for streaming tests
    }
}

/**
 * #877 — streaming fake whose emissions carry an explicit [TopicPageEmission.provisional] flag,
 * for the provenance tests (cache emission held provisional, settled page confirmed).
 */
private class FakeStreamingEmissionTopicRepository(
    private val source: Flow<TopicPageEmission>,
    private val refreshTopicsToReturn: List<Topic> = emptyList(),
) : TopicRepository {
    private val refreshQueue = ArrayDeque(refreshTopicsToReturn)
    val prefetches = mutableListOf<Int>()
    val refreshCalls: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    var refreshHook: (suspend (cat: Int, post: Int, page: Int) -> Unit)? = null

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean): Flow<TopicPageEmission> =
        source

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic {
        refreshCalls += Triple(cat, post, page)
        refreshHook?.invoke(cat, post, page)
        return refreshQueue.removeFirstOrNull() ?: error("No refresh topic queued (#877 ensureSearchForm)")
    }

    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        Result.success(emptyList())

    override suspend fun prefetch(cat: Int, post: Int, page: Int) {
        prefetches += page
    }
}

/**
 * No-op preferences fake for the topic ViewModel tests. Only [observeTopicTopBarAutoHide]
 * (build 89 follow-up), [observeTopicPageFabs] (#383), [observeTopicPollsExpanded] (#456),
 * [observeTopicUnansweredPollsExpanded] (#1170), [observeTopicSignatures] (#330),
 * [observeTopicFullWidthPosts] (#884) and
 * [observeTopicEgoQuoteEnabled]/[observeTopicEgoPostEnabled] (#874), plus
 * [observeWritingSurfacePreset] (#806) are read by [TopicViewModel] — everything else returns
 * the DataStore default so the fake stays a thin stand-in. The relevant values are
 * constructor-injectable so tests can assert they reach state.
 */
// Internal (not private) so QuickReplyViewModelTest reuses the single fake of this wide interface.
@Suppress("LongParameterList") // one constructor knob per observed pref — grows with TopicViewModel's reads.
internal class FakeUserPreferencesRepository(
    private val topicTopBarAutoHide: Boolean = false,
    private val topicPageFabs: Boolean = true,
    private val topicPollsExpanded: Boolean = false,
    private val topicUnansweredPollsExpanded: Boolean = false,
    private val topicSignatures: Boolean = false,
    // #884 — full-width posts; false mirrors the production default (historical card inset).
    private val topicFullWidthPosts: Boolean = false,
    private val topicEgoQuoteEnabled: Boolean = true,
    private val topicEgoPostEnabled: Boolean = true,
    private val confirmBeforePosting: Boolean = false,
    // #805 — quote rendering in the composer; false mirrors the production default (inline BBCode).
    private val quoteCardsEnabled: Boolean = false,
    // #951 — writing-surface preset; FULL_EDITOR mirrors the production default (the
    // quick-reply sheet is experimental opt-in).
    private val writingSurfacePreset: WritingSurfacePreset = WritingSurfacePreset.FULL_EDITOR,
) : UserPreferencesRepository {
    override fun observeEditorPreviewPositions(): Flow<Map<EditorPreviewKey, Float>> =
        MutableStateFlow(emptyMap())

    override suspend fun setEditorPreviewPosition(key: EditorPreviewKey, sourceDp: Float) = Unit

    override fun observeProxyConfig(): Flow<ProxyConfig> = MutableStateFlow(ProxyConfig())

    override suspend fun saveProxyConfig(config: ProxyConfig) = Unit

    override fun readProxyConfigForNetworkBootstrap(): ProxyConfig = ProxyConfig()

    override fun observeIgnoreTopicCache(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setIgnoreTopicCache(enabled: Boolean) = Unit

    override fun observeFlagsGroupByCategory(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setFlagsGroupByCategory(enabled: Boolean) = Unit

    override fun observeFlagsHideReadCategories(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setFlagsHideReadCategories(enabled: Boolean) = Unit

    override fun observeFlagsPerTabOverride(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setFlagsPerTabOverride(enabled: Boolean) = Unit

    override fun observeFlagsViewSettings(type: FlagType): Flow<FlagsViewSettings> =
        MutableStateFlow(FlagsViewSettings())

    override suspend fun setFlagsGroupByCategoryForType(type: FlagType, enabled: Boolean) = Unit

    override suspend fun setFlagsHideReadCategoriesForType(type: FlagType, enabled: Boolean) = Unit

    override suspend fun setFlagsUnreadOnlyForType(type: FlagType, enabled: Boolean) = Unit
    override suspend fun setFlagsMarkerStyle(style: MarkerStyle) = Unit
    override suspend fun setFlagsSingleLineTitle(enabled: Boolean) = Unit
    override suspend fun setFlagsCategoryBandStyle(style: CategoryBandStyle) = Unit
    override suspend fun setFlagsMarkerBorder(enabled: Boolean) = Unit
    override suspend fun setFlagsTextStyle(style: ForumRowTextStyle) = Unit
    override suspend fun setFlagsUnreadTitles(weight: UnreadTitleWeight) = Unit
    override suspend fun setFlagsShowLoadingBar(enabled: Boolean) = Unit
    override fun observeAvatarAppearance(): Flow<AvatarAppearance> = MutableStateFlow(AvatarAppearance())
    override suspend fun setAvatarBorder(enabled: Boolean) = Unit
    override suspend fun setFlagsPlusLusIndicatorStyle(style: PlusLusIndicatorStyle) = Unit
    override suspend fun setFlagsGlyphStyle(style: FlagGlyphStyle) = Unit

    override fun observeThemeMode(): Flow<ThemeMode> = MutableStateFlow(ThemeMode.SYSTEM)

    override suspend fun setThemeMode(mode: ThemeMode) = Unit

    override fun observeThemeColorPreferences(): Flow<ThemeColorPreferences> =
        MutableStateFlow(ThemeColorPreferences())

    override suspend fun setThemeColorPreferences(preferences: ThemeColorPreferences) = Unit

    override fun observeTopicTopBarAutoHide(): Flow<Boolean> = MutableStateFlow(topicTopBarAutoHide)

    override suspend fun setTopicTopBarAutoHide(enabled: Boolean) = Unit

    // #312 — confirm-before-posting is irrelevant to TopicViewModel; stubbed at its default.
    override fun observeConfirmBeforePosting(): Flow<Boolean> = MutableStateFlow(confirmBeforePosting)

    override suspend fun setConfirmBeforePosting(enabled: Boolean) = Unit

    override fun observeQuoteCardsEnabled(): Flow<Boolean> = MutableStateFlow(quoteCardsEnabled)

    override suspend fun setQuoteCardsEnabled(enabled: Boolean) = Unit

    override fun observeWritingSurfacePreset(): Flow<WritingSurfacePreset> =
        MutableStateFlow(writingSurfacePreset)

    override suspend fun setWritingSurfacePreset(preset: WritingSurfacePreset) = Unit

    // #1128 — keep interface fakes aligned with the shared image-selector preference.
    private val imagePickerMode = MutableStateFlow(ImagePickerMode.DEFAULT)

    override fun observeImagePickerMode(): Flow<ImagePickerMode> = imagePickerMode

    override fun observeEditorShortcut(): Flow<EditorShortcut> = MutableStateFlow(EditorShortcut.NONE)

    override suspend fun setEditorShortcut(shortcut: EditorShortcut) = Unit

    override suspend fun setImagePickerMode(mode: ImagePickerMode) {
        imagePickerMode.value = mode
    }

    override fun observeShowDtSection(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setShowDtSection(enabled: Boolean) = Unit

    override fun observeSyncPrivateMessagesWriteEnabled(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setSyncPrivateMessagesWriteEnabled(enabled: Boolean) = Unit

    override fun observeFlagsAutoRefresh(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setFlagsAutoRefresh(enabled: Boolean) = Unit

    override fun observeTopicPageFabs(): Flow<Boolean> = MutableStateFlow(topicPageFabs)

    override suspend fun setTopicPageFabs(enabled: Boolean) = Unit

    override fun observeMpUnreadBadge(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setMpUnreadBadge(enabled: Boolean) = Unit

    override fun observeTopicPollsExpanded(): Flow<Boolean> = MutableStateFlow(topicPollsExpanded)

    override suspend fun setTopicPollsExpanded(enabled: Boolean) = Unit

    override fun observeTopicUnansweredPollsExpanded(): Flow<Boolean> =
        MutableStateFlow(topicUnansweredPollsExpanded)

    override suspend fun setTopicUnansweredPollsExpanded(enabled: Boolean) = Unit

    override fun observeTopicSignatures(): Flow<Boolean> = MutableStateFlow(topicSignatures)

    override suspend fun setTopicSignatures(enabled: Boolean) = Unit

    override fun observeFoldLongQuotes(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setFoldLongQuotes(enabled: Boolean) = Unit

    override fun observeTopicFullWidthPosts(): Flow<Boolean> = MutableStateFlow(topicFullWidthPosts)

    override suspend fun setTopicFullWidthPosts(enabled: Boolean) = Unit

    private val postActions = MutableStateFlow(PostActionPreferences())

    override fun observePostActions(): Flow<PostActionPreferences> = postActions

    override suspend fun setPostActionPlacement(placement: PostActionPlacement) {
        postActions.value = postActions.value.copy(placement = placement)
    }

    override suspend fun setPostActionFormat(format: PostActionFormat) {
        postActions.value = postActions.value.copy(format = format)
    }

    override suspend fun setQuotesReplaceReply(enabled: Boolean) {
        postActions.value = postActions.value.copy(quotesReplaceReply = enabled)
    }

    override fun observeTopicEgoQuoteEnabled(): Flow<Boolean> = MutableStateFlow(topicEgoQuoteEnabled)

    override suspend fun setTopicEgoQuoteEnabled(enabled: Boolean) = Unit

    override fun observeTopicEgoPostEnabled(): Flow<Boolean> = MutableStateFlow(topicEgoPostEnabled)

    override suspend fun setTopicEgoPostEnabled(enabled: Boolean) = Unit

    override fun observeShowScrollbar(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setShowScrollbar(enabled: Boolean) = Unit

    override fun observeNavBarLabels(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setNavBarLabels(enabled: Boolean) = Unit

    override fun observeFunnyEmptyState(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setFunnyEmptyState(enabled: Boolean) = Unit

    override fun observeFlagsScrollTopOnTopicReturn(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setFlagsScrollTopOnTopicReturn(enabled: Boolean) = Unit

    override fun observeStartScreen(): Flow<StartScreenPreference> =
        MutableStateFlow(StartScreenPreference())

    override suspend fun setStartScreen(preference: StartScreenPreference) = Unit

    // #459 — upload provider / imgur Client-ID are irrelevant to TopicViewModel; default stubs.
    override fun observeUploadProvider(): Flow<UploadProviderId> =
        MutableStateFlow(UploadProviderId.DIBERIE)

    override suspend fun setUploadProvider(provider: UploadProviderId) = Unit

    override fun observeImgurClientId(): Flow<String> = MutableStateFlow("")

    override suspend fun setImgurClientId(clientId: String) = Unit

    override fun observeEditorImageInsert(): Flow<EditorImageInsert> =
        MutableStateFlow(EditorImageInsert.REDUCED)

    override suspend fun setEditorImageInsert(mode: EditorImageInsert) = Unit

    // #287 — reading display presets are irrelevant to TopicViewModel; stubbed at defaults.
    override fun observeDisplayDensity(): Flow<DisplayDensity> = MutableStateFlow(DisplayDensity.COMFORT)

    override suspend fun setDisplayDensity(density: DisplayDensity) = Unit

    override fun observeFontScale(): Flow<FontScalePreference> = MutableStateFlow(FontScalePreference.M)

    override suspend fun setFontScale(scale: FontScalePreference) = Unit

    override fun observePostLineSpacing() = MutableStateFlow(PostLineSpacing.NORMAL)

    override suspend fun setPostLineSpacing(spacing: PostLineSpacing) = Unit

    override fun observeAppLauncherIcon(): Flow<AppLauncherIcon> =
        MutableStateFlow(AppLauncherIcon.CLASSIC)

    override suspend fun setAppLauncherIcon(icon: AppLauncherIcon) = Unit

    private val neighbourImagePreload = MutableStateFlow(NeighbourImagePreload.DEFAULT)

    override fun observeNeighbourImagePreload() = neighbourImagePreload

    override suspend fun setNeighbourImagePreload(mode: NeighbourImagePreload) {
        neighbourImagePreload.value = mode
    }

    override fun observePostImageMaxWidth(): Flow<PostImageMaxWidth> =
        MutableStateFlow(PostImageMaxWidth.DEFAULT)

    override suspend fun setPostImageMaxWidth(width: PostImageMaxWidth) = Unit

    override fun observePostImageCorners(): Flow<PostImageCorners> =
        MutableStateFlow(PostImageCorners.DEFAULT)

    override suspend fun setPostImageCorners(corners: PostImageCorners) = Unit

    // #989 — délimiteur du picker : non exercé ici, présent pour satisfaire l'interface.
    override fun observeSmileyPickerDecoration(): Flow<SmileyPickerDecoration> =
        flowOf(SmileyPickerDecoration.NONE)

    override suspend fun setSmileyPickerDecoration(decoration: SmileyPickerDecoration) = Unit

    override fun observeDebugBoundsOverlay(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setDebugBoundsOverlay(enabled: Boolean) = Unit

    override fun observeHideSystemNavBar(): Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setHideSystemNavBar(enabled: Boolean) = Unit

    override fun observeImmersiveBackButton(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setImmersiveBackButton(enabled: Boolean) = Unit

    override fun observeImmersiveNavBarReveal(): Flow<ImmersiveNavBarReveal> =
        MutableStateFlow(ImmersiveNavBarReveal.MANUAL)

    override suspend fun setImmersiveNavBarReveal(mode: ImmersiveNavBarReveal) = Unit
    override fun observeAlwaysAskLinkApp(): Flow<Boolean> = MutableStateFlow(false)
    override suspend fun setAlwaysAskLinkApp(enabled: Boolean) = Unit

    // #1132 — Forum flag-filter preference is irrelevant to the topic surfaces; default ALL stub.
    private val menusCollapsed = MutableStateFlow(false)
    private val stickyCollapsed = MutableStateFlow(false)

    override fun observeForumCategoryMenusCollapsed(): Flow<Boolean> = menusCollapsed
    override suspend fun setForumCategoryMenusCollapsed(collapsed: Boolean) {
        menusCollapsed.value = collapsed
    }

    override fun observeForumCategoryStickyTopicsCollapsed(): Flow<Boolean> = stickyCollapsed
    override suspend fun setForumCategoryStickyTopicsCollapsed(collapsed: Boolean) {
        stickyCollapsed.value = collapsed
    }

    override fun observeForumCategoryFlagFilter(): Flow<CategoryFlagFilter> =
        MutableStateFlow(CategoryFlagFilter.ALL)

    override suspend fun setForumCategoryFlagFilter(filter: CategoryFlagFilter) = Unit
}

private class TestPostSourceRepository(private val response: suspend () -> PostSourceResult) : PostSourceRepository {
    val calls = mutableListOf<Pair<Int, Int>>()
    var cancelled = 0

    override suspend fun getPostSource(cat: Int, numreponse: Int): Result<PostSourceResult> {
        calls += cat to numreponse
        return try {
            Result.success(response())
        } catch (cancellation: CancellationException) {
            cancelled++
            throw cancellation
        }
    }
}

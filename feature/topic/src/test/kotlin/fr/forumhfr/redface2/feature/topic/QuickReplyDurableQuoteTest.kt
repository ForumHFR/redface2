package fr.forumhfr.redface2.feature.topic

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsClock
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsLog
import fr.forumhfr.redface2.core.domain.editor.EditorDraftKey
import fr.forumhfr.redface2.core.domain.editor.EditorDraftSession
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.AttemptOutcome
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.AttemptStatus
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.BeginAttemptResult
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.Draft
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.DraftOffer
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore.StoreWriteResult
import fr.forumhfr.redface2.core.domain.editor.EditorSessionResources
import fr.forumhfr.redface2.core.domain.editor.EditorSubmissionState
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.UnreadableInlineQuoteRequestException
import fr.forumhfr.redface2.core.domain.editor.VersionedEditorDraftStore
import fr.forumhfr.redface2.core.domain.write.ReplyRepository
import fr.forumhfr.redface2.core.domain.write.TopicReplyQuoteMaterializer
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.model.write.ReplyContext
import fr.forumhfr.redface2.core.model.write.ReplyForm
import fr.forumhfr.redface2.core.model.write.ReplyFormOptions
import fr.forumhfr.redface2.core.model.write.ReplySubmitResult
import fr.forumhfr.redface2.core.ui.editor.EditorErrors
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** #1553: only the shared durable row can request or retire an inline quote. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickReplyDurableQuoteTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val instances = mutableListOf<QuickReplyViewModel>()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() {
        instances.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun `old pending Bundle coordinates cannot seed a request or GET`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("ordinary body"))
        val saved = SavedStateHandle(mapOf("quickReply.pendingQuotes" to intArrayOf(101, 1, -1, 0)))
        val sheet = scenario.open(saved)
        advanceUntilIdle()
        assertEquals("ordinary body", sheet.state.value.text.text)
        assertTrue(sheet.state.value.legacyQuoteRequestDropped)
        assertFalse(saved.contains("quickReply.pendingQuotes"))
        assertTrue(sheet.state.value.pendingQuotes.isEmpty())
        assertTrue(scenario.fetches.isEmpty())
        assertNull(scenario.pending)
    }

    @Test
    fun `Astra m3 old saver only propagates a dropped flag without coordinates`() = runTest {
        val scenario = Scenario()
        val launch = checkNotNull(QuickReplyLaunchSaver.restore(
            listOf(23, 401, 35421, 1, true, 1, 101, -1, "alice", "old preview", false),
        ))
        val sheet = scenario.create()
        sheet.onSheetAttached(launch.request.page, launch.initialQuotes, restored = true,
            legacyQuoteRequestDropped = launch.legacyQuoteRequestDropped)
        runCurrent()
        assertTrue(sheet.state.value.pendingQuotes.isEmpty())
        assertTrue(scenario.fetches.isEmpty())
        assertNull(scenario.pending)
        assertEquals(0, scenario.store.writes)
        assertTrue(sheet.state.value.legacyQuoteRequestDropped)
    }

    @Test
    fun `obsolete delivered marker cannot suppress a new durable request`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val sheet = scenario.open(SavedStateHandle(mapOf("quickReply.deliveredQuotes" to "101:false")))
        runCurrent()
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", sheet.state.value.text.text)
        assertEquals(listOf(101), scenario.fetches)
        assertNull(scenario.pending)
    }

    @Test
    fun `a malformed full quote is inserted once and its request is consumed`() = runTest {
        val prefill = "[quotemsg=101,1,5]abc [quotemsg=7,1,2] def[/quotemsg]"
        val scenario = Scenario().apply { quotePrefill = prefill }
        scenario.enqueue()
        assertEquals(scenario.request, scenario.pending)

        val sheet = scenario.open()
        runCurrent()

        val expected = "$prefill[/quotemsg]\n"
        assertEquals(expected, sheet.state.value.text.text)
        assertEquals(expected, scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `delivery commits body and request removal before autosave then ignores an old delivered marker`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("typed during GET"))
        scenario.quoteGate?.complete(Unit)
        runCurrent() // No 750ms debounce: delivery itself must be durable.
        assertEquals("typed during GET\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertTrue(sheet.state.value.pendingQuotes.isEmpty())
        sheet.onTextChanged(TextFieldValue("quote deliberately deleted"))
        advanceTimeBy(751)
        runCurrent()
        sheet.viewModelScope.cancel()
        val restored = scenario.open(SavedStateHandle(mapOf(
            "quickReply.deliveredQuotes" to "101:false",
            "quickReply.pendingQuotes" to intArrayOf(101, 1, -1, 0),
        )))
        advanceUntilIdle()
        assertEquals("quote deliberately deleted", restored.state.value.text.text)
        assertEquals(listOf(101), scenario.fetches)
        assertNull(scenario.pending)
    }

    @Test
    fun `ignore quote awaits durable removal and cannot replay an old pending Bundle`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.offline = true
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("keep this body"))
        runCurrent()
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertTrue(sheet.state.value.canIgnorePendingQuote)
        scenario.store.saveFailure = IOException("disk")
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertEquals(scenario.request, scenario.pending)
        assertFalse(sheet.state.value.canSubmit)
        scenario.store.saveFailure = null
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertNull(scenario.pending)
        assertEquals("keep this body", scenario.body)
        assertTrue(sheet.state.value.canSubmit)
        val writesAfterIgnore = scenario.store.writes
        advanceUntilIdle()
        assertEquals(writesAfterIgnore, scenario.store.writes)
        sheet.onTextChanged(TextFieldValue("keep this body continued"))
        advanceUntilIdle()
        assertTrue(scenario.store.loadOffers("tester", scenario.key).isEmpty())
        sheet.viewModelScope.cancel()
        scenario.offline = false
        val restored = scenario.open(SavedStateHandle(mapOf("quickReply.pendingQuotes" to intArrayOf(101, 1, -1, 0))))
        advanceUntilIdle()
        assertTrue(restored.state.value.pendingQuotes.isEmpty())
        assertEquals(listOf(101, 101), scenario.fetches)
        assertEquals("keep this body continued", restored.state.value.text.text)
        assertNull(restored.state.value.restorableDraft)
    }

    @Test
    fun `ignoring an offered body preserves the request and waits for its write before GET`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered body"))
        scenario.enqueue()
        val sheet = scenario.open()
        runCurrent()
        assertEquals("offered body", sheet.state.value.restorableDraft)
        assertTrue(scenario.fetches.isEmpty())
        scenario.store.saveFailure = IOException("disk")
        sheet.onDraftDiscardRequested()
        runCurrent()
        assertEquals("offered body", sheet.state.value.restorableDraft)
        assertEquals("offered body", scenario.body)
        assertEquals(scenario.request, scenario.pending)
        assertTrue(scenario.fetches.isEmpty())
        scenario.store.saveFailure = null
        val saved = CompletableDeferred<Unit>()
        scenario.store.saveReturnGate = saved
        scenario.quoteGate = CompletableDeferred()
        sheet.onDraftDiscardRequested()
        runCurrent()
        assertTrue(scenario.fetches.isEmpty())
        assertEquals("", scenario.body)
        assertEquals(scenario.request, scenario.pending)
        saved.complete(Unit)
        runCurrent()
        assertNull(sheet.state.value.restorableDraft)
        assertEquals(listOf(101), scenario.fetches)
        assertEquals(scenario.request, scenario.pending)
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `restoring the offered body retains typing and starts quote delivery only after the choice`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("older body"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("live body"))
        advanceUntilIdle()
        assertEquals("live body", scenario.body)
        assertEquals("older body", sheet.state.value.restorableDraft)
        assertTrue(scenario.fetches.isEmpty())
        assertFalse(sheet.state.value.canSubmit)
        sheet.onDraftRestoreRequested()
        runCurrent()
        assertEquals("live body\n\nolder body\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `Astra m2 dormant request makes no form GET until durable acknowledgement succeeds`() = runTest {
        val scenario = Scenario()
        val token = scenario.uncertain()
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onSubmitClicked()
        sheet.onSubmitConfirmed(null)
        assertTrue(sheet.state.value.hasDormantQuote)
        assertEquals(0, scenario.formFetches)
        assertTrue(scenario.fetches.isEmpty())
        assertFalse(sheet.state.value.canSubmit)
        scenario.store.finishFailure = IOException("disk")
        sheet.onDormantQuoteResumed()
        runCurrent()
        assertEquals(token, scenario.store.entries[scenario.key]?.attempt?.token)
        assertEquals(scenario.request, scenario.pending)
        assertTrue(scenario.fetches.isEmpty())
        scenario.store.finishFailure = null
        scenario.quoteGate = CompletableDeferred()
        sheet.onDormantQuoteResumed()
        runCurrent()
        assertNull(scenario.store.entries[scenario.key]?.attempt)
        assertEquals(scenario.request, scenario.pending)
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertEquals("uncertain body\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `ignoring a dormant quote preserves the unresolved attempt and its uncertainty`() = runTest {
        val scenario = Scenario()
        val token = scenario.uncertain()
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.quotesDelivered.test {
            sheet.onPendingQuoteIgnored()
            runCurrent()
            expectNoEvents()
        }
        assertNull(scenario.pending)
        assertEquals(token, scenario.store.entries[scenario.key]?.attempt?.token)
        assertEquals(AttemptStatus.UNCERTAIN, scenario.store.entries[scenario.key]?.attempt?.status)
        assertTrue(sheet.state.value.submission is EditorSubmissionState.Uncertain)
        assertEquals(EditorErrors.uncertain, sheet.state.value.submitError)
        assertTrue(scenario.fetches.isEmpty())
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `failed delivery keeps the request and retry reconciles tags without another GET`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        scenario.store.saveFailure = IOException("disk")
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertEquals(scenario.request, scenario.pending)
        assertFalse(sheet.state.value.canSubmit)
        assertEquals(EditorErrors.draftSaveFailed, sheet.state.value.submitError)
        scenario.store.saveFailure = null
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertNull(scenario.pending)
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `a concurrent row change blocks delivery and reloads the durable request before retry`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        val other = EditorDraftSession(scenario.store, scenario.key)
        other.load()
        other.save(Draft("body from another surface"))
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertTrue(sheet.state.value.quoteStorageUnavailable)
        assertFalse(sheet.state.value.canSubmit)
        assertEquals(scenario.request, scenario.pending)
        assertEquals("body from another surface", scenario.body)
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertEquals("body from another surface", sheet.state.value.restorableDraft)
        sheet.onDraftDiscardRequested() // Preserve the live quoted body, discard only the offer.
        runCurrent()
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `sheet Q consumed elsewhere during GET then Conflict and Reload clears request and unlocks send`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("typed during GET"))
        val other = EditorDraftSession(scenario.store, scenario.key)
        other.load()
        assertTrue(other.consumeInlineQuoteRequest(scenario.request) is StoreWriteResult.Written)
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        val current = sheet.state.value.text
        assertEquals("typed during GET\n\n[quotemsg=101]quote[/quotemsg]\n", current.text)
        assertTrue(sheet.state.value.quoteStorageUnavailable)
        assertFalse(sheet.state.value.canSubmit)
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertTrue(sheet.state.value.pendingQuotes.isEmpty())
        assertEquals(current, sheet.state.value.text)
        assertFalse(sheet.state.value.quoteStorageUnavailable)
        assertNull(sheet.state.value.submitError)
        assertTrue(sheet.state.value.canSubmit)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `typing while the committed delivery returns cannot restore the consumed request`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        val committed = CompletableDeferred<Unit>()
        scenario.store.saveReturnGate = committed
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertNull(scenario.pending)
        assertFalse(sheet.state.value.canSubmit)
        val continued = sheet.state.value.text.text + "typed while saving"
        sheet.onTextChanged(TextFieldValue(continued))
        committed.complete(Unit)
        advanceUntilIdle()
        assertEquals(continued, scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `manual quote tags typed during GET are reconciled without duplicate insertion`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        val manual = "[quotemsg=101]quote[/quotemsg]\nmy text"
        sheet.onTextChanged(TextFieldValue(manual))
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertEquals(manual, scenario.body)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `death before delivery resumes only the durable request`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        sheet.viewModelScope.cancel()
        scenario.quoteGate = null
        val restored = scenario.open()
        runCurrent()
        assertEquals(listOf(101, 101), scenario.fetches)
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", restored.state.value.text.text)
        assertNull(scenario.pending)
    }

    @Test
    fun `unreadable request exposes reload without any GET or draft write`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.store.loadFailure = UnreadableInlineQuoteRequestException()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("must not overwrite"))
        sheet.onSubmitClicked()
        advanceUntilIdle()
        assertTrue(sheet.state.value.quoteStorageUnavailable)
        assertEquals(EditorErrors.unreadableQuoteRequest, sheet.state.value.submitError)
        assertEquals(scenario.request, scenario.pending)
        assertTrue(scenario.fetches.isEmpty())
        assertEquals(0, scenario.formFetches)
        assertEquals(1, scenario.store.writes) // Only the original entry gesture.
        scenario.store.loadFailure = null
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertFalse(sheet.state.value.quoteStorageUnavailable)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `ED88 card launch stays armed without inline delivery despite a changed preference`() = runTest {
        val scenario = Scenario()
        val card = QuoteSelection(QuoteLocator(1, 101, null), "alice", "preview")
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened(listOf(card))
            runCurrent()
            sheet.onPendingQuoteIgnored()
            advanceUntilIdle()
            expectNoEvents()
        }
        assertEquals(listOf(card), sheet.state.value.quotes)
        assertNull(scenario.pending)
        assertTrue(scenario.fetches.isEmpty())
        assertEquals(0, scenario.store.writes)
    }

    @Test
    fun `a restored old launch after publication cannot replay but a new quote can start a composition`() = runTest {
        val scenario = Scenario()
        val attempt = scenario.uncertain()
        scenario.store.finishAttempt(attempt, AttemptOutcome.PUBLISHED)
        scenario.store.erasePublishedContent(attempt)
        val sheet = scenario.open(SavedStateHandle(mapOf(
            "quickReply.pendingQuotes" to intArrayOf(101, 1, -1, 0),
            "quickReply.deliveredQuotes" to "101:false",
        )))
        runCurrent()
        assertEquals("", sheet.state.value.text.text)
        assertTrue(scenario.fetches.isEmpty())
        scenario.enqueue()
        sheet.onSheetOpened()
        runCurrent()
        assertEquals(listOf(101), scenario.fetches)
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertNull(scenario.store.entries[scenario.key]?.attempt)
    }

    @Test
    fun `Astra1 failed dormant ignore and durable autosave retain warning and both decisions`() = runTest {
        val scenario = Scenario()
        val token = scenario.uncertain()
        scenario.enqueue()
        val sheet = scenario.open()
        assertEquals(0, scenario.formFetches)
        scenario.store.saveFailure = IOException("disk")
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertEquals(EditorErrors.uncertain, sheet.state.value.submitError)
        scenario.store.saveFailure = null
        sheet.onTextChanged(TextFieldValue("continued uncertainty"))
        advanceUntilIdle()
        assertEquals(EditorErrors.uncertain, sheet.state.value.submitError)
        assertTrue(sheet.state.value.hasDormantQuote)
        assertTrue(sheet.state.value.canIgnorePendingQuote)
        assertEquals(token, scenario.store.entries[scenario.key]?.attempt?.token)
        assertEquals(0, scenario.formFetches)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `Astra1 storage information waits for explicit acknowledgement of the uncertainty`() = runTest {
        val scenario = Scenario()
        scenario.uncertain()
        scenario.enqueue()
        val sheet = scenario.open()
        scenario.store.saveFailure = IOException("disk")
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertEquals(EditorErrors.uncertain, sheet.state.value.submitError)
        scenario.store.saveFailure = null
        scenario.quoteGate = CompletableDeferred()
        sheet.onDormantQuoteResumed()
        runCurrent()
        assertEquals(EditorErrors.draftSaveFailed, sheet.state.value.submitError)
        assertEquals(1, scenario.formFetches)
        scenario.quoteGate?.complete(Unit)
        advanceUntilIdle()
        assertNull(sheet.state.value.submitError)
    }

    @Test
    fun `Astra3 escalation is refused under an offer and allowed after its Restore decision`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        val effect = async { sheet.effects.first() }
        sheet.onEscalateRequested()
        runCurrent()
        assertFalse(effect.isCompleted)
        assertEquals("offered D", scenario.body)
        assertEquals("offered D", sheet.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(0, scenario.formFetches)
        sheet.onDraftRestoreRequested()
        advanceUntilIdle()
        assertNull(sheet.state.value.restorableDraft)
        assertNull(scenario.pending)
        sheet.onEscalateRequested()
        runCurrent()
        assertTrue(effect.await() is QuickReplyEffect.EscalateToFullEditor)
        assertEquals("current C\n\noffered D\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        val writes = scenario.store.writes
        sheet.onDismissed() // Disposal after escalation must not perform another flush.
        runCurrent()
        assertEquals(writes, scenario.store.writes)
    }

    @Test
    fun `publication under an undecided sheet offer is refused without losing C or Q`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        advanceTimeBy(751)
        runCurrent()
        assertFalse(sheet.state.value.canSubmit)
        sheet.onSubmitClicked()
        sheet.onSubmitConfirmed(null)
        runCurrent()
        assertEquals(0, scenario.posts)
        assertEquals(0, scenario.store.beginCalls)
        assertEquals(0, scenario.formFetches)
        assertEquals("current C", scenario.body)
        assertEquals("offered D", sheet.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(setOf(scenario.key), scenario.store.entries.keys)
    }

    @Test
    fun `M1 unreadable request can be explicitly discarded before reopening an uncertain session`() = runTest {
        val scenario = Scenario()
        val token = scenario.uncertain()
        scenario.enqueue()
        scenario.store.loadFailure = UnreadableInlineQuoteRequestException()
        val sheet = scenario.open()
        assertTrue(sheet.state.value.canIgnorePendingQuote)
        assertEquals(0, scenario.formFetches)
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertFalse(sheet.state.value.unreadableQuoteRequest)
        assertFalse(sheet.state.value.quoteStorageUnavailable)
        assertEquals("uncertain body", sheet.state.value.text.text)
        assertEquals(token, scenario.store.entries[scenario.key]?.attempt?.token)
        assertEquals(EditorErrors.uncertain, sheet.state.value.submitError)
        assertNull(scenario.pending)
    }

    @Test
    fun `M3 successful sheet autosave clears only the draft storage information`() = runTest {
        val scenario = Scenario()
        val sheet = scenario.open()
        scenario.store.saveFailure = IOException("disk")
        sheet.onTextChanged(TextFieldValue("unsaved body"))
        advanceUntilIdle()
        assertEquals(EditorErrors.draftSaveFailed, sheet.state.value.submitError)
        scenario.store.saveFailure = null
        sheet.onTextChanged(TextFieldValue("durable body"))
        advanceUntilIdle()
        assertNull(sheet.state.value.submitError)
        assertEquals("durable body", scenario.body)
        scenario.enqueue()
        scenario.offline = true
        sheet.onSheetOpened()
        sheet.onDraftDiscardRequested()
        advanceUntilIdle()
        val quoteError = sheet.state.value.submitError
        assertEquals(EditorErrors.quoteFetchFailed(inline = true, quickReply = true), quoteError)
        sheet.onTextChanged(TextFieldValue("new live body"))
        advanceUntilIdle()
        assertEquals(quoteError, sheet.state.value.submitError)
    }

    @Test
    fun `rotation under an undecided offer after autosave retains C D and Q without GET or escalation`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        advanceTimeBy(751)
        runCurrent()
        val reads = scenario.store.loadCalls
        val writes = scenario.store.writes
        // Rotation remounts the sheet with the retained navigation-entry ViewModel.
        sheet.onSheetAttached(currentPage = 1, initialQuotes = emptyList(), restored = true)
        runCurrent()
        assertEquals(reads, scenario.store.loadCalls)
        assertEquals(writes, scenario.store.writes)
        assertEquals("current C", sheet.state.value.text.text)
        assertEquals("current C", scenario.body)
        assertEquals("offered D", sheet.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(listOf(101), sheet.state.value.pendingQuotes.map { it.numreponse })
        val effect = async { sheet.effects.first() }
        sheet.onEscalateRequested()
        runCurrent()
        assertFalse(effect.isCompleted)
        effect.cancel()
        assertEquals(writes, scenario.store.writes)
        assertEquals(0, scenario.formFetches)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `M4 initial draft read remains loading and reload cannot start a second restore`() = runTest {
        val scenario = Scenario()
        val gate = CompletableDeferred<Unit>()
        scenario.store.loadGate = gate
        val sheet = scenario.open()
        assertTrue(sheet.state.value.isLoadingDraft)
        val reads = scenario.store.loadCalls
        assertTrue(reads > 0)
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertEquals(reads, scenario.store.loadCalls)
        assertTrue(sheet.state.value.isLoadingDraft)
        gate.complete(Unit)
        runCurrent()
        assertFalse(sheet.state.value.isLoadingDraft)
        assertFalse(sheet.state.value.quoteStorageUnavailable)
        assertEquals(reads, scenario.store.loadCalls)
    }

    @Test
    fun `405 M5 sheet autosaves C in the main row and keeps D in memory until Restore`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        advanceTimeBy(751)
        runCurrent()
        assertEquals("current C", scenario.body)
        assertEquals(setOf(scenario.key), scenario.store.entries.keys)
        assertEquals("offered D", sheet.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(0, scenario.formFetches)
        sheet.onDraftRestoreRequested()
        advanceUntilIdle()
        assertEquals("current C\n\noffered D\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(sheet.state.value.restorableDraft)
        assertNull(scenario.pending)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `405 M5 sheet autosaves C in the main row and keeps D in memory until Ignore`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        advanceTimeBy(751)
        runCurrent()
        assertEquals("current C", scenario.body)
        assertEquals("offered D", sheet.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(0, scenario.formFetches)
        scenario.quoteGate = CompletableDeferred()
        sheet.onDraftDiscardRequested()
        runCurrent()
        assertEquals("current C", scenario.body) // Ignore flushes C before the quote GET completes.
        assertEquals(scenario.request, scenario.pending)
        assertNull(sheet.state.value.restorableDraft)
        scenario.quoteGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals("current C\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertEquals(setOf(scenario.key), scenario.store.entries.keys)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `M5 process recreation reoffers the newer C from the main row and does not recover in-memory D`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("offered D"))
        scenario.enqueue()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("current C"))
        advanceTimeBy(751)
        runCurrent()
        sheet.viewModelScope.cancel()
        val restored = scenario.open()
        runCurrent()
        assertEquals("", restored.state.value.text.text)
        assertEquals("current C", restored.state.value.restorableDraft)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(0, scenario.formFetches)
        restored.onDraftRestoreRequested()
        advanceUntilIdle()
        assertEquals("current C\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
        assertEquals(setOf(scenario.key), scenario.store.entries.keys)
    }

    @Test
    fun `autosave started during GET and returning late cannot restore the consumed sheet request`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        scenario.quoteGate = CompletableDeferred()
        val sheet = scenario.open()
        sheet.onTextChanged(TextFieldValue("during GET"))
        val saved = CompletableDeferred<Unit>()
        scenario.store.saveReturnGate = saved
        advanceTimeBy(751)
        runCurrent()
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        saved.complete(Unit)
        advanceUntilIdle()
        assertEquals("during GET\n\n[quotemsg=101]quote[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `fresh sheet drops quote-only C durably on every reopening and leaves D independent`() = runTest {
        for (withDraft in listOf(false, true)) {
            val scenario = Scenario()
            if (withDraft) scenario.store.preload(scenario.key, Draft("D", updatedAt = 1234))
            val delivery = EditorDraftSession(scenario.store, scenario.key)
            delivery.load()
            delivery.enqueueInlineQuoteRequest(scenario.request)
            val quote = "[quotemsg=101]quote[/quotemsg]"
            delivery.consumeInlineQuoteRequest(scenario.request, Draft(quote + "\n  "), deliveredBody = quote)
            val offers = scenario.store.loadOffers(scenario.store.activeOwner, scenario.key)
            val first = scenario.open()
            runCurrent() // Discard itself must commit before the autosave debounce.
            assertEquals("", first.state.value.text.text)
            assertEquals("", scenario.body)
            assertNull(scenario.store.saved[scenario.key]?.bodyProvenance)
            assertEquals(if (withDraft) "D" else null, first.state.value.restorableDraft)
            first.viewModelScope.cancel()
            val second = scenario.open()
            runCurrent()
            assertEquals("", second.state.value.text.text)
            assertEquals(offers, scenario.store.loadOffers(scenario.store.activeOwner, scenario.key))
            assertTrue(scenario.fetches.isEmpty())
            second.viewModelScope.cancel()
        }
    }

    @Test
    fun `restored mount after process death keeps quote-only C and its delivery proof`() = runTest {
        val scenario = Scenario()
        val quote = scenario.seedQuoteOnly()
        val before = checkNotNull(scenario.store.entries[scenario.key])
        val sheet = scenario.create()
        sheet.onSheetAttached(1, emptyList(), restored = true)
        runCurrent()
        assertEquals(quote, sheet.state.value.text.text)
        assertEquals(before, scenario.store.entries[scenario.key])
        assertNull(sheet.state.value.restorableDraft)
        sheet.onTextChanged(TextFieldValue(quote + "\n  "))
        advanceUntilIdle()
        val saved = checkNotNull(scenario.store.saved[scenario.key])
        assertTrue(checkNotNull(saved.bodyProvenance).isQuoteOnly(saved.body))
        assertTrue(scenario.store.loadOffers("tester", scenario.key).isEmpty())
        assertTrue(scenario.fetches.isEmpty())
    }

    @Test
    fun `internal reload and unreadable Ignore retain quote-only provenance through autosave`() = runTest {
        for (ignoring in listOf(false, true)) {
            val scenario = Scenario()
            val quote = scenario.seedQuoteOnly()
            scenario.store.loadFailure = UnreadableInlineQuoteRequestException()
            val sheet = scenario.open()
            sheet.onTextChanged(TextFieldValue(quote))
            assertTrue(sheet.state.value.quoteStorageUnavailable)
            if (ignoring) sheet.onPendingQuoteIgnored() else {
                scenario.store.loadFailure = null
                sheet.onQuoteReloadRequested()
            }
            runCurrent()
            assertEquals(quote, sheet.state.value.text.text)
            assertEquals(quote, scenario.body)
            assertFalse(sheet.state.value.quoteStorageUnavailable)
            sheet.onTextChanged(TextFieldValue(quote + "\n  "))
            advanceUntilIdle()
            val saved = checkNotNull(scenario.store.saved[scenario.key])
            assertTrue(checkNotNull(saved.bodyProvenance).isQuoteOnly(saved.body))
            assertTrue(scenario.store.loadOffers("tester", scenario.key).isEmpty())
            sheet.viewModelScope.cancel()
            val fresh = scenario.open()
            runCurrent()
            assertEquals("", fresh.state.value.text.text)
            assertNull(fresh.state.value.restorableDraft)
        }
    }

    @Test
    fun `failed sheet Restore then autosave consumes merged D before process death`() = runTest {
        val scenario = Scenario()
        scenario.store.preload(scenario.key, Draft("D"))
        val previous = EditorDraftSession(scenario.store, scenario.key)
        previous.load()
        previous.save(Draft("C"))
        val sheet = scenario.open()
        assertEquals("D", sheet.state.value.restorableDraft)
        scenario.store.saveFailure = IOException("disk full")
        sheet.onDraftRestoreRequested()
        advanceUntilIdle()
        assertEquals("D", sheet.state.value.restorableDraft)
        assertEquals("C\n\nD", sheet.state.value.text.text)
        scenario.store.saveFailure = null
        sheet.onTextChanged(TextFieldValue("C\n\nD continued"))
        advanceUntilIdle()
        assertEquals("C\n\nD continued", scenario.body)
        assertTrue(scenario.store.loadOffers("tester", scenario.key).isEmpty())
        sheet.viewModelScope.cancel()
        val recreated = scenario.open()
        runCurrent()
        assertEquals("C\n\nD continued", recreated.state.value.text.text)
        assertNull(recreated.state.value.restorableDraft)
        assertTrue(scenario.store.loadOffers("tester", scenario.key).isEmpty())
    }

    @Test
    fun `ED88 a sealed delivery signals the basket once, after the row holds the quote`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val gate = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened()
            runCurrent()
            expectNoEvents() // Requested, not delivered: the basket stays armed.
            gate.complete(Unit)
            awaitItem()
            assertNull(scenario.pending)
            assertEquals("[quotemsg=101]quote[/quotemsg]\n", scenario.body)
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `ED88 a failed quote fetch keeps the basket armed`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened()
            advanceUntilIdle()
            expectNoEvents()
        }
        assertEquals(scenario.request, scenario.pending)
    }

    @Test
    fun `ED88 a refused C-Q transaction keeps the basket armed until its retry seals`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val gate = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened()
            runCurrent()
            scenario.store.saveFailure = IOException("disk")
            gate.complete(Unit)
            advanceUntilIdle()
            expectNoEvents() // The quote sits in the field, not in the row.
            assertEquals(scenario.request, scenario.pending)

            scenario.store.saveFailure = null
            sheet.onQuoteReloadRequested()
            advanceUntilIdle()
            awaitItem()
            assertNull(scenario.pending)
        }
    }

    @Test
    fun `ED88 a dormant request keeps the basket armed`() = runTest {
        val scenario = Scenario()
        scenario.uncertain()
        scenario.enqueue()
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened()
            advanceUntilIdle()
            assertTrue(sheet.state.value.hasDormantQuote)
            expectNoEvents()
        }
        assertEquals(scenario.request, scenario.pending)
    }

    @Test
    fun `ED88 ignoring a quote that was never delivered keeps the basket armed`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.create()
        sheet.quotesDelivered.test {
            sheet.onSheetOpened()
            advanceUntilIdle()
            sheet.onQuoteReloadRequested()
            advanceUntilIdle()
            assertTrue(sheet.state.value.canIgnorePendingQuote)
            sheet.onPendingQuoteIgnored()
            advanceUntilIdle()
            assertNull(scenario.pending) // Q is erased, nothing was quoted.
            expectNoEvents()
        }
    }

    @Test
    fun `ED88 buffered delivery and close never reach a later opening`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        assertNull(scenario.pending)
        sheet.onDismissed()
        advanceUntilIdle()
        // Same order as QuickReplySheet: attach this opening before starting either collector.
        sheet.onSheetAttached(1, emptyList(), restored = false)
        sheet.quotesDelivered.test {
            sheet.effects.test {
                advanceUntilIdle()
                expectNoEvents() // The previous CloseCommitted must not dismiss this sheet.
                assertFalse(sheet.state.value.isClosing)
                sheet.onDismissed()
                assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
                expectNoEvents()
            }
            expectNoEvents()
        }
    }

    @Test
    fun `ED88 a restored closing sheet retains its buffered delivery before CloseCommitted`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onDismissed()
        advanceUntilIdle()

        // Rotation remounts the SAME opening, so attachment must not purge its delivery.
        sheet.onSheetAttached(1, emptyList(), restored = true)
        sheet.quotesDelivered.test {
            val delivery = awaitItem()
            sheet.effects.test {
                assertEquals(QuickReplyEffect.CloseCommitted(delivery.openingId), awaitItem())
                expectNoEvents()
            }
            expectNoEvents()
        }
    }

    @Test
    fun `ED88 a C-Q transaction finishing during close still delivers before CloseCommitted`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val fetch = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.open()
        runCurrent()
        val commit = CompletableDeferred<Unit>().also { scenario.store.saveReturnGate = it }
        sheet.quotesDelivered.test delivery@ {
            fetch.complete(Unit)
            runCurrent()
            assertNull(scenario.pending) // The store committed C/Q, its result is still suspended.
            expectNoEvents()
            sheet.effects.test {
                sheet.onDismissed() // Cancels the fetch coroutine, not its committing transaction.
                runCurrent()
                expectNoEvents()
                commit.complete(Unit)
                val delivery = this@delivery.awaitItem()
                assertEquals(QuickReplyEffect.CloseCommitted(delivery.openingId), awaitItem())
                advanceUntilIdle()
                expectNoEvents()
            }
            expectNoEvents()
        }
    }

    @Test
    fun `ED10 staying after a cancelled C-Q failure can finish preparing the quote`() = runTest {
        val commit = CompletableDeferred<Unit>()
        val store = object : VersionedEditorDraftStore() {
            override suspend fun consumeInlineQuoteRequest(
                owner: String?, key: String, request: PendingInlineQuoteRequest, expectedVersion: Long, draft: Draft?,
                offerToPreserve: DraftOffer?, protectCurrent: Boolean,
            ): StoreWriteResult {
                commit.await() // EditorDraftSession wraps this transaction in NonCancellable.
                return super.consumeInlineQuoteRequest(owner, key, request, expectedVersion, draft,
                    offerToPreserve, protectCurrent)
            }
        }
        val scenario = Scenario(store)
        scenario.enqueue()
        val fetch = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.open()
        runCurrent()
        sheet.onTextChanged(TextFieldValue("live body"))
        store.saveFailure = IOException("disk")
        fetch.complete(Unit)
        runCurrent()
        val inserted = sheet.state.value.text
        assertTrue(sheet.state.value.isPreparingQuotes)
        sheet.quotesDelivered.test {
            sheet.effects.test {
                sheet.onDismissed()
                runCurrent()
                assertTrue(sheet.state.value.isClosing)
                expectNoEvents() // Closing waits for the cancelled transaction's result.
                commit.complete(Unit)
                advanceUntilIdle() // C/Q and the final close attempt are both refused.
                expectNoEvents()
                assertTrue(sheet.state.value.unsavedCloseVisible)
                assertFalse(sheet.state.value.isPreparingQuotes)
                assertEquals(scenario.request, scenario.pending)
                assertEquals(inserted, sheet.state.value.text)

                sheet.onUnsavedCloseDecided(leave = false)
                advanceUntilIdle() // Still unavailable: staying must not leave the sheet busy.
                expectNoEvents()
                assertFalse(sheet.state.value.isPreparingQuotes)
                assertFalse(sheet.state.value.isClosing)
            }
            expectNoEvents()
            store.saveFailure = null
            sheet.onQuoteReloadRequested()
            awaitItem()
            advanceUntilIdle()
            expectNoEvents()
        }
        assertTrue(sheet.state.value.canSubmit)
        assertFalse(sheet.state.value.isPreparingQuotes)
        assertEquals(inserted, sheet.state.value.text)
        assertEquals(inserted.text, scenario.body)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches) // Retrying the commit never inserts the quote twice.
    }

    @Test
    fun `ED88 close seals a previously refused C-Q delivery before committing the close`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val fetch = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.open()
        runCurrent()
        sheet.onTextChanged(TextFieldValue("typed body"))
        scenario.store.saveFailure = IOException("disk")
        fetch.complete(Unit)
        advanceUntilIdle()
        assertFalse(sheet.state.value.isPreparingQuotes)
        assertEquals(scenario.request, scenario.pending)
        val inserted = sheet.state.value.text.text
        assertTrue(inserted.contains("[quotemsg=101]"))

        scenario.store.saveFailure = null
        val commit = CompletableDeferred<Unit>().also { scenario.store.saveReturnGate = it }
        sheet.quotesDelivered.test delivery@ {
            sheet.effects.test {
                sheet.onDismissed()
                runCurrent()
                assertNull(scenario.pending) // The retry seals Q, before the final C save returns.
                assertEquals(inserted, scenario.body)
                expectNoEvents()
                commit.complete(Unit)
                val delivery = this@delivery.awaitItem()
                assertEquals(QuickReplyEffect.CloseCommitted(delivery.openingId), awaitItem())
                advanceUntilIdle()
                expectNoEvents()
            }
            expectNoEvents()
        }
        assertFalse(sheet.state.value.unsavedCloseVisible)
        assertEquals(listOf(101), scenario.fetches)
        assertEquals(inserted, scenario.body)
    }

    @Test
    fun `ED88 Ignore seals an inserted quote once before close - ED10`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle() // Two failed GETs : Ignore becomes available.
        scenario.offline = false
        scenario.store.saveFailure = IOException("disk")
        sheet.onQuoteReloadRequested()
        advanceUntilIdle() // The quote is inserted, its C/Q transaction is refused.
        val inserted = sheet.state.value.text.text
        assertTrue(inserted.contains("[quotemsg=101]"))
        assertEquals(scenario.request, scenario.pending)

        scenario.store.saveFailure = null
        assertTrue(sheet.state.value.canIgnorePendingQuote)
        sheet.onPendingQuoteIgnored()
        runCurrent() // C and Q settle together, before the autosave debounce.
        assertNull(scenario.pending)
        assertEquals(inserted, scenario.body)
        assertTrue(scenario.store.saved[scenario.key]?.bodyProvenance?.isQuoteOnly(inserted) == true)
        assertFalse(sheet.state.value.isPreparingQuotes)
        sheet.quotesDelivered.test delivery@ {
            awaitItem() // The durable delivery consumes the basket.
            sheet.onPendingQuoteIgnored() // Repeated Ignore cannot deliver twice.
            sheet.effects.test {
                sheet.onDismissed()
                advanceUntilIdle()
                assertFalse(sheet.state.value.unsavedCloseVisible) // Storage works : nothing to refuse.
                assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
                expectNoEvents()
            }
            expectNoEvents() // Neither repeated Ignore nor close delivers again.
        }
        assertEquals(inserted, scenario.body)
        assertNull(scenario.pending)
    }

    @Test
    fun `ED88 Ignore of a deleted inserted quote consumes Q without delivering or clearing the basket`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        scenario.offline = false
        scenario.store.saveFailure = IOException("disk")
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", sheet.state.value.text.text)
        assertEquals(scenario.request, scenario.pending)
        assertTrue(sheet.state.value.canIgnorePendingQuote)

        val edited = "my text without the quote"
        sheet.onTextChanged(TextFieldValue(edited))
        scenario.store.saveFailure = null
        sheet.quotesDelivered.test {
            sheet.onPendingQuoteIgnored()
            advanceUntilIdle()
            assertNull(scenario.pending)
            assertTrue(sheet.state.value.pendingQuotes.isEmpty())
            assertEquals(edited, sheet.state.value.text.text)
            assertEquals(edited, scenario.body)
            assertTrue(scenario.store.saved[scenario.key]?.bodyProvenance?.deliveries.isNullOrEmpty())
            expectNoEvents() // No sealed delivery: the basket stays armed.
            sheet.effects.test {
                sheet.onDismissed()
                advanceUntilIdle()
                assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
                expectNoEvents()
            }
            expectNoEvents() // Closing cannot resurrect the retired seal.
        }
    }

    @Test
    fun `ED88 Ignore of a partial delivery saves the edited body even if the sheet dies before autosave`() = runTest {
        val scenario = Scenario(quoteNumbers = listOf(101, 202)).apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        scenario.offline = false
        scenario.store.saveFailure = IOException("disk")
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        assertTrue(sheet.state.value.text.text.contains("[quotemsg=101]quote[/quotemsg]"))
        assertTrue(sheet.state.value.text.text.contains("[quotemsg=202]quote[/quotemsg]"))
        assertEquals(scenario.request, scenario.pending)
        assertTrue(sheet.state.value.canIgnorePendingQuote)

        val edited = "[quotemsg=202]quote[/quotemsg]\n\nmy text"
        val beforeIgnore = scenario.store.entries[scenario.key]
        val writesBeforeIgnore = scenario.store.writes
        sheet.onTextChanged(TextFieldValue(edited))
        sheet.quotesDelivered.test {
            sheet.onPendingQuoteIgnored()
            runCurrent()
            assertEquals(beforeIgnore, scenario.store.entries[scenario.key])
            assertTrue(sheet.state.value.canIgnorePendingQuote)
            expectNoEvents()

            scenario.store.saveFailure = null
            sheet.onPendingQuoteIgnored()
            runCurrent()
            assertNull(scenario.pending)
            assertTrue(sheet.state.value.pendingQuotes.isEmpty())
            assertEquals(edited, sheet.state.value.text.text)
            assertEquals(edited, scenario.body)
            assertEquals(writesBeforeIgnore + 1, scenario.store.writes)
            expectNoEvents() // One surviving quote cannot consume any of the basket.
        }
        sheet.viewModelScope.cancel() // No virtual time has passed since the edit.
        val fetches = scenario.fetches.toList()
        val reopened = scenario.open()
        runCurrent()

        assertEquals(edited, reopened.state.value.text.text)
        assertEquals(edited, scenario.body)
        assertNull(scenario.pending)
        assertTrue(scenario.store.saved[scenario.key]?.bodyProvenance?.deliveries.isNullOrEmpty())
        assertEquals(fetches, scenario.fetches)
        assertEquals(0, scenario.posts)
    }

    @Test
    fun `ED88 Ignore of an inserted quote during close delivers once before CloseCommitted`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        scenario.offline = false
        scenario.store.saveFailure = IOException("disk")
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        val inserted = sheet.state.value.text.text
        assertEquals("[quotemsg=101]quote[/quotemsg]\n", inserted)
        assertEquals(scenario.request, scenario.pending)
        assertTrue(sheet.state.value.canIgnorePendingQuote)

        scenario.store.saveFailure = null
        val commit = CompletableDeferred<Unit>().also { scenario.store.saveReturnGate = it }
        sheet.quotesDelivered.test delivery@ {
            sheet.effects.test {
                sheet.onPendingQuoteIgnored()
                runCurrent() // C/Q is durable, but Ignore has not received its write result yet.
                assertNull(scenario.pending)
                assertEquals(inserted, scenario.body)
                assertTrue(sheet.state.value.isPreparingQuotes)
                this@delivery.expectNoEvents()
                sheet.onDismissed()
                runCurrent()
                assertTrue(sheet.state.value.isClosing)
                expectNoEvents() // saveForClose must wait for Ignore's delivery signal too.
                this@delivery.expectNoEvents()
                sheet.onPendingQuoteIgnored() // A repeated click during the write is inert.
                commit.complete(Unit)
                val delivery = this@delivery.awaitItem()
                assertEquals(QuickReplyEffect.CloseCommitted(delivery.openingId), awaitItem())
                advanceUntilIdle()
                sheet.onPendingQuoteIgnored()
                sheet.onDismissed()
                advanceUntilIdle()
                expectNoEvents() // One close, even after repeated actions.
            }
            expectNoEvents() // One delivery: the basket is consumed only once.
        }
        assertFalse(sheet.state.value.unsavedCloseVisible)
        assertFalse(sheet.state.value.isPreparingQuotes)
        assertEquals(inserted, sheet.state.value.text.text)
        assertEquals(inserted, scenario.body)
        assertNull(scenario.pending)
        assertEquals(listOf(101, 101, 101), scenario.fetches)
    }

    @Test
    fun `ED88 Ignore of an inserted quote keeps the basket armed when its write is refused`() = runTest {
        val scenario = Scenario().apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        scenario.offline = false
        scenario.store.saveFailure = IOException("disk")
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        val inserted = sheet.state.value.text.text
        assertTrue(inserted.contains("[quotemsg=101]"))
        assertTrue(sheet.state.value.canIgnorePendingQuote)

        sheet.quotesDelivered.test {
            sheet.onPendingQuoteIgnored()
            advanceUntilIdle()
            expectNoEvents()
            assertEquals(scenario.request, scenario.pending)
            assertEquals("", scenario.body)
            assertEquals(inserted, sheet.state.value.text.text)
            assertFalse(sheet.state.value.canSubmit)
            assertFalse(sheet.state.value.isPreparingQuotes)
            assertEquals(EditorErrors.draftSaveFailed, sheet.state.value.submitError)

            scenario.store.saveFailure = null
            sheet.onPendingQuoteIgnored()
            runCurrent()
            awaitItem()
            assertNull(scenario.pending)
            assertEquals(inserted, scenario.body)
            assertTrue(scenario.store.saved[scenario.key]?.bodyProvenance?.isQuoteOnly(inserted) == true)
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `ED10 staying after an Ignore refused during close leaves the sheet usable`() = runTest {
        val removal = CompletableDeferred<Unit>()
        val store = object : VersionedEditorDraftStore() {
            override suspend fun consumeInlineQuoteRequest(
                owner: String?, key: String, request: PendingInlineQuoteRequest, expectedVersion: Long, draft: Draft?,
                offerToPreserve: DraftOffer?, protectCurrent: Boolean,
            ): StoreWriteResult {
                removal.await() // EditorDraftSession wraps this transaction in NonCancellable.
                return super.consumeInlineQuoteRequest(owner, key, request, expectedVersion, draft,
                    offerToPreserve, protectCurrent)
            }
        }
        val scenario = Scenario(store).apply { offline = true }
        scenario.enqueue()
        val sheet = scenario.open()
        advanceUntilIdle()
        sheet.onQuoteReloadRequested()
        advanceUntilIdle() // Two failed GETs : Ignore becomes available.
        sheet.onTextChanged(TextFieldValue("unsaved text"))
        store.saveFailure = IOException("disk")
        assertTrue(sheet.state.value.canIgnorePendingQuote)
        sheet.onPendingQuoteIgnored()
        runCurrent()
        assertTrue(sheet.state.value.isPreparingQuotes)
        sheet.effects.test {
            sheet.onDismissed() // Cancels the Ignore coroutine, not its removal transaction.
            runCurrent()
            expectNoEvents()
            removal.complete(Unit)
            advanceUntilIdle() // The removal and the final save are both refused.
            expectNoEvents()
            assertTrue(sheet.state.value.unsavedCloseVisible)
            assertFalse(sheet.state.value.isPreparingQuotes)
            assertEquals(scenario.request, scenario.pending)

            sheet.onUnsavedCloseDecided(leave = false)
            advanceUntilIdle() // Still offline : the resumed GET fails, the sheet stays free.
            expectNoEvents()
            assertFalse(sheet.state.value.isPreparingQuotes)
            assertFalse(sheet.state.value.isClosing)
        }
        store.saveFailure = null
        scenario.offline = false
        sheet.onQuoteReloadRequested()
        advanceUntilIdle()
        assertNull(scenario.pending)
        assertFalse(sheet.state.value.isPreparingQuotes)
        assertTrue(sheet.state.value.canSubmit)
        assertTrue(scenario.body.orEmpty().startsWith("unsaved text"))
        assertTrue(scenario.body.orEmpty().contains("[quotemsg=101]"))
    }

    @Test
    fun `ED88 a quote deleted after a refused C-Q keeps Q at close without a delivery`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val fetch = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.open()
        runCurrent()
        scenario.store.saveFailure = IOException("disk")
        fetch.complete(Unit)
        runCurrent() // The quote is inserted, its C/Q transaction is refused.
        assertTrue(sheet.state.value.text.text.contains("[quotemsg=101]"))
        assertEquals(scenario.request, scenario.pending)

        scenario.store.saveFailure = null
        val edited = "my text without the quote"
        sheet.onTextChanged(TextFieldValue(edited)) // The user deletes the inserted quote.
        sheet.quotesDelivered.test delivery@ {
            sheet.effects.test {
                sheet.onDismissed()
                advanceUntilIdle()
                assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
                expectNoEvents() // A single close.
            }
            expectNoEvents() // Nothing was delivered : the basket must not be consumed.
        }
        assertFalse(sheet.state.value.unsavedCloseVisible)
        assertEquals(edited, scenario.body) // C is saved...
        assertEquals(scenario.request, scenario.pending) // ...and Q is still owed.
    }

    @Test
    fun `ED88 close seals a refused C-Q delivery whose tags were already in the field`() = runTest {
        val scenario = Scenario()
        scenario.enqueue()
        val fetch = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
        val sheet = scenario.open()
        runCurrent()
        val manual = "[quotemsg=101]quote[/quotemsg]\nmy text"
        sheet.onTextChanged(TextFieldValue(manual))
        scenario.store.saveFailure = IOException("disk")
        fetch.complete(Unit)
        runCurrent() // Nothing to insert : the C/Q transaction is attempted as is, and refused.
        assertFalse(sheet.state.value.isPreparingQuotes)
        assertEquals(scenario.request, scenario.pending)
        assertEquals(manual, sheet.state.value.text.text)

        scenario.store.saveFailure = null
        sheet.quotesDelivered.test delivery@ {
            sheet.effects.test {
                sheet.onDismissed()
                advanceUntilIdle()
                assertNull(scenario.pending) // The close sealed Q with C, not C alone.
                this@delivery.awaitItem()
                assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
                expectNoEvents()
            }
            expectNoEvents()
        }
        assertFalse(sheet.state.value.unsavedCloseVisible)
        assertEquals(manual, scenario.body)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `restoring into an empty sheet keeps both copies of a quote after close and reopen`() = runTest {
        val scenario = Scenario(quoteNumbers = listOf(202), quoteBodies = listOf(QuoteBody.Excerpt("part")))
        val quote = "[quotemsg=101]text[/quotemsg]"
        val draft = "$quote\nFirst reply\n\n$quote\nSecond reply"
        assertTrue(scenario.store.saveIfVersion("tester", scenario.key, Draft(draft), 0) is StoreWriteResult.Written)
        scenario.enqueue()
        val sheet = scenario.open()
        runCurrent()
        assertEquals("", sheet.state.value.text.text)
        assertEquals(draft, sheet.state.value.restorableDraft)

        sheet.onDraftRestoreRequested()
        runCurrent()
        sheet.effects.test {
            sheet.onDismissed()
            runCurrent()
            assertTrue(awaitItem() is QuickReplyEffect.CloseCommitted)
        }
        val reopened = scenario.open()
        runCurrent()

        val expected = "$draft\n\n[quotemsg=202]part[/quotemsg]\n"
        assertEquals(expected, reopened.state.value.text.text)
        assertEquals(expected, scenario.body)
        assertNull(reopened.state.value.restorableDraft)
    }

    @Test
    fun `restoring over live text removes only matching copies across both sources`() = runTest {
        val scenario = Scenario(quoteNumbers = listOf(202), quoteBodies = listOf(QuoteBody.Excerpt("part")))
        val quote = "[quotemsg=101]text[/quotemsg]"
        val draft = "$quote\nFirst reply\n\n$quote\nSecond reply"
        val live = "$quote\nLive reply"
        assertTrue(scenario.store.saveIfVersion("tester", scenario.key, Draft(draft), 0) is StoreWriteResult.Written)
        scenario.enqueue()
        val sheet = scenario.open()
        runCurrent()
        sheet.onTextChanged(TextFieldValue(live))

        sheet.onDraftRestoreRequested()
        runCurrent()

        val expected = "$live\n\nFirst reply\n\n$quote\nSecond reply\n\n[quotemsg=202]part[/quotemsg]\n"
        assertEquals(expected, scenario.body)
    }

    @Test
    fun `an excerpt after an unclosed quote survives recreation before autosave`() = runTest {
        val scenario = Scenario(quoteBodies = listOf(QuoteBody.Excerpt("part")))
        val draft = "[quotemsg=100]unfinished quote"
        assertTrue(scenario.store.saveIfVersion("tester", scenario.key, Draft(draft), 0) is StoreWriteResult.Written)
        scenario.enqueue()
        val sheet = scenario.open()
        runCurrent()
        assertEquals(draft, sheet.state.value.restorableDraft)

        sheet.onDraftRestoreRequested()
        runCurrent()
        val expected = "$draft\n\n[quotemsg=101]part[/quotemsg]\n"
        assertEquals(expected, sheet.state.value.text.text)
        sheet.viewModelScope.cancel() // No close flush and no advance to the autosave deadline.
        val recreated = scenario.open()
        runCurrent()

        assertEquals(expected, recreated.state.value.text.text)
        assertEquals(expected, scenario.body)
        assertNull(scenario.pending)
        assertEquals(listOf(101), scenario.fetches)
    }

    @Test
    fun `restored full quote and selected excerpt coexist in either order and retry never inserts twice`() = runTest {
        val full = "[quotemsg=101]quote[/quotemsg]"
        val part = "[quotemsg=101]part[/quotemsg]"
        for ((existing, requested) in listOf(part to QuoteBody.Full, full to QuoteBody.Excerpt("part"))) {
            val scenario = Scenario(quoteBodies = listOf(requested))
            scenario.store.saveIfVersion("tester", scenario.key, Draft("typed\n\n$existing"), 0)
            scenario.enqueue()
            val gate = CompletableDeferred<Unit>().also { scenario.quoteGate = it }
            val sheet = scenario.open()
            runCurrent()
            sheet.onDraftRestoreRequested()
            runCurrent()
            scenario.store.saveFailure = IOException("disk")
            gate.complete(Unit)
            runCurrent()
            assertEquals(scenario.request, scenario.pending)
            scenario.store.saveFailure = null
            sheet.onQuoteReloadRequested()
            runCurrent()

            val text = sheet.state.value.text.text
            assertEquals(1, Regex(Regex.escape(full)).findAll(text).count())
            assertEquals(1, Regex(Regex.escape(part)).findAll(text).count())
            assertEquals(listOf(101), scenario.fetches)
            assertNull(scenario.pending)
            val added = if (requested == QuoteBody.Full) full else part
            assertTrue(text.indexOf(existing) < text.indexOf(added))
            assertTrue(text.contains("typed"))
        }
    }

    @Test
    fun `restoring after a conflict deduplicates quotes after an unclosed opening`() = runTest {
        val scenario = Scenario()
        val full = "[quotemsg=101]quote[/quotemsg]"
        val part = "[quotemsg=101]part[/quotemsg]"
        val unfinished = "[quotemsg=100]unfinished"
        scenario.quoteGate = CompletableDeferred()
        scenario.enqueue()
        val sheet = scenario.open()
        val revision = checkNotNull(scenario.store.entries[scenario.key]).version
        val stored = Draft("$unfinished\n\n$full\n\n$part\n\nstored text", pendingInlineQuoteRequest = scenario.request)
        assertTrue(scenario.store.saveIfVersion("tester", scenario.key, stored, revision) is StoreWriteResult.Written)
        sheet.onTextChanged(TextFieldValue("live text"))
        scenario.quoteGate?.complete(Unit)
        runCurrent()
        assertTrue(sheet.state.value.quoteStorageUnavailable)
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertTrue(sheet.state.value.restorableDraft.orEmpty().contains(full))
        sheet.onDraftRestoreRequested()
        runCurrent()

        val expected = "live text\n\n$full\n\n$unfinished\n\n\n\n$part\n\nstored text"
        assertEquals(expected, sheet.state.value.text.text)
        assertEquals(expected, scenario.body)
    }

    @Test
    fun `invalid excerpt shell keeps the request pending and retry rewrites the correct shell`() = runTest {
        val scenario = Scenario(quoteBodies = listOf(QuoteBody.Excerpt("part")))
        scenario.quotePrefill = "[quotemsg=202]wrong post[/quotemsg]"
        scenario.enqueue()
        val sheet = scenario.open()
        runCurrent()

        assertEquals("", sheet.state.value.text.text)
        assertEquals(EditorErrors.selectedQuoteFetchFailed, sheet.state.value.submitError)
        assertEquals(scenario.request, scenario.pending)

        scenario.quotePrefill = "[quotemsg=101,opaque,7]full[/quotemsg]"
        sheet.onQuoteReloadRequested()
        runCurrent()
        assertEquals("[quotemsg=101,opaque,7]part[/quotemsg]\n", scenario.body)
        assertNull(scenario.pending)
    }

    private inner class Scenario(
        val store: VersionedEditorDraftStore = VersionedEditorDraftStore(),
        quoteNumbers: List<Int> = listOf(101),
        quoteBodies: List<QuoteBody> = List(quoteNumbers.size) { QuoteBody.Full },
    ) {
        val key = EditorDraftKey.reply(23, 35421)
        val request = PendingInlineQuoteRequest(23, 35421, quoteNumbers.zip(quoteBodies) { number, body ->
            PendingInlineQuoteRequest.Quote(number, 1, body = body)
        })
        val body get() = store.saved[key]?.body
        val pending get() = store.saved[key]?.pendingInlineQuoteRequest
        val fetches = mutableListOf<Int>()
        var quoteGate: CompletableDeferred<Unit>? = null
        var offline = false
        var quotePrefill: String? = null
        var posts = 0
        var formFetches = 0
        private val repository = object : ReplyRepository {
            override suspend fun fetchReplyForm(context: ReplyContext): ReplyForm {
                formFetches++
                val number = context.quotedNumreponse
                if (number != null) {
                    fetches += number
                    quoteGate?.await()
                    if (offline) throw IOException("offline")
                }
                val prefill = number?.let { quotePrefill ?: "[quotemsg=$it]quote[/quotemsg]" }.orEmpty()
                return ReplyForm(hashCheck = "hash", sujet = "topic", hiddenFields = emptyMap(),
                    isAnonymous = false, initialContent = prefill)
            }
            override suspend fun submitReply(
                context: ReplyContext, form: ReplyForm, bbcodeContent: String, options: ReplyFormOptions,
            ): ReplySubmitResult {
                posts++
                error("No action in these tests may POST")
            }
        }

        suspend fun enqueue() {
            val session = EditorDraftSession(store, key)
            session.load()
            assertTrue(session.enqueueInlineQuoteRequest(request) is StoreWriteResult.Written)
        }

        suspend fun seedQuoteOnly(): String {
            val quote = "[quotemsg=101]quote[/quotemsg]"
            val delivery = EditorDraftSession(store, key)
            delivery.load()
            delivery.enqueueInlineQuoteRequest(request)
            assertTrue(delivery.consumeInlineQuoteRequest(request, Draft(quote), deliveredBody = quote)
                is StoreWriteResult.Written)
            return quote
        }

        suspend fun uncertain() = (store.beginAttempt("tester", key, Draft("uncertain body"), 0)
            as BeginAttemptResult.Started).token.also { store.finishAttempt(it, AttemptOutcome.UNCERTAIN) }

        fun create(saved: SavedStateHandle = SavedStateHandle()) = QuickReplyViewModel(
            QuickReplyRequest(23, 401, 35421, 1), saved, repository, TopicReplyQuoteMaterializer(repository),
            EditorSessionResources(store, FakeUserPreferencesRepository(quoteCardsEnabled = false),
                quickReplyAuthRepository(), DiagnosticsClock { dispatcher.scheduler.currentTime * 1_000_000L },
                DiagnosticsLog()),
        ).also { instances += it }

        fun open(saved: SavedStateHandle = SavedStateHandle()) = create(saved).also { it.onSheetOpened() }
    }
}

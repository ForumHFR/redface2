package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.editor.filterEditorQuotes
import fr.forumhfr.redface2.core.domain.editor.insertEditorQuotes
import fr.forumhfr.redface2.core.domain.editor.isDeliveredIn
import fr.forumhfr.redface2.core.domain.editor.narrowDraftOffers
import fr.forumhfr.redface2.core.domain.editor.visibleOver
import fr.forumhfr.redface2.core.domain.editor.mergeEditorBody
import fr.forumhfr.redface2.core.domain.editor.EditorDraftStore
import fr.forumhfr.redface2.core.domain.editor.EditorSubmissionBinding
import fr.forumhfr.redface2.core.ui.editor.BbcodeFormatResult
import fr.forumhfr.redface2.core.ui.editor.EditorError
import fr.forumhfr.redface2.core.ui.editor.EditorSessionCheckpoint
import fr.forumhfr.redface2.core.ui.editor.EditorSessionField
import fr.forumhfr.redface2.core.ui.editor.EditorSessionRestoration
import fr.forumhfr.redface2.core.ui.editor.EditorSessionRestore
import fr.forumhfr.redface2.core.ui.editor.EditorSessionSurface
import fr.forumhfr.redface2.core.ui.editor.editBbcode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * ED-81/170: the reply's live buffer, owner-bound resume, restore offer and draft checkpoints.
 * Only metadata enters SavedStateHandle; private content stays in the ViewModel's draft session
 * and the owner-bound store. Form proof, submission and input guards remain with the ViewModel.
 */
internal class PrivateMessageReplyDraftSession(
    private val saved: SavedStateHandle,
    private val submission: EditorSubmissionBinding<PrivateMessageReplyEffect, EditorError>,
    private val scope: CoroutineScope,
    private val draftKey: String,
    state: PrivateMessageDraftState<PrivateMessageReplyUiState>,
    private val clearToolSelection: () -> Unit,
) {
    private val readState = state.read
    private val publishState = state.update
    private fun updateState(transform: (PrivateMessageReplyUiState) -> PrivateMessageReplyUiState) {
        publishState {
            transform(it).copy(draftOfferDecisionPending = resolvingOffer, quoteCommitPending = deliveryPending,
                draftOfferToResolveId = submission.drafts.available(pendingOfferResolution())?.id)
        }
    }
    val bodyFieldState = TextFieldState()
    val bodyScrollState = ScrollState(0)
    var bodyCaretRevealResetKey by mutableIntStateOf(0)
        private set
    private val restoration = EditorSessionRestoration(saved, EditorSessionSurface.MessageReply)
    val isRecreation: Boolean get() = restoration.isRecreation
    private var draftRestored = false
    private var restoredContent = false
    private var screenStopped = false
    private var stoppedDraft: EditorDraftStore.Draft? = null
    private var pendingCheckpoints = 0
    private var lastCheckpointVersion = 0L
    private var previousBody = bodyFieldState.text.toString()
    private var bodyEditedBeforeHydration = false
    private var restoredOfferAwaitingWrite: String? = null
    private var mergedDraftOffer: String? = null
    private var resolvingOffer = false
    private var decisionCompleted: CompletableDeferred<Unit>? = null

    suspend fun awaitOfferDecision() { decisionCompleted?.await() }
    private var selectedOffer: EditorDraftStore.DraftOffer? = null
    private data class StagedDelivery(val request: PendingInlineQuoteRequest, val body: String)

    private var stagedDelivery: StagedDelivery? = null
    private val deliveryPending: Boolean get() = stagedDelivery != null
    private val quoteCommit = Mutex()
    private var storageConflict = false

    /** A conflicting quote write means this session's version, Q or offers are stale. */
    private fun recordQuoteWrite(result: EditorDraftStore.StoreWriteResult?) {
        if (result is EditorDraftStore.StoreWriteResult.Conflict) storageConflict = true
    }

    /**
     * ED-132: after a storage conflict, Reload and Ignore first reread the row's version, Q and offers.
     * The field (C) is never replaced: a different stored body comes back as an offer (ED-121).
     */
    suspend fun reconcileAfterConflict() = quoteCommit.withLock {
        if (!storageConflict || submission.drafts.invalidated) return@withLock
        val live = bodyFieldState.text.toString()
        val entry = submission.restore(draftKey)
        if (!submission.isInitialized) return@withLock
        storageConflict = false
        if (entry?.draft?.body == live) submission.drafts.resumeContent()
        // A replaced or expanded Q needs its own GET. Keep the live field, releasing the old seal.
        stagedDelivery = stagedDeliveryFor(submission.drafts.pendingInlineQuoteRequest)
        refreshOffers()
    }

    fun refreshOffers() {
        // ED-121: an offer identical to the field is hidden from the list, not deleted (see visibleOver).
        val offers = submission.drafts.availableOffers.takeUnless { submission.drafts.invalidated }.orEmpty()
            .visibleOver(bodyFieldState.text.toString())
        updateState { it.copy(draftOffers = offers, restorableDraft = offers.firstOrNull()?.draft?.body) }
        if (selectedOffer != null && submission.drafts.available(selectedOffer) == null) {
            selectedOffer = null
            mergedDraftOffer = null
        }
    }

    /** At form hydration: hide the offers equal to the field, keeping the others reachable (ED-121). */
    fun hideOffersEqualToField() {
        val live = bodyFieldState.text.toString()
        updateState {
            val (visible, first) = narrowDraftOffers(it.draftOffers, it.restorableDraft, live)
            it.copy(draftOffers = visible, restorableDraft = first)
        }
    }

    /** ED-132: stage once; only the body + request CAS below can make this delivery durable. */
    private fun insertQuote(delivery: StagedDelivery) {
        stagedDelivery = delivery
        val live = bodyFieldState.text.toString()
        val quote = filterEditorQuotes(delivery.body.trimEnd(), live, allowUnclosedParent = true).body
        val merge = insertEditorQuotes(live, quote.trimEnd(), submission.drafts.provenanceFor(live))
        val result = if (live.isBlank() && merge.body.isNotBlank()) merge.copy(body = merge.body + "\n") else merge
        if (result.body != live) replaceBody(result.body)
        if (live.isBlank()) resetUndoBaseline()
        previousBody = bodyFieldState.text.toString()
        submission.drafts.stageBodyMerge(result)
        updateState { it.copy(draftHydratedFromForm = true, quoteCommitPending = true) }
    }

    /**
     * ED-88 (#1616) — called once per SEALED delivery : the quoted body and the erased request were
     * written together, with every requested quote still in the field. Ignoring without delivery
     * never calls it, including when an inserted quote was deleted before the write succeeded.
     */
    var quoteDeliveryObserver: (PendingInlineQuoteRequest) -> Unit = {}

    /** Returns null when content validation leaves the request pending. */
    suspend fun deliverQuote(
        request: PendingInlineQuoteRequest,
        body: String,
        settleStagedQuote: Boolean,
    ): EditorDraftStore.StoreWriteResult? = quoteCommit.withLock {
        if (submission.drafts.pendingInlineQuoteRequest != request) {
            return@withLock EditorDraftStore.StoreWriteResult.Conflict
        }
        val staged = stagedDeliveryFor(request)
        if (staged != null) return@withLock commitQuoteLocked(staged, abandonMissingQuotes = settleStagedQuote)
        if (!request.isDeliveredIn(body, body)) return@withLock null
        commitQuoteLocked(StagedDelivery(request, body).also(::insertQuote))
    }

    private fun stagedDeliveryFor(request: PendingInlineQuoteRequest?): StagedDelivery? =
        stagedDelivery?.takeIf { it.request == request }

    /** ED-88: an explicit settlement can save the field and clear an incomplete delivery without a seal. */
    private suspend fun commitQuoteLocked(
        delivery: StagedDelivery,
        abandonMissingQuotes: Boolean = false,
    ): EditorDraftStore.StoreWriteResult? {
        val (request, deliveredBody) = delivery
        val live = bodyFieldState.text.toString()
        val sealsDelivery = request.isDeliveredIn(live, deliveredBody, allowUnclosedParent = true)
        if (!sealsDelivery && !abandonMissingQuotes) return null
        val snapshot = EditorDraftStore.Draft(live, isPrivate = true,
            bodyProvenance = submission.drafts.provenanceFor(live), offerToResolve = pendingOfferResolution())
        val result = submission.drafts.consumeInlineQuoteRequest(
            request, snapshot, deliveredBody = deliveredBody.takeIf { sealsDelivery },
        )
        if (result is EditorDraftStore.StoreWriteResult.Written) {
            stagedDelivery = null
            if (sealsDelivery) quoteDeliveryObserver(request)
        }
        recordQuoteWrite(result)
        updateState { it.copy(quoteCommitPending = deliveryPending) }
        submission.resolveDraftWrite(result)
        if (!deliveryPending) scheduleAutosave()
        return result
    }

    init {
        submission.drafts.checkpointObserver = { draft, version, result ->
            if (!submission.drafts.invalidated) {
                if (result == null) captureCheckpoint(draft, version)
                else restoration.completed(draft, version, result)
            }
        }
    }

    suspend fun restore() {
        restoreDraftIfAny()
        draftRestored = true
        updateState { it.copy(isInitializing = false) }
        refreshOffers()
        if (bodyEditedBeforeHydration && !restoredContent) scheduleAutosave()
    }

    /** ED-81/170: durable status wins over every offer and server prefill. */
    private suspend fun restoreDraftIfAny() {
        val entry = submission.restore(draftKey)
        val owner = submission.drafts.owner
        if (restoration.isRecreation && !restoration.belongsTo(owner, draftKey)) {
            saved.remove<String>(DRAFT_RESTORE_OFFER_FINGERPRINT_KEY)
        }
        restoration.bind(owner, draftKey)
        val resolution = restoration.resolve(entry, owner, draftKey)
        if (submission.blocksMutation) return
        if (resolution == EditorSessionRestore.None && !restoration.isRecreation &&
            entry?.draft?.bodyProvenance?.isQuoteOnly(entry.draft.body) == true
        ) submission.resolveDraftWrite(submission.drafts.discardQuoteOnly())
        submission.drafts.offers.firstOrNull()?.let { offerDraftRestore(it.draft) }
        if (entry == null) return
        when (resolution) {
            EditorSessionRestore.Resume, EditorSessionRestore.Uncertain -> {
                if (resolution == EditorSessionRestore.Resume) submission.drafts.resumeContent()
                val matching = restoration.matches(entry, owner, draftKey)
                restoreSessionContent(entry.draft, matching)
                if (matching) bodyFieldState.edit { selection = restoration.selection(length) }
            }
            EditorSessionRestore.Offer -> offerDraftRestore(entry.draft)
            EditorSessionRestore.None -> Unit
        }
    }

    private fun restoreSessionContent(draft: EditorDraftStore.Draft, certified: Boolean) {
        restoredContent = true
        replaceBody(draft.body)
        resetUndoBaseline()
        previousBody = draft.body
        val bodyKnown = certified || draft.body.isNotBlank()
        if (bodyKnown) restoration.decide(EditorSessionField.Body)
        updateState {
            it.copy(draftHydratedFromForm = bodyKnown,
                restorableDraft = submission.drafts.offers.firstOrNull { offer ->
                    offer.draft.body != draft.body
                }?.draft?.body)
        }
    }

    private fun offerDraftRestore(draft: EditorDraftStore.Draft) {
        val body = draft.body
        if (body.isBlank()) return
        val ignored = saved.get<String>(DRAFT_RESTORE_OFFER_FINGERPRINT_KEY) == draft.restoreOfferFingerprint()
        val snapshot = readState()
        val liveBody = bodyFieldState.text.toString()
        val canOffer = liveBody != body && (liveBody.isBlank() || liveBody == snapshot.draftHydratedContent)
        if (!ignored && canOffer) updateState { it.copy(restorableDraft = body) }
    }

    fun onBodyChanged(body: String) {
        updateState { it.copy(bodyText = body) }
        if (body != previousBody) {
            decideBody()
            previousBody = body
            scheduleAutosave()
        }
    }

    fun decideBody() {
        bodyEditedBeforeHydration = true
        restoration.decide(EditorSessionField.Body)
    }

    private fun replaceBody(body: String) {
        clearToolSelection()
        Snapshot.withMutableSnapshot {
            bodyCaretRevealResetKey++
            bodyFieldState.edit {
                replace(0, length, body)
                selection = TextRange(length)
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    private fun resetUndoBaseline() {
        // A late quote must preserve edits made while the form was loading, including deleted text.
        if (!bodyEditedBeforeHydration) bodyFieldState.undoState.clearHistory()
    }

    /** Ordinary form hydration only; durable Q is an insertion through insertQuote, never a seed. */
    fun hydrateBody(initial: String) {
        if (readState().draftHydratedFromForm) return
        val existing = bodyFieldState.text.toString()
        val hydrate = restoration.canHydrate(EditorSessionField.Body, existing.isBlank())
        // A fresh opening quote is an insertion around live edits (R0c), not a restored default.
        val insertOpeningQuote = !restoredContent
        if (initial.isNotBlank() && (hydrate || insertOpeningQuote)) {
            bodyEditedBeforeHydration = bodyEditedBeforeHydration || existing.isNotEmpty()
            val separator = if (initial.endsWith('\n')) "\n" else "\n\n"
            Snapshot.withMutableSnapshot {
                if (existing.isBlank()) bodyCaretRevealResetKey++
                clearToolSelection()
                bodyFieldState.editBbcode { _, _, _ ->
                    val combined = if (existing.isBlank()) initial else initial + separator + existing
                    BbcodeFormatResult(combined, combined.length, combined.length)
                }
            }
            resetUndoBaseline()
            previousBody = bodyFieldState.text.toString()
        }
        updateState {
            it.copy(
                draftHydratedFromForm = true,
                draftHydratedContent = initial.takeIf { hydrate || insertOpeningQuote }.orEmpty(),
            )
        }
        if (initial.isNotBlank() && existing.isNotBlank()) scheduleAutosave()
    }

    private fun selectOffer(offerId: String?): String? {
        val snapshot = readState()
        val selected = if (offerId == null) snapshot.draftOffers.firstOrNull()
            else snapshot.draftOffers.firstOrNull { it.id == offerId }
        if (!snapshot.canDecideDraftOffer(selected?.id)) return null
        selectedOffer = selected
        val legacy = snapshot.restorableDraft.takeIf { offerId == null && snapshot.draftOffers.isEmpty() }
        return selectedOffer?.draft?.body ?: legacy
    }

    /** ED-89: D, retained delivered quotes, then live typing; apply one undoable mutation. */
    fun restoreOfferedDraft(offerId: String? = null) {
        val offeredBody = selectOffer(offerId) ?: return
        val liveBody = bodyFieldState.text.toString()
        val merge = mergeEditorBody(offeredBody, liveBody, provenance = submission.drafts.provenanceFor(liveBody))
        val needsMerge = mergedDraftOffer != offeredBody
        mergedDraftOffer = offeredBody
        restoredOfferAwaitingWrite = offeredBody
        if (needsMerge) replaceBody(merge.body)
        if (needsMerge) submission.drafts.stageBodyMerge(merge)
        restoration.decide(EditorSessionField.Body)
        updateState { it.copy(restorableDraft = null, draftHydratedFromForm = true) }
        resolveOffer(offeredBody, restoring = true)
    }

    private fun resolveOffer(body: String, restoring: Boolean = false) {
        if (resolvingOffer) return
        resolvingOffer = true
        updateState { it }
        decisionCompleted = CompletableDeferred()
        scope.launch {
            try {
                submission.flush(null)
                val offer = selectedOffer ?: submission.drafts.offered(body)
                val live = bodyFieldState.text.toString()
                val provenance = submission.drafts.provenanceFor(live)
                val draft = EditorDraftStore.Draft(body = live, isPrivate = true, bodyProvenance = provenance,
                    offerToResolve = offer.takeIf { restoring })
                val result = if (offer != null && !restoring) submission.drafts.resolveOffer(offer, draft)
                    else submission.persist(draft)
                submission.resolveDraftWrite(result)
                if (result !is EditorDraftStore.StoreWriteResult.Written && !submission.drafts.invalidated) {
                    updateState { it.copy(restorableDraft = body) }
                } else if (result is EditorDraftStore.StoreWriteResult.Written) {
                    if (!restoring) saved[DRAFT_RESTORE_OFFER_FINGERPRINT_KEY] =
                        EditorDraftStore.Draft(body = body, isPrivate = true).restoreOfferFingerprint()
                    restoredOfferAwaitingWrite = null
                    mergedDraftOffer = null
                    refreshOffers()
                }
            } finally {
                restoredOfferAwaitingWrite = null
                resolvingOffer = false
                updateState { it }
                decisionCompleted?.complete(Unit)
                decisionCompleted = null
                scheduleAutosave()
            }
        }
    }

    /** ED-121: consume only this offer, preserving live input and any pending request. */
    fun discardOfferedDraft(offerId: String? = null) {
        val body = selectOffer(offerId) ?: return
        // A listed discard closes the sheet only after the durable result removes its last offer.
        if (offerId == null) updateState { it.copy(restorableDraft = null) }
        resolveOffer(body)
    }

    /** A failed GET or an undecided offer cannot certify an unknown/placeholder body (#1574). */
    fun draftSnapshot(): EditorDraftStore.Draft? {
        val snapshot = readState()
        val liveBody = bodyFieldState.text.toString()
        val bodyKnown = snapshot.draftHydratedFromForm || bodyEditedBeforeHydration
        val undecidedOffer = snapshot.restorableDraft != null &&
            (liveBody.isBlank() || liveBody == snapshot.draftHydratedContent)
        if (deliveryPending || !restoration.canCheckpoint(bodyKnown, undecidedOffer)) return null
        val provenance = submission.drafts.provenanceFor(liveBody)
        return EditorDraftStore.Draft(body = liveBody, isPrivate = true, bodyProvenance = provenance,
            offerToResolve = pendingOfferResolution())
    }

    /**
     * ED-121: the D merged into the field by a Restore whose write has not succeeded yet. Every later
     * write of C (autosave, quote delivery, send) carries it, so a merged D never stays offered.
     */
    fun pendingOfferResolution(): EditorDraftStore.DraftOffer? {
        val restoring = restoredOfferAwaitingWrite ?: mergedDraftOffer
        return selectedOffer?.takeIf { restoring != null } ?: restoring?.let(submission.drafts::offered)
    }

    /**
     * ED-132: a delivered quote whose C/Q transaction is pending or failed seals [draftSnapshot].
     * A close settles it first (without a delivery seal if any quote is missing), then saves the
     * field as it is now, typing made since included.
     * When that transaction still fails, nothing typed since the delivery can be saved without
     * risking a duplicate quote: false. False as well when the last write of the field is refused
     * by the store (failure or conflict) while the field holds content the row does not. The caller
     * then asks before abandoning that typing. Nothing to write is not a failure.
     */
    suspend fun flushForClose(): Boolean {
        quoteCommit.withLock {
            stagedDeliveryFor(submission.drafts.pendingInlineQuoteRequest)?.let {
                commitQuoteLocked(it, abandonMissingQuotes = true)
            }
        }
        return !deliveryPending && submission.flushForClose(
            live = { EditorDraftStore.Draft(body = bodyFieldState.text.toString(), isPrivate = true) },
            snapshot = ::draftSnapshot,
        )
    }

    /**
     * ED-132: release the reply from the displayed [quote]. An empty row after a conflict also
     * releases the reply. A replacement request stays pending for the user to retry.
     */
    suspend fun ignoreQuote(quote: PendingReplyQuote): Boolean {
        // An unreadable row can only be discarded at the version the session originally saw.
        var result = when (quote) {
            is PendingReplyQuote.Unreadable -> quoteCommit.withLock {
                submission.drafts.discardUnreadableInlineQuoteRequest(quote.version)
            }
            is PendingReplyQuote.Readable -> {
                reconcileAfterConflict()
                writeIgnoredQuote(quote.request)
            }
        }
        if (result is EditorDraftStore.StoreWriteResult.Conflict) {
            // Retry a stale version once, keeping the identity of the request the user ignored.
            recordQuoteWrite(result)
            reconcileAfterConflict()
            result = (quote as? PendingReplyQuote.Readable)?.let { writeIgnoredQuote(it.request) }
        }
        recordQuoteWrite(result)
        submission.resolveDraftWrite(result)
        val alreadyConsumed = result == null && submission.isInitialized &&
            submission.drafts.pendingInlineQuoteRequest == null
        return result is EditorDraftStore.StoreWriteResult.Written || alreadyConsumed
    }

    private suspend fun writeIgnoredQuote(request: PendingInlineQuoteRequest): EditorDraftStore.StoreWriteResult? =
        quoteCommit.withLock {
            if (!submission.isInitialized || submission.drafts.pendingInlineQuoteRequest != request) {
                return@withLock null
            }
            val delivered = stagedDeliveryFor(request)
            if (delivered != null) commitQuoteLocked(delivered, abandonMissingQuotes = true)
            else submission.drafts.consumeInlineQuoteRequest(request)
        }

    /** Debounced while visible, immediate while stopped; a stale owner never writes private content. */
    fun scheduleAutosave() {
        if (!draftRestored || resolvingOffer) return
        if (screenStopped) {
            if (stoppedDraft != draftSnapshot()) persistDraftNow()
        } else submission.autosave(::draftSnapshot)
    }

    fun onStarted() { screenStopped = false }
    fun onStopped() {
        screenStopped = true
        persistDraftNow()
    }

    /** Capture live input before suspension, even before the text mirror or debounce has run. */
    fun persistDraftNow() {
        if (!draftRestored || submission.blocksClose || submission.drafts.invalidated) return
        val draft = draftSnapshot() ?: return
        // Consume the body decision before suppressing this revision's delayed mirror.
        if (draft.body != previousBody) decideBody()
        // This live revision is checkpointed now; its delayed mirror must not rearm autosave.
        previousBody = draft.body
        val version = maxOf(submission.drafts.nextContentVersion, lastCheckpointVersion + 1)
        lastCheckpointVersion = version
        pendingCheckpoints++
        stoppedDraft = draft
        captureSessionCheckpoint(draft, version)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = submission.flush(::draftSnapshot)
                restoration.completed(draft, version, result)
            } finally {
                pendingCheckpoints--
                if (pendingCheckpoints == 0) lastCheckpointVersion = 0L
            }
        }
    }

    private fun captureCheckpoint(draft: EditorDraftStore.Draft, version: Long) {
        if (version >= lastCheckpointVersion &&
            draft.body == bodyFieldState.text.toString()
        ) captureSessionCheckpoint(draft, version)
    }

    private fun captureSessionCheckpoint(draft: EditorDraftStore.Draft, version: Long) {
        restoration.capture(
            EditorSessionCheckpoint(draft, version, bodyFieldState.selection,
                restoration.scrollToRestore ?: bodyScrollState.value), bodyKnown = true,
        )
    }

    /** The retained VM already owns its scroll on rotation; process restoration waits for layout. */
    suspend fun restoreBodyScroll() {
        restoration.scrollToRestore?.let { position ->
            val target = position.coerceAtMost(bodyScrollState.maxValue)
            bodyScrollState.scrollTo(target)
            if (bodyScrollState.value == target) restoration.scrollRestored()
        }
    }

    fun invalidate() = restoration.invalidate()

    private companion object {
        const val DRAFT_RESTORE_OFFER_FINGERPRINT_KEY = "draft_restore_offer_fingerprint"
    }
}

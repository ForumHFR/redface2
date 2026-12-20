package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import fr.forumhfr.redface2.core.domain.author.isRf2Creator
import fr.forumhfr.redface2.core.domain.author.resolveAuthorRolePill
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.editor.PendingInlineQuoteRequest
import fr.forumhfr.redface2.core.domain.ego.deriveEgoCanonicalPseudo
import fr.forumhfr.redface2.core.domain.ego.isEgoPost
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.model.AuthorRole
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.model.postContentExcerpt
import fr.forumhfr.redface2.core.model.write.PrivateMessageQuote
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.model.write.QuoteLocator
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.ui.error.sharedLabelResOrNull
import fr.forumhfr.redface2.core.ui.feedback.showAcknowledgement
import fr.forumhfr.redface2.core.ui.icon.RedfaceVectorIcon
import fr.forumhfr.redface2.core.ui.pager.PageFab
import fr.forumhfr.redface2.core.ui.pager.PageFabDefaults
import fr.forumhfr.redface2.core.ui.pager.PageNavigation
import fr.forumhfr.redface2.core.ui.pager.PageNavigationActions
import fr.forumhfr.redface2.core.ui.post.AuthorRolePill
import fr.forumhfr.redface2.core.ui.post.CreatorPseudoText
import fr.forumhfr.redface2.core.ui.post.HiddenPostCard
import fr.forumhfr.redface2.core.ui.post.PostHeaderQuoteActions
import fr.forumhfr.redface2.core.ui.post.PostIdentityBand
import fr.forumhfr.redface2.core.ui.post.PostIdentityHeader
import fr.forumhfr.redface2.core.ui.post.PostImageActions
import fr.forumhfr.redface2.core.ui.post.PostImageMenuSheet
import fr.forumhfr.redface2.core.ui.post.PostImageTarget
import fr.forumhfr.redface2.core.ui.post.PostListScaffold
import fr.forumhfr.redface2.core.ui.post.PostMediaDiskCachePolicy
import fr.forumhfr.redface2.core.ui.post.ReadingPostCard
import fr.forumhfr.redface2.core.ui.post.ReadingPostCardPresentation
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.core.ui.post.quoteSelectionActions
import fr.forumhfr.redface2.core.ui.post.readingContentColors
import fr.forumhfr.redface2.core.ui.post.releasePostSelectionOnTap
import fr.forumhfr.redface2.core.ui.post.sharePostImageUrl
import fr.forumhfr.redface2.core.ui.post.viewerRequestFor
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import fr.forumhfr.redface2.core.ui.viewer.ImageViewerRequest
import fr.forumhfr.redface2.core.ui.zoom.PinchZoomState
import fr.forumhfr.redface2.core.ui.zoom.pinchZoomTransform
import fr.forumhfr.redface2.core.ui.zoom.rememberPinchZoomState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/**
 * One private-message conversation (#298): renders the messages of a `cat=prive` thread,
 * reusing the shared [ReadingPostCard]; replying rides the [ThreadReplyFab] (#301). The
 * ViewModel receives its arguments via Hilt assisted injection ([PrivateMessageThreadRequest]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList") // Screen host: request + nav callbacks + multi-recipient hint + actions slot.
fun PrivateMessageThreadScreen(
    request: PrivateMessageThreadRequest,
    // Ephemeral UI hint from the inbox row (the route stays opaque, carrying only threadId/page).
    // Complements the page-proven [PrivateMessageThread.isMultiRecipient] so a MultiMP/DT whose
    // current page shows a single other author still reads "Interlocuteurs multiples".
    isMultiRecipientHint: Boolean,
    onLoaded: () -> Unit,
    onBack: () -> Unit,
    pendingSubmitResult: PrivateMessageSubmitResult? = null,
    onSubmitResultConsumed: (PrivateMessageSubmitResult) -> Unit = {},
    onReply: (threadId: Int, page: Int) -> Unit,
    onEdit: (threadId: Int, page: Int, numreponse: Int) -> Unit = { _, _, _ -> },
    // #1074 — per-message footer action. The quote target is typed before navigation; no private
    // href or BBCode enters the route.
    onQuote: (threadId: Int, page: Int, quote: PrivateMessageQuote) -> Unit,
    // #1074 — scope-filtered basket state is owned by :app; this feature only renders and mutates
    // the current conversation's selections. Complete locators stay inside each QuoteSelection.
    multiQuoteSelections: List<QuoteSelection> = emptyList(),
    appliedBlockedAuthors: Map<String, Long> = emptyMap(),
    onToggleMultiQuote: (QuoteSelection, Map<String, Long>) -> Unit = { _, _ -> },
    onMultiQuote: (threadId: Int, page: Int) -> Unit = { _, _ -> },
    onClearMultiQuote: () -> Unit = {},
    onPruneMultiQuotes: (Set<Int>, Map<String, Long>) -> Unit = { _, _ -> },
    // #618 — owner-only entry to the recipient editor, from the « Participants » sheet. Navigates to
    // the reply composer with the recipient-manager sheet auto-opened (member changes ship as a reply).
    onManageRecipients: (threadId: Int, page: Int) -> Unit = { _, _ -> },
    // #1042 — tapping a message's avatar or pseudo opens the profile surface. Same contract as the
    // topic's onOpenProfile: the host owns the navigation (the app-level profile sheet), the screen
    // only supplies the identity of the tapped author. Default no-op mirrors the topic screen.
    onOpenProfile: (userId: Int, pseudo: String, avatarUrl: String?) -> Unit = { _, _, _ -> },
    /** #182 — opens the fullscreen viewer while preserving the MP no-disk-cache policy. */
    onOpenImageViewer: (ImageViewerRequest) -> Unit = {},
    topBarActions: @Composable (() -> Unit)? = null,
) {
    val viewModel = hiltViewModel<PrivateMessageThreadViewModel, PrivateMessageThreadViewModel.Factory>(
        creationCallback = { factory -> factory.create(request) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mode = state.mode
    val networkLoadedThread = mode.networkLoadedThreadOrNull()

    PrivateMessageThreadPrefetchLifecycleGate(viewModel::setPrefetchActive)

    LaunchedEffect(networkLoadedThread) {
        if (networkLoadedThread != null) onLoaded()
    }

    // #1040 lot 6 — editor→retained-ViewModel handoff. The event id keys one consumption even when
    // the editor payload is identical to the previous one; :app clears its slot once applied.
    // The auth flow may arrive after the handoff: retry it when the account becomes known.
    PrivateMessageSubmitResultEffect(
        pendingSubmitResult, state.connectedPseudo, viewModel::applySubmitResult, onSubmitResultConsumed,
    )

    // #351 — one-shot effects (same idiom as TopicScreen): a keep-content load failure keeps the
    // page on screen and surfaces a Toast inviting a retry (pull again / tap the pager again).
    val context = LocalContext.current
    val refreshFailedMsg = stringResource(R.string.messages_thread_refresh_failed)
    val quotePreparationFailedMsg = stringResource(R.string.messages_quote_preparation_failed)
    val imageShareFailedMsg = stringResource(
        fr.forumhfr.redface2.core.ui.R.string.post_image_menu_share_failed,
    )
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                PrivateMessageThreadEffect.RefreshFailed -> {
                    android.widget.Toast.makeText(
                        context,
                        refreshFailedMsg,
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
                PrivateMessageThreadEffect.QuotePreparationFailed -> {
                    android.widget.Toast.makeText(
                        context,
                        quotePreparationFailedMsg,
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
                PrivateMessageThreadEffect.ImageSaved -> {
                    android.widget.Toast.makeText(
                        context,
                        R.string.messages_image_menu_saved,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                PrivateMessageThreadEffect.ImageSaveFailedFetch -> {
                    android.widget.Toast.makeText(
                        context,
                        R.string.messages_image_menu_save_failed_fetch,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                PrivateMessageThreadEffect.ImageSaveFailedStorage -> {
                    android.widget.Toast.makeText(
                        context,
                        R.string.messages_image_menu_save_failed_storage,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                PrivateMessageThreadEffect.ImageSaveFailedTooLarge -> {
                    android.widget.Toast.makeText(
                        context,
                        R.string.messages_image_menu_save_failed_too_large,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                is PrivateMessageThreadEffect.ShareImage -> {
                    sharePostImageUrl(context, effect.url, imageShareFailedMsg)
                }
            }
        }
    }

    PrivateMessageThreadContent(
        state = state,
        isMultiRecipientHint = isMultiRecipientHint,
        callbacks = PrivateMessageThreadCallbacks(
            onBack = onBack,
            onEdit = { message -> onEdit(request.threadId, state.page, message.numreponse) },
            onEditAcknowledgementPresented = viewModel::editAcknowledgementPresented,
            onReply = { onReply(request.threadId, state.page) },
            onQuote = { selection ->
                viewModel.enqueueQuote(selection) { page, quote -> onQuote(request.threadId, page, quote) }
            },
            onToggleMultiQuote = { selection ->
                val content = mode as? PrivateMessageThreadUiState.Mode.Content
                onToggleMultiQuote(selection, content?.blockedAuthorsAddedAt.orEmpty())
            },
            onMultiQuote = { page, selections ->
                val quotes = selections.map { selection ->
                    val locator = selection.locator
                    PendingInlineQuoteRequest.Quote(
                        locator.numreponse, locator.page, requireNotNull(locator.ref), selection.body,
                    )
                }
                viewModel.enqueueQuotes(quotes) { onMultiQuote(request.threadId, page) }
            },
            onClearMultiQuote = onClearMultiQuote,
            onPruneMultiQuotes = onPruneMultiQuotes,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onSelectPage = viewModel::selectPage,
            observePagePreview = viewModel::observePagePreview,
            liveState = { viewModel.state.value },
            onGoToCitedPost = viewModel::goToCitedMessage,
            onAnchorSettled = viewModel::reportPageAnchor,
            onPageLandingConsumed = viewModel::acknowledgePageLanding,
            onOpenRoster = viewModel::openRoster,
            onDismissRoster = viewModel::dismissRoster,
            onRetryRoster = viewModel::retryRoster,
            onManageRecipients = {
                viewModel.dismissRoster()
                onManageRecipients(request.threadId, state.page)
            },
            onOpenProfile = onOpenProfile,
            onOpenImageViewer = onOpenImageViewer,
            onSetAuthorBlocked = viewModel::setAuthorBlocked,
            onSaveImage = viewModel::saveImage,
            onShareImage = viewModel::shareImage,
        ),
        presentation = PrivateMessageThreadPresentation(
            multiQuoteSelections = multiQuoteSelections,
            appliedBlockedAuthors = appliedBlockedAuthors,
        ),
        topBarActions = topBarActions,
    )
}

/** Retries the same pending handoff when authentication becomes available to the retained reader. */
@Composable
internal fun PrivateMessageSubmitResultEffect(
    pendingSubmitResult: PrivateMessageSubmitResult?,
    connectedPseudo: String?,
    applySubmitResult: (PrivateMessageSubmitResult) -> Boolean,
    onSubmitResultConsumed: (PrivateMessageSubmitResult) -> Unit,
) {
    LaunchedEffect(pendingSubmitResult?.eventId, connectedPseudo) {
        pendingSubmitResult?.let { result ->
            if (applySubmitResult(result)) onSubmitResultConsumed(result)
        }
    }
}

/**
 * ADR-013 foreground gate. The ViewModel may outlive this composition in the navigation back stack,
 * so authenticated prefetch is enabled only while the owning entry is composed and RESUMED.
 */
@Composable
internal fun PrivateMessageThreadPrefetchLifecycleGate(onActiveChanged: (Boolean) -> Unit) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val currentOnActiveChanged by rememberUpdatedState(onActiveChanged)
    val active = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    DisposableEffect(active) {
        if (active) currentOnActiveChanged(true)
        onDispose {
            if (active) currentOnActiveChanged(false)
        }
    }
}

/** Cache content is display-only; navigation/badge callbacks belong to the network revalidation. */
internal fun PrivateMessageThreadUiState.Mode.networkLoadedThreadOrNull() =
    (this as? PrivateMessageThreadUiState.Mode.Content)
        ?.takeIf { it.source == PrivateMessageThreadPage.Source.NETWORK }
        ?.thread

/**
 * Host-owned basket snapshot for [PrivateMessageThreadContent], including the last blacklist
 * applied to these selections. Both survive a reader composition replacement.
 */
internal data class PrivateMessageThreadPresentation(
    val multiQuoteSelections: List<QuoteSelection> = emptyList(),
    val appliedBlockedAuthors: Map<String, Long> = emptyMap(),
)

/** Landing value + its compare-and-clear callback travel as one screen-owned protocol. */
internal data class PrivateMessageLandingPresentation(
    val landing: PrivateMessagePageLanding? = null,
    val onConsumed: (PrivateMessagePageLanding) -> Unit = {},
)

private sealed interface PrivateMessageLandingAction {
    data object None : PrivateMessageLandingAction
    data object Top : PrivateMessageLandingAction
    data class Anchor(val value: PrivateMessageScrollAnchor) : PrivateMessageLandingAction
    data class CitedMessage(val index: Int) : PrivateMessageLandingAction
}

private data class PrivateMessageLandingDecision(
    val action: PrivateMessageLandingAction,
    val acknowledge: Boolean = false,
    val alignWithoutScroll: Boolean = false,
)

/** Data-only snapshot consumed by the pure landing arbitration. */
private data class PrivateMessageLandingDecisionInputs(
    val landing: PrivateMessagePageLanding?,
    val connectedPseudo: String?,
    val renderedPage: Int,
    val citedTargetIndex: Int?,
    val isRefreshing: Boolean,
    val lastRenderedPage: Int?,
)

/** Pure landing arbitration; kept outside Compose to bound the effect's complexity. */
private fun decidePrivateMessageLanding(
    inputs: PrivateMessageLandingDecisionInputs,
): PrivateMessageLandingDecision {
    val landing = inputs.landing
    val citedTargetIndex = inputs.citedTargetIndex
    if (landing == null) {
        return when {
            inputs.lastRenderedPage == null -> PrivateMessageLandingDecision(
                action = PrivateMessageLandingAction.None,
                alignWithoutScroll = true,
            )
            inputs.lastRenderedPage != inputs.renderedPage -> PrivateMessageLandingDecision(
                action = PrivateMessageLandingAction.Top,
            )
            else -> PrivateMessageLandingDecision(PrivateMessageLandingAction.None)
        }
    }
    val landingOwnedHere =
        landing.account == inputs.connectedPseudo && landing.page == inputs.renderedPage
    return when {
        !landingOwnedHere -> PrivateMessageLandingDecision(
            action = PrivateMessageLandingAction.None,
            acknowledge = true,
        )
        landing is PrivateMessagePageLanding.CitedMessage && citedTargetIndex != null ->
            PrivateMessageLandingDecision(
                action = PrivateMessageLandingAction.CitedMessage(citedTargetIndex),
                acknowledge = true,
            )
        // The cache page is already on screen. Cancelling the jump must not look like a new page.
        landing is PrivateMessagePageLanding.CitedMessage && inputs.isRefreshing ->
            PrivateMessageLandingDecision(PrivateMessageLandingAction.None, alignWithoutScroll = true)
        landing is PrivateMessagePageLanding.CitedMessage -> PrivateMessageLandingDecision(
            action = PrivateMessageLandingAction.Top,
            acknowledge = true,
        )
        landing is PrivateMessagePageLanding.Anchor -> PrivateMessageLandingDecision(
            action = PrivateMessageLandingAction.Anchor(landing.anchor),
            acknowledge = true,
        )
        else -> PrivateMessageLandingDecision(
            action = PrivateMessageLandingAction.Top,
            acknowledge = true,
        )
    }
}

/** Compose-owned objects and rendered values needed to apply one landing decision. */
internal data class PrivateMessageLandingRenderContext(
    val listState: LazyListState,
    val thread: PrivateMessageThread,
    val connectedPseudo: String?,
    val isRefreshing: Boolean,
    val alignment: PrivateMessageListAlignment,
    val placement: ThreadPlacement? = null,
)

/**
 * #351/#1074/#1040 — unique MP landing authority. The ViewModel resolves one candidate per page:
 * cited message (explicit, highest priority), saved session anchor, or default top. Cache content
 * and that candidate arrive atomically; the network revalidation retains the same value, so an
 * anchor/top landing is never restarted. A cited target missing from cache waits while refresh is
 * active, then resolves against the terminal page (top fallback only for an actual missing target).
 *
 * [PrivateMessageListAlignment.onLandingApplied] runs only AFTER the scroll, closing the content /
 * position mismatch window. The acknowledgement is compare-and-clear in the ViewModel; a stale
 * completion may acknowledge only its exact generation/account/page value.
 */
@Composable
internal fun PrivateMessagePageLandingEffect(
    context: PrivateMessageLandingRenderContext,
    presentation: PrivateMessageLandingPresentation,
) {
    val lastRenderedPage = remember(context.alignment) { mutableStateOf<Int?>(null) }
    val currentOnConsumed by rememberUpdatedState(presentation.onConsumed)
    val landing = presentation.landing
    val renderedPage = context.thread.page
    val citedTargetIndex = (landing as? PrivateMessagePageLanding.CitedMessage)?.let { cited ->
        context.thread.messages.indexOfFirst { message -> message.numreponse == cited.numreponse }
            .takeIf { index -> index >= 0 }
    }
    // The decision, rather than raw refresh/messages, keys the effect. Anchor/top decisions remain
    // equal across cache→network; a cited target absent from cache changes exactly once at terminal.
    val decision = decidePrivateMessageLanding(
        PrivateMessageLandingDecisionInputs(
            landing = landing,
            connectedPseudo = context.connectedPseudo,
            renderedPage = renderedPage,
            citedTargetIndex = citedTargetIndex,
            isRefreshing = context.isRefreshing,
            lastRenderedPage = lastRenderedPage.value,
        ),
    )
    LaunchedEffect(context.alignment, context.placement, renderedPage, landing, decision) {
        context.placement?.let { expected ->
            snapshotFlow { context.alignment.placed }.first { it == expected }
        }
        val scrolled = when (val action = decision.action) {
            is PrivateMessageLandingAction.Anchor -> {
                context.listState.scrollToItem(action.value.index, action.value.offset)
                true
            }
            is PrivateMessageLandingAction.CitedMessage -> {
                context.listState.scrollToItem(action.index)
                true
            }
            PrivateMessageLandingAction.Top -> {
                context.listState.scrollToItem(0)
                true
            }
            PrivateMessageLandingAction.None -> false
        }

        if (scrolled || decision.alignWithoutScroll) {
            context.alignment.onLandingApplied(renderedPage)
            lastRenderedPage.value = renderedPage
        }
        if (landing != null && decision.acknowledge) {
            currentOnConsumed(landing)
        }
    }
}

/**
 * State-hoisted callbacks for [PrivateMessageThreadContent]. Keeping this seam free of Hilt makes
 * the complete thread surface characterizable in JVM Compose tests while the public screen remains
 * the sole owner of the ViewModel and route arguments.
 */
internal typealias CitedPostWithDepartureAnchor = (
    page: Int,
    numreponse: Int,
    departureAnchor: PrivateMessageScrollAnchor?,
) -> Unit

@Suppress("LongParameterList") // One state-hoisted action per independent control on the complete surface.
internal data class PrivateMessageThreadCallbacks(
    val onBack: () -> Unit,
    val onReply: () -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onSelectPage: (page: Int, departureAnchor: PrivateMessageScrollAnchor?) -> Unit,
    val observePagePreview: (Int) -> Flow<ThreadPreviewSource?> = { flowOf(null) },
    /** Guard synchronous input and late settles before the screen collector has caught up. */
    val liveState: (() -> PrivateMessageThreadUiState)? = null,
    val onOpenRoster: () -> Unit,
    val onDismissRoster: () -> Unit,
    val onRetryRoster: () -> Unit,
    val onManageRecipients: () -> Unit,
    /** Parsed quote-header target; production routes it to the page-scoped ViewModel landing. */
    val onGoToCitedPost: CitedPostWithDepartureAnchor? = null,
    /** Scroll-settle report; the content host applies alignment/scrollbar/zoom guards first. */
    val onAnchorSettled: (PrivateMessageScrollAnchor) -> Unit = {},
    /** Exact page landing applied; the ViewModel performs the compare-and-clear. */
    val onPageLandingConsumed: (PrivateMessagePageLanding) -> Unit = {},
    /** Null only in isolated hosts; production supplies it and the list applies reply/ref gates. */
    val onQuote: ((QuoteSelection) -> Unit)? = null,
    val onEdit: ((Post) -> Unit)? = null,
    val onEditAcknowledgementPresented: (Long) -> Unit = {},
    val onToggleMultiQuote: (QuoteSelection) -> Unit = {},
    val onMultiQuote: (page: Int, selections: List<QuoteSelection>) -> Unit = { _, _ -> },
    val onClearMultiQuote: () -> Unit = {},
    val onPruneMultiQuotes: (Set<Int>, Map<String, Long>) -> Unit = { _, _ -> },
    // #1042 — defaulted (unlike its siblings) so the pre-#1042 characterization mounts compile
    // unchanged; a host that does not navigate keeps the tap a no-op, like the topic screen default.
    val onOpenProfile: (userId: Int, pseudo: String, avatarUrl: String?) -> Unit = { _, _, _ -> },
    val onOpenImageViewer: (ImageViewerRequest) -> Unit = {},
    // #1051 — block/unblock is repository-owned; the live blacklist collector re-renders locally.
    val onSetAuthorBlocked: (author: String, blocked: Boolean) -> Unit = { _, _ -> },
    // #831/#1051 — the ViewModel-owned save survives dismissal of the local image sheet.
    val onSaveImage: (url: String) -> Unit = {},
    // #831 — host-side share runs through an effect so the menu can close immediately.
    val onShareImage: (url: String) -> Unit = {},
)

/**
 * Complete private-thread surface driven by immutable UI state. This is the MP counterpart of the
 * topic feature's state-hoisted `TopicContent`: screen chrome, message list, pager, auth/error modes
 * and participant sheet stay in one composition; only ViewModel collection/effects live outside.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivateMessageThreadContent(
    state: PrivateMessageThreadUiState,
    isMultiRecipientHint: Boolean,
    callbacks: PrivateMessageThreadCallbacks,
    presentation: PrivateMessageThreadPresentation = PrivateMessageThreadPresentation(),
    topBarActions: @Composable (() -> Unit)? = null,
) = key(state.sessionGeneration) {
    val mode = state.mode
    val snackbarHost = remember(state.connectedPseudo) { SnackbarHostState() }
    val editedMessage = stringResource(R.string.messages_message_edited)
    val acknowledgement by rememberUpdatedState(state.editAcknowledgement)
    val onAcknowledgementPresented by rememberUpdatedState(callbacks.onEditAcknowledgementPresented)
    LaunchedEffect(snackbarHost) {
        snapshotFlow { acknowledgement }.filterNotNull().collect { id ->
            snackbarHost.showAcknowledgement(editedMessage, onPresented = { onAcknowledgementPresented(id) })
        }
    }
    val multiQuoteSelections = presentation.multiQuoteSelections
    val listState = rememberLazyListState()
    // Account is part of the alignment owner even when the numeric page stays identical across an
    // A -> B switch. Recreating the lock prevents B's first Content frame from accepting A's old
    // list coordinates before B's Top landing runs.
    val alignment = remember(state.request.threadId, state.connectedPseudo, state.sessionGeneration) {
        PrivateMessageListAlignment()
    }
    val content = mode as? PrivateMessageThreadUiState.Mode.Content
    val motion = rememberThreadSwipeTransition(alignment to content?.blockedQuoteAuthors)
    var isScrollbarDragging by remember(alignment) { mutableStateOf(false) }
    // Keep an open menu on its originating page, even when the next page repeats the same message.
    val messageMenuTarget = remember(content?.thread?.page) { mutableStateOf<Int?>(null) }
    val activeReveals = remember(alignment) { mutableStateOf<PrivateMessagePageReveals?>(null) }
    // #831/#1051 — post image whose contextual menu is open (null = closed). Deliberately not
    // rememberSaveable: losing an ephemeral menu across process death is acceptable.
    var imageMenuTarget by remember { mutableStateOf<PostImageTarget?>(null) }
    // Keep the handler passed to MessageCard stable on the same page. Opening either menu
    // closes the other.
    val postImageActions = remember(callbacks.onOpenImageViewer, messageMenuTarget) {
        PostImageActions(
            onLongPress = {
                messageMenuTarget.value = null
                imageMenuTarget = it
            },
            onOpenViewer = { target ->
                viewerRequestFor(target, diskCache = false)?.let(callbacks.onOpenImageViewer)
            },
        )
    }
    val openMessageMenu = remember<(Int) -> Unit>(messageMenuTarget) {
        { numreponse ->
            imageMenuTarget = null
            messageMenuTarget.value = numreponse
        }
    }
    val zoomAnimationScope = rememberCoroutineScope()
    val zoomState = rememberPinchZoomState(alignment, zoomAnimationScope)
    val readerSession = PrivateMessageReaderSession(
        listState = listState,
        alignment = alignment,
        isScrollbarDragging = { isScrollbarDragging },
        onScrollbarDragStateChanged = { dragging -> isScrollbarDragging = dragging },
    )
    val pageInteraction = rememberPrivateMessagePageInteraction(
        state = state,
        callbacks = callbacks,
        session = readerSession,
        zoomState = zoomState,
        motion = motion,
    )
    // Keep-content loading is the observable switch state and disarms every chrome control. Other
    // producers can start between composition and the tap, so the action rechecks the live gate.
    val pageControlsEnabled = content != null && !state.isRefreshing
    val canReply = content?.thread?.canReply == true
    var pagePickerOpen by remember { mutableStateOf(false) }
    LaunchedEffect(content) {
        if (content == null) pagePickerOpen = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = {
                    ThreadTopBarTitle(
                        content = content,
                        isMultiRecipientHint = isMultiRecipientHint,
                        isRefreshing = state.isRefreshing,
                        pagePickerEnabled = pageControlsEnabled,
                        onOpenPagePicker = { pagePickerOpen = true },
                    )
                },
                navigationIcon = {
                    val backLabel = stringResource(R.string.messages_back)
                    IconButton(
                        onClick = callbacks.onBack,
                        modifier = Modifier.semantics { contentDescription = backLabel },
                    ) {
                        // #360 / ADR-015 — vector stroke unifié, dimensionné en dp (indépendant de la
                        // police et de la baseline, contrairement au glyphe « ← »), via le primitive
                        // partagé :core:ui. a11y label sur l'IconButton ; l'icône est décorative.
                        RedfaceVectorIcon(
                            resId = fr.forumhfr.redface2.core.ui.R.drawable.ic_arrow_back,
                        )
                    }
                },
                actions = {
                    // #612 — « Participants » action + the caller's slot. Extracted to keep the
                    // screen host under detekt's cyclomatic-complexity threshold.
                    ThreadTopBarActions(
                        isMultiRecipient = (mode as? PrivateMessageThreadUiState.Mode.Content)
                            ?.thread?.isMultiRecipient == true || isMultiRecipientHint,
                        onOpenRoster = callbacks.onOpenRoster,
                        topBarActions = topBarActions,
                    )
                },
                // The title owns two lines. At large font scale the stock 64.dp bar clips them;
                // titleMedium (24.sp line) + labelMedium (16.sp) need this scalable minimum.
                expandedHeight = maxOf(
                    TopAppBarDefaults.TopAppBarExpandedHeight,
                    8.dp + 40.dp * LocalDensity.current.fontScale,
                ),
            )
        },
        floatingActionButton = {
            ThreadBottomActions(
                canReply = canReply,
                multiQuoteCount = if (canReply) {
                    multiQuoteSelections.size
                } else {
                    0
                },
                pageChrome = threadPageFabChrome(
                    showPageFabs = state.showPageFabs,
                    content = content,
                    enabled = pageControlsEnabled,
                    pageInteraction = pageInteraction,
                ),
                callbacks = ThreadBottomActionCallbacks(
                    onReply = callbacks.onReply,
                    onMultiQuote = { submitVisibleMultiQuotes(state, presentation, activeReveals.value, callbacks) },
                    onClearMultiQuote = callbacks.onClearMultiQuote,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            when (mode) {
                PrivateMessageThreadUiState.Mode.RequiresLogin -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = stringResource(R.string.messages_login_required),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.messages_login_required_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                PrivateMessageThreadUiState.Mode.Loading -> CircularProgressIndicator()

                is PrivateMessageThreadUiState.Mode.Error -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        // #324 — the kind is a type-derived closed enum (safe per #316);
                        // ServerDown / Network render the shared :core:ui label, Other keeps
                        // the generic message.
                        text = stringResource(
                            mode.kind.sharedLabelResOrNull() ?: R.string.messages_thread_error_load,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    // No raw error detail on screen (#316): it can embed the private conversation
                    // URL. Kind-resolved message + retry only.
                    Button(onClick = callbacks.onRetry) {
                        Text(text = stringResource(R.string.messages_retry))
                    }
                }

                is PrivateMessageThreadUiState.Mode.Content -> ThreadSwipeHost(
                    motion, state, callbacks, readerSession, zoomState, pageInteraction.selectFromSwipe,
                    multiQuoteSelections,
                ) { active ->
                    PrivateMessageThreadReader(
                        state = active,
                        callbacks = callbacks,
                        session = readerSession,
                        runtime = PrivateMessageReaderRuntime(zoomState, pageInteraction, motion),
                        presentation = PrivateMessageReaderPresentation(
                            quoteBasket = presentation,
                            activeReveals = activeReveals,
                            messageMenuTarget = messageMenuTarget.value,
                            onOpenMessageMenu = openMessageMenu,
                            onCloseMessageMenu = { messageMenuTarget.value = null },
                            onImageLongPress = postImageActions.onLongPress,
                            onOpenImageViewer = postImageActions.onOpenViewer,
                        ),
                    )
                }
            }
        }
    }

    ThreadPagePickerHost(
        open = pagePickerOpen,
        content = content,
        enabled = pageControlsEnabled,
        pageInteraction = pageInteraction,
        onDismiss = { pagePickerOpen = false },
    )

    // #612 — participant roster sheet. Renders nothing while Hidden; the ViewModel drives the
    // open / loading / loaded / unavailable / error states (lazy fetch + memory cache).
    ParticipantRosterSheet(
        roster = state.roster,
        onDismiss = callbacks.onDismissRoster,
        onRetry = callbacks.onRetryRoster,
        // #618 — close the roster sheet BEFORE navigating (Codex framing) so it does not reappear when
        // the composer pops back, then open the composer with the recipient manager auto-opened.
        onManageRecipients = callbacks.onManageRecipients,
    )

    ThreadImageMenuHost(
        mode = mode,
        target = imageMenuTarget,
        onSave = callbacks.onSaveImage,
        onShare = callbacks.onShareImage,
        onOpenViewer = callbacks.onOpenImageViewer,
        onClear = { imageMenuTarget = null },
    )
}

/**
 * Long-lived list coordination retained by [PrivateMessageThreadContent] across its UI modes.
 * Module visibility lets the production gate be tested without a shadow test-only session DTO.
 */
internal data class PrivateMessageReaderSession(
    val listState: LazyListState,
    val alignment: PrivateMessageListAlignment,
    val isScrollbarDragging: () -> Boolean,
    val onScrollbarDragStateChanged: (Boolean) -> Unit,
)

/** Reader-only presentation inputs owned locally by [PrivateMessageThreadContent]. */
private data class PrivateMessageReaderPresentation(
    val quoteBasket: PrivateMessageThreadPresentation,
    val activeReveals: MutableState<PrivateMessagePageReveals?>,
    val messageMenuTarget: Int?,
    val onOpenMessageMenu: (numreponse: Int) -> Unit,
    val onCloseMessageMenu: () -> Unit,
    val onImageLongPress: (PostImageTarget) -> Unit,
    val onOpenImageViewer: (PostImageTarget) -> Unit,
)

private class PrivateMessagePageReveals(val page: Int) {
    var numreponses by mutableStateOf(emptySet<Int>())
}

private class PrivateMessagePageVisibility(
    val content: PrivateMessageThreadUiState.Mode.Content,
    revealedNumreponses: Set<Int>,
) {
    val collapsedNumreponses = content.hiddenNumreponses - revealedNumreponses
}

/** Chrome selection plus departure-anchor capture also reused by the committed swipe path. */
private data class PrivateMessagePageInteraction(
    val alignedDepartureAnchor: () -> PrivateMessageScrollAnchor?,
    val onSelectPage: (Int) -> Boolean,
    val selectFromSwipe: (Int) -> Unit,
)

/** Buttons keep their direct path at rest. During travel only the destination changes. */
@Composable
private fun rememberPrivateMessagePageInteraction(
    state: PrivateMessageThreadUiState,
    callbacks: PrivateMessageThreadCallbacks,
    session: PrivateMessageReaderSession,
    zoomState: PinchZoomState,
    motion: ThreadSwipeTransition,
): PrivateMessagePageInteraction {
    val currentState by rememberUpdatedState(state)
    val currentCallbacks by rememberUpdatedState(callbacks)
    val alignedDepartureAnchor = {
        val current = currentCallbacks.liveState?.invoke() ?: currentState
        val aligned = current.pendingPage == null && current.sessionGeneration == currentState.sessionGeneration &&
            current.placement() == session.alignment.placed && current.pageLanding == null &&
            shouldPersistPrivateMessageAnchor(
                alignment = session.alignment,
                canonicalPage = current.page,
                isLoaded = current.mode is PrivateMessageThreadUiState.Mode.Content,
                isScrollbarDragging = session.isScrollbarDragging(),
                isZoomPositionMutationInProgress = zoomState.isListPositionMutationInProgress,
            )
        if (aligned) {
            PrivateMessageScrollAnchor(
                session.listState.firstVisibleItemIndex,
                session.listState.firstVisibleItemScrollOffset,
            )
        } else {
            null
        }
    }
    val select = { page: Int -> currentCallbacks.onSelectPage(page, alignedDepartureAnchor()) }
    return PrivateMessagePageInteraction(
        alignedDepartureAnchor = alignedDepartureAnchor,
        selectFromSwipe = select,
        onSelectPage = { target ->
            val current = currentCallbacks.liveState?.invoke() ?: currentState
            val valid = current.acceptsPageInputFrom(currentState) &&
                target in 1..current.totalPages && target != current.page &&
                (motion.flight != null || !hasCompetingThreadListProducer(current, session, zoomState))
            if (valid) {
                if (motion.frozen == null) select(target)
                else motion.commit(target, target > current.page, 0f, select)
            }
            valid
        },
    )
}

/** Feature-owned sheet host: the shared picker primitive contains no lifecycle or placement policy. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ThreadPagePickerHost(
    open: Boolean,
    content: PrivateMessageThreadUiState.Mode.Content?,
    enabled: Boolean,
    pageInteraction: PrivateMessagePageInteraction,
    onDismiss: () -> Unit,
) {
    if (!open || content == null) return
    val thread = content.thread
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true },
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.messages_page_picker_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            PageNavigation(
                currentPage = thread.page,
                availablePages = remember(thread.totalPages) {
                    (1..thread.totalPages.coerceAtLeast(1)).toList()
                },
                canGoPrevious = thread.page > 1,
                canGoNext = thread.page < thread.totalPages,
                actions = PageNavigationActions.Extremes,
                enabled = enabled,
                onOpenPage = { target ->
                    if (pageInteraction.onSelectPage(target)) onDismiss()
                },
            )
        }
    }
}

/** Compose runtime shared by reader gestures and the feature-owned pagination chrome. */
private data class PrivateMessageReaderRuntime(
    val zoomState: PinchZoomState,
    val pageInteraction: PrivateMessagePageInteraction,
    val motion: ThreadSwipeTransition,
)

/** Loaded reading mode: landing, anchor persistence, zoom, refresh and message-list rendering. */
@Composable
private fun PrivateMessageThreadReader(
    state: PrivateMessageThreadUiState,
    callbacks: PrivateMessageThreadCallbacks,
    session: PrivateMessageReaderSession,
    runtime: PrivateMessageReaderRuntime,
    presentation: PrivateMessageReaderPresentation,
) {
    val mode = state.mode as PrivateMessageThreadUiState.Mode.Content
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val zoomState = runtime.zoomState
    val pageInteraction = runtime.pageInteraction
    val isZoomed by remember(zoomState) { derivedStateOf { zoomState.zoomed } }
    val haptics = LocalHapticFeedback.current
    // #382/#1103 — one refresh authority for the single list-level detector. PinchZoom leaves
    // child taps and long-presses transparent while zoomed; this explicit zoom guard owns the
    // double-tap refresh suspension, matching the topic contract.
    val onDoubleTapRefresh = remember(haptics, zoomState) {
        {
            if (!zoomState.zoomed) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                latestCallbacks.onRefresh()
            }
        }
    }
    val currentAnchor = {
        PrivateMessageScrollAnchor(
            index = session.listState.firstVisibleItemIndex,
            offset = session.listState.firstVisibleItemScrollOffset,
        )
    }
    // #1074/#1040 — cited > saved anchor > top, one scroll authority. The effect closes the
    // alignment window only after the selected scroll completes.
    PrivateMessagePageLandingEffect(
        context = PrivateMessageLandingRenderContext(
            listState = session.listState,
            thread = mode.thread,
            connectedPseudo = state.connectedPseudo,
            isRefreshing = state.isRefreshing,
            alignment = session.alignment,
            placement = state.placement(),
        ),
        presentation = PrivateMessageLandingPresentation(
            landing = state.pageLanding,
            onConsumed = callbacks.onPageLandingConsumed,
        ),
    )
    // Same shape as TopicScreen: observe the STOP transition, not every index/offset mutation. The
    // initial idle value is skipped so a pending restore cannot be clobbered by (0, 0). Scrollbar drag
    // and zoom gesture/settle are producers, not reading intent, and remain excluded through their
    // final programmatic scroll.
    LaunchedEffect(session.listState, zoomState, runtime.motion) {
        snapshotFlow { session.listState.isScrollInProgress }
            .drop(1)
            .filter { scrolling -> !scrolling }
            .collect {
                val current = latestCallbacks.liveState?.invoke() ?: latestState
                val sameSession = current.sessionGeneration == latestState.sessionGeneration
                if (!sameSession || current.placement() != session.alignment.placed) return@collect
                if (runtime.motion.frozen != null || current.pageLanding != null) return@collect
                val canPersist = shouldPersistPrivateMessageAnchor(
                    alignment = session.alignment,
                    canonicalPage = current.page,
                    isLoaded = current.mode is PrivateMessageThreadUiState.Mode.Content,
                    isScrollbarDragging = session.isScrollbarDragging(),
                    isZoomPositionMutationInProgress = zoomState.isListPositionMutationInProgress,
                )
                if (canPersist) latestCallbacks.onAnchorSettled(currentAnchor())
            }
    }
    // #1760 — the active reader shares its page-local reveals between the list, menu and basket.
    val page = mode.thread.page
    val hiddenNumreponses = mode.hiddenNumreponses
    val reveals = remember(page) { PrivateMessagePageReveals(page) }
    DisposableEffect(reveals) {
        presentation.activeReveals.value = reveals
        onDispose { presentation.activeReveals.value = null }
    }
    LaunchedEffect(page, hiddenNumreponses) {
        // Forget reveals on unblock so a later block restores the placeholder.
        reveals.numreponses = reveals.numreponses.intersect(hiddenNumreponses)
    }
    val revealedNumreponses = reveals.numreponses
    val visibility = remember(mode, revealedNumreponses) {
        PrivateMessagePageVisibility(mode, revealedNumreponses)
    }
    // Only the active reader owns this effect, even when a preview list is also composed.
    PruneHiddenMultiQuotesEffect(
        visibility = visibility,
        basket = presentation.quoteBasket,
        onPruneMultiQuotes = callbacks.onPruneMultiQuotes,
    )
    ThreadMessageMenuHost(state, visibility, presentation, callbacks, pageInteraction)
    // #335/#351/#1040 — PullToRefreshBox cannot disable its gesture. The low-level modifier prevents
    // nested-scroll pull consumption and indicator arming while zoomed; gating only
    // callbacks.onRefresh would be too late.
    val pullToRefreshState = rememberPullToRefreshState()
    // Start the pull indicator only when the reader is uncovered. Its animation must not
    // advance behind the incoming list and appear half-way through on the first frame.
    val showRefresh = state.isRefreshing && runtime.motion.frozen == null
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(PRIVATE_MESSAGE_THREAD_READER_TAG)
            .pullToRefresh(
                isRefreshing = showRefresh,
                state = pullToRefreshState,
                enabled = !isZoomed,
                onRefresh = callbacks.onRefresh,
            ),
    ) {
        // #785/#1050 — the same snapshot that selects hidden message placeholders also reaches
        // PostRenderer, so a third party quoting a blocked author cannot leak that author's body.
        // Scoped to the reading list only.
        CompositionLocalProvider(
            LocalBlockedQuoteAuthors provides mode.blockedQuoteAuthors,
        ) {
            ThreadMessages(
                state = state,
                mode = mode,
                listState = session.listState,
                multiQuoteSelections = presentation.quoteBasket.multiQuoteSelections,
                quoteCallbacks = MessageQuoteCallbacks(
                    onQuote = callbacks.onQuote,
                    onToggleMultiQuote = callbacks.onToggleMultiQuote,
                ),
                onGoToCitedPost = callbacks.onGoToCitedPost?.let { onGoToCitedPost ->
                    { page, numreponse ->
                        onGoToCitedPost(page, numreponse, pageInteraction.alignedDepartureAnchor())
                    }
                },
                onOpenProfile = callbacks.onOpenProfile,
                onOpenMessageMenu = presentation.onOpenMessageMenu,
                onImageLongPress = presentation.onImageLongPress,
                onOpenImageViewer = presentation.onOpenImageViewer,
                zoomState = zoomState,
                onDoubleTapRefresh = onDoubleTapRefresh,
                collapsedNumreponses = visibility.collapsedNumreponses,
                onRevealHiddenMessage = { reveals.numreponses = reveals.numreponses + it },
            )
        }
        PullToRefreshDefaults.Indicator(
            state = pullToRefreshState,
            isRefreshing = showRefresh,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .testTag(PRIVATE_MESSAGE_THREAD_REFRESH_INDICATOR_TAG),
        )
        if (isZoomed) {
            ThreadZoomResetChip(
                zoomState = zoomState,
                listState = session.listState,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
            )
        }
    }
}

/**
 * Live page-position producers that must settle before a swipe may capture an anchor and commit.
 * A pending same-page cited landing is explicit because its numeric page remains aligned until its
 * programmatic scroll starts; [PrivateMessageListAlignment] covers the cross-page content/position
 * mismatch window. Module visibility keeps the regression proof on this exact predicate.
 */
internal fun hasCompetingThreadListProducer(
    state: PrivateMessageThreadUiState,
    session: PrivateMessageReaderSession,
    zoomState: PinchZoomState,
): Boolean = when {
    zoomState.zoomed -> true
    zoomState.isListPositionMutationInProgress -> true
    session.isScrollbarDragging() -> true
    session.listState.isScrollInProgress -> true
    state.pageLanding != null -> true
    else -> !session.alignment.shouldPersist(
        canonicalPage = state.page,
        isLoaded = state.mode is PrivateMessageThreadUiState.Mode.Content,
    )
}

/** Feature-owned reset chrome; the shared zoom API deliberately contains no labels or surfaces. */
@Composable
private fun ThreadZoomResetChip(
    zoomState: PinchZoomState,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val zoomResetDescription = stringResource(R.string.messages_zoom_reset)
    Surface(
        onClick = {
            zoomState.settleAnchoredTo(
                targetScale = 1f,
                anchorX = zoomState.viewportWidthPx / 2f,
                anchorY = zoomState.viewportHeightPx / 2f,
                listState = listState,
            )
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 3.dp,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                contentDescription = zoomResetDescription
                role = Role.Button
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.messages_zoom_reset_chip),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * #1051 — owns the feature-local message sheet and forgets private targets on logout/account switch
 * or when a page landing replaces the target message. The current blacklist snapshot drives both
 * the label and the desired write, so a revealed blocked message offers « Ne plus masquer » without
 * asking the repository a second time.
 */
@Composable
private fun ThreadMessageMenuHost(
    state: PrivateMessageThreadUiState,
    visibility: PrivateMessagePageVisibility,
    presentation: PrivateMessageReaderPresentation,
    callbacks: PrivateMessageThreadCallbacks,
    pageInteraction: PrivateMessagePageInteraction,
) {
    val target = presentation.messageMenuTarget ?: return
    val mode = visibility.content
    val connectedPseudo = state.connectedPseudo
    // Resolve every action and metadata line against the displayed page, including a refresh
    // that changes edit permission while the sheet is open.
    val message = mode.thread.messages.firstOrNull { it.numreponse == target }

    LaunchedEffect(mode, target) {
        if (message == null) presentation.onCloseMessageMenu()
    }

    if (message != null) {
        val authorCanonical = remember(message.author) { canonicalizePseudo(message.author) }
        val connectedCanonical = remember(connectedPseudo) {
            connectedPseudo?.let(::canonicalizePseudo)
        }
        val authorBlocked = authorCanonical in mode.blockedQuoteAuthors
        val contentVisible = message.numreponse !in visibility.collapsedNumreponses
        val quoteSelection = message.toPrivateMessageQuoteSelectionOrNull(mode.thread.page)
        MessageMenuSheet(
            message = message,
            connectedPseudo = connectedPseudo,
            authorBlocked = authorBlocked,
            contentVisible = contentVisible,
            onDismiss = presentation.onCloseMessageMenu,
            onEdit = callbacks.onEdit?.takeIf {
                canEditPrivateMessage(message, connectedPseudo, state.editActionsAvailable, mode.thread)
            }?.let { edit ->
                {
                    pageInteraction.alignedDepartureAnchor()?.let(callbacks.onAnchorSettled)
                    edit(message)
                }
            },
            onOpenProfile = message.profileId?.let { profileId ->
                { callbacks.onOpenProfile(profileId, message.author, message.avatarUrl) }
            },
            // Same self-block gate as the topic, based on the live session pseudo rather than
            // Post.isOwnPost (HFR can omit ownership tools for affichoutils=0 profiles).
            onToggleBlockAuthor = if (
                connectedCanonical != null && authorCanonical == connectedCanonical
            ) {
                null
            } else {
                { callbacks.onSetAuthorBlocked(message.author, !authorBlocked) }
            },
            multiQuoteSelected = presentation.quoteBasket.multiQuoteSelections.any { selection ->
                selection.numreponse == message.numreponse
            },
            onToggleMultiQuote = quoteSelection
                ?.takeIf { mode.thread.canReply && contentVisible }
                ?.let { selection -> { callbacks.onToggleMultiQuote(selection) } },
        )
    }
}

/**
 * #831/#1051 — per-image contextual menu, opened from either renderer image path. The thread screen
 * remains mounted across auth modes, so a private target is cleared as soon as content leaves the
 * current frame. Extracted to keep [PrivateMessageThreadContent] under detekt's complexity threshold.
 */
@Composable
@Suppress("LongParameterList") // One callback per menu action; grouping them would only move the list.
private fun ThreadImageMenuHost(
    mode: PrivateMessageThreadUiState.Mode,
    target: PostImageTarget?,
    onSave: (String) -> Unit,
    onShare: (String) -> Unit,
    onOpenViewer: (ImageViewerRequest) -> Unit,
    onClear: () -> Unit,
) {
    // Unlike TopicLoadedContent, this host must explicitly forget the private target when its content
    // branch disappears. This also prevents the sheet from reopening when the user logs back in.
    LaunchedEffect(mode) {
        if (mode !is PrivateMessageThreadUiState.Mode.Content) onClear()
    }

    // The mode gate closes the sheet in the current frame; the effect above then purges its target.
    if (mode is PrivateMessageThreadUiState.Mode.Content) {
        target?.let { imageTarget ->
            PostImageMenuSheet(
                target = imageTarget,
                onSave = onSave,
                onShare = onShare,
                onOpenViewer = { menuTarget ->
                    onClear()
                    viewerRequestFor(
                        target = menuTarget.copy(linkUrl = null),
                        diskCache = false,
                    )?.let(onOpenViewer)
                },
                onDismiss = onClear,
                // The thumbnail is a second request for the same private PostContent URL and
                // lives outside ReadingPostCard's provider, so carry the policy explicitly.
                mediaDiskCachePolicy = PostMediaDiskCachePolicy.DISABLED,
            )
        }
    }
}

/** Two-line MP title: parsed subject first, weighted/ellipsized correspondent and page pill second. */
@Composable
private fun ThreadTopBarTitle(
    content: PrivateMessageThreadUiState.Mode.Content?,
    isMultiRecipientHint: Boolean,
    isRefreshing: Boolean,
    pagePickerEnabled: Boolean,
    onOpenPagePicker: () -> Unit,
) {
    val fallbackTitle = stringResource(R.string.messages_thread_title)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = content?.thread?.subject?.ifBlank { fallbackTitle } ?: fallbackTitle,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (content != null) {
            val isMulti = content.thread.isMultiRecipient || isMultiRecipientHint
            val subtitle = if (isMulti) {
                stringResource(R.string.messages_multi_recipient)
            } else {
                content.thread.correspondent
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = true),
                )
                ThreadBarPagePill(
                    page = content.thread.page,
                    totalPages = content.thread.totalPages,
                    isRefreshing = isRefreshing,
                    enabled = pagePickerEnabled,
                    onOpenPagePicker = onOpenPagePicker,
                )
            }
        }
    }
}

/**
 * MP-owned page pill. Unlike the topic pill it has no provisional-cache semantics: its values are
 * the parsed [PrivateMessageThread] kept on screen, and the keep-content refresh gate only disarms
 * the click while announcing that an update is in progress.
 */
@Composable
private fun ThreadBarPagePill(
    page: Int,
    totalPages: Int,
    isRefreshing: Boolean,
    enabled: Boolean,
    onOpenPagePicker: () -> Unit,
) {
    val openLabel = stringResource(R.string.messages_page_picker_open)
    val a11yLabel = stringResource(
        if (isRefreshing) {
            R.string.messages_pager_position_refreshing_a11y
        } else {
            R.string.messages_pager_position_a11y
        },
        page,
        totalPages,
    )
    Text(
        text = stringResource(R.string.messages_pager_position, page, totalPages),
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        modifier = Modifier
            .semantics { contentDescription = a11yLabel }
            .clickable(
                enabled = enabled,
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = onOpenPagePicker,
            ),
    )
}

/**
 * #612 — the conversation top-bar actions: a « Participants » button (shown only for a
 * multi-recipient conversation — a one-to-one MP has no roster) followed by the caller's optional
 * slot. The owner-vs-participant resolution happens lazily when the sheet opens (the roster fetch),
 * so the button is offered to every member of a DT; the sheet then shows the full list (owner) or a
 * « non disponible » note (participant). Extracted from the screen host to keep it under detekt's
 * cyclomatic-complexity threshold.
 */
@Composable
private fun ThreadTopBarActions(
    isMultiRecipient: Boolean,
    onOpenRoster: () -> Unit,
    topBarActions: @Composable (() -> Unit)?,
) {
    if (isMultiRecipient) {
        val rosterLabel = stringResource(R.string.messages_roster_action)
        IconButton(
            onClick = onOpenRoster,
            modifier = Modifier.semantics { contentDescription = rosterLabel },
        ) {
            RedfaceVectorIcon(resId = fr.forumhfr.redface2.core.ui.R.drawable.ic_ms_group)
        }
    }
    topBarActions?.invoke()
}

/** Page-FAB policy and target mapping owned by the MP feature, not by the shared primitive. */
private data class ThreadPageFabChrome(
    val show: Boolean,
    val canGoPrevious: Boolean,
    val canGoNext: Boolean,
    val enabled: Boolean,
    val actions: ThreadPageFabActions,
)

/** Page targets stay cohesive while the feature owns their mapping to the current reader state. */
private data class ThreadPageFabActions(
    val onPreviousPage: () -> Unit,
    val onNextPage: () -> Unit,
    val onFirstPage: () -> Unit,
    val onLastPage: () -> Unit,
)

/** Derives only MP policy and parsed-page targets; [PageFab] remains a value/callback primitive. */
private fun threadPageFabChrome(
    showPageFabs: Boolean,
    content: PrivateMessageThreadUiState.Mode.Content?,
    enabled: Boolean,
    pageInteraction: PrivateMessagePageInteraction,
): ThreadPageFabChrome {
    val thread = content?.thread
    val renderedPage = thread?.page ?: 1
    val renderedTotalPages = thread?.totalPages ?: 1
    return ThreadPageFabChrome(
        show = showPageFabs && thread != null,
        canGoPrevious = renderedPage > 1,
        canGoNext = renderedPage < renderedTotalPages,
        enabled = enabled,
        actions = ThreadPageFabActions(
            onPreviousPage = { pageInteraction.onSelectPage(renderedPage - 1) },
            onNextPage = { pageInteraction.onSelectPage(renderedPage + 1) },
            onFirstPage = { pageInteraction.onSelectPage(1) },
            onLastPage = { pageInteraction.onSelectPage(renderedTotalPages) },
        ),
    )
}

/** User-triggered actions for the bottom cluster, separate from its visible state and page chrome. */
private data class ThreadBottomActionCallbacks(
    val onReply: () -> Unit,
    val onMultiQuote: () -> Unit,
    val onClearMultiQuote: () -> Unit,
)

/** Bottom cluster: basket first, feature-owned page slots, then the stable reply affordance. */
@Composable
private fun ThreadBottomActions(
    canReply: Boolean,
    multiQuoteCount: Int,
    pageChrome: ThreadPageFabChrome,
    callbacks: ThreadBottomActionCallbacks,
) {
    val previousLabel = stringResource(R.string.messages_fab_previous_page)
    val nextLabel = stringResource(R.string.messages_fab_next_page)
    val firstPageLabel = stringResource(R.string.messages_fab_first_page)
    val lastPageLabel = stringResource(R.string.messages_fab_last_page)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multiQuoteCount > 0) {
            MessageMultiQuoteFab(
                count = multiQuoteCount,
                onClick = callbacks.onMultiQuote,
                onClear = callbacks.onClearMultiQuote,
            )
        }
        if (pageChrome.show) {
            ThreadFabSlot(visible = pageChrome.canGoPrevious) {
                PageFab(
                    description = previousLabel,
                    iconRes = fr.forumhfr.redface2.core.ui.R.drawable.ic_chevron_left,
                    onClick = pageChrome.actions.onPreviousPage,
                    onLongClick = pageChrome.actions.onFirstPage,
                    onLongClickLabel = firstPageLabel,
                    enabled = pageChrome.enabled,
                )
            }
            ThreadFabSlot(visible = pageChrome.canGoNext) {
                PageFab(
                    description = nextLabel,
                    iconRes = fr.forumhfr.redface2.core.ui.R.drawable.ic_chevron_right,
                    onClick = pageChrome.actions.onNextPage,
                    onLongClick = pageChrome.actions.onLastPage,
                    onLongClickLabel = lastPageLabel,
                    enabled = pageChrome.enabled,
                )
            }
        }
        ThreadFabSlot(visible = canReply) {
            ThreadReplyFab(onReply = callbacks.onReply)
        }
    }
}

/** Fixed action slot: a disappearing page or reply affordance must not move its siblings. */
@Composable
private fun ThreadFabSlot(visible: Boolean, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.sizeIn(
            minWidth = PageFabDefaults.Size,
            minHeight = PageFabDefaults.Size,
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (visible) content()
    }
}

/**
 * #1074 — visible « Citer N » entry to the MP editor. A long press mirrors the topic affordance and
 * clears the complete scoped basket without navigating; the semantics exposes both gestures.
 */
@Composable
internal fun MessageMultiQuoteFab(count: Int, onClick: () -> Unit, onClear: () -> Unit) {
    val label = pluralStringResource(R.plurals.messages_multi_quote_count, count, count)
    val shortLabel = stringResource(R.string.messages_multi_quote_short, count)
    val clearLabel = stringResource(R.string.messages_multi_quote_clear)
    Surface(
        modifier = Modifier
            .semantics { contentDescription = label }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onClear,
                onLongClickLabel = clearLabel,
                role = Role.Button,
            ),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
    ) {
        Box(
            modifier = Modifier
                .sizeIn(minHeight = 56.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = shortLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * #301 — reply FAB, extracted from the screen host (with [ThreadTopBarActions]) to keep it under
 * detekt's cyclomatic-complexity threshold. [ThreadBottomActions] mounts it only once the page
 * proved a writable reply form; [onReply] carries the page the user is viewing so HFR's prefilled
 * `numrep` matches what is on screen.
 */
@Composable
private fun ThreadReplyFab(onReply: () -> Unit) {
    val replyLabel = stringResource(R.string.messages_reply)
    ExtendedFloatingActionButton(
        text = { Text(replyLabel) },
        // #360 / ADR-015 — crayon en vector stroke unifié via le primitive :core:ui, à la place du
        // glyphe « ✎ » (poids optique aligné sur la flèche retour / les chevrons). Pas de Material
        // icons (detekt ForbiddenImport).
        icon = { RedfaceVectorIcon(resId = fr.forumhfr.redface2.core.ui.R.drawable.ic_edit) },
        onClick = onReply,
    )
}

/**
 * #382/#1103 — the topic detector reused as the single MP double-tap arbiter on the LazyColumn.
 * Since #1117 removed the card-wide long press, free card surfaces and list interstices reach this
 * one owner. Explicit child targets consume their up, which cancels the detector; drags beyond
 * touch slop cancel through [detectTapGestures]. Keep the pointer node in place so disabling
 * tap detection mid-pinch cannot restart the adjacent magnifier's pointer input.
 */
private fun Modifier.privateMessageDoubleTapRefresh(
    enabled: Boolean,
    onDoubleTapRefresh: () -> Unit,
): Modifier = pointerInput(enabled) {
    if (enabled) detectTapGestures(onDoubleTap = { onDoubleTapRefresh() })
}

/** Quote callbacks travel together so the hot list cannot grow a third independent capability. */
internal data class MessageQuoteCallbacks(
    val onQuote: ((QuoteSelection) -> Unit)?,
    val onToggleMultiQuote: (QuoteSelection) -> Unit,
)

/** Both quote actions are either derived from one MP quote gate or absent together. */
internal data class MessageQuoteAffordances(
    val onQuote: () -> Unit,
    val onToggleMultiQuote: () -> Unit,
    val onQuoteSelection: ((QuoteBody.Excerpt) -> Unit)? = null,
)

@Composable
@Suppress("LongParameterList") // List host: message presentation/actions remain independent inputs.
internal fun ThreadMessages(
    state: PrivateMessageThreadUiState,
    mode: PrivateMessageThreadUiState.Mode.Content,
    listState: LazyListState,
    multiQuoteSelections: List<QuoteSelection>,
    quoteCallbacks: MessageQuoteCallbacks,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)?,
    onOpenProfile: (userId: Int, pseudo: String, avatarUrl: String?) -> Unit = { _, _, _ -> },
    onOpenMessageMenu: (numreponse: Int) -> Unit = {},
    onImageLongPress: (PostImageTarget) -> Unit = {},
    onOpenImageViewer: (PostImageTarget) -> Unit = {},
    zoomState: PinchZoomState? = null,
    onDoubleTapRefresh: () -> Unit = {},
    collapsedNumreponses: Set<Int> = mode.hiddenNumreponses,
    onRevealHiddenMessage: (Int) -> Unit = {},
) {
    val page = mode.thread.page
    val messages = mode.thread.messages
    val fullWidthPosts = state.fullWidthPosts
    val egoQuoteEnabled = state.egoQuoteEnabled
    val egoPostEnabled = state.egoPostEnabled
    val connectedPseudo = state.connectedPseudo
    // #1050 — the MP mirror of the topic list's #874 derivation: canonicalize the live session
    // pseudo ONCE for the rendered page, then match the page's message authors once while building
    // the set below. Lazy cards only consume the resulting pseudo/set. `Post.isOwnPost` is
    // deliberately not consulted (see core.domain.ego.isEgoPost): the session-bound author
    // comparison is the source of truth, in a 1:1 conversation as in a DT — the MP list renders
    // uniform cards with no positional alignment, so EgoPost is what tells your messages apart.
    // Both settings off and anonymous sessions collapse to the safe null/empty values.
    val egoCanonicalPseudo = remember(egoQuoteEnabled, egoPostEnabled, connectedPseudo) {
        deriveEgoCanonicalPseudo(
            enabled = egoQuoteEnabled || egoPostEnabled,
            isAuthenticated = connectedPseudo != null,
            connectedPseudo = connectedPseudo,
        )
    }
    val egoQuoteCanonicalPseudo = egoCanonicalPseudo.takeIf { egoQuoteEnabled }
    val egoPostNumreponses = remember(egoPostEnabled, egoCanonicalPseudo, messages) {
        if (!egoPostEnabled || egoCanonicalPseudo == null) {
            emptySet()
        } else {
            messages
                .asSequence()
                .filter { message -> isEgoPost(message, egoCanonicalPseudo) }
                .mapTo(mutableSetOf()) { message -> message.numreponse }
        }
    }
    // #351c/#1042 — the shared list overlay (LazyColumn + auto-hiding scrollbar). Card-INTERNAL
    // density now follows the reader's display-metrics preset through [ReadingPostCard] (#1042);
    // the LIST chrome below stays feature-owned in ThreadListLayout.kt: #1050 switches it only on
    // the global full-width preference, independently of the density preset. This is the same stance
    // as the topic, whose list gutters/insets live in TopicListLayout.kt; DisplayMetrics deliberately
    // scopes out absolute chrome dimensions.
    // ThreadSwipeHost keeps the single scrollbar outside the moving panes.
    val zoomSuspendsScroll by remember(zoomState) {
        derivedStateOf { zoomState?.zoomed == true }
    }
    // #1391 — same bounded release owner as Topic: a long press only makes selection plausible;
    // the next plain tap re-keys visible message SelectionContainers once, then disarms the flag.
    var selectionEpoch by remember { mutableIntStateOf(0) }
    var selectionMaybeActive by remember { mutableStateOf(false) }
    val markPostSelectionPossible = remember { { selectionMaybeActive = true } }
    val releasePostSelection = remember {
        {
            if (selectionMaybeActive) {
                selectionEpoch += 1
                selectionMaybeActive = false
            }
        }
    }
    PostListScaffold(
        listState = listState,
        page = page,
        userScrollEnabled = zoomState != null && !zoomSuspendsScroll,
        contentPadding = threadListContentPadding(fullWidthPosts),
        verticalArrangement = threadListArrangement(fullWidthPosts),
        showScrollbar = false,
        listModifier = if (zoomState == null) Modifier else Modifier
            // ThreadSwipeHost observes the pinch outside both translated panes.
            .releasePostSelectionOnTap(
                onSelectionPlausible = markPostSelectionPossible,
                onTap = releasePostSelection,
            )
            // One owner covers free card surfaces and interstices; child clickables consume their up.
            .privateMessageDoubleTapRefresh(
                enabled = !zoomSuspendsScroll,
                onDoubleTapRefresh = onDoubleTapRefresh,
            )
            .pinchZoomTransform(zoomState),
    ) {
        itemsIndexed(
            items = messages,
            key = { _, message -> message.numreponse },
        ) { index, message ->
            if (message.numreponse in collapsedNumreponses) {
                HiddenPostCard(
                    author = message.author,
                    onReveal = { onRevealHiddenMessage(message.numreponse) },
                    // Removing the card-wide long press must not strand a blocked author without
                    // access to the unblock menu newly exposed here. The placeholder still exposes
                    // no quote affordance or body access: reveal and menu are its only explicit
                    // targets, and the menu knows that the content remains hidden.
                    trailing = {
                        MessageMenuTrigger(
                            onOpenMenu = { onOpenMessageMenu(message.numreponse) },
                        )
                    },
                    modifier = Modifier.threadIslandPadding(fullWidthPosts),
                )
            } else {
                val nextMessage = messages.getOrNull(index + 1)
                val hasFollowingVisibleMessage = nextMessage != null && nextMessage.numreponse !in collapsedNumreponses
                // #1074/#1102 — derive simple quote and direct basket toggle ONCE, under the same
                // writable + positive-ref + quote-callback gate for visible messages. One nullable
                // value keeps the gate in one place for a future #1110 relaxation.
                val quoteAffordances = messageQuoteAffordances(
                    canReply = mode.thread.canReply,
                    message = message,
                    page = page,
                    callbacks = quoteCallbacks,
                )
                MessageCard(
                    message = message,
                    selectionEpoch = selectionEpoch,
                    staffByPseudo = mode.staffByPseudo,
                    multiQuoteSelected = multiQuoteSelections.any { selection ->
                        selection.numreponse == message.numreponse
                    },
                    presentation = ReadingPostCardPresentation(
                        showSignature = state.showSignatures,
                        flat = fullWidthPosts,
                        flatBottomEdge = threadMessageFlatBottomEdge(
                            fullWidthPosts = fullWidthPosts,
                            hasFollowingMessage = hasFollowingVisibleMessage,
                        ),
                        egoQuoteCanonicalPseudo = egoQuoteCanonicalPseudo,
                        egoPostHighlighted = message.numreponse in egoPostNumreponses,
                    ),
                    postHeaderEmphasis = state.postHeaderEmphasis,
                    quoteActionsInHeader = quoteAffordances != null && state.quoteActionsInHeader,
                    // #1042 — same gate as the topic card (#208): a message whose page row carried no
                    // profile link ([Post.profileId] null) keeps its identity line inert.
                    onOpenProfile = message.profileId?.let { profileId ->
                        { onOpenProfile(profileId, message.author, message.avatarUrl) }
                    },
                    onOpenMenu = { onOpenMessageMenu(message.numreponse) },
                    onImageLongPress = onImageLongPress,
                    onOpenImageViewer = onOpenImageViewer,
                    onGoToCitedPost = onGoToCitedPost,
                    quoteAffordances = quoteAffordances,
                )
            }
        }
    }
}

/** Fail-closed MP quote gate shared structurally by « Citer » and the direct basket toggle. */
private fun messageQuoteAffordances(
    canReply: Boolean,
    message: Post,
    page: Int,
    callbacks: MessageQuoteCallbacks,
): MessageQuoteAffordances? {
    val selection = message.toPrivateMessageQuoteSelectionOrNull(page)
    val quote = callbacks.onQuote
    return when {
        !canReply -> null
        selection == null -> null
        quote == null -> null
        else -> MessageQuoteAffordances(
            onQuote = { quote(selection) },
            onToggleMultiQuote = { callbacks.onToggleMultiQuote(selection) },
            onQuoteSelection = { body -> quote(selection.copy(body = body)) },
        )
    }
}

/** Builds the complete locator only when the measured MP contract can be represented. */
internal fun Post.toPrivateMessageQuoteSelectionOrNull(page: Int): QuoteSelection? {
    val ref = quoteRef?.takeIf { it >= 1 } ?: return null
    return QuoteSelection(
        locator = QuoteLocator(page = page, numreponse = numreponse, ref = ref),
        author = author,
        excerpt = postContentExcerpt(content),
    )
}

/** Finds collapsed selections on this page and selections by newly blocked authors across pages. */
internal fun hiddenMultiQuoteNumreponses(
    selections: List<QuoteSelection>,
    page: Int,
    collapsedNumreponses: Set<Int>,
    newlyBlockedAuthors: Set<String>,
): Set<Int> = selections
    .asSequence()
    .filter { selection ->
        // A recap can repeat the previous page's numreponse without owning its quote locator.
        (selection.locator.page == page && selection.numreponse in collapsedNumreponses) ||
            canonicalizePseudo(selection.author) in newlyBlockedAuthors
    }
    .mapTo(mutableSetOf()) { selection -> selection.numreponse }

@Composable
private fun PruneHiddenMultiQuotesEffect(
    visibility: PrivateMessagePageVisibility,
    basket: PrivateMessageThreadPresentation,
    onPruneMultiQuotes: (Set<Int>, Map<String, Long>) -> Unit,
) {
    val content = visibility.content
    LaunchedEffect(content.thread.page, visibility.collapsedNumreponses, content.blockedAuthorsAddedAt, basket) {
        basket.pruneHiddenMultiQuotes(visibility, onPruneMultiQuotes)
    }
}

private fun PrivateMessageThreadPresentation.pruneHiddenMultiQuotes(
    visibility: PrivateMessagePageVisibility,
    onPruneMultiQuotes: (Set<Int>, Map<String, Long>) -> Unit,
): Set<Int> {
    val blockedAuthors = visibility.content.blockedAuthorsAddedAt
    if (multiQuoteSelections.isEmpty() || blockedAuthors == null) return emptySet()
    val newlyBlockedAuthors = blockedAuthors.keys.filterTo(mutableSetOf()) { author ->
        blockedAuthors[author] != appliedBlockedAuthors[author]
    }
    val hiddenSelections = hiddenMultiQuoteNumreponses(
        selections = multiQuoteSelections,
        page = visibility.content.thread.page,
        collapsedNumreponses = visibility.collapsedNumreponses,
        newlyBlockedAuthors = newlyBlockedAuthors,
    )
    if (hiddenSelections.isNotEmpty() || blockedAuthors != appliedBlockedAuthors) {
        onPruneMultiQuotes(hiddenSelections, blockedAuthors)
    }
    return hiddenSelections
}

/** Recheck visibility before the FAB can send a stale selection to the durable editor queue. */
private fun submitVisibleMultiQuotes(
    state: PrivateMessageThreadUiState,
    basket: PrivateMessageThreadPresentation,
    activeReveals: PrivateMessagePageReveals?,
    callbacks: PrivateMessageThreadCallbacks,
) {
    val live = callbacks.liveState?.invoke() ?: state
    val content = live.mode as? PrivateMessageThreadUiState.Mode.Content ?: return
    val page = content.thread.page
    val pageReveals = activeReveals?.takeIf { it.page == page && content.thread.canReply }
    if (pageReveals == null || content.blockedAuthorsAddedAt == null ||
        live.sessionGeneration != state.sessionGeneration
    ) return

    // Prune before navigation can dispose the effect, so delivery is checked against the filtered basket.
    val hiddenSelections = basket.pruneHiddenMultiQuotes(
        visibility = PrivateMessagePageVisibility(content, pageReveals.numreponses),
        onPruneMultiQuotes = callbacks.onPruneMultiQuotes,
    )
    val visibleSelections = basket.multiQuoteSelections.filterNot { it.numreponse in hiddenSelections }
    if (visibleSelections.isNotEmpty()) callbacks.onMultiQuote(page, visibleSelections)
}

/**
 * #1042 — the MP thread's thin feature adapter over the shared [ReadingPostCard], the same pattern
 * as the topic's `TopicPostCard`: it maps one private [message] onto the card's data and supplies
 * the MP identity header, its labels and its callbacks. Capabilities are modelled by presence — a
 * callback or slot this adapter does not pass simply leaves the corresponding affordance out of
 * the composition, never a surface flag on the shared card.
 *
 * Through the shared card the MP inherits the stable reading body: structural spacing read from
 * [LocalDisplayMetrics] (the conversation follows the reader's density preset, like the topic) and
 * a selectable body (#1041 réarbitrage). Per #946 that selection capability is structurally
 * CONSTANT for the whole life of the card — the shared card never swaps its SelectionContainer at
 * runtime, so `rememberSaveable` state nested in the body (an unfolded long quote, a revealed
 * spoiler) survives recomposition, density-preset flips included.
 *
 * [onOpenProfile] — tapping the avatar or the author pseudo opens the profile surface (parity with
 * the topic card, #208); the MP page proves [Post.profileId] for its messages (#1042 fixture).
 * `null` (no profile link on the row) keeps the identity line inert.
 * [onOpenMenu] adds the explicit `⋯` trigger to the identity header. The card surface owns no
 * long-press menu gesture: text selection remains pure, and image long presses retain their own
 * contextual-menu contract.
 * [onImageLongPress] is likewise a capability by presence: the MP screen supplies it, while direct
 * hosts that omit it keep every content image inert (editor previews and signatures stay unchanged).
 * [onGoToCitedPost] wires parsed quote-header targets to the thread ViewModel's page/account-scoped
 * landing. A null host keeps the shared quote header inert.
 * [quoteAffordances] supplies « Citer » and the direct basket toggle as one nullable
 * capability. The list passes both only for a writable thread and a message carrying a positive
 * server-provided `quoteRef`; hidden messages never mount this card.
 * [multiQuoteSelected] reuses the shared selected border/semantics without adding a dynamic badge.
 * [presentation] is the shared render-only state bundle. The list derives its values from reader
 * preferences, the session pseudo (#1050 Ego markers) and message position, while this adapter
 * forwards the bundle unchanged — its only addition is the EgoPost StateDescription on the
 * identity band (#874 P1 parity). EgoPost colours the card below the neutral band; a moderation
 * post instead receives the shared RF1 red body and darker red identity band. Neutral defaults
 * keep direct test/preview mounts unmarked.
 */
@Composable
// Thin card adapter: render state plus independent host capabilities. #221 — the creator/staff
// pseudo slot (gold leaf | neutral label + role pill) tipped the branch count to the topic parity
// level ; same suppression posture as the topic post card composables in TopicScreen.
@Suppress("LongParameterList", "CyclomaticComplexMethod")
internal fun MessageCard(
    message: Post,
    /** #221 — global canonical staff directory; empty keeps direct tests/previews neutral. */
    staffByPseudo: Map<String, AuthorRole> = emptyMap(),
    presentation: ReadingPostCardPresentation = ReadingPostCardPresentation(),
    postHeaderEmphasis: PostHeaderEmphasis = PostHeaderEmphasis.SUBTLE,
    quoteActionsInHeader: Boolean = false,
    multiQuoteSelected: Boolean = false,
    /** #1391 — MP list-owned reset signal; direct hosts keep the stable default. */
    selectionEpoch: Int = 0,
    onOpenProfile: (() -> Unit)? = null,
    onOpenMenu: (() -> Unit)? = null,
    onImageLongPress: ((PostImageTarget) -> Unit)? = null,
    onOpenImageViewer: ((PostImageTarget) -> Unit)? = null,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
    quoteAffordances: MessageQuoteAffordances? = null,
) {
    // #287/#1042 — structural spacing from the active density preset, like the shared card's body.
    val m = LocalDisplayMetrics.current
    val openProfileLabel = if (onOpenProfile != null) {
        stringResource(R.string.messages_open_profile_action)
    } else {
        null
    }
    // #1050 — same #874 P1 gesture as the topic card: the EgoPost a11y marker is a StateDescription
    // on the identity node (TalkBack traverses it first), never a heading. The fallback pseudo or
    // creator slot stays the card's exactly-one heading (#884, pinned by MessageCardShellSmokeTest).
    val egoPostStateDescription = stringResource(R.string.messages_post_ego_state_description)
    val moderationPostStateDescription =
        stringResource(R.string.messages_post_moderation_state_description)
    val citedCount = message.citedCount ?: 0
    // #221 — canonical creator detection (case / format-char / NBSP insensitive) runs once per
    // author, not on every recomposition of this hot list row. Creators and staff need a pseudo
    // slot (gold leaf or neutral Text + role pill); everyone else keeps the neutral fallback.
    val isCreator = remember(message.author) { isRf2Creator(message.author) }
    val authorRole = remember(message.author, message.isModerationPost, staffByPseudo) {
        resolveAuthorRolePill(
            author = message.author,
            isModerationPost = message.isModerationPost,
            staffByPseudo = staffByPseudo,
        )
    }
    ReadingPostCard(
        post = message,
        leadingSelectionActions = quoteSelectionActions(quoteAffordances?.onQuoteSelection),
        presentation = presentation.copy(selected = multiQuoteSelected),
        selectionEpoch = selectionEpoch,
        // #1096 — the singleton Coil loader has no caller identity. Mark the whole MP
        // PostContent at this host boundary so painters and intrinsic probes cannot persist its
        // media URLs or bytes to Coil's shared disk cache.
        mediaDiskCachePolicy = PostMediaDiskCachePolicy.DISABLED,
        onGoToCitedPost = onGoToCitedPost,
        onImageLongPress = onImageLongPress,
        onOpenImageViewer = onOpenImageViewer,
        identity = { moderationOverride ->
            // An MP has no anchor/category tint, but still carries the same full-width identity band
            // as a normal topic post. Its configurable neutral/vivid colour is independent from
            // EgoPost; a moderation row explicitly overrides it with the RF1 two-tone red header.
            // PostIdentityBand adds no padding, so the shared band rhythm is reinjected on the
            // header — MP-owned gutters at cardBodyHorizontal, shared symmetric vertical inset at
            // cardHeaderVertical; the header↔body gap remains the body slot's own cardBodyTop.
            val normalHeaderColors = postHeaderColors(postHeaderEmphasis)
            val bandColors = moderationOverride ?: normalHeaderColors
            val supportingContentColorOverride = when {
                moderationOverride != null -> bandColors.contentColor
                postHeaderEmphasis == PostHeaderEmphasis.VIVID -> bandColors.contentColor
                else -> null
            }
            PostIdentityBand(
                modifier = Modifier.semantics {
                    when {
                        presentation.egoPostHighlighted -> {
                            stateDescription = egoPostStateDescription
                        }
                        moderationOverride != null -> {
                            stateDescription = moderationPostStateDescription
                        }
                    }
                },
                containerColor = bandColors.containerColor,
                contentColor = bandColors.contentColor,
            ) {
                // A creator supplies the shared gold pseudo leaf; a non-creator staff supplies a
                // neutral Text beside its pill; everyone else uses the neutral fallback. Per the
                // slot contract, the real pseudo node owns the profile tap and exactly one heading.
                PostIdentityHeader(
                    author = message.author,
                    avatarUrl = message.avatarUrl,
                    dateText = message.date.asMessageDate(),
                    modifier = Modifier.padding(
                        horizontal = m.cardBodyHorizontal,
                        vertical = m.cardHeaderVertical,
                    ),
                    onAvatarClick = onOpenProfile,
                    onAvatarClickLabel = openProfileLabel,
                    onAuthorClick = onOpenProfile,
                    onAuthorClickLabel = openProfileLabel,
                    supportingContentColorOverride = supportingContentColorOverride,
                    quoteActions = quoteAffordances.takeIf { quoteActionsInHeader }?.let { actions ->
                        {
                            PostHeaderQuoteActions(
                                onQuote = actions.onQuote,
                                onToggleMultiQuote = actions.onToggleMultiQuote,
                                multiQuoteSelected = multiQuoteSelected,
                            )
                        }
                    },
                    pseudo = if (isCreator || authorRole != null) {
                        {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val pseudoModifier = (
                                    if (onOpenProfile != null) {
                                        Modifier
                                            .weight(weight = 1f, fill = false)
                                            .clickable(
                                                onClick = onOpenProfile,
                                                role = Role.Button,
                                                onClickLabel = openProfileLabel,
                                            )
                                    } else {
                                        Modifier.weight(weight = 1f, fill = false)
                                    }
                                    ).semantics { heading() }
                                if (isCreator) {
                                    CreatorPseudoText(
                                        author = message.author,
                                        modifier = pseudoModifier,
                                        colorOverride = supportingContentColorOverride,
                                    )
                                } else {
                                    Text(
                                        text = message.author,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = pseudoModifier,
                                    )
                                }
                                authorRole?.let { AuthorRolePill(role = it) }
                            }
                        }
                    } else {
                        null
                    },
                    // #1117 — strict topic parity: one explicit 48.dp menu target in the header,
                    // and no competing card-wide long press that can collide with text selection.
                    trailing = onOpenMenu?.let { openMenu ->
                        {
                            MessageMenuTrigger(
                                onOpenMenu = openMenu,
                                colorOverride = supportingContentColorOverride,
                            )
                        }
                    },
                    // #483/#1051 — same compact data-driven marker as the topic; null emits no slot.
                    dateTrailing = if (message.editedAt != null) {
                        {
                            val editedLabel = stringResource(R.string.messages_message_edited_inline)
                            Text(
                                text = "· $editedLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = supportingContentColorOverride
                                    ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { contentDescription = editedLabel },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        },
        // #239/#1051 — the server counter is optional; a null/zero value emits no badges strip.
        badges = if (citedCount > 0) {
            {
                MessageCitedCountBadge(
                    citedCount = citedCount,
                    horizontalPadding = m.cardBodyHorizontal,
                )
            }
        } else {
            null
        },
        footer = quoteAffordances.takeUnless { quoteActionsInHeader }?.let { actions ->
            {
                MessageQuoteActions(
                    actions = actions,
                    multiQuoteSelected = multiQuoteSelected,
                    horizontalPadding = m.cardBodyHorizontal,
                )
            }
        },
    )
}

/** #1074/#1102 — direct MP quote actions, aligned with the topic card's per-post actions row. */
@Composable
private fun MessageQuoteActions(
    actions: MessageQuoteAffordances,
    multiQuoteSelected: Boolean,
    horizontalPadding: Dp,
) {
    val readingColors = readingContentColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.End,
    ) {
        val toggleDescription = stringResource(
            if (multiQuoteSelected) {
                R.string.messages_multi_quote_remove
            } else {
                R.string.messages_multi_quote_add
            },
        )
        TextButton(
            onClick = actions.onToggleMultiQuote,
            colors = if (multiQuoteSelected) {
                ButtonDefaults.textButtonColors(contentColor = readingColors.linkColor)
            } else {
                ButtonDefaults.textButtonColors(
                    contentColor = readingColors.onBodyVariant,
                )
            },
            modifier = Modifier.semantics {
                contentDescription = toggleDescription
                selected = multiQuoteSelected
            },
        ) {
            Text(
                text = stringResource(
                    if (multiQuoteSelected) {
                        R.string.messages_multi_quote_remove_short
                    } else {
                        R.string.messages_multi_quote_add_short
                    },
                ),
            )
        }
        TextButton(
            onClick = actions.onQuote,
            colors = ButtonDefaults.textButtonColors(contentColor = readingColors.linkColor),
        ) {
            Text(text = stringResource(R.string.messages_quote))
        }
    }
}

/** Topic-parity menu glyph reused by visible and hidden MP cards. */
@Composable
private fun MessageMenuTrigger(
    onOpenMenu: () -> Unit,
    colorOverride: Color? = null,
) {
    val menuLabel = stringResource(R.string.messages_message_menu_action)
    Text(
        text = "⋯",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = colorOverride ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(
                onClick = onOpenMenu,
                role = Role.Button,
                onClickLabel = menuLabel,
            )
            .semantics { contentDescription = menuLabel },
    )
}

/** Citation-count pill for the MP card, supplied through [ReadingPostCard]'s badges slot. */
@Composable
private fun MessageCitedCountBadge(citedCount: Int, horizontalPadding: Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                text = pluralStringResource(
                    R.plurals.messages_message_cited_count,
                    citedCount,
                    citedCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

internal const val PRIVATE_MESSAGE_THREAD_READER_TAG = "private_message_thread_reader"
internal const val PRIVATE_MESSAGE_THREAD_REFRESH_INDICATOR_TAG =
    "private_message_thread_refresh_indicator"

private val messageDateFormatter = DateTimeFormatter
    .ofPattern("dd/MM/yyyy HH:mm:ss", Locale.FRANCE)
    .withZone(ZoneId.of("Europe/Paris"))

internal fun Instant.asMessageDate(): String = messageDateFormatter.format(this)

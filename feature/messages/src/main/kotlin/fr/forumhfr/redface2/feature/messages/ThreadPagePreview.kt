package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.model.write.QuoteSelection
import fr.forumhfr.redface2.core.ui.loading.SkeletonBox
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

internal class ThreadPreviewSource(
    val snapshot: PrivateMessageThreadPreview,
    val landing: PrivateMessagePageLanding,
)

internal class ThreadPagePreview(
    val content: PrivateMessageThreadUiState.Mode.Content,
    val position: PrivateMessageScrollAnchor,
    val isCurrent: StateFlow<Boolean>,
)

internal fun ThreadPreviewSource.project(state: PrivateMessageThreadUiState, page: Int): ThreadPagePreview? {
    val current = state.mode as? PrivateMessageThreadUiState.Mode.Content
    val thread = snapshot.thread
    val samePage = thread.threadId == state.request.threadId && thread.page == page && landing.page == page
    val sameSession = snapshot.isCurrent.value && landing.account == state.connectedPseudo
    if (current == null || !sameSession || !samePage) {
        return null
    }
    val anchor = (landing as? PrivateMessagePageLanding.Anchor)?.anchor ?: PrivateMessageScrollAnchor(0, 0)
    val content = current.copy(
        thread = thread,
        source = PrivateMessageThreadPage.Source.SESSION_CACHE,
        hiddenNumreponses = hiddenMessageIds(thread.messages, current.blockedQuoteAuthors),
    )
    return ThreadPagePreview(content, anchor, snapshot.isCurrent)
}

/** Observe data only. Fill a missing slot immediately, but keep a visible valid frame during travel. */
@Composable
internal fun prepareThreadPreview(
    motion: ThreadSwipeTransition,
    source: PrivateMessageThreadUiState,
    forward: Boolean,
    observe: (Int) -> Flow<ThreadPreviewSource?>,
): ThreadPagePreview? {
    val latest by rememberUpdatedState(observe)
    val page = swipeTargetPage(source.pendingPage ?: source.page, source.totalPages, forward)
    val staff = (source.mode as? PrivateMessageThreadUiState.Mode.Content)?.staffByPseudo
    var prepared by remember(motion, page, staff) { mutableStateOf<ThreadPagePreview?>(null) }
    LaunchedEffect(motion, page, staff) {
        if (page == null) return@LaunchedEffect
        try {
            latest(page).collectLatest { candidate ->
                if (candidate != null && prepared?.isCurrent?.value == true) {
                    snapshotFlow { motion.frozen == null }.first { it }
                }
                prepared = candidate?.project(source, page)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
            // A failed passive read must neither break the reader nor surface private data.
            prepared = null
        }
    }
    val preview = prepared ?: return null
    // Independent of the idle gate: eviction may be immediately followed by a refill of the same key.
    val valid by key(preview.isCurrent) { preview.isCurrent.collectAsState() }
    // The pane re-checks the flow itself at draw time (graphicsLayer), outside composition.
    return preview.takeIf { valid }
}

@Composable
@Suppress("LongParameterList") // Keep real callbacks out of this pane, passing only their availability.
internal fun ThreadPreviewPane(
    page: Int,
    source: PrivateMessageThreadUiState,
    preview: ThreadPagePreview?,
    multiQuoteSelections: List<QuoteSelection>,
    showQuote: Boolean,
    linkQuotes: Boolean,
) {
    // A captured projection can outlive its neighbour subscription.
    val current = preview?.let { key(it.isCurrent) { it.isCurrent.collectAsState().value } }
    if (preview != null && current == true) {
        val list = remember(preview) { LazyListState(preview.position.index, preview.position.offset) }
        val mode = preview.content
        // The validity bit may flip between composition and draw (including A → B → A).
        CompositionLocalProvider(LocalBlockedQuoteAuthors provides mode.blockedQuoteAuthors) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = if (preview.isCurrent.value) 1f else 0f },
            ) {
                ThreadMessages(
                    state = source,
                    mode = mode,
                    listState = list,
                    multiQuoteSelections = multiQuoteSelections,
                    quoteCallbacks = MessageQuoteCallbacks(if (showQuote) ({}) else null, {}),
                    onGoToCitedPost = if (linkQuotes) ({ _, _ -> }) else null,
                )
            }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.messages_pager_position, page, source.totalPages),
            style = MaterialTheme.typography.labelLarge,
        )
        repeat(5) {
            SkeletonBox(Modifier.fillMaxWidth().height(116.dp), animated = false)
        }
    }
}

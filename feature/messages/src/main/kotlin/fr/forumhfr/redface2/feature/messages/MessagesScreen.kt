package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.ui.avatar.RedfaceUserAvatar
import fr.forumhfr.redface2.core.ui.error.sharedLabelResOrNull
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Messages tab — the private-message inbox (#298). Lists the user's conversations and opens a
 * thread on tap. Replaces the former Phase 3 placeholder. The account / alpha-tools block lives
 * in the global account menu, wired by the navigation host through [topBarActions].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongParameterList") // Tab surface : nav callbacks + chrome slots + the sent signal.
fun MessagesScreen(
    // isMultiRecipient is an ephemeral UI hint forwarded to the thread screen (the route stays
    // opaque — it never persists this private metadata in the back stack). openAtPage is the
    // conversation's last page read from the inbox (#430, web parity: the inbox "Pages" cell
    // links the last page) — a bare page number is not private metadata.
    // wasUnread is the row's unread state at open-time (#453) : the nav host decrements the unread
    // badge only for a conversation that was actually unread. Not private metadata persisted in any
    // route — a transient signal consumed by the ephemeral nav state.
    // openedAtDate is the conversation's last-activity date seen at open-time (#531) : the nav host
    // keys the read mark on it so a strictly-newer server date can later reconcile (re-unread) it.
    onOpenThread: (
        threadId: Int,
        isMultiRecipient: Boolean,
        openAtPage: Int,
        wasUnread: Boolean,
        openedAtDate: Instant,
    ) -> Unit,
    readThreadIds: Set<Int> = emptySet(),
    // #531 — invoked on each fresh page-1 network result with the LOAD GENERATION and the server
    // conversations, so the host can drop the optimistic read marks HFR now reports as genuinely
    // unread again (gated by date). The generation lets the host dedupe out-of-composition: the
    // effect below can refire for the SAME generation when the screen re-enters composition (e.g.
    // returning from a thread on a stale page-1 Content), so the host ignores a generation it has
    // already reconciled instead of relying on the effect key alone (Codex BLOCKER 1).
    onReconcileReadMarks: (generation: Int, conversations: List<PrivateMessageSummary>) -> Unit = { _, _ -> },
    topBarActions: @Composable (() -> Unit)? = null,
    // #301 follow-up — opens the new-conversation composer. Null hides the button.
    onComposeNew: (() -> Unit)? = null,
    // #301 follow-up — bumped by the host after a successful new-conversation send : the created
    // thread id is unknown, so the list simply re-fetches and shows the conversation at the top.
    sentSignal: Long? = null,
    isCurrentRoute: () -> Boolean = { true },
    viewModel: MessagesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val routeCurrent = isCurrentRoute()
    LaunchedEffect(state.networkLoadGeneration, routeCurrent) {
        viewModel.onInboxPresented(state.networkLoadGeneration, isCurrentRoute())
    }
    LaunchedEffect(sentSignal) {
        if (sentSignal != null) {
            // Page 1 always : the created conversation lands at the top of the inbox, and a
            // plain current-page refresh from page 2+ would never surface it.
            viewModel.showFreshInbox()
        }
    }
    // #531 — reconcile optimistic read marks on a genuine page-1 network success. Keyed on the
    // ViewModel's load generation (not the conversation list) so it fires once per fetch and never on
    // a bare recomposition. The effect can still REFIRE for the same generation when the screen
    // re-enters composition (thread → back lands on a stale page-1 Content), so the actual once-per-
    // generation guarantee lives in the host (Codex BLOCKER 1): the generation is forwarded and the
    // host ignores any generation it has already reconciled. Page 1 only: it is where HFR re-signals a
    // thread unread, and a conversation appears on a single inbox page so reconciling elsewhere adds
    // nothing.
    val currentMode = state.mode
    LaunchedEffect(state.networkLoadGeneration) {
        val freshContent = currentMode as? MessagesUiState.Mode.Content
        if (state.networkLoadGeneration > 0 && state.page == 1 && freshContent != null) {
            onReconcileReadMarks(state.networkLoadGeneration, freshContent.conversations)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.messages_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Mirrors HFR's own « Créer un nouveau message » button on the MP list. Only
                    // offered when the inbox actually loaded — composing requires the same session.
                    if (onComposeNew != null && state.mode is MessagesUiState.Mode.Content) {
                        FilledTonalButton(onClick = onComposeNew) {
                            Text(text = stringResource(R.string.messages_compose_new))
                        }
                    }
                    topBarActions?.invoke()
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val mode = state.mode) {
                    MessagesUiState.Mode.RequiresLogin -> CenteredBox {
                        Column(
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
                    }

                    MessagesUiState.Mode.Loading -> CenteredBox {
                        CircularProgressIndicator()
                    }

                    is MessagesUiState.Mode.Error -> CenteredBox {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 24.dp),
                        ) {
                            Text(
                                // #324 — the kind is a type-derived closed enum (safe per #316);
                                // ServerDown / Network render the shared :core:ui label, Other
                                // keeps the generic message.
                                text = stringResource(
                                    mode.kind.sharedLabelResOrNull() ?: R.string.messages_error_load,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            // No raw error detail on screen (#316): it can embed the private
                            // conversation URL. Kind-resolved message + retry only.
                            Button(onClick = viewModel::retry) {
                                Text(text = stringResource(R.string.messages_retry))
                            }
                        }
                    }

                    is MessagesUiState.Mode.Content -> InboxContent(
                        state = InboxContentState(
                            entries = mode.entries,
                            readThreadIds = readThreadIds,
                            page = state.page,
                            totalPages = state.totalPages,
                        ),
                        onSelectPage = viewModel::selectPage,
                        onConversationClick = { conversation ->
                            onOpenThread(
                                conversation.threadId,
                                conversation.isMultiRecipient,
                                conversation.lastPage,
                                // effectiveConversation already folds the local read override, so a
                                // re-opened (now read) row correctly reports wasUnread = false (#453).
                                conversation.hasUnread,
                                // #531 — the conversation's last-activity date seen now: the host keys
                                // the read mark on it for the strictly-newer-date reconciliation.
                                conversation.date,
                            )
                        },
                    )
                }
            }
        }
    }
}

private data class InboxContentState(
    val entries: List<InboxEntry>,
    val readThreadIds: Set<Int>,
    val page: Int,
    val totalPages: Int,
)

@Composable
private fun InboxContent(
    state: InboxContentState,
    onSelectPage: (Int) -> Unit,
    onConversationClick: (PrivateMessageSummary) -> Unit,
) {
    // Always a LazyColumn (even when empty) so Material 3 pull-to-refresh — driven by nested
    // scroll — keeps working on an empty inbox; the empty message fills the viewport via
    // fillParentMaxSize.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.entries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillParentMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.messages_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(state.entries, key = { it.key }) { entry ->
                when (entry) {
                    is InboxEntry.PeriodHeader -> Text(
                        text = entry.label,
                        modifier = Modifier.fillMaxWidth().semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    is InboxEntry.Conversation -> {
                        val conversation = entry.summary
                        val effectiveConversation = if (conversation.threadId in state.readThreadIds) {
                            conversation.copy(hasUnread = false)
                        } else {
                            conversation
                        }
                        ConversationRow(
                            conversation = effectiveConversation,
                            onClick = { onConversationClick(effectiveConversation) },
                        )
                    }
                }
            }
            if (state.totalPages > 1) {
                item {
                    InboxPager(
                        page = state.page,
                        totalPages = state.totalPages,
                        onSelectPage = onSelectPage,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: PrivateMessageSummary,
    onClick: () -> Unit,
) {
    // Multi-recipient conversations carry no single pseudo. The thread screen reads its own
    // header from the fetched page, so this label stays in the inbox.
    val displayName = if (conversation.isMultiRecipient) {
        stringResource(R.string.messages_multi_recipient)
    } else {
        conversation.correspondent
    }
    val readState = stringResource(
        if (conversation.hasUnread) {
            R.string.messages_state_unread
        } else {
            R.string.messages_state_read
        },
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = readState }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Read-state dot, shown systematically: a filled primary dot for an unread
            // conversation, a hollow outline ring for a read one (a11y carried by the Card's
            // stateDescription above).
            ReadStateDot(unread = conversation.hasUnread)
            // Leading avatar — placeholder for now (the inbox listing does not expose the
            // correspondent's avatar URL; a future pass can resolve it). Single conversations
            // show the correspondent's initial, group ones the "Interlocuteurs multiples" initial.
            RedfaceUserAvatar(
                avatarUrl = null,
                author = displayName,
                contentDescriptionOverride = if (conversation.isMultiRecipient) {
                    stringResource(R.string.messages_avatar_group)
                } else {
                    null
                },
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = conversation.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (conversation.hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = conversation.date.asInboxDate(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReadStateDot(unread: Boolean) {
    val dotModifier = Modifier.size(10.dp)
    if (unread) {
        Box(modifier = dotModifier.background(MaterialTheme.colorScheme.primary, CircleShape))
    } else {
        Box(modifier = dotModifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
    }
}

@Composable
private fun InboxPager(
    page: Int,
    totalPages: Int,
    onSelectPage: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = { onSelectPage(page - 1) }, enabled = page > 1) {
            Text(text = stringResource(R.string.messages_pager_previous))
        }
        Text(
            text = stringResource(R.string.messages_pager_position, page, totalPages),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedButton(onClick = { onSelectPage(page + 1) }, enabled = page < totalPages) {
            Text(text = stringResource(R.string.messages_pager_next))
        }
    }
}

@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val inboxDateFormatter = DateTimeFormatter
    .ofPattern("dd/MM/yyyy HH:mm", Locale.FRANCE)
    .withZone(inboxZone)

private fun Instant.asInboxDate(): String = inboxDateFormatter.format(this)

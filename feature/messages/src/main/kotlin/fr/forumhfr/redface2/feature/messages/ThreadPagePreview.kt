package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.ui.loading.SkeletonBox
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import fr.forumhfr.redface2.core.ui.post.ReadingPostPreview
import fr.forumhfr.redface2.core.ui.post.ReadingPreviewRow
import fr.forumhfr.redface2.core.ui.post.readingPreviewRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

internal class ThreadPreviewSource(
    val snapshot: PrivateMessageThreadPreview,
    val landing: PrivateMessagePageLanding,
)

/** Only coordinates survive departure. No second cache of messages or media. */
internal data class ThreadGeometry(
    val anchor: PrivateMessageScrollAnchor,
    val viewport: IntSize,
    val fullWidth: Boolean,
    val heights: Map<Int, Int>,
    val offsets: Map<Int, Int>,
)

internal fun LazyListState.threadGeometry(fullWidth: Boolean): ThreadGeometry {
    val layout = layoutInfo
    return ThreadGeometry(
        PrivateMessageScrollAnchor(firstVisibleItemIndex, firstVisibleItemScrollOffset),
        layout.viewportSize,
        fullWidth,
        layout.visibleItemsInfo.associate { it.index to it.size },
        layout.visibleItemsInfo.associate { it.index to it.offset },
    )
}

internal class ThreadPagePreview(
    val rows: List<ReadingPreviewRow>,
    val geometry: ThreadGeometry?,
    val isCurrent: StateFlow<Boolean>,
) {
    var measured by mutableStateOf(false)
}

/** A non-zero arrival needs an exact viewport match. Never invent height below a short excerpt. */
@Suppress("ReturnCount") // Fail closed on owner, content or geometry mismatch.
internal fun ThreadPreviewSource.project(
    state: PrivateMessageThreadUiState,
    page: Int,
    previous: ThreadGeometry?,
): ThreadPagePreview? {
    val content = state.mode as? PrivateMessageThreadUiState.Mode.Content ?: return null
    val thread = snapshot.thread
    val samePage = thread.threadId == state.request.threadId && thread.page == page && landing.page == page
    if (!snapshot.isCurrent.value || landing.account != state.connectedPseudo || !samePage) return null
    val anchor = (landing as? PrivateMessagePageLanding.Anchor)?.anchor
    val geometry = if (anchor == null || anchor == PrivateMessageScrollAnchor(0, 0)) {
        null
    } else {
        previous?.takeIf { it.anchor == anchor && it.fullWidth == state.fullWidthPosts } ?: return null
    }
    val rows = thread.messages.map { message ->
        readingPreviewRow(message, canonicalizePseudo(message.author) in content.blockedQuoteAuthors)
    }
    return ThreadPagePreview(rows, geometry, snapshot.isCurrent)
}

/** Observe the two physical slots. Stagger projection work after the first real frame and any return. */
@Composable
internal fun prepareThreadPreview(
    motion: ThreadSwipeTransition,
    source: PrivateMessageThreadUiState,
    forward: Boolean,
    alignment: PrivateMessageListAlignment,
    observe: (Int) -> Flow<ThreadPreviewSource?>,
): ThreadPagePreview? {
    val latest by rememberUpdatedState(observe)
    val page = swipeTargetPage(source.page, source.totalPages, forward)
    val width = motion.width
    var prepared by remember(motion, page, width, source.fullWidthPosts) { mutableStateOf<ThreadPagePreview?>(null) }
    LaunchedEffect(motion, page, width, source.fullWidthPosts) {
        if (!motion.animated || page == null || width == 0) return@LaunchedEffect
        try {
            latest(page).collectLatest { candidate ->
                if (candidate == null) {
                    prepared = null
                } else {
                    repeat(if (forward) 1 else 2) { withFrameNanos {} }
                    snapshotFlow { motion.frozen == null }.first { it }
                    prepared = candidate.project(source, page, alignment.geometry[page])
                }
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
    return preview.takeIf { valid }
}

/** Keep the inexpensive skeleton measured even while verifying a candidate at rest. */
@Composable
internal fun ThreadPreviewPane(
    page: Int,
    source: PrivateMessageThreadUiState,
    preview: ThreadPagePreview?,
    motion: ThreadSwipeTransition,
) {
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = if (preview?.measured == true) 0f else 1f }
            .padding(16.dp),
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
    if (preview == null) return
    val geometry = preview.geometry
    val fullWidth = source.fullWidthPosts
    val list = remember(preview) {
        LazyListState(geometry?.anchor?.index ?: 0, geometry?.anchor?.offset ?: 0)
    }
    val density = LocalDensity.current
    LazyColumn(
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { alpha = if (preview.measured && preview.isCurrent.value) 1f else 0f }
            .onGloballyPositioned {
                if (motion.frozen == null) {
                    preview.measured = geometry == null || geometry == list.threadGeometry(fullWidth)
                }
            },
        state = list,
        userScrollEnabled = false,
        contentPadding = threadListContentPadding(fullWidth),
        verticalArrangement = threadListArrangement(fullWidth),
    ) {
        items(preview.rows.size) { index ->
            val row = preview.rows[index]
            val bounds = geometry?.heights?.get(index)?.let { px ->
                Modifier.heightIn(max = with(density) { px.toDp() }).clipToBounds()
            } ?: Modifier
            val modifier = if (row.excerpt == null) bounds.threadIslandPadding(fullWidth) else bounds
            ReadingPostPreview(row, fullWidth, modifier)
        }
    }
}

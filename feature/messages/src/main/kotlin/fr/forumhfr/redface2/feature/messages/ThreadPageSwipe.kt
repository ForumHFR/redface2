package fr.forumhfr.redface2.feature.messages

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import fr.forumhfr.redface2.core.ui.pager.confirmPageSwipe
import fr.forumhfr.redface2.core.ui.pager.inStartGestureDeadZone
import fr.forumhfr.redface2.core.ui.pager.swipeTargetPage
import fr.forumhfr.redface2.core.ui.pager.trackPageDrag

/** A synchronous command or session change can beat the next composition (including A -> B -> A). */
internal fun PrivateMessageThreadUiState.acceptsPageInputFrom(displayed: PrivateMessageThreadUiState): Boolean =
    connectedPseudo == displayed.connectedPseudo && sessionGeneration == displayed.sessionGeneration &&
        page == displayed.page && pageGeneration == displayed.pageGeneration && totalPages == displayed.totalPages &&
        !isRefreshing && pendingPage == null && mode is PrivateMessageThreadUiState.Mode.Content

private class SwipeInput(
    val motion: ThreadSwipeTransition,
    val source: Int,
    val totalPages: Int,
    val enabled: () -> Boolean,
    val onOpenPage: (Int) -> Unit,
    val excluded: Density.(Float, Int) -> Boolean,
) {
    fun valid(): Boolean = enabled() && motion.flight == null
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
internal fun Modifier.threadPageSwipe(
    motion: ThreadSwipeTransition,
    state: PrivateMessageThreadUiState,
    enabled: () -> Boolean,
    onOpenPage: (Int) -> Unit,
    insets: WindowInsets = WindowInsets.systemGestures,
): Modifier {
    val layout = LocalLayoutDirection.current
    val haptics = LocalHapticFeedback.current
    val live = rememberUpdatedState(
        SwipeInput(
            motion, state.page, state.totalPages, { !state.isRefreshing && enabled() },
            onOpenPage = { page ->
                onOpenPage(page)
                haptics.confirmPageSwipe()
            },
            excluded = { x, width ->
                inStartGestureDeadZone(x, width, insets.getLeft(this, layout), insets.getRight(this, layout))
            },
        ),
    )
    return onSizeChanged { motion.resize(it.width) }.pointerInput(motion, state.placement(), state.isRefreshing) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            if (width <= 0 || input.excluded(this, down.position.x, width)) return@awaitEachGesture
            if (!input.valid()) return@awaitEachGesture
            trackPageDrag(
                down = down,
                valid = {
                    val latest = live.value
                    latest.motion === input.motion && latest.source == input.source && latest.valid()
                },
                capture = input.motion::capture,
                cancel = input.motion::cancelDrag,
                child = input.motion.horizontalChild,
                follow = { dx ->
                    input.motion.follow(dx, swipeTargetPage(input.source, live.value.totalPages, dx < 0f))
                },
                commit = { forward, speed ->
                    val target = swipeTargetPage(input.source, live.value.totalPages, forward)
                        ?: return@trackPageDrag false
                    input.motion.commit(target, forward, speed, live.value.onOpenPage)
                    true
                },
            )
        }
    }
}

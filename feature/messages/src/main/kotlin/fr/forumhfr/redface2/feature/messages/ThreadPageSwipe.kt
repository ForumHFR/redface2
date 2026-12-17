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
    val state: PrivateMessageThreadUiState,
    val current: () -> PrivateMessageThreadUiState,
    val enabled: () -> Boolean,
    val onOpenPage: (Int) -> Unit,
    val excluded: Density.(Float, Int) -> Boolean,
) {
    fun canStart(start: PrivateMessageThreadUiState): Boolean {
        // A rejected command leaves the outgoing page selected. Never dispatch it twice.
        val target = motion.flight?.target
        return (target == null || target == (start.pendingPage ?: start.page)) && valid(start)
    }

    fun valid(start: PrivateMessageThreadUiState): Boolean {
        val now = current()
        val sameSession = now.connectedPseudo == state.connectedPseudo &&
            now.sessionGeneration == state.sessionGeneration && now.sessionGeneration == start.sessionGeneration
        val source = start.pendingPage ?: start.page
        val samePage = (now.pendingPage ?: now.page) == source
        val sameOwner = (start.stepGeneration ?: start.pageGeneration) == (now.stepGeneration ?: now.pageGeneration)
        return sameSession && samePage && sameOwner && enabled()
    }
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
@Suppress("LongParameterList") // The live selection can lead the displayed state by one frame.
internal fun Modifier.threadPageSwipe(
    motion: ThreadSwipeTransition,
    state: PrivateMessageThreadUiState,
    enabled: () -> Boolean,
    onOpenPage: (Int) -> Unit,
    insets: WindowInsets = WindowInsets.systemGestures,
    liveState: (() -> PrivateMessageThreadUiState)? = null,
): Modifier {
    val layout = LocalLayoutDirection.current
    val haptics = LocalHapticFeedback.current
    val refreshing = state.isRefreshing && state.pendingPage == null && state.stepGeneration == null
    val blocked = refreshing && motion.flight == null && motion.caught == null
    val live = rememberUpdatedState(
        SwipeInput(
            motion, state, liveState ?: { state }, { !blocked && enabled() },
            onOpenPage = { page ->
                onOpenPage(page)
                haptics.confirmPageSwipe()
            },
            excluded = { x, width ->
                inStartGestureDeadZone(x, width, insets.getLeft(this, layout), insets.getRight(this, layout))
            },
        ),
    )
    return onSizeChanged { motion.resize(it.width) }.pointerInput(motion, blocked) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            if (width <= 0 || input.excluded(this, down.position.x, width)) return@awaitEachGesture
            val start = input.current()
            val source = start.pendingPage ?: start.page
            if (!input.canStart(start)) return@awaitEachGesture
            trackPageDrag(
                down = down,
                scrollCoveredList = motion.coveredScroll(),
                valid = {
                    val latest = live.value
                    latest.motion === input.motion && latest.valid(start)
                },
                capture = { motion.capturePage(live.value.current()) },
                cancel = input.motion::cancelDrag,
                child = input.motion.horizontalChild,
                follow = { dx ->
                    input.motion.follow(dx, swipeTargetPage(source, live.value.current().totalPages, dx < 0f))
                },
                commit = { forward, speed ->
                    val target = swipeTargetPage(source, live.value.current().totalPages, forward)
                        ?: return@trackPageDrag false
                    input.motion.commit(target, forward, speed, live.value.onOpenPage)
                    true
                },
            )
        }
    }
}

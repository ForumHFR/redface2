package fr.forumhfr.redface2.feature.topic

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

private class SwipeInput(
    val motion: TopicSwipeTransition,
    val source: Int,
    val totalPages: Int,
    val enabled: () -> Boolean,
    val onOpenPage: (Int) -> Unit,
    val excluded: Density.(Float, Int) -> Boolean,
) {
    // Selection is synchronous at UP. The collector can still be one frame behind at DOWN.
    fun page(): Int = motion.flight?.target ?: motion.caught?.landing?.target ?: source

    fun target(page: Int, forward: Boolean): Int? =
        swipeTargetPage(page, totalPages, forward)?.takeIf { motion.canSelect(page, it) }
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
internal fun Modifier.topicPageSwipe(
    motion: TopicSwipeTransition,
    currentPage: Int,
    totalPages: Int,
    enabled: () -> Boolean,
    onOpenPage: (Int) -> Unit,
): Modifier {
    val insets = WindowInsets.systemGestures
    val layout = LocalLayoutDirection.current
    val haptics = LocalHapticFeedback.current
    val live = rememberUpdatedState(
        SwipeInput(
            motion, currentPage, totalPages, enabled,
            onOpenPage = { page ->
                onOpenPage(page)
                haptics.confirmPageSwipe()
            },
            excluded = { x, width ->
                inStartGestureDeadZone(x, width, insets.getLeft(this, layout), insets.getRight(this, layout))
            },
        ),
    )
    return onSizeChanged { motion.resize(it.width) }.pointerInput(motion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            if (width <= 0 || input.excluded(this, down.position.x, width)) return@awaitEachGesture
            // A detached reader has no frame to transfer to the second drag.
            if (!input.enabled() || motion.flight != null && motion.frozen == null) return@awaitEachGesture
            val page = input.page()
            trackPageDrag(
                down = down,
                scrollCoveredList = motion.coveredScroll(),
                valid = {
                    val latest = live.value
                    latest.motion === input.motion && latest.page() == page && latest.enabled()
                },
                capture = { motion.capturePage(page) },
                cancel = input.motion::cancelDrag,
                child = input.motion.horizontalChild,
                follow = { dx ->
                    input.motion.follow(dx, live.value.target(page, dx < 0f))
                },
                commit = { forward, speed ->
                    val target = live.value.target(page, forward) ?: return@trackPageDrag false
                    input.motion.commit(page, target, speed, live.value.onOpenPage)
                    true
                },
            )
        }
    }
}

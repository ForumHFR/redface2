package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import fr.forumhfr.redface2.core.ui.pager.confirmPageSwipe
import fr.forumhfr.redface2.core.ui.pager.inStartGestureDeadZone
import fr.forumhfr.redface2.core.ui.pager.trackPageDrag

/** Physical order, shared by preparation, capture and the picker transition. */
internal fun flagTabs(withDt: Boolean): List<FlagTab> = buildList {
    add(FlagTab.Cyan)
    add(FlagTab.Red)
    add(FlagTab.Favorite)
    if (withDt) add(FlagTab.Dt)
    add(FlagTab.Super)
}

internal fun swipeTargetIndex(currentIndex: Int, tabCount: Int, forward: Boolean): Int? {
    if (tabCount <= 1 || currentIndex !in 0 until tabCount) return null
    return (currentIndex + (if (forward) 1 else -1) + tabCount) % tabCount
}

internal fun List<FlagTab>.neighbour(source: FlagTab, forward: Boolean): FlagTab? =
    swipeTargetIndex(indexOf(source), size, forward)?.let { get(it) }

internal fun flagsTabSlideForward(fromIndex: Int, toIndex: Int, swipeForward: Boolean?): Boolean =
    swipeForward ?: (toIndex > fromIndex)

private class SwipeInput(
    val motion: FlagsSwipeTransition,
    val source: FlagTab,
    val actions: AuthenticatedActions,
    val insets: WindowInsets,
    val layout: LayoutDirection,
    val haptics: HapticFeedback,
) {
    fun tab(): FlagTab = motion.flight?.preview?.tab ?: motion.caught?.landing?.preview?.tab ?: source

    fun valid(tab: FlagTab): Boolean = motion.canStart(tab) && actions.isCurrentTab(motion.account, tab, motion.withDt)
}

/** The stationary viewport owns input. A detector restart must never cancel an accepted selection. */
@Composable
internal fun Modifier.flagsTabSwipe(
    motion: FlagsSwipeTransition,
    source: FlagTab,
    actions: AuthenticatedActions,
): Modifier {
    val live = rememberUpdatedState(
        SwipeInput(
            motion, source, actions, WindowInsets.systemGestures,
            LocalLayoutDirection.current, LocalHapticFeedback.current,
        ),
    )
    return pointerInput(motion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val input = live.value
            val width = size.width
            val excluded = inStartGestureDeadZone(
                down.position.x,
                width,
                input.insets.getLeft(this, input.layout),
                input.insets.getRight(this, input.layout),
            )
            val tab = input.tab()
            if (excluded || width <= 0 || !input.valid(tab)) return@awaitEachGesture
            trackPageDrag(
                down = down,
                scrollCoveredList = motion.coveredScroll(),
                valid = {
                    val latest = live.value
                    latest.motion === input.motion && latest.tab() == tab && latest.valid(tab)
                },
                capture = { motion.captureTab(tab) },
                cancel = input.motion::cancelDrag,
                follow = { dx -> motion.follow(dx, width.toFloat()) },
                commit = { forward, speed ->
                    val target = motion.tabs.neighbour(tab, forward) ?: return@trackPageDrag false
                    motion.commit(target, forward, speed, live.value.actions.onSelectTab)
                    live.value.haptics.confirmPageSwipe()
                    true
                },
            )
        }
    }
}

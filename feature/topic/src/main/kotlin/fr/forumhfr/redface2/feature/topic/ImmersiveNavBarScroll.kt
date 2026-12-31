package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.ui.post.PostListScaffold

/**
 * #1412 — `true` while `:app` hides and reveals the system navigation bar from this topic's scroll
 * facts (full screen on, any mode but MANUAL). A local, so that the page being read and the
 * neighbours shown by a swipe always share the same list geometry.
 */
internal val LocalNavBarRevealActive = compositionLocalOf { false }

/** What the post list gives [PostListScaffold]: its content padding, and the modifier of its container. */
internal class TopicListGeometry(val contentPadding: PaddingValues, val modifier: Modifier = Modifier)

/**
 * [topicListContentPadding], plus the height the navigation bar is NOT taking at the moment when
 * `:app` moves that bar by itself (#1412).
 *
 * Hiding the bar makes the list taller. Near the end there is nothing below to fill that room, so the
 * list used to bring its posts down by the height of the bar, under the reader's finger. With this
 * padding the list and its bottom clearance grow and shrink together: the end of the page stays where
 * it is, whatever the bar does and whenever it does it. Timing matters: a requested hide was measured
 * landing 0.3 to 1.8 s later, in one step, often once the reader had already reached the end.
 *
 * The room is written by the CONTAINER of the list, while it is measured. Reading the insets from the
 * list would not do: a list being dragged remeasures itself alone, with its previous constraints. It
 * would pair the new bar with the old height, and the posts would shake at each step of the animation
 * (measured: 1 to 49 px). The container too can be measured once with the new bar and the old height, so
 * room is given at once (too much of it moves nothing) and taken back only by as much as the height has
 * shrunk: on its own, taking room back can never push the posts down.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberTopicListGeometry(fullWidthPosts: Boolean): TopicListGeometry {
    val base = topicListContentPadding(fullWidthPosts)
    if (!LocalNavBarRevealActive.current) return remember(base) { TopicListGeometry(base) }
    val fullBar = WindowInsets.navigationBarsIgnoringVisibility
    val shownBar = WindowInsets.navigationBars
    return remember(base, fullBar, shownBar) {
        val room = mutableStateOf(0.dp)
        // What the last measure of the container saw. Plain values: it must not observe its own writes.
        var given = 0
        var height = -1
        var full = -1
        TopicListGeometry(
            contentPadding = object : PaddingValues by base {
                override fun calculateBottomPadding(): Dp = base.calculateBottomPadding() + room.value
            },
            modifier = Modifier.layout { measurable, constraints ->
                val newFull = fullBar.getBottom(this)
                val hidden = (newFull - shownBar.getBottom(this)).coerceAtLeast(0)
                val shrunk = (height - constraints.maxHeight).coerceAtLeast(0)
                given = if (newFull != full) hidden else maxOf(hidden, given - shrunk)
                room.value = given.toDp()
                height = constraints.maxHeight
                full = newFull
                val list = measurable.measure(constraints)
                layout(list.width, list.height) { list.place(0, 0) }
            },
        )
    }
}

/**
 * Where the list stands: the item at the top of the screen and its offset, how many pixels of content
 * are left below the screen ([UNKNOWN] while the last item is not laid out), and the number of items.
 * Everything comes from one `layoutInfo`, so a position never pairs with the end of another layout.
 */
private data class NavBarScrollSample(val index: Int, val offset: Int, val leftBelow: Int, val itemCount: Int) {
    fun isAbove(other: NavBarScrollSample): Boolean =
        index < other.index || (index == other.index && offset > other.offset)

    fun isElsewhere(other: NavBarScrollSample): Boolean = index != other.index || offset != other.offset
}

private const val UNKNOWN = Int.MAX_VALUE

private fun LazyListState.navBarScrollSample(): NavBarScrollSample {
    val info = layoutInfo
    // Same item as `firstVisibleItemIndex`: the one before it can still show in the top padding, where
    // its offset follows its own height.
    val first = info.visibleItemsInfo.firstOrNull { it.offset + it.size + info.mainAxisItemSpacing > 0 }
    val last = info.visibleItemsInfo.lastOrNull()?.takeIf { it.index == info.totalItemsCount - 1 }
    return NavBarScrollSample(
        index = first?.index ?: 0,
        offset = first?.offset ?: 0,
        leftBelow = last?.let { it.offset + it.size + info.afterContentPadding - info.viewportEndOffset }
            ?: UNKNOWN,
        itemCount = info.totalItemsCount,
    )
}

/**
 * #518 follow-up — reports the topic's raw scroll facts (at-bottom + scrolling-up) UP to `:app` so it
 * can reveal the hidden system navigation bar per the user's chosen mode. READ-ONLY on [listState]
 * (never drives scrolling, like [rememberBottomActionsVisible]). When [active] is false (immersive off /
 * MANUAL mode) it only clears any stale facts once. `:feature:topic` stays free of the reveal-mode enum
 * — it ships facts, `:app` decides.
 *
 * Revealing or hiding the bar resizes the list without any gesture. That must never come back here as a
 * scroll, or the bar would chase itself (#1412). Three rules see to it:
 *  - [rememberTopicListGeometry] absorbs the height of a bar at the bottom of the screen;
 *  - « at bottom » is reached at the very end. A reader who has scrolled up from there leaves it once
 *    the end is further than the thickness of the bar, so small moves at the end of a page do not make
 *    the bar come and go. A list that gets longer (new posts, another page) leaves it too. Items that
 *    merely grow, like the text reflowed by a bar on the SIDE of a landscape screen, do not;
 *  - content that shrinks at the end (an image that collapses) also brings the posts down. It leaves
 *    the list exactly at its end, where a scroll up never does: that is how the two are told apart.
 *
 * A list that is still empty is not « at bottom », a page shorter than the screen is. A
 * programmatic move (landing on a page, on the last read post) is still read as a scroll: it can seed
 * the direction, which the next real scroll corrects.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImmersiveNavBarScrollReporter(
    listState: LazyListState,
    active: Boolean,
    onScrollFacts: (atBottom: Boolean, scrollingUp: Boolean) -> Unit,
) {
    val report by rememberUpdatedState(onScrollFacts)
    if (!active) {
        LaunchedEffect(Unit) { report(false, false) }
        return
    }
    val navBar = WindowInsets.navigationBarsIgnoringVisibility
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val navBarThickness by rememberUpdatedState(
        maxOf(navBar.getBottom(density), navBar.getLeft(density, direction), navBar.getRight(density, direction)),
    )
    LaunchedEffect(listState) {
        var previous = listState.navBarScrollSample()
        var atBottom = false
        var leftUpwards = false
        var scrollingUp = false
        var reported: Pair<Boolean, Boolean>? = null
        snapshotFlow { listState.navBarScrollSample() }.collect { sample ->
            val atEnd = sample.leftBelow <= 0
            val moved = sample.isElsewhere(previous)
            if (moved) scrollingUp = sample.isAbove(previous) && !atEnd
            leftUpwards = !atEnd && (leftUpwards || scrollingUp)
            val longer = sample.itemCount > previous.itemCount
            val leaves = longer || (moved && leftUpwards)
            if (atEnd) {
                atBottom = true
            } else if (leaves && sample.leftBelow > navBarThickness) {
                atBottom = false
            }
            previous = sample
            val facts = atBottom to scrollingUp
            if (facts != reported) {
                reported = facts
                report(atBottom, scrollingUp)
            }
        }
    }
}

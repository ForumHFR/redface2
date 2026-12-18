package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import fr.forumhfr.redface2.core.ui.post.LocalReadOnlyFolds

/** Identity is a page number or tab, independent of where the pane currently sits. */
class SwipePreview(val id: Any, val content: @Composable () -> Unit)

/** A null preview means that the reader itself is still visible on this side. */
class SwipeDeparture(val forward: Boolean, val preview: SwipePreview?)

/**
 * Attach the detector to [modifier] in stationary viewport coordinates. [offsetPx] is positive
 * to the right. Set [locked] while changing readers to block input, focus and accessibility.
 * [preview] supplies passive, non-scrolling content (including a fallback) for the exposed side,
 * true for right, or null at a wall. [previewAlpha] lets a static placeholder fade at rest
 * once the list is aligned.
 *
 * [caught] keeps its keyed subtree, registry and list when it moves to the centre. [departure]
 * keeps the outgoing strip until it leaves the screen. A return can replace a passive strip
 * with a fresh projection, or land directly on the mounted reader. Catching that reader again
 * leaves [caught] null and moves [current] with the finger.
 * At [covered] the host has accepted the destination and [current]
 * can be placed behind the incoming pane. [readerId] uses the same page or tab keys as previews
 * so catching a fade can retain a reader that was already composed under its cover.
 */
@Composable
@Suppress("LongParameterList") // Independent layer inputs and the two content slots.
fun SwipePanes(
    offsetPx: () -> Float,
    locked: Boolean,
    covered: Boolean,
    preview: (forward: Boolean) -> SwipePreview?,
    modifier: Modifier = Modifier,
    previewAlpha: () -> Float = { 1f },
    horizontalChild: HorizontalScrollClaim? = null,
    readerId: Any? = null,
    caught: SwipePreview? = null,
    departure: SwipeDeparture? = null,
    current: @Composable () -> Unit,
) {
    val offset by rememberUpdatedState(offsetPx)
    val exposed by remember { derivedStateOf { exposedSide(offset()) } }
    Box(modifier.fillMaxSize().clipToBounds()) {
        val centre = caught.takeUnless { covered }
        val readerSide = departure?.forward?.takeIf { departure.preview == null }
        val mountedReader = remember { mutableStateOf<Any?>(null) }
        val showReader = centre == null || readerSide != null || centre.retains(readerId, mountedReader.value)
        SideEffect { mountedReader.value = readerId.takeIf { showReader } }
        if (showReader) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        translationX = if (covered) 0f else paneX(offset(), readerSide)
                        clip = true
                    }
                    .readerPaneFocus(locked),
            ) {
                CompositionLocalProvider(LocalHorizontalScrollClaim provides horizontalChild, content = current)
            }
        }
        val side = exposed?.let { forward ->
            departure.sidePane(forward, covered, preview, readerId, mountedReader)
        }
        for (pane in listOfNotNull(centre, side)) {
            key(pane.id) {
                val direction = if (pane === centre) null else exposed
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            translationX = paneX(offset(), direction)
                            alpha = if (direction == null) 1f else previewAlpha()
                            clip = true
                        }
                        .background(MaterialTheme.colorScheme.surface)
                        .paneFocusAndSemantics(locked = true),
                ) {
                    SwipeReadingPreview(pane.content)
                }
            }
        }
        if (locked) {
            // Keep new pointers away from the real rows during a handoff. The parent still sees them.
            Box(Modifier.matchParentSize().blockPaneInput())
        }
    }
}

@Composable
private fun SwipeDeparture?.sidePane(
    forward: Boolean,
    covered: Boolean,
    neighbour: (Boolean) -> SwipePreview?,
    readerId: Any?,
    mountedReader: State<Any?>,
): SwipePreview? = when {
    this?.forward != forward -> neighbour(forward)
    !covered -> preview
    else -> {
        // A return can land directly on the strip. Only a reader that was already
        // mounted before this cover can replace the return pane.
        val previous = remember { mountedReader.value }
        neighbour(forward)?.takeUnless { preview == null && it.retains(readerId, previous) }
    }
}

private fun exposedSide(offset: Float): Boolean? = when {
    offset < 0f -> true
    offset > 0f -> false
    else -> null
}

private fun SwipePreview.retains(readerId: Any?, mounted: Any?): Boolean = id == readerId && id == mounted

private fun GraphicsLayerScope.paneX(x: Float, forward: Boolean?): Float {
    if (forward == null) return x
    val panes = paneTranslations(x, size.width, SwipePaneGap.toPx())
    return if (forward) panes.right else panes.left
}

private fun Modifier.blockPaneInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable
private fun Modifier.readerPaneFocus(locked: Boolean): Modifier {
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked && hasFocus) focusManager.clearFocus(force = true)
    }
    // Keep the focus group attached across the lock so it observes focus already in the reader.
    return onFocusChanged { hasFocus = it.hasFocus }.paneFocusAndSemantics(locked)
}

private fun Modifier.paneFocusAndSemantics(locked: Boolean): Modifier =
    focusProperties { onEnter = { if (locked) cancelFocusChange() } }
        .focusGroup()
        .then(if (locked) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier)

/** Isolate passive rows from the reader's saved state, links, input and fold writes. */
@Composable
fun SwipeReadingPreview(content: @Composable () -> Unit) {
    val registry = remember { SaveableStateRegistry(restoredValues = null, canBeSaved = { true }) }
    val inertLinks = remember {
        object : UriHandler {
            override fun openUri(uri: String) = Unit
        }
    }
    CompositionLocalProvider(
        LocalSaveableStateRegistry provides registry,
        LocalUriHandler provides inertLinks,
        LocalReadOnlyFolds provides true,
    ) {
        Box(Modifier.fillMaxSize()) {
            content()
            // Hit-test above every row (including selectable text). Do not consume the stationary
            // parent's stream: it still needs to see second pointers and cancellation.
            Box(Modifier.matchParentSize().blockPaneInput())
        }
    }
}

/**
 * A fast revalidation can overtake the spring. Capture [incoming] once when the destination is
 * first [covered] and keep it through the first uncovered frame. A different [landing] or [owner]
 * must use its own rows immediately, even while the same pane is still covering the reader.
 */
@Composable
fun <T : Any> rememberSwipeArrival(owner: Any, landing: Any, covered: Boolean, incoming: T?): T? {
    val arrival = remember(owner, landing) { mutableStateOf<T?>(null) }
    if (covered) {
        // This capture lives for the whole cover. The slot belongs to just one landing, so
        // even A -> B -> A cannot adopt the first presentation again.
        val (initial, rows) = remember { arrival to incoming }
        val active = rows.takeIf { arrival === initial }
        SideEffect { arrival.value = active }
        return active
    }
    if (arrival.value != null) {
        LaunchedEffect(arrival) {
            withFrameNanos { }
            arrival.value = null
        }
    }
    return arrival.value
}

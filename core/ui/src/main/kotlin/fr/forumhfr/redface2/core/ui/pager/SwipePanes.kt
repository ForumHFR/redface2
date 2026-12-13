package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
 * The reader stays at its own call site. A captured incoming preview keeps its keyed subtree,
 * registry and list while its layer moves to the centre. Only the exposed neighbour is mounted.
 * [departure] keeps the last strip of the outgoing reader in place until it leaves the screen.
 * At [covered] the destination reader can finally be placed behind the incoming layer.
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
    caught: SwipePreview? = null,
    departure: SwipeDeparture? = null,
    current: @Composable () -> Unit,
) {
    val offset by rememberUpdatedState(offsetPx)
    val exposed by remember {
        derivedStateOf {
            val x = offset()
            when {
                x < 0f -> true
                x > 0f -> false
                else -> null
            }
        }
    }
    Box(modifier.fillMaxSize().clipToBounds()) {
        val centre = caught.takeUnless { covered }
        val strip = departure.takeIf { centre != null }
        val readerSide = strip?.forward?.takeIf { strip.preview == null }
        if (centre == null || readerSide != null) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        translationX = if (covered) 0f else paneX(offset(), readerSide)
                        clip = true
                    }
                    .then(if (locked) Modifier.passivePane() else Modifier),
            ) {
                CompositionLocalProvider(LocalHorizontalScrollClaim provides horizontalChild, content = current)
            }
        }
        val side = exposed?.let { if (it == strip?.forward) strip.preview else preview(it) }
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
                        .passivePane(),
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

private fun GraphicsLayerScope.paneX(x: Float, forward: Boolean?): Float {
    if (forward == null) return x
    val panes = paneTranslations(x, size.width, SwipePaneGap.toPx())
    return if (forward) panes.right else panes.left
}

private fun Modifier.blockPaneInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

private fun Modifier.passivePane(): Modifier =
    focusProperties { canFocus = false }.clearAndSetSemantics { hideFromAccessibility() }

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

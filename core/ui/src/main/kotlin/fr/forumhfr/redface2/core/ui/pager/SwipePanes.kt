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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import fr.forumhfr.redface2.core.ui.post.LocalReadOnlyFolds

/**
 * Three fixed full-viewport slots. Only the layers read [offsetPx] (positive towards the right).
 * [preview] receives the physical side (true for right) and must supply passive, non-scrolling
 * content, including any fallback. Readers mount [SwipeReadingPreview] only on the visible side.
 *
 * Attach the detector to [modifier] in stationary coordinates. Set [locked] while changing the
 * active content. At full travel, [covered] centres the new [current] behind the incoming pane
 * until the host can release it. [previewAlpha] allows a static placeholder to fade at rest.
 */
@Composable
@Suppress("LongParameterList") // Independent layer inputs and the two composable slots.
fun SwipePanes(
    offsetPx: () -> Float,
    locked: Boolean,
    covered: Boolean,
    preview: @Composable (forward: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    previewAlpha: () -> Float = { 1f },
    horizontalChild: HorizontalScrollClaim? = null,
    current: @Composable () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxSize().clipToBounds()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    translationX = if (covered) 0f else offsetPx()
                    clip = true
                }
                .then(if (locked) Modifier.passivePane() else Modifier),
        ) {
            CompositionLocalProvider(LocalHorizontalScrollClaim provides horizontalChild, content = current)
        }
        for (forward in listOf(false, true)) {
            key(forward) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val x = offsetPx()
                            val panes = paneTranslations(x, size.width, SwipePaneGap.toPx())
                            translationX = if (forward) panes.right else panes.left
                            val visible = if (forward) x < 0f else x > 0f
                            alpha = if (visible) previewAlpha() else 0f
                            clip = true
                        }
                        .background(surface)
                        .passivePane(),
                ) {
                    preview(forward)
                }
            }
        }
        if (locked) {
            // Keep new pointers away from the real rows during a handoff. The parent still sees them.
            Box(Modifier.matchParentSize().blockPaneInput())
        }
    }
}

private fun Modifier.blockPaneInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

private fun Modifier.passivePane(): Modifier =
    focusProperties { canFocus = false }.clearAndSetSemantics { hideFromAccessibility() }

/**
 * Keep the slot, but compose its list only after motion exposes this side. Pixel changes within
 * the same side stay in the graphics layer. The registry dies with the pane, including on reversal.
 */
@Composable
fun SwipeReadingPreview(forward: Boolean, offsetPx: () -> Float, content: @Composable () -> Unit) {
    val offset by rememberUpdatedState(offsetPx)
    val visible by remember(forward) {
        derivedStateOf { if (forward) offset() < 0f else offset() > 0f }
    }
    if (!visible) return

    PassivePreview(content)
}

/** Reuse the incoming presentation at the centre, with its own registry and inert links. */
@Composable
fun CaughtSwipePane(alpha: Float, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(MaterialTheme.colorScheme.surface)
            .passivePane(),
    ) {
        PassivePreview(content)
    }
}

@Composable
private fun PassivePreview(content: @Composable () -> Unit) {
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

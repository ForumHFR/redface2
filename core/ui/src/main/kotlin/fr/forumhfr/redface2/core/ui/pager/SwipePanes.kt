package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility

/**
 * Three fixed full-viewport slots. Only the layers read [offsetPx] (positive towards the right).
 * [preview] receives the physical side (true for right) and must supply passive, non-scrolling
 * content, including any fallback. Both neighbours stay measured across capture and reversals.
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
            current()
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
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                },
            )
        }
    }
}

private fun Modifier.passivePane(): Modifier =
    focusProperties { canFocus = false }.clearAndSetSemantics { hideFromAccessibility() }

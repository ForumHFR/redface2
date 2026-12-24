package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import fr.forumhfr.redface2.core.ui.theme.isChristmasSweaterOn

/**
 * The pull puck lives in the list body, BEHIND the top bar, and normally shows through the bar's
 * transparent centre. The seasonal knitted bar is opaque: the pucks are then drawn above it instead.
 * Keyed per body, because two tabs are composed side by side during a swipe.
 */
@Stable
internal class PullPuckLayer {
    val pucks = mutableStateMapOf<Any, @Composable BoxScope.() -> Unit>()
}

private val LocalPullPuckLayer = staticCompositionLocalOf<PullPuckLayer?> { null }

@Composable
internal fun PullPuckHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val raised = remember { PullPuckLayer() }
    val layer = raised.takeIf { isChristmasSweaterOn() }
    Box(modifier) {
        CompositionLocalProvider(LocalPullPuckLayer provides layer) { content() }
        if (layer != null) {
            Box(Modifier.fillMaxSize().zIndex(2f)) {
                layer.pucks.forEach { (owner, puck) -> key(owner) { puck() } }
            }
        }
    }
}

/** Draws [puck] in place, or above the bar when the host asks for it. */
@Composable
internal fun BoxScope.PullPuckSlot(puck: @Composable BoxScope.() -> Unit) {
    val layer = LocalPullPuckLayer.current
    if (layer == null) {
        puck()
        return
    }
    val current by rememberUpdatedState(puck)
    val owner = remember { Any() }
    DisposableEffect(layer, owner) {
        layer.pucks[owner] = { current() }
        onDispose { layer.pucks.remove(owner) }
    }
}

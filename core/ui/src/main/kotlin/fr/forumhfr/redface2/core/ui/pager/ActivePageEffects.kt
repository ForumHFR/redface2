package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** A retained entry can stay composed during a transition or outlive its screen entirely. */
@Composable
fun ActivePageEffects(
    routeCurrent: Boolean,
    onActiveChanged: (Boolean) -> Unit,
    effects: @Composable () -> Unit = {},
) {
    if (!routeCurrent) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnActiveChanged by rememberUpdatedState(onActiveChanged)
    var active by remember(lifecycle) { mutableStateOf<Boolean?>(null) }
    DisposableEffect(lifecycle) {
        fun update(value: Boolean) {
            if (active == value) return
            active = value
            currentOnActiveChanged(value)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> update(true)
                // An entrance interrupted before its first resume only gets ON_STOP.
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> update(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            // A route may leave during its entrance, before its first resume.
            update(false)
        }
    }
    if (active == true) effects()
}

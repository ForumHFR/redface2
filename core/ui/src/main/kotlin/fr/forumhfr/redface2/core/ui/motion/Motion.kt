package fr.forumhfr.redface2.core.ui.motion

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * #249 §4 — `true` unless the user disabled animations system-wide (Developer options / "Remove
 * animations", or an accessibility profile setting `ANIMATOR_DURATION_SCALE` to 0). Reading the system
 * setting (rather than the app's unwired `future_a11y_reduce_motion` row) honours the OS-level
 * preference the same way Compose's own animations do. Defaults to enabled if the setting is absent.
 *
 * Moved from `core.ui.post` (#754 review): consumed by post shimmers, the pull loader AND the loading
 * skeletons — a shared motion concern, not a post-rendering one.
 */
@Composable
internal fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { animationsEnabled(resolver) }
}

/** Screen-level motion gate. Recheck on resume, including after a trip to system settings. */
@Composable
fun rememberScreenAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember(resolver) { mutableStateOf(animationsEnabled(resolver)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { enabled = animationsEnabled(resolver) }
    return enabled
}

private fun animationsEnabled(resolver: android.content.ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

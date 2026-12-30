package fr.forumhfr.redface2.core.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.PopupProperties

/** Keep the popup focused until Android has decided whether an edge press is Back (#1849). */
@Composable
fun RedfaceDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.semantics {
            dismiss {
                onDismissRequest()
                true
            }
        },
        properties = PopupProperties(
            focusable = true,
            dismissOnClickOutside = false,
            excludeFromSystemGesture = false,
        ),
    ) {
        DismissOnOutsideTap(onDismissRequest)
        content()
    }
}

// Only the modal popup root sees touches outside the Compose content. A non-modal window
// would get a single ACTION_OUTSIDE and let the press through to the screen underneath.
@SuppressLint("ClickableViewAccessibility") // The menu exposes the equivalent Dismiss action to TalkBack.
@Composable
private fun DismissOnOutsideTap(onDismissRequest: () -> Unit) {
    val popup = LocalView.current.rootView
    val dismiss by rememberUpdatedState(onDismissRequest)
    DisposableEffect(popup) {
        val slop = ViewConfiguration.get(popup.context).scaledTouchSlop
        var down: Offset? = null
        popup.setOnTouchListener { view, event ->
            val point = Offset(event.x, event.y)
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                down = point.takeIf { it.x < 0 || it.x >= view.width || it.y < 0 || it.y >= view.height }
            }
            val start = down ?: return@setOnTouchListener false
            val withinSlop = (point - start).getDistance() <= slop
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (!withinSlop) down = null
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> down = null
                MotionEvent.ACTION_UP -> {
                    down = null
                    if (withinSlop) dismiss()
                }
            }
            true
        }
        onDispose { popup.setOnTouchListener(null) }
    }
}

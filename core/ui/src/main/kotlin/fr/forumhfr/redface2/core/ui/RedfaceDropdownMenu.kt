package fr.forumhfr.redface2.core.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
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
        ),
    ) {
        DismissOnOutsideRelease(onDismissRequest)
        content()
    }
}

// Only the modal popup root sees touches outside the Compose content. A non-modal window
// would get a single ACTION_OUTSIDE and let the press through to the screen underneath.
// In split screen, a press in another app (ACTION_OUTSIDE) has no release here, so the menu stays open.
@SuppressLint("ClickableViewAccessibility") // The menu exposes the equivalent Dismiss action to TalkBack.
@Composable
private fun DismissOnOutsideRelease(onDismissRequest: () -> Unit) {
    val popup = LocalView.current.rootView
    val dismiss by rememberUpdatedState(onDismissRequest)
    DisposableEffect(popup) {
        var pressedOutside = false
        popup.setOnTouchListener { view, event ->
            val outside = event.x < 0 || event.x >= view.width || event.y < 0 || event.y >= view.height
            if (event.actionMasked == MotionEvent.ACTION_DOWN) pressedOutside = outside
            if (!pressedOutside) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_CANCEL -> pressedOutside = false
                MotionEvent.ACTION_UP -> {
                    pressedOutside = false
                    if (outside) dismiss()
                }
            }
            true
        }
        onDispose { popup.setOnTouchListener(null) }
    }
}

package fr.forumhfr.redface2.core.ui.post

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import fr.forumhfr.redface2.core.ui.R

/** An action with a unique [key] whose [onClick] receives the selected text in reading order. */
class PostSelectionAction(
    val key: Any,
    val label: String,
    val onClick: (List<AnnotatedString>) -> Unit,
)

internal fun Modifier.postSelectionActions(
    state: SelectionState,
    context: Context,
    leadingActions: State<List<PostSelectionAction>>,
): Modifier = appendTextContextMenuComponents {
    separator()
    leadingActions.value.forEach { action ->
        selectionItem(state, action.key, action.label) { texts ->
            val currentAction = leadingActions.value.firstOrNull { it.key == action.key }
            currentAction?.onClick?.invoke(texts)
            currentAction != null
        }
    }
    val shareLabel = context.getString(R.string.post_image_menu_share)
    plainTextItem(state, ShareSelectionKey, shareLabel) { text ->
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.launchSelectionIntent(Intent.createChooser(send, shareLabel), R.string.post_selection_share_failed)
    }
    plainTextItem(state, WebSearchSelectionKey, context.getString(R.string.post_selection_web_search)) { text ->
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)
        context.launchSelectionIntent(search, R.string.post_selection_web_search_failed)
    }
}

private fun TextContextMenuBuilderScope.plainTextItem(
    state: SelectionState,
    key: Any,
    label: String,
    onClick: (String) -> Unit,
) {
    selectionItem(state, key, label) { texts ->
        val text = selectedPostPlainText(texts)
        if (text.isEmpty()) {
            false
        } else {
            onClick(text)
            true
        }
    }
}

private fun TextContextMenuBuilderScope.selectionItem(
    state: SelectionState,
    key: Any,
    label: String,
    onClick: (List<AnnotatedString>) -> Boolean,
) {
    item(key = key, label = label) {
        val texts = state.selectedTexts
        if (texts.isNotEmpty() && onClick(texts)) {
            close()
            state.clear()
        }
    }
}

private fun Context.launchSelectionIntent(intent: Intent, @StringRes failureMessage: Int) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, failureMessage, Toast.LENGTH_SHORT).show()
    }
}

private data object ShareSelectionKey
private data object WebSearchSelectionKey

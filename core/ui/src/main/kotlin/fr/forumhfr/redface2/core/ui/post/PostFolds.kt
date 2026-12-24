package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import fr.forumhfr.redface2.core.model.PostBlock

/**
 * Sparse boolean state. The saved list contains only the structural addresses of open folds:
 * page, numreponse, body/signature, nested block indices and fold kind. Never save a block,
 * its text, its author or a remote URL, even as a key.
 */
internal class PostFolds {
    private val open = mutableStateMapOf<String, Boolean>()

    fun isOpen(path: String): Boolean = open[path] == true

    fun toggle(path: String) {
        if (open.remove(path) == null) open[path] = true
    }

    companion object {
        val Saver = listSaver<PostFolds, String>(
            save = { it.open.keys.toList() },
            restore = { paths -> PostFolds().apply { paths.forEach { open[it] = true } } },
        )
    }
}

internal val LocalPostFolds = staticCompositionLocalOf<PostFolds?> { null }
internal val LocalFoldPath = staticCompositionLocalOf { "" }
internal val LocalReadOnlyFolds = staticCompositionLocalOf { false }

/** Scope the two panes together, outside the lazy items and the disposable preview registry. */
@Composable
fun PostFoldSession(owner: Any, content: @Composable () -> Unit) {
    val folds = key(owner) { rememberSaveable(saver = PostFolds.Saver) { PostFolds() } }
    CompositionLocalProvider(LocalPostFolds provides folds, content = content)
}

@Composable
internal fun postFold(block: PostBlock, kind: String): Pair<Boolean, () -> Unit> {
    // Foundation keeps cached selected excerpts when a selected child leaves composition.
    val selection = LocalPostSelectionState.current
    val folds = LocalPostFolds.current
    if (folds == null) {
        // Standalone renderers (e.g. the editor) retain their original item-local behaviour.
        var open by rememberSaveable(block) { mutableStateOf(false) }
        return open to {
            selection?.clear()
            open = !open
        }
    }
    val path = "${LocalFoldPath.current}/$kind"
    val readOnly = LocalReadOnlyFolds.current
    return folds.isOpen(path) to {
        if (!readOnly) {
            selection?.clear()
            folds.toggle(path)
        }
    }
}

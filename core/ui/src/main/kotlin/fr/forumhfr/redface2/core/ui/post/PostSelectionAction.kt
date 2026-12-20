package fr.forumhfr.redface2.core.ui.post

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuData
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import fr.forumhfr.redface2.core.domain.editor.BbcodePreviewParser
import fr.forumhfr.redface2.core.model.write.PostExcerptSelection
import fr.forumhfr.redface2.core.model.write.QuoteBody
import fr.forumhfr.redface2.core.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An action with a unique [key] that receives the selected text in reading order. */
class PostSelectionAction private constructor(
    val key: Any,
    val label: String,
    internal val onClick: (SelectionState, List<AnnotatedString>) -> Unit,
) {
    constructor(key: Any, label: String, onClick: (List<AnnotatedString>) -> Unit) :
        this(key, label, { _, texts -> onClick(texts) })

    internal companion object {
        fun withSelectionState(
            key: Any,
            label: String,
            onClick: (SelectionState, List<AnnotatedString>) -> Unit,
        ): PostSelectionAction = PostSelectionAction(key, label, onClick)
    }
}

/** Supplies the editor preview parser to reading surfaces hosted in the app. */
val LocalQuoteSelectionPreviewParser = staticCompositionLocalOf<BbcodePreviewParser?> { null }

/** Shared body action for reading surfaces that can quote the source post. */
@Composable
fun quoteSelectionActions(onQuote: ((QuoteBody.Excerpt) -> Unit)?): List<PostSelectionAction> {
    val previewParser = LocalQuoteSelectionPreviewParser.current
    if (onQuote == null || previewParser == null) return emptyList()
    val context = LocalContext.current
    return listOf(PostSelectionAction(QuoteSelectionKey, stringResource(R.string.post_header_quote)) { texts ->
        when (val result = selectedPostBbcode(texts, previewParser)) {
            SelectedPostBbcode.Empty, SelectedPostBbcode.TooLong, is SelectedPostBbcode.Refused ->
                context.showQuoteSelectionMessage(result)
            is SelectedPostBbcode.Success -> onQuote(QuoteBody.Excerpt(result.bbcode))
        }
    })
}

/** In-memory capture for a public post. The caller only persists a resolved excerpt. */
class PostSelectionQuote internal constructor(
    val selection: PostExcerptSelection?,
    val fallback: QuoteBody.Excerpt?,
    val isStillVisible: () -> Boolean,
    val showRefusal: () -> Unit,
)

/** Defers quote preparation while retaining the text and annotations from the click. */
fun interface PostSelectionQuoteCapture {
    suspend fun prepare(): PostSelectionQuote
}

@Composable
fun richQuoteSelectionActions(
    onQuote: ((PostSelectionQuoteCapture) -> Unit)?,
    onRenderedQuote: ((QuoteBody.Excerpt) -> Unit)?,
): List<PostSelectionAction> {
    if (onQuote == null) return quoteSelectionActions(onRenderedQuote)
    val context = LocalContext.current
    val label = stringResource(R.string.post_header_quote)
    val previewParser = LocalQuoteSelectionPreviewParser.current
    return if (previewParser == null) emptyList() else listOf(
        PostSelectionAction.withSelectionState(QuoteSelectionKey, label) { state, texts ->
            dispatchRichQuote(state, texts, previewParser, context, onQuote)
        },
    )
}

private fun dispatchRichQuote(
    state: SelectionState,
    texts: List<AnnotatedString>,
    previewParser: BbcodePreviewParser,
    context: Context,
    onQuote: (PostSelectionQuoteCapture) -> Unit,
) {
    val selected = texts.toList()
    val selectable = state.getSelectableTexts().toList()
    onQuote(PostSelectionQuoteCapture {
        val (result, capture) = withContext(Dispatchers.Default) {
            val fallback = selectedPostBbcode(selected, previewParser)
            val hasContent = selected.any { it.isNotBlank() || it.hasPostInlineImage() }
            val coordinates = if (hasContent) capturePostExcerpt(selected, selectable) else null
            fallback to coordinates
        }
        PostSelectionQuote(
            selection = capture?.selection,
            fallback = (result as? SelectedPostBbcode.Success)?.let { QuoteBody.Excerpt(it.bbcode) },
            isStillVisible = {
                val current = state.getSelectableTexts()
                if (capture == null) current == selectable else current.containsAll(capture.segments)
            },
            showRefusal = { context.showQuoteSelectionMessage(result) },
        )
    })
}

private fun Context.showQuoteSelectionMessage(result: SelectedPostBbcode) {
    val message = when (result) {
        SelectedPostBbcode.Empty -> R.string.post_selection_quote_empty
        SelectedPostBbcode.TooLong -> R.string.post_selection_quote_too_long
        is SelectedPostBbcode.Refused -> R.string.post_selection_quote_refused
        is SelectedPostBbcode.Success -> return
    }
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun WithPostSelectionToolbar(modifier: Modifier, content: @Composable (Modifier) -> Unit) {
    if (LocalTextContextMenuToolbarProvider.current == null) {
        // Foundation installs its native providers inside SelectionContainer. The inner container
        // owns all the selectable text, leaving this host's registrar empty.
        val providerHostState = remember { SelectionState() }
        SelectionContainer(providerHostState, modifier.focusProperties { canFocus = false }) {
            ProvideQuoteFirstToolbar { content(Modifier) }
        }
    } else {
        ProvideQuoteFirstToolbar { content(modifier) }
    }
}

@Composable
private fun ProvideQuoteFirstToolbar(content: @Composable () -> Unit) {
    val toolbar = LocalTextContextMenuToolbarProvider.current
    val quoteFirstToolbar = remember(toolbar) { toolbar?.let(::QuoteFirstToolbar) }
    CompositionLocalProvider(LocalTextContextMenuToolbarProvider provides quoteFirstToolbar, content = content)
}

private class QuoteFirstToolbar(private val toolbar: TextContextMenuProvider) : TextContextMenuProvider {
    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        toolbar.showTextContextMenu(object : TextContextMenuDataProvider by dataProvider {
            override fun data(): TextContextMenuData {
                val data = dataProvider.data()
                val quoteIndex = data.components.indexOfFirst { it.key == QuoteSelectionKey }
                if (quoteIndex <= 0) return data

                val components = data.components.toMutableList()
                components.add(0, components.removeAt(quoteIndex))
                return TextContextMenuData(components)
            }
        })
    }
}

internal fun Modifier.postSelectionActions(
    state: SelectionState,
    context: Context,
    leadingActions: State<List<PostSelectionAction>>,
): Modifier = appendTextContextMenuComponents {
    // Foundation observes snapshot reads while collecting the toolbar and dropdown items.
    val selectedTexts = state.selectedTexts
    if (selectedTexts.isEmpty()) return@appendTextContextMenuComponents

    separator()
    leadingActions.value.forEach { action ->
        selectionItem(state, action.key, action.label) { texts ->
            val currentAction = leadingActions.value.firstOrNull { it.key == action.key }
            currentAction?.onClick?.invoke(state, texts)
            currentAction != null
        }
    }
    if (selectedPostPlainText(selectedTexts).isNotEmpty()) {
        plainTextItem(state, ShareSelectionKey, context.getString(R.string.post_image_menu_share)) {
            context.sharePostSelection(it)
        }
        plainTextItem(state, WebSearchSelectionKey, context.getString(R.string.post_selection_web_search)) {
            context.searchPostSelection(it)
        }
    }
}

internal fun requireUniquePostSelectionKeys(actions: List<PostSelectionAction>) {
    val keys = mutableSetOf<Any>(ShareSelectionKey, WebSearchSelectionKey)
    require(actions.all { keys.add(it.key) }) { "Post selection action keys must be unique and unreserved." }
}

private fun TextContextMenuBuilderScope.plainTextItem(
    state: SelectionState,
    key: Any,
    label: String,
    onClick: (String) -> Boolean,
) {
    selectionItem(state, key, label) { texts ->
        val text = selectedPostPlainText(texts)
        text.isNotEmpty() && onClick(text)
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

// 65,536 UTF-16 code units take about 128 KiB in a Parcel, leaving room in Binder's shared buffer.
private const val MAX_SHARED_TEXT_LENGTH = 65_536

// Search handlers may turn the query into a URL. Allow a short excerpt with room for percent encoding.
private const val MAX_WEB_QUERY_LENGTH = 512

internal fun Context.sharePostSelection(text: String): Boolean =
    launchSelectionIntent(
        text.length,
        MAX_SHARED_TEXT_LENGTH,
        R.string.post_selection_share_too_long,
        R.string.post_selection_share_failed,
    ) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        Intent.createChooser(send, getString(R.string.post_image_menu_share))
    }

internal fun Context.searchPostSelection(text: String): Boolean =
    launchSelectionIntent(
        text.length,
        MAX_WEB_QUERY_LENGTH,
        R.string.post_selection_web_search_too_long,
        R.string.post_selection_web_search_failed,
    ) {
        Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)
    }

private fun Context.launchSelectionIntent(
    textLength: Int,
    maxLength: Int,
    @StringRes tooLongMessage: Int,
    @StringRes failureMessage: Int,
    createIntent: () -> Intent,
): Boolean {
    if (textLength > maxLength) {
        Toast.makeText(this, getString(tooLongMessage, maxLength), Toast.LENGTH_SHORT).show()
        return false
    }
    val intent = createIntent()
    if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val launched = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
    if (!launched) {
        Toast.makeText(this, failureMessage, Toast.LENGTH_SHORT).show()
    }
    return launched
}

private data object QuoteSelectionKey
private data object ShareSelectionKey
private data object WebSearchSelectionKey

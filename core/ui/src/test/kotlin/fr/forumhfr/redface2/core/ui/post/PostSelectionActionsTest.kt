package fr.forumhfr.redface2.core.ui.post

import android.app.Application
import android.app.SearchManager
import android.content.Intent
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.editor.NoopBbcodeTextFieldShadowMagnifier
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    qualifiers = "w360dp-h780dp-xxhdpi",
    shadows = [NoopBbcodeTextFieldShadowMagnifier::class],
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostSelectionActionsTest {

    @get:Rule
    val compose = createComposeRule()

    private val toolbar = RecordingSelectionToolbar()
    private val application: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `selection menu appends share and web search and shares only the selected text`() {
        selectExcerpt()

        compose.runOnIdle {
            val share = toolbar.item(application.getString(R.string.post_image_menu_share))
            val search = toolbar.item(application.getString(R.string.post_selection_web_search))
            val expectedOrder = listOf(
                TextContextMenuKeys.CopyKey,
                TextContextMenuKeys.SelectAllKey,
                share.key,
                search.key,
            )
            assertEquals(expectedOrder, toolbar.items.map { it.key }.filter { it in expectedOrder })

            share.onClick(toolbar)
            assertTrue(toolbar.isClosed)
            share.onClick(toolbar)
        }

        val activities = shadowOf(application)
        val chooser = requireNotNull(activities.nextStartedActivity)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = requireNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals(EXCERPT, send.getStringExtra(Intent.EXTRA_TEXT))
        assertNull(activities.nextStartedActivity)
    }

    @Test
    fun `web search launches with the selected text as its query`() {
        selectExcerpt()

        compose.runOnIdle {
            toolbar.item(application.getString(R.string.post_selection_web_search)).onClick(toolbar)
            assertTrue(toolbar.isClosed)
        }

        val search = requireNotNull(shadowOf(application).nextStartedActivity)
        assertEquals(Intent.ACTION_WEB_SEARCH, search.action)
        assertEquals(EXCERPT, search.getStringExtra(SearchManager.QUERY))
        assertNull(search.`package`)
        assertNull(search.component)
    }

    @Test
    fun `caller actions stay in supplied order ahead of share and receive the raw selection`() {
        val captured = mutableListOf<AnnotatedString>()
        val first = PostSelectionAction("first", "First action") { captured += it }
        val second = PostSelectionAction("second", "Second action") {}
        selectExcerpt(listOf(first, second))

        compose.runOnIdle {
            val share = toolbar.item(application.getString(R.string.post_image_menu_share))
            val keys = toolbar.items.map { it.key }
            val firstIndex = keys.indexOf(first.key)
            val secondIndex = keys.indexOf(second.key)
            assertTrue(firstIndex in 0 until secondIndex)
            assertTrue(secondIndex < keys.indexOf(share.key))

            toolbar.item(first.label).onClick(toolbar)
            assertEquals(listOf(AnnotatedString(EXCERPT)), captured)
            assertTrue(toolbar.isClosed)
        }
    }

    private fun selectExcerpt(leadingActions: List<PostSelectionAction> = emptyList()) {
        val blocks = listOf(EXCERPT, "Another paragraph").map { PostBlock.Paragraph(listOf(PostInline.Text(it))) }
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalTextContextMenuToolbarProvider provides toolbar) {
                    PostRenderer(
                        content = PostContent(blocks = blocks),
                        selectable = true,
                        leadingSelectionActions = leadingActions,
                    )
                }
            }
        }
        val text = compose.onNodeWithText(EXCERPT)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val position = layouts.single().getBoundingBox(0).center
        text.performTouchInput { longClick(position) }
        compose.waitUntil(timeoutMillis = 5_000) { toolbar.items.isNotEmpty() }
    }

    private class RecordingSelectionToolbar : TextContextMenuProvider, TextContextMenuSession {
        private val closed = CompletableDeferred<Unit>()
        val isClosed: Boolean get() = closed.isCompleted
        @Volatile
        var items: List<TextContextMenuItem> = emptyList()
            private set

        override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
            items = dataProvider.data().components.filterIsInstance<TextContextMenuItem>()
            closed.await()
        }

        override fun close() {
            closed.complete(Unit)
        }

        fun item(label: String): TextContextMenuItem = items.single { it.label == label }
    }

    private companion object {
        const val EXCERPT = "Excerpt"
    }
}

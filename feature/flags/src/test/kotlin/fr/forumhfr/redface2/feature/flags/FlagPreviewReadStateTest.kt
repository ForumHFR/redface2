package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.messages.PrivateMessageSummary
import fr.forumhfr.redface2.core.ui.FlagItem
import fr.forumhfr.redface2.core.ui.FlagItemDivider
import fr.forumhfr.redface2.core.ui.ForumRowTextSettings
import fr.forumhfr.redface2.core.ui.LocalForumRowTextSettings
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.RowReadState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** #1824 — a row must not change its look when the swipe preview hands over to the live list. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h900dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class FlagPreviewReadStateTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the preview draws the drapeaux like the list`() =
        assertSameRows(ForumRowTextSettings(), flagPreview) { FlagRows() }

    @Test
    fun `the preview draws the drapeaux like the list with bold unread titles`() =
        assertSameRows(bold, flagPreview) { FlagRows() }

    @Test
    fun `the preview draws prominent titles with medium unread weight like the list`() =
        assertSameRows(prominent, flagPreview) { FlagRows() }

    @Test
    fun `the preview draws the DT like the list`() = assertSameRows(ForumRowTextSettings(), dtPreview) { DtRows() }

    @Test
    fun `the preview draws the DT like the list with bold unread titles`() =
        assertSameRows(bold, dtPreview) { DtRows() }

    @Test
    fun `the preview draws DT prominent titles with medium unread weight like the list`() =
        assertSameRows(prominent, dtPreview) { DtRows() }

    @Test
    fun `a DT conversation outside the first inbox page has no known state`() {
        assertEquals(
            listOf(RowReadState.UNREAD, RowReadState.READ, RowReadState.UNKNOWN),
            conversations.map { it.rowReadState() },
        )
    }

    @Test
    fun `a DT row says its state once, in its description`() {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) { Column { DtRows() } }
        }

        val rows = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.config }

        assertEquals(
            listOf(
                listOf("Non lu : Conversation 1. Interlocuteurs multiples. reprise p.3"),
                listOf("Lu : Conversation 2. Interlocuteurs multiples"),
                listOf("État inconnu : Conversation #3. Interlocuteurs multiples. reprise p.2"),
            ),
            rows.map { it.getOrNull(SemanticsProperties.ContentDescription) },
        )
        assertTrue(rows.all { it.getOrNull(SemanticsProperties.StateDescription) == null })
    }

    private fun assertSameRows(text: ForumRowTextSettings, preview: FlagTabPreview, rows: @Composable () -> Unit) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalForumRowTextSettings provides text) {
                    Column {
                        Pane(LIST_TAG) { Column { rows() } }
                        Pane(PREVIEW_TAG) { FlagPreviewPane(preview, CategoryBandStyle.MINIMAL, funny = false) }
                    }
                }
            }
        }

        val list = compose.onNodeWithTag(LIST_TAG).captureToImage().asAndroidBitmap()
        val shown = compose.onNodeWithTag(PREVIEW_TAG).captureToImage().asAndroidBitmap()
        assertTrue("the preview and the list draw the same rows", list.sameAs(shown))
    }

    @Composable
    private fun Pane(tag: String, content: @Composable () -> Unit) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxWidth().height(400.dp).testTag(tag)) { content() }
        }
    }

    @Composable
    private fun FlagRows() = flagRows.forEach { row ->
        FlagItem(row.flag, flagRowMetadata(row), onClick = {}, markerStyle = row.markerStyle)
        FlagItemDivider()
    }

    @Composable
    private fun DtRows() = conversations.forEach { item ->
        when (item) {
            is DtListItem.InboxBacked -> DtConversationRow(item, onClick = {})
            is DtListItem.StorageOnly -> DtStorageOnlyRow(item, onClick = {})
        }
        FlagItemDivider()
    }

    private companion object {
        const val LIST_TAG = "list"
        const val PREVIEW_TAG = "preview"

        val bold = ForumRowTextSettings(unreadTitles = UnreadTitleWeight.BOLD)
        val prominent = ForumRowTextSettings(ForumRowTextStyle.PROMINENT_TITLES, UnreadTitleWeight.MEDIUM)

        private val flag = Flag(
            cat = 1,
            subcat = null,
            topicId = 1,
            title = "Sujet non lu",
            totalPages = 9,
            replyCount = 0,
            type = FlagType.FAVORITE,
            isFavorite = true,
            hasUnread = true,
            lastReadPage = 2,
            lastPostReadId = null,
            firstPostAuthor = "",
            lastReplyAuthor = "Kermine",
            lastReplyAt = "2026-05-01 17:07",
        )

        val flagRows = listOf(
            flag,
            flag.copy(topicId = 2, title = "Sujet lu", hasUnread = false),
            flag.copy(topicId = 3, title = "Favori déplacé", hasUnread = false, isPositionStale = true),
            flag.copy(topicId = 4, title = "Super sans drapeau", hasUnread = false, resolvedFromServer = false),
        ).map { it.toFlagRowUiModel(MarkerStyle.STRIPE) }

        val conversations = listOf(
            DtListItem.InboxBacked(conversation(1, hasUnread = true), resumePage = 3),
            DtListItem.InboxBacked(conversation(2, hasUnread = false), resumePage = null),
            DtListItem.StorageOnly(threadId = 3, resumePage = 2, numreponse = null),
        )

        val flagPreview = FlagTabPreview(FlagTab.Favorite, flags = FlagsContent.Flat(flagRows))
        val dtPreview = FlagTabPreview(FlagTab.Dt, dt = DtListUiState.Content(conversations))

        private fun conversation(id: Int, hasUnread: Boolean) = PrivateMessageSummary(
            threadId = id,
            correspondent = "Interlocuteurs multiples",
            subject = "Conversation $id",
            date = Instant.EPOCH,
            hasUnread = hasUnread,
            isMultiRecipient = true,
        )
    }
}

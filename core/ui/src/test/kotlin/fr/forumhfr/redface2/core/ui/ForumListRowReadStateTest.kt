package fr.forumhfr.redface2.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #1824 — three read states, checked on the laid-out text: captures cannot tell weight 500 from 600. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class ForumListRowReadStateTest {

    @get:Rule
    val compose = createComposeRule()

    private var onSurface = Color.Unspecified
    private var onSurfaceVariant = Color.Unspecified

    @Test
    fun `only the read row is faded, and nothing is bold`() {
        assertEquals(RowLook(READ_TITLE, FontWeight.Normal, READ_METADATA, FontWeight.Normal), look(RowReadState.READ))
    }

    @Test
    fun `an unread row keeps the plain colours without bold`() {
        assertEquals(RowLook(1f, FontWeight.Normal, 1f, FontWeight.Normal), look(RowReadState.UNREAD))
    }

    @Test
    fun `an unknown row is neither faded nor bold`() {
        assertEquals(RowLook(1f, FontWeight.Normal, 1f, FontWeight.Normal), look(RowReadState.UNKNOWN))
    }

    @Test
    fun `the bold option marks the unread row`() {
        val bold = RowLook(1f, FontWeight.SemiBold, 1f, FontWeight.Medium)
        assertEquals(bold, look(RowReadState.UNREAD, unreadBold = true))
    }

    @Test
    fun `the bold option fades nothing`() {
        val plain = RowLook(1f, FontWeight.Normal, 1f, FontWeight.Medium)
        assertEquals(plain, look(RowReadState.READ, unreadBold = true))
    }

    @Test
    fun `the row says it is unread`() = assertEquals("Non lu", spokenState(RowReadState.UNREAD))

    @Test
    fun `the row says it is read`() = assertEquals("Lu", spokenState(RowReadState.READ))

    @Test
    fun `the row stays silent on an unknown state`() = assertNull(spokenState(RowReadState.UNKNOWN))

    @Test
    fun `a row with its own description does not say the state twice`() =
        assertNull(spokenState(RowReadState.UNREAD, contentDescription = "Non lu : $TITLE"))

    @Test
    fun `a drapeau is read only when the server said so`() {
        assertEquals(RowReadState.UNREAD, flag.copy(hasUnread = true).rowReadState())
        assertEquals(RowReadState.UNREAD, flag.copy(hasUnread = true, isPositionStale = true).rowReadState())
        assertEquals(RowReadState.READ, flag.rowReadState())
        assertEquals(RowReadState.UNKNOWN, flag.copy(isPositionStale = true).rowReadState())
        assertEquals(RowReadState.UNKNOWN, flag.copy(resolvedFromServer = false).rowReadState())
    }

    private fun look(state: RowReadState, unreadBold: Boolean = false): RowLook {
        mount(state, unreadBold = unreadBold)
        val title = textStyle(TITLE)
        val metadata = textStyle(AUTHOR)
        assertEquals(onSurface, title.color.copy(alpha = 1f))
        assertEquals(onSurfaceVariant, metadata.color.copy(alpha = 1f))
        val date = textStyle(DATE)
        assertEquals("author and date share one look", metadata.color, date.color)
        assertEquals("author and date share one weight", metadata.fontWeight, date.fontWeight)
        return RowLook(title.color.rounded(), title.fontWeight, metadata.color.rounded(), metadata.fontWeight)
    }

    private fun spokenState(state: RowReadState, contentDescription: String? = null): String? {
        mount(state, contentDescription = contentDescription)
        return compose.onNode(hasClickAction()).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.StateDescription)
    }

    private fun mount(state: RowReadState, unreadBold: Boolean = false, contentDescription: String? = null) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                onSurface = MaterialTheme.colorScheme.onSurface
                onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                CompositionLocalProvider(LocalForumRowUnreadBold provides unreadBold) {
                    ForumListRow(
                        title = TITLE,
                        metadata = FlagMetadata(start = AUTHOR, end = DATE),
                        readState = state,
                        onClick = {},
                        contentDescription = contentDescription,
                    )
                }
            }
        }
    }

    private fun textStyle(text: String): TextStyle {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().layoutInput.style
    }

    /** Colours keep 8 bits per channel: compare the opacity at that precision. */
    private fun Color.rounded(): Float = Math.round(alpha * 100) / 100f

    private data class RowLook(
        val titleAlpha: Float,
        val titleWeight: FontWeight?,
        val metadataAlpha: Float,
        val metadataWeight: FontWeight?,
    )

    private companion object {
        const val TITLE = "Le topic des claviers"
        const val AUTHOR = "Kermine"
        const val DATE = "01-05-2026 à 17:07"
        const val READ_TITLE = 0.63f
        const val READ_METADATA = 0.80f

        val flag = Flag(
            cat = 1,
            subcat = null,
            topicId = 1,
            title = TITLE,
            totalPages = 1,
            replyCount = 0,
            type = FlagType.FAVORITE,
            hasUnread = false,
            lastReadPage = 1,
            lastPostReadId = null,
            firstPostAuthor = "",
            lastReplyAuthor = AUTHOR,
            lastReplyAt = "",
        )
    }
}

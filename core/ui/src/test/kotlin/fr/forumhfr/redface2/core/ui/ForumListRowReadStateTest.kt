package fr.forumhfr.redface2.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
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

    private var rowState by mutableStateOf(RowReadState.UNREAD)
    private var settings by mutableStateOf(ForumRowTextSettings())

    @Test
    fun `every style and weight preserves the expected look for each read state`() {
        mount()
        val standard = RowLook(1f, FontWeight.Normal, 1f, FontWeight.Normal)
        // Opacities for the light Rose palette, rounded to the same precision as the original rows.
        val prominent = RowLook(
            1f, FontWeight.Normal, 0.86f, FontWeight.Normal,
            Metrics(15.sp, 20.sp, 0.sp), Metrics(12.sp, 16.sp, 0.25.sp),
        )
        val redface1 = prominent.copy(metadataWeight = FontWeight.Light, metadata = Metrics(13.sp, 18.sp, 0.sp))

        assertWeights(ForumRowTextStyle.STANDARD, standard, READ_TITLE, READ_METADATA, FontWeight.Medium)
        assertWeights(ForumRowTextStyle.PROMINENT_TITLES, prominent, 0.62f, 0.76f, FontWeight.Normal)
        assertWeights(ForumRowTextStyle.REDFACE1, redface1, 0.62f, 0.76f, FontWeight.Light)
    }

    private fun assertWeights(
        style: ForumRowTextStyle,
        plain: RowLook,
        readTitle: Float,
        readMetadata: Float,
        boldMetadata: FontWeight,
    ) {
        val faded = plain.copy(titleAlpha = readTitle, metadataAlpha = readMetadata)
        val medium = plain.copy(titleWeight = FontWeight.Medium)
        val strong = plain.copy(metadataWeight = boldMetadata)
        val bold = strong.copy(titleWeight = FontWeight.SemiBold)

        assertRows(style, UnreadTitleWeight.NORMAL, unread = plain, read = faded, unknown = plain)
        assertRows(style, UnreadTitleWeight.MEDIUM, unread = medium, read = faded, unknown = plain)
        assertRows(style, UnreadTitleWeight.BOLD, unread = bold, read = strong, unknown = strong)
    }

    private fun assertRows(
        style: ForumRowTextStyle,
        weight: UnreadTitleWeight,
        unread: RowLook,
        read: RowLook,
        unknown: RowLook,
    ) {
        val rows = listOf(RowReadState.UNREAD to unread, RowReadState.READ to read, RowReadState.UNKNOWN to unknown)
        for ((state, expected) in rows) {
            compose.runOnIdle {
                settings = ForumRowTextSettings(style, weight)
                rowState = state
            }
            assertEquals("$style $weight $state", expected, look())
        }
    }

    @Test
    fun `small reading size scales both lines but keeps letter spacing`() = assertScale(FontScalePreference.S)

    @Test
    fun `large reading size scales both lines but keeps letter spacing`() = assertScale(FontScalePreference.L)

    private fun assertScale(scale: FontScalePreference) {
        mount(scale = scale)
        val title = Metrics((15 * scale.factor).sp, (20 * scale.factor).sp, 0.sp)
        val metadata = listOf(
            ForumRowTextStyle.PROMINENT_TITLES to Metrics((12 * scale.factor).sp, (16 * scale.factor).sp, 0.25.sp),
            ForumRowTextStyle.REDFACE1 to Metrics((13 * scale.factor).sp, (18 * scale.factor).sp, 0.sp),
        )
        for ((style, expected) in metadata) {
            compose.runOnIdle { settings = ForumRowTextSettings(textStyle = style) }
            val row = look()
            assertEquals("$style $scale title", title, row.title)
            assertEquals("$style $scale metadata", expected, row.metadata)
        }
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

    private fun look(): RowLook {
        val title = textStyle(TITLE)
        val metadata = textStyle(AUTHOR)
        assertEquals(onSurface, title.color.copy(alpha = 1f))
        assertEquals(onSurfaceVariant, metadata.color.copy(alpha = 1f))
        val date = textStyle(DATE)
        assertEquals("author and date share one look", metadata.color, date.color)
        assertEquals("author and date share one weight", metadata.fontWeight, date.fontWeight)
        assertEquals("author and date share one size and spacing", metadata.metrics(), date.metrics())
        return RowLook(
            title.color.rounded(), title.fontWeight, metadata.color.rounded(), metadata.fontWeight,
            title.metrics(), metadata.metrics(),
        )
    }

    private fun spokenState(state: RowReadState, contentDescription: String? = null): String? {
        rowState = state
        mount(contentDescription = contentDescription)
        return compose.onNode(hasClickAction()).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.StateDescription)
    }

    private fun mount(scale: FontScalePreference = FontScalePreference.M, contentDescription: String? = null) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, reading = ReadingDisplaySettings(fontScale = scale)) {
                onSurface = MaterialTheme.colorScheme.onSurface
                onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                CompositionLocalProvider(LocalForumRowTextSettings provides settings) {
                    ForumListRow(
                        title = TITLE,
                        metadata = FlagMetadata(start = AUTHOR, end = DATE),
                        readState = rowState,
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

    private fun TextStyle.metrics() = Metrics(fontSize, lineHeight, letterSpacing)

    private data class Metrics(val size: TextUnit, val lineHeight: TextUnit, val letterSpacing: TextUnit)

    private data class RowLook(
        val titleAlpha: Float,
        val titleWeight: FontWeight?,
        val metadataAlpha: Float,
        val metadataWeight: FontWeight?,
        val title: Metrics = Metrics(14.sp, 20.sp, 0.25.sp),
        val metadata: Metrics = Metrics(11.sp, 16.sp, 0.5.sp),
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

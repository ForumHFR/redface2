package fr.forumhfr.redface2.feature.flags

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.model.Flag
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.ui.FlagItem
import fr.forumhfr.redface2.core.ui.FlagMetadata
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the eye follows down the flags list: category names and titles, then dates and « +N » pills. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class FlagListAlignmentTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `above pastilles every category name lines up with the titles`() {
        mount(MarkerStyle.PASTILLE)

        assertStart(54.dp, title(MarkerStyle.PASTILLE))
        assertStart(54.dp, EMPTY)
        CategoryBandStyle.entries.forEach { assertStart(54.dp, it.name) }
    }

    @Test
    fun `above dots the names line up with the titles, except inside the chip`() {
        mount(MarkerStyle.DOT)

        assertStart(36.dp, title(MarkerStyle.DOT))
        assertStart(36.dp, EMPTY)
        FLUSH_STYLES.forEach { assertStart(36.dp, it.name) }
        assertStart(44.dp, CategoryBandStyle.BULLET.name)
    }

    @Test
    fun `above stripes the names leave room for the icon`() {
        mount(MarkerStyle.STRIPE)

        assertStart(28.dp, title(MarkerStyle.STRIPE))
        assertStart(28.dp, EMPTY)
        FLUSH_STYLES.forEach { assertStart(42.dp, it.name) }
        assertStart(44.dp, CategoryBandStyle.BULLET.name)
    }

    @Test
    fun `dates end on the right edge with or without a pill`() {
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                Column {
                    Row(MarkerStyle.STRIPE)
                    Row(MarkerStyle.PASTILLE, pagesLeft = 3)
                }
            }
        }

        val pill = compose.onNodeWithContentDescription("3 pages à lire", useUnmergedTree = true)
        // The description sits inside the pill, whose own side padding is 7 dp.
        assertClose(348.dp - 7.dp, pill.getUnclippedBoundsInRoot().right)
        assertClose(348.dp, bounds(date(MarkerStyle.STRIPE)).right)
        assertClose(348.dp, bounds(date(MarkerStyle.PASTILLE)).right)
    }

    /** The four header styles, a row and the line of an empty category, under one marker preference. */
    private fun mount(marker: MarkerStyle) = compose.setContent {
        RedfaceTheme(darkTheme = false) {
            CompositionLocalProvider(LocalFlagsMarkerStyle provides marker) {
                Column {
                    // MINIMAL and ACCENT write the name in capitals: so are these labels.
                    CategoryBandStyle.entries.forEach { style ->
                        CategoryHeaderBand(catId = 5, label = style.name, style = style, onClick = {})
                    }
                    Row(marker)
                    Text(EMPTY, Modifier.emptySectionPadding())
                }
            }
        }
    }

    @Composable
    private fun Row(marker: MarkerStyle, pagesLeft: Int = 0) = FlagItem(
        flag = flag.copy(title = title(marker), totalPages = 10 + pagesLeft),
        metadata = FlagMetadata(start = "Kermine", end = date(marker)),
        onClick = {},
        markerStyle = marker,
    )

    private fun title(marker: MarkerStyle) = "Sujet ${marker.name}"

    private fun date(marker: MarkerStyle) = "Date ${marker.name}"

    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertStart(expected: Dp, text: String) = assertClose(expected, bounds(text).left)

    /** One physical pixel is a third of a dp here. */
    private fun assertClose(expected: Dp, actual: Dp) = assertEquals(expected.value, actual.value, 0.4f)

    private companion object {
        const val EMPTY = "Aucun sujet"
        val FLUSH_STYLES = CategoryBandStyle.entries - CategoryBandStyle.BULLET

        val flag = Flag(
            cat = 5,
            subcat = null,
            topicId = 1,
            title = "",
            totalPages = 10,
            replyCount = 0,
            type = FlagType.CYAN,
            hasUnread = true,
            lastReadPage = 10,
            lastPostReadId = null,
            firstPostAuthor = "",
            lastReplyAuthor = "Kermine",
            lastReplyAt = "",
        )
    }
}

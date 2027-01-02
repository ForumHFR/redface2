package fr.forumhfr.redface2.feature.forum

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.TopicListPage
import fr.forumhfr.redface2.core.model.TopicSummary
import fr.forumhfr.redface2.core.ui.FlagMetadata
import fr.forumhfr.redface2.core.ui.ForumListRow
import fr.forumhfr.redface2.core.ui.ForumRowTextSettings
import fr.forumhfr.redface2.core.ui.LocalForumRowTextSettings
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.RowReadState
import fr.forumhfr.redface2.testing.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h900dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class ForumCategoryTextStyleTest {

    @get:Rule
    val compose = createComposeRule()

    private var settings by mutableStateOf(ForumRowTextSettings())
    private var highlighted by mutableStateOf(created.title)

    @Test
    fun `standard preserves the Forum title and bold restores both original lines`() {
        mount()
        // The original Forum used titleSmall (0.1 sp tracking) and labelSmall on the light Rose palette.
        val original = RowLook(
            TextLook(FontWeight.Normal, 14.sp, 20.sp, 0.1.sp, Color(0xFF231919)),
            TextLook(FontWeight.Medium, 11.sp, 16.sp, 0.5.sp, Color(0xFF534342)),
        )
        val plain = original.copy(metadata = original.metadata.copy(weight = FontWeight.Normal))
        val faded = plain.withColors(Color(0xFF231919).copy(alpha = 0.63f), Color(0xFF534342).copy(alpha = 0.80f))

        assertStandard(UnreadTitleWeight.NORMAL, faded, plain, plain)
        assertStandard(UnreadTitleWeight.MEDIUM, faded, plain.withTitleWeight(FontWeight.Medium), plain)
        assertStandard(UnreadTitleWeight.BOLD, original, original.withTitleWeight(FontWeight.SemiBold), original)
    }

    private fun assertStandard(weight: UnreadTitleWeight, read: RowLook, unread: RowLook, unknown: RowLook) {
        compose.runOnIdle { settings = ForumRowTextSettings(unreadTitles = weight) }
        assertRows(read, unread, unknown)
    }

    @Test
    fun `both other styles match the live Drapeaux row at every weight and read state`() {
        mount()
        for (style in listOf(ForumRowTextStyle.PROMINENT_TITLES, ForumRowTextStyle.REDFACE1)) {
            for (weight in UnreadTitleWeight.entries) {
                compose.runOnIdle { settings = ForumRowTextSettings(style, weight) }
                assertRows(flag(RowReadState.READ), flag(RowReadState.UNREAD), flag(RowReadState.UNKNOWN))
            }
        }
    }

    private fun assertRows(read: RowLook, unread: RowLook, unknown: RowLook) {
        assertEquals("$settings read", read, look(readTopic))
        assertEquals("$settings unread", unread, look(unreadTopic))
        assertEquals("$settings unknown", unknown, look(anonymous))
        assertEquals("$settings never opened", unread, look(neverOpened))
        val ink = Color(0xFF2C1515)
        assertEquals("$settings created", read.withColors(ink, ink.copy(alpha = 0.74f)), look(created))
    }

    @Test
    fun `adjustable dark rows keep bold and newly created topics unfaded`() {
        val tone = DarkSurfaceTone.Adjustable(34, tinted = true)
        mount(darkTheme = true, preferences = ThemeColorPreferences(darkSurfaceTone = tone))
        for (style in ForumRowTextStyle.entries) for (weight in UnreadTitleWeight.entries) {
            compose.runOnIdle { settings = ForumRowTextSettings(style, weight) }
            val read = look(readTopic)
            val unread = look(unreadTopic)
            assertEquals("$settings read", flag(RowReadState.READ).title.color, read.title.color)
            assertEquals("$settings unread", Color.White, unread.title.color)
            assertEquals("$settings unknown", unread.title.color, look(anonymous).title.color)
            if (weight == UnreadTitleWeight.BOLD) {
                assertEquals("$settings bold", unread.title.color, read.title.color)
                assertEquals("$settings bold date", unread.metadata.color, read.metadata.color)
            } else {
                assertNotEquals("$settings faded", unread.title.color, read.title.color)
            }
            val ink = Color(0xFFFFDAD9)
            assertEquals("$settings created", read.withColors(ink, ink.copy(alpha = 0.74f)), look(created))
        }
    }

    @Test
    fun `TalkBack keeps the flag and creation hint alongside the known read state`() {
        mount()
        assertEquals("Lu", announcement(readTopic))
        assertEquals("Non lu", announcement(unreadTopic))
        assertEquals("Non lu", announcement(neverOpened))
        assertNull(announcement(anonymous))
        assertEquals("$CREATED. Lu", announcement(created))
        val row = compose.onNodeWithText(readTopic.title).fetchSemanticsNode().config
        assertEquals(listOf("Drapeau mes sujets"), row[SemanticsProperties.ContentDescription])

        compose.runOnIdle { highlighted = anonymous.title }
        assertEquals(CREATED, announcement(anonymous))
        compose.runOnIdle {
            highlighted = unreadTopic.title
            settings = ForumRowTextSettings(ForumRowTextStyle.REDFACE1, UnreadTitleWeight.BOLD)
        }
        assertEquals("$CREATED. Non lu", announcement(unreadTopic))
        val ink = Color(0xFF2C1515)
        assertEquals(look(neverOpened).withColors(ink, ink.copy(alpha = 0.74f)), look(unreadTopic))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `default rows in the dark theme`() {
        mount(darkTheme = true)
        compose.onNodeWithTag(FORUM_CATEGORY_CONTENT_TAG)
            .captureRoboImage("src/test/screenshots/forum_category_text_style_default_dark.png")
    }

    private fun announcement(topic: TopicSummary) = compose.onNodeWithText(topic.title)
        .fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun look(topic: TopicSummary) = RowLook(
        text(topic.title),
        text("${topic.lastReplyAuthor} · 1 rép. · 1 p."),
    )

    private fun flag(state: RowReadState) = RowLook(text("Flag $state"), text("Author $state"))

    private fun text(label: String): TextLook {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val style = results.single().layoutInput.style
        return TextLook(style.fontWeight, style.fontSize, style.lineHeight, style.letterSpacing, style.color)
    }

    private data class TextLook(
        val weight: FontWeight?,
        val size: TextUnit,
        val lineHeight: TextUnit,
        val letterSpacing: TextUnit,
        val color: Color,
    )

    private data class RowLook(val title: TextLook, val metadata: TextLook) {
        fun withTitleWeight(weight: FontWeight) = copy(title = title.copy(weight = weight))

        fun withColors(titleColor: Color, metadataColor: Color) =
            RowLook(title.copy(color = titleColor), metadata.copy(color = metadataColor))
    }

    private fun mount(darkTheme: Boolean = false, preferences: ThemeColorPreferences? = null) {
        compose.setContent {
            RedfaceTheme(darkTheme = darkTheme, themeColorPreferences = preferences) {
                Column {
                    ReferenceRows()
                    ForumCategoryContent(
                        state = category.copy(rowTextSettings = settings),
                        highlightTitle = highlighted,
                        callbacks = ForumCategoryCallbacks(),
                    )
                }
            }
        }
    }

    @Composable
    private fun ReferenceRows() {
        // Keep this provider outside the category so a missing Forum binding fails the comparison.
        CompositionLocalProvider(LocalForumRowTextSettings provides settings) {
            RowReadState.entries.forEach { state ->
                ForumListRow(
                    title = "Flag $state",
                    metadata = FlagMetadata(start = "Author $state"),
                    readState = state,
                    onClick = {},
                )
            }
        }
    }

    private companion object {
        const val CREATED = "Sujet que vous venez de créer"

        val readTopic = topic(1, false)
        val unreadTopic = topic(2, true)
        val anonymous = topic(3, null)
        val created = topic(4, false)
        val neverOpened = topic(5, true).copy(lastReadPage = null, lastPostReadId = null, flagType = null)
        val topics = listOf(readTopic, unreadTopic, anonymous, created, neverOpened)
        val category = CategoryUiState(
            cat = 23,
            categoryName = "Technologies Mobiles",
            initialSubcat = null,
            selectedSubcat = null,
            page = 1,
            pageCount = 1,
            subcategories = SubcategoriesUiState.Content(emptyList()),
            topics = TopicsUiState.Content(TopicListPage(23, null, 1, 50, topics.size, topics)),
            searchQuery = "",
            menusCollapsed = true,
            layoutPreferencesReady = true,
            filteredTopics = topics,
            isRefreshing = false,
        )

        fun topic(id: Int, unread: Boolean?) = TopicSummary(
            cat = 23,
            subcat = null,
            topicId = id,
            title = "Sujet $id",
            author = "Auteur",
            lastReplyAuthor = "Membre $id",
            lastReplyAt = "2026-05-01 17:07",
            replyCount = 1,
            totalPages = 1,
            isSticky = false,
            isLocked = false,
            hasUnread = unread,
            lastReadPage = if (unread == null) null else 1,
            lastPostReadId = if (unread == null) null else 42L,
            flagType = if (unread == null) null else FlagType.CYAN,
        )
    }
}

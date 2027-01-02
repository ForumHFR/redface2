package fr.forumhfr.redface2.feature.flags

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The controls shared by the quick sheet of the Drapeaux screen and by its page in Réglages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class FlagsViewSettingsContentTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val taps = mutableListOf<String>()

    @Test
    fun `every control of the page reports its own change`() {
        showPage(values())
        listOf(
            "Non-lus uniquement" to "unreadOnly=true",
            "Regroupement différent par onglet" to "perTab=true",
            "Grouper par catégorie" to "group=false",
            "Masquer les catégories vides" to "hide=true",
            "Point" to "marker=DOT",
            "Contour du marqueur" to "border=true",
            "Titre sur une seule ligne" to "singleLine=true",
            "Bloc" to "band=SOFT",
            "Œil" to "plusLus=Eye",
            "Barre de chargement" to "loadingBar=false",
            "Bordure de l'avatar" to "avatar=true",
        ).forEach { (label, expected) ->
            taps.clear()
            compose.onNodeWithText(label).performScrollTo().performClick()
            assertEquals(label, listOf(expected), taps)
        }
        // « Pastille » names a marker shape first, then the symbol of the tab.
        taps.clear()
        compose.onAllNodesWithText("Pastille")[1].performScrollTo().performClick()
        assertEquals(listOf("glyph=Dot"), taps)
    }

    @Test
    fun `each text choice reports its value from a full radio row`() {
        showPage(values())
        // « Normal » names a text style first, then the weight of unread titles.
        compose.onAllNodesWithText("Normal").assertCountEquals(2).assertAll(isSelected())
        compose.onNodeWithText("Non-lus en gras").assertDoesNotExist()
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        listOf(
            "Titres en avant" to "style=PROMINENT_TITLES",
            "Comme Redface 1" to "style=REDFACE1",
            "Un peu plus gras" to "weight=MEDIUM",
            "Gras" to "weight=BOLD",
        ).forEach { (label, expected) ->
            taps.clear()
            compose.onNode(radio and hasText(label)).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
            assertEquals(label, listOf(expected), taps)
        }
        listOf("style=STANDARD", "weight=NORMAL").forEachIndexed { index, expected ->
            taps.clear()
            compose.onAllNodes(radio and hasText("Normal"))[index]
                .performScrollTo()
                .assertHeightIsAtLeast(48.dp)
                .performClick()
            assertEquals(listOf(expected), taps)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @OptIn(ExperimentalTestApi::class)
    fun `the preview responds to each setting without providers from the list`() {
        val defaults = FlagsViewSettings()
        val settings = mutableStateOf(defaults)
        show {
            FlagsViewSettingsPage(
                state = FlagsViewSettingsUiState(values(settings = settings.value)),
                actions = actions(),
                onTabChange = {},
                onBack = {},
            )
        }
        val preview = compose.onNodeWithContentDescription(PREVIEW)
        val original = preview.performScrollTo().captureToImage().asAndroidBitmap()
        listOf(
            "text style" to defaults.copy(textStyle = ForumRowTextStyle.PROMINENT_TITLES),
            "unread titles" to defaults.copy(unreadTitles = UnreadTitleWeight.BOLD),
            "marker shape" to defaults.copy(markerStyle = MarkerStyle.PASTILLE),
            "marker border" to defaults.copy(markerBorder = true),
            "single line" to defaults.copy(singleLineTitle = true),
        ).forEach { (name, changed) ->
            compose.runOnIdle { settings.value = changed }
            val image = preview.performScrollTo().captureToImage().asAndroidBitmap()
            assertFalse(name, original.sameAs(image))
        }
    }

    @Test
    fun `the preview has one description and no focus or actions`() {
        showPage(values())
        val preview = hasContentDescription(PREVIEW)
        val config = compose.onNode(preview).fetchSemanticsNode().config
        assertEquals(listOf(PREVIEW), config[SemanticsProperties.ContentDescription])
        assertTrue(config.isClearingSemantics)
        assertFalse(config.contains(SemanticsProperties.Text))
        compose.onAllNodes(hasAnyAncestor(preview)).assertCountEquals(0)
        val nodes = compose.onAllNodes(preview or hasAnyAncestor(preview), useUnmergedTree = true)
        nodes.fetchSemanticsNodes().forEach { node ->
            assertFalse(node.config.contains(SemanticsActions.OnClick))
            assertFalse(node.config.contains(SemanticsActions.OnLongClick))
            assertFalse(node.config.contains(SemanticsActions.RequestFocus))
            assertFalse(node.config.contains(SemanticsProperties.Focused))
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the full preview and last weight choice fit together after scrolling at 360 by 780 dp`() {
        showPage(values())
        val last = compose.onNodeWithText("Gras").performScrollTo()
        val preview = compose.onNodeWithContentDescription(PREVIEW)
        listOf(preview, last).forEach {
            val node = it.assertIsDisplayed().fetchSemanticsNode()
            assertEquals("partially clipped", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
        }
    }

    @Test
    fun `the page lets the user pick the tab to set`() {
        showPage(values(tab = FlagTab.Cyan))

        compose.onNodeWithText("Onglet à régler").assertExists()
        compose.onNodeWithText("Favoris").performClick()

        assertEquals(listOf("tab=Favorite"), taps)
    }

    @Test
    fun `the page goes back`() {
        showPage(values())

        compose.onNodeWithContentDescription("Retour").performClick()

        assertEquals(listOf("back"), taps)
    }

    @Test
    fun `the page shows no control before the stored values`() {
        showPage(null)

        compose.onNodeWithText("Grouper par catégorie").assertDoesNotExist()
    }

    @Test
    fun `a failed write is shown whatever the scroll position`() {
        showPage(values(), saveFailed = true)

        compose.onNodeWithText("Bordure de l'avatar").performScrollTo()

        compose.onNodeWithText("Impossible d'enregistrer ce réglage. Réessayez.").assertIsDisplayed()
    }

    @Test
    fun `the quick sheet follows the current tab and offers no choice of tab`() {
        show {
            FlagsViewSettingsContent(values(tab = FlagTab.Red, perTabOverride = true), actions())
        }

        compose.onNodeWithText("Onglet à régler").assertDoesNotExist()
        compose.onNodeWithText("Cache les sujets déjà lus de l'onglet « Lu ».").assertExists()
        compose.onNodeWithText("Les deux réglages suivants valent pour l'onglet « Lu ».").assertExists()
    }

    @Test
    fun `shared grouping names the tabs it reaches`() {
        show { FlagsViewSettingsContent(values = values(perTabOverride = false), actions = actions()) }

        compose.onNodeWithText("Les deux réglages suivants valent pour Mes sujets, Lu, Favoris et Super.")
            .assertExists()
    }

    @Test
    fun `Super has no unread filter and sets the common values`() {
        show {
            FlagsViewSettingsContent(values(tab = FlagTab.Super, perTabOverride = true), actions())
        }

        compose.onNodeWithText("Non-lus uniquement").assertIsNotEnabled()
        compose.onNodeWithText("Sans effet dans « Super ».").assertExists()
        compose.onNodeWithText(
            "Les deux réglages suivants valent pour « Super », et pour les autres onglets " +
                "tant que vous ne les y avez pas changés.",
        ).assertExists()
        compose.onNodeWithText("Cache les catégories sans sujet à afficher. « Super » les cache toujours.")
            .assertExists()
    }

    @Test
    fun `category settings are off in the flat list`() {
        show {
            FlagsViewSettingsContent(
                values = values(settings = FlagsViewSettings(groupByCategory = false)),
                actions = actions(),
            )
        }

        compose.onNodeWithText("Grouper par catégorie").assertIsOff().assertIsEnabled()
        compose.onNodeWithText("Masquer les catégories vides").assertIsNotEnabled()
        compose.onNodeWithText("Barre de chargement").assertIsOn()
    }

    @Test
    fun `settings search knows every label of the page`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        lateinit var terms: List<String>
        show { terms = flagsViewSettingsSearchTerms() }
        val labels = Regex("""R\.string\.(flags_view_settings_\w+)""").findAll(File(CONTENT_SOURCE).readText())
            .map { it.groupValues[1] }
            .filterNot { NOT_A_LABEL.containsMatchIn(it) || it in PREVIEW_STRINGS }
            .toSet()

        assertTrue("only ${labels.size} labels read", labels.size >= 36)
        val missing = labels.filterNot { name ->
            context.getString(context.resources.getIdentifier(name, "string", context.packageName)) in terms
        }
        assertEquals(emptyList<String>(), missing)
        assertTrue(terms.containsAll(listOf("Mes sujets", "Lu", "Favoris")))
        assertTrue(terms.containsAll(listOf("Non-lus en gras", "police", "taille", "forum", "aperçu")))
        assertTrue(
            terms.containsAll(listOf("masquer les catégories sans non-lu", "réglages différents par onglet")),
        )
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) { content() }
        }
        compose.waitForIdle()
    }

    private fun showPage(values: FlagsViewSettingsValues?, saveFailed: Boolean = false) = show {
        FlagsViewSettingsPage(
            state = FlagsViewSettingsUiState(values = values, saveFailed = saveFailed),
            actions = actions(),
            onTabChange = { taps += "tab=${it::class.simpleName}" },
            onBack = { taps += "back" },
        )
    }

    private fun values(
        tab: FlagTab = FlagTab.Cyan,
        settings: FlagsViewSettings = FlagsViewSettings(),
        perTabOverride: Boolean = false,
    ) = FlagsViewSettingsValues(tab, settings, perTabOverride, AvatarAppearance())

    private fun actions() = FlagsViewSettingsActions(
        onPerTabOverrideChange = { taps += "perTab=$it" },
        onGroupByCategoryChange = { taps += "group=$it" },
        onHideReadCategoriesChange = { taps += "hide=$it" },
        onUnreadOnlyChange = { taps += "unreadOnly=$it" },
        onMarkerStyleChange = { taps += "marker=$it" },
        onMarkerBorderChange = { taps += "border=$it" },
        onSingleLineTitleChange = { taps += "singleLine=$it" },
        onTextStyleChange = { taps += "style=$it" },
        onUnreadTitlesChange = { taps += "weight=$it" },
        onCategoryBandStyleChange = { taps += "band=$it" },
        onPlusLusIndicatorStyleChange = { taps += "plusLus=$it" },
        onGlyphStyleChange = { taps += "glyph=$it" },
        onShowLoadingBarChange = { taps += "loadingBar=$it" },
        onAvatarBorderChange = { taps += "avatar=$it" },
    )

    private companion object {
        const val PREVIEW = "Aperçu de la liste, un sujet non lu puis un sujet lu."
        val PREVIEW_STRINGS = setOf(
            "flags_view_settings_preview",
            "flags_view_settings_preview_unread_title",
            "flags_view_settings_preview_unread_author",
            "flags_view_settings_preview_unread_date",
            "flags_view_settings_preview_read_title",
            "flags_view_settings_preview_read_author",
            "flags_view_settings_preview_read_date",
        )

        const val CONTENT_SOURCE =
            "src/main/kotlin/fr/forumhfr/redface2/feature/flags/FlagsViewSettingsContent.kt"

        /** Help texts, and the title and button of the sheet itself. */
        val NOT_A_LABEL = Regex("_(description|unavailable|done|super)$|_scope_|settings_title$")
    }
}

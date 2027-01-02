package fr.forumhfr.redface2.feature.settings

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A sub-page is one opaque row for the search, so a control added there without its label in
 * `SettingsSearchLabels.kt` cannot be found. This test reads the labels from the page sources: adding
 * a control is enough to make it fail.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsSearchCoverageTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `every label shown on a sub-page leads to that page`() {
        val sections = catalogue(IN_SEASON)
        val missing = PAGES.flatMap { page ->
            val labels = page.labels()
            assertTrue("no label read from ${page.sources}", labels.isNotEmpty())
            labels.filterNot { page.rowId in idsFor(sections, text(it)) }
                .map { "$it (« ${text(it)} ») does not lead to ${page.rowId}" }
        }

        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun `the words people type lead to the right page`() {
        val sections = catalogue(IN_SEASON)
        mapOf(
            "noel" to "colors_nav",
            "pull" to "colors_nav",
            "en-tête des messages" to "colors_nav",
            "fond clair" to "colors_nav",
            "plein écran" to "display_nav",
            "barre du bas" to "display_nav",
            "délimiteur" to "display_nav",
            "interligne" to "display_nav",
            "serre" to "display_nav",
            "normal" to "display_nav",
            "aere" to "display_nav",
            "statistiques réseau" to "maintenance",
            "activer le proxy" to "proxy",
            "actualisation expérimentale des drapeaux" to "diagnostics",
            "requête unique" to "diagnostics",
            "socle" to "diagnostics",
            "reprise applicative" to "diagnostics",
            "messages par page" to "future_hfr_profile_settings",
            "classique" to "display_launcher_icon",
            "pseudo à masquer" to "ext_blacklist",
            "catégorie à l'ouverture" to "start_screen",
        ).forEach { (query, rowId) ->
            assertTrue("query=$query", rowId in idsFor(sections, query))
        }
    }

    @Test
    fun `a renamed setting is still found under its former name`() {
        val sections = catalogue(IN_SEASON)
        mapOf(
            "taille de police" to "display_nav",
            "afficher les libellés" to "display_nav",
            "posts en pleine largeur" to "full_width_posts",
            "ignorer le cache topic" to "maintenance",
            "masquer la barre en défilant" to "topic_topbar_auto_hide",
            "GET_CONTENT" to "image_picker_photo_get_content",
            "section DT" to "flags_show_dt_section",
        ).forEach { (query, rowId) ->
            assertTrue("query=$query", rowId in idsFor(sections, query))
        }
    }

    @Test
    fun `diagnostic leads to its own page only`() {
        val sections = catalogue(IN_SEASON)

        assertEquals(setOf("diagnostics"), idsFor(sections, "diagnostic"))
        assertEquals(setOf("diagnostics"), idsFor(sections, "diagnostics"))
    }

    @Test
    fun `the seasonal looks are only found in season`() {
        val sections = catalogue(IN_SEASON)
        SEASONAL_WORDS.forEach { assertTrue("query=$it", "colors_nav" in idsFor(sections, it)) }
    }

    @Test
    fun `the seasonal looks are not offered out of season`() {
        val sections = catalogue(OUT_OF_SEASON)
        SEASONAL_WORDS.forEach { assertEquals("query=$it", emptySet<String>(), idsFor(sections, it)) }
    }

    @Test
    @Config(sdk = [30])
    fun `system colours are not offered where Android has none`() {
        val sections = catalogue(IN_SEASON)
        listOf("couleurs du système", "Material You").forEach {
            assertFalse("query=$it", "colors_nav" in idsFor(sections, it))
        }
    }

    @Test
    fun `the component overlay is found on the dev channel`() {
        assertEquals(setOf("maintenance"), idsFor(catalogue(IN_SEASON, debugOverlayAvailable = true), "surligner"))
    }

    @Test
    fun `the component overlay is not offered on the other channels`() {
        assertEquals(emptySet<String>(), idsFor(catalogue(IN_SEASON), "surligner"))
    }

    @Test
    fun `the labels given by the flags module lead to their page`() {
        val sections = catalogue(IN_SEASON)

        assertTrue("flags_view_settings" in idsFor(sections, "titre d'une autre page"))
        assertTrue("flags_view_settings" in idsFor(sections, "affichage des drapeaux"))
    }

    private fun idsFor(sections: List<SettingsSearchableSection>, query: String): Set<String> =
        filterSettingsSections(sections, query).flatMap { it.items }.mapTo(mutableSetOf()) { it.id }

    private fun text(name: String): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        assertTrue("unknown string $name", id != 0)
        return context.getString(id)
    }

    private fun catalogue(
        today: LocalDate,
        debugOverlayAvailable: Boolean = false,
    ): List<SettingsSearchableSection> {
        lateinit var sections: List<SettingsCatalogueSection>
        composeTestRule.setContent {
            sections = buildSettingsCatalogue(
                state = SettingsState(showDtSection = true),
                onIntent = {},
                startScreenState = StartScreenSettingsState(),
                onStartScreenIntent = {},
                onOpenProxy = {},
                onOpenMaintenance = {},
                onOpenDisplay = {},
                onOpenImages = {},
                onOpenAccountAbout = {},
                onOpenBlacklist = {},
                debugOverlayAvailable = debugOverlayAvailable,
                flagsViewSearchTerms = listOf("Titre d'une autre page"),
                today = today,
            )
        }
        composeTestRule.waitForIdle()
        return sections.map { it.toSearchable() }
    }

    private class Page(val rowId: String, vararg val sources: String) {
        fun labels(): Set<String> = sources
            .flatMap { source -> STRING_REFERENCE.findAll(File(SOURCES, source).readText()).map { it.groupValues[1] } }
            .filterNot { name -> NOT_A_LABEL.containsMatchIn(name) || name in ELSEWHERE || name in HELP_TEXTS }
            .toSet()
    }

    private companion object {
        val IN_SEASON: LocalDate = LocalDate.of(2026, 12, 27)
        val OUT_OF_SEASON: LocalDate = LocalDate.of(2027, 1, 7)

        const val SOURCES = "src/main/kotlin/fr/forumhfr/redface2/feature/settings"
        val STRING_REFERENCE = Regex("""R\.string\.(\w+)""")

        val SEASONAL_WORDS = listOf("pull moche", "vert sapin", "nouvel an", "grandes occasions")

        /** Help texts, statuses, confirmations and demo contents: not the name of a control. */
        val NOT_A_LABEL = Regex(
            "_(description|hint|help|helper|scope|note|failed|failure|error|invalid|saved|save|" +
                "success|in_progress|active|value|unresolved)$|_confirm_|_preview_|_disabled_by_|_sign_in_required$",
        )

        /** Listed one by one: some `_intro` texts are the only title of their control. */
        val HELP_TEXTS = setOf(
            "settings_theme_intro",
            "settings_display_density_intro",
            "settings_img_width_intro_start",
            "settings_img_width_b",
            "settings_display_post_image_corners_intro",
            "settings_display_smiley_decoration_intro",
            "settings_upload_provider_intro",
            "settings_image_insert_intro",
            "settings_clear_topic_cache_intro",
            "settings_clear_image_cache_intro",
            "settings_proxy_intro",
            "settings_start_screen_intro",
            "settings_blacklist_intro",
            "settings_blacklist_empty",
            // Buttons whose word alone names nothing.
            "settings_blacklist_add_button",
            "settings_blacklist_remove_button",
            "settings_display_launcher_icon_apply",
            "settings_display_launcher_icon_current",
        )

        /** Shown on the page, but the search already gives them a row of their own, or must not list them. */
        val ELSEWHERE = setOf(
            "settings_display_launcher_icon_title",
            "settings_nav_colors",
            "settings_about_diagnostics",
            "sanctions_title",
            "settings_future_hfr_profile_settings",
            "settings_future_hfr_profile",
            // Tab names: « Messages » must not bring up the start screen.
            "settings_start_screen_flags",
            "settings_start_screen_forum",
            "settings_start_screen_messages",
            // Dev channel only, see the two tests above.
            "settings_debug_bounds_overlay_title",
        )

        val PAGES = listOf(
            Page("display_nav", "SettingsDisplayScreen.kt", "PostActionsSettings.kt"),
            Page("colors_nav", "SettingsColorsScreen.kt"),
            Page("display_launcher_icon", "SettingsAppIconScreen.kt"),
            Page("ext_blacklist", "SettingsBlacklistScreen.kt"),
            Page("images_nav", "SettingsImagesScreen.kt"),
            Page("maintenance", "SettingsMaintenanceScreen.kt"),
            Page("proxy", "SettingsProxyScreen.kt"),
            Page("account_nav", "SettingsAccountAboutScreen.kt"),
            Page("start_screen", "StartScreenPreferencesCard.kt"),
        )
    }
}

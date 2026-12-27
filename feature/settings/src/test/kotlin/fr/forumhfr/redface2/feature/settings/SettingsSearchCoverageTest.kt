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
            "statistiques réseau" to "maintenance",
            "activer le proxy" to "proxy",
            "requête unique" to "account_nav",
            "catégorie à l'ouverture" to "start_screen",
        ).forEach { (query, rowId) ->
            assertTrue("query=$query", rowId in idsFor(sections, query))
        }
    }

    @Test
    fun `the Christmas look is only found in season`() {
        assertTrue(idsFor(catalogue(IN_SEASON), "pull moche").isNotEmpty())
    }

    @Test
    fun `the Christmas look is not offered out of season`() {
        assertTrue(idsFor(catalogue(OUT_OF_SEASON), "pull moche").isEmpty())
    }

    @Test
    @Config(sdk = [30])
    fun `system colours are not offered where Android has none`() {
        assertFalse("colors_nav" in idsFor(catalogue(IN_SEASON), "couleurs du système"))
    }

    private fun idsFor(sections: List<SettingsSearchableSection>, query: String): Set<String> =
        filterSettingsSections(sections, query).flatMap { it.items }.mapTo(mutableSetOf()) { it.id }

    private fun text(name: String): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        assertTrue("unknown string $name", id != 0)
        return context.getString(id)
    }

    private fun catalogue(today: LocalDate): List<SettingsSearchableSection> {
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
                today = today,
            )
        }
        composeTestRule.waitForIdle()
        return sections.map { it.toSearchable() }
    }

    private class Page(val rowId: String, vararg val sources: String) {
        fun labels(): Set<String> = sources
            .flatMap { source -> STRING_REFERENCE.findAll(File(SOURCES, source).readText()).map { it.groupValues[1] } }
            .filterNot { name -> NOT_A_LABEL.containsMatchIn(name) || name in ELSEWHERE }
            .toSet()
    }

    private companion object {
        val IN_SEASON: LocalDate = LocalDate.of(2026, 12, 27)
        val OUT_OF_SEASON: LocalDate = LocalDate.of(2027, 1, 7)

        const val SOURCES = "src/main/kotlin/fr/forumhfr/redface2/feature/settings"
        val STRING_REFERENCE = Regex("""R\.string\.(\w+)""")

        /** Help texts, statuses, confirmations and demo contents: not the name of a control. */
        val NOT_A_LABEL = Regex(
            "_(intro|intro_start|width_b|description|hint|helper|scope|note|failed|failure|error|invalid|saved|save|" +
                "success|in_progress|active|value|unresolved)$|_confirm_|_preview_|_disabled_by_|_sign_in_required$",
        )

        /** Shown on the page, but the search already gives them a row of their own, or must not list them. */
        val ELSEWHERE = setOf(
            "settings_display_launcher_icon_title",
            "settings_nav_colors",
            "sanctions_title",
            "settings_future_hfr_profile_settings",
            "settings_future_hfr_profile",
            // Tab names: « Messages » must not bring up the start screen.
            "settings_start_screen_flags",
            "settings_start_screen_forum",
            "settings_start_screen_messages",
            // Dev channel only.
            "settings_debug_bounds_overlay_title",
        )

        val PAGES = listOf(
            Page("display_nav", "SettingsDisplayScreen.kt", "PostActionsSettings.kt"),
            Page("colors_nav", "SettingsColorsScreen.kt"),
            Page("images_nav", "SettingsImagesScreen.kt"),
            Page("maintenance", "SettingsMaintenanceScreen.kt"),
            Page("proxy", "SettingsProxyScreen.kt"),
            Page("account_nav", "SettingsAccountAboutScreen.kt"),
            Page("start_screen", "StartScreenPreferencesCard.kt"),
        )
    }
}

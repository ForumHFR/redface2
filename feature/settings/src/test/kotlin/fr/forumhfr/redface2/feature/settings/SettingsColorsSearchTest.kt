package fr.forumhfr.redface2.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #595 — colour keywords open the colours page itself, post action keywords open Affichage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsColorsSearchTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `colour keywords find the colours row through the real catalogue`() {
        val searchable = buildCatalogue().map { it.toSearchable() }
        val queries = listOf(
            "couleurs", "accent", "hexa", "Material You", "AMOLED", "fond", "blanc", "gris",
            "noir", "OLED", "teinte", "contraste", "Gris foncé", "Clarté du fond sombre",
            "Teinter avec l'accent", "Revenir au fond d'origine", "Plus gris",
        )

        queries.forEach { query ->
            val resultIds = filterSettingsSections(searchable, query)
                .flatMap { it.items }
                .map { it.id }

            assertTrue("query=$query", "colors_nav" in resultIds)
        }
    }

    @Test
    fun `post action labels choices and synonyms find Affichage`() {
        val searchable = buildCatalogue().map { it.toSearchable() }
        val queries = listOf(
            "emplacement des boutons",
            "style des boutons",
            "boutons",
            "actions",
            "les deux",
            "icones",
            "citer",
        )

        queries.forEach { query ->
            val results = filterSettingsSections(searchable, query).flatMap { it.items }
            assertTrue("query=$query", results.any { it.id == "display_nav" })
        }
    }

    private fun buildCatalogue(): List<SettingsCatalogueSection> {
        lateinit var sections: List<SettingsCatalogueSection>
        composeTestRule.setContent { sections = testCatalogue() }
        composeTestRule.waitForIdle()
        return sections
    }

    @Composable
    private fun testCatalogue(): List<SettingsCatalogueSection> = buildSettingsCatalogue(
        state = SettingsState(),
        onIntent = {},
        startScreenState = StartScreenSettingsState(),
        onStartScreenIntent = {},
        onOpenProxy = {},
        onOpenMaintenance = {},
        onOpenDisplay = {},
        onOpenImages = {},
        onOpenAccountAbout = {},
        onOpenBlacklist = {},
    )
}

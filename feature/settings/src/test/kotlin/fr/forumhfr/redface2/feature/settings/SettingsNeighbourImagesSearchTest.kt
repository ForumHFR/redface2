package fr.forumhfr.redface2.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsNeighbourImagesSearchTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `each neighbour image choice finds Display independently of the hint`() {
        lateinit var catalogue: List<SettingsSearchableSection>
        compose.setContent {
            catalogue = buildSettingsCatalogue(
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
            ).map { it.toSearchable() }
        }
        compose.waitForIdle()
        val display = catalogue.flatMap { it.items }.single { it.id == "display_nav" }
        for (choice in listOf("Jamais", "Wi-Fi seulement", "Toujours")) {
            assertTrue(choice, choice in display.keywords)
            assertTrue(choice, filterSettingsSections(catalogue, choice).any { display in it.items })
        }
    }
}

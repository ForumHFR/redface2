package fr.forumhfr.redface2.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.core.ui.post.spoilerContainerColor
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** #595 — interactive contract of Settings > Affichage > Couleurs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xxhdpi")
class SettingsColorsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val persisted = mutableListOf<ThemeColorPreferences>()

    @Test
    fun `display sub-page opens the colours sub-page`() {
        var opened = 0
        val viewModel = mockk<SettingsViewModel> {
            every { state } returns MutableStateFlow(SettingsState())
            every { submit(any()) } returns Unit
        }

        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                SettingsDisplayScreen(onBack = {}, onOpenColors = { opened++ }, viewModel = viewModel)
            }
        }

        composeTestRule.onNodeWithText("Couleurs").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `preset tap dispatches and applies the selected accent`() {
        mountWithReducer()

        composeTestRule.onNodeWithText("Bleu").performScrollTo().performClick()

        assertEquals(
            ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE)),
            persisted.last(),
        )
    }

    @Test
    fun `theme mode group is shown and selecting dark emits ThemeModeChanged`() {
        val intents = mutableListOf<SettingsIntent>()

        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                SettingsColorsContent(
                    state = SettingsState(themeMode = ThemeMode.SYSTEM),
                    callbacks = SettingsColorsCallbacks(
                        onBack = {},
                        onIntent = { intents += it },
                    ),
                    environment = SettingsColorsEnvironment(
                        effectiveDark = false,
                        systemColorsAvailable = true,
                    ),
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Thème").assertExists()
        composeTestRule.onNodeWithText("Clair").assertExists()
        composeTestRule.onNodeWithText("Système").assertExists()
        composeTestRule.onNodeWithText("Sombre").performScrollTo().performClick()

        assertEquals(listOf(SettingsIntent.ThemeModeChanged(ThemeMode.DARK)), intents)
    }

    @Test
    fun `the seasonal looks are offered in season and emit their opt-in`() {
        val intents = mutableListOf<SettingsIntent>()
        mountForSeason(today = LocalDate.of(2026, 12, 22), intents = intents)

        composeTestRule.onNodeWithContentDescription(SEASONAL_TITLE).performScrollTo().performClick()

        assertEquals(listOf(SettingsIntent.SeasonalLooksChanged(true)), intents)
    }

    @Test
    fun `on December 24th the untouched looks show as on and can be switched off`() =
        assertUntouchedShowsAsOn(LocalDate.of(2026, 12, 24))

    @Test
    fun `at New Year the untouched looks show as on and can be switched off`() {
        assertUntouchedShowsAsOn(LocalDate.of(2026, 12, 31))
    }

    private fun assertUntouchedShowsAsOn(today: LocalDate) {
        val intents = mutableListOf<SettingsIntent>()
        mountForSeason(today = today, intents = intents)

        composeTestRule.onNodeWithContentDescription(SEASONAL_TITLE).performScrollTo().performClick()

        assertEquals(listOf(SettingsIntent.SeasonalLooksChanged(false)), intents)
    }

    @Test
    fun `the seasonal looks are not offered out of season`() {
        mountForSeason(today = LocalDate.of(2026, 12, 20), intents = mutableListOf())

        composeTestRule.onNodeWithContentDescription(SEASONAL_TITLE).assertDoesNotExist()
    }

    private fun mountForSeason(today: LocalDate, intents: MutableList<SettingsIntent>) {
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                SettingsColorsContent(
                    state = SettingsState(),
                    callbacks = SettingsColorsCallbacks(onBack = {}, onIntent = { intents += it }),
                    environment = SettingsColorsEnvironment(
                        effectiveDark = false,
                        systemColorsAvailable = true,
                        today = today,
                    ),
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `post header emphasis group is shown and selecting vivid emits PostHeaderEmphasisChanged`() {
        val intents = mutableListOf<SettingsIntent>()

        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                SettingsColorsContent(
                    state = SettingsState(),
                    callbacks = SettingsColorsCallbacks(
                        onBack = {},
                        onIntent = { intents += it },
                    ),
                    environment = SettingsColorsEnvironment(
                        effectiveDark = false,
                        systemColorsAvailable = true,
                    ),
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("En-tête des messages").assertExists()
        composeTestRule.onNodeWithText("Discret").assertExists()
        composeTestRule.onNodeWithText("Vif").performScrollTo().performClick()

        assertEquals(listOf(SettingsIntent.PostHeaderEmphasisChanged(PostHeaderEmphasis.VIVID)), intents)
    }

    @Test
    fun `post action settings are absent from Colours`() {
        mountWithReducer()

        val context = RuntimeEnvironment.getApplication()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_post_actions_placement)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_post_actions_format)).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Citer depuis l’en-tête du message").assertDoesNotExist()
    }

    @Test
    fun `invalid custom hex shows the French error without persisting`() {
        mountWithReducer()

        val field = hexField()
        field.performScrollTo()
        field.performTextClearance()
        field.performTextInput("#12GG00")
        field.performImeAction()

        composeTestRule.onNodeWithText("Saisissez une couleur hexa sur 6 caractères, par exemple #A62C2C.")
            .assertExists()
        assertEquals(emptyList<ThemeColorPreferences>(), persisted)
    }

    @Test
    fun `preset custom field is empty with seed placeholder and Done does not persist`() {
        mountWithReducer()

        hexField().performScrollTo().performImeAction()

        assertEquals(emptyList<ThemeColorPreferences>(), persisted)
        // M3 shows the placeholder of a labelled field only while it is focused.
        hexField().requestFocus()
        composeTestRule.onNodeWithText("#A62C2C").assertExists()
    }

    @Test
    fun `preset tap clears custom text and updates the seed placeholder`() {
        mountWithReducer(
            initial = SettingsState(
                themeColorPreferences = ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF)),
                customAccentHexInput = "#12ABEF",
                customAccentHexSyncedInput = "#12ABEF",
            ),
        )

        composeTestRule.onNodeWithText("Bleu").performScrollTo().performClick()

        assertEquals(
            ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE)),
            persisted.last(),
        )
        composeTestRule.onNodeWithText("#12ABEF").assertDoesNotExist()
        // M3 shows the placeholder of a labelled field only while it is focused.
        hexField().requestFocus()
        composeTestRule.onNodeWithText("#1976D2").assertExists()
    }

    @Test
    fun `custom hex swatch follows the typed text`() {
        mountWithReducer()

        hexField().performScrollTo().performTextInput("12abef")

        composeTestRule.onNodeWithTag(SETTINGS_COLORS_CUSTOM_HEX_SWATCH_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SettingsColorsCustomHexSwatchRgbKey, 0x12ABEF))
        assertEquals(emptyList<ThemeColorPreferences>(), persisted)
    }

    @Test
    fun `preview post uses the reading-card container token`() {
        mountWithReducer()

        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_POST_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SettingsColorPreviewPostContainerColorKey, Color.White))
    }

    @Test
    fun `preview reading tokens follow Rouge RF1 dark reading surfaces`() {
        val expected = mountPreviewForTokenAssertions(
            preferences = ThemeColorPreferences(
                accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1),
            ),
            darkTheme = true,
        )

        assertPreviewReadingTokens(expected)
    }

    @Test
    fun `preview reading tokens follow Rouge RF1 light reading surfaces`() {
        val expected = mountPreviewForTokenAssertions(
            preferences = ThemeColorPreferences(
                accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1),
            ),
            darkTheme = false,
        )

        assertPreviewReadingTokens(expected)
    }

    @Test
    fun `preview header follows vivid post header emphasis`() {
        val expected = mountPreviewForTokenAssertions(
            preferences = ThemeColorPreferences(postHeaderEmphasis = PostHeaderEmphasis.VIVID),
            darkTheme = false,
        )

        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_HEADER_TAG, useUnmergedTree = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewHeaderContainerColorKey,
                    expected.headerContainer,
                ),
            )
    }

    @Test
    fun `adjustable preview uses the same raised reading surfaces as the renderer`() {
        val expected = mountPreviewForTokenAssertions(
            preferences = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(18, tinted = true)),
            darkTheme = true,
        )
        assertEquals(expected.surfaceBright, expected.spoilerContainer)
        assertPreviewReadingTokens(expected)
    }

    @Test
    fun `preview spoiler uses the AMOLED bright surface branch`() {
        val expected = mountPreviewForTokenAssertions(
            preferences = ThemeColorPreferences(
                accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1),
                darkSurfaceTone = DarkSurfaceTone.AMOLED,
            ),
            darkTheme = true,
        )

        assertEquals(expected.surfaceBright, expected.spoilerContainer)
        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_SPOILER_TAG, useUnmergedTree = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewSpoilerContainerColorKey,
                    expected.spoilerContainer,
                ),
            )
    }

    @Test
    fun `valid custom hex normalizes and persists the custom accent`() {
        mountWithReducer()

        val field = hexField()
        field.performScrollTo()
        field.performTextClearance()
        field.performTextInput("12abef")
        field.performImeAction()

        assertEquals(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF)),
            persisted.last(),
        )
        composeTestRule.onNodeWithText("#12ABEF").assertExists()
    }

    @Test
    fun `system colours are visible on Android 12 and keep accent controls disabled when active`() {
        mountScreen(
            SettingsState(
                themeColorPreferences = ThemeColorPreferences(dynamicColorEnabled = true),
            ),
        )

        composeTestRule.onNodeWithText("Couleurs du système").assertExists()
        composeTestRule.onNodeWithText("Bleu").performScrollTo().assertIsNotEnabled()
    }

    @Test
    @Config(sdk = [30], qualifiers = "w360dp-h900dp-xxhdpi")
    fun `system colours are hidden before Android 12`() {
        mountScreen()

        composeTestRule.onNodeWithText("Couleurs du système").assertDoesNotExist()
    }

    @Test
    fun `surface tone groups persist light and dark choices separately`() {
        mountWithReducer()

        composeTestRule.onNodeWithText("Blanc").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Noir").performScrollTo().performClick()

        assertEquals(
            ThemeColorPreferences(
                lightSurfaceTone = LightSurfaceTone.WHITE,
                darkSurfaceTone = DarkSurfaceTone.Adjustable(0, true),
            ),
            persisted.last(),
        )
    }

    private fun mountScreen(state: SettingsState = SettingsState()) {
        val viewModel = mockk<SettingsViewModel> {
            every { this@mockk.state } returns MutableStateFlow(state)
            every { submit(any()) } returns Unit
        }
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                SettingsColorsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun mountWithReducer(
        initial: SettingsState = SettingsState(),
        environment: SettingsColorsEnvironment = SettingsColorsEnvironment(
            effectiveDark = false,
            systemColorsAvailable = true,
        ),
    ) {
        persisted.clear()
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = false, dynamicColor = false) {
                StatefulColorsContent(initial = initial, environment = environment)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun mountPreviewForTokenAssertions(
        preferences: ThemeColorPreferences,
        darkTheme: Boolean,
    ): PreviewExpectedColors {
        var expected: PreviewExpectedColors? = null
        composeTestRule.setContent {
            RedfaceTheme(darkTheme = darkTheme, themeColorPreferences = preferences) {
                expected = previewExpectedColors(preferences.postHeaderEmphasis)
            }
            SettingsColorPreview(preferences = preferences, darkTheme = darkTheme)
        }
        composeTestRule.waitForIdle()
        return checkNotNull(expected)
    }

    private fun assertPreviewReadingTokens(expected: PreviewExpectedColors) {
        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_HEADER_TAG, useUnmergedTree = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewHeaderContainerColorKey,
                    expected.headerContainer,
                ),
            )
        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_QUOTE_TAG, useUnmergedTree = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewQuoteContainerColorKey,
                    expected.quoteContainer,
                ),
            )
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewQuoteAccentColorKey,
                    expected.quoteAccent,
                ),
            )
        composeTestRule.onNodeWithTag(SETTINGS_COLOR_PREVIEW_SPOILER_TAG, useUnmergedTree = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SettingsColorPreviewSpoilerContainerColorKey,
                    expected.spoilerContainer,
                ),
            )
    }

    @Composable
    private fun StatefulColorsContent(
        initial: SettingsState,
        environment: SettingsColorsEnvironment,
    ) {
        var state by remember { mutableStateOf(initial) }
        SettingsColorsContent(
            state = state,
            callbacks = SettingsColorsCallbacks(
                onBack = {},
                onIntent = { intent ->
                    state = state.reduceForTest(intent) { persisted += it }
                },
            ),
            environment = environment,
        )
    }

    private fun hexField() =
        composeTestRule.onNodeWithContentDescription(SETTINGS_COLORS_CUSTOM_HEX_FIELD_TAG)

    private fun SettingsState.reduceForTest(
        intent: SettingsIntent,
        onPersist: (ThemeColorPreferences) -> Unit,
    ): SettingsState = when (intent) {
        is SettingsIntent.ThemeAccentPresetChanged -> persistForTest(
            themeColorPreferences.copy(accent = ThemeAccent.Preset(intent.preset)),
            onPersist,
        )
        is SettingsIntent.CustomAccentHexChanged -> copy(
            customAccentHexInput = intent.text,
            customAccentHexError = false,
        )
        SettingsIntent.CustomAccentHexCommitted -> commitCustomHexForTest(onPersist)
        is SettingsIntent.PostHeaderEmphasisChanged -> persistForTest(
            themeColorPreferences.copy(postHeaderEmphasis = intent.emphasis),
            onPersist,
        )
        is SettingsIntent.LightSurfaceToneChanged -> persistForTest(
            themeColorPreferences.copy(lightSurfaceTone = intent.tone),
            onPersist,
        )
        is SettingsIntent.DarkSurfaceToneChanged -> persistForTest(
            themeColorPreferences.copy(darkSurfaceTone = intent.tone),
            onPersist,
        )
        is SettingsIntent.DarkSurfaceEdited -> persistForTest(
            themeColorPreferences.copy(darkSurfaceTone = intent.applyTo(themeColorPreferences.darkSurfaceTone)),
            onPersist,
        )
        is SettingsIntent.DynamicColorEnabledChanged -> persistForTest(
            themeColorPreferences.copy(dynamicColorEnabled = intent.enabled),
            onPersist,
        )
        else -> this
    }

    private fun SettingsState.commitCustomHexForTest(
        onPersist: (ThemeColorPreferences) -> Unit,
    ): SettingsState {
        if (customAccentHexInput == customAccentHexSyncedInput) return this
        val rgb = parseThemeAccentHexOrNull(customAccentHexInput)
        return when {
            rgb == null -> copy(customAccentHexError = true)
            rgb == themeColorPreferences.accent.effectiveRgbForTest() -> {
                val syncedInput = themeColorPreferences.customAccentSyncedInputForTest()
                copy(
                    customAccentHexInput = syncedInput,
                    customAccentHexSyncedInput = syncedInput,
                    customAccentHexError = false,
                )
            }
            else -> persistForTest(
                themeColorPreferences.copy(accent = ThemeAccent.Custom(rgb = rgb)),
                onPersist,
            )
        }
    }

    private fun SettingsState.persistForTest(
        preferences: ThemeColorPreferences,
        onPersist: (ThemeColorPreferences) -> Unit,
    ): SettingsState {
        if (preferences == themeColorPreferences) return this
        onPersist(preferences)
        val accentChanged = preferences.accent != themeColorPreferences.accent
        val syncedInput = preferences.customAccentSyncedInputForTest()
        return copy(
            themeColorPreferences = preferences,
            customAccentHexInput = if (accentChanged) syncedInput else customAccentHexInput,
            customAccentHexSyncedInput = if (accentChanged) syncedInput else customAccentHexSyncedInput,
            customAccentHexError = false,
            themeColorsError = false,
        )
    }

    private fun ThemeColorPreferences.customAccentSyncedInputForTest(): String =
        when (val accent = accent) {
            is ThemeAccent.Custom -> accent.rgb.toThemeAccentHex()
            is ThemeAccent.Preset -> ""
        }

    private fun ThemeAccent.effectiveRgbForTest(): Int = when (this) {
        is ThemeAccent.Custom -> rgb
        is ThemeAccent.Preset -> preset.seedRgb
    }

    private data class PreviewExpectedColors(
        val headerContainer: Color,
        val quoteContainer: Color,
        val quoteAccent: Color,
        val spoilerContainer: Color,
        val surfaceBright: Color,
    )

    // Reads MaterialTheme in place: the Konsist rule keeps the material3 ColorScheme type in core ui.
    @Composable
    private fun previewExpectedColors(postHeaderEmphasis: PostHeaderEmphasis): PreviewExpectedColors {
        val scheme = MaterialTheme.colorScheme
        val headerColors = postHeaderColors(postHeaderEmphasis)
        return PreviewExpectedColors(
            headerContainer = headerColors.containerColor,
            quoteContainer = scheme.surfaceContainerHighest,
            quoteAccent = scheme.primary,
            spoilerContainer = spoilerContainerColor(),
            surfaceBright = scheme.surfaceBright,
        )
    }

    private companion object {
        const val SEASONAL_TITLE = "Thèmes des grandes occasions"
    }
}

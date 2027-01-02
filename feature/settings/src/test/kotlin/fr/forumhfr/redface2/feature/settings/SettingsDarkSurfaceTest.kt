package fr.forumhfr.redface2.feature.settings

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The preview only unpins at large font sizes if the text has its real height.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xxhdpi")
class SettingsDarkSurfaceTest {
    @get:Rule
    val compose = createComposeRule()

    private val intents = mutableListOf<SettingsIntent>()
    private var state by mutableStateOf(SettingsState())
    private lateinit var hostView: View

    @Test
    fun `opening the original Rose surface shows its real colour and starts at its luminance`() {
        mount()
        black().assertIsNotSelected()
        compose.onNodeWithText("Gris foncé").assertIsNotSelected()
        darkRf1().assertIsNotSelected()
        reset().assertIsNotEnabled()
        tint().assertIsOn()
        assertLevel(19, "#1A1111")
        field().performScrollTo().requestFocus().performImeAction()
        assertTrue(intents.isEmpty())

        tint().performScrollTo().performClick()
        assertTone(Adjustable(19, false))
        assertLevel(19, "#131313")
        reset().performScrollTo().performClick()
        assertTone(DarkSurfaceTone.MaterialTinted)
        assertLevel(19, "#1A1111")
        reset().assertIsNotEnabled()
    }

    @Test
    fun `legacy AMOLED stays unchanged until touched and shortcuts keep the chosen tint even at zero`() {
        mount(DarkSurfaceTone.Amoled)
        black().assertIsSelected()
        tint().assertIsOff()
        assertLevel(0, "#000000")
        minus().assertIsNotEnabled()
        assertTrue(intents.isEmpty())

        black().performScrollTo().performClick()
        assertTone(Adjustable(0, false))
        compose.onNodeWithText("Gris foncé").performScrollTo().performClick().assertIsSelected()
        assertTone(Adjustable(18, false))
        assertLevel(18, "#121212")
        darkRf1().performScrollTo().performClick().assertIsSelected()
        assertTone(Adjustable(34, false))
        assertLevel(34, "#222222")
        plus().assertIsNotEnabled()
        tint().performScrollTo().performClick()
        assertTone(Adjustable(34, true))
        assertLevel(34, "#272021")
        black().performScrollTo().performClick().assertIsSelected()
        assertTone(Adjustable(0, true))
        tint().assertIsOn()
    }

    @Test
    fun `step buttons stay operable during a write and dispatch every tap`() {
        mount(Adjustable(18, false), pending = true)
        plus().performScrollTo().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        repeat(3) { plus().performClick() }
        minus().assertIsEnabled().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        val edits = intents.map { it as SettingsIntent.DarkSurfaceEdited }
        assertEquals(listOf(1, 1, 1, -1), edits.map { it.delta })
        assertTrue("A tap right after a reset starts from the original Rose", edits.all { it.materialLevel == 19 })
        assertTone(Adjustable(20, false))
    }

    @Test
    fun `drag previews before release then persists once and follows a rejected write`() {
        mount(Adjustable(0, false))
        // Material 3 gives its own handle 44 dp.
        val slider = slider().performScrollTo().assertHeightIsAtLeast(44.dp)
        slider.performTouchInput {
            // Material 3 widens the semantics by 10 dp on each side, over the step buttons.
            down(Offset(12.dp.toPx(), center.y))
            moveTo(center)
        }
        compose.onNodeWithText(DARK_PREVIEW).assertIsDisplayed()
        // Past the end: the touch slop is lost at the start of the drag.
        slider.performTouchInput { moveTo(Offset(width * 2f, center.y)) }
        assertLevel(34, "#222222")
        compose.onNodeWithTag(SETTINGS_COLOR_PREVIEW_POST_TAG, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SettingsColorPreviewPostContainerColorKey, Color(0xFF2A2A2A)))
        assertTrue(intents.isEmpty())
        slider.performTouchInput { up() }
        assertEquals(1, intents.size)
        assertTone(Adjustable(34, false))
        compose.runOnIdle { state = state.copy(isUpdatingThemeColors = true) }
        assertLevel(34, "#222222")
        compose.runOnIdle {
            state = state.copy(
                themeColorPreferences = ThemeColorPreferences(darkSurfaceTone = Adjustable(0, false)),
                isUpdatingThemeColors = false,
                themeColorsError = true,
            )
        }
        assertLevel(0, "#000000")
        black().assertIsSelected()
        compose.onNodeWithText("Impossible de mémoriser les couleurs. Réessayez.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the keyboard keeps the preview and the edited value on screen`() {
        assertFieldClearsKeyboard(300.dp)
        compose.onNodeWithTag(SETTINGS_COLOR_PREVIEW_TAG).assertIsDisplayed()
        compose.onNodeWithText(DARK_PREVIEW).assertIsDisplayed()
    }

    @Test
    fun `a very tall keyboard cuts the preview rather than the settings`() = assertFieldClearsKeyboard(560.dp)

    @Test
    @Config(qualifiers = "w800dp-h360dp-xxhdpi")
    fun `the keyboard keeps the edited value on screen in landscape`() = assertFieldClearsKeyboard(160.dp)

    @Test
    fun `Done and losing focus both normalize the grey field exactly once`() {
        mount(Adjustable(0, false))
        enter("#101010")
        assertTone(Adjustable(16, false))
        field().requestFocus().performTextReplacement("1c1c1c")
        slider().requestFocus()
        assertTone(Adjustable(28, false))
        assertLevel(28, "#1C1C1C")
        assertEquals(2, intents.size)
    }

    @Test
    fun `invalid text writes nothing and corrections are announced independently and together`() {
        mount(Adjustable(0, false))
        enter("#ZZZZZZ")
        assertMessage("Tapez 6 caractères hexadécimaux, par exemple #181818.")
        assertTrue(intents.isEmpty())
        enter("#FFFFFF")
        assertMessage(CLIPPED)
        assertLevel(34, "#222222")
        enter("#330000")
        assertMessage(COLORED)
        assertLevel(20, "#141414")
        enter("ff0000")
        assertMessage("$CLIPPED $COLORED")
        assertLevel(34, "#222222")
        assertEquals(3, intents.size)
    }

    @Test
    fun `dark controls only switch the preview until a light accent or theme choice`() {
        mount()
        compose.onNodeWithText(DARK_PREVIEW).assertDoesNotExist()
        for (choice in listOf("Blanc", "Bleu", "Clair")) {
            black().performScrollTo().performClick()
            compose.onNodeWithText(DARK_PREVIEW).assertIsDisplayed()
            compose.onNodeWithText(choice).performScrollTo().performClick()
            compose.onNodeWithText(DARK_PREVIEW).assertDoesNotExist()
        }
    }

    @Test
    fun `recreation shows the saved value and drops invalid input without another write`() {
        val restoration = mount(Adjustable(0, false))
        enter("1c1c1c")
        enter("#invalid")
        restoration.emulateSavedInstanceStateRestore()
        assertLevel(28, "#1C1C1C")
        assertEquals(1, intents.size)
        compose.onNodeWithText(DARK_PREVIEW).assertDoesNotExist()
    }

    @Test
    fun `portrait keeps both topic states visible while scrolling to the last control`() {
        mount()
        val preview = compose.onNodeWithTag(SETTINGS_COLOR_PREVIEW_TAG)
        val before = preview.getUnclippedBoundsInRoot()
        reset().performScrollTo().assertIsDisplayed()
        assertEquals(before, preview.getUnclippedBoundsInRoot())
        compose.onNodeWithText("Sujet non lu").assertIsDisplayed()
        compose.onNodeWithText("Sujet lu").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xxhdpi")
    fun `landscape scrolls the preview away to reach the controls`() {
        mount()
        assertScrollablePreview()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
    fun `double font size lets the preview scroll and wraps long labels`() {
        mount(fontScale = 2f)
        assertScrollablePreview()
        for (label in listOf("Gris foncé", TINT, RESET, "Sujet non lu")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            // The reported paragraph width is the available one, so hasVisualOverflow is always true here.
            val text = layouts.single()
            assertFalse(label, text.didOverflowHeight)
            for (line in 0 until text.lineCount) {
                val drawn = text.getLineRight(line) - text.getLineLeft(line)
                assertTrue("$label: $drawn in ${text.size}", drawn <= text.size.width)
            }
        }
    }

    private fun assertScrollablePreview() {
        slider().performScrollTo().assertIsDisplayed()
        field().performScrollTo().assertIsDisplayed()
        reset().performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(SETTINGS_COLOR_PREVIEW_TAG).assertIsNotDisplayed()
    }

    private fun mount(
        tone: DarkSurfaceTone = DarkSurfaceTone.MaterialTinted,
        pending: Boolean = false,
        fontScale: Float = 1f,
    ): StateRestorationTester {
        val restoration = StateRestorationTester(compose)
        state = SettingsState(
            themeColorPreferences = ThemeColorPreferences(darkSurfaceTone = tone),
            isUpdatingThemeColors = pending,
        )
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                val view = LocalView.current
                SideEffect { hostView = view }
                RedfaceTheme(darkTheme = false) {
                    // The app keeps its navigation bar below the screen, where the keyboard covers it.
                    Box(Modifier.padding(bottom = 64.dp)) {
                        SettingsColorsContent(
                            state = state,
                            callbacks = SettingsColorsCallbacks(onBack = {}, onIntent = ::dispatch),
                            environment = SettingsColorsEnvironment(
                                effectiveDark = false,
                                systemColorsAvailable = true,
                            ),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        return restoration
    }

    private fun dispatch(intent: SettingsIntent) {
        intents += intent
        val colors = state.themeColorPreferences
        val tone = when (intent) {
            is SettingsIntent.DarkSurfaceToneChanged -> intent.tone
            is SettingsIntent.DarkSurfaceEdited -> intent.applyTo(colors.darkSurfaceTone)
            else -> return
        }
        state = state.copy(themeColorPreferences = colors.copy(darkSurfaceTone = tone))
    }

    private fun assertFieldClearsKeyboard(keyboard: Dp) {
        mount(Adjustable(18, false))
        field().performScrollTo().performClick()
        // Exercise the real Compose inset listener; Robolectric does not run a keyboard service.
        val height = with(compose.density) { keyboard.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        // Compose reads its insets rulers from the parent of its own view.
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(hostView.parent as View, insets) }
        compose.waitForIdle()

        // The text cursor has its own root, so onRoot would be ambiguous.
        val limit = with(compose.density) { hostView.height.toDp() } - keyboard
        val bounds = field().assertIsFocused().assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals("The value is clipped", bounds, field().getBoundsInRoot())
        assertTrue("The keyboard covers the value", bounds.bottom <= limit)
        reset().performScrollTo().assertIsDisplayed()
        assertTrue("The keyboard covers the last control", reset().getBoundsInRoot().bottom <= limit)
    }

    private fun enter(text: String) {
        field().performScrollTo().requestFocus().performTextReplacement(text)
        field().performImeAction()
    }

    private fun assertTone(tone: DarkSurfaceTone) {
        assertEquals(tone, state.themeColorPreferences.darkSurfaceTone)
    }

    private fun assertMessage(text: String) {
        compose.onNodeWithText(text, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    private fun assertLevel(level: Int, hex: String) {
        val range = slider().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f..34f, range.range)
        assertEquals(33, range.steps)
        assertEquals(level.toFloat(), range.current, 0.001f)
        slider().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, hex))
        compose.onNodeWithText(hex).assertExists()
    }

    private fun field() = compose.onNodeWithTag(DARK_SURFACE_HEX_TAG)
    private fun slider() = compose.onNodeWithContentDescription("Clarté du fond sombre")
    private fun minus() = compose.onNodeWithContentDescription("Plus noir")
    private fun plus() = compose.onNodeWithContentDescription("Plus gris")
    private fun tint() = compose.onNodeWithContentDescription(TINT)
    private fun reset() = compose.onNodeWithText(RESET)
    private fun black() = compose.onNodeWithText("Noir")
    private fun darkRf1() = compose.onAllNodesWithText("Gris RF1")[1]

    private companion object {
        const val RESET = "Revenir au fond d'origine"
        const val TINT = "Teinter avec l'accent"
        const val DARK_PREVIEW = "Aperçu en thème sombre"
        const val CLIPPED = "Ramené au plus clair possible."
        const val COLORED = "Seule la clarté est gardée, pas la couleur."
    }
}

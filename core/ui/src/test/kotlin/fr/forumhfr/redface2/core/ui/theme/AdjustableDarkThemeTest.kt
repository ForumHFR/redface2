package fr.forumhfr.redface2.core.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.ReadingContentColors
import fr.forumhfr.redface2.core.ui.post.readingContentColors
import fr.forumhfr.redface2.core.ui.post.spoilerContainerColor
import fr.forumhfr.redface2.core.ui.redfaceBootstrapWindowBackground
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class AdjustableDarkThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the window matches the first frame across manual accents and surface changes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tones = listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED) +
            listOf(0, 1, 18, 19, 20, 34).flatMap { listOf(Adjustable(it, false), Adjustable(it, true)) }
        compose.setContent {
            for (preset in listOf(AccentPreset.ROSE, AccentPreset.ROUGE_REDFACE1)) {
                val base = ThemeColorPreferences(accent = ThemeAccent.Preset(preset), christmasSweater = false)
                for (tone in LightSurfaceTone.entries) {
                    assertWindow(context, false, base.copy(lightSurfaceTone = tone))
                }
                for (tone in tones) assertWindow(context, true, base.copy(darkSurfaceTone = tone))
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun assertWindow(context: Context, dark: Boolean, preferences: ThemeColorPreferences) {
        val window = redfaceBootstrapWindowBackground(context, dark, preferences)
        RedfaceTheme(darkTheme = dark, themeColorPreferences = preferences) {
            val scheme = MaterialTheme.colorScheme
            assertEquals("$preferences", window, scheme.background)
            assertEquals("$preferences", window, scheme.surface)
            assertEquals(
                "$preferences",
                ReadingContentColors(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary),
                readingContentColors(),
            )
            val red = preferences.accent == ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1)
            if (dark && red && preferences.darkSurfaceTone != DarkSurfaceTone.MATERIAL_TINTED) {
                assertEquals(Color(0xFFFF988F), scheme.primary)
            }
            if (dark && red && preferences.darkSurfaceTone == Adjustable(34, true)) {
                assertEquals(Color(0xFF252120), window)
            }
        }
    }

    @Test
    fun `wallpaper colours bypass both manual palettes on original and replacement surfaces`() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) throw AssertionError("Wallpaper colours need Android 12")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val light = dynamicLightColorScheme(context)
        val dark = dynamicDarkColorScheme(context)
        compose.setContent {
            for (preset in listOf(AccentPreset.ROSE, AccentPreset.ROUGE_REDFACE1)) {
                val base = ThemeColorPreferences(accent = ThemeAccent.Preset(preset), dynamicColorEnabled = true)
                for (tone in LightSurfaceTone.entries) {
                    RedfaceTheme(darkTheme = false, themeColorPreferences = base.copy(lightSurfaceTone = tone)) {
                        val expected = light.withRedfaceSurfaceTones(false, tone, base.darkSurfaceTone)
                        val actual = MaterialTheme.colorScheme
                        assertEquals(expected.withRedfaceSlateTertiary(false).roles(), actual.roles())
                        assertEquals(light.primary, readingContentColors().linkColor)
                    }
                }
                for (tone in listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED, Adjustable(0, true))) {
                    RedfaceTheme(darkTheme = true, themeColorPreferences = base.copy(darkSurfaceTone = tone)) {
                        val expected = dark.withRedfaceSurfaceTones(true, base.lightSurfaceTone, tone)
                        val actual = MaterialTheme.colorScheme
                        assertEquals(expected.withRedfaceSlateTertiary(true).roles(), actual.roles())
                        assertEquals(dark.primary, readingContentColors().linkColor)
                        assertNull(LocalAdjustableDarkSurface.current?.signatureColors)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    @Config(sdk = [30, 34])
    fun `window and composition use system colours from Android 12 and the stored accent before it`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tone = Adjustable(18, true)
        val preferences = ThemeColorPreferences(
            darkSurfaceTone = tone,
            dynamicColorEnabled = true,
            christmasSweater = false,
        )
        val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
                .withRedfaceSurfaceTones(true, preferences.lightSurfaceTone, DarkSurfaceTone.AMOLED)
                .withRedfaceSlateTertiary(true)
        } else {
            RedfaceAmoledColorScheme
        }
        val expected = AdjustableDarkSurface(tone, source.withAdjustableDarkSurface(tone))
        val window = redfaceBootstrapWindowBackground(context, true, preferences)
        compose.setContent {
            RedfaceTheme(darkTheme = true, themeColorPreferences = preferences) {
                val scheme = MaterialTheme.colorScheme
                assertEquals(expected.scheme.roles(), scheme.roles())
                assertEquals(expected.signatureColors, LocalAdjustableDarkSurface.current?.signatureColors)
                assertEquals(window, scheme.background)
                assertEquals(tone, LocalAdjustableDarkSurface.current?.tone)
                assertNull(LocalReadingTileOutline.current)
                RedfaceTheme(darkTheme = false, themeColorPreferences = preferences) {
                    assertNull(LocalAdjustableDarkSurface.current)
                    assertEquals(MaterialTheme.colorScheme.surfaceContainerLow, spoilerContainerColor())
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `seasonal accents precede tint and dye even with system colours enabled`() {
        val christmas = LocalDate.of(2026, 12, 25)
        val newYear = LocalDate.of(2027, 1, 1)
        val tones = listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED, Adjustable(34, true))
        compose.setContent {
            for (tone in tones) for (dynamic in listOf(false, true)) {
                val stored = ThemeColorPreferences(
                    accent = ThemeAccent.Preset(AccentPreset.TEAL),
                    darkSurfaceTone = tone,
                    dynamicColorEnabled = dynamic,
                )
                RedfaceTheme(darkTheme = true, themeColorPreferences = stored, today = christmas) {
                    assertSeason(stored, christmas, SeasonalDye.SWEATER_DARK, AccentPreset.ROUGE_REDFACE1)
                }
                RedfaceTheme(darkTheme = true, themeColorPreferences = stored, today = newYear) {
                    assertSeason(stored, newYear, SeasonalDye.MIDNIGHT_DARK, AccentPreset.BLUE)
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun assertSeason(stored: ThemeColorPreferences, day: LocalDate, dye: SeasonalDye, accent: AccentPreset) {
        val options = RedfaceColorSchemeOptions(
            accent = ThemeAccent.Preset(accent),
            darkTheme = true,
            darkSurfaceTone = stored.darkSurfaceTone,
        )
        val expected = buildRedfaceColorScheme(options).dyed(dye)
        assertEquals("$dye $stored", expected.roles(), MaterialTheme.colorScheme.roles())
        val window = redfaceBootstrapWindowBackground(LocalContext.current, true, stored, day)
        assertEquals("$dye $stored", window, MaterialTheme.colorScheme.background)
        assertEquals(dye, LocalSeasonalDye.current)
        assertEquals(stored.darkSurfaceTone as? Adjustable, LocalAdjustableDarkSurface.current?.tone)
    }
}

package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.seedArgb
import fr.forumhfr.redface2.core.model.FlagType
import fr.forumhfr.redface2.core.model.LagTone
import fr.forumhfr.redface2.core.ui.post.ModerationHighlightColors
import fr.forumhfr.redface2.core.ui.post.moderationHighlightColors
import fr.forumhfr.redface2.core.ui.post.postHeaderColors
import fr.forumhfr.redface2.core.ui.post.readingPostSignatureAlpha
import fr.forumhfr.redface2.core.ui.post.spoilerContainerColor
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RedfaceColorSchemeTest {

    @Test
    fun `legacy manual schemes stay byte-identical for historical material-tinted combinations`() {
        assertSame(RedfaceLightColorScheme, buildScheme(AccentPreset.ROSE, darkTheme = false))
        assertSame(RedfaceDarkColorScheme, buildScheme(AccentPreset.ROSE, darkTheme = true))
        assertSame(RedfaceRedLightColorScheme, buildScheme(AccentPreset.ROUGE_REDFACE1, darkTheme = false))
        assertSame(RedfaceRedDarkColorScheme, buildScheme(AccentPreset.ROUGE_REDFACE1, darkTheme = true))
        assertSame(
            RedfaceAmoledColorScheme,
            buildScheme(AccentPreset.ROSE, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED),
        )
    }

    @Test
    fun `red AMOLED keeps the hand-authored red palette even when a custom seed matches it`() {
        val scheme = buildScheme(
            preset = AccentPreset.ROUGE_REDFACE1,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        )
        val customRedScheme = buildScheme(
            rgb = AccentPreset.ROUGE_REDFACE1.seedRgb,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        )

        assertNotSame(RedfaceAmoledColorScheme, scheme)
        assertNotEquals(RedfaceAmoledColorScheme.primary, scheme.primary)
        val expected = RedfaceRedDarkColorScheme
            .copy(primary = Color(0xFFFF988F), inversePrimary = Color(0xFFC12727))
            .withRedfaceSurfaceTones(true, LightSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED)
        assertEquals(expected.roles(), scheme.roles())
        assertEquals(Color(0xFFB71C1C), scheme.primaryContainer)
        assertNotEquals(RedfaceAmoledColorScheme.onSurface, scheme.onSurface)
        assertEquals(tonalSpotPrimary(AccentPreset.ROUGE_REDFACE1, darkTheme = true), customRedScheme.primary)
        assertNotEquals(customRedScheme.primary, scheme.primary)
        assertContrast("red AMOLED onSurface/black", scheme.onSurface, Color.Black, MIN_TEXT_CONTRAST)
        assertContrast("red AMOLED onBackground/black", scheme.onBackground, Color.Black, MIN_TEXT_CONTRAST)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Black, scheme.background)
        assertAmoledSurfaceLadder("red AMOLED", scheme)
        assertEquals(Color.Transparent, scheme.surfaceTint)
    }

    @Test
    fun `white and RF1 grey retain the distinct hand-authored light accents`() {
        val originals = listOf(
            AccentPreset.ROSE to RedfaceLightColorScheme,
            AccentPreset.ROUGE_REDFACE1 to RedfaceRedLightColorScheme.copy(primary = Color(0xFFBE2626)),
        )
        for (tone in listOf(LightSurfaceTone.WHITE, LightSurfaceTone.REDFACE1_GRAY)) {
            for ((preset, original) in originals) {
                val actual = buildScheme(preset, darkTheme = false, lightSurfaceTone = tone)
                val expected = original.withRedfaceSurfaceTones(false, tone, DarkSurfaceTone.MATERIAL_TINTED)
                assertEquals("$preset $tone", expected.roles(), actual.roles())
            }
        }
    }

    @Test
    fun `one less step towards black or white would leave accent text below 4_5`() {
        val light = buildScheme(AccentPreset.ROUGE_REDFACE1, false, LightSurfaceTone.REDFACE1_GRAY)
        val dark = buildScheme(AccentPreset.ROUGE_REDFACE1, true, darkSurfaceTone = DarkSurfaceTone.AMOLED)
        val search = light.surfaceColorAtElevation(2.dp)
        assertEquals(Color(0xFFDFDFDF), search)
        assertEquals(4.4580f, contrastRatio(Color(0xFFBF2727), search), 0.0001f)
        assertEquals(4.4852f, contrastRatio(Color(0xFFFF978E), dark.errorContainer), 0.0001f)
        assertEquals(4.5092f, contrastRatio(light.primary, search), 0.0001f)
        assertEquals(4.5167f, contrastRatio(dark.primary, dark.errorContainer), 0.0001f)
    }

    @Test
    fun `generated presets and custom colours keep their generated roles on replacement surfaces`() {
        val generated = AccentPreset.entries - setOf(AccentPreset.ROSE, AccentPreset.ROUGE_REDFACE1)
        val custom = customRgbs + listOf(AccentPreset.ROSE.seedRgb, AccentPreset.ROUGE_REDFACE1.seedRgb)
        val accents = generated.map(ThemeAccent::Preset) + custom.map(ThemeAccent::Custom)
        for (accent in accents) {
            val seed = ThemeAccent.Custom(accent.seedArgb() and 0xFFFFFF)
            val light = buildRedfaceColorScheme(RedfaceColorSchemeOptions(seed))
            val dark = buildRedfaceColorScheme(RedfaceColorSchemeOptions(seed, darkTheme = true))
            for (tone in LightSurfaceTone.entries) {
                val options = RedfaceColorSchemeOptions(accent, lightSurfaceTone = tone)
                val expected = light.withRedfaceSurfaceTones(false, tone, options.darkSurfaceTone)
                assertEquals("$options", expected.roles(), buildRedfaceColorScheme(options).roles())
            }
            for (tone in listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED)) {
                val options = RedfaceColorSchemeOptions(accent, darkTheme = true, darkSurfaceTone = tone)
                val expected = dark.withRedfaceSurfaceTones(true, options.lightSurfaceTone, tone)
                assertEquals("$options", expected.roles(), buildRedfaceColorScheme(options).roles())
            }
        }
    }

    @Test
    fun `ordinary signature links retain the measured 70 percent contrast on an EgoPost`() {
        // The historical opacity leaves some links below 4.5 on light surfaces, Material dark and AMOLED.
        val cases = listOf(
            RedfaceRedLightColorScheme to 3.1673f,
            RedfaceRedDarkColorScheme to 4.0455f,
            RedfaceLightColorScheme to 4.1056f,
            buildScheme(AccentPreset.ROSE, false, LightSurfaceTone.REDFACE1_GRAY) to 4.1056f,
            buildScheme(AccentPreset.ROUGE_REDFACE1, false, LightSurfaceTone.WHITE) to 3.3134f,
            buildScheme(AccentPreset.ROUGE_REDFACE1, false, LightSurfaceTone.REDFACE1_GRAY) to 3.3134f,
            buildScheme(AccentPreset.ROUGE_REDFACE1, true, darkSurfaceTone = DarkSurfaceTone.AMOLED) to 4.0382f,
        )
        val alpha = readingPostSignatureAlpha(isModeration = false, adjustable = null)
        assertEquals(0.7f, alpha, 0f)
        for ((scheme, expected) in cases) {
            val host = egoHighlightColors(scheme.surface).postContainer
            val painted = scheme.primary.copy(alpha = alpha).compositeOver(host)
            assertEquals("${scheme.primary} on $host", expected, contrastRatio(painted, host), 0.0001f)
        }
    }

    @Test
    fun `blue AMOLED keeps generated seed text and tinted near-black surfaces`() {
        val materialTinted = buildScheme(preset = AccentPreset.BLUE, darkTheme = true)
        val blueAmoled = buildScheme(
            preset = AccentPreset.BLUE,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        )
        val redAmoled = buildScheme(
            preset = AccentPreset.ROUGE_REDFACE1,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        )

        assertEquals(materialTinted.onSurface, blueAmoled.onSurface)
        assertEquals(materialTinted.onBackground, blueAmoled.onBackground)
        assertEquals(materialTinted.onSurfaceVariant, blueAmoled.onSurfaceVariant)
        assertEquals(materialTinted.outline, blueAmoled.outline)
        assertEquals(materialTinted.outlineVariant, blueAmoled.outlineVariant)
        assertEquals(materialTinted.inverseSurface, blueAmoled.inverseSurface)
        assertEquals(materialTinted.inverseOnSurface, blueAmoled.inverseOnSurface)
        assertContrast("blue AMOLED onSurface/black", blueAmoled.onSurface, Color.Black, MIN_TEXT_CONTRAST)
        assertContrast("blue AMOLED onBackground/black", blueAmoled.onBackground, Color.Black, MIN_TEXT_CONTRAST)
        assertEquals(Color.Black, blueAmoled.surface)
        assertEquals(Color.Black, blueAmoled.background)
        assertEquals(Color.Black, blueAmoled.surfaceDim)
        assertEquals(Color.Black, blueAmoled.surfaceContainerLowest)
        assertAmoledSurfaceLadder("blue AMOLED", blueAmoled)
        assertNotEquals(LegacyRoseAmoledSurfaceVariant, blueAmoled.surfaceVariant)
        assertNotEquals(redAmoled.surfaceVariant, blueAmoled.surfaceVariant)
        assertContainerLift("blue AMOLED surfaceVariant", blueAmoled.surfaceVariant, Color.Black)
        assertContainerLift("blue AMOLED surfaceContainer", blueAmoled.surfaceContainer, Color.Black)
        assertContainerLift("blue AMOLED surfaceBright", blueAmoled.surfaceBright, blueAmoled.surfaceContainer)
    }

    @Test
    fun `surface tones rewrite only the neutral surfaces`() {
        val rf1Gray = buildScheme(
            preset = AccentPreset.BLUE,
            darkTheme = false,
            lightSurfaceTone = LightSurfaceTone.REDFACE1_GRAY,
        )
        val white = buildScheme(AccentPreset.BLUE, darkTheme = false, lightSurfaceTone = LightSurfaceTone.WHITE)
        val amoled = buildScheme(AccentPreset.BLUE, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED)

        assertEquals(Rf1GraySurface, rf1Gray.surface)
        assertEquals(Rf1GraySurface, rf1Gray.background)
        assertEquals(WhiteSurface, rf1Gray.surfaceContainer)
        assertEquals(Color.Transparent, rf1Gray.surfaceTint)

        assertEquals(WhiteSurface, white.surface)
        assertEquals(WhiteSurface, white.surfaceContainer)
        assertEquals(WhiteContainerHighest, white.surfaceContainerHighest)
        assertEquals(Color.Transparent, white.surfaceTint)

        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.background)
        assertNotEquals(LegacyRoseAmoledContainer, amoled.surfaceContainer)
        assertAmoledSurfaceLadder("AMOLED", amoled)
        assertContainerLift("AMOLED container", amoled.surfaceContainer, Color.Black)
        assertEquals(Color.Transparent, amoled.surfaceTint)
    }

    @Test
    fun `foreground and link contrast holds across presets customs and surface tones`() {
        allSchemes().forEach { case ->
            val (name, scheme) = case
            assertContrast("$name onSurface/surface", scheme.onSurface, scheme.surface, MIN_TEXT_CONTRAST)
            assertContrast(
                "$name onSecondaryContainer/secondaryContainer",
                scheme.onSecondaryContainer,
                scheme.secondaryContainer,
                MIN_TEXT_CONTRAST,
            )
            assertContrast("$name primary/surface", scheme.primary, scheme.surface, MIN_TEXT_CONTRAST)
            assertContrast("$name primary/post", scheme.primary, scheme.surfaceContainer, MIN_TEXT_CONTRAST)
            assertContrast("$name reply button", scheme.onPrimaryContainer, scheme.primaryContainer, MIN_TEXT_CONTRAST)
            if (case.replacement) {
                checkReading(name, scheme)
                val search = scheme.surfaceColorAtElevation(2.dp)
                assertContrast("$name topic search", scheme.primary, search, MIN_TEXT_CONTRAST)
                assertContrast("$name snackbar action", scheme.inversePrimary, scheme.inverseSurface, MIN_TEXT_CONTRAST)
            }
            if (case.manual) checkDates(name, scheme)
        }
    }

    private fun checkReading(name: String, scheme: ColorScheme) {
        val ego = egoHighlightColors(scheme.surface)
        val hosts = listOf(scheme.surface, scheme.surfaceContainer, ego.postContainer)
        val quotes = listOf(scheme.surfaceContainerHighest, ego.quoteContainer)
        for (host in hosts + quotes + scheme.surfaceContainerHigh + spoilerContainerColor(scheme)) {
            for (ink in listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary)) {
                assertContrast("$name reading $ink on $host", ink, host, MIN_TEXT_CONTRAST)
            }
        }
        assertContrast("$name search and preview", scheme.primary, scheme.surfaceVariant, MIN_TEXT_CONTRAST)
        assertContrast("$name flags banner", scheme.primary, scheme.secondaryContainer, MIN_TEXT_CONTRAST)
        assertContrast("$name login error", scheme.primary, scheme.errorContainer, MIN_TEXT_CONTRAST)
    }

    private fun checkDates(name: String, scheme: ColorScheme) {
        assertContrast("$name date", scheme.onSurfaceVariant, scheme.secondaryContainer, MIN_TEXT_CONTRAST)
        assertContrast("$name anchor date", scheme.onSurfaceVariant, scheme.tertiaryContainer, MIN_TEXT_CONTRAST)
        val date = scheme.onSecondaryContainer.copy(alpha = 0.74f).compositeOver(scheme.secondaryContainer)
        assertContrast("$name created date", date, scheme.secondaryContainer, MIN_TEXT_CONTRAST)
    }

    @Test
    fun `vivid post header uses the solid primary pair with readable contrast`() {
        allSchemes().forEach { (name, scheme) ->
            val subtle = postHeaderColors(PostHeaderEmphasis.SUBTLE, scheme)
            val vivid = postHeaderColors(PostHeaderEmphasis.VIVID, scheme)

            assertNotEquals("$name vivid/subtle container", subtle.containerColor, vivid.containerColor)
            assertEquals("$name vivid container", scheme.primary, vivid.containerColor)
            assertEquals("$name vivid content", scheme.onPrimary, vivid.contentColor)
            assertContrast("$name vivid post header", vivid.contentColor, vivid.containerColor, MIN_TEXT_CONTRAST)
        }
    }

    @Test
    fun `seasonal post headers stay readable`() {
        SeasonalDye.entries.forEach { dye ->
            val accent = if (dye.look == SeasonalLook.CHRISTMAS) AccentPreset.ROUGE_REDFACE1 else AccentPreset.BLUE
            val scheme = buildScheme(accent, darkTheme = dye.dark).dyed(dye)
            if (dye.look == SeasonalLook.CHRISTMAS) {
                checkReading("$dye", scheme)
                checkDates("$dye", scheme)
            }
            PostHeaderEmphasis.entries.forEach { emphasis ->
                val header = dye.postHeaderColors(emphasis)
                assertContrast("$dye $emphasis", header.contentColor, header.containerColor, MIN_TEXT_CONTRAST)
            }
            // The date and the buttons of a subtle header keep the theme's own roles.
            val band = dye.postHeaderColors(PostHeaderEmphasis.SUBTLE).containerColor
            assertContrast("$dye date", scheme.onSurfaceVariant, band, MIN_TEXT_CONTRAST)
            assertContrast("$dye buttons", scheme.primary, band, MIN_TEXT_CONTRAST)
            assertContrast("$dye band icons", dye.bandAccent, scheme.surface, MIN_ACCENT_CONTRAST)
            assertContrast("$dye accent pair", scheme.onPrimary, scheme.primary, MIN_TEXT_CONTRAST)
            assertContrast("$dye pale pair", scheme.onSecondaryContainer, scheme.secondaryContainer, MIN_TEXT_CONTRAST)
            assertContrast("$dye links", scheme.primary, scheme.surfaceContainer, MIN_TEXT_CONTRAST)
        }
    }

    @Test
    fun `spoiler quote and code containers stay distinguishable from the post background`() {
        allSchemes().forEach { (name, scheme) ->
            val postBackground = scheme.surfaceContainer
            val spoiler = spoilerContainerColor(scheme)
            val quoteAndCode = scheme.surfaceContainerHighest

            assertContainerLift("$name spoiler", spoiler, postBackground)
            assertContainerLift("$name quote-code", quoteAndCode, postBackground)
            assertNotEquals("$name spoiler and quote-code", spoiler, quoteAndCode)
        }
    }

    @Test
    fun `slate tertiary and lag tone roles hold across generated schemes`() {
        val generatedLight = buildScheme(
            preset = AccentPreset.BLUE,
            darkTheme = false,
            lightSurfaceTone = LightSurfaceTone.WHITE,
        )
        val generatedDark = buildScheme(AccentPreset.BLUE, darkTheme = true)

        assertEquals(SlateTertiaryContainerLight, generatedLight.tertiaryContainer)
        assertEquals(SlateTertiaryContainerDark, generatedDark.tertiaryContainer)
        allSchemes().forEach { (name, scheme) ->
            LagTone.entries.forEach { tone ->
                val colors = lagToneColors(tone, scheme)

                assertContrast("$name $tone", colors.content, colors.container, MIN_TEXT_CONTRAST)
            }
        }
    }

    @Test
    fun `neutral seeds keep generated primary nearly gray`() {
        val neutralLight = buildScheme(preset = AccentPreset.NEUTRAL, darkTheme = false)
        val neutralDark = buildScheme(preset = AccentPreset.NEUTRAL, darkTheme = true)
        val customGrayLight = buildScheme(rgb = 0x808080, darkTheme = false)
        val customGrayDark = buildScheme(rgb = 0x808080, darkTheme = true)

        listOf(
            "neutral light" to neutralLight.primary,
            "neutral dark" to neutralDark.primary,
            "custom gray light" to customGrayLight.primary,
            "custom gray dark" to customGrayDark.primary,
        ).forEach { (name, color) ->
            assertLowSaturation(name, color)
        }
    }

    @Test
    fun `colored generated presets still use tonal spot primaries`() {
        val light = buildScheme(preset = AccentPreset.TEAL, darkTheme = false)
        val dark = buildScheme(preset = AccentPreset.TEAL, darkTheme = true)

        assertEquals(tonalSpotPrimary(AccentPreset.TEAL, darkTheme = false), light.primary)
        assertEquals(tonalSpotPrimary(AccentPreset.TEAL, darkTheme = true), dark.primary)
    }

    @Test
    fun `fixed highlight palettes stay visible on white RF1 gray AMOLED and generated surfaces`() {
        representativeSurfaces().forEach { (name, surface) ->
            FlagType.entries
                .map { FlagPalette.colorFor(it) }
                .forEach { flagColor ->
                    assertContrast("$name flag", flagColor, surface, MIN_MARKER_CONTRAST)
                }

            val ego = egoHighlightColors(surface)
            assertContainerLift("$name ego quote", ego.quoteContainer, surface)
            assertContainerLift("$name ego post", ego.postContainer, surface)

            val moderation = moderationHighlightColors(surface)
            moderation.containers().forEach { container ->
                assertContrast("$name moderation", moderation.onModeration, container, MIN_TEXT_CONTRAST)
                assertContrast("$name moderation link", moderation.linkColor, container, MIN_TEXT_CONTRAST)
            }

            val creator = pseudoSheenColors(PseudoSheen.GOLD, surface)
            assertContrast("$name creator base", creator.base, surface, MIN_LARGE_BOLD_CONTRAST)
            assertContrast("$name creator highlight", creator.highlight, surface, MIN_LARGE_BOLD_CONTRAST)
        }
    }

    @Test
    fun `AMOLED Ego highlights stand out on black and keep reading text legible across accents`() {
        val ego = egoHighlightColors(surface = Color.Black)
        val containers = listOf("EgoPost" to ego.postContainer, "EgoQuote" to ego.quoteContainer)
        val amoled = AccentPreset.entries.map { preset ->
            "$preset AMOLED" to buildScheme(preset, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED)
        } + customRgbs.map { rgb ->
            "custom $rgb" to buildScheme(rgb, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED)
        }
        assertEquals(AccentPreset.entries.size + customRgbs.size, amoled.size)

        containers.forEach { (role, container) ->
            assertContrast("$role/black", container, Color.Black, MIN_EGO_SURFACE_CONTRAST)
            amoled.forEach { (name, scheme) ->
                // Quote titles switch to primary when clickable, so links need full text contrast too.
                assertContrast("$name onSurface/$role", scheme.onSurface, container, MIN_TEXT_CONTRAST)
                assertContrast("$name onSurfaceVariant/$role", scheme.onSurfaceVariant, container, MIN_TEXT_CONTRAST)
                assertContrast("$name primary/$role", scheme.primary, container, MIN_TEXT_CONTRAST)
            }
        }
    }

    @Test
    fun `both metals read as text on every post header, seasonal ones included`() {
        allSchemes().forEach { (name, scheme) ->
            val dyes = SeasonalDye.entries.filter { it.dark == scheme.surface.luminance() < HALF }
            val seasonal = dyes.flatMap { dye ->
                PostHeaderEmphasis.entries.map { dye.postHeaderColors(it).containerColor } + dye.landed
            }
            val headers = PostHeaderEmphasis.entries.map { postHeaderColors(it, scheme).containerColor } +
                scheme.tertiaryContainer + seasonal
            for (header in headers) for (sheen in PseudoSheen.entries) {
                val metal = pseudoSheenColors(sheen, header)
                assertContrast("$name $sheen base", metal.base, header, MIN_TEXT_CONTRAST)
                assertContrast("$name $sheen highlight", metal.highlight, header, MIN_TEXT_CONTRAST)
                val moving = movingSheenColors(sheen, header)
                assertContrast("$name moving $sheen base", moving.base, header, MIN_TEXT_CONTRAST)
                assertContrast("$name moving $sheen glint", moving.highlight, header, MIN_GLINT_CONTRAST)
            }
            for (dye in dyes) {
                assertContrast("$name $dye landed pseudo", dye.onLanded, dye.landed, MIN_TEXT_CONTRAST)
                assertContrast("$name $dye landed date", scheme.onSurfaceVariant, dye.landed, MIN_TEXT_CONTRAST)
            }
        }
    }

    private fun buildScheme(
        preset: AccentPreset,
        darkTheme: Boolean,
        lightSurfaceTone: LightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
        darkSurfaceTone: DarkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
    ): ColorScheme = buildRedfaceColorScheme(
        RedfaceColorSchemeOptions(
            accent = ThemeAccent.Preset(preset),
            darkTheme = darkTheme,
            lightSurfaceTone = lightSurfaceTone,
            darkSurfaceTone = darkSurfaceTone,
        ),
    )

    private fun buildScheme(
        rgb: Int,
        darkTheme: Boolean,
        lightSurfaceTone: LightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
        darkSurfaceTone: DarkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
    ): ColorScheme = buildRedfaceColorScheme(
        RedfaceColorSchemeOptions(
            accent = ThemeAccent.Custom(rgb = rgb),
            darkTheme = darkTheme,
            lightSurfaceTone = lightSurfaceTone,
            darkSurfaceTone = darkSurfaceTone,
        ),
    )

    private data class SchemeCase(
        val name: String,
        val scheme: ColorScheme,
        val replacement: Boolean,
        val manual: Boolean,
    )

    private fun allSchemes(): List<SchemeCase> = buildList {
        val accents = AccentPreset.entries.map(ThemeAccent::Preset) + customRgbs.map(ThemeAccent::Custom)
        for (accent in accents) {
            val preset = (accent as? ThemeAccent.Preset)?.preset
            val manual = preset == AccentPreset.ROSE || preset == AccentPreset.ROUGE_REDFACE1
            for (tone in LightSurfaceTone.entries) {
                val options = RedfaceColorSchemeOptions(accent, lightSurfaceTone = tone)
                val replacement = tone != LightSurfaceTone.MATERIAL_TINTED
                add(SchemeCase("$accent light $tone", buildRedfaceColorScheme(options), replacement, manual))
            }
            for (tone in listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED)) {
                val options = RedfaceColorSchemeOptions(accent, darkTheme = true, darkSurfaceTone = tone)
                val replacement = tone == DarkSurfaceTone.AMOLED
                add(SchemeCase("$accent dark $tone", buildRedfaceColorScheme(options), replacement, manual))
            }
        }
    }

    private fun representativeSurfaces(): List<Pair<String, Color>> = listOf(
        "white" to Color.White,
        "RF1 gray" to Rf1GraySurface,
        "AMOLED" to Color.Black,
        "red AMOLED" to buildScheme(
            preset = AccentPreset.ROUGE_REDFACE1,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        ).surface,
        "blue AMOLED" to buildScheme(
            preset = AccentPreset.BLUE,
            darkTheme = true,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        ).surface,
        "custom black light" to buildScheme(CUSTOM_BLACK_RGB, darkTheme = false).surface,
        "custom white dark" to buildScheme(CUSTOM_WHITE_RGB, darkTheme = true).surface,
    )

    private fun assertContrast(name: String, foreground: Color, background: Color, minimum: Float) {
        val contrast = contrastRatio(foreground, background)
        assertTrue("$name contrast was $contrast", contrast >= minimum)
    }

    private fun assertContainerLift(name: String, container: Color, surface: Color) {
        val distance = rgbDistance(container, surface)
        assertTrue("$name RGB distance was $distance", distance >= MIN_CONTAINER_DISTANCE)
    }

    private fun assertLowSaturation(name: String, color: Color) {
        val spread = colorChannelSpread(color)
        assertTrue("$name channel spread was $spread", spread <= MAX_NEUTRAL_CHANNEL_SPREAD)
    }

    private fun tonalSpotPrimary(preset: AccentPreset, darkTheme: Boolean): Color =
        SchemeTonalSpot(
            sourceColorHct = Hct.fromInt(ThemeAccent.Preset(preset).seedArgb()),
            isDark = darkTheme,
            contrastLevel = 0.0,
            specVersion = ColorSpec.SpecVersion.SPEC_2021,
        ).primary.toColorForTest()

    private fun assertAmoledSurfaceLadder(name: String, scheme: ColorScheme) {
        assertIncreasingDistance(
            name,
            "surfaceContainerLow" to scheme.surfaceContainerLow,
            "surfaceContainer" to scheme.surfaceContainer,
            "surfaceContainerHigh" to scheme.surfaceContainerHigh,
            "surfaceContainerHighest" to scheme.surfaceContainerHighest,
            "surfaceBright" to scheme.surfaceBright,
        )
        assertNotEquals("$name surfaceVariant/surfaceContainer", scheme.surfaceVariant, scheme.surfaceContainer)
        assertNotEquals("$name surfaceVariant/surfaceBright", scheme.surfaceVariant, scheme.surfaceBright)
        assertContainerLift(
            "$name spoiler surfaceBright/containerLow",
            scheme.surfaceBright,
            scheme.surfaceContainerLow,
        )
    }

    private fun assertIncreasingDistance(name: String, vararg colors: Pair<String, Color>) {
        colors
            .map { (role, color) -> role to rgbDistance(color, Color.Black) }
            .zipWithNext()
            .forEach { (current, next) ->
                assertTrue(
                    "$name ${current.first} distance ${current.second} >= ${next.first} distance ${next.second}",
                    current.second < next.second,
                )
            }
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val light = maxOf(first.luminance(), second.luminance())
        val dark = minOf(first.luminance(), second.luminance())
        return (light + LUMINANCE_OFFSET) / (dark + LUMINANCE_OFFSET)
    }

    private fun rgbDistance(first: Color, second: Color): Float {
        val red = first.red - second.red
        val green = first.green - second.green
        val blue = first.blue - second.blue
        return sqrt(red * red + green * green + blue * blue)
    }

    private fun colorChannelSpread(color: Color): Float =
        maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)

    private fun Int.toColorForTest(): Color = Color(toLong() and ARGB_LONG_MASK)

    private fun ModerationHighlightColors.containers(): List<Color> =
        listOf(headerContainer, bodyContainer, subSurfaceContainer)

    private companion object {
        const val CUSTOM_BLACK_RGB = 0x000000
        const val CUSTOM_WHITE_RGB = 0xFFFFFF
        const val CUSTOM_MUTED_RGB = 0x123456
        const val CUSTOM_MAGENTA_RGB = 0xFF00FF
        val customRgbs = listOf(CUSTOM_BLACK_RGB, CUSTOM_WHITE_RGB, CUSTOM_MUTED_RGB, CUSTOM_MAGENTA_RGB)

        val Rf1GraySurface = Color(0xFFF0F0F0)
        val WhiteSurface = Color.White
        val WhiteContainerHighest = Color(0xFFF2F2F2)
        val LegacyRoseAmoledSurfaceVariant = Color(0xFF4A3A3A)
        val LegacyRoseAmoledContainer = Color(0xFF0B0909)
        val SlateTertiaryContainerLight = Color(0xFFDAE5F1)
        val SlateTertiaryContainerDark = Color(0xFF3E4854)

        const val HALF = 0.5f
        const val MIN_TEXT_CONTRAST = 4.5f
        const val MIN_GLINT_CONTRAST = 1.2f
        const val MIN_ACCENT_CONTRAST = 3f
        const val MIN_MARKER_CONTRAST = 1.5f
        const val MIN_LARGE_BOLD_CONTRAST = 3f
        const val MIN_EGO_SURFACE_CONTRAST = 1.3f
        const val MIN_CONTAINER_DISTANCE = 0.015f
        const val MAX_NEUTRAL_CHANNEL_SPREAD = 0.02f
        const val LUMINANCE_OFFSET = 0.05f
        const val ARGB_LONG_MASK = 0xFFFF_FFFFL
    }
}

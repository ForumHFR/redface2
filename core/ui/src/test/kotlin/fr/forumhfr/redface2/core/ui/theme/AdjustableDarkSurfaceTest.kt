package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.model.LagTone
import fr.forumhfr.redface2.core.ui.post.ReadingContentColors
import fr.forumhfr.redface2.core.ui.post.moderationHighlightColors
import fr.forumhfr.redface2.core.ui.post.readingPostSignatureAlpha
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustableDarkSurfaceTest {
    @Test
    fun `levels are bounded and zero remembers the tint`() {
        assertThrows(IllegalArgumentException::class.java) { Adjustable(-1, false) }
        assertThrows(IllegalArgumentException::class.java) { Adjustable(35, true) }
        assertNotEquals(Adjustable(0, true), Adjustable(0, false))
    }

    @Test
    fun `the tint follows the effective accent and neutral targets keep the specified spacing`() {
        val black = RedfaceAmoledColorScheme.withAdjustableDarkSurface(Adjustable(0, tinted = false))
        assertEquals(Color(0xFF120D0C), black.surfaceColorAtElevation(2.dp))
        val max = Adjustable(34, tinted = true)
        val rose = RedfaceAmoledColorScheme.withAdjustableDarkSurface(max)
        val tinted = listOf(0xFF272021, 0xFF2B2525, 0xFF2F2929, 0xFF332D2D, 0xFF373131, 0xFF3B3535)
        assertEquals(tinted.map(::Color), rose.ladder())
        val blue = RedfaceAmoledColorScheme.copy(primary = Color(0xFFA6C8FF)).withAdjustableDarkSurface(max)
        assertEquals(Color(0xFF202226), blue.surface)

        val neutral = RedfaceAmoledColorScheme.withAdjustableDarkSurface(max.copy(tinted = false))
        assertEquals(Color(0xFF222222), neutral.surfaceColorAtElevation(2.dp))
        val expected = listOf(34, 38, 42, 46, 50, 54, 57, 80).map { Color(it, it, it) }
        assertEquals(expected, neutral.ladder() + neutral.surfaceVariant + neutral.outlineVariant)
        val surface = AdjustableDarkSurface(max, rose)
        assertEquals(Color(0xFF30466A), surface.ego.postContainer)
        assertEquals(Color(0xFF493E70), surface.ego.quoteContainer)
    }

    @Test
    fun `light palettes ignore every dark setting`() {
        for (preset in manualPresets) for (light in LightSurfaceTone.entries) {
            val options = RedfaceColorSchemeOptions(ThemeAccent.Preset(preset), lightSurfaceTone = light)
            val expected = buildRedfaceColorScheme(options).roles()
            val tones = listOf(DarkSurfaceTone.MATERIAL_TINTED, DarkSurfaceTone.AMOLED) + adjustableTones
            for (tone in tones) {
                val actual = buildRedfaceColorScheme(options.copy(darkSurfaceTone = tone))
                assertEquals("$preset $light $tone", expected, actual.roles())
            }
        }
    }

    @Test
    fun `each accent starts at its own AMOLED palette and stays readable at every step`() {
        for (accent in accents) {
            val options = RedfaceColorSchemeOptions(accent, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED)
            val amoled = buildRedfaceColorScheme(options)
            for (tinted in listOf(false, true)) checkRange(options, amoled, tinted)
        }
    }

    private fun checkRange(options: RedfaceColorSchemeOptions, amoled: ColorScheme, tinted: Boolean) {
        val preset = (options.accent as? ThemeAccent.Preset)?.preset
        var previous: AdjustableDarkSurface? = null
        for (level in 0..34) {
            val tone = Adjustable(level, tinted)
            val name = "${options.accent} $tone"
            // Only generate HCT at the endpoints. All other steps use the same pure transformation.
            val palette = if (preset in manualPresets || level == 0 || level == 34) {
                buildRedfaceColorScheme(options.copy(darkSurfaceTone = tone))
            } else {
                amoled.withAdjustableDarkSurface(tone)
            }
            val current = AdjustableDarkSurface(tone, palette)
            assertEquals(name, amoled.withAdjustableDarkSurface(tone).roles(), current.scheme.roles())
            if (preset == AccentPreset.ROUGE_REDFACE1 && level > 0) {
                val signature = ReadingContentColors(amoled.onSurface, amoled.onSurfaceVariant, Color(0xFFFFABA3))
                assertEquals(name, signature, current.signatureColors)
            } else {
                assertNull(name, current.signatureColors)
            }
            if (level == 0) checkZero(name, amoled, current)
            previous?.let { checkStep(name, it, current) }
            checkSurfaces(name, current, amoled)
            checkReading(name, current)
            checkRows(name, current)
            checkIndicators(name, current.scheme)
            previous = current
        }
    }

    private fun checkZero(name: String, amoled: ColorScheme, current: AdjustableDarkSurface) {
        assertSame(name, amoled, amoled.withAdjustableDarkSurface(current.tone))
        assertEquals(name, amoled.roles(), current.scheme.roles())
        assertEquals(name, egoHighlightColors(amoled.surface), current.ego)
        assertEquals(name, moderationHighlightColors(amoled.surface), current.moderation)
        assertEquals(name, 0.7f, current.signatureAlpha, 0f)
        assertNull(name, current.signatureColors)
        for (style in ForumRowTextStyle.entries) for (faded in listOf(false, true)) {
            val expected = forumRowTextColors(faded, amoled, style)
            assertEquals("$name $style $faded", expected, current.rowColors(style, faded))
        }
    }

    private fun checkStep(
        name: String,
        previous: AdjustableDarkSurface,
        current: AdjustableDarkSurface,
        rowTextLimit: Int = 2,
    ) {
        assertTrue(name, current.scheme.surface.luminance() > previous.scheme.surface.luminance())
        val before = previous.paintedColors()
        val surfaces = before.size - ForumRowTextStyle.entries.size * 4
        for ((index, color) in current.paintedColors().withIndex()) {
            val old = before[index]
            val limit = if (index < surfaces) 2 else rowTextLimit
            val step = maxOf(abs(old.red - color.red), abs(old.green - color.green), abs(old.blue - color.blue))
            assertTrue("$name step from $old to $color", (step * 255).roundToInt() <= limit)
        }
    }

    private fun AdjustableDarkSurface.paintedColors() = buildList {
        addAll(scheme.ladder())
        add(scheme.surfaceVariant)
        add(scheme.outlineVariant)
        add(ego.postContainer)
        add(ego.quoteContainer)
        add(moderation.headerContainer)
        add(moderation.bodyContainer)
        add(moderation.subSurfaceContainer)
        for (style in ForumRowTextStyle.entries) for (faded in listOf(false, true)) {
            val colors = rowColors(style, faded)
            add(colors.title.compositeOver(scheme.surface))
            add(colors.metadata.compositeOver(scheme.surface))
        }
    }

    private fun checkSurfaces(name: String, current: AdjustableDarkSurface, amoled: ColorScheme) {
        val scheme = current.scheme
        val base = scheme.surface
        val level = current.tone.level
        val grey = Color(level, level, level)
        val neutral = amoled.primary.red == amoled.primary.green && amoled.primary.red == amoled.primary.blue
        if (!current.tone.tinted || neutral) assertEquals(name, grey, base)
        assertTrue("$name ceiling", base.luminance() <= Color(0xFF222222).luminance())
        assertTrue("$name lightness", abs(lightness(base) - lightness(grey)) <= 0.24)
        val y = base.luminance().toDouble()
        val srgb = if (y <= 0.0031308) 12.92 * y else 1.055 * y.pow(1.0 / 2.4) - 0.055
        assertEquals("$name grey step", level, (255 * srgb).roundToInt())
        assertEquals(name, base, scheme.background)
        assertEquals(name, base, scheme.surfaceDim)
        assertEquals(name, base, scheme.surfaceContainerLowest)
        if (level == 0 || current.tone.tinted) {
            assertEquals(name, amoled.surfaceTint, scheme.surfaceTint)
        } else {
            val raised = scheme.surfaceColorAtElevation(2.dp)
            assertEquals(name, raised.red, raised.green, 0f)
            assertEquals(name, raised.blue, raised.green, 0f)
        }
        assertEquals(name, amoled.outline, scheme.outline)
        assertEquals(name, amoled.primary, scheme.primary)
        assertEquals(name, amoled.onSurface, scheme.onSurface)
        assertEquals(name, amoled.onSurfaceVariant, scheme.onSurfaceVariant)
        assertEquals(name, scheme.surfaceBright, current.spoiler)
        scheme.ladder().zipWithNext { lower, higher ->
            assertTrue("$name ladder $lower $higher", lower.luminance() < higher.luminance())
            assertDistance(name, lower, higher, 0.015f)
        }
    }

    private fun ColorScheme.ladder() = listOf(
        surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest, surfaceBright,
    )

    private fun lightness(color: Color): Double {
        val y = color.luminance().toDouble()
        return if (y <= 216.0 / 24389) y * 24389 / 27 else 116 * y.pow(1.0 / 3) - 16
    }

    private fun checkReading(name: String, current: AdjustableDarkSurface) {
        val scheme = current.scheme
        val ego = current.ego
        val highlights = listOf(ego.postContainer, ego.quoteContainer)
        val hosts = listOf(scheme.surface, scheme.surfaceContainer)
        assertDistance(name, ego.postContainer, ego.quoteContainer, 0.04f)
        for (color in highlights) {
            assertEquals(name, 1f, color.alpha, 0f)
            for (host in hosts) assertContrast("$name Ego", color, host, 1.30f)
            for (host in scheme.ladder() + scheme.surfaceVariant) assertDistance(name, color, host, 0.10f)
        }
        val inks = listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary)
        for (background in scheme.ladder() + highlights) {
            for (ink in inks) assertContrast("$name reading", ink, background)
        }
        assertContrast("$name search and preview", scheme.primary, scheme.surfaceVariant)
        assertContrast("$name flags banner", scheme.primary, scheme.secondaryContainer)
        assertContrast("$name login error", scheme.primary, scheme.errorContainer)
        checkSignature(name, current)
    }

    private fun checkSignature(name: String, current: AdjustableDarkSurface) {
        val scheme = current.scheme
        val alpha = readingPostSignatureAlpha(false, current)
        assertEquals(name, 0.7f + 0.2f * current.tone.level / 34, alpha, 0.00001f)
        assertEquals(name, 1f, readingPostSignatureAlpha(true, current), 0f)
        val signature = current.signatureColors
            ?: ReadingContentColors(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary)
        for (host in listOf(scheme.surface, scheme.surfaceContainer, current.ego.postContainer)) {
            assertContrast("$name signature", signature.onBody.copy(alpha = alpha), host)
            assertContrast("$name signature variant", signature.onBodyVariant.copy(alpha = alpha), host)
            val link = signature.linkColor.copy(alpha = alpha)
            if (current.tone.level == 0 && host == current.ego.postContainer && scheme.primary == Color(0xFFFF988F)) {
                // Zero keeps the AMOLED link at 70%, including its known shortfall on an EgoPost.
                assertEquals(name, 4.0382f, contrast(link.compositeOver(host), host), 0.0001f)
            } else {
                assertContrast("$name signature link", link, host)
            }
        }
    }

    private fun checkRows(name: String, current: AdjustableDarkSurface) {
        val surface = current.scheme.surface
        for (style in ForumRowTextStyle.entries) {
            val plain = current.rowColors(style, faded = false)
            val read = current.rowColors(style, faded = true)
            for (colors in listOf(plain, read)) {
                assertContrast("$name $style title", colors.title, surface)
                assertContrast("$name $style metadata", colors.metadata, surface)
            }
            assertContrast("$name $style states", plain.title, read.title.compositeOver(surface), 2.9f)
        }
        val scheme = current.scheme
        assertContrast("$name created", scheme.onSecondaryContainer, scheme.secondaryContainer)
        assertContrast("$name created date", scheme.onSecondaryContainer.copy(alpha = 0.74f), scheme.secondaryContainer)
    }

    private fun checkIndicators(name: String, scheme: ColorScheme) {
        assertContrast("$name vivid header", scheme.onPrimary, scheme.primary)
        assertContrast("$name reply button", scheme.onPrimaryContainer, scheme.primaryContainer)
        assertContrast("$name date", scheme.onSurfaceVariant, scheme.secondaryContainer)
        assertContrast("$name anchor date", scheme.onSurfaceVariant, scheme.tertiaryContainer)
        val fills = PollResultRole.entries.map { role ->
            val poll = pollResultColors(role, scheme)
            if (role != PollResultRole.BLANK) assertContrast("$name $role", poll.fill, poll.track, 3f)
            poll.fill
        }
        val pills = LagTone.entries.map { tone ->
            val pill = lagToneColors(tone, scheme)
            assertContrast("$name $tone", pill.content, pill.container)
            pill.container
        }
        for (colors in listOf(fills, pills)) {
            assertDistance(name, colors[0], colors[1], 0.10f)
            assertDistance(name, colors[0], colors[2], 0.10f)
            assertDistance(name, colors[1], colors[2], 0.10f)
        }
    }

    @Test
    fun `moderation keeps all nine pairs opaque and readable on the way to its dark reds`() {
        for (level in 0..34) {
            val colors = moderationHighlightColors(Color.Black, level)
            val backgrounds = listOf(colors.headerContainer, colors.bodyContainer, colors.subSurfaceContainer)
            val inks = listOf(colors.onModeration, colors.onModerationVariant, colors.linkColor)
            assertEquals("level $level", 3, backgrounds.distinct().size)
            for (color in backgrounds + inks) assertEquals("level $level", 1f, color.alpha, 0f)
            for (ink in inks) for (background in backgrounds) assertContrast("level $level", ink, background)
        }
        assertEquals(moderationHighlightColors(Color.DarkGray), moderationHighlightColors(Color.Black, 34))
    }

    @Test
    fun `tint rounding and metadata opacity stay within two bytes on known boundary colours`() {
        // Near a green rounding boundary a single change of opacity can also move the blue channel.
        val pairs = listOf(
            Color(0xFFBECE80) to Color(0xFFC7C8B8),
            Color(0xFFE8F8B3) to Color(0xFFB6BFCF),
            Color(0xFFB0BD99) to Color(0xFFCABAB8),
            Color(0xFFD49C93) to Color(0xFFC1D0D4),
        )
        for ((accent, metadata) in pairs) {
            val source = RedfaceAmoledColorScheme.copy(primary = accent, onSurfaceVariant = metadata)
            val tones = adjustableTones.filter { it.tinted }.map { tone ->
                AdjustableDarkSurface(tone, source.withAdjustableDarkSurface(tone))
            }
            tones.zipWithNext { before, after -> checkStep("$accent $metadata ${after.tone}", before, after) }
        }
    }

    @Test
    fun `system palettes retain their own AMOLED origin and repair only deficient reading ink`() {
        val dim = RedfaceDarkColorScheme.copy(
            primary = Color(0xFF553344), onSurface = Color.DarkGray, onSurfaceVariant = Color.Gray,
        )
        for (tinted in listOf(false, true)) {
            checkSystemRange(RedfaceDarkColorScheme, tinted, RedfaceDarkColorScheme)
            val red = RedfaceRedDarkColorScheme.copy(primary = Color(0xFFFF988F))
            checkSystemRange(RedfaceRedDarkColorScheme, tinted, red, Color(0xFFFFABA3))
            val grey = Color(0xFFBFBFBF)
            val repaired = dim.copy(primary = Color(0xFFBEB1B7), onSurface = grey, onSurfaceVariant = grey)
            checkSystemRange(dim, tinted, repaired, Color(0xFFC8BDC2))
        }
    }

    private fun checkSystemRange(source: ColorScheme, tinted: Boolean, expected: ColorScheme, link: Color? = null) {
        fun resolve(tone: DarkSurfaceTone) = source.withRedfaceSurfaceTones(true, LightSurfaceTone.WHITE, tone)
        fun surface(level: Int) = Adjustable(level, tinted).let { AdjustableDarkSurface(it, resolve(it)) }
        val name = "system ${source.primary}"
        checkZero(name, resolve(DarkSurfaceTone.AMOLED), surface(0))
        val signature = link?.let { ReadingContentColors(expected.onSurface, expected.onSurfaceVariant, it) }
        val steps = (1..34).map(::surface)
        for (step in steps) {
            val palette = resolve(step.tone).copy(
                primary = expected.primary,
                onSurface = expected.onSurface,
                onSurfaceVariant = expected.onSurfaceVariant,
            )
            assertEquals(name, palette.roles(), step.scheme.roles())
            assertEquals(name, signature, step.signatureColors)
            checkReading("$name ${step.tone}", step)
            checkRows("$name ${step.tone}", step)
        }
        // System inks start from any colour, so a row title or its date may move three bytes.
        steps.zipWithNext { before, after -> checkStep("$name ${after.tone}", before, after, rowTextLimit = 3) }
    }

    @Test
    fun `outlines a system palette already made lighter keep their contrast`() {
        val light = Color(0xFFD1BEC2)
        for (tone in adjustableTones) {
            val palette = RedfaceAmoledColorScheme.copy(outlineVariant = light).withAdjustableDarkSurface(tone)
            assertEquals("$tone", light, palette.outlineVariant)
        }
    }

    private fun assertContrast(name: String, ink: Color, background: Color, minimum: Float = 4.5f) {
        val first = ink.compositeOver(background).luminance()
        val second = background.luminance()
        val ratio = (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
        assertTrue("$name $ink over $background contrast $ratio", ratio >= minimum)
    }

    private fun assertDistance(name: String, a: Color, b: Color, minimum: Float) {
        val r = a.red - b.red
        val g = a.green - b.green
        val blue = a.blue - b.blue
        val distance = sqrt(r * r + g * g + blue * blue)
        assertTrue("$name $a vs $b distance $distance", distance >= minimum)
    }

    private companion object {
        val manualPresets = listOf(AccentPreset.ROSE, AccentPreset.ROUGE_REDFACE1)
        val adjustableTones = (0..34).flatMap { listOf(Adjustable(it, false), Adjustable(it, true)) }
        val accents = AccentPreset.entries.map(ThemeAccent::Preset) + listOf(
            0x000000, 0xFFFFFF, 0xFFFF00, 0x00FFFF, 0xFF00FF, 0x00FF00, 0x0000FF, 0xFF0000, 0x808080,
            0x12ABEF, 0x1B2C4A, 0x2D234D, 0x56616C, 0x2299CC,
        ).map(ThemeAccent::Custom)
    }
}

internal fun ColorScheme.roles() = listOf(
    primary, onPrimary, primaryContainer, onPrimaryContainer, inversePrimary,
    secondary, onSecondary, secondaryContainer, onSecondaryContainer,
    tertiary, onTertiary, tertiaryContainer, onTertiaryContainer,
    primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant,
    secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant,
    tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant,
    error, onError, errorContainer, onErrorContainer, outline, outlineVariant, scrim,
    background, onBackground, surface, onSurface, surfaceVariant, onSurfaceVariant,
    surfaceTint, inverseSurface, inverseOnSurface, surfaceBright, surfaceDim,
    surfaceContainerLowest, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest,
)

package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.seedArgb

internal enum class RedfacePaletteStyle { TONAL_SPOT }

internal data class RedfaceColorSchemeOptions(
    val accent: ThemeAccent = ThemeAccent.Preset(AccentPreset.ROSE),
    val darkTheme: Boolean = false,
    val lightSurfaceTone: LightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
    val darkSurfaceTone: DarkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
    val generation: RedfaceColorGenerationOptions = RedfaceColorGenerationOptions(),
)

internal data class RedfaceColorGenerationOptions(
    val paletteStyle: RedfacePaletteStyle = RedfacePaletteStyle.TONAL_SPOT,
    val contrastLevel: Double = DEFAULT_CONTRAST_LEVEL,
)

/** Pure JVM colour-scheme builder for static Redface palettes. */
internal fun buildRedfaceColorScheme(options: RedfaceColorSchemeOptions): ColorScheme {
    legacyColorScheme(options)?.let { return it }
    return generatedColorScheme(options)
        .withRedfaceSurfaceTones(
            darkTheme = options.darkTheme,
            lightSurfaceTone = options.lightSurfaceTone,
            darkSurfaceTone = options.darkSurfaceTone,
        )
        .withRedfaceSlateTertiary(options.darkTheme)
}

private fun legacyColorScheme(options: RedfaceColorSchemeOptions): ColorScheme? {
    val preset = (options.accent as? ThemeAccent.Preset)?.preset ?: return null
    val tone = options.darkSurfaceTone
    val exact = if (options.darkTheme && tone is DarkSurfaceTone.Adjustable) {
        // Only Rose has a hand-authored AMOLED ladder, including its non-transparent surface tint.
        val key = LegacySchemeKey(preset, darkTheme = true, darkSurfaceTone = DarkSurfaceTone.AMOLED)
        LegacyColorSchemes[key]?.withAdjustableDarkSurface(tone)
    } else {
        LegacyColorSchemes[options.toLegacySchemeKey(preset)]
    }
    return exact ?: ReplacementPalettes[preset to options.darkTheme]?.withRedfaceSurfaceTones(
        darkTheme = options.darkTheme,
        lightSurfaceTone = options.lightSurfaceTone,
        darkSurfaceTone = tone,
    )
}

private fun RedfaceColorSchemeOptions.toLegacySchemeKey(preset: AccentPreset): LegacySchemeKey =
    if (darkTheme) {
        LegacySchemeKey(preset = preset, darkTheme = true, darkSurfaceTone = darkSurfaceTone)
    } else {
        LegacySchemeKey(preset = preset, darkTheme = false, lightSurfaceTone = lightSurfaceTone)
    }

private data class LegacySchemeKey(
    val preset: AccentPreset,
    val darkTheme: Boolean,
    val lightSurfaceTone: LightSurfaceTone? = null,
    val darkSurfaceTone: DarkSurfaceTone? = null,
)

private val LegacyColorSchemes = mapOf(
    LegacySchemeKey(
        preset = AccentPreset.ROSE,
        darkTheme = false,
        lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
    ) to RedfaceLightColorScheme,
    LegacySchemeKey(
        preset = AccentPreset.ROSE,
        darkTheme = true,
        darkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
    ) to RedfaceDarkColorScheme,
    LegacySchemeKey(
        preset = AccentPreset.ROSE,
        darkTheme = true,
        darkSurfaceTone = DarkSurfaceTone.AMOLED,
    ) to RedfaceAmoledColorScheme,
    LegacySchemeKey(
        preset = AccentPreset.ROUGE_REDFACE1,
        darkTheme = false,
        lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
    ) to RedfaceRedLightColorScheme,
    LegacySchemeKey(
        preset = AccentPreset.ROUGE_REDFACE1,
        darkTheme = true,
        darkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
    ) to RedfaceRedDarkColorScheme,
)

// Search inside a topic: RF1 grey raised by 2 dp, the darkest light surface that carries accent text.
private val DarkestLightSurface = Color(0xFFDFDFDF)

// Hand-authored palettes for the surfaces that have none of their own. Rose dark has its AMOLED ladder above.
private val ReplacementPalettes = mapOf(
    (AccentPreset.ROSE to false) to RedfaceLightColorScheme.readableOnNewSurfaces(dark = false),
    (AccentPreset.ROUGE_REDFACE1 to false) to RedfaceRedLightColorScheme.readableOnNewSurfaces(dark = false),
    (AccentPreset.ROUGE_REDFACE1 to true) to RedfaceRedDarkColorScheme.readableOnNewSurfaces(dark = true),
)

private fun ColorScheme.readableOnNewSurfaces(dark: Boolean): ColorScheme = copy(
    primary = if (dark) {
        primaryForDarkSurfaces()
    } else {
        primary.adjustedForContrast(DarkestLightSurface, TEXT_CONTRAST, towards = Color.Black)
    },
    // Snackbar actions.
    inversePrimary = inversePrimary.adjustedForContrast(
        inverseSurface, TEXT_CONTRAST, towards = if (dark) Color.Black else Color.White,
    ),
)

private fun generatedColorScheme(options: RedfaceColorSchemeOptions): ColorScheme {
    val scheme = dynamicScheme(options)
    return if (options.darkTheme) {
        darkColorScheme(
            primary = scheme.primary.toColor(),
            onPrimary = scheme.onPrimary.toColor(),
            primaryContainer = scheme.primaryContainer.toColor(),
            onPrimaryContainer = scheme.onPrimaryContainer.toColor(),
            secondary = scheme.secondary.toColor(),
            onSecondary = scheme.onSecondary.toColor(),
            secondaryContainer = scheme.secondaryContainer.toColor(),
            onSecondaryContainer = scheme.onSecondaryContainer.toColor(),
            tertiary = scheme.tertiary.toColor(),
            onTertiary = scheme.onTertiary.toColor(),
            tertiaryContainer = scheme.tertiaryContainer.toColor(),
            onTertiaryContainer = scheme.onTertiaryContainer.toColor(),
            error = scheme.error.toColor(),
            onError = scheme.onError.toColor(),
            errorContainer = scheme.errorContainer.toColor(),
            onErrorContainer = scheme.onErrorContainer.toColor(),
            background = scheme.background.toColor(),
            onBackground = scheme.onBackground.toColor(),
            surface = scheme.surface.toColor(),
            onSurface = scheme.onSurface.toColor(),
            surfaceVariant = scheme.surfaceVariant.toColor(),
            onSurfaceVariant = scheme.onSurfaceVariant.toColor(),
            outline = scheme.outline.toColor(),
            outlineVariant = scheme.outlineVariant.toColor(),
            scrim = scheme.scrim.toColor(),
            inverseSurface = scheme.inverseSurface.toColor(),
            inverseOnSurface = scheme.inverseOnSurface.toColor(),
            inversePrimary = scheme.inversePrimary.toColor(),
            surfaceDim = scheme.surfaceDim.toColor(),
            surfaceBright = scheme.surfaceBright.toColor(),
            surfaceContainerLowest = scheme.surfaceContainerLowest.toColor(),
            surfaceContainerLow = scheme.surfaceContainerLow.toColor(),
            surfaceContainer = scheme.surfaceContainer.toColor(),
            surfaceContainerHigh = scheme.surfaceContainerHigh.toColor(),
            surfaceContainerHighest = scheme.surfaceContainerHighest.toColor(),
            surfaceTint = scheme.surfaceTint.toColor(),
        )
    } else {
        lightColorScheme(
            primary = scheme.primary.toColor(),
            onPrimary = scheme.onPrimary.toColor(),
            primaryContainer = scheme.primaryContainer.toColor(),
            onPrimaryContainer = scheme.onPrimaryContainer.toColor(),
            secondary = scheme.secondary.toColor(),
            onSecondary = scheme.onSecondary.toColor(),
            secondaryContainer = scheme.secondaryContainer.toColor(),
            onSecondaryContainer = scheme.onSecondaryContainer.toColor(),
            tertiary = scheme.tertiary.toColor(),
            onTertiary = scheme.onTertiary.toColor(),
            tertiaryContainer = scheme.tertiaryContainer.toColor(),
            onTertiaryContainer = scheme.onTertiaryContainer.toColor(),
            error = scheme.error.toColor(),
            onError = scheme.onError.toColor(),
            errorContainer = scheme.errorContainer.toColor(),
            onErrorContainer = scheme.onErrorContainer.toColor(),
            background = scheme.background.toColor(),
            onBackground = scheme.onBackground.toColor(),
            surface = scheme.surface.toColor(),
            onSurface = scheme.onSurface.toColor(),
            surfaceVariant = scheme.surfaceVariant.toColor(),
            onSurfaceVariant = scheme.onSurfaceVariant.toColor(),
            outline = scheme.outline.toColor(),
            outlineVariant = scheme.outlineVariant.toColor(),
            scrim = scheme.scrim.toColor(),
            inverseSurface = scheme.inverseSurface.toColor(),
            inverseOnSurface = scheme.inverseOnSurface.toColor(),
            inversePrimary = scheme.inversePrimary.toColor(),
            surfaceDim = scheme.surfaceDim.toColor(),
            surfaceBright = scheme.surfaceBright.toColor(),
            surfaceContainerLowest = scheme.surfaceContainerLowest.toColor(),
            surfaceContainerLow = scheme.surfaceContainerLow.toColor(),
            surfaceContainer = scheme.surfaceContainer.toColor(),
            surfaceContainerHigh = scheme.surfaceContainerHigh.toColor(),
            surfaceContainerHighest = scheme.surfaceContainerHighest.toColor(),
            surfaceTint = scheme.surfaceTint.toColor(),
        )
    }
}

private fun dynamicScheme(options: RedfaceColorSchemeOptions): DynamicScheme {
    val sourceColorHct = Hct.fromInt(options.accent.seedArgb())
    return when (options.generation.paletteStyle) {
        RedfacePaletteStyle.TONAL_SPOT -> if (sourceColorHct.hasLowChroma()) {
            SchemeMonochrome(
                sourceColorHct = sourceColorHct,
                isDark = options.darkTheme,
                contrastLevel = options.generation.contrastLevel,
                // Keep the 5.x colors: 6.0 may default to a newer spec (#1550; switching specs is a product choice).
                specVersion = ColorSpec.SpecVersion.SPEC_2021,
            )
        } else {
            SchemeTonalSpot(
                sourceColorHct = sourceColorHct,
                isDark = options.darkTheme,
                contrastLevel = options.generation.contrastLevel,
                // Keep the 5.x colors: 6.0 may default to a newer spec (#1550; switching specs is a product choice).
                specVersion = ColorSpec.SpecVersion.SPEC_2021,
            )
        }
    }
}

private fun Hct.hasLowChroma(): Boolean = chroma <= NEUTRAL_SEED_CHROMA_MAX

private fun Int.toColor(): Color = Color(toLong() and ARGB_LONG_MASK)

// HCT chroma <= 12 reads as gray : TonalSpot would force chroma 36 on an arbitrary hue (a gray seed
// came out green, styx42), and SchemeNeutral still keeps chroma 12 on that hue. Monochrome = 0 chroma.
private const val NEUTRAL_SEED_CHROMA_MAX = 12.0
private const val DEFAULT_CONTRAST_LEVEL = 0.0
private const val ARGB_LONG_MASK = 0xFFFF_FFFFL

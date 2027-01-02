package fr.forumhfr.redface2.core.ui

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import fr.forumhfr.redface2.core.domain.author.areSilverPseudosOn
import fr.forumhfr.redface2.core.domain.preferences.AccentColor
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.forSeason
import fr.forumhfr.redface2.core.domain.preferences.forumToday
import fr.forumhfr.redface2.core.domain.preferences.seasonalLook
import fr.forumhfr.redface2.core.domain.preferences.toAccentPreset
import fr.forumhfr.redface2.core.ui.browser.LocalAlwaysAskLinkApp
import fr.forumhfr.redface2.core.ui.theme.AdjustableDarkSurface
import fr.forumhfr.redface2.core.ui.theme.DisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.LocalAdjustableDarkSurface
import fr.forumhfr.redface2.core.ui.theme.LocalSeasonalDye
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.LocalFoldLongQuotes
import fr.forumhfr.redface2.core.ui.theme.LocalMidnightStage
import fr.forumhfr.redface2.core.ui.theme.LocalNavigationBarHidden
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageCorners
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageMaxWidth
import fr.forumhfr.redface2.core.ui.theme.LocalPostLineSpacing
import fr.forumhfr.redface2.core.ui.theme.LocalReadingFontScale
import fr.forumhfr.redface2.core.ui.theme.LocalReadingTileOutline
import fr.forumhfr.redface2.core.ui.theme.LocalSmileyPickerDecoration
import fr.forumhfr.redface2.core.ui.theme.LocalShowScrollbar
import fr.forumhfr.redface2.core.ui.theme.LocalSilverPseudos
import fr.forumhfr.redface2.core.ui.theme.MidnightStage
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import fr.forumhfr.redface2.core.ui.theme.RedfaceColorSchemeOptions
import fr.forumhfr.redface2.core.ui.theme.RedfaceShapes
import fr.forumhfr.redface2.core.ui.theme.RedfaceTypography
import fr.forumhfr.redface2.core.ui.theme.SeasonalDye
import fr.forumhfr.redface2.core.ui.theme.buildRedfaceColorScheme
import fr.forumhfr.redface2.core.ui.theme.dyed
import fr.forumhfr.redface2.core.ui.theme.scaledForReading
import fr.forumhfr.redface2.core.ui.theme.tileOutlineFor
import fr.forumhfr.redface2.core.ui.theme.withAdjustableDarkSurface
import fr.forumhfr.redface2.core.ui.theme.withRedfaceSlateTertiary
import fr.forumhfr.redface2.core.ui.theme.withRedfaceSurfaceTones
import fr.forumhfr.redface2.core.ui.viewer.LocalViewerBarsIntent
import fr.forumhfr.redface2.core.ui.viewer.ViewerBarsIntent
import java.time.LocalDate

@Composable
// LongParameterList: a theme composable legitimately takes several orthogonal, defaulted inputs
// (legacy dark/amoled/accent, colour bundle, reading bundle, chooser policy, content), each with
// a distinct call-site. Same stance as MaterialTheme; PR2 can drop the legacy colour parameters.
@Suppress("LongParameterList")
fun RedfaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledTheme: Boolean = false,
    // TU 2788511 — accent colour family (rose by default, vivid « REDFACE1 » red on request).
    accentColor: AccentColor = AccentColor.ROSE,
    themeColorPreferences: ThemeColorPreferences? = null,
    // #287 — reading presets (density + font scale) bundled into one param to keep the parameter
    // list within detekt's LongParameterList budget.
    reading: ReadingDisplaySettings = ReadingDisplaySettings(),
    // #1207 — chooser policy is global and read by the external-link menu leaves.
    alwaysAskLinkApp: Boolean = false,
    dynamicColor: Boolean = false,
    // Only the app root passes the date: without it no seasonal look applies, so previews and tests
    // render the same on December 24th as on any other day.
    today: LocalDate? = null,
    content: @Composable () -> Unit,
) {
    val storedColorPreferences = themeColorPreferences ?: legacyThemeColorPreferences(
        amoledTheme = amoledTheme,
        accentColor = accentColor,
        dynamicColor = dynamicColor,
    )
    val resolvedColorPreferences = today?.let(storedColorPreferences::forSeason) ?: storedColorPreferences
    val viewerBarsIntent = remember { ViewerBarsIntent() }
    val dye = today?.let(storedColorPreferences::seasonalLook)?.let { SeasonalDye.of(it, darkTheme) }
    val scheme = rememberRedfacePalette(darkTheme, resolvedColorPreferences)
    val palette = remember(scheme, dye) { if (dye != null) scheme.dyed(dye) else scheme }
    val tone = resolvedColorPreferences.darkSurfaceTone
    val adjustable = remember(darkTheme, tone, palette) {
        if (darkTheme && tone is DarkSurfaceTone.Adjustable) AdjustableDarkSurface(tone, palette) else null
    }
    val colorScheme = adjustable?.scheme ?: palette
    val tileOutline = remember(darkTheme, resolvedColorPreferences.lightSurfaceTone, colorScheme.outlineVariant) {
        tileOutlineFor(resolvedColorPreferences.lightSurfaceTone, darkTheme, colorScheme.outlineVariant)
    }

    CompositionLocalProvider(
        LocalAdjustableDarkSurface provides adjustable,
        LocalReadingTileOutline provides tileOutline,
        LocalDisplayMetrics provides DisplayMetrics.of(reading.density),
        LocalReadingFontScale provides reading.fontScale.factor,
        LocalPostLineSpacing provides reading.postLineSpacing,
        // #332 — expose the « fold long quotes » preference to the post renderer (read via
        // LocalFoldLongQuotes.current in QuoteBlock) so flipping the toggle re-renders posts.
        LocalFoldLongQuotes provides reading.foldLongQuotes,
        // #105 — expose the « afficher l'ascenseur » preference to the reading scrollbar (read via
        // LocalShowScrollbar.current in LazyListScrollbar) so flipping the toggle hides/shows it.
        LocalShowScrollbar provides reading.showScrollbar,
        // #991 — expose the maximum fImage width to all post content-image paths.
        LocalPostImageMaxWidth provides reading.postImageMaxWidth,
        // #1412 — keep the block height cap stable when system bars appear or disappear.
        LocalNavigationBarHidden provides reading.navigationBarHidden,
        // #985 — expose the selected corner shape to all post content-image paths.
        LocalPostImageCorners provides reading.postImageCorners,
        // #989 — expose the picker's cell delimiter (read via LocalSmileyPickerDecoration.current in
        // SmileyPickerGrid) so switching the setting re-decorates the grid.
        LocalSmileyPickerDecoration provides reading.smileyPickerDecoration,
        LocalAlwaysAskLinkApp provides alwaysAskLinkApp,
        // #1388 — one holder shared by the fullscreen image viewer (which publishes its intent) and
        // the shell's SystemBarsOwnerEffect (the single writer of the window system bars). Plain
        // `remember`: an activity re-creation rebuilds it empty on purpose, because the viewer's own
        // chrome state is not saved either — the shell seeds the first frame from its active route.
        LocalViewerBarsIntent provides viewerBarsIntent,
        LocalSeasonalDye provides dye,
        LocalMidnightStage provides remember { MidnightStage() },
        LocalSilverPseudos provides (today != null && areSilverPseudosOn(today)),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            // #287 — scale the reading typography by the font-size preset (identity at M).
            typography = RedfaceTypography.scaledForReading(reading.fontScale.factor),
            shapes = RedfaceShapes,
            content = content,
        )
    }
}

/** The editor needs the dark surface these colours give, even while the app is light or dressed for a season. */
@Composable
fun rememberDarkSurfaceColor(preferences: ThemeColorPreferences): Color =
    rememberRedfacePalette(darkTheme = true, preferences).surface

@Composable
private fun rememberRedfacePalette(darkTheme: Boolean, preferences: ThemeColorPreferences): ColorScheme {
    val context = LocalContext.current
    val tone = preferences.darkSurfaceTone
    // Keep the expensive accent generation out of slider updates.
    val base = if (darkTheme && tone is DarkSurfaceTone.Adjustable) {
        preferences.copy(darkSurfaceTone = DarkSurfaceTone.Amoled)
    } else {
        preferences
    }
    val palette = remember(context, darkTheme, base) { redfaceColorScheme(context, darkTheme, base) }
    return remember(palette, darkTheme, tone) {
        if (darkTheme && tone is DarkSurfaceTone.Adjustable) palette.withAdjustableDarkSurface(tone) else palette
    }
}

/**
 * Resolves the effective [ColorScheme] from the theme inputs. Extracted from [RedfaceTheme] to keep
 * the composable simple (detekt complexity) and the precedence explicit:
 * dynamic colour (Android 12+) wins, then static legacy/manual or seeded colour generation, then
 * the requested Redface surface tone. [RedfaceTheme] then applies the seasonal dye and, on an
 * adjustable dark background, lightens the reading ink a system palette may supply too dark.
 */
private fun redfaceColorScheme(
    context: Context,
    darkTheme: Boolean,
    preferences: ThemeColorPreferences,
): ColorScheme = when {
    preferences.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        dynamicColorScheme(context, darkTheme, preferences)
    else -> buildRedfaceColorScheme(
        RedfaceColorSchemeOptions(
            accent = preferences.accent,
            darkTheme = darkTheme,
            lightSurfaceTone = preferences.lightSurfaceTone,
            darkSurfaceTone = preferences.darkSurfaceTone,
        ),
    )
}

/**
 * Static (non-dynamic) scheme resolution kept for legacy callers and JVM tests.
 *
 * ROSE + AMOLED preserves the historical manual AMOLED scheme. Other AMOLED accents keep their
 * chromatic seed and only replace the dark surfaces with true black.
 */
internal fun staticColorScheme(
    darkTheme: Boolean,
    amoledTheme: Boolean,
    accentColor: AccentColor,
): ColorScheme = buildRedfaceColorScheme(
    RedfaceColorSchemeOptions(
        accent = ThemeAccent.Preset(accentColor.toAccentPreset()),
        darkTheme = darkTheme,
        lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
        darkSurfaceTone = if (amoledTheme) DarkSurfaceTone.AMOLED else DarkSurfaceTone.MATERIAL_TINTED,
    ),
)

/**
 * Dynamic colour supplies chromatic roles; Redface still owns the surface tone and slate tertiary.
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun dynamicColorScheme(
    context: Context,
    darkTheme: Boolean,
    preferences: ThemeColorPreferences,
): ColorScheme {
    val scheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return scheme
        .withRedfaceSurfaceTones(
            darkTheme = darkTheme,
            lightSurfaceTone = preferences.lightSurfaceTone,
            darkSurfaceTone = preferences.darkSurfaceTone,
        )
        .withRedfaceSlateTertiary(darkTheme)
}

private fun legacyThemeColorPreferences(
    amoledTheme: Boolean,
    accentColor: AccentColor,
    dynamicColor: Boolean,
): ThemeColorPreferences = ThemeColorPreferences(
    accent = ThemeAccent.Preset(accentColor.toAccentPreset()),
    lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
    darkSurfaceTone = if (amoledTheme) DarkSurfaceTone.AMOLED else DarkSurfaceTone.MATERIAL_TINTED,
    dynamicColorEnabled = dynamicColor,
)

/**
 * MainActivity cold-start bridge: resolve the same first-frame background as [RedfaceTheme] from
 * the synchronous bootstrap mirror before the first composition exists.
 */
fun redfaceBootstrapWindowBackground(
    context: Context,
    darkTheme: Boolean,
    preferences: ThemeColorPreferences,
): androidx.compose.ui.graphics.Color = 
    redfaceColorScheme(context, darkTheme, preferences.forSeason(forumToday())).background

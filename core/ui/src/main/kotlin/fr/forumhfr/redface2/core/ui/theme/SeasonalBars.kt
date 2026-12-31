package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import fr.forumhfr.redface2.core.domain.preferences.SeasonalLook
import fr.forumhfr.redface2.core.ui.viewer.LocalViewerBarsIntent

const val SEASONAL_BAND_TAG = "seasonal_band"
const val SEASONAL_STATUS_BAR_TAG = "seasonal_status_bar"

/** For a screen that must adapt its layering to the opaque seasonal bar. */
@Composable
@ReadOnlyComposable
fun isSeasonalLookOn(): Boolean = LocalSeasonalDye.current != null

/**
 * Background of a floating top bar: the seasonal one when a look is on, else the screen's own [brush].
 * [alpha] is read while drawing, so animating it redraws the bar without recomposing its content.
 */
@Composable
fun Modifier.topBarBackground(brush: Brush, alpha: () -> Float = { 1f }): Modifier =
    LocalSeasonalDye.current?.let { dye -> seasonalBackground(dye) }
        ?: drawBehind { drawRect(brush, alpha = alpha()) }

@Composable
private fun Modifier.seasonalBackground(dye: SeasonalDye): Modifier = when (dye.look) {
    SeasonalLook.CHRISTMAS -> background(dye.bar)
    SeasonalLook.NEW_YEAR -> midnightCity(dye)
}

/** Closes a seasonal top bar: the knitted motifs, or room for the front row of the city drawn behind. */
@Composable
fun SeasonalBand() {
    val dye = LocalSeasonalDye.current ?: return
    val band = Modifier.fillMaxWidth().height(SweaterBandHeight).testTag(SEASONAL_BAND_TAG)
    Box(if (dye.look == SeasonalLook.CHRISTMAS) band.sweaterBand(dye) else band)
}

/**
 * Wraps a screen's top app bar. Off, it is the bar itself. On, the bar is composed under a coherent
 * scheme, so its title, icons, page pill and menus stay readable without any per-colour override. The bar
 * itself takes [seasonalTopAppBarColors].
 */
@Composable
fun SeasonalTopBar(content: @Composable () -> Unit) {
    val dye = LocalSeasonalDye.current
    if (dye == null) {
        content()
        return
    }
    Column(if (dye.look == SeasonalLook.NEW_YEAR) Modifier.collapsedCityHeight().midnightCity(dye) else Modifier) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.onBar(dye),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content,
        )
        SeasonalBand()
    }
}

/** A bar folded by scrolling still shows the whole front row, clock included, under the status bar. */
@Composable
private fun Modifier.collapsedCityHeight(): Modifier {
    val statusBar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    return heightIn(min = statusBar + CityFrontHeight)
}

/** Colours of a top app bar inside [SeasonalTopBar]: see-through over the city, else the screen's own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun seasonalTopAppBarColors(scrolledContainerColor: Color = Color.Unspecified): TopAppBarColors =
    if (LocalSeasonalDye.current?.look == SeasonalLook.NEW_YEAR) {
        TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        )
    } else {
        TopAppBarDefaults.topAppBarColors(scrolledContainerColor = scrolledContainerColor)
    }

/** Gives a category band the colours of the look; off, it is [content] itself. */
@Composable
fun SeasonalCategoryBand(content: @Composable () -> Unit) {
    val dye = LocalSeasonalDye.current
    if (dye == null) {
        content()
        return
    }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = dye.bandAccent,
            secondaryContainer = dye.band,
            onSecondaryContainer = dye.onBand,
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}

/**
 * Paints the status bar over EVERY screen, including those without a top app bar, because the window has
 * a single icon contrast for all of them (light icons, see `SystemBarsOwnerEffect`). The fullscreen image
 * viewer keeps its own black backdrop.
 */
@Composable
fun SeasonalStatusBar(viewerRouteActive: Boolean, modifier: Modifier = Modifier) {
    val dye = LocalSeasonalDye.current
    if (dye == null || viewerRouteActive || LocalViewerBarsIntent.current.active) return
    val strip = modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
    val painted = when (dye.look) {
        SeasonalLook.CHRISTMAS -> strip.background(dye.bar)
        SeasonalLook.NEW_YEAR -> strip.midnightSky(dye)
    }
    Box(painted.testTag(SEASONAL_STATUS_BAR_TAG))
}

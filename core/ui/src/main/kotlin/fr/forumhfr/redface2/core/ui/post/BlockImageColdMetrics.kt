package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.ui.theme.LocalNavigationBarHidden

/**
 * #1412 (§3, v1.6-15) — count overlapping insets once per edge using full bar heights.
 * In full-screen mode only the cutout reserves space at the bottom.
 */
@Suppress("LongParameterList") // Window height, two edges per inset source and the reading preference.
internal fun usefulWindowHeightPx(
    containerHeightPx: Int,
    barsTopPx: Int,
    barsBottomPx: Int,
    cutoutTopPx: Int,
    cutoutBottomPx: Int,
    navigationBarHidden: Boolean,
): Int {
    val topPx = maxOf(barsTopPx, cutoutTopPx)
    val bottomPx = if (navigationBarHidden) cutoutBottomPx else maxOf(barsBottomPx, cutoutBottomPx)
    return (containerHeightPx - topPx - bottomPx).coerceAtLeast(0)
}

/**
 * #993 ([AMENDEMENT-v1.5-5]) — coefficient proportionnel du cap de hauteur, porté de 0,5 à 0,70 :
 * une image bloc peut occuper 70 % de la fenêtre UTILE, contre 50 % auparavant. Ce n'est pas un
 * littéral technique mais une constante normative : la décision porte sur la part d'écran qu'une
 * image a le droit de confisquer, et 0,70 laisse 212,4 dp de contexte sur les 708 dp utiles d'un
 * S10e en portrait (en-tête de post + deux ou trois lignes de prose) là où 0,85 n'en aurait
 * laissé que 106,2.
 */
private const val BLOCK_IMAGE_COLD_CAP_USEFUL_HEIGHT_FRACTION = 0.70f

/** `capBlocPx = min(hauteurUtilePx, max(400dp→px, 0,70 × hauteurUtilePx))`. */
internal fun blockImageColdCapPx(usefulHeightPx: Int, floor400DpPx: Float): Float =
    minOf(
        usefulHeightPx.toFloat(),
        maxOf(
            floor400DpPx,
            usefulHeightPx * BLOCK_IMAGE_COLD_CAP_USEFUL_HEIGHT_FRACTION,
        ),
    )

/** Cold slot §6 : width = fImage × available ; height = min(capBloc, max(160 dp, 0,75 × width)). */
internal fun coldBlockSlotDp(
    availableWidthDp: Float,
    capBlocDp: Float,
    postImageMaxWidth: PostImageMaxWidth,
): Pair<Float, Float> {
    val width = availableWidthDp * postImageMaxWidth.fraction
    val height = minOf(capBlocDp, maxOf(COLD_BLOCK_MIN_HEIGHT_DP, width * COLD_BLOCK_RATIO))
    return width to height
}

internal const val COLD_BLOCK_MIN_HEIGHT_DP = 160f
internal const val COLD_BLOCK_RATIO = 0.75f

/** Shared cap in dp for cold and measured block images, independent of system bar visibility. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberBlockImageColdCapDp(): Float {
    val density = LocalDensity.current
    val systemBars = WindowInsets.systemBarsIgnoringVisibility
    val cutout = WindowInsets.displayCutout
    val usefulHeightPx = usefulWindowHeightPx(
        containerHeightPx = LocalWindowInfo.current.containerSize.height,
        barsTopPx = systemBars.getTop(density),
        barsBottomPx = systemBars.getBottom(density),
        cutoutTopPx = cutout.getTop(density),
        cutoutBottomPx = cutout.getBottom(density),
        navigationBarHidden = LocalNavigationBarHidden.current,
    )
    val capPx = blockImageColdCapPx(
        usefulHeightPx = usefulHeightPx,
        floor400DpPx = with(density) { 400.dp.toPx() },
    )
    return with(density) { capPx.toDp().value }
}

package fr.forumhfr.redface2.core.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle

/**
 * Horizontal geometry of a [ForumListRow], shared with what is stacked on it in the flags list, the top
 * bar and the category headers. The gutter is 4 dp under Material's usual 16 dp, because every dp on the
 * left is taken from titles that often get truncated.
 */
object ForumListRowGeometry {
    val Gutter: Dp = 12.dp

    /**
     * Between the leading marker and the title, and between the title and the « +N » pill. Same as
     * [Gutter], so that the marker has equal room on both sides.
     */
    val MarkerGap: Dp = Gutter

    val StripeWidth: Dp = 4.dp
    val DotSize: Dp = 12.dp
    val PastilleSize: Dp = 30.dp

    /** Where the titles start behind this [marker], from the edge of the screen. */
    fun titleStart(marker: MarkerStyle): Dp = Gutter + MarkerGap + when (marker) {
        MarkerStyle.STRIPE -> StripeWidth
        MarkerStyle.DOT -> DotSize
        MarkerStyle.PASTILLE -> PastilleSize
    }
}

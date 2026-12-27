package fr.forumhfr.redface2.core.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Horizontal geometry of a [ForumListRow], shared with what is stacked on it in the flags list: the top
 * bar and the category pill start on the same [Gutter], the icons of the other category headers are
 * centred over the pastilles. The gutter is 4 dp under Material's usual 16 dp, because every dp on the
 * left is taken from titles that often get truncated.
 */
object ForumListRowGeometry {
    val Gutter: Dp = 12.dp

    /**
     * Between the leading marker and the title, and before the trailing « +N » pill. Same as [Gutter], so
     * that the marker has equal room on both sides.
     */
    val MarkerGap: Dp = Gutter

    /** Diameter of the widest leading marker, the category pastille. */
    val PastilleSize: Dp = 30.dp

    /** Where a title starts behind a pastille; category names line up on it. */
    val PastilleTitleStart: Dp = Gutter + PastilleSize + MarkerGap
}

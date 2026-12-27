package fr.forumhfr.redface2.core.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Horizontal geometry of a [ForumListRow], shared with what is stacked on it: the category headers and
 * the flags top bar start on the same [Gutter]. It is 4 dp under Material's usual 16 dp, because every
 * dp on the left is taken from titles that often get truncated.
 */
object ForumListRowGeometry {
    val Gutter: Dp = 12.dp

    /** Between the leading marker and the title, and before the trailing « +N » pill. */
    val MarkerGap: Dp = 8.dp

    /** Diameter of the widest leading marker, the category pastille. */
    val PastilleSize: Dp = 30.dp

    /** Where a title starts behind a pastille; category names line up on it. */
    val PastilleTitleStart: Dp = Gutter + PastilleSize + MarkerGap
}

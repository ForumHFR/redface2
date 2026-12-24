package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import fr.forumhfr.redface2.core.domain.author.isRf2Creator
import fr.forumhfr.redface2.core.domain.author.isRf2Regular

/** Metal used by [fr.forumhfr.redface2.core.ui.post.CreatorPseudoText]. */
enum class PseudoSheen { GOLD, SILVER }

/** Off unless the app root passes a date on which silver pseudos are shown. */
internal val LocalSilverPseudos = staticCompositionLocalOf { false }

/**
 * Metal of [author]'s pseudo, or `null` for a plain one. Remembered per author: the canonicalisation
 * must not run on every recomposition of a hot list row.
 */
@Composable
fun rememberPseudoSheen(author: String): PseudoSheen? {
    val silver = LocalSilverPseudos.current
    return remember(author, silver) {
        when {
            isRf2Creator(author) -> PseudoSheen.GOLD
            silver && isRf2Regular(author) -> PseudoSheen.SILVER
            else -> null
        }
    }
}

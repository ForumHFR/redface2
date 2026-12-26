package fr.forumhfr.redface2.core.ui.post

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.ui.theme.LocalChristmasSweater
import fr.forumhfr.redface2.core.ui.theme.SweaterYarn
import fr.forumhfr.redface2.core.ui.theme.VividFir

/**
 * Author/date identity-band colours for reading post cards.
 *
 * SUBTLE keeps the historical `contentColorFor(secondaryContainer)` resolution so existing equal-role
 * schemes do not drift. VIVID uses the solid accent pair: `primary` / `onPrimary`.
 */
@Composable
fun postHeaderColors(emphasis: PostHeaderEmphasis): ReadingPostHeaderColors {
    LocalChristmasSweater.current?.let { yarn -> return yarn.postHeaderColors(emphasis) }
    val scheme = MaterialTheme.colorScheme
    val subtleContainer = scheme.secondaryContainer
    return postHeaderColors(
        emphasis = emphasis,
        scheme = scheme,
        subtleContentColor = contentColorFor(subtleContainer),
    )
}

/** Fir green post headers, against the red bars. */
internal fun SweaterYarn.postHeaderColors(emphasis: PostHeaderEmphasis): ReadingPostHeaderColors = when (emphasis) {
    PostHeaderEmphasis.SUBTLE -> ReadingPostHeaderColors(containerColor = fir, contentColor = onFir)
    PostHeaderEmphasis.VIVID -> ReadingPostHeaderColors(containerColor = VividFir, contentColor = Color.White)
}

/**
 * Band of the post the reader landed on (last read, quote or link target). Keeps the slate tertiary
 * pair, except in season: slate looked like a header the green had missed.
 */
@Composable
fun highlightedPostHeaderColors(): ReadingPostHeaderColors {
    LocalChristmasSweater.current?.let { yarn -> return ReadingPostHeaderColors(yarn.moss, yarn.onMoss) }
    val scheme = MaterialTheme.colorScheme
    return ReadingPostHeaderColors(scheme.tertiaryContainer, scheme.onTertiaryContainer)
}

/** Pure overload used by colour-contract tests. */
internal fun postHeaderColors(
    emphasis: PostHeaderEmphasis,
    scheme: ColorScheme,
    subtleContentColor: Color = scheme.onSecondaryContainer,
): ReadingPostHeaderColors = when (emphasis) {
    PostHeaderEmphasis.SUBTLE -> ReadingPostHeaderColors(
        containerColor = scheme.secondaryContainer,
        contentColor = subtleContentColor,
    )
    PostHeaderEmphasis.VIVID -> ReadingPostHeaderColors(
        containerColor = scheme.primary,
        contentColor = scheme.onPrimary,
    )
}

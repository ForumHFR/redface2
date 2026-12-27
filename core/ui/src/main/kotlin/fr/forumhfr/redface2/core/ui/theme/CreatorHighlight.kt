package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.ui.motion.rememberAnimationsEnabled

/**
 * #221 — the gold "sheen" [Brush] applied to a Redface 2 creator's pseudo (see
 * [fr.forumhfr.redface2.core.domain.author.isRf2Creator]). A metallic base gold with a brighter band
 * that slowly sweeps across the text — the "doré étincelant" easter egg.
 *
 * The palette follows [background], the colour really painted behind the pseudo: a deeper gold on light
 * ones, a brighter gold on dark ones. A vivid header is dark in a light theme, and the reverse.
 *
 * Accessibility (#221 §5 "réduire les animations") : when the OS animator scale is 0
 * ([rememberAnimationsEnabled], same source Compose's own animations honour) the sweep is dropped and a
 * STATIC base→highlight→base gold gradient is returned — the pseudo still reads "doré", just without
 * motion.
 *
 * Caller note: read the returned brush from a LEAF composable (e.g. a dedicated pseudo `Text`) so the
 * per-frame animation invalidates only that text node, never the enclosing post card.
 */
@Composable
fun rememberCreatorPseudoBrush(
    sheen: PseudoSheen = PseudoSheen.GOLD,
    background: Color = MaterialTheme.colorScheme.surface,
): Brush {
    val moving = rememberAnimationsEnabled()
    val metal = remember(sheen, background, moving) {
        if (moving) movingSheenColors(sheen, background) else pseudoSheenColors(sheen, background)
    }

    if (!moving) {
        return remember(metal) { Brush.linearGradient(listOf(metal.base, metal.highlight, metal.base)) }
    }

    val transition = rememberInfiniteTransition(label = "creator_gold")
    val travel by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = CREATOR_SHEEN_PERIOD_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "creator_gold_sheen",
    )
    return creatorSheenBrush(travel, metal.base, metal.highlight)
}

/**
 * The [sheen] palette of the sweep. On a dark background both ends read as text. On a light one only
 * the base does: a glint held to that limit is too dark to shine. It is narrow and passes, so it only
 * has to stay darker than [background], enough for the letters under it not to vanish.
 */
internal fun movingSheenColors(sheen: PseudoSheen, background: Color): PseudoSheenColors {
    if (isDark(background)) return pseudoSheenColors(sheen, background)
    val metal = when (sheen) {
        PseudoSheen.GOLD -> GoldLightMoving
        PseudoSheen.SILVER -> SilverLightMoving
    }
    val highlight = metal.highlight.towards(Color.Black) {
        it.luminance() < background.luminance() && contrast(it, background) >= GLINT_CONTRAST
    }
    val base = metal.base.towards(Color.Black) {
        contrast(it, background) >= SHEEN_CONTRAST && contrast(it, highlight) >= SWEEP_CONTRAST
    }
    return PseudoSheenColors(base, highlight)
}

/** Whether white reads better than black on [background]. */
private fun isDark(background: Color): Boolean =
    contrast(Color.White, background) >= contrast(Color.Black, background)

/**
 * The [sheen] palette for [background], moved towards white or black just enough for both of its ends,
 * hence every shade of the sweep, to read as text. The accent of a vivid header can be any colour.
 *
 * The end nearest that limit then moves on until the sweep shows: corrected alone, both ends could
 * land on the same shade. On a mid-tone background legibility leaves less room, and comes first.
 */
internal fun pseudoSheenColors(sheen: PseudoSheen, background: Color): PseudoSheenColors {
    val onDark = isDark(background)
    val metal = when (sheen) {
        PseudoSheen.GOLD -> if (onDark) GoldDark else GoldLight
        PseudoSheen.SILVER -> if (onDark) SilverDark else SilverLight
    }
    val limit = if (onDark) Color.White else Color.Black
    val base = metal.base.towards(limit) { contrast(it, background) >= SHEEN_CONTRAST }
    val highlight = metal.highlight.towards(limit) { contrast(it, background) >= SHEEN_CONTRAST }
    return if (onDark) {
        PseudoSheenColors(base, highlight.towards(limit) { contrast(it, base) >= SWEEP_CONTRAST })
    } else {
        PseudoSheenColors(base.towards(limit) { contrast(it, highlight) >= SWEEP_CONTRAST }, highlight)
    }
}

/** First shade on the way to [limit] that is [enough], else [limit], which reads at 4.5:1 on any background. */
private inline fun Color.towards(limit: Color, enough: (Color) -> Boolean): Color {
    for (step in 0..CONTRAST_STEPS) {
        val shade = lerp(this, limit, step.toFloat() / CONTRAST_STEPS)
        if (enough(shade)) return shade
    }
    return limit
}

private fun contrast(first: Color, second: Color): Float {
    val a = first.luminance() + CONTRAST_OFFSET
    val b = second.luminance() + CONTRAST_OFFSET
    return maxOf(a, b) / minOf(a, b)
}

/**
 * A base-gold gradient carrying a narrow [highlight] band centred at the swept position. [travel] in
 * [0, 1] moves the band from off-left to off-right (it sits outside the text most of the period, so the
 * pseudo rests as plain gold between sweeps).
 */
private fun creatorSheenBrush(travel: Float, base: Color, highlight: Color): Brush =
    Brush.linearGradient(colorStops = creatorSheenStops(travel, base, highlight).toTypedArray())

/**
 * Builds the gradient colour stops for a sweep position. Every interior stop is added only while it
 * lies STRICTLY inside `(0, 1)`, so the endpoints `0f`/`1f` are never duplicated and the resulting list
 * is guaranteed strictly increasing — `Brush.linearGradient` rejects out-of-order / duplicate stops at
 * the band's extremities (`travel = 0` → right edge at `0f`; `travel = 1` → left edge at `1f`). Pure and
 * `internal` so [CreatorHighlightTest] can assert the monotonicity invariant across the whole sweep.
 */
internal fun creatorSheenStops(travel: Float, base: Color, highlight: Color): List<Pair<Float, Color>> {
    // Map travel so the band fully enters and exits: centre runs from -BAND to 1 + BAND.
    val centre = travel * (1f + 2f * SHEEN_BAND) - SHEEN_BAND
    return buildList {
        add(0f to base)
        val left = centre - SHEEN_BAND
        if (left > 0f && left < 1f) add(left to base)
        if (centre > 0f && centre < 1f) add(centre to highlight)
        val right = centre + SHEEN_BAND
        if (right > 0f && right < 1f) add(right to base)
        add(1f to base)
    }
}

/** Half-width of the bright sweeping band, as a fraction of the text width. */
private const val SHEEN_BAND = 0.22f

/** One full sweep. Slow enough to read as a gentle shimmer, not a strobe. */
private const val CREATOR_SHEEN_PERIOD_MS = 2600

/** WCAG AA text is 4.5:1. The margin covers the shades between both ends, slightly darker than either. */
private const val SHEEN_CONTRAST = 4.7f

/** Gap between both ends below which the sweep cannot be seen. */
private const val SWEEP_CONTRAST = 1.3f

/** Least contrast of the passing glint with a light background. */
private const val GLINT_CONTRAST = 1.25f
private const val CONTRAST_OFFSET = 0.05f
private const val CONTRAST_STEPS = 20

// Without motion the highlight stays at the centre of the text, so both ends are dark enough to read on
// white (#221 §5). The hue leans to orange: a dark yellow turns olive.
private val GoldLight = PseudoSheenColors(base = Color(0xFF5C3600), highlight = Color(0xFFA05F00))
private val GoldLightMoving = PseudoSheenColors(base = Color(0xFF8F5600), highlight = Color(0xFFFFC233))

// Brighter gold on dark / AMOLED where a deep gold would be muddy.
private val GoldDark = PseudoSheenColors(base = Color(0xFFD4AF37), highlight = Color(0xFFFFE9A8))

// Cool greys.
private val SilverLight = PseudoSheenColors(base = Color(0xFF2A3642), highlight = Color(0xFF5F7183))
private val SilverLightMoving = PseudoSheenColors(base = Color(0xFF52606E), highlight = Color(0xFFB9C8D6))
private val SilverDark = PseudoSheenColors(base = Color(0xFFB4C0CC), highlight = Color(0xFFFFFFFF))

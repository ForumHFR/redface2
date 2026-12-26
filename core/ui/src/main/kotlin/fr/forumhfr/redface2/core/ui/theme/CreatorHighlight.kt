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
 * Two palettes keep the pseudo legible on every theme: a deeper gold on light backgrounds (so it does
 * not wash out on white) and a brighter gold on dark ones. The choice follows [background], the colour
 * really painted behind the pseudo: a vivid header is dark in a light theme, and the reverse.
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
    val metal = remember(sheen, background) { pseudoSheenColors(sheen, background) }

    if (!rememberAnimationsEnabled()) {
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
 * The [sheen] palette for [background], moved towards white or black just enough for both of its ends,
 * hence every shade of the sweep, to read as text. The accent of a vivid header can be any colour.
 */
internal fun pseudoSheenColors(sheen: PseudoSheen, background: Color): PseudoSheenColors {
    val onDark = contrast(Color.White, background) >= contrast(Color.Black, background)
    val metal = when (sheen) {
        PseudoSheen.GOLD -> if (onDark) GoldDark else GoldLight
        PseudoSheen.SILVER -> if (onDark) SilverDark else SilverLight
    }
    val limit = if (onDark) Color.White else Color.Black
    return PseudoSheenColors(
        base = metal.base.readableOn(background, limit),
        highlight = metal.highlight.readableOn(background, limit),
    )
}

/** Ends on [limit], which always reads: black or white reaches 4.5:1 on any opaque colour. */
private fun Color.readableOn(background: Color, limit: Color): Color =
    (0..CONTRAST_STEPS).asSequence()
        .map { step -> lerp(this, limit, step.toFloat() / CONTRAST_STEPS) }
        .firstOrNull { contrast(it, background) >= SHEEN_CONTRAST }
        ?: limit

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
private const val CONTRAST_OFFSET = 0.05f
private const val CONTRAST_STEPS = 20

// Deeper gold on light surfaces so the SemiBold pseudo keeps enough contrast on white. The highlight
// also sits at the centre of the STATIC reduce-motion gradient, so it must be legible there too.
// A pale gold (#FFD700 / the earlier #C8901A ≈2.7:1) is inherently low-contrast on white, so on light
// we trade sparkle for readability (#221 §5); the full brilliance lives on the dark palette below.
private val GoldLight = PseudoSheenColors(base = Color(0xFF7A5C00), highlight = Color(0xFF946E00))

// Brighter gold on dark / AMOLED where a deep gold would be muddy.
private val GoldDark = PseudoSheenColors(base = Color(0xFFD4AF37), highlight = Color(0xFFFFE9A8))

// Cool greys.
private val SilverLight = PseudoSheenColors(base = Color(0xFF303C48), highlight = Color(0xFF4A5A6A))
private val SilverDark = PseudoSheenColors(base = Color(0xFFB4C0CC), highlight = Color(0xFFFFFFFF))

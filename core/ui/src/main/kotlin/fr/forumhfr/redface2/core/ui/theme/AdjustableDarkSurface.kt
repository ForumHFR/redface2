package fr.forumhfr.redface2.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.ui.post.READING_POST_SIGNATURE_ALPHA
import fr.forumhfr.redface2.core.ui.post.moderationHighlightColors
import fr.forumhfr.redface2.core.ui.post.spoilerContainerColor
import kotlin.math.abs
import kotlin.math.roundToInt

/** Null outside adjustable dark mode, including a light preview nested in a dark theme. */
internal val LocalAdjustableDarkSurface = staticCompositionLocalOf<AdjustableDarkSurface?> { null }

/** Resolved once per theme. Neither scrolling nor changing row weights should trigger a contrast search. */
internal class AdjustableDarkSurface(val tone: Adjustable, palette: ColorScheme) {
    val ego = egoHighlightColors(palette.surface, tone.level)
    val moderation = moderationHighlightColors(palette.surface, tone.level)
    val spoiler = spoilerContainerColor(palette, tone.level)
    val signatureAlpha = READING_POST_SIGNATURE_ALPHA + SIGNATURE_LIFT * tone.level / Adjustable.MAX_LEVEL

    // A wallpaper can supply much darker inks than our seeds. The subdued signature on an EgoPost
    // is the tightest reading pair. Zero must preserve the system's original AMOLED roles too.
    val scheme = if (tone.level == 0) palette else palette.copy(
        onSurface = readingInk(palette.onSurface),
        onSurfaceVariant = readingInk(palette.onSurfaceVariant),
        primary = readingInk(palette.primary),
    )

    private fun readingInk(ink: Color) = ink.lightenedForContrast(ego.postContainer, TEXT_CONTRAST, signatureAlpha)

    private val standard = standardDarkRows(scheme, tone.level)
    // The two larger presets differ in typography alone.
    private val prominent = ForumRowColors(
        plain = forumRowTextColors(false, scheme, ForumRowTextStyle.PROMINENT_TITLES),
        faded = forumRowTextColors(true, scheme, ForumRowTextStyle.PROMINENT_TITLES),
    )

    fun rowColors(style: ForumRowTextStyle, faded: Boolean): ForumRowTextColors {
        val rows = if (style == ForumRowTextStyle.STANDARD) standard else prominent
        return if (faded) rows.faded else rows.plain
    }
}

/** The receiver is the actual AMOLED scheme, including any hand-authored surfaces and surface tint. */
internal fun ColorScheme.withAdjustableDarkSurface(tone: Adjustable): ColorScheme {
    if (tone.level == 0) return this
    val tint = resolveTint(primary, tone)
    val base = tint.background(tone.level)
    fun raised(start: Color, target: Int) = tint.interpolate(start, Color(target, target, target), tone.level)
    return copy(
        background = base,
        surface = base,
        surfaceDim = base,
        surfaceContainerLowest = base,
        surfaceContainerLow = raised(surfaceContainerLow, LOW),
        surfaceContainer = raised(surfaceContainer, CARD),
        surfaceContainerHigh = raised(surfaceContainerHigh, HIGH),
        surfaceContainerHighest = raised(surfaceContainerHighest, QUOTE),
        surfaceBright = raised(surfaceBright, SPOILER),
        surfaceVariant = raised(surfaceVariant, VARIANT),
        outlineVariant = raised(outlineVariant, OUTLINE_VARIANT),
    )
}

/** Semantic containers and titles keep their own hue, independent of the surface tint. */
internal fun interpolateDarkColor(start: Color, end: Color, level: Int?): Color =
    if (level == null || level == 0) start else NoTint.interpolate(start, end, level)

private fun resolveTint(primary: Color, tone: Adjustable): Tint {
    val r = primary.red.byteValue()
    val g = primary.green.byteValue()
    val b = primary.blue.byteValue()
    val range = maxOf(r, g, b) - minOf(r, g, b)
    if (!tone.tinted || range == 0) return NoTint
    val scale = MAX_TINT * tone.level / Adjustable.MAX_LEVEL / maxOf(MIN_ACCENT_RANGE, range)
    val mean = RED_WEIGHT * r + GREEN_WEIGHT * g + BLUE_WEIGHT * b
    val red = (r - mean) * scale
    val green = (g - mean) * scale
    val blue = (b - mean) * scale
    // Centring cancels the linear term. Above the sRGB knee, subtract the second-order
    // luminance lift (variance times f'' / 2f') before rounding, without iterating over colours.
    val variance = RED_WEIGHT * red * red + GREEN_WEIGHT * green * green + BLUE_WEIGHT * blue * blue
    val lift = if (tone.level <= LINEAR_LIMIT) 0.0 else HALF_EXPONENT_DELTA * variance / (tone.level + SRGB_OFFSET)
    return Tint(red - lift, green - lift, blue - lift)
}

private class Tint(val red: Double, val green: Double, val blue: Double) {
    fun background(level: Int): Color {
        val grey = Color(level, level, level)
        if (this === NoTint) return grey
        val r = (level + red).roundToInt()
        val g = (level + green).roundToInt()
        val b = (level + blue).roundToInt()
        val rounded = Color(r, g, b)
        val target = grey.luminance()
        val error = rounded.luminance() - target
        // Keep the closest RGB rounding within the grey step. Switching green too eagerly can
        // make the painted metadata jump three bytes when its opacity also changes.
        val next = level + 1
        val step = Color(next, next, next).luminance() - target
        return when {
            level == Adjustable.MAX_LEVEL && error > 0 -> {
                val lessRed = Color(r - 1, g, b)
                if (lessRed.luminance() <= target) lessRed else Color(r, g - 1, b)
            }
            level < Adjustable.MAX_LEVEL && abs(error) > step * GREY_TOLERANCE ->
                Color(r, if (error > 0) g - 1 else g + 1, b)
            else -> rounded
        }
    }

    // Oklab compresses the near-black ladder. A second rounding before the tint would introduce jumps.
    fun interpolate(start: Color, end: Color, level: Int): Color {
        fun channel(from: Float, to: Float, offset: Double): Int {
            val sum = from.byteValue() * (Adjustable.MAX_LEVEL - level) + to.byteValue() * level
            return (sum.toDouble() / Adjustable.MAX_LEVEL + offset).roundToInt()
        }
        return Color(
            channel(start.red, end.red, red),
            channel(start.green, end.green, green),
            channel(start.blue, end.blue, blue),
        )
    }
}

private fun Float.byteValue(): Int = (this * 255).roundToInt()

private val NoTint = Tint(0.0, 0.0, 0.0)

// Four steps per channel keep the card, quote and spoiler distinct while leaving room for legible links.
private const val LOW = 0x26
private const val CARD = 0x2A
private const val HIGH = 0x2E
private const val QUOTE = 0x32
private const val SPOILER = 0x36
// The poll track and low-lag pill must stay apart from slate. Outlines need a larger lift.
private const val VARIANT = 0x39
private const val OUTLINE_VARIANT = 0x50

// Limit the channel spread to six steps before rounding and attenuate it for near-neutral accents.
private const val MAX_TINT = 6.0
private const val MIN_ACCENT_RANGE = 64
// sRGB luminance weights keep green accents from raising the apparent brightness.
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722

// sRGB is linear through byte 10. Its power branch is proportional to (byte + 255 × 0.055)^2.4.
private const val LINEAR_LIMIT = 10
private const val SRGB_OFFSET = 255 * 0.055
private const val HALF_EXPONENT_DELTA = (2.4 - 1) / 2
// A little under half a step keeps the rounded background within 0.24 L* across the slider.
private const val GREY_TOLERANCE = 0.44f

// A link at the old 70% opacity falls below AA on the lightest EgoPost.
private const val SIGNATURE_LIFT = 0.20f
private const val TEXT_CONTRAST = 4.5f

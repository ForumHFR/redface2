package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import kotlin.math.roundToInt

/**
 * Pure, JVM-testable sizing for inline post media (smileys + inline images). The matching `AsyncImage`
 * fills the placeholder via `Modifier.fillMaxSize()` rather than carrying its own `dp` size — so the
 * image always tracks the `sp`-sized placeholder, even when `fontScale != 1` (accessibility).
 *
 * #175 — SMILEYS are sized by their **measured intrinsic** native dimensions (no-upscale + cap, see
 * [intrinsicSmileyDisplaySize] + [capToWidth]), fed by an async Coil measurement cached per URL
 * (`IntrinsicMediaSizeCache`, driven by `PostRenderer.ParagraphBlock`). The intrinsic px are treated
 * as logical/CSS pixels (→ `.sp` directly, NOT `/density`), reproducing the web/RF1 rendering. The old
 * fixed [builtinSmiley]/[persoSmiley] buckets now survive only as fallbacks: builtins use their known
 * small size directly, while perso smileys use the 70×50 cold-cache fallback while measurement is
 * in flight (and as the default `collectInlineMedia` resolver in tests).
 *
 * `[img]` — inline AND block — follows ONE policy since #959 (contrat v1.5 §3), the PHYSICAL-pixel
 * equation [imageDisplaySizePx]: measured intrinsic native size, density-bounded upscale, height capped
 * (inline [INLINE_IMAGE_MAX_HEIGHT_SP] in px, block the clamped useful-height cap), width capped to
 * fImage × container ([PostImageMaxWidth.fraction]). Inline additionally reserves its placeholder
 * padding before the equation via [inlineImageMaxWidthPx]. Both paths convert their caps to px
 * before the equation and convert the result back (sp inline / dp block) at the Compose boundary.
 * The **production cold fallback** (unmeasured inline `[img]`) is
 * the one-line [INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP] square in `imageDisplayBox` (#253, no giant Fit flash).
 * The fixed 240×180 [inlineImage] bucket is now only the **default `collectInlineMedia` resolver**
 * (legacy bucket exercised by tests), not the runtime fallback. This kills the empty frame around a
 * small reaction image, the overflow in a narrow quote, and the full-width blow-up of block images.
 *
 * Why this took fixed buckets as a stopgap in #109: Compose `InlineTextContent` requires a **fixed**
 * `Placeholder` size when the `AnnotatedString` is built, so intrinsic sizing needs async-measure →
 * cache → recompose; a cold first paint can still reflow once before the measured size lands.
 */
internal object PostMediaDisplayPolicy {

    /**
     * #175 — the smiley placeholder is now sized to the smiley's measured intrinsic size (or a
     * provisional cold-cache fallback), so [ContentScale.Fit] just maps the bitmap into that
     * same-ratio box without distortion. It no longer upscales a tiny sprite to an oversized fixed
     * bucket (the pre-#175 model): the size difference between a 15×15 and a 70×50 now comes from
     * the source, matching web/RF1.
     */
    val smileyContentScale: ContentScale = ContentScale.Fit

    /**
     * A measured inline `[img]` uses [ContentScale.Fit] so the bitmap fills its calculated,
     * density-bounded box. A cc-image also uses `Fit`: `Inside` left tiny source sprites illegible
     * in their deliberate 16 sp glyph box. The unmeasured G2 content path is selected separately
     * by [inlineImageContentScale] and uses `Inside` until usable dimensions settle.
     */
    val inlineImageContentScale: ContentScale = ContentScale.Fit

    /**
     * **Not the #175 production size** — since intrinsic sizing landed, this fixed box survives only
     * as the default [collectInlineMedia] resolver used by tests (production sizes from the measured
     * native px, see the object KDoc; the in-flight cold fallback is [builtinPreseedSize]).
     *
     * Built-in HFR smileys (`:jap:`, `:o`, `:D`, `;)`, `:??:`, …) — served from `/icones/<x>.gif`
     * and `/icones/smilies/<x>.gif`. HFR ships them at 16×16 historically; the 18-sp box is
     * a tiny pad so a slightly taller variant doesn't get clipped at the baseline.
     */
    val builtinSmiley: InlineMediaBox = InlineMediaBox(
        placeholderWidth = 18.sp,
        placeholderHeight = 18.sp,
    )

    /**
     * **Not the #175 production size** — since intrinsic sizing landed, this fixed box survives only
     * as the default [collectInlineMedia] resolver used by tests (production sizes from the measured
     * native px, see the object KDoc; the in-flight cold fallback is [persoColdFallbackSize]).
     *
     * User-uploaded persona smileys (`[:cosmoschtroumpf]`, `[:rofl]`, …) — served from
     * `/images/perso/<x>.gif` or `/images/perso/<N>/<x>.gif`. Sizes are heterogeneous; the bulk
     * of the exhaustive wikismilies corpus lands on height 50 px, with width commonly ranging up
     * to 70 px. The top sizes found during dogfood were 70×50 (8047), 50×50 (2811), 67×50
     * (1142), then many W×50 variants; tiny historical sprites (15×15, 19×19, 16×16) exist too.
     * 70×50 (the dominant corpus size) is therefore the natural provisional size to minimise reflow
     * before the measured size lands.
     */
    val persoSmiley: InlineMediaBox = InlineMediaBox(
        placeholderWidth = 70.sp,
        placeholderHeight = 50.sp,
    )

    /**
     * Legacy 240×180 inline `[img]` bucket. 240×180 is the historical HFR thumbnail aspect (4:3); the
     * `:core:ui` parser strips data:/javascript:/file: schemes so only http(s) URLs reach it.
     *
     * Since #224 option A this is **no longer the runtime sizing**: production `[img]` size is the
     * measured intrinsic native size (density-bounded upscale + capped) from `imageDisplayBox`, and the production
     * cold fallback (unmeasured) is the [INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP] square (#253). This bucket now only
     * serves as the **default `collectInlineMedia` resolver** (the legacy value exercised by tests).
     */
    val inlineImage: InlineMediaBox = InlineMediaBox(
        placeholderWidth = 240.sp,
        placeholderHeight = 180.sp,
    )

    fun smileyBox(smiley: PostInline.Smiley): InlineMediaBox = when (smiley.kind) {
        is SmileyKind.Builtin -> builtinSmiley
        is SmileyKind.Perso -> persoSmiley
    }

    /**
     * #416 — box for a DEAD smiley sprite (recorded as a fresh measurement failure). HFR's BBCode
     * engine turns ANY `:word:` into an `<img>` without checking existence, so an unknown code is
     * served as a 404 gif : web/RF1 then show the typed token at text size. The token replaces the
     * sprite in the inline content, so its placeholder must fit body-sized text, not a 16-px
     * sprite — width scales with the token length, clamped to the same relative cap as sprites
     * (the token of a long perso name must not overflow a narrow quote).
     */
    fun deadSmileyTokenBox(token: String, maxWidthSp: Int): InlineMediaBox {
        val width = (token.length * DEAD_SMILEY_TOKEN_CHAR_SP).coerceAtMost(maxWidthSp)
        return InlineMediaBox(width.sp, DEAD_SMILEY_TOKEN_HEIGHT_SP.sp)
    }

    /**
     * Generous bodyMedium average glyph advance (the token is mostly lowercase + `:`/`[]`) — a
     * slightly wide box only adds whitespace, a narrow one clips the token (the #416 symptom).
     */
    internal const val DEAD_SMILEY_TOKEN_CHAR_SP = 8

    /** One bodyMedium line (14 sp glyphs + breathing room), matching the surrounding text. */
    internal const val DEAD_SMILEY_TOKEN_HEIGHT_SP = 20
}

internal data class InlineMediaBox(
    val placeholderWidth: TextUnit,
    val placeholderHeight: TextUnit,
    // #959 (§7) carried the measured target with the box. v1.6-10 makes it a suggestion and
    // box-ready bit: G2 may already have frozen another target, with no cold→measured re-decode.
    val decodeSize: IntSize? = null,
    // Display caps stay independent of cold/exact geometry for the occurrence's request plan.
    val contentConstraints: ContentMediaConstraints? = null,
)

/**
 * G2 has no usable native dimensions yet, so its cold slot cannot derive a density-bounded box.
 * [ContentScale.Inside] keeps an unexpectedly tiny painter at or below native pixels until the
 * probe or painter settles the measured box. Measured content may fill that calculated box, and a
 * cc-image keeps its deliberate 16 sp glyph fast-path.
 */
internal fun inlineImageContentScale(boxReady: Boolean, isCcImage: Boolean): ContentScale =
    if (boxReady || isCcImage) PostMediaDisplayPolicy.inlineImageContentScale else ContentScale.Inside

/**
 * Source dimensions in raw pixels (not Dp/sp) — Coil hands intrinsic image sizes back in pixels,
 * so the policy stays in pixel arithmetic for the pure-JVM corpus tests.
 */
internal data class PixelSize(val width: Int, val height: Int)

/**
 * Pure mirror of [ContentScale.Fit]: uniformly scale [source] so it fits inside [bucket] while
 * preserving aspect ratio. Returns the resulting size.
 *
 * #175 note: this is **no longer on the production smiley path** (which uses
 * [intrinsicSmileyDisplaySize] + [capToWidth]); it is retained as a pure-JVM `Fit` reference and is
 * still exercised by tests. Cross-referenced from [intrinsicSmileyDisplaySize] only for its shared
 * anti-collapse clamp.
 *
 * The result is clamped to at least 1×1 to guard against extreme aspect ratios where rounding
 * would otherwise collapse one dimension to 0 (e.g. a 1×100 banner downscaled into a 70×50
 * bucket would `roundToInt()` to 0×50 without the clamp — visually invisible, technically
 * "fitting").
 *
 * Exposed and tested in pure JVM so the corpus-of-real-HFR-perso assertions don't need a
 * Compose runtime. **Important** : this function models the `Fit` decision at density = 1
 * and fontScale = 1. At runtime the placeholder is `70.sp × 50.sp × density × fontScale` pixels, so the
 * absolute output sizes shift accordingly — but the *invariant* "preserve aspect ratio and fit
 * the bucket" survives any positive density/fontScale because `Fit` is invariant by uniform
 * scaling of the bucket. The numeric examples (`15×15 → 50×50`, etc.) are correct **at density
 * 1**; on a real xxhdpi device a 70×50 sprite is scaled to a different absolute size, but the
 * same proportions and fit guarantee hold.
 */
internal fun fitScaledMediaSize(source: PixelSize, bucket: PixelSize): PixelSize {
    require(source.width > 0 && source.height > 0) { "source must be positive" }
    require(bucket.width > 0 && bucket.height > 0) { "bucket must be positive" }
    val scale = minOf(
        bucket.width.toFloat() / source.width.toFloat(),
        bucket.height.toFloat() / source.height.toFloat(),
    )
    return PixelSize(
        width = (source.width * scale).roundToInt().coerceAtLeast(1),
        height = (source.height * scale).roundToInt().coerceAtLeast(1),
    )
}

/**
 * #175 — absolute caps for an inline smiley, in **sp** (the intrinsic native px are treated as
 * logical/CSS px and fed to the placeholder as `.sp` directly — see [intrinsicSmileyDisplaySize]).
 *
 * Calibrated against the wikismilies corpus (dominant 70×50, then 50×50/67×50): the height cap of
 * 70sp lets the dominant 70×50 pass through untouched (~3.5× a 20sp body line, like the web) and
 * only clamps rare oversized sprites. The width cap is a coarse abuse guard; the *real* horizontal
 * limit is the relative `0.9 × contentWidth` (RF1's `img { max-width: 90% }`) applied renderer-side
 * where the container width is known. Values are starting points to calibrate in dogfood (#175).
 */
internal const val SMILEY_MAX_HEIGHT_SP = 70
internal const val SMILEY_MAX_WIDTH_SP = 240

/**
 * #175 — RF1's `img { max-width: 90% }` ported to the smiley path: a smiley never occupies more than
 * this fraction of the available content width. Applied renderer-side (the only place the container
 * width is known, via `BoxWithConstraints`) so a large perso shrinks to fit instead of overflowing /
 * overlapping the text in a narrow quote — and it stays correct as the width shrinks with quote depth.
 */
internal const val SMILEY_RELATIVE_MAX_WIDTH_FRACTION = 0.9f

/**
 * #959/[AMENDEMENT-v1.5-1] (D1 approuvée XaTriX), then #991 — the DEDICATED relative width cap of
 * content images (`fImage`), applied identically on the three image paths: inline
 * ([imageDisplayBox]), measured block ([imageDisplaySizePx]) and the
 * cold block slot. The default remains 0.95; #991 only lets the user select another content-image
 * cap. The smiley cap stays a separate 0.9
 * ([SMILEY_RELATIVE_MAX_WIDTH_FRACTION], §9 untouchable).
 */
internal fun imageMaxWidthPx(containerWidthPx: Float, width: PostImageMaxWidth): Int =
    (containerWidthPx * width.fraction).roundToInt()

/**
 * #991 — inline content images add [horizontalPaddingPx] to their placeholder outside the measured
 * bitmap. Their measured bitmap therefore cannot consume the full `fImage × container` when that
 * plus padding would exceed the text column: P99/P100 intentionally collapse to
 * `container - padding` on narrow columns, while P90/P95 keep the historical raw cap.
 */
internal fun inlineImageMaxWidthPx(
    containerWidthPx: Float,
    width: PostImageMaxWidth,
    horizontalPaddingPx: Int,
): Int {
    val rawMaxWidth = imageMaxWidthPx(containerWidthPx, width)
    val paddedMaxWidth = (containerWidthPx - horizontalPaddingPx).roundToInt().coerceAtLeast(1)
    return minOf(rawMaxWidth, paddedMaxWidth)
}

/**
 * #959 (Lot 3, contrat v1.5 §7) — the density-aware DECODE size, common to the inline and block
 * paths (replaces the flat 1024 bound). Exact order (cadrage Sol): start from the §3 displayed
 * width in physical px (the host ceils — Int in); extend the width to the next INCLUSIVE 256
 * bucket; if the bucketed width or its derived height exceeds [DECODE_MAX_PX] or the native
 * pair, shrink by ONE common factor until both fit (ratio preserved); the width's final rounding
 * is cap-safe (floor), and the height derives from the FINAL width by the native ratio (clamped
 * to the caps if its own rounding would overshoot by one — this is a decode size, the caps win).
 * Both axes floor to 1 px.
 */
internal fun decodeSizePx(displayedWidthPx: Int, nativePx: IntSize): IntSize {
    require(nativePx.width > 0 && nativePx.height > 0) { "nativePx must be positive" }
    val bucketed = ((displayedWidthPx.coerceAtLeast(1) + DECODE_BUCKET_PX - 1) / DECODE_BUCKET_PX) *
        DECODE_BUCKET_PX
    val maxWidth = minOf(DECODE_MAX_PX, nativePx.width)
    val maxHeight = minOf(DECODE_MAX_PX, nativePx.height)
    val derivedHeight = bucketed.toFloat() * nativePx.height / nativePx.width
    val factor = minOf(1f, maxWidth.toFloat() / bucketed, maxHeight / derivedHeight)
    val width = kotlin.math.floor(bucketed * factor).toInt().coerceAtLeast(1)
    val height = (width.toFloat() * nativePx.height / nativePx.width).roundToInt()
        .coerceAtMost(maxHeight)
        .coerceAtLeast(1)
    return IntSize(width, height)
}

/** §7 — decode bucket granularity (px). */
internal const val DECODE_BUCKET_PX = 256

/** §7 — hard decode bound per axis (px): a 2048² ARGB bitmap is the 16 MiB budget ceiling (E5). */
internal const val DECODE_MAX_PX = 2048

/** §9 v1.6-1 — maximum enlargement of content images, separate from smiley/cc caps. */
internal const val CONTENT_UPSCALE_CEILING_MAX = 3f

/** §3 v1.6-1 — bounded legibility correction; densities below one never shrink content. */
internal fun contentUpscaleCeiling(density: Float): Float =
    density.coerceIn(1f, CONTENT_UPSCALE_CEILING_MAX)

/**
 * §3 v1.6-1 — content-image sizing in physical pixels, shared by block and inline images.
 * The host passes [contentCeiling] from its screen density and converts caps to pixels.
 * Width rounds first; height derives from that rounded width by the native ratio, retaining
 * the historical rounding overshoot and the final 1×1 floor. A non-positive [maxWidthPx]
 * applies no width cap. Smileys and cc-images do not use this equation.
 *
 * MIME and link eligibility do not affect sizing. [decodeSizePx] receives the displayed width
 * and clamps to native pixels and its own budget: enlargement happens only at draw.
 */
internal fun imageDisplaySizePx(
    nativePx: IntSize,
    maxWidthPx: Int,
    maxHeightPx: Int,
    contentCeiling: Float = 1f,
): IntSize = imageDisplaySizePx(nativePx, maxWidthPx, maxHeightPx.toFloat(), contentCeiling)

/** E9 — block caps stay fractional until the final width rounding and derived height. */
internal fun imageDisplaySizePx(
    nativePx: IntSize,
    maxWidthPx: Int,
    maxHeightPx: Float,
    contentCeiling: Float = 1f,
): IntSize {
    require(nativePx.width > 0 && nativePx.height > 0) { "nativePx must be positive" }
    require(contentCeiling > 0f) { "contentCeiling must be positive" }
    val scale = minOf(
        contentCeiling,
        // The ceiling is the neutral term when no width cap applies.
        if (maxWidthPx > 0) maxWidthPx.toFloat() / nativePx.width else contentCeiling,
        maxHeightPx / nativePx.height,
    )
    val width = (nativePx.width * scale).roundToInt()
    val height = (width.toFloat() * nativePx.height / nativePx.width).roundToInt()
    return IntSize(width.coerceAtLeast(1), height.coerceAtLeast(1))
}

/**
 * #175 — provisional placeholder sizes used while a perso smiley's intrinsic size is still being
 * measured (cold cache), to minimise reflow when the real size lands. Builtins are never measured:
 * they use [builtinSmileySize] directly. Perso falls back to the dominant 70×50 corpus
 * size until measurement completes.
 */
internal val builtinPreseedSize = PixelSize(16, 16)

/**
 * Built-in sprites larger than 16×16, at the native size HFR serves (measured on 2026-12-23). Fitting
 * them into the common box shrank them: `:??:` is 15×22 and rendered 11 px wide.
 */
private val largeBuiltinSizes = mapOf(
    ":??:" to PixelSize(15, 22),
    ":ange:" to PixelSize(21, 21),
    ":bounce:" to PixelSize(31, 31),
    ":hello:" to PixelSize(25, 29),
    ":jap:" to PixelSize(20, 20),
    ":non:" to PixelSize(22, 19),
    ":sleep:" to PixelSize(20, 24),
)

/** Built-ins are never measured: their size is known from [code]. */
internal fun builtinSmileySize(code: String): PixelSize = largeBuiltinSizes[code] ?: builtinPreseedSize
internal val persoColdFallbackSize = PixelSize(70, 50)

/**
 * Height cap for the INLINE `[img]` path (200 sp, converted to physical px by the host before
 * the §3 equation since #959).
 *
 * #610 originally applied this same 200 to BOTH paths as `img { max-height: 200px }` "web parity".
 * #842 walked that back for the BLOCK path only (now [rememberBlockImageColdCapDp]): the HFR fixtures carry
 * NO `max-height` on post images — the only web rule is `img { max-width: 90% }` — and 200 dp on a
 * ~360-411 dp phone column binds any image narrower than ~1.6:1, squeezing a square photo to ~48 %
 * width (the #842 report). The INLINE path keeps 200 sp: in-prose images stay conservative so a large
 * reaction image never grows tall enough to break the text flow, and cc-images keep their separate
 * 16×16 fast-path square.
 */
internal const val INLINE_IMAGE_MAX_HEIGHT_SP = 200

/**
 * §6/#256 — one-line square (sp) for the cold inline SLOT and the cc-image fast-path.
 * This is never a minimum bitmap size: measured content follows the §3 density ceiling and caps,
 * with only the final 1 px anti-collapse floor. 16 sp is just under bodyMedium's 20 sp line height.
 */
internal const val INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP = 16

/**
 * #175 — the no-upscale + cap policy for perso smileys. Content images use [imageDisplaySizePx]
 * with their density ceiling; builtins always use [builtinSmileySize].
 *
 * Given a smiley's intrinsic native size [nativePx] (raw bitmap px from Coil, treated as logical/CSS
 * px), returns the display size to feed the placeholder (as `.sp`):
 *  - **no upscale**: never larger than native — a 15×15 stays 15×15 (the old `Fit` bucket blew it up
 *    to 50×50), a 70×50 stays 70×50, a `:jap:` ~16×16 stays small. The builtin↔perso size difference
 *    emerges from the source, matching RF1/web ;
 *  - **cap down** to [maxWidthSp]×[maxHeightSp] preserving aspect ratio (a huge sprite shrinks) ;
 *  - clamped ≥ 1 per axis (same anti-collapse guard as [fitScaledMediaSize]).
 *
 * The *relative* width cap (≈`0.9 × contentWidth`) is applied separately in the renderer, which is
 * the only place the container width is known (BoxWithConstraints).
 */
internal fun intrinsicSmileyDisplaySize(
    nativePx: PixelSize,
    maxWidthSp: Int = SMILEY_MAX_WIDTH_SP,
    maxHeightSp: Int = SMILEY_MAX_HEIGHT_SP,
): PixelSize {
    require(nativePx.width > 0 && nativePx.height > 0) { "nativePx must be positive" }
    val scale = minOf(
        maxWidthSp.toFloat() / nativePx.width.toFloat(),
        maxHeightSp.toFloat() / nativePx.height.toFloat(),
        1f,
    )
    return PixelSize(
        width = (nativePx.width * scale).roundToInt().coerceAtLeast(1),
        height = (nativePx.height * scale).roundToInt().coerceAtLeast(1),
    )
}

/**
 * #175 — scale [size] down so its width fits [maxWidthSp] (the relative cap, ≈90% of the content
 * width), preserving aspect ratio and clamping to ≥1 per axis. A no-op when it already fits or when
 * [maxWidthSp] is non-positive (defensive: a zero-width container should not collapse the smiley).
 */
internal fun capToWidth(size: PixelSize, maxWidthSp: Int): PixelSize {
    if (maxWidthSp <= 0 || size.width <= maxWidthSp) return size
    val scale = maxWidthSp.toFloat() / size.width.toFloat()
    return PixelSize(
        width = maxWidthSp,
        height = (size.height * scale).roundToInt().coerceAtLeast(1),
    )
}

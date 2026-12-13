package fr.forumhfr.redface2.core.ui.post

import androidx.compose.ui.unit.IntSize
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale

// execute() defaults to EXACT, unlike AsyncImage. In particular an animated decoder can
// enlarge a tiny sprite and still report isSampled=false. Pin both paths to the same decode.
private const val SPRITE_DECODE_LIMIT_PX = 256

internal fun smileyRequest(context: PlatformContext, url: String, policy: PostMediaDiskCachePolicy): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .diskCachePolicy(policy.coilPolicy)
        .privateHandoff(policy, url, "smiley:$SPRITE_DECODE_LIMIT_PX")
        .size(SPRITE_DECODE_LIMIT_PX)
        .scale(Scale.FIT)
        .precision(Precision.INEXACT)
        .build()

internal fun contentImageRequest(
    context: PlatformContext,
    url: String,
    policy: PostMediaDiskCachePolicy,
    target: IntSize,
    blockCrossfade: Boolean? = null,
): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .diskCachePolicy(policy.coilPolicy)
    .privateHandoff(policy, url, "image:${target.width}x${target.height}")
    .apply { if (blockCrossfade != null) crossfade(blockCrossfade) }
    .size(target.width, target.height)
    .scale(Scale.FIT)
    .precision(Precision.INEXACT)
    .build()

package fr.forumhfr.redface2.core.ui.post

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import kotlinx.coroutines.flow.StateFlow

internal fun ImageRequest.Builder.privateHandoff(
    policy: PostMediaDiskCachePolicy,
    url: String,
    target: String,
): ImageRequest.Builder = apply {
    if (policy == PostMediaDiskCachePolicy.DISABLED) fetcherFactory<Uri>(PrivateImageHandoff(url, target))
}

/**
 * Coil skips automatic writes for non-shareable images (notably animated drawables). A public
 * painter can decode again from disk. A private painter would have to download the bytes again.
 *
 * A speculative decode has no painter. Transfer its ownership once, through Coil's own bounded,
 * session-purged memory cache. Its get() atomically removes a non-shareable image. The extra key
 * keeps it out of ordinary URL lookups (including viewer placeholders) and fixes the decode target.
 */
internal class PrivateImageHandoff(url: String, target: String) : Fetcher.Factory<Uri> {
    private val key = MemoryCache.Key(url, mapOf("rf2.private" to target))

    fun offer(loader: ImageLoader, result: SuccessResult, current: StateFlow<Boolean>) {
        val cache = loader.memoryCache ?: return
        if (!result.image.shareable && result.request.memoryCachePolicy.writeEnabled && current.value) {
            cache[key] = MemoryCache.Value(
                result.image, mapOf("current" to current, "sampled" to result.isSampled),
            )
        }
    }

    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val value = if (options.memoryCachePolicy.readEnabled) imageLoader.memoryCache?.get(key) else null
        val current = value?.extras?.get("current") as? StateFlow<*>
        return if (value != null && current?.value == true) {
            Fetcher { ImageFetchResult(value.image, value.extras["sampled"] == true, DataSource.MEMORY) }
        } else {
            null
        }
    }
}

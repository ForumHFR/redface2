package fr.forumhfr.redface2.core.ui.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val MAX_PER_PAGE = 16
private const val MAX_PARALLEL = 3
private const val MAX_DECODE_PX = 256

/** A passive neighbour, never a request to obtain the posts. Private slots carry their revocation bit. */
data class NeighbourMediaPage(
    val posts: List<Post>,
    val isCurrent: StateFlow<Boolean>? = null,
)

/**
 * Share a small budget across both sides of the displayed page. Composition never starts a
 * painter or a measurement probe. The application Coil singleton uses the cookie-less image
 * client. The private cache stamp cancels even a suspended request on eviction or logout.
 */
@Composable
fun WarmNeighbourMedia(
    owner: Any,
    previous: NeighbourMediaPage?,
    next: NeighbourMediaPage?,
    showSignatures: Boolean,
    policy: PostMediaDiskCachePolicy,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    val context = LocalPlatformContext.current
    val sizes = LocalIntrinsicMediaSizeCache.current
    val budget = remember(owner, policy) { MediaBudget() }
    listOf(previous, next).forEachIndexed { index, page ->
        if (page != null) key(index) {
            LaunchedEffect(budget, page, showSignatures) {
                withFrameNanos { }
                val loader = SingletonImageLoader.get(context)
                val entries = neighbourMedia(page.posts, showSignatures)
                val stamp = page.isCurrent
                if (stamp != null) {
                    stamp.collectLatest { valid ->
                        if (valid) budget.load(entries, stamp) { warm(it, context, loader, policy, sizes) }
                    }
                } else if (policy == PostMediaDiskCachePolicy.ENABLED) {
                    budget.load(entries, null) { warm(it, context, loader, policy, sizes) }
                }
            }
        }
    }
}

/** Main-confined, scoped to one reader/page/session. Do not retry speculative misses. */
private class MediaBudget {
    private val permits = Semaphore(MAX_PARALLEL)
    private val requested = mutableSetOf<String>()

    suspend fun load(entries: List<MediaIcon>, stamp: StateFlow<Boolean>?, fetch: suspend (MediaIcon) -> Unit) =
        coroutineScope {
            for (entry in entries) {
                launch {
                    permits.withPermit {
                        currentCoroutineContext().ensureActive()
                        if (stamp?.value != false && requested.size < 2 * MAX_PER_PAGE && requested.add(entry.url)) {
                            fetch(entry)
                        }
                    }
                }
            }
        }
}

internal data class MediaIcon(val url: String, val smiley: Boolean)

internal fun neighbourMedia(posts: List<Post>, showSignatures: Boolean): List<MediaIcon> {
    val urls = linkedMapOf<String, MediaIcon>()
    for (post in posts) {
        post.avatarUrl?.takeIf { it.isNotBlank() }?.let { urls.putIfAbsent(it, MediaIcon(it, false)) }
        post.content.addSmileys(urls)
        if (showSignatures) post.signature?.addSmileys(urls)
        if (urls.size >= MAX_PER_PAGE) break
    }
    return urls.values.take(MAX_PER_PAGE)
}

private fun PostContent.addSmileys(urls: MutableMap<String, MediaIcon>) {
    for (block in blocks) {
        if (urls.size >= MAX_PER_PAGE) break
        when (block) {
            is PostBlock.Paragraph -> addParagraphSmileys(block, urls)
            is PostBlock.Quote -> block.content.addSmileys(urls)
            is PostBlock.Spoiler -> block.content.addSmileys(urls)
            is PostBlock.Image, is PostBlock.Fixed, is PostBlock.CodeBlock -> Unit
        }
    }
}

private fun addParagraphSmileys(block: PostBlock.Paragraph, urls: MutableMap<String, MediaIcon>) {
    for (url in collectSmileyUrls(block.inlines)) {
        if (urls.size >= MAX_PER_PAGE) break
        if (url.isNotBlank()) urls.putIfAbsent(url, MediaIcon(url, true))
    }
}

private suspend fun warm(
    icon: MediaIcon,
    context: PlatformContext,
    loader: ImageLoader,
    policy: PostMediaDiskCachePolicy,
    sizes: IntrinsicMediaSizeCache,
) {
    try {
        if (loader.memoryCache?.get(MemoryCache.Key(icon.url)) != null) return
        val request = ImageRequest.Builder(context)
            .data(icon.url)
            .size(MAX_DECODE_PX)
            .diskCachePolicy(policy.coilPolicy)
            .build()
        val result = loader.execute(request) as? SuccessResult ?: return
        currentCoroutineContext().ensureActive()
        val image = result.image
        // Only native sprite geometry can replace the renderer's dedicated measurement.
        val nativeSprite = icon.smiley && !result.isSampled
        if (nativeSprite && image.width > 0 && image.height > 0) {
            sizes.putSuccessIfAbsent(icon.url, IntrinsicMediaMetadata(IntSize(image.width, image.height), null))
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
        // Best effort only. Never poison the foreground failure ledger.
    }
}

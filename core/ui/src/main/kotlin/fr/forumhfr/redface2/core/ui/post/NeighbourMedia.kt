package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.decode.DataSource
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePolicy
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.ui.avatar.DEFAULT_AVATAR_SIZE
import fr.forumhfr.redface2.core.ui.avatar.avatarRequest
import fr.forumhfr.redface2.core.ui.motion.rememberAnimationsEnabled
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import fr.forumhfr.redface2.core.ui.theme.LocalFoldLongQuotes
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageMaxWidth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val MAX_ICONS_PER_PAGE = 16
private const val MAX_PARALLEL = 3

/** A passive neighbour, never a request to obtain the posts. Private slots carry their revocation bit. */
data class NeighbourMediaPage(
    val posts: List<Post>,
    val isCurrent: StateFlow<Boolean>? = null,
    val firstPostIndex: Int = 0,
    val hiddenNumreponses: Set<Int> = emptySet(),
    val blockedQuoteAuthors: Set<String> = emptySet(),
)

/** A preview or test without the application provider can only warm icons. */
val LocalNeighbourImagePolicy = staticCompositionLocalOf<NeighbourImagePolicy?> { null }

/** Share a bounded queue across both sides of this reader. No painter or hidden post is composed here. */
@Suppress("LongParameterList") // The host supplies its two slots and the same list insets as the visible reader.
@Composable
fun WarmNeighbourMedia(
    owner: Any,
    previous: NeighbourMediaPage?,
    next: NeighbourMediaPage?,
    showSignatures: Boolean,
    policy: PostMediaDiskCachePolicy,
    listPadding: PaddingValues = PaddingValues(0.dp),
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.RESUMED) || (previous == null && next == null)) return
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    val bodyPadding = LocalDisplayMetrics.current.cardBodyHorizontal
    val horizontalInsets = with(density) {
        listPadding.calculateLeftPadding(direction).roundToPx() +
            listPadding.calculateRightPadding(direction).roundToPx() + 2 * bodyPadding.roundToPx()
    }
    // This empty sibling sees the actual reader width (including in split screen or behind a rail).
    BoxWithConstraints {
        val indent = rememberBulletIndent()
        val layout = NeighbourImageLayout(
            constraints.maxWidth - horizontalInsets, density, LocalPostImageMaxWidth.current,
            rememberBlockImageColdCapDp(), rememberAnimationsEnabled(), LocalFoldLongQuotes.current,
            bulletInsetPx = density.bulletInsetPx(indent),
        )
        val context = LocalPlatformContext.current
        val sizes = LocalIntrinsicMediaSizeCache.current
        val ledger = LocalMediaAttemptLedger.current
        val settings = LocalNeighbourImagePolicy.current
        val budget = remember(owner, policy, context, layout, sizes, ledger) {
            MediaBudget(context, policy, layout, sizes, ledger)
        }
        listOf(previous, next).forEachIndexed { index, page ->
            if (page != null) key(index) {
                LaunchedEffect(budget, page, showSignatures, settings) {
                    withFrameNanos { }
                    val valid = page.isCurrent ?: if (policy == PostMediaDiskCachePolicy.ENABLED) {
                        flowOf(true)
                    } else {
                        return@LaunchedEffect
                    }
                    valid.collectLatest { current ->
                        if (current) budget.load(index, page, showSignatures, settings)
                    }
                }
            }
        }
    }
}

/** Main-confined, scoped to one reader/page/session. Only Coil decides whether a cached size is usable. */
internal class MediaBudget(
    private val context: PlatformContext,
    private val policy: PostMediaDiskCachePolicy,
    private val layout: NeighbourImageLayout,
    private val sizes: IntrinsicMediaSizeCache,
    private val ledger: MediaAttemptLedger,
) {
    private val loader: ImageLoader by lazy { SingletonImageLoader.get(context) }
    private val permits = Semaphore(MAX_PARALLEL)
    private val icons = PageRequests(MAX_ICONS_PER_PAGE)
    private val images = PageRequests(MAX_IMAGES_PER_PAGE)
    private val avatarPx = with(layout.density) { DEFAULT_AVATAR_SIZE.roundToPx() }

    suspend fun load(index: Int, page: NeighbourMediaPage, signatures: Boolean, settings: NeighbourImagePolicy?) {
        val posts = page.arrivalOrder()
        // Queue the cheap requests first. Only one large image per side can hold a permit.
        coroutineScope {
            for (icon in neighbourMedia(posts, signatures, page.blockedQuoteAuthors, layout.foldLongQuotes)) {
                launch {
                    permits.withPermit {
                        icons.request(index, icon.url, page) {
                            warmIcon(icon, page)
                            true // Skipped icons and cache hits still count against the URL limit.
                        }
                    }
                }
            }
        }
        if (settings == null || layout.bodyWidthPx <= 0) return
        val entries = neighbourImages(posts, signatures, page.blockedQuoteAuthors, layout.foldLongQuotes)
        if (entries.none()) return
        settings.permittedMode().collectLatest { mode ->
            if (mode == null || images.full(index)) return@collectLatest
            for (entry in entries) {
                permits.withPermit {
                    if (!settings.allowsNow(mode)) return@collectLatest
                    images.request(index, entry.url, page) { warmImage(entry, page, settings, mode) }
                }
                if (images.full(index)) break
            }
        }
    }

    private suspend fun warmIcon(icon: MediaIcon, page: NeighbourMediaPage) {
        val url = icon.url
        if (ledger.hasFreshFailure(url, System.currentTimeMillis())) return
        // Only a genuine header may pre-size a perso sprite. Builtins have a fixed box and
        // private pages cannot share the probe's bytes with the decode through disk.
        if (icon.kind == MediaIconKind.PERSO && policy == PostMediaDiskCachePolicy.ENABLED) {
            val measured = measureAndCacheIntrinsicMediaSize(
                url, sizes, ledger, context, loader, policy, isContentMedia = false, speculative = true,
            )
            currentCoroutineContext().ensureActive()
            if (!measured || sizes.get(url)?.animation == ProbeAnimation.ANIMATED ||
                ledger.hasFreshFailure(url, System.currentTimeMillis())
            ) return
        }
        val request = if (icon.kind == MediaIconKind.AVATAR) {
            avatarRequest(context, url, policy, avatarPx)
        } else {
            smileyRequest(context, url, policy)
        }
        execute(request, page)
    }

    /** A probe or a pixel load spends one slot. A memory hit alone leaves it available. */
    private suspend fun warmImage(
        entry: NeighbourImage,
        page: NeighbourMediaPage,
        settings: NeighbourImagePolicy,
        mode: NeighbourImagePreload,
    ): Boolean {
        val url = entry.url
        val generation = ledger.generationOf(url)
        val probe = policy == PostMediaDiskCachePolicy.ENABLED && ledger.geometryOf(url) == null
        // Probes bypass memory. Avoid a speculative transfer for an already resident URL
        // without treating the cached bitmap as evidence of its native dimensions.
        val resident = probe && loader.memoryCache?.get(MemoryCache.Key(url)) != null
        if (resident || ledger.isFailedFresh(url, MediaAttemptKind.PAINTER, System.currentTimeMillis())) return false
        if (probe) {
            measureAndCacheIntrinsicMediaSize(url, sizes, ledger, context, loader, policy, speculative = true)
        }
        val allowed = !probe || settings.allowsNow(mode)
        currentCoroutineContext().ensureActive()
        val current = page.isCurrent?.value != false && generation == ledger.generationOf(url)
        val request = if (allowed && current) imageRequest(entry) else null
        val loaded = request != null && execute(request, page)
        return probe || loaded
    }

    private fun imageRequest(entry: NeighbourImage): ImageRequest? {
        val geometry = ledger.geometryOf(entry.url)
        // A large first GIF frame can hide later frames beyond the probe. Leave the only
        // animated decoder permit (#1411) to the visible painter unless the GIF is complete.
        val unknownGif = geometry?.mimeType == "image/gif" && geometry.animation == ProbeAnimation.UNKNOWN
        if (policy == PostMediaDiskCachePolicy.ENABLED &&
            (unknownGif || geometry?.animation == ProbeAnimation.ANIMATED)
        ) return null
        val target = contentMediaDecodeTarget(
            geometry?.size,
            ledger.isSettled(entry.url, MediaAttemptKind.PROBE),
            policy,
            layout.constraints(entry),
        )
        val crossfade = layout.animationsEnabled.takeUnless { entry.inline }
        return target?.let { contentImageRequest(context, entry.url, policy, it, crossfade) }
    }

    /** Only memory hits are free. Failed attempts still count against the per-page limit. */
    private suspend fun execute(request: ImageRequest, page: NeighbourMediaPage): Boolean {
        val result = loader.execute(request)
        currentCoroutineContext().ensureActive()
        if (result !is SuccessResult) return true
        val handoff = request.fetcherFactory?.first as? PrivateImageHandoff
        return if (handoff != null && page.isCurrent != null && !result.image.shareable) {
            handoff.offer(loader, result, page.isCurrent)
            result.dataSource != DataSource.MEMORY
        } else {
            result.dataSource != DataSource.MEMORY_CACHE
        }
    }
}

/** Reserve after the network check. A load returning false gives its slot back to the same side. */
private class PageRequests(private val limit: Int) {
    private val requested = List(2) { mutableSetOf<String>() }

    fun full(index: Int): Boolean = requested[index].size >= limit

    suspend fun request(index: Int, url: String, page: NeighbourMediaPage, load: suspend () -> Boolean) {
        currentCoroutineContext().ensureActive()
        val side = requested[index]
        if (page.isCurrent?.value == false || full(index) || requested.any { url in it }) return
        side.add(url)
        try {
            if (!load()) side.remove(url)
        } catch (cancelled: CancellationException) {
            side.remove(url)
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
            // Do not retry speculative misses or populate the foreground failure ledger.
        }
    }
}

internal enum class MediaIconKind { AVATAR, BUILTIN, PERSO }

internal data class MediaIcon(val url: String, val kind: MediaIconKind)

internal fun neighbourMedia(
    posts: List<Post>,
    showSignatures: Boolean,
    blockedQuoteAuthors: Set<String>,
    foldLongQuotes: Boolean,
): List<MediaIcon> {
    val urls = linkedMapOf<String, MediaIcon>()
    fun PostContent.addSmileys(depth: Int) {
        for (block in blocks) {
            if (urls.size >= MAX_ICONS_PER_PAGE) break
            when (block) {
                is PostBlock.Paragraph -> addParagraphSmileys(block, urls)
                is PostBlock.Quote -> if (block.isVisibleForPreload(depth, blockedQuoteAuthors, foldLongQuotes)) {
                    block.content.addSmileys(depth + 1)
                }
                is PostBlock.Spoiler, is PostBlock.Image, is PostBlock.Fixed, is PostBlock.CodeBlock -> Unit
            }
        }
    }

    for (post in posts) {
        post.avatarUrl?.takeIf { it.isNotBlank() }?.let { urls.putIfAbsent(it, MediaIcon(it, MediaIconKind.AVATAR)) }
        post.content.addSmileys(0)
        if (showSignatures) post.signature?.addSmileys(0)
        if (urls.size >= MAX_ICONS_PER_PAGE) break
    }
    return urls.values.take(MAX_ICONS_PER_PAGE)
}

private fun addParagraphSmileys(block: PostBlock.Paragraph, urls: MutableMap<String, MediaIcon>) {
    val smileys = collectSmileyUrls(block.inlines)
    if (smileys.isEmpty()) return
    val measurable = collectMeasurableSmileyUrls(block.inlines)
    for (url in smileys) {
        if (urls.size >= MAX_ICONS_PER_PAGE) break
        val kind = if (url in measurable) MediaIconKind.PERSO else MediaIconKind.BUILTIN
        if (url.isNotBlank()) urls.putIfAbsent(url, MediaIcon(url, kind))
    }
}

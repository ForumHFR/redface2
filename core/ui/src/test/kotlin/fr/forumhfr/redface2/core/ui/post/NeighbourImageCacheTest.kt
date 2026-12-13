package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsContext
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePolicy
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.ui.theme.LocalDisplayMetrics
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Count transfers below Coil and mount the actual painter. The interceptor serves bytes without a socket. */
@OptIn(coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NeighbourImageCacheTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()

    private val transfers = AtomicInteger()
    private val successes = CopyOnWriteArrayList<SuccessResult>()
    private val targets = CopyOnWriteArrayList<Size>()
    private val ledger = MediaAttemptLedger()
    private val cache = DefaultIntrinsicMediaSizeCache()
    private var render by mutableStateOf(false)
    private var loader: ImageLoader? = null

    @After
    fun close() {
        loader?.shutdown()
        SingletonImageLoader.reset()
    }

    @Test
    fun `public block reuses the measured decode and its single transfer`() =
        checkHit(PostMediaDiskCachePolicy.ENABLED, inline = false)

    @Test
    fun `public inline reuses the measured decode and its single transfer`() =
        checkHit(PostMediaDiskCachePolicy.ENABLED, inline = true)

    @Test
    fun `private block reuses the G2 decode without a probe or disk access`() =
        checkHit(PostMediaDiskCachePolicy.DISABLED, inline = false)

    @Test
    fun `private inline reuses the G2 decode without a probe or disk access`() =
        checkHit(PostMediaDiskCachePolicy.DISABLED, inline = true)

    @Test
    fun `public animated content reuses the downloaded bytes for its own playback state`() =
        checkHit(PostMediaDiskCachePolicy.ENABLED, inline = false, animated = true)

    @Test
    fun `a private animation goes to one painter without another transfer or a disk entry`() =
        checkHit(PostMediaDiskCachePolicy.DISABLED, inline = false, animated = true)

    @Test
    fun `a revoked private animation cannot reach a new session`() =
        checkHit(PostMediaDiskCachePolicy.DISABLED, inline = true, animated = true, revoke = true)

    @Test
    fun `topic memory hits leave the two transfers for later images`() =
        checkBudget(PostMediaDiskCachePolicy.ENABLED)

    @Test
    fun `private memory hits leave the two transfers for later images`() =
        checkBudget(PostMediaDiskCachePolicy.DISABLED)

    private fun checkBudget(policy: PostMediaDiskCachePolicy) {
        installLoader(animated = false)
        val memory = checkNotNull(loader?.memoryCache)
        val urls = List(5) { "https://reho.st/$it.png" }
        for (url in urls.take(2)) {
            memory[MemoryCache.Key(url)] = MemoryCache.Value(ColorImage(0, width = 1600, height = 1200))
        }
        // The first has a known decode target. The second has only its bitmap.
        val metadata = IntrinsicMediaMetadata(IntSize(1600, 1200), "image/png")
        ledger.acceptGeometry(urls.first(), 0, metadata, MediaAttemptKind.PROBE)
        val blocks = urls.map { PostBlock.Image(it, null) }
        val post = Post(1, "Author", Instant.EPOCH, PostContent(blocks), null, false, false, emptyList(), null)
        val current = if (policy == PostMediaDiskCachePolicy.DISABLED) MutableStateFlow(true) else null
        val page = NeighbourMediaPage(listOf(post), current)
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.ALWAYS), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = false)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalNeighbourImagePolicy provides settings,
                LocalMediaAttemptLedger provides ledger,
                LocalIntrinsicMediaSizeCache provides cache,
            ) {
                WarmNeighbourMedia(1, page, null, false, policy)
            }
        }
        compose.waitUntil(10_000) {
            successes.any { it.request.data == urls[3] && it.request.decoderFactory !is ProbeMetadataDecoder.Factory }
        }
        compose.waitForIdle()
        assertEquals(2, transfers.get())
        assertNull(ledger.geometryOf(urls[1]))
        assertEquals(urls.slice(2..3), successes.filter { it.dataSource == DataSource.NETWORK }.map { it.request.data })
        assertNull(memory[MemoryCache.Key(urls[4])])
    }

    private fun checkHit(
        policy: PostMediaDiskCachePolicy,
        inline: Boolean,
        animated: Boolean = false,
        revoke: Boolean = false,
    ) {
        installLoader(animated)
        val url = if (animated) "https://reho.st/animated.gif" else "https://reho.st/preview.png"
        val block = if (inline) {
            PostBlock.Paragraph(listOf(PostInline.Text("text "), PostInline.InlineImage(url, "image")))
        } else {
            PostBlock.Image(url, "image")
        }
        val post = Post(1, "Author", Instant.EPOCH, PostContent(listOf(block)), null, false, false, emptyList(), null)
        val current = if (policy == PostMediaDiskCachePolicy.DISABLED) MutableStateFlow(true) else null
        val page = NeighbourMediaPage(listOf(post), current)
        val gutter = if (current == null) 8.dp else 16.dp
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.UNMETERED), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = false)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalNeighbourImagePolicy provides settings,
                LocalMediaAttemptLedger provides ledger,
                LocalIntrinsicMediaSizeCache provides cache,
                LocalPostMediaDiskCachePolicy provides policy,
            ) {
                Box(Modifier.width(360.dp)) {
                    if (render) {
                        val padding = LocalDisplayMetrics.current.cardBodyHorizontal
                        Box(Modifier.padding(horizontal = gutter).padding(horizontal = padding)) {
                            PostRenderer(post.content)
                        }
                    } else {
                        WarmNeighbourMedia(1, page, null, false, policy, PaddingValues(horizontal = gutter))
                    }
                }
            }
        }
        val probeOnly = current == null && animated
        compose.waitUntil(10_000) {
            if (probeOnly) ledger.geometryOf(url)?.mimeType == "image/gif"
            else successes.any { it.request.decoderFactory !is ProbeMetadataDecoder.Factory }
        }
        if (current != null) {
            assertNull(ledger.geometryOf(url))
            assertNull(cache.get(url))
        } else {
            val native = if (animated) IntSize(16, 16) else IntSize(1600, 1200)
            assertEquals(native, ledger.geometryOf(url)?.size)
            assertEquals(MediaAttemptKind.PROBE, ledger.geometryOf(url)?.provenance)
        }
        compose.runOnIdle {
            if (revoke) checkNotNull(current).value = false
            render = true
        }
        compose.waitForIdle()
        compose.waitUntil(10_000) { ledger.hasSucceeded(url, MediaAttemptKind.PAINTER) }
        compose.waitForIdle()
        assertReuse(policy, url, animated, revoke)
    }

    private fun assertReuse(policy: PostMediaDiskCachePolicy, url: String, animated: Boolean, revoke: Boolean) {
        val privatePage = policy == PostMediaDiskCachePolicy.DISABLED
        assertEquals(if (revoke) 2 else 1, transfers.get())
        successes.forEach { assertEquals(policy.coilPolicy, it.request.diskCachePolicy) }
        if (animated && !privatePage) {
            assertEquals(2, successes.size)
            assertEquals(1, targets.size)
            assertEquals(DataSource.DISK, successes.last().dataSource)
            return
        }
        assertEquals(if (privatePage) 2 else 3, successes.size)
        val (warm, live) = successes.takeLast(2)
        assertEquals(2, targets.size)
        assertEquals(targets.first(), targets.last())
        assertEquals(warm.memoryCacheKey, live.memoryCacheKey)
        when {
            revoke -> {
                assertEquals(DataSource.NETWORK, live.dataSource)
                assertNotSame(warm.image, live.image)
            }
            else -> {
                assertEquals(if (animated) DataSource.MEMORY else DataSource.MEMORY_CACHE, live.dataSource)
                assertSame(warm.image, live.image)
            }
        }
        if (animated && privatePage) {
            assertFalse(warm.image.shareable)
            assertFalse(checkNotNull(loader?.memoryCache).keys.any { it.key == url })
        }
    }

    private fun photo(): ByteArray {
        val bitmap = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
        bitmap.recycle()
        return bytes
    }

    private fun installLoader(animated: Boolean) {
        val bytes = if (animated) animatedSprite() else photo()
        val mime = if (animated) "image/gif" else "image/png"
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            transfers.incrementAndGet()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").header("Content-Type", mime)
                .body(bytes.toResponseBody()).build()
        }.build()
        val imageLoader = ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                add(AnimatedImageDecoder.Factory())
            }
            .diskCache { DiskCache.Builder().directory(temporary.newFolder("coil").toOkioPath()).build() }
            .eventListener(object : EventListener() {
                override fun resolveSizeEnd(request: ImageRequest, size: Size) {
                    if (request.decoderFactory !is ProbeMetadataDecoder.Factory) targets += size
                }

                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    successes += result
                }
            })
            .build()
        loader = imageLoader
        SingletonImageLoader.setUnsafe(imageLoader)
    }
}

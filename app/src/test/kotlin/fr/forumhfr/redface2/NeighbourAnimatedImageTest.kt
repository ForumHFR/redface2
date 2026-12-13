package fr.forumhfr.redface2

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.decode.Decoder
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsContext
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePolicy
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.ui.post.LocalNeighbourImagePolicy
import fr.forumhfr.redface2.core.ui.post.NeighbourMediaPage
import fr.forumhfr.redface2.core.ui.post.PostMediaDiskCachePolicy
import fr.forumhfr.redface2.core.ui.post.ReadingPostCard
import fr.forumhfr.redface2.core.ui.post.WarmNeighbourMedia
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
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NeighbourAnimatedImageTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()

    private val decodes = AtomicInteger()
    private val transfers = CopyOnWriteArrayList<String>()
    private val results = CopyOnWriteArrayList<SuccessResult>()
    private var render by mutableStateOf(false)
    private val loader by lazy { createLoader() }

    @After
    fun close() {
        loader.shutdown()
        SingletonImageLoader.reset()
    }

    @Test
    fun `a topic GIF leaves the only animated permit to the foreground painter`() {
        // The second URL cannot start until all speculative work for the first one has returned.
        mount(PostMediaDiskCachePolicy.ENABLED, TOPIC, NEXT)
        compose.waitUntil(10_000) { NEXT in transfers }
        assertEquals(0, decodes.get())
        val live = showFirstImage(TOPIC)
        assertEquals(DataSource.DISK, live.dataSource)
    }

    @Test
    fun `a private GIF passes through the bounded decoder once and reaches the painter by handoff`() {
        mount(PostMediaDiskCachePolicy.DISABLED, PRIVATE)
        val cache = checkNotNull(loader.memoryCache)
        compose.waitUntil(10_000) { cache.keys.any { it.key == PRIVATE } }
        assertEquals(1, decodes.get())
        val warm = results.single()
        assertFalse(warm.image.shareable)
        val live = showFirstImage(PRIVATE)
        assertEquals(DataSource.MEMORY, live.dataSource)
        assertSame(warm.image, live.image)
        assertFalse(cache.keys.any { it.key == PRIVATE })
    }

    private fun showFirstImage(url: String): SuccessResult {
        compose.runOnIdle { render = true }
        compose.waitForIdle()
        compose.waitUntil(10_000) { results.count { it.request.data == url } == 2 }
        assertEquals(1, transfers.count { it == url })
        assertEquals(1, decodes.get())
        return results.last { it.request.data == url }
    }

    private fun mount(policy: PostMediaDiskCachePolicy, vararg urls: String) {
        SingletonImageLoader.setUnsafe(loader)
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.ALWAYS), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = false)
        }
        val posts = urls.mapIndexed { index, url ->
            val content = PostContent(listOf(PostBlock.Image(url, null)))
            Post(index + 1, "Author", Instant.EPOCH, content, null, false, false, emptyList(), null)
        }
        val stamp = if (policy == PostMediaDiskCachePolicy.DISABLED) MutableStateFlow(true) else null
        val page = NeighbourMediaPage(posts, stamp)
        compose.setContent {
            CompositionLocalProvider(LocalNeighbourImagePolicy provides settings) {
                if (render) {
                    ReadingPostCard(post = posts.first(), identity = {}, mediaDiskCachePolicy = policy)
                } else {
                    WarmNeighbourMedia(1, page, null, false, policy)
                }
            }
        }
    }

    private fun createLoader(): ImageLoader {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            transfers += chain.request().url.toString()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").header("Content-Type", "application/octet-stream")
                .body(animatedGif().toResponseBody()).build()
        }.build()
        val animated = AnimatedImageDecoder.Factory()
        val counted = Decoder.Factory { result, options, loader ->
            animated.create(result, options, loader)?.let { decoder ->
                Decoder {
                    decodes.incrementAndGet()
                    decoder.decode()
                }
            }
        }
        return ImageLoader.Builder(RuntimeEnvironment.getApplication())
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                add(BoundedAnimatedDecoderFactory(counted))
            }
            .diskCache { DiskCache.Builder().directory(files.newFolder("coil").toOkioPath()).build() }
            .eventListener(object : EventListener() {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    results += result
                }
            })
            .build()
    }

    private fun animatedGif(): ByteArray {
        val header = "GIF89a".toByteArray() + byteArrayOf(16, 0, 16, 0, -128, 0, 0, 0, 0, 0, -1, -1, -1)
        val frame = byteArrayOf(0x21, -7, 4, 1, 10, 0, 0, 0, 0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0)
        return header + frame + frame + byteArrayOf(0x3B)
    }

    private companion object {
        // Neither the URL nor the HTTP headers reveal the GIF container.
        const val TOPIC = "https://example.invalid/topic.png"
        const val NEXT = "https://example.invalid/next.png"
        const val PRIVATE = "https://example.invalid/private.png"
    }
}

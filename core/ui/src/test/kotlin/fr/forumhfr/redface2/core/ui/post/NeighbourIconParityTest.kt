package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.gif.AnimatedImageDecoder
import coil3.intercept.Interceptor
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.ui.avatar.RedfaceUserAvatar
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real decoders, different URLs for the same bytes. Compare the mounted boxes and the Coil results. */
@OptIn(coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NeighbourIconParityTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val results = CopyOnWriteArrayList<SuccessResult>()
    private val cache = DefaultIntrinsicMediaSizeCache()
    private val ledger = MediaAttemptLedger()
    private var render by mutableStateOf(false)

    @After
    fun reset() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `animated smileys keep native geometry after warming`() = compareIcons(animated = true)

    @Test
    fun `a static perso GIF is decoded during warming`() = compareIcons(animated = false, staticGif = true)

    @Test
    fun `PNG smileys and avatars use the same bitmap and bounds as a cold render`() = compareIcons(animated = false)

    @Test
    fun `private animated smileys and avatars keep their native decode for the first painter`() =
        compareIcons(animated = true, policy = PostMediaDiskCachePolicy.DISABLED)

    private fun compareIcons(
        animated: Boolean,
        staticGif: Boolean = false,
        policy: PostMediaDiskCachePolicy = PostMediaDiskCachePolicy.ENABLED,
    ) {
        val stamp = if (policy == PostMediaDiskCachePolicy.DISABLED) MutableStateFlow(true) else null
        val warm = post("warm", animated, staticGif)
        val cold = post("cold", animated, staticGif)
        val foreground = CompletableDeferred<Unit>()
        val loader = ImageLoader.Builder(context)
            // Serialize ImageDecoder as the app does for animated images.
            .decoderCoroutineContext(Dispatchers.IO.limitedParallelism(1))
            .components {
                add(AnimatedImageDecoder.Factory())
                // Both the probe and the painter can repair the memo after the first layout.
                add(object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        if (render) foreground.await()
                        return chain.proceed()
                    }
                })
            }
            .eventListener(object : EventListener() {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    if (request.decoderFactory !is ProbeMetadataDecoder.Factory) results += result
                }
            })
            .build()
        SingletonImageLoader.setUnsafe(loader)
        compose.setContent {
            CompositionLocalProvider(
                LocalPostMediaDiskCachePolicy provides policy,
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
            ) {
                if (render) {
                    Column {
                        for (post in listOf(warm, cold)) {
                            PostRenderer(post.content)
                            RedfaceUserAvatar(post.avatarUrl, post.author, contentDescriptionOverride = post.author)
                        }
                    }
                } else {
                    WarmNeighbourMedia(
                        1, null, NeighbourMediaPage(listOf(warm), stamp), false, policy,
                    )
                }
            }
        }
        // The public animated sprite stops after its header. Its first decode belongs to the reader.
        val warmDecodes = if (animated && stamp == null) 2 else 3
        compose.waitUntil(10_000) {
            results.size == warmDecodes && (stamp != null || cache.get(url("warm", "perso")) != null)
        }
        assertNull(cache.get(url("warm", "builtin")))
        assertNull(cache.get(url("warm", "avatar")))
        val preloaded = cache.get(url("warm", "perso"))
        val firstBox = firstLayout(foreground, policy)
        val mime = if (animated || staticGif) "image/gif" else "image/png"
        val expected = IntrinsicMediaMetadata(IntSize(16, 16), mime, spriteAnimation(animated, staticGif))
        assertEquals(expected.takeIf { stamp == null }, preloaded)
        compose.waitUntil(10_000) {
            results.size >= warmDecodes + 6 && cache.get(url("cold", "perso")) != null &&
                cache.get(url("warm", "perso")) != null
        }
        compose.waitForIdle()
        assertEquals(IntSize(16, 16), cache.get(url("cold", "perso"))?.size)
        if (stamp == null) assertEquals(bounds("[:cold]"), firstBox)
        assertEquals(bounds("[:cold]"), bounds("[:warm]"))
        assertEquals(IntSize(16, 16), cache.get(url("warm", "perso"))?.size)
        assertEquals(bounds(":o"), bounds(":D"))
        assertEquals(bounds("cold"), bounds("warm"))
        checkDecodes(animated, privatePage = stamp != null)
    }

    private fun spriteAnimation(animated: Boolean, staticGif: Boolean) = when {
        animated -> ProbeAnimation.ANIMATED
        staticGif -> ProbeAnimation.STATIC
        else -> ProbeAnimation.UNKNOWN
    }

    private fun checkDecodes(animated: Boolean, privatePage: Boolean) {
        for (role in listOf("perso", "builtin", "avatar")) {
            val warmed = results.filter { it.request.data == url("warm", role) }
            if (role == "perso" && animated && !privatePage) assertEquals(1, warmed.size)
            val normal = results.last { it.request.data == url("cold", role) }
            assertEquals(16, normal.image.width)
            assertEquals(16, normal.image.height)
            for (result in warmed) {
                assertEquals(normal.image.width, result.image.width)
                assertEquals(normal.image.height, result.image.height)
            }
            assertEquals(normal.request.precision, warmed.first().request.precision)
            assertEquals(normal.request.scale, warmed.first().request.scale)
            assertEquals(warmed.first().memoryCacheKey, warmed.last().memoryCacheKey)
            if (!animated || privatePage) {
                val expected = if (animated) DataSource.MEMORY else DataSource.MEMORY_CACHE
                assertEquals(expected, warmed.last().dataSource)
                assertSame(warmed.first().image, warmed.last().image)
            }
        }
    }

    private fun firstLayout(foreground: CompletableDeferred<Unit>, policy: PostMediaDiskCachePolicy): IntSize {
        compose.runOnIdle { render = true }
        compose.waitForIdle()
        val firstBox = bounds("[:warm]")
        val coldBox = bounds("[:cold]")
        foreground.complete(Unit)
        with(compose.density) {
            assertEquals(IntSize(70.sp.roundToPx(), 50.sp.roundToPx()), coldBox)
            if (policy == PostMediaDiskCachePolicy.ENABLED) {
                assertEquals(IntSize(16.sp.roundToPx(), 16.sp.roundToPx()), firstBox)
            }
        }
        return firstBox
    }

    private fun bounds(label: String): IntSize {
        val nodes = compose.onAllNodesWithContentDescription(label, useUnmergedTree = true)
        var size: IntSize? = null
        compose.waitUntil("Image $label", 10_000) {
            val matches = nodes.fetchSemanticsNodes()
            size = matches.ifEmpty { return@waitUntil false }.single().size
            true
        }
        return checkNotNull(size)
    }

    private fun url(name: String, role: String) = files.root.resolve("$name-$role").absolutePath

    private fun post(name: String, animated: Boolean, staticGif: Boolean): Post {
        for (role in listOf("perso", "builtin", "avatar")) {
            val file = files.newFile("$name-$role")
            if (staticGif && role == "perso") {
                file.writeBytes(staticSprite())
            } else if (animated) {
                file.writeBytes(animatedSprite())
            } else {
                val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        val builtin = SmileyKind.Builtin(if (name == "cold") ":o" else ":D")
        val paragraph = PostBlock.Paragraph(
            listOf(
                PostInline.Smiley(SmileyKind.Perso(name), url(name, "perso")),
                PostInline.Smiley(builtin, url(name, "builtin")),
            ),
        )
        return Post(
            1, name, Instant.EPOCH, PostContent(listOf(paragraph)), url(name, "avatar"),
            false, false, emptyList(), null,
        )
    }
}

// Two 1×1 frames on a 16×16 GIF89a canvas. EXACT 256 used to yield an unsampled 256×256 drawable.
internal fun animatedSprite(): ByteArray = gifSprite(animated = true)

internal fun staticSprite(): ByteArray = gifSprite(animated = false)

private fun gifSprite(animated: Boolean): ByteArray {
    val header = "GIF89a".toByteArray() + byteArrayOf(16, 0, 16, 0, -128, 0, 0, 0, 0, 0, -1, -1, -1)
    val frame = byteArrayOf(
        0x21, -7, 4, 1, 10, 0, 0, 0,
        0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0,
    )
    return header + frame + (if (animated) frame else byteArrayOf()) + byteArrayOf(0x3B)
}

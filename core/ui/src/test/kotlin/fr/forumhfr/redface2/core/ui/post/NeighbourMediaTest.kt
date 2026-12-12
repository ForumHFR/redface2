package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NeighbourMediaTest {
    @get:Rule
    val compose = createComposeRule()

    private val requests = CopyOnWriteArrayList<Pair<Any, CachePolicy>>()
    private val cancelled = AtomicInteger()

    @After
    fun resetImages() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `only typed smileys and avatars are collected with a fixed limit per side`() {
        val posts = List(40) { post("avatar-$it") }
        val icons = neighbourMedia(posts, showSignatures = true)
        assertEquals(16, icons.size)
        assertEquals(listOf("avatar-0", SPRITE, SIGNATURE, "avatar-1"), icons.take(4).map { it.url })
        assertEquals(listOf(false, true, true, false), icons.take(4).map { it.smiley })
        assertEquals((0..13).map { "avatar-$it" }, icons.filterNot { it.smiley }.map { it.url })
    }

    @Test
    fun `both public slots share requests and skip an avatar already in memory`() {
        val loader = installLoader()
        requireNotNull(loader.memoryCache).set(
            MemoryCache.Key("cached"),
            MemoryCache.Value(ColorImage(0, width = 32, height = 32, size = 4096L)),
        )
        val sizes = DefaultIntrinsicMediaSizeCache()
        compose.setContent {
            CompositionLocalProvider(LocalIntrinsicMediaSizeCache provides sizes) {
                WarmNeighbourMedia(
                    1, NeighbourMediaPage(listOf(post("cached"))), NeighbourMediaPage(listOf(post("other"))),
                    showSignatures = false, policy = PostMediaDiskCachePolicy.ENABLED,
                )
            }
        }
        compose.waitUntil(5_000) { sizes.get(SPRITE) != null && requests.size >= 2 }
        assertEquals(IntSize(24, 16), sizes.get(SPRITE)?.size)
        assertEquals(2, requests.size)
        assertEquals(setOf(SPRITE, "other"), requests.map { it.first }.toSet())
        assertEquals(setOf(CachePolicy.ENABLED), requests.map { it.second }.toSet())
    }

    @Test
    fun `revocation cancels the three private workers and their queue`() {
        installLoader(hold = true)
        val current = MutableStateFlow(true)
        val page = NeighbourMediaPage(List(30) { post("private-$it") }, current)
        compose.setContent {
            WarmNeighbourMedia(1, page, null, true, PostMediaDiskCachePolicy.DISABLED)
        }
        compose.waitUntil(5_000) { requests.size >= 3 }
        current.value = false
        compose.waitUntil(5_000) { cancelled.get() >= 3 }
        assertEquals(3, requests.size)
        assertEquals(setOf(CachePolicy.DISABLED), requests.map { it.second }.toSet())
    }

    @Test
    fun `a page switch cancels public work and an unstamped private page never starts`() {
        installLoader(hold = true)
        var page by mutableStateOf(1)
        val posts = NeighbourMediaPage(List(30) { post("avatar-$it") })
        compose.setContent {
            val policy = if (page == 1) PostMediaDiskCachePolicy.ENABLED else PostMediaDiskCachePolicy.DISABLED
            WarmNeighbourMedia(page, null, posts, true, policy)
        }
        compose.waitUntil(5_000) { requests.size >= 3 }
        compose.runOnIdle { page = 2 }
        compose.waitForIdle()
        compose.waitUntil(5_000) { cancelled.get() >= 3 }
        compose.waitForIdle()
        assertEquals(3, requests.size)
    }

    private fun installLoader(hold: Boolean = false): ImageLoader {
        val recorder = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                requests += chain.request.data to chain.request.diskCachePolicy
                if (hold) {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled.incrementAndGet()
                    }
                }
                return chain.proceed()
            }
        }
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
            .memoryCache { MemoryCache.Builder().maxSizeBytes(1_000_000L).build() }
            .components {
                add(recorder)
                add(FakeImageLoaderEngine.Builder().default(ColorImage(0, width = 24, height = 16)).build())
            }.build()
        SingletonImageLoader.setUnsafe(loader)
        return loader
    }

    private fun post(avatar: String): Post {
        val sprite = PostInline.Smiley(SmileyKind.Perso("test"), SPRITE)
        val inline = PostInline.InlineImage("https://example.invalid/inline.png", null)
        val quoted = PostBlock.Paragraph(listOf(PostInline.Strong(listOf(sprite, inline))))
        val hidden = PostBlock.Spoiler(null, PostContent(listOf(quoted)))
        val quote = PostBlock.Quote("Author", 1, 1, PostContent(listOf(hidden)))
        val image = PostBlock.Image("https://example.invalid/block.png", null)
        val signature = PostInline.Smiley(SmileyKind.Builtin(":o"), SIGNATURE)
        return Post(
            1, "Author", Instant.EPOCH, PostContent(listOf(quote, image)), avatar, false, false,
            emptyList(), null, signature = PostContent(listOf(PostBlock.Paragraph(listOf(signature)))),
        )
    }

    private companion object {
        const val SPRITE = "https://example.invalid/sprite.gif"
        const val SIGNATURE = "https://example.invalid/signature.gif"
    }
}

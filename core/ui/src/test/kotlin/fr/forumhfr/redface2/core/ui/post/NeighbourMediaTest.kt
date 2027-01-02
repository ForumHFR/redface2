package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.diagnostics.DiagnosticsSubscription
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsContext
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsContextProvider
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsEvent
import fr.forumhfr.redface2.core.domain.diagnostics.NetworkDiagnosticsEventKind
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePolicy
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        val icons = neighbourMedia(
            posts, showSignatures = true, blockedQuoteAuthors = emptySet(), foldLongQuotes = false,
        )
        assertEquals(16, icons.size)
        assertEquals(listOf("avatar-0", SPRITE, SIGNATURE, "avatar-1"), icons.take(4).map { it.url })
        assertEquals(
            listOf(MediaIconKind.AVATAR, MediaIconKind.PERSO, MediaIconKind.BUILTIN, MediaIconKind.AVATAR),
            icons.take(4).map { it.kind },
        )
        assertEquals((0..13).map { "avatar-$it" }, icons.filter { it.kind == MediaIconKind.AVATAR }.map { it.url })
    }

    @Test
    fun `smileys follow the same quote and spoiler visibility as images`() {
        fun smiley(name: String) = PostBlock.Paragraph(
            listOf(PostInline.Smiley(SmileyKind.Builtin(":o"), "https://example.invalid/$name.gif")),
        )

        val paragraph = smiley("paragraph")
        val quoted = smiley("quoted")
        val longQuoteTail = smiley("folded")
        val longQuoteText = PostBlock.Paragraph(List(20) { PostInline.Text("A line in a long quote.\n") })
        val content = PostContent(listOf(
            paragraph,
            PostBlock.Quote("Author", 1, 1, PostContent(listOf(quoted))),
            PostBlock.Spoiler(null, PostContent(listOf(smiley("spoiler")))),
            PostBlock.Quote("Blocked", 1, 2, PostContent(listOf(smiley("blocked")))),
            PostBlock.Quote("Author", 1, 3, PostContent(listOf(longQuoteText, longQuoteTail))),
        ))
        val posts = listOf(post("unused").copy(avatarUrl = null, content = content))
        val visibleUrls = listOf("https://example.invalid/paragraph.gif", "https://example.invalid/quoted.gif")
        assertEquals(visibleUrls, neighbourMedia(posts, false, setOf("blocked"), true).map { it.url })
        assertEquals(
            visibleUrls + "https://example.invalid/folded.gif",
            neighbourMedia(posts, false, setOf("blocked"), false).map { it.url },
        )
    }

    @Test
    fun `both public slots share one untrusted probe without decoding the sprite`() = runTest {
        installLoader()
        val sizes = DefaultIntrinsicMediaSizeCache()
        val budget = mediaBudget(sizes, MediaAttemptLedger())
        coroutineScope {
            launch { budget.load(0, NeighbourMediaPage(listOf(post("cached"))), signatures = false, settings = null) }
            launch { budget.load(1, NeighbourMediaPage(listOf(post("other"))), signatures = false, settings = null) }
        }
        assertNull(sizes.get(SPRITE))
        assertEquals(1, requests.count { it.first == SPRITE })
        assertEquals(3, requests.size)
        assertEquals(setOf(SPRITE, "cached", "other"), requests.map { it.first }.toSet())
        assertEquals(setOf(CachePolicy.ENABLED), requests.map { it.second }.toSet())
    }

    @Test
    fun `fresh painter and probe failures spend their icon slots and a new budget can retry after expiry`() = runTest {
        installLoader()
        val ledger = MediaAttemptLedger()
        val sizes = DefaultIntrinsicMediaSizeCache()
        val page = NeighbourMediaPage(listOf(post("avatar").copy(content = PostContent(emptyList()))))
        val budget = mediaBudget(sizes, ledger)
        val now = System.currentTimeMillis()
        ledger.settleFailure("avatar", 0, MediaAttemptKind.PAINTER, now)
        ledger.settleFailure(SIGNATURE, 0, MediaAttemptKind.PROBE, now)
        budget.load(0, page, signatures = true, settings = null)
        assertTrue(requests.isEmpty())

        val expired = now - MediaAttemptLedger.FAILURE_TTL_MILLIS
        ledger.settleFailure("avatar", 0, MediaAttemptKind.PAINTER, expired)
        ledger.settleFailure(SIGNATURE, 0, MediaAttemptKind.PROBE, expired)
        budget.load(1, page, signatures = true, settings = null)
        assertTrue(requests.isEmpty())

        mediaBudget(sizes, ledger).load(0, page, signatures = true, settings = null)
        assertEquals(setOf("avatar", SIGNATURE), requests.map { it.first }.toSet())
        assertEquals(2, requests.size)
    }

    @Test
    fun `a failed speculative sprite probe skips the decode and leaves the visible probe free to try`() = runTest {
        val loader = installLoader(failFirstSpriteRequest = true)
        val ledger = MediaAttemptLedger()
        val sizes = DefaultIntrinsicMediaSizeCache()
        val page = NeighbourMediaPage(listOf(post("unused").copy(avatarUrl = null)))
        mediaBudget(sizes, ledger).load(0, page, signatures = false, settings = null)
        assertEquals(listOf(SPRITE to CachePolicy.ENABLED), requests.toList())
        assertNull(sizes.get(SPRITE))
        assertTrue(ledger.isUntried(SPRITE, MediaAttemptKind.PROBE))
        assertTrue(ledger.isUntried(SPRITE, MediaAttemptKind.PAINTER))

        val context = ApplicationProvider.getApplicationContext<Context>()
        measureAndCacheIntrinsicMediaSize(SPRITE, sizes, ledger, context, loader, isContentMedia = false)
        assertEquals(2, requests.size)
        assertEquals(IntSize(24, 16), sizes.get(SPRITE)?.size)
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

    @Test
    fun `each mode requires a known network and only always permits a metered network`() = runTest {
        val expected = mapOf(
            NeighbourImagePreload.NEVER to listOf(false, false, false),
            NeighbourImagePreload.UNMETERED to listOf(false, false, true),
            NeighbourImagePreload.ALWAYS to listOf(false, true, true),
        )
        for (mode in NeighbourImagePreload.entries) {
            for ((index, metered) in listOf(null, true, false).withIndex()) {
                val policy = NeighbourImagePolicy(flowOf(mode), Dispatchers.IO) {
                    NetworkDiagnosticsContext(metered = metered)
                }
                val allowed = expected.getValue(mode)[index]
                assertEquals(allowed, policy.permittedMode().first() != null)
                assertEquals(allowed, policy.allowsNow(mode))
            }
        }
    }

    @Test
    fun `entry starts at the saved row or last topic post and follows structural inline promotion`() {
        val posts = List(5) { imagePost(it) }
        val saved = NeighbourMediaPage(posts, firstPostIndex = 2)
        assertEquals(listOf(2, 3, 4, 1, 0), saved.arrivalOrder().map { it.numreponse })
        val bottom = saved.copy(firstPostIndex = 4, hiddenNumreponses = setOf(3))
        val selected = neighbourImages(bottom.arrivalOrder(), false, emptySet(), false)
        assertEquals(listOf(4, 2, 1, 0).map(::imageUrl), selected.map { it.url }.toList())
        val inline = PostInline.InlineImage(imageUrl(1), null)
        val linked = PostInline.Link("https://example.invalid/target", listOf(inline))
        val isolated = PostBlock.Paragraph(listOf(linked))
        val mixed = PostBlock.Paragraph(listOf(PostInline.Text("text"), PostInline.Strong(listOf(
            PostInline.InlineImage(imageUrl(2), null),
        ))))
        val post = posts.first().copy(content = PostContent(listOf(isolated, mixed)))
        assertEquals(
            listOf(NeighbourImage(imageUrl(1), false, 0), NeighbourImage(imageUrl(2), true, 0)),
            neighbourImages(listOf(post), false, emptySet(), false).toList(),
        )
    }

    @Test
    fun `only inline neighbours in a list lose the hanging indent from their decode width`() {
        val items = PostBlock.Paragraph(
            listOf(
                PostInline.Text("• item "), PostInline.InlineImage(imageUrl(1), null),
                PostInline.LineBreak, PostInline.Text("• next"), PostInline.LineBreak,
                PostInline.InlineImage(imageUrl(2), null),
            ),
            isBulletList = true,
        )
        val post = imagePost(0).copy(content = PostContent(listOf(items)))
        val (inline, promoted) = neighbourImages(listOf(post), false, emptySet(), false).toList()
        val density = Density(1f)
        val width = PostImageMaxWidth.DEFAULT
        val layout = NeighbourImageLayout(400, density, width, 480f, false, true, bulletInsetPx = 23)
        assertEquals(density.inlineMediaConstraints(377f, width), layout.constraints(inline))
        assertEquals(density.blockMediaConstraints(400f, width, 480f), layout.constraints(promoted))
    }

    @Test
    fun `a denied batch warms icons only and begins image requests when the network becomes eligible`() {
        installLoader()
        val network = TestNetwork().apply { change(true) }
        val mode = MutableStateFlow(NeighbourImagePreload.NEVER)
        val settings = NeighbourImagePolicy(mode, Dispatchers.Main.immediate, network)
        val page = NeighbourMediaPage(listOf(post("avatar")), MutableStateFlow(true))
        compose.setContent {
            CompositionLocalProvider(LocalNeighbourImagePolicy provides settings) {
                WarmNeighbourMedia(1, page, null, false, PostMediaDiskCachePolicy.DISABLED)
            }
        }
        compose.waitUntil(5_000) { network.reads.get() >= 1 }
        compose.waitForIdle()
        val icons = setOf("avatar", SPRITE)
        assertEquals(icons, requests.map { it.first }.toSet())
        compose.runOnIdle { mode.value = NeighbourImagePreload.UNMETERED }
        compose.waitUntil(5_000) { network.reads.get() >= 2 }
        compose.waitForIdle()
        assertEquals(icons, requests.map { it.first }.toSet())
        network.change(false)
        compose.waitUntil(5_000) { requests.size >= 3 }
        compose.waitForIdle()
        // The inline image inside the closed spoiler is still hidden.
        assertEquals(icons + "https://example.invalid/block.png", requests.map { it.first }.toSet())
    }

    @Test
    fun `public animations and inconclusive GIFs leave the decoder to the foreground`() {
        installLoader()
        val cache = DefaultIntrinsicMediaSizeCache()
        val ledger = MediaAttemptLedger()
        val size = IntSize(160, 120)
        val animated = listOf("image/webp", "image/heif", "image/heic", "image/gif", "image/avif")
        val skipped = animated.map { IntrinsicMediaMetadata(size, it, ProbeAnimation.ANIMATED) } +
            IntrinsicMediaMetadata(size, "image/gif")
        val decoded = listOf("image/webp", "image/heif", "image/heic").map { IntrinsicMediaMetadata(size, it) } +
            IntrinsicMediaMetadata(size, "image/gif", ProbeAnimation.STATIC)
        for ((index, header) in (skipped + decoded).withIndex()) {
            ledger.acceptGeometry(imageUrl(index), 0, header, MediaAttemptKind.PROBE)
        }
        // Each side has two decode slots. A speculative GIF would displace a required decode.
        val left = NeighbourMediaPage((0..7).map(::imagePost))
        val right = NeighbourMediaPage((8..9).map(::imagePost))
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.ALWAYS), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = false)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
                LocalNeighbourImagePolicy provides settings,
            ) {
                WarmNeighbourMedia(1, left, right, false, PostMediaDiskCachePolicy.ENABLED)
            }
        }
        compose.waitUntil(5_000) { requests.size >= decoded.size }
        assertEquals((6..9).map(::imageUrl).toSet(), requests.map { it.first }.toSet())
    }

    @Test
    fun `an inconclusive perso GIF still decodes after the header probe`() {
        installLoader()
        val cache = DefaultIntrinsicMediaSizeCache()
        cache.putSuccess(SPRITE, IntrinsicMediaMetadata(IntSize(16, 16), "image/gif"))
        val page = NeighbourMediaPage(listOf(post("avatar").copy(avatarUrl = null)))
        compose.setContent {
            CompositionLocalProvider(LocalIntrinsicMediaSizeCache provides cache) {
                WarmNeighbourMedia(1, page, null, false, PostMediaDiskCachePolicy.ENABLED)
            }
        }
        compose.waitUntil(5_000) { requests.isNotEmpty() }
        assertEquals(listOf(SPRITE to CachePolicy.ENABLED), requests.toList())
    }

    @Test
    fun `an untrusted public probe leaves the real painter and probe free to try`() {
        installLoader()
        val cache = DefaultIntrinsicMediaSizeCache()
        val ledger = MediaAttemptLedger()
        val page = NeighbourMediaPage(listOf(imagePost(0), imagePost(1)))
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.UNMETERED), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = false)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalIntrinsicMediaSizeCache provides cache,
                LocalMediaAttemptLedger provides ledger,
                LocalNeighbourImagePolicy provides settings,
            ) {
                WarmNeighbourMedia(1, page, null, false, PostMediaDiskCachePolicy.ENABLED)
            }
        }
        // The second URL cannot start until the first ColorImage (not a header) has returned.
        compose.waitUntil(5_000) { requests.any { it.first == imageUrl(1) } }
        val url = imageUrl(0)
        assertNull(cache.get(url))
        assertNull(ledger.geometryOf(url))
        assertFalse(ledger.isSettled(url, MediaAttemptKind.PROBE))
        assertFalse(ledger.isSettled(url, MediaAttemptKind.PAINTER))
        assertEquals(1, requests.count { it.first == url })
    }

    @Test
    fun `metering preference and revocation interrupt real private workers and their queues`() {
        installLoader(hold = true)
        val network = TestNetwork()
        val mode = MutableStateFlow(NeighbourImagePreload.UNMETERED)
        val settings = NeighbourImagePolicy(mode, Dispatchers.IO, network)
        val stamp = MutableStateFlow(true)
        val page = NeighbourMediaPage(List(4) { imagePost(it) }, stamp)
        compose.setContent {
            CompositionLocalProvider(LocalNeighbourImagePolicy provides settings) {
                WarmNeighbourMedia(1, page, null, false, PostMediaDiskCachePolicy.DISABLED)
            }
        }
        compose.waitUntil(5_000) { requests.size == 1 }
        network.change(true)
        compose.waitUntil(5_000) { cancelled.get() == 1 }
        mode.value = NeighbourImagePreload.ALWAYS
        compose.waitUntil(5_000) { requests.size == 2 }
        mode.value = NeighbourImagePreload.NEVER
        compose.waitUntil(5_000) { cancelled.get() == 2 }
        mode.value = NeighbourImagePreload.ALWAYS
        compose.waitUntil(5_000) { requests.size == 3 }
        stamp.value = false
        compose.waitUntil(5_000) { cancelled.get() == 3 }
        assertEquals(List(3) { imageUrl(0) to CachePolicy.DISABLED }, requests)
    }

    @Test
    fun `private slots warm two distinct images per side after icons and share duplicates`() {
        installLoader()
        val settings = NeighbourImagePolicy(flowOf(NeighbourImagePreload.ALWAYS), Dispatchers.IO) {
            NetworkDiagnosticsContext(metered = true)
        }
        val stamp = MutableStateFlow(true)
        val posts = List(5) { imagePost(it) }
        val first = posts.first().copy(avatarUrl = "avatar")
        val left = NeighbourMediaPage(listOf(first) + posts.drop(1), stamp)
        val right = left.copy()
        compose.setContent {
            CompositionLocalProvider(LocalNeighbourImagePolicy provides settings) {
                WarmNeighbourMedia(1, left, right, false, PostMediaDiskCachePolicy.DISABLED)
            }
        }
        compose.waitUntil(5_000) { requests.size >= 5 }
        compose.waitForIdle()
        assertEquals("avatar", requests.first().first)
        assertEquals(5, requests.size)
        assertEquals(setOf("avatar") + (0..3).map(::imageUrl), requests.map { it.first }.toSet())
    }

    private fun imageUrl(index: Int) = "https://example.invalid/$index.png"

    private fun imagePost(index: Int) = post("unused").copy(
        numreponse = index,
        avatarUrl = null,
        content = PostContent(listOf(PostBlock.Image(imageUrl(index), null))),
        signature = null,
    )

    private class TestNetwork : NetworkDiagnosticsContextProvider {
        val reads = AtomicInteger()
        @Volatile private var metered = false
        @Volatile private var listener: ((NetworkDiagnosticsEvent) -> Unit)? = null

        override fun snapshot(): NetworkDiagnosticsContext {
            reads.incrementAndGet()
            return NetworkDiagnosticsContext(metered = metered)
        }

        override fun observe(listener: (NetworkDiagnosticsEvent) -> Unit): DiagnosticsSubscription {
            this.listener = listener
            return DiagnosticsSubscription { this.listener = null }
        }

        fun change(value: Boolean) {
            metered = value
            listener?.invoke(NetworkDiagnosticsEvent(NetworkDiagnosticsEventKind.METERED))
        }
    }

    private fun mediaBudget(sizes: IntrinsicMediaSizeCache, ledger: MediaAttemptLedger) = MediaBudget(
        ApplicationProvider.getApplicationContext<Context>(),
        PostMediaDiskCachePolicy.ENABLED,
        NeighbourImageLayout(400, Density(1f), PostImageMaxWidth.DEFAULT, 480f, false, true),
        sizes,
        ledger,
    )

    private fun installLoader(hold: Boolean = false, failFirstSpriteRequest: Boolean = false): ImageLoader {
        val recorder = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                requests += chain.request.data to chain.request.diskCachePolicy
                if (failFirstSpriteRequest && chain.request.data == SPRITE &&
                    requests.count { it.first == SPRITE } == 1
                ) {
                    return ErrorResult(null, chain.request, IllegalStateException("sprite unavailable"))
                }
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
        val quoted = PostBlock.Paragraph(listOf(PostInline.Strong(listOf(sprite))))
        val hidden = PostBlock.Spoiler(null, PostContent(listOf(PostBlock.Paragraph(listOf(inline)))))
        val quote = PostBlock.Quote("Author", 1, 1, PostContent(listOf(quoted, hidden)))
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

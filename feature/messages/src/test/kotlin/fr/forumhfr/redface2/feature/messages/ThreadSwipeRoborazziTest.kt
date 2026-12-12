package fr.forumhfr.redface2.feature.messages

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPage
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageThreadPreview
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.messages.PrivateMessageThread
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.pager.SwipeReadingPreview
import fr.forumhfr.redface2.core.ui.post.PostFoldSession
import fr.forumhfr.redface2.core.ui.theme.LocalFoldLongQuotes
import fr.forumhfr.redface2.core.ui.zoom.rememberPinchZoomState
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Only synthetic messages. The session-cache emission owns the arrival while the GET is pending. */
@OptIn(ExperimentalTestApi::class, coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThreadSwipeRoborazziTest {
    private val avatarPolicies = CopyOnWriteArrayList<CachePolicy>()
    private val imagePolicies = CopyOnWriteArrayList<CachePolicy>()

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun installImages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recorder = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                if (chain.request.data == AVATAR) avatarPolicies += chain.request.diskCachePolicy
                if (chain.request.data == IMAGE) imagePolicies += chain.request.diskCachePolicy
                return chain.proceed()
            }
        }
        val engine = FakeImageLoaderEngine.Builder()
            .intercept(IMAGE, ColorImage(BLUE, width = 300, height = 100))
            .intercept(AVATAR, ColorImage(0xFF9CCC65.toInt(), width = 48, height = 48))
            .build()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(recorder)
                add(engine)
            }.build(),
        )
    }

    @After
    fun resetImages() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `the incoming MP pane disables disk caching for message images before release`() {
        val source = initialState()
        val preview = ThreadPreviewSource(
            PrivateMessageThreadPreview(thread(3), MutableStateFlow(true)),
            resolveThreadLanding(3, "Orion", 3, null),
        ).project(source, 3)
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                SwipeReadingPreview(forward = true, offsetPx = { -500f }) {
                    ThreadPreviewPane(3, source, preview, emptyList(), showQuote = false, linkQuotes = false)
                }
            }
        }
        compose.waitUntil(5_000) { imagePolicies.isNotEmpty() }
        assertEquals(setOf(CachePolicy.DISABLED), imagePolicies.toSet())
        assertEquals(setOf(CachePolicy.DISABLED), avatarPolicies.toSet())
    }

    @Test
    fun `MP folds survive refresh recreation and a page round trip`() {
        val source = initialState()
        val original = thread(2)
        val message = original.messages.first()
        val spoiler = message.content.blocks.filterIsInstance<PostBlock.Spoiler>().single()
        val quote = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text("Long quote. ".repeat(40))))))
        val body = PostContent(listOf(spoiler, PostBlock.Quote("Lune", 8, 1, quote)))
        val page = original.copy(messages = listOf(message.copy(content = body)))
        var current by mutableStateOf(page)
        var generation by mutableStateOf(1)
        var preview by mutableStateOf(false)
        val slot = ThreadPreviewSource(
            PrivateMessageThreadPreview(page, MutableStateFlow(true)),
            resolveThreadLanding(2, "Orion", 2, null),
        ).project(source, 2)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val mode = PrivateMessageThreadUiState.Mode.Content(current, PrivateMessageThreadPage.Source.NETWORK)
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalFoldLongQuotes provides true) {
                    PostFoldSession(generation) {
                        if (preview) {
                            SwipeReadingPreview(forward = true, offsetPx = { -500f }) {
                                ThreadPreviewPane(2, source, slot, emptyList(), showQuote = false, linkQuotes = false)
                            }
                        } else {
                            ThreadMessages(
                                source.copy(mode = mode, page = current.page), mode, rememberLazyListState(),
                                emptyList(), MessageQuoteCallbacks(null, {}), onGoToCitedPost = null,
                            )
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("(afficher)").performClick()
        compose.onNodeWithText("Déplier", substring = true).performClick()
        compose.runOnIdle { current = page.copy(subject = "Updated") }
        compose.onNodeWithText("(masquer)").assertExists()
        compose.onNodeWithText("Replier", substring = true).assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("(masquer)").assertExists()
        compose.onNodeWithText("Replier", substring = true).assertExists()
        val open = compose.onRoot().captureToImage().asAndroidBitmap()
        // The recap can repeat exactly the same message on the adjacent page.
        compose.runOnIdle { current = page.copy(page = 3) }
        compose.onNodeWithText("(afficher)").assertExists()
        compose.onNodeWithText("Déplier", substring = true).assertExists()
        compose.runOnIdle { preview = true }
        assertTrue(open.sameAs(compose.onRoot().captureToImage().asAndroidBitmap()))
        compose.runOnIdle {
            current = page
            preview = false
        }
        compose.onNodeWithText("(masquer)").assertExists()
        compose.onNodeWithText("Replier", substring = true).assertExists()
        compose.runOnIdle { generation++ }
        compose.onNodeWithText("(afficher)").assertExists()
        compose.onNodeWithText("Déplier", substring = true).assertExists()
    }

    @Test
    fun previousWithAnchor() = capture(1, PrivateMessageScrollAnchor(1, 36))

    @Test
    fun nextPrefetched() = capture(3, null)

    @Test
    fun fastRefreshCannotReplaceTheFirstFrame() = capture(3, null, fastRefresh = true)

    private fun capture(target: Int, anchor: PrivateMessageScrollAnchor?, fastRefresh: Boolean = false) {
        val session = PrivateMessageReaderSession(LazyListState(), PrivateMessageListAlignment(), { false }, {})
        val landing = resolveThreadLanding(3, "Orion", target, anchor)
        val neighbour = thread(target)
        val slot = PrivateMessageThreadPreview(neighbour, MutableStateFlow(true))
        val next = ThreadPreviewSource(slot, landing)
        var state by mutableStateOf(initialState())
        val callbacks = PrivateMessageThreadCallbacks(
            onBack = {}, onReply = {}, onRetry = {}, onRefresh = {},
            onOpenRoster = {}, onDismissRoster = {}, onRetryRoster = {}, onManageRecipients = {},
            observePagePreview = { page -> flowOf(next.takeIf { page == target }) },
            onSelectPage = { page, _ ->
                assertEquals(target, page)
                state = state.copy(
                    mode = PrivateMessageThreadUiState.Mode.Content(
                        neighbour, PrivateMessageThreadPage.Source.SESSION_CACHE,
                    ),
                    page = target,
                    pageGeneration = landing.generation,
                    pageLanding = landing,
                    isRefreshing = !fastRefresh,
                )
                if (fastRefresh) {
                    val changed = neighbour.copy(messages = neighbour.messages.map { it.copy(author = "Vénus") })
                    val network = PrivateMessageThreadPage.Source.NETWORK
                    state = state.copy(mode = PrivateMessageThreadUiState.Mode.Content(changed, network))
                }
            },
        )
        lateinit var motion: ThreadSwipeTransition
        compose.setContent {
            motion = rememberThreadSwipeTransition(session.alignment, animated = true)
            val zoom = rememberPinchZoomState(state.page, rememberCoroutineScope())
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    ThreadSwipeHost(
                        motion, state, callbacks, session, zoom, { callbacks.onSelectPage(it, null) }, emptyList(),
                    ) { active ->
                        val content = active.mode as PrivateMessageThreadUiState.Mode.Content
                        PrivateMessagePageLandingEffect(
                            PrivateMessageLandingRenderContext(
                                session.listState, content.thread, active.connectedPseudo,
                                active.isRefreshing, session.alignment, active.placement(),
                            ),
                            PrivateMessageLandingPresentation(active.pageLanding) {
                                state = state.copy(pageLanding = null)
                            },
                        )
                        ThreadMessages(
                            active, content, session.listState, emptyList(), MessageQuoteCallbacks(null, {}),
                            onGoToCitedPost = null, zoomState = zoom,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val root = compose.onRoot()
        compose.waitUntil(5_000) { avatarPolicies.isNotEmpty() }
        assertEquals(listOf(CachePolicy.DISABLED), avatarPolicies.toList())
        assertTrue(imagePolicies.isEmpty())
        val name = "src/test/screenshots/swipe_thread_ram_$target"
        val direction = if (target == 3) -1 else 1
        root.performTouchInput {
            down(center)
            moveBy(Offset(direction * (width / 2f + 8.dp.toPx()), 0f))
        }
        compose.waitForIdle()
        if (!fastRefresh) root.captureRoboImage("${name}_half.png")
        root.performTouchInput { moveBy(Offset(direction * width / 2f, 0f)) }
        compose.waitForIdle()
        val cover = root.captureToImage().asAndroidBitmap()
        val imageVisible = (0 until cover.height).any { cover.getPixel(cover.width / 2, it) == BLUE }
        assertTrue("The fake image must be painted", imageVisible)
        compose.mainClock.autoAdvance = false
        root.performTouchInput { up() }
        assertTrue(motion.flight?.arrived == true)
        repeat(15) {
            if (motion.flight != null) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertNull(motion.frozen)
            assertEquals(target, session.alignment.alignedPage)
            assertEquals(!fastRefresh, state.isRefreshing)
        }
        val arrival = root.captureToImage().asAndroidBitmap()
        assertTrue("The first uncovered frame must match the full pane", cover.sameAs(arrival))
        if (fastRefresh) {
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
            val refreshed = root.captureToImage().asAndroidBitmap()
            assertFalse("The refreshed rows must take over in place", arrival.sameAs(refreshed))
        } else {
            arrival.captureRoboImage("${name}_arrival.png")
        }
    }

    private fun initialState() = PrivateMessageThreadUiState.initial(PrivateMessageThreadRequest(42, 2)).copy(
        mode = PrivateMessageThreadUiState.Mode.Content(thread(2), PrivateMessageThreadPage.Source.NETWORK),
        totalPages = 3,
        connectedPseudo = "Orion",
        showSignatures = true,
        fullWidthPosts = true,
    )

    private fun thread(page: Int): PrivateMessageThread {
        val note = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text("Rendez-vous au phare.")))))
        val messages = List(3) { index ->
            val title = PostInline.Strong(listOf(PostInline.Text("Page $page · message ${index + 1}")))
            val body = buildList {
                add(PostBlock.Paragraph(listOf(title, PostInline.Text("  À la mer"))))
                add(PostBlock.Quote("Lune", 8, 1, note))
                if (page != 2) add(PostBlock.Image(IMAGE, "Océan"))
                add(PostBlock.Spoiler(null, note))
            }
            Post(
                page * 10 + index, if (index == 1) "Orion" else "Soleil", Instant.EPOCH, PostContent(body),
                AVATAR.takeIf { page != 2 }, false, false, emptyList(), null, signature = note,
            )
        }
        return PrivateMessageThread(
            threadId = 42, subject = "Voyage", correspondent = "Soleil", messages = messages,
            page = page, totalPages = 3,
        )
    }

    private companion object {
        const val IMAGE = "https://example.invalid/sea.png"
        const val AVATAR = "https://example.invalid/moon.png"
        val BLUE = 0xFF1976D2.toInt()
    }
}

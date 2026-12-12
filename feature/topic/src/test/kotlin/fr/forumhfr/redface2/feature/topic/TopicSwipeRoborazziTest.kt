package fr.forumhfr.redface2.feature.topic

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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

/** Drive the real detector, VM, list and landing with a controlled Room stream and controlled revalidation. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class, coil3.annotation.DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopicSwipeRoborazziTest {
    private val dispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())
    private val repository = Pages()
    private lateinit var model: TopicViewModel
    private lateinit var motion: TopicSwipeTransition

    @get:Rule
    val compose = createComposeRule(dispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = FakeImageLoaderEngine.Builder()
            .intercept(IMAGE, ColorImage(TEAL, width = 300, height = 100))
            .intercept(AVATAR, ColorImage(0xFFEB984E.toInt(), width = 48, height = 48))
            .build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context).components { add(engine) }.build())
        model = submitFeedbackTestViewModel(repository)
    }

    @After
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
        SingletonImageLoader.reset()
    }

    @Test
    fun previousRoom() = capture(1, visited = false)

    @Test
    fun nextRoom() = capture(3, visited = false)

    @Test
    fun previousRam() = capture(1, visited = true)

    @Test
    fun nextRam() = capture(3, visited = true)

    @Test
    fun fastRefreshCannotReplaceTheFirstFrame() = capture(1, visited = false, fastRefresh = true)

    private fun capture(target: Int, visited: Boolean, fastRefresh: Boolean = false) {
        val list = LazyListState()
        val alignment = TopicListAlignment()
        compose.setContent {
            val state by model.state.collectAsState()
            motion = rememberTopicSwipeTransition(animated = true)
            TopicLandingAlignmentEffect(state.landing, state.request.page, true, alignment)
            LaunchedEffect(model) {
                model.effects.collect { effect ->
                    if (effect is TopicEffect.PagePosition) alignment.applyPosition(model, list, effect)
                }
            }
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) {
                    TopicSwipeHost(motion, state, list, alignment, model::previewForPage, {
                        alignment.selectPage(model, list, it)
                    }) { active, _ ->
                        TopicPostList(active, list, null, emptyList(), userScrollEnabled = true)
                    }
                }
            }
        }
        compose.runOnIdle { alignment.onLandingApplied(2) }
        if (visited) {
            compose.runOnIdle { model.switchToPage(target) }
            // Expand the post at the return anchor before leaving this page. Its saved state
            // must not change the first uncovered frame relative to the fresh preview.
            if (target == 3) {
                compose.onAllNodesWithText("(afficher)")[1].performClick()
                compose.onNodeWithText("(masquer)").assertExists()
            }
            compose.runOnIdle { model.switchToPage(2, TopicScrollAnchor(2, 36)) }
        }
        compose.runOnIdle {
            assertEquals(visited, model.peekPageSnapshot(target) != null)
            repository.refresh = true
            repository.hold = !fastRefresh
        }
        val direction = if (target == 3) -1 else 1
        val origin = if (visited) "ram" else "room"
        val name = "src/test/screenshots/swipe_topic_${origin}_$target"
        val root = compose.onRoot()
        root.performTouchInput {
            down(center)
            moveBy(Offset(direction * (width / 2f + 8.dp.toPx()), 0f))
        }
        compose.waitForIdle()
        if (!fastRefresh) root.captureRoboImage("${name}_half.png")
        root.performTouchInput { moveBy(Offset(direction * width / 2f, 0f)) }
        compose.waitForIdle()
        val cover = root.captureToImage().asAndroidBitmap()
        val imageVisible = (0 until cover.height).any { cover.getPixel(cover.width / 2, it) == TEAL }
        assertTrue("The fake image must be painted", imageVisible)
        compose.mainClock.autoAdvance = false
        root.performTouchInput { up() }
        assertTrue(motion.flight?.arrived == true)
        compose.mainClock.advanceTimeUntil(1_000) { motion.flight == null }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {
            assertNull(motion.frozen)
            assertEquals(target, alignment.alignedPage)
            assertEquals(!fastRefresh, (model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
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

    private class Pages : TopicRepository {
        private val rows = (1..3).associateWith { MutableStateFlow<Topic?>(null) }
        var refresh = false
        var hold = false

        override fun observeCachedTopicPage(cat: Int, post: Int, page: Int) = rows.getValue(page)

        override suspend fun prefetch(cat: Int, post: Int, page: Int) {
            rows.getValue(page).value = topic(page)
        }

        override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
            val cached = rows.getValue(page).value ?: topic(page)
            emit(TopicPageEmission(cached, provisional = refresh))
            if (hold) awaitCancellation()
            if (refresh) {
                val changed = cached.copy(posts = cached.posts.map { it.copy(author = "Rose") })
                emit(TopicPageEmission(changed, provisional = false))
            }
        }

        override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic = error("Unexpected refresh")
        override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
            error("Unexpected quote request")

        private fun topic(page: Int): Topic {
            val posts = List(3) { index ->
                val title = PostInline.Strong(listOf(PostInline.Text("Page $page · message ${index + 1}")))
                val note = PostContent(listOf(PostBlock.Paragraph(listOf(PostInline.Text("Un peu de lumière.")))))
                val body = buildList {
                    add(PostBlock.Paragraph(listOf(title, PostInline.Text("  Au jardin"))))
                    add(PostBlock.Quote("Iris", 9, 1, note))
                    if (page != 2) add(PostBlock.Image(IMAGE, "Jardin"))
                    add(PostBlock.Spoiler(null, note))
                }
                Post(
                    page * 10 + index, "Jasmin", Instant.EPOCH, PostContent(body),
                    AVATAR.takeIf { page != 2 }, false, false, emptyList(), null,
                )
            }
            return fakeTopic(page, 3, posts = posts)
        }
    }

    private companion object {
        const val IMAGE = "https://example.invalid/garden.png"
        const val AVATAR = "https://example.invalid/avatar.png"
        val TEAL = 0xFF00897B.toInt()
    }
}

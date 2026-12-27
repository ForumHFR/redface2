package fr.forumhfr.redface2.feature.topic

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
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
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.PollOption
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.write.PollVoteChoice
import fr.forumhfr.redface2.core.model.write.PollVoteForm
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.LocalShowScrollbar
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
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
    private val requests = CopyOnWriteArrayList<Pair<Any, CachePolicy>>()
    private lateinit var model: TopicViewModel
    private lateinit var motion: TopicSwipeTransition

    /** This test mounts the content alone, so it plays the part of the screen's ActivePageEffects. */
    private fun activeModel() = submitFeedbackTestViewModel(repository).also { it.setPageActive(true) }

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
        val recorder = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                requests += chain.request.data to chain.request.diskCachePolicy
                return chain.proceed()
            }
        }
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(recorder)
                add(engine)
            }.build(),
        )
        model = activeModel()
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

    @Test
    fun `an open spoiler stays open in the returning pane and the uncovered list`() =
        capture(3, visited = true, expanded = true)

    @Test
    fun `anonymous Room to authenticated arrival keeps the own footer and reply FAB`() =
        anonymousArrival(1)

    @Test
    fun `anonymous poll to live results keeps the same pixels`() = anonymousArrival(3, results = true)

    @Test
    fun `anonymous poll to live vote controls keeps the same pixels`() = anonymousArrival(3, results = false)

    @Test
    fun `a visited page accepts reply quote moderator edit and menu while Room revalidates`() =
        checkRevalidatingActions(guest = false)

    @Test
    fun `a guest page opens the menu but keeps projected writes inert`() =
        checkRevalidatingActions(guest = true)

    private fun checkRevalidatingActions(guest: Boolean) {
        model.viewModelScope.cancel()
        repository.anonymous = guest
        repository.moderator = !guest
        model = activeModel()
        if (!guest) {
            model.switchToPage(3)
            model.switchToPage(2)
        }
        repository.refresh = true
        repository.hold = true
        model.switchToPage(3)
        val state = model.state.value
        val loaded = state.mode as TopicUiState.Mode.Loaded
        assertTrue(loaded.provisional)
        val actions = mutableListOf<String>()
        val list = LazyListState()
        compose.setContent {
            RedfaceTheme {
                TopicPostList(
                    state, list, null, emptyList(),
                    onQuoteRequested = { actions += "quote" },
                    onQuoteFullEditorRequested = { actions += "long quote" },
                    onToggleMultiQuote = { actions += "basket" },
                    onEdit = { _, _, _ -> actions += "edit" },
                    onOpenMenu = { actions += "menu" },
                )
                TopicBottomActionsHost(
                    state.copy(showPageFabs = false), loaded, true, emptyList(), {},
                    { _, _ -> actions += "reply" }, { _, _ -> }, {},
                )
            }
        }
        compose.onNodeWithContentDescription("Répondre").performClick()
        if (guest) {
            tapProjectedAction("Citer")
            tapProjectedAction("+ Citer")
            tapProjectedAction("Modifier")
        } else {
            val quote = compose.onAllNodesWithText("Citer")[0].assertIsDisplayed()
            quote.performClick()
            quote.performTouchInput { longClick() }
            compose.onAllNodesWithContentDescription("Ajouter à la citation multiple")[0]
                .assertIsDisplayed()
                .performClick()
            compose.onAllNodesWithText("Modifier")[0].performClick()
        }
        compose.onAllNodesWithContentDescription("Options du post")[0].performClick()
        val expected = if (guest) listOf("menu") else listOf("reply", "quote", "long quote", "basket", "edit", "menu")
        assertEquals(expected, actions)
    }

    @Test
    fun `guest neighbours warm a known avatar even before any card is composed`() {
        model.viewModelScope.cancel()
        repository.anonymous = true
        model = activeModel()
        val list = LazyListState()
        val alignment = TopicListAlignment()
        compose.setContent {
            val state by model.state.collectAsState()
            motion = rememberTopicSwipeTransition(animated = true)
            TopicSwipeHost(motion, state, list, alignment, model::previewForPage, {}) { _, _ -> }
        }
        compose.waitUntil(5_000) { requests.isNotEmpty() }
        assertEquals(listOf(AVATAR to CachePolicy.ENABLED), requests.toList())
    }

    @Test
    fun `travel projects a neighbour once and defers its avatar until unlock`() {
        val list = LazyListState()
        val alignment = TopicListAlignment()
        val source = model.state.value
        val state = mutableStateOf(source.copy(availablePages = (1..4).toList()))
        val post = Post(4, "Author", Instant.EPOCH, PostContent(emptyList()), AVATAR, false, false, emptyList(), null)
        val mode = TopicUiState.Mode.Loaded(fakeTopic(4, 4, posts = listOf(post)))
        var projections = 0
        val peek: (Int) -> TopicPagePreview? = { page ->
            if (page == 4) {
                projections++
                TopicPagePreview(mode, TopicScrollAnchor(0, 0))
            } else {
                null
            }
        }
        compose.setContent {
            motion = rememberTopicSwipeTransition(animated = true)
            TopicSwipeHost(motion, state.value, list, alignment, peek, {}) { _, _ -> }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            motion.commit(2, 3, 0f) {
                state.value = state.value.copy(
                    request = source.request.copy(page = 3),
                    mode = TopicUiState.Mode.Loaded(fakeTopic(3, 4)),
                    landing = TopicUiState.Landing.None,
                )
            }
        }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle { state.value = state.value.copy(showPageFabs = !source.showPageFabs) }
        compose.mainClock.advanceTimeBy(48)
        compose.runOnIdle {
            assertTrue(motion.locked)
            assertEquals(1 to 0, projections to requests.size)
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.waitUntil(5_000) { requests.isNotEmpty() }
        assertFalse(motion.locked)
        assertEquals(listOf(AVATAR to CachePolicy.ENABLED), requests.toList())
    }

    private fun anonymousArrival(target: Int, results: Boolean? = null) {
        model.viewModelScope.cancel()
        repository.anonymous = true
        repository.results = results
        model = activeModel()
        capture(target, visited = false)
    }

    private fun capture(target: Int, visited: Boolean, fastRefresh: Boolean = false, expanded: Boolean = false) {
        val golden = !(fastRefresh || expanded || repository.anonymous)
        val pollExpanded = true.takeIf { repository.anonymous }
        var writes = 0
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
                    // The independent, animated scrollbar appears only after handoff.
                    CompositionLocalProvider(LocalShowScrollbar provides false) {
                        TopicSwipeHost(motion, state, list, alignment, model::previewForPage, {
                            alignment.selectPage(model, list, it)
                        }, pollManualExpanded = pollExpanded) { active, _ ->
                            TopicPostList(
                                active, list, pollExpanded, emptyList(),
                                userScrollEnabled = true,
                                onQuoteRequested = { writes++ },
                                onToggleMultiQuote = { writes++ },
                                onEdit = { _, _, _ -> writes++ },
                                onPollBlankVoteSubmit = { writes++ },
                            )
                        }
                    }
                    if (repository.anonymous) {
                        TopicBottomActionsHost(
                            state.copy(showPageFabs = false), state.mode as? TopicUiState.Mode.Loaded,
                            rememberBottomActionsVisible(list, motion), emptyList(), {},
                            { _, _ -> writes++ }, { _, _ -> writes++ }, {},
                            held = motion.frozen?.state?.mode as? TopicUiState.Mode.Loaded,
                        )
                    }
                }
            }
        }
        compose.runOnIdle { alignment.onLandingApplied(2) }
        prepareSwipe(target, visited, fastRefresh, expanded)
        val direction = if (target == 3) -1 else 1
        val origin = if (visited) "ram" else "room"
        val name = "src/test/screenshots/swipe_topic_${origin}_$target"
        val root = compose.onRoot()
        root.performTouchInput {
            down(center)
            moveBy(Offset(direction * (width / 2f + 8.dp.toPx()), 0f))
        }
        compose.waitForIdle()
        if (golden) root.captureRoboImage("${name}_half.png")
        root.performTouchInput { moveBy(Offset(direction * width / 2f, 0f)) }
        compose.waitForIdle()
        val cover = root.captureToImage().asAndroidBitmap()
        val imageVisible = (0 until cover.height).any { cover.getPixel(cover.width / 2, it) == TEAL }
        if (!repository.anonymous) assertTrue("The fake image must be painted", imageVisible)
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
        if (expanded) {
            compose.onNodeWithText("(masquer)").assertExists()
        } else if (repository.anonymous) {
            verifyRevalidation(target, cover) { writes }
        } else if (fastRefresh) {
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
            val refreshed = root.captureToImage().asAndroidBitmap()
            assertFalse("The refreshed rows must take over in place", arrival.sameAs(refreshed))
        } else {
            arrival.captureRoboImage("${name}_arrival.png")
        }
    }

    private fun prepareSwipe(target: Int, visited: Boolean, fastRefresh: Boolean, expanded: Boolean) {
        if (!visited && !repository.anonymous) {
            compose.waitUntil(5_000) { requests.isNotEmpty() }
            assertEquals(listOf(AVATAR to CachePolicy.ENABLED), requests.toList())
        }
        if (visited) {
            compose.runOnIdle { model.switchToPage(target) }
            if (expanded) {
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
    }

    private fun verifyRevalidation(target: Int, cover: android.graphics.Bitmap, writes: () -> Int) {
        val root = compose.onRoot()
        compose.mainClock.advanceTimeBy(100)
        val provisional = root.captureToImage().asAndroidBitmap()
        assertTrue("The Room observation must retain the pane", cover.sameAs(provisional))
        compose.onNodeWithContentDescription("Répondre").performClick()
        if (target == 1) {
            tapProjectedAction("Modifier")
            tapProjectedAction("Citer")
        } else if (repository.results == false) {
            compose.onNodeWithText("Voter blanc").performClick()
        }
        assertEquals(0, writes())
        compose.runOnIdle { repository.release.complete(Unit) }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        assertFalse((model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
        val live = root.captureToImage().asAndroidBitmap()
        assertTrue("The authenticated page must retain the pane", cover.sameAs(live))
        compose.onNodeWithContentDescription("Répondre").performClick()
        assertEquals(1, writes())
    }

    private fun tapProjectedAction(label: String) {
        compose.onAllNodesWithText(label, useUnmergedTree = true)[0]
            .assertIsDisplayed()
            .performTouchInput { click() }
    }

    private class Pages : TopicRepository {
        private val rows = (1..3).associateWith { MutableStateFlow<TopicPageEmission?>(null) }
        var refresh = false
        var hold = false
        var anonymous = false
        var moderator = false
        var results: Boolean? = null
        val release = CompletableDeferred<Unit>()

        override fun observeCachedTopicPage(cat: Int, post: Int, page: Int) = rows.getValue(page)

        override suspend fun prefetch(cat: Int, post: Int, page: Int) {
            val live = topic(page)
            val row = if (anonymous) {
                live.copy(
                    canReply = false, subcat = Topic.SUBCAT_UNKNOWN,
                    posts = live.posts.map { it.copy(isOwnPost = false, isEditable = false, avatarUrl = null) },
                    poll = live.poll?.copy(canClose = false, resultsAvailable = false),
                    pollVoteForm = null,
                )
            } else {
                live
            }
            rows.getValue(page).value = TopicPageEmission(row, provisional = true, anonymousCache = anonymous)
        }

        override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
            val row = rows.getValue(page).value
            val cached = row?.topic ?: topic(page)
            emit(TopicPageEmission(cached, provisional = refresh, anonymousCache = row?.anonymousCache == true))
            if (hold && anonymous) {
                release.await()
                emit(TopicPageEmission(topic(page), provisional = false))
            } else if (hold) {
                awaitCancellation()
            } else if (refresh) {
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
                    AVATAR.takeIf { page != 2 }, moderator, false, emptyList(), null,
                )
            }
            if (!anonymous) return fakeTopic(page, 3, posts = posts)
            val own = posts.map {
                it.copy(author = "xaat", profileId = 42, isEditable = true, isOwnPost = true, avatarUrl = AVATAR)
            }
            val choices = listOf(PollVoteChoice("sond1", "reponse", "1", "Jardin"))
            val poll = results?.let {
                Poll("Garden?", listOf(PollOption("Jardin", 1, 100f)), false, 1, it, it, canClose = true)
            }
            val vote = if (results == false) PollVoteForm("token-$page", emptyMap(), choices, false, 1) else null
            return fakeTopic(page, 3, posts = own, poll = poll, pollVoteForm = vote)
        }
    }

    private companion object {
        const val IMAGE = "https://example.invalid/garden.png"
        const val AVATAR = "https://example.invalid/avatar.png"
        val TEAL = 0xFF00897B.toInt()
    }
}

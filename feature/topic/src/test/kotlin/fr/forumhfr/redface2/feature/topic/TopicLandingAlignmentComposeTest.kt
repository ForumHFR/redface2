package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.Topic
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #1300 — lifecycle regression around the real composition-local [TopicListAlignment] gate. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class TopicLandingAlignmentComposeTest {

    private val mainDispatcher = UnconfinedTestDispatcher(TestCoroutineScheduler())
    private val models = mutableListOf<TopicViewModel>()

    @get:Rule
    val compose = createComposeRule(mainDispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private class Reader(val model: TopicViewModel) {
        lateinit var list: LazyListState
        lateinit var motion: TopicSwipeTransition
        val alignment = TopicListAlignment()
        val mounted = mutableStateOf(true)
        val effects = mutableListOf<TopicEffect.PagePosition>()
        var rendered: Int? = null

        fun select(page: Int) = alignment.selectPage(model, list, page)
    }

    private fun mountReader(
        repository: SwipeTopicRepository,
        animated: Boolean = true,
        peek: ((Int) -> TopicPagePreview?)? = null,
    ): Reader {
        val reader = Reader(submitFeedbackTestViewModel(repository).also { models += it })
        compose.setContent {
            if (reader.mounted.value) {
                val model = reader.model
                val state by model.state.collectAsState()
                val list = rememberLazyListState(1, 1200)
                reader.list = list
                reader.motion = rememberTopicSwipeTransition(animated = animated)
                TopicLandingAlignmentEffect(
                    state.landing, state.request.page, state.mode is TopicUiState.Mode.Loaded, reader.alignment,
                )
                LaunchedEffect(model) {
                    model.effects.collect { effect ->
                        if (effect is TopicEffect.PagePosition) {
                            reader.effects += effect
                            launch { reader.alignment.applyPosition(model, list, effect) }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(300.dp).testTag("reader")) {
                    TopicSwipeHost(
                        reader.motion, state, list, reader.alignment, peek ?: model::previewForPage, reader::select,
                    ) { active, _ ->
                        val topic = (active.mode as? TopicUiState.Mode.Loaded)?.topic
                        SideEffect { reader.rendered = topic?.page }
                        if (topic != null) {
                            LazyColumn(state = list) {
                                item { Box(Modifier.height(24.dp)) }
                                items(topic.posts) { Box(Modifier.fillMaxWidth().height(1200.dp)) }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        reader.alignment.onLandingApplied(2)
        return reader
    }

    private fun turn(dx: Float = -400f) {
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            moveBy(Offset(dx, 0f))
            up()
        }
    }

    @Test
    fun `immediate cache cannot scroll the outgoing list and revalidation does not replay the landing`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        assertEquals(listOf(2), repo.visits)
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle {
            assertEquals(listOf(2, 3), repo.visits)
            assertEquals(2, reader.rendered)
            assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Pending)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(3, reader.rendered)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertEquals(3, reader.alignment.alignedPage)
            assertNull(reader.motion.flight)
            repo.terminal.complete(Unit)
        }
        compose.mainClock.advanceTimeBy(120)
        compose.runOnIdle {
            assertEquals(listOf(TopicEffect.ScrollToTop(3)), reader.effects)
            assertNull(reader.motion.flight)
            val previous = requireNotNull(reader.motion.presented?.left)
            assertEquals(TopicScrollAnchor(1, 1200), previous.position)
            assertEquals(3600, previous.geometry?.heights?.get(1))
        }
        turn(400f)
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(2, reader.rendered)
            assertEquals(1, reader.list.firstVisibleItemIndex)
            assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `grace cannot reveal the source as destination and a picker can supersede an arrival`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle {
            val x = reader.motion.offset
            assertTrue(x < 0f)
            reader.motion.commit(3, 4, 0f, reader::select)
            assertEquals(x, reader.motion.offset, 0f)
            assertEquals(listOf(2, 3, 4), repo.visits)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(4, reader.rendered)
            assertEquals(4, reader.alignment.alignedPage)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `a failed load after grace releases the cover and returning restores the exact source`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle {
            assertEquals(2, reader.rendered)
            assertTrue(reader.model.state.value.mode is TopicUiState.Mode.Loaded)
        }
        compose.mainClock.advanceTimeBy(800)
        compose.runOnIdle {
            assertTrue(reader.model.state.value.mode is TopicUiState.Mode.Loading)
            assertNull(reader.rendered)
            assertTrue(reader.motion.flight?.arrived == true)
            repo.first.completeExceptionally(IllegalStateException("offline"))
        }
        compose.mainClock.advanceTimeBy(120)
        compose.runOnIdle {
            val state = reader.model.state.value
            assertTrue(state.mode is TopicUiState.Mode.Error)
            assertNull(reader.motion.flight)
            reader.motion.commit(3, requireNotNull(state.returnPage), 0f, reader::select)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(2, reader.rendered)
            assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `a cancelled drag keeps its captured frame throughout the return spring`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(-170f, 0f))
        }
        val captured = requireNotNull(reader.motion.frozen)
        node.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle {
            assertTrue(reader.motion.offset < 0f)
            assertSame(captured, reader.motion.frozen)
        }
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle {
            assertNull(reader.motion.frozen)
            assertEquals(0f, reader.motion.offset, 0f)
            assertEquals(listOf(2), repo.visits)
        }
    }

    @Test
    fun `a failed preview still allows a page button to interrupt the return without jumping`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val attempted = mutableListOf<Int>()
        val reader = mountReader(repo) { page ->
            attempted += page
            if (page == 3) error("bad snapshot")
            null
        }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(120)
        compose.runOnIdle {
            assertEquals(listOf(1, 3), attempted.sorted())
            assertNull(reader.motion.presented?.right)
            assertEquals(listOf(2), repo.visits)
        }
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            moveBy(Offset(-170f, 0f))
            cancel()
        }
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle {
            val x = reader.motion.offset
            assertTrue(x < 0f)
            reader.motion.commit(2, 3, 0f, reader::select)
            assertEquals(x, reader.motion.offset, 0f)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(listOf(2, 3), repo.visits)
            assertEquals(3, reader.rendered)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `a full width release accepts a correction back to the source with a new landing id`() {
        val repo = SwipeTopicRepository(correctedPage = 2).apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        turn(-1200f)
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(listOf(2, 3), repo.visits)
            assertEquals(2, reader.rendered)
            assertEquals(listOf(TopicEffect.ScrollToAnchor(TopicScrollAnchor(1, 1200), 2)), reader.effects)
            assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `disposal during travel leaves one selection and an unacknowledged landing`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(50)
        compose.runOnIdle { reader.mounted.value = false }
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle {
            assertEquals(listOf(2, 3), repo.visits)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Pending)
            reader.mounted.value = true
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(listOf(TopicEffect.ScrollToTop(3), TopicEffect.ScrollToTop(3)), reader.effects)
            assertEquals(reader.model.state.value.placement(), reader.alignment.placed)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(3, reader.alignment.alignedPage)
            assertEquals(listOf(2, 3), repo.visits)
        }
    }

    @Test
    fun `zero scale labels the threshold and selects immediately without translating`() {
        val reader = mountReader(SwipeTopicRepository(), animated = false)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(-90f, 0f))
        }
        compose.runOnIdle { assertEquals(TopicSwipeHint(3, true, false), reader.motion.hint) }
        node.performTouchInput { moveBy(Offset(-310f, 0f)) }
        compose.runOnIdle {
            assertEquals(TopicSwipeHint(3, true, true), reader.motion.hint)
            assertEquals(0f, reader.motion.offset, 0f)
        }
        node.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(3, reader.model.state.value.request.page)
            assertEquals(0f, reader.motion.offset, 0f)
            assertNull(reader.motion.hint)
        }
    }

    @Test
    fun same_page_missing_post_reopens_persistence() {
        val repository = MissingPostLandingRepository()
        val model = submitFeedbackTestViewModel(repository).also { models += it }
        val resolutions = mutableListOf<TopicEffect>()
        lateinit var listState: LazyListState
        lateinit var alignment: TopicListAlignment
        compose.setContent {
            val state by model.state.collectAsState()
            listState = rememberLazyListState(
                initialFirstVisibleItemIndex = 7,
                initialFirstVisibleItemScrollOffset = 19,
            )
            alignment = remember { TopicListAlignment().apply { onLandingApplied(page = 2) } }
            TopicLandingAlignmentEffect(
                landing = state.landing,
                canonicalPage = state.request.page,
                isLoaded = state.mode is TopicUiState.Mode.Loaded,
                alignment = alignment,
            )
            LaunchedEffect(model) {
                model.effects.collect { effect ->
                    if (effect is TopicEffect.LandingResolvedWithoutScroll &&
                        model.state.value.request.page == effect.page
                    ) {
                        resolutions += effect
                        model.onLandingApplied(effect)
                    }
                }
            }
            LazyColumn(state = listState, modifier = Modifier.height(240.dp)) {
                items((0..20).toList()) {
                    Box(Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
        compose.waitForIdle()
        assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))

        compose.runOnIdle { model.goToPost(targetPage = 2, numreponse = 777) }
        compose.waitForIdle()
        assertFalse(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
        assertTrue(model.state.value.landing is TopicUiState.Landing.Pending)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)

        compose.runOnIdle { repository.reload.complete(Unit) }
        compose.waitForIdle()
        assertEquals(listOf(TopicEffect.LandingResolvedWithoutScroll(page = 2)), resolutions)
        assertTrue(model.state.value.landing is TopicUiState.Landing.Applied)
        assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
        val departure = TopicScrollAnchor(
            index = listState.firstVisibleItemIndex,
            offset = listState.firstVisibleItemScrollOffset,
        ).takeIf { alignment.shouldPersist(canonicalPage = 2, isLoaded = true) }
        assertEquals(TopicScrollAnchor(index = 7, offset = 19), departure)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun `a no-scroll resolution stays persistable after the alignment object is recreated`() {
        val mounted = mutableStateOf(true)
        val landing = mutableStateOf<TopicUiState.Landing>(
            TopicUiState.Landing.Pending(id = 12, page = 2),
        )
        lateinit var listState: LazyListState
        lateinit var alignment: TopicListAlignment

        compose.setContent {
            listState = rememberLazyListState(
                initialFirstVisibleItemIndex = 7,
                initialFirstVisibleItemScrollOffset = 19,
            )
            if (mounted.value) {
                alignment = remember { TopicListAlignment() }
                TopicLandingAlignmentEffect(
                    landing = landing.value,
                    canonicalPage = 2,
                    isLoaded = true,
                    alignment = alignment,
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.height(240.dp),
                ) {
                    items((0..20).toList()) {
                        Box(Modifier.fillMaxWidth().height(48.dp))
                    }
                }
            }
        }
        compose.waitForIdle()
        assertFalse(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))

        // LandingResolvedWithoutScroll performs no LazyListState movement; its acknowledgement
        // alone opens persistence on the coordinates that are already visible.
        compose.runOnIdle {
            landing.value = TopicUiState.Landing.Applied(id = 12, page = 2)
        }
        compose.waitForIdle()
        assertTrue(alignment.shouldPersist(canonicalPage = 2, isLoaded = true))
        val firstAlignment = alignment

        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        compose.runOnIdle { mounted.value = true }
        compose.waitForIdle()

        assertNotSame(firstAlignment, alignment)
        val swipeDeparture = TopicScrollAnchor(
            index = listState.firstVisibleItemIndex,
            offset = listState.firstVisibleItemScrollOffset,
        ).takeIf {
            alignment.shouldPersist(canonicalPage = 2, isLoaded = true)
        }
        assertEquals(TopicScrollAnchor(index = 7, offset = 19), swipeDeparture)
    }
}

private class MissingPostLandingRepository : TopicRepository {
    val reload = CompletableDeferred<Unit>()
    val forceRefreshCalls = mutableListOf<Boolean>()

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
        forceRefreshCalls += forceRefresh
        val cached = fakeTopic(page = page, totalPages = 2)
        if (forceRefresh) {
            emit(TopicPageEmission(cached, provisional = true))
            reload.await()
        }
        emit(TopicPageEmission(cached, provisional = false))
    }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic =
        error("The missing-post landing uses the cache-aside load")

    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        Result.success(emptyList())

    override suspend fun prefetch(cat: Int, post: Int, page: Int) = Unit
}

private class SwipeTopicRepository(private val correctedPage: Int = 3) : TopicRepository {
    val visits = mutableListOf<Int>()
    val first = CompletableDeferred<Unit>()
    val terminal = CompletableDeferred<Unit>()

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
        visits += page
        val posts = List(3) { index ->
            Post(
                page * 10 + index, "Author", Instant.EPOCH, PostContent(emptyList()),
                null, false, false, emptyList(), null,
            )
        }
        val topic = fakeTopic(if (page == 3) correctedPage else page, 4, posts = posts)
        if (page == 3) {
            first.await()
            emit(TopicPageEmission(topic, provisional = true))
            terminal.await()
        }
        emit(TopicPageEmission(topic, provisional = false))
    }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic = error("Unexpected refresh")
    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        error("Unexpected citing post request")

    override suspend fun prefetch(cat: Int, post: Int, page: Int) = Unit
}

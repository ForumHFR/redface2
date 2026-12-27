package fr.forumhfr.redface2.feature.topic

import android.content.Context
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.media.PostImageSaver
import fr.forumhfr.redface2.core.domain.topic.TopicPageEmission
import fr.forumhfr.redface2.core.domain.topic.TopicRepository
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.PollOption
import fr.forumhfr.redface2.core.model.Post
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.Topic
import fr.forumhfr.redface2.core.model.TopicSearchForm
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.post.PostListScaffold
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSystemClock

/** #1300 — lifecycle regression around the real composition-local [TopicListAlignment] gate. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class TopicLandingAlignmentComposeTest {

    // Use the pre-seeded image menu model in the plain Compose test activity.
    @Implements(className = "androidx.hilt.lifecycle.viewmodel.HiltViewModelFactory", isInAndroidSdk = false)
    class ImageMenuFactory private constructor() {
        companion object {
            @JvmStatic
            @Implementation
            @Suppress("UNUSED_PARAMETER")
            fun create(context: Context, delegate: ViewModelProvider.Factory): ViewModelProvider.Factory = delegate
        }
    }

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

    @Test
    fun `returning to a retained list ignores a newer session anchor from another tab`() {
        val topic = fakeTopic(page = 2, totalPages = 4)
        val request = TopicRequest(topic.cat, topic.post, topic.page, scrollTo = null)
        val state = MutableStateFlow(TopicUiState.initial(request).copy(mode = TopicUiState.Mode.Loaded(topic)))
        val visible = mutableStateOf(true)
        var sharedAnchor = TopicScrollAnchor(2, 17)
        lateinit var list: LazyListState
        lateinit var alignment: TopicListAlignment

        compose.setContent {
            val holder = rememberSaveableStateHolder()
            if (visible.value) {
                holder.SaveableStateProvider("reader") {
                    list = rememberLazyListState()
                    alignment = remember { TopicListAlignment() }
                    TopicScrollRestorationEffects(state, list, request, sharedAnchor, alignment) { _, _ -> }
                    LazyColumn(state = list, modifier = Modifier.height(200.dp)) {
                        items(10) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                    }
                }
            }
        }
        compose.runOnIdle {
            assertEquals(2, list.firstVisibleItemIndex)
            visible.value = false
        }
        compose.runOnIdle {
            sharedAnchor = TopicScrollAnchor(5, 0)
            visible.value = true
        }
        compose.runOnIdle {
            assertEquals(2, list.firstVisibleItemIndex)
            assertEquals(17, list.firstVisibleItemScrollOffset)
            assertTrue(alignment.shouldPersist(state.value))
        }
    }

    private class Reader(val model: TopicViewModel) {
        lateinit var list: LazyListState
        lateinit var motion: TopicSwipeTransition
        val alignment = TopicListAlignment()
        val mounted = mutableStateOf(true)
        val effects = mutableListOf<TopicEffect.PagePosition>()
        var rendered: Int? = null
        var zoom: TopicZoomState? = null
        var itemCountAtPostLanding: Int? = null
        val flagFontScale = mutableFloatStateOf(1f)
        val heldFlagState = mutableStateOf<TopicUiState?>(null)
        var markerHeightPx = 0

        fun select(page: Int) = alignment.selectPage(model, list, page)
    }

    private fun mountReader(
        repository: SwipeTopicRepository,
        animated: Boolean = true,
        searchResult: Topic? = null,
        modifier: Modifier = Modifier,
        peek: ((Int) -> TopicPagePreview?)? = null,
    ): Reader {
        val reader = Reader(submitFeedbackTestViewModel(repository, searchResult).also { models += it })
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
                        } else if (effect is TopicEffect.ScrollToPost) {
                            val page = model.state.value.request.page
                            val loaded = reader.alignment.awaitPage(model, page) ?: return@collect
                            reader.itemCountAtPostLanding = list.layoutInfo.totalItemsCount
                            val index = loaded.topic.posts.indexOfFirst { it.numreponse == effect.numreponse }
                            list.scrollToItem(index + 1)
                            model.onLandingApplied(effect)
                        }
                    }
                }
                Box(modifier.fillMaxWidth().height(300.dp).testTag("reader")) {
                    TopicSwipeHost(
                        reader.motion, state, list, reader.alignment, peek ?: model::previewForPage, reader::select,
                    ) { active, zoom ->
                        val topic = (active.mode as? TopicUiState.Mode.Loaded)?.topic
                        SideEffect {
                            reader.rendered = topic?.page
                            reader.zoom = zoom
                        }
                        if (topic != null) {
                            LazyColumn(state = list, modifier = Modifier.testTag("reader-${topic.page}")) {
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

    @Test
    fun `resume separator precedes a long successor and stays out of the neighbour pane`() {
        val successor = Post(
            60, "Successor", Instant.EPOCH,
            PostContent(List(40) { PostBlock.Paragraph(listOf(PostInline.Text("Long unread post"))) }),
            null, false, false, emptyList(), null,
        )
        val page = fakeTopic(2, 3, posts = listOf(successor))
        val active = TopicUiState(
            request = TopicRequest(
                page.cat, page.post, page.page, scrollTo = 55, forceRefresh = true, resumeFlagReading = true,
            ),
            mode = TopicUiState.Mode.Loaded(page),
            availablePages = (1..3).toList(),
            landing = TopicUiState.Landing.Applied(1, page.page),
            entryReadMarker = TopicUiState.EntryReadMarker(page.cat, page.post, page.page, 1, 55, 60),
        )
        val neighbour = TopicPagePreview(TopicUiState.Mode.Loaded(page.copy(page = 3)), TopicScrollAnchor(1, 0))
        val showNeighbour = mutableStateOf(false)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resume = context.getString(R.string.topic_resume_marker)
        val lastRead = context.getString(R.string.topic_last_read_marker)
        compose.setContent {
            RedfaceTheme {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    if (showNeighbour.value) {
                        TopicPreviewPane(neighbour, active)
                    } else {
                        TopicPostList(active, rememberLazyListState(1), null, emptyList())
                    }
                }
            }
        }

        compose.onAllNodesWithText(resume).assertCountEquals(1)
        val marker = compose.onNodeWithText(resume).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val author = compose.onNodeWithText("Successor").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(marker.bottom <= author.top)
        compose.onNodeWithText(lastRead).assertDoesNotExist()

        compose.runOnIdle { showNeighbour.value = true }
        compose.onNodeWithText("Successor").assertIsDisplayed()
        compose.onNodeWithText(resume).assertDoesNotExist()
        compose.onNodeWithText(lastRead).assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an exact cache flag stays covered through placement and reveals the anchor before the network`() {
        val repository = FlagResumeRepository().apply { provisional = exact }
        val allowSnap = CompletableDeferred<Unit>()
        val reader = mountFlagReader(repository, SavedStateHandle(), allowSnap = allowSnap).value

        compose.mainClock.advanceTimeBy(250)
        assertFlagReaderCovered(reader)
        compose.onNodeWithTag("flag-reader").performTouchInput { swipeUp() }
        assertFlagReaderCovered(reader)

        compose.runOnIdle { allowSnap.complete(Unit) }
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertTrue((reader.model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
        }
        assertTrue(flagListPainted())
        compose.onNodeWithText("Last read").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a cache miss stays covered while the flag waits for the network and then for the snap`() {
        assertNetworkFlagLanding(cold = false)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a cold flag stays covered after the network page is placed until the snap`() {
        assertNetworkFlagLanding(cold = true)
    }

    private fun assertNetworkFlagLanding(cold: Boolean) {
        val repository = FlagResumeRepository().apply {
            if (cold) provisional = null
            terminal = TopicPageEmission(exact, provisional = false, fromNetwork = true)
        }
        val allowSnap = CompletableDeferred<Unit>()
        val reader = mountFlagReader(repository, SavedStateHandle(), allowSnap = allowSnap).value

        if (cold) {
            assertFalse(flagListPainted())
        } else {
            assertFlagReaderCovered(reader)
        }
        compose.runOnIdle { repository.network.complete(Unit) }
        assertFlagReaderCovered(reader)

        compose.runOnIdle { allowSnap.complete(Unit) }
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
        }
        assertTrue(flagListPainted())
        compose.onNodeWithText("Last read").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an offline flag cache miss reveals the list in place after the no scroll resolution`() {
        val repository = FlagResumeRepository().apply {
            terminal = TopicPageEmission(cached, provisional = false)
        }
        val reader = mountFlagReader(repository, SavedStateHandle()).value
        assertFlagReaderCovered(reader)

        compose.runOnIdle { repository.network.complete(Unit) }
        compose.runOnIdle {
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertNull(reader.model.state.value.entryReadMarker)
        }
        assertTrue(flagListPainted())
        compose.onNodeWithText("Question").assertIsDisplayed()
    }

    private fun assertFlagReaderCovered(reader: Reader) {
        compose.runOnIdle {
            assertEquals(reader.model.state.value.placement(), reader.alignment.placed)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Pending)
            assertTrue(reader.list.layoutInfo.totalItemsCount > 0)
            assertEquals(0, reader.list.firstVisibleItemIndex)
        }
        assertFalse(flagListPainted())
        compose.onNodeWithText("Question").assertDoesNotExist()
        val hidden = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility), useUnmergedTree = true,
        )
        assertTrue(hidden.fetchSemanticsNode().config.isClearingSemantics)
        val loading = ApplicationProvider.getApplicationContext<Context>().getString(R.string.topic_loading_body)
        compose.onNodeWithText(loading).assertIsDisplayed()
    }

    @Test
    fun `a terminal reader with no deliverable flag effect remains visible`() {
        val request = TopicRequest(13, 84_540, 2, 55, resumeFlagReading = true)
        val pending = TopicUiState.Landing.Pending(1, 2, flagRead = true)
        val loaded = TopicUiState.Mode.Loaded(fakeTopic(2, 3))
        val state = mutableStateOf(
            TopicUiState(request, loaded.copy(provisional = true), listOf(1, 2, 3), landing = pending),
        )
        compose.setContent {
            RedfaceTheme {
                TopicSwipeHost(
                    rememberTopicSwipeTransition(animated = false),
                    state.value,
                    rememberLazyListState(),
                    remember { TopicListAlignment() },
                    peek = { null },
                    select = {},
                ) { _, _ -> Text("Reader") }
            }
        }

        compose.onNodeWithText("Reader").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(mode = loaded) }
        compose.onNodeWithText("Reader").assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(landing = TopicUiState.Landing.Applied(1, 2)) }
        compose.onNodeWithText("Reader").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun flagListPainted(): Boolean =
        compose.onNodeWithTag("flag-reader").captureToImage().asAndroidBitmap().getPixel(1, 1) == Color.Magenta.toArgb()

    @Test
    fun `revalidation transfers the visible deleted anchor to the successor marker`() {
        val repository = FlagResumeRepository().apply {
            provisional = exact
            // An inserted row occupies the old numeric index of the last-read post.
            val inserted = exact.posts.last().copy(numreponse = 50, author = "Before successor")
            terminal = TopicPageEmission(
                cached.copy(posts = listOf(inserted) + cached.posts), provisional = false, fromNetwork = true,
            )
        }
        val reader = mountFlagReader(repository, SavedStateHandle()).value
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            repository.network.complete(Unit)
        }
        assertFlagMarkerAtViewportStart(reader)
    }

    @Test
    fun `revalidation aligns the trailing marker of a long predecessor when the last read post disappears`() {
        val repository = FlagResumeRepository().apply {
            val longPost = cached.posts.single()
            val predecessor = longPost.copy(numreponse = 50)
            val lastRead = longPost.copy(numreponse = 55)
            provisional = cached.copy(posts = listOf(predecessor, lastRead))
            terminal = TopicPageEmission(cached.copy(posts = listOf(predecessor)), false, fromNetwork = true)
        }
        val reader = mountFlagReader(repository, SavedStateHandle()).value
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            assertTrue(reader.markerHeightPx > 0)
            repository.network.complete(Unit)
        }
        compose.runOnIdle {
            assertEquals(50, reader.list.visiblePostKey())
            assertMeasuredFlagMarkerAligned(reader, postId = 50)
        }
        compose.onNodeWithText(resumeMarkerText()).assertIsDisplayed()
    }

    @Test
    fun `revalidation preserves a surviving visible post and its offset after the reader moves on`() {
        val repository = FlagResumeRepository().apply { provisional = exact }
        val reader = mountFlagReader(repository, SavedStateHandle()).value
        compose.runOnIdle {
            reader.model.viewModelScope.launch { reader.list.scrollToItem(2, 60) }
        }
        compose.runOnIdle {
            assertEquals(60, reader.list.visiblePostKey())
            assertEquals(60, reader.list.firstVisibleItemScrollOffset)
            repository.network.complete(Unit)
        }
        compose.runOnIdle {
            assertEquals(60, reader.list.visiblePostKey())
            assertEquals(60, reader.list.firstVisibleItemScrollOffset)
        }
        assertEquals(60, reader.model.state.value.entryReadMarker?.targetId)
    }

    @Test
    fun `network confirmation moving the anchor index stops the cached re pin`() {
        val repository = FlagResumeRepository().apply {
            provisional = exact
            val inserted = exact.posts.last().copy(numreponse = 50)
            terminal = TopicPageEmission(
                exact.copy(posts = listOf(inserted) + exact.posts), provisional = false, fromNetwork = true,
            )
        }
        val reader = mountAppliedFlagWithManualClock(repository)
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            repository.network.complete(Unit)
        }
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle {
            assertEquals(55, reader.list.visiblePostKey())
            assertEquals(2, reader.list.firstVisibleItemIndex)
            assertEquals(0, reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `network confirmation with the same keys keeps the measured marker aligned as the row grows`() {
        val handle = SavedStateHandle()
        val repository = FlagResumeRepository().apply {
            val longLastRead = cached.posts.single().copy(numreponse = 55)
            val page = cached.copy(posts = listOf(longLastRead) + cached.posts)
            provisional = page
            terminal = TopicPageEmission(page.copy(), false, fromNetwork = true)
        }
        val reader = mountAppliedFlagWithManualClock(repository, handle = handle)
        val originalOffset = compose.runOnIdle {
            assertMeasuredFlagMarkerAligned(reader)
            reader.list.firstVisibleItemScrollOffset.also { repository.network.complete(Unit) }
        }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle {
            assertFalse((reader.model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
            // Change the real row's measured height after the cache object has been replaced.
            reader.flagFontScale.floatValue = 1.6f
        }
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle {
            assertTrue(reader.list.firstVisibleItemScrollOffset > originalOffset)
            assertMeasuredFlagMarkerAligned(reader)
        }
        // The re-pin outlives the acknowledgement: the saved position must follow it to its resting place.
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertEquals(reader.list.firstVisibleItemScrollOffset, handle.get<Int>("topic.anchorOffset"))
        }
    }

    @Test
    fun `unread rows arriving during the re pin finish a landing clamped by the cache`() {
        val reader = mountClampedFlag()
        confirmPage()
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle { assertLastReadAtTop(reader) }
    }

    @Test
    fun `unread rows arriving late finish a landing clamped by the cache and save it`() {
        val handle = SavedStateHandle()
        val reader = mountClampedFlag(handle = handle)
        compose.mainClock.advanceTimeBy(3_000)
        confirmPage()
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertLastReadAtTop(reader)
            assertEquals(55, handle.get<Int>("topic.anchorPostId"))
            assertEquals(2, handle.get<Int>("topic.anchorIndex"))
            assertEquals(0, handle.get<Int>("topic.anchorOffset"))
        }
    }

    @Test
    fun `unread rows finish a clamped landing on the last page without a resume marker`() {
        resumeFlagReading = false
        val reader = mountClampedFlag()
        compose.mainClock.advanceTimeBy(3_000)
        confirmPage()
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle { assertLastReadAtTop(reader) }
    }

    @Test
    fun `a scrollbar drag right after the unread rows arrived is kept`() {
        val reader = mountClampedFlag()
        compose.mainClock.advanceTimeBy(3_000)
        confirmPage()
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle {
            assertLastReadAtTop(reader)
            reader.list.requestScrollToItem(3, 40)
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.runOnIdle {
            assertEquals(60, reader.list.visiblePostKey())
            assertEquals(40, reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `unread rows below a long last read post bring its marker to mid screen`() {
        val reader = mountClampedFlag(longLastRead = true)
        compose.mainClock.advanceTimeBy(3_000)
        confirmPage()
        compose.mainClock.advanceTimeBy(160)
        compose.runOnIdle { assertMeasuredFlagMarkerAligned(reader) }
    }

    @Test
    fun `unread rows never move a reader who scrolled after the clamped landing`() {
        val reader = mountClampedFlag()
        compose.mainClock.advanceTimeBy(3_000)
        val moved = compose.runOnIdle {
            reader.list.dispatchRawDelta(-30f)
            reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset
        }
        confirmPage()
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertTrue(reader.list.canScrollForward)
            assertEquals(moved, reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `a scrollbar drag in the frame where the unread rows arrive is kept`() = checkDragDuringRePin(framesBefore = 0)

    @Test
    fun `a scrollbar drag one frame before the unread rows arrive is kept`() = checkDragDuringRePin(framesBefore = 1)

    @Test
    fun `a scrollbar drag well before the unread rows arrive is kept`() = checkDragDuringRePin(framesBefore = 20)

    @Test
    fun `a scrollbar drag to the end in the frame where an unread row arrives is kept`() {
        val repository = FlagResumeRepository().apply {
            val lastPage = exact.copy(totalPages = exact.page)
            provisional = lastPage
            val added = cached.posts.single().copy(numreponse = 65)
            terminal = TopicPageEmission(lastPage.copy(posts = lastPage.posts + added), false, fromNetwork = true)
        }
        val reader = mountAppliedFlagWithManualClock(repository)
        compose.mainClock.advanceTimeBy(160)
        val moved = compose.runOnIdle {
            assertLastReadAtTop(reader)
            reader.list.dispatchRawDelta(100_000f)
            assertFalse(reader.list.canScrollForward)
            repository.network.complete(Unit)
            reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertEquals(moved, reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset)
        }
    }

    private fun checkDragDuringRePin(framesBefore: Int) {
        val reader = mountClampedFlag()
        compose.mainClock.advanceTimeBy(160)
        val moved = compose.runOnIdle {
            reader.list.dispatchRawDelta(-30f)
            reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset
        }
        repeat(framesBefore) { compose.mainClock.advanceTimeByFrame() }
        confirmPage()
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertTrue(reader.list.canScrollForward)
            assertEquals(moved, reader.list.visiblePostKey() to reader.list.firstVisibleItemScrollOffset)
        }
    }

    private var resumeFlagReading = true
    private var confirmFlagPage: () -> Unit = {}

    private fun confirmPage() = compose.runOnIdle { confirmFlagPage() }

    /** Everything was read on the last visit: the cached last page ends with the last-read post. */
    private fun mountClampedFlag(longLastRead: Boolean = false, handle: SavedStateHandle = SavedStateHandle()): Reader {
        val repository = FlagResumeRepository().apply {
            val before = cached.posts.single().copy(numreponse = 50)
            val lastRead = if (longLastRead) before.copy(numreponse = 55) else exact.posts.first()
            val lastPage = cached.copy(totalPages = cached.page)
            provisional = lastPage.copy(posts = listOf(before, lastRead))
            val fresh = lastPage.copy(posts = listOf(before, lastRead) + cached.posts)
            terminal = TopicPageEmission(fresh, provisional = false, fromNetwork = true)
        }
        confirmFlagPage = { repository.network.complete(Unit) }
        val reader = mountAppliedFlagWithManualClock(repository, viewportHeight = 480.dp, handle = handle)
        compose.runOnIdle { assertFalse(reader.list.canScrollForward) }
        return reader
    }

    private fun assertLastReadAtTop(reader: Reader) {
        assertEquals(55, reader.list.visiblePostKey())
        assertEquals(0, reader.list.firstVisibleItemScrollOffset)
    }

    private fun assertMeasuredFlagMarkerAligned(reader: Reader, postId: Int = 55) {
        assertEquals(postId, reader.list.visiblePostKey())
        val row = reader.list.layoutInfo.visibleItemsInfo.single { it.key == postId }
        assertTrue(row.size > reader.list.layoutInfo.viewportEndOffset)
        assertTrue(reader.markerHeightPx > 0)
        val markerTop = row.size - reader.markerHeightPx - reader.list.firstVisibleItemScrollOffset
        assertEquals(reader.list.layoutInfo.viewportEndOffset / 2, markerTop)
    }

    private fun mountAppliedFlagWithManualClock(
        repository: FlagResumeRepository,
        viewportHeight: Dp = 300.dp,
        handle: SavedStateHandle = SavedStateHandle(),
    ): Reader {
        val allowSnap = CompletableDeferred<Unit>()
        val reader = mountFlagReader(
            repository, handle, allowSnap = allowSnap, viewportHeight = viewportHeight,
        ).value
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { allowSnap.complete(Unit) }
        compose.mainClock.advanceTimeUntil(1_000) { reader.model.state.value.landing is TopicUiState.Landing.Applied }
        return reader
    }

    private fun assertFlagMarkerAtViewportStart(reader: Reader) {
        compose.runOnIdle {
            assertEquals(TOPIC_RESUME_MARKER_KEY, reader.list.visiblePostKey())
            assertEquals(0, reader.list.firstVisibleItemScrollOffset)
        }
        compose.onNodeWithText(resumeMarkerText()).assertIsDisplayed()
    }

    @Test
    fun `a user scroll winning the resume snap still acknowledges the landing`() {
        val repository = FlagResumeRepository()
        val drag = CompletableDeferred<Unit>()
        val handle = SavedStateHandle()
        val reader = mountFlagReader(repository, handle, drag).value

        compose.runOnIdle {
            assertTrue(reader.list.isScrollInProgress)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Pending)
            repository.network.complete(Unit)
        }
        compose.runOnIdle {
            assertTrue(reader.list.isScrollInProgress)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertTrue(reader.alignment.shouldPersist(reader.model.state.value))
            assertEquals(0, handle.get<Int>("topic.anchorIndex"))
            drag.complete(Unit)
        }
    }

    @Test
    fun `returning to a long successor keeps the same line after the separator disappears`() {
        val repository = FlagResumeRepository().apply { network.complete(Unit) }
        val reader = mountFlagReader(repository, SavedStateHandle()).value
        val line = "Unread line 10"

        compose.onNodeWithText(resumeMarkerText()).assertIsDisplayed()
        scrollInsideSuccessor(reader)
        val before = compose.onNodeWithText(line).assertIsDisplayed().fetchSemanticsNode().positionInRoot.y

        visitNeighbourAndReturn(reader, repository)
        compose.onNodeWithText(resumeMarkerText()).assertDoesNotExist()
        val after = compose.onNodeWithText(line).assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        assertEquals(before, after, 1f)
    }

    @Test
    fun `process restore keeps the successor when a refresh reintroduces the anchor after a page round trip`() {
        val repository = FlagResumeRepository().apply { network.complete(Unit) }
        val handle = SavedStateHandle()
        val mounted = mountFlagReader(repository, handle)
        val reader = mounted.value

        compose.onNodeWithText(resumeMarkerText()).assertIsDisplayed()
        scrollInsideSuccessor(reader)
        visitNeighbourAndReturn(reader, repository)
        compose.onNodeWithText(resumeMarkerText()).assertDoesNotExist()

        var offset = 0
        compose.runOnIdle {
            assertEquals(1, reader.list.firstVisibleItemIndex)
            assertEquals(60, reader.list.visiblePostKey())
            offset = reader.list.firstVisibleItemScrollOffset
            assertTrue(offset > 0)
            reader.model.send(TopicIntent.Refresh)
        }
        compose.runOnIdle {
            // LazyColumn keeps the keyed row in place even on the broken revision.
            assertEquals(2, reader.list.firstVisibleItemIndex)
            assertEquals(60, reader.list.visiblePostKey())
            assertEquals(offset, reader.list.firstVisibleItemScrollOffset)
            val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
            reader.model.viewModelScope.cancel()
            mounted.value = newFlagReader(repository, restored)
        }
        compose.runOnIdle {
            assertEquals(listOf(2, 3, 2, 2), repository.visits)
            assertEquals(60, mounted.value.list.visiblePostKey())
            assertEquals(offset, mounted.value.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `process restore places the successor only after the network rows are measured`() {
        val repository = FlagResumeRepository().apply {
            val post = cached.posts.single()
            provisional = cached.copy(posts = listOf(47, 50, 55).map { post.copy(numreponse = it) })
            val fresh = cached.copy(posts = listOf(50, 60, 65).map { post.copy(numreponse = it) })
            terminal = TopicPageEmission(fresh, provisional = false, fromNetwork = true)
        }
        val handle = SavedStateHandle(
            mapOf(
                "topic.currentPage" to 2,
                "topic.scrollToConsumed" to true,
                "topic.anchorIndex" to 3,
                "topic.anchorOffset" to 120,
                "topic.anchorPostId" to 55,
            ),
        )
        val reader = mountFlagReader(repository, handle).value

        compose.runOnIdle {
            val cached = reader.model.state.value
            assertEquals(cached.placement(), reader.alignment.placed)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            // Hold the measured cache while the ViewModel publishes and delivers the network landing.
            reader.heldFlagState.value = cached
            repository.network.complete(Unit)
        }
        compose.runOnIdle {
            val successor = TopicScrollAnchor(index = 2, offset = 0, postId = 60)
            assertEquals(listOf(TopicEffect.ScrollToAnchor(successor, page = 2)), reader.effects)
            val landing = reader.model.state.value.landing as? TopicUiState.Landing.Pending
            assertEquals(true, landing?.flagEffectReady)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertEquals(55, handle.get<Int>("topic.anchorPostId"))
            reader.heldFlagState.value = null
        }
        compose.runOnIdle {
            assertEquals(60, reader.list.visiblePostKey())
            assertEquals(0, reader.list.firstVisibleItemScrollOffset)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(60, handle.get<Int>("topic.anchorPostId"))
        }
    }

    private fun LazyListState.visiblePostKey() =
        layoutInfo.visibleItemsInfo.first { it.index == firstVisibleItemIndex }.key

    private fun resumeMarkerText(): String =
        ApplicationProvider.getApplicationContext<Context>().getString(R.string.topic_resume_marker)

    private fun scrollInsideSuccessor(reader: Reader) {
        compose.runOnIdle {
            reader.model.viewModelScope.launch { reader.list.scrollBy(390f) }
        }
        compose.runOnIdle { assertEquals(60, reader.list.visiblePostKey()) }
    }

    private fun visitNeighbourAndReturn(reader: Reader, repository: FlagResumeRepository) {
        compose.runOnIdle { reader.select(3) }
        compose.runOnIdle {
            assertEquals(3, reader.rendered)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            reader.select(2)
        }
        compose.runOnIdle {
            assertEquals(2, reader.rendered)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertEquals(listOf(2, 3, 2), repository.visits)
        }
    }

    private fun newFlagReader(repository: FlagResumeRepository, handle: SavedStateHandle): Reader {
        val topic = repository.cached
        val request = TopicRequest(
            topic.cat, topic.post, topic.page,
            scrollTo = 55, forceRefresh = true, resumeFlagReading = resumeFlagReading,
        )
        val model = submitFeedbackTestViewModel(repository, request = request, savedStateHandle = handle)
        models += model
        return Reader(model)
    }

    private fun mountFlagReader(
        repository: FlagResumeRepository,
        handle: SavedStateHandle,
        drag: CompletableDeferred<Unit>? = null,
        allowSnap: CompletableDeferred<Unit>? = null,
        viewportHeight: Dp = 300.dp,
    ): MutableState<Reader> {
        val mounted = mutableStateOf(newFlagReader(repository, handle))
        compose.setContent {
            val reader = mounted.value
            key(reader.model) {
                RedfaceTheme { FlagReaderContent(reader, drag, allowSnap, viewportHeight) }
            }
        }
        compose.waitForIdle()
        return mounted
    }

    @Composable
    private fun FlagReaderContent(
        reader: Reader,
        drag: CompletableDeferred<Unit>?,
        allowSnap: CompletableDeferred<Unit>?,
        viewportHeight: Dp,
    ) {
        val model = reader.model
        val state by model.state.collectAsState()
        val list = rememberLazyListState()
        reader.list = list
        val motion = rememberTopicSwipeTransition(animated = false)
        TopicLandingAlignmentEffect(
            state.landing, state.request.page, state.mode is TopicUiState.Mode.Loaded, reader.alignment,
        )
        LaunchedEffect(model) {
            model.effects.collectLatest { effect ->
                when (effect) {
                    is TopicEffect.ScrollToPost -> {
                        val page = model.state.value.request.page
                        if (allowSnap != null) {
                            reader.alignment.awaitPage(model, page) ?: return@collectLatest
                            allowSnap.await()
                        }
                        reader.alignment.applyPostLanding(model, list, page, effect) { reader.markerHeightPx }
                    }
                    is TopicEffect.PagePosition -> {
                        reader.effects += effect
                        reader.alignment.applyPosition(model, list, effect)
                    }
                    is TopicEffect.LandingResolvedWithoutScroll -> {
                        reader.alignment.awaitPage(model, effect.page) ?: return@collectLatest
                        reader.alignment.acknowledge(model, list, effect, effect.page)
                    }
                    else -> Unit
                }
            }
        }
        LaunchedEffect(model) { reader.alignment.reportReadingPosition(model, list) }
        LaunchedEffect(list, drag) {
            if (drag != null) {
                list.scroll(MutatePriority.UserInput) {
                    scrollBy(19f)
                    drag.await()
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(viewportHeight).testTag("flag-reader")) {
            val shown = reader.heldFlagState.value ?: state
            TopicSwipeHost(motion, shown, list, reader.alignment, model::previewForPage, reader::select) { active, _ ->
                val loaded = active.mode as? TopicUiState.Mode.Loaded
                SideEffect { reader.rendered = loaded?.topic?.page }
                when (active.mode) {
                    is TopicUiState.Mode.Loaded -> {
                        val density = Density(LocalDensity.current.density, reader.flagFontScale.floatValue)
                        CompositionLocalProvider(LocalDensity provides density) {
                            TopicPostList(
                                active, list, pollManualExpanded = false, multiQuoteSelection = emptyList(),
                                userScrollEnabled = true,
                                listModifier = Modifier.drawWithContent {
                                    drawContent()
                                    // A pixel probe inside the real list, including while its rows are covered.
                                    drawRect(Color.Magenta, size = Size(4f, 4f))
                                },
                                onLastReadMarkerMeasured = { reader.markerHeightPx = it },
                            )
                        }
                    }
                    TopicUiState.Mode.Loading -> TopicLoadingSkeleton()
                    else -> Unit
                }
            }
        }
    }

    private fun turn(dx: Float = -400f) {
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            moveBy(Offset(dx, 0f))
            up()
        }
    }

    @Test
    fun `composition budget for one warm swipe`() = checkCompositions(Catch.NONE)

    @Test
    fun `composition budget when catching and advancing`() = checkCompositions(Catch.ADVANCE)

    @Test
    fun `composition budget when cancelling a catch`() = checkCompositions(Catch.CANCEL)

    @Test
    fun `composition budget for a third gesture over two previews`() = checkCompositions(Catch.THIRD)

    @Test
    fun `composition budget for a reverse catch and cancellation`() = checkCompositions(Catch.REVERSE)

    @Test
    fun `composition budget for a short catch and reverse fling`() = checkCompositions(Catch.FLING)

    @Test
    fun `composition budget for a reverse catch and commit back to the reader`() = checkCompositions(Catch.BACK)

    @Test
    fun `composition budget when catching a reverse fling`() = checkCompositions(Catch.RECATCH)

    @Test
    fun `composition budget when catching a direct landing before reveal`() = checkCompositions(Catch.DIRECT)

    @Test
    fun `composition budget when catching a reverse fling superseded by the picker`() = checkCompositions(Catch.PICKER)

    @Test
    fun `composition budget when cancelling a catch during the landing fade`() = checkCompositions(Catch.FADE)

    @Test
    fun `composition budget at full width before selection is collected`() = checkCompositions(Catch.FULL)

    @Test
    fun `composition budget at zero scale before selection is collected`() = checkCompositions(Catch.REDUCED)

    @Test
    fun `composition budget for a reverse catch over a cold skeleton`() = checkCompositions(Catch.COLD)

    private enum class Catch {
        NONE, ADVANCE, CANCEL, THIRD, REVERSE, BACK, FLING, RECATCH, DIRECT, PICKER, FADE, FULL, REDUCED, COLD,
    }

    // Count executions of the real composable body, including remounts at a different call site.
    @OptIn(InternalComposeTracingApi::class)
    private fun countCompositions(name: String, block: (() -> Int) -> Unit) {
        var count = 0
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventEnd() = Unit
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (info.contains(".$name (") ||
                    (name == "TopicPreviewPane" && info.contains(".TopicLoadingSkeleton ("))
                ) count++
            }
        })
        try {
            block { count }
        } finally {
            Composer.setTracer(null)
        }
    }

    private fun checkCompositions(scenario: Catch) {
        val reduced = scenario == Catch.REDUCED
        val late = reduced || scenario == Catch.FULL
        val lists = mutableListOf<Int>()
        val list = LazyListState()
        val alignment = TopicListAlignment()
        val pages = (1..5).associateWith { page ->
            val post = Post(
                page, "Author", Instant.EPOCH, PostContent(emptyList()), null, false, false, emptyList(), null,
            )
            val mode = TopicUiState.Mode.Loaded(fakeTopic(page, 5, posts = listOf(post)))
            TopicPagePreview(mode, TopicScrollAnchor(0, 0))
        }
        fun loaded(page: Int) = TopicUiState(
            TopicRequest(13, 84_540, page, null), pages.getValue(page).loaded, (1..5).toList(),
        )
        val state = mutableStateOf(loaded(2))
        val previewsByPage = if (scenario == Catch.FADE || scenario == Catch.COLD) pages - 3 else pages
        val select = { page: Int ->
            val next = loaded(page)
            state.value = if (scenario == Catch.COLD) {
                next.copy(mode = TopicUiState.Mode.Loading, returnPage = 2)
            } else {
                next
            }
        }
        lateinit var motion: TopicSwipeTransition
        compose.setContent {
            motion = rememberTopicSwipeTransition(animated = !reduced)
            RedfaceTheme {
                TopicSwipeHost(motion, state.value, list, alignment, previewsByPage::get, select) { active, _ ->
                    DisposableEffect(active.request.page) {
                        lists += active.request.page
                        onDispose {}
                    }
                    TopicPostList(active, list, null, emptyList(), userScrollEnabled = true)
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val phases = mutableListOf<Pair<Int, List<Int>>>()
        countCompositions("TopicPreviewPane") { previews ->
            fun sample() {
                compose.waitForIdle()
                phases += previews() to lists.toList()
            }
            compose.runOnIdle {
                motion.capturePage(2)
                motion.follow(-400f, 3)
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(32)
            compose.runOnIdle { motion.commit(2, 3, 0f, select) }
            captureDuringSelection(scenario, motion, ::sample)
            if (scenario in listOf(Catch.ADVANCE, Catch.CANCEL, Catch.THIRD)) {
                compose.runOnIdle { motion.follow(-700f, 4) }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(80)
                sample()
                compose.runOnIdle {
                    if (scenario == Catch.CANCEL) motion.cancelDrag() else motion.commit(3, 4, 0f, select)
                }
            }
            if (late) {
                // UP wins the race against the collector by exactly one composition.
                var pending: Int? = null
                compose.runOnIdle { motion.commit(3, 4, 0f) { pending = it } }
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
                sample()
                compose.runOnIdle { select(requireNotNull(pending)) }
            } else if (scenario in listOf(Catch.BACK, Catch.FLING, Catch.RECATCH, Catch.DIRECT, Catch.PICKER)) {
                checkReturn(scenario, motion, select, ::sample)
            } else if (scenario in listOf(Catch.REVERSE, Catch.FADE, Catch.COLD)) {
                compose.runOnIdle {
                    // In the cold case the first rows arrive only after the second capture.
                    if (scenario == Catch.COLD) state.value = loaded(3)
                    motion.cancelDrag()
                }
            }
            if (scenario == Catch.THIRD) {
                compose.mainClock.advanceTimeBy(64)
                compose.runOnIdle {
                    motion.capturePage(4)
                    motion.follow(-1f, 5)
                    assertTrue(motion.offset > 0f)
                }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(80)
                sample()
                compose.runOnIdle { motion.cancelDrag() }
            }
            compose.mainClock.advanceTimeBy(1200)
            sample()
        }
        assertEquals(scenario.target(), state.value.request.page)
        assertFalse(motion.locked)
        assertEquals(scenario.expectedCompositions(), phases)
    }

    private fun checkReturn(
        scenario: Catch,
        motion: TopicSwipeTransition,
        select: (Int) -> Unit,
        sample: () -> Unit,
    ) {
        val velocity = if (scenario == Catch.BACK) 0f else 1500f
        compose.runOnIdle { motion.commit(3, 2, velocity, select) }
        if (scenario == Catch.FLING) return
        if (scenario == Catch.DIRECT) {
            advanceToLanding(motion)
            sample()
        } else {
            compose.mainClock.advanceTimeBy(64)
            assertTrue(motion.offset > 0f && motion.offset < motion.width)
            sample()
            if (scenario == Catch.BACK) return
            if (scenario == Catch.PICKER) {
                compose.runOnIdle { motion.commit(2, 4, 0f, select) }
                compose.mainClock.advanceTimeBy(32)
                sample()
            }
        }
        compose.runOnIdle {
            motion.capturePage(scenario.target())
            // At rest isolate the centre. Any further drag would expose a new neighbour.
            if (scenario != Catch.DIRECT) {
                motion.follow(-1f, scenario.target() + 1)
                assertTrue(motion.offset < 0f)
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        sample()
        compose.runOnIdle { motion.cancelDrag() }
    }

    private fun captureDuringSelection(scenario: Catch, motion: TopicSwipeTransition, sample: () -> Unit) {
        if (scenario == Catch.REDUCED) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            assertTrue(motion.locked)
        }
        if (scenario == Catch.FADE) {
            repeat(60) { if (motion.alpha == 1f) compose.mainClock.advanceTimeByFrame() }
            assertTrue(motion.alpha in 0.01f..0.99f)
        } else if (scenario != Catch.REDUCED) {
            compose.mainClock.advanceTimeBy(64)
        }
        sample()
        if (scenario != Catch.NONE) {
            compose.runOnIdle {
                motion.capturePage(3)
                val dx = when (scenario) {
                    Catch.REVERSE, Catch.COLD -> 100f
                    Catch.BACK -> motion.width * 0.25f
                    Catch.FLING, Catch.RECATCH, Catch.DIRECT, Catch.PICKER -> -80f
                    Catch.FULL, Catch.REDUCED -> -2f * motion.width
                    else -> -1f
                }
                motion.follow(dx, if (dx > 0) 2 else 4)
                if (scenario !in listOf(Catch.FULL, Catch.REDUCED, Catch.FADE)) {
                    assertTrue(motion.offset > 0f)
                }
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(80)
            sample()
        }
    }

    private fun Catch.target() = when (this) {
        Catch.BACK, Catch.FLING, Catch.RECATCH, Catch.DIRECT -> 2
        Catch.ADVANCE, Catch.THIRD, Catch.FULL, Catch.REDUCED, Catch.PICKER -> 4
        else -> 3
    }

    private fun Catch.expectedCompositions(): List<Pair<Int, List<Int>>> {
        val source = listOf(2)
        val landed = source + target()
        return when (this) {
            Catch.NONE -> listOf(1 to source, 1 to landed)
            Catch.ADVANCE, Catch.CANCEL -> listOf(1 to source, 1 to source, 2 to source, 2 to landed)
            Catch.THIRD -> listOf(1 to source, 1 to source, 2 to source, 2 to source, 2 to landed)
            Catch.REVERSE, Catch.COLD -> listOf(1 to source, 1 to source, 1 to landed)
            Catch.BACK -> List(4) { 1 to source }
            Catch.RECATCH, Catch.DIRECT -> List(5) { 1 to source }
            Catch.PICKER -> List(4) { 1 to source } + listOf(2 to source, 2 to landed)
            Catch.FLING -> listOf(1 to source, 1 to source, 1 to source)
            Catch.FADE -> listOf(1 to landed, 2 to landed, 2 to landed)
            Catch.FULL -> listOf(1 to source, 2 to source, 2 to source, 2 to landed)
            Catch.REDUCED -> {
                val first = source + 3
                listOf(1 to first, 1 to first, 2 to first, 2 to first + 4)
            }
        }
    }

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `the topic screen restores posting rights after login only when current again`() {
        val auth = FakeAuthRepository(AuthState.Anonymous)
        val refreshed = fakeTopic(2, 4)
        val model = submitFeedbackTestViewModel(
            SwipeTopicRepository(source = refreshed.copy(canReply = false)).apply { refresh = refreshed },
            authRepository = auth,
        ).also { models += it }
        val current = mutableStateOf(false)
        val request = model.state.value.request
        compose.setContent {
            SeedImageMenu()
            RedfaceTheme {
                TopicScreen(
                    request = request,
                    onReply = { _, _, _ -> }, onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> },
                    onBack = {}, isCurrentRoute = { current.value }, viewModel = model,
                )
            }
        }
        compose.runOnIdle { auth.emit(AuthState.Authenticated("reader")) }
        compose.runOnIdle {
            assertTrue(model.state.value.needsRevalidation)
            current.value = true
        }
        compose.runOnIdle {
            assertEquals(refreshed, (model.state.value.mode as TopicUiState.Mode.Loaded).topic)
            assertFalse(model.state.value.needsRevalidation)
        }
    }

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 5 dp and 50 ms`() = replayPinch(5, 50)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 12 dp and 100 ms`() = replayPinch(12, 100)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 30 dp and 150 ms`() = replayPinch(30, 150)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 0 dp and 0 ms`() = replayPinch(0, 0)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 0 dp and 50 ms`() = replayPinch(0, 50)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after 0 dp and 120 ms`() = replayPinch(0, 120)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after a rightward drag exposes the previous page`() = replayPinch(30, 150, reverse = true)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `pinch after a captured drag with both fingers on the same pane`() = replayPinch(30, 150, inset = 50)

    @Test
    @Config(shadows = [ImageMenuFactory::class])
    fun `the outgoing reader skips both selection and unrelated updates during travel`() {
        val pages = mutableListOf<Int>()
        val state = mountTopicContent(pages)
        val node = compose.onRoot()
        countCompositions("TopicLoadedContent") { count ->
            node.performTouchInput {
                val step = width * -0.1f
                down(center - Offset(3 * step, 0f))
                repeat(6) { moveBy(Offset(step, 0f), delayMillis = 16) }
            }
            compose.mainClock.advanceTimeBy(48)
            node.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(64)
            compose.runOnIdle { state.value = state.value.copy(showPageFabs = !state.value.showPageFabs) }
            compose.mainClock.advanceTimeBy(64)
            compose.runOnIdle {
                assertEquals(listOf(3), pages)
                assertEquals(0, count())
            }
            compose.mainClock.advanceTimeBy(1200)
            compose.runOnIdle { assertEquals(1, count()) }
        }
    }

    @Composable
    private fun SeedImageMenu() {
        viewModel {
            PostImageActionsViewModel(object : PostImageSaver {
                override suspend fun save(url: String) = error("Unexpected image action")
            })
        }
    }

    private fun mountTopicContent(pages: MutableList<Int>): MutableState<TopicUiState> {
        val topic = fakeTopic(page = 2, totalPages = 4)
        fun loaded(page: Int) = TopicUiState(
            TopicRequest(topic.cat, topic.post, page, null),
            TopicUiState.Mode.Loaded(topic.copy(page = page)),
            (1..4).toList(),
        )
        val state = mutableStateOf(loaded(2))
        compose.setContent {
            SeedImageMenu()
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                TopicContent(
                    state.value, rememberLazyListState(), onIntent = {}, onBack = {}, onReply = { _, _, _ -> },
                    onEdit = { _, _, _ -> }, onEditFirstPost = { _, _, _ -> },
                    onOpenPage = {
                        pages += it
                        state.value = loaded(it)
                    },
                    onCitingPostClick = {},
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        return state
    }

    private fun replayPinch(drift: Int, delay: Long, reverse: Boolean = false, inset: Int = 2) {
        val pages = mutableListOf<Int>()
        mountTopicContent(pages)
        val node = compose.onRoot()
        val side = if (reverse) -1 else 1
        node.performTouchInput {
            down(0, center + Offset(side * 70.dp.toPx(), 0f))
            if (drift > 0) {
                moveBy(0, Offset(-side * drift.dp.toPx(), 0f), delayMillis = delay)
            } else if (delay > 0) {
                advanceEventTime(delay)
            }
        }
        // Allow real layout and hit testing. The second finger can land in the exposed neighbour.
        if (drift > 0) compose.mainClock.advanceTimeBy(32)
        node.performTouchInput {
            down(1, Offset(if (reverse) inset.dp.toPx() else width - inset.dp.toPx(), center.y))
            repeat(5) { moveBy(0, Offset(-side * 20.dp.toPx(), 0f)) }
            up(1)
            up(0)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue(pages.isEmpty())
        compose.onNodeWithContentDescription("Revenir au zoom normal").assertIsDisplayed()
    }

    private fun swipePane(back: Boolean = false) {
        compose.onNodeWithTag("reader").performTouchInput {
            val step = width * if (back) 0.1f else -0.1f
            down(center - Offset(3 * step, 0f))
            repeat(6) { moveBy(Offset(step, 0f), delayMillis = 16) }
            up()
        }
    }

    @Test
    fun `second swipe forward after 150 ms`() = replayPair(150, back = false)

    @Test
    fun `second swipe back after 150 ms`() = replayPair(150, back = true)

    @Test
    fun `second swipe forward after 300 ms`() = replayPair(300, back = false)

    @Test
    fun `second swipe back after 300 ms`() = replayPair(300, back = true)

    @Test
    fun `second swipe forward after 500 ms`() = replayPair(500, back = false)

    @Test
    fun `second swipe back after 500 ms`() = replayPair(500, back = true)

    private fun replayPair(interval: Long, back: Boolean) {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(interval, ignoreFrameDuration = true)
        swipePane(back)
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            val target = if (back) 2 else 4
            assertEquals(listOf(2, 3, target), repo.visits)
            assertEquals(target, reader.rendered)
            assertEquals(target, reader.alignment.alignedPage)
            assertNull(reader.motion.flight)
            if (back) assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `a reverse fling lands on the original reader at its exact reading position`() =
        checkReaderReturn(Catch.FLING)

    @Test
    fun `a reverse catch committed by distance keeps the exact reading position`() =
        checkReaderReturn(Catch.BACK)

    @Test
    fun `cancelling a catch during the reverse fling keeps the exact reading position`() =
        checkReaderReturn(Catch.RECATCH)

    @Test
    fun `catching the direct landing before reveal keeps the exact reading position`() =
        checkReaderReturn(Catch.DIRECT)

    private fun checkReaderReturn(scenario: Catch) {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        val index = reader.list.firstVisibleItemIndex
        val offset = reader.list.firstVisibleItemScrollOffset
        assertTrue(offset > 0)
        if (scenario == Catch.BACK) {
            compose.mainClock.autoAdvance = false
            swipePane()
            compose.mainClock.advanceTimeBy(64)
            turn(dx = 320f)
            assertEquals(2, reader.motion.flight?.target)
        } else {
            flingBack(reader)
        }
        if (scenario == Catch.RECATCH || scenario == Catch.DIRECT) {
            if (scenario == Catch.DIRECT) {
                advanceToLanding(reader.motion)
            } else {
                compose.mainClock.advanceTimeBy(64)
                assertTrue(reader.motion.flight?.arrived == false)
            }
            countCompositions("TopicPreviewPane") { previews ->
                compose.runOnIdle { reader.motion.capturePage(2) }
                compose.mainClock.advanceTimeBy(80)
                compose.onNodeWithTag("reader-2", useUnmergedTree = true).assertIsDisplayed()
                assertEquals(0, previews())
            }
            assertEquals(index, reader.list.firstVisibleItemIndex)
            assertEquals(offset, reader.list.firstVisibleItemScrollOffset)
            compose.runOnIdle { reader.motion.cancelDrag() }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertAtRest(reader)
            assertEquals(listOf(2, 3, 2), repo.visits)
            assertEquals(2, reader.rendered)
            assertEquals(2, reader.alignment.alignedPage)
            assertEquals(index, reader.list.firstVisibleItemIndex)
            assertEquals(offset, reader.list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun `a catch during a reverse fling superseded by the picker shows the chosen page`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        flingBack(reader)
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle { reader.motion.commit(2, 4, 0f, reader::select) }
        compose.mainClock.advanceTimeBy(32)
        assertTrue(reader.motion.flight?.arrived == false)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(-12.dp.toPx(), 0f), delayMillis = 1)
        }
        compose.mainClock.advanceTimeBy(80)
        assertEquals(4, reader.motion.caught?.landing?.target)
        compose.onNodeWithText("Page 4", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("reader-2", useUnmergedTree = true).assertDoesNotExist()
        node.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertAtRest(reader)
            assertEquals(listOf(2, 3, 2, 4), repo.visits)
            assertEquals(4, reader.rendered)
            assertEquals(4, reader.alignment.alignedPage)
        }
    }

    @Test
    fun `a picker superseding a reverse fling keeps the reader strip until arrival`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        flingBack(reader)
        compose.mainClock.advanceTimeBy(112)
        compose.runOnIdle {
            val motion = reader.motion
            val x = motion.offset
            assertTrue(x > 0f && x < motion.width)
            motion.commit(2, 4, 0f, reader::select)
            assertEquals(x, motion.offset, 0f)
            assertNull(requireNotNull(motion.departure { error("Expected the reader") }).preview)
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertAtRest(reader)
            assertEquals(listOf(2, 3, 2, 4), repo.visits)
            assertEquals(4, reader.rendered)
        }
    }

    private fun flingBack(reader: Reader) {
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            moveBy(Offset(-50.dp.toPx(), 0f), delayMillis = 1)
            // End 30 dp left of DOWN but throw right at 625 dp/s over the last 100 ms.
            moveBy(Offset(-10.dp.toPx(), 0f), delayMillis = 110)
            moveBy(Offset(30.dp.toPx(), 0f), delayMillis = 48)
            up()
        }
        compose.runOnIdle {
            assertEquals(2, reader.motion.flight?.target)
            assertTrue(reader.motion.offset > 0f)
        }
    }

    @Test
    fun `the cache landing between two moves keeps the same neighbour under the finger`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(150)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(-400f, 0f))
        }
        compose.mainClock.advanceTimeByFrame()
        val x = reader.motion.offset
        assertTrue(x < 0f)
        compose.runOnIdle { repo.first.complete(Unit) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(x, reader.motion.offset, 0.1f)
        node.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3, 4), repo.visits)
        assertEquals(4, reader.rendered)
    }

    @Test
    fun `cancelling a catch keeps the incoming x and completes the first landing once`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(64)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput { down(center) }
        val incoming = reader.motion.width + reader.motion.offset
        assertTrue(incoming > 0f)
        // Capture within the same animation frame as the measurement.
        node.performTouchInput { moveBy(Offset(-12.dp.toPx(), 0f), delayMillis = 1) }
        // The 8 dp slop belongs only to the new gesture.
        val distance = with(compose.density) { 4.dp.toPx() }
        assertEquals(incoming - distance, reader.motion.offset, 0.1f)
        node.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3), repo.visits)
        assertEquals(listOf(TopicEffect.ScrollToTop(3)), reader.effects)
        assertEquals(3, reader.alignment.alignedPage)
        assertAtRest(reader)
    }

    private fun assertAtRest(reader: Reader) {
        assertFalse(reader.motion.locked)
        assertNull(reader.motion.flight)
        assertNull(reader.motion.caught)
        assertNull(reader.motion.frozen)
        assertEquals(0f, reader.motion.offset, 0f)
    }

    @Test
    fun `second swipe can cross slop after the first page was uncovered`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(250)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        assertNull(reader.motion.flight)
        node.performTouchInput {
            moveBy(Offset(-400f, 0f))
            up()
        }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3, 4), repo.visits)
        assertEquals(4, reader.rendered)
    }

    @Test
    fun `the first translucent frame already includes all vertical travel before alignment`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(900)
        assertTrue(reader.motion.flight?.arrived == true)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center + Offset(0f, 300f))
            repeat(6) { moveBy(Offset(0f, -100f)) }
        }
        compose.runOnIdle { repo.first.complete(Unit) }
        advanceToFade(reader)
        // The first post follows a 24 dp header. Only the 8 dp touch slop is discarded.
        val expected = 600 - with(compose.density) { 32.dp.roundToPx() }
        assertEquals(1, reader.list.firstVisibleItemIndex)
        assertEquals(expected, reader.list.firstVisibleItemScrollOffset)
        node.performTouchInput { moveBy(Offset(0f, -50f)) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(expected + 50, reader.list.firstVisibleItemScrollOffset)
        node.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(800)
        assertAtRest(reader)
        assertEquals(expected + 50, reader.list.firstVisibleItemScrollOffset)
        assertFalse(reader.list.isScrollInProgress)
    }

    private fun advanceToLanding(motion: TopicSwipeTransition) {
        repeat(60) { if (motion.flight?.arrived == false) compose.mainClock.advanceTimeByFrame() }
        assertTrue(motion.flight?.arrived == true)
    }

    private fun advanceToFade(reader: Reader) {
        repeat(30) {
            compose.mainClock.advanceTimeByFrame()
            if (reader.motion.alpha < 1f) {
                assertTrue(reader.motion.alpha > 0f)
                return
            }
        }
        error("The skeleton did not start fading")
    }

    @Test
    fun `catch during a fade restores an opaque cover through the return spring`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle { repo.first.complete(Unit) }
        advanceToFade(reader)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(-160f, 0f), delayMillis = 1)
        }
        assertTrue(reader.motion.caught != null)
        node.performTouchInput { cancel() }
        repeat(50) {
            if (reader.motion.caught != null) compose.mainClock.advanceTimeByFrame()
        }
        assertTrue(reader.motion.flight?.arrived == true)
        assertEquals(1f, reader.motion.alpha, 0f)
        compose.mainClock.advanceTimeBy(600)
        assertAtRest(reader)
        assertEquals(listOf(2, 3), repo.visits)
    }

    @Test
    fun `a finger held through reveal shares scroll and release with the nested parent`() {
        var received = 0f
        var velocity = 0f
        val parent = object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                received += available.y
                return available / 2f
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                velocity = available.y
                return available
            }
        }
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo, modifier = Modifier.nestedScroll(parent))
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            moveBy(Offset(0f, -100f))
        }
        compose.mainClock.advanceTimeBy(900)
        assertAtRest(reader)
        node.performTouchInput {
            repeat(4) { moveBy(Offset(0f, -60f), delayMillis = 16) }
            up()
        }
        compose.mainClock.advanceTimeBy(500)
        val distance = 340 - with(compose.density) { 8.dp.roundToPx() }
        assertEquals(-distance.toFloat(), received, 0.1f)
        assertTrue(velocity < 0f)
        assertEquals(1, reader.list.firstVisibleItemIndex)
        val header = with(compose.density) { 24.dp.roundToPx() }
        assertEquals(distance / 2 - header, reader.list.firstVisibleItemScrollOffset)
        assertFalse(reader.list.isScrollInProgress)
    }

    @Test
    fun `a stationary release still lets the nested app bar settle`() = checkCoveredRelease(cancel = true)

    @Test
    fun `a late reveal keeps the distance but drops stale velocity`() = checkCoveredRelease(cancel = false)

    private fun checkCoveredRelease(cancel: Boolean) {
        val pre = mutableListOf<Float>()
        val post = mutableListOf<Float>()
        val parent = object : NestedScrollConnection {
            override suspend fun onPreFling(available: Velocity): Velocity {
                pre += available.y
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                post += consumed.y + available.y
                return Velocity.Zero
            }
        }
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo, modifier = Modifier.nestedScroll(parent))
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -60f), delayMillis = 16) }
            if (cancel) cancel() else up()
        }
        if (!cancel) ShadowSystemClock.advanceBy(Duration.ofMillis(350))
        compose.runOnIdle { repo.first.complete(Unit) }
        compose.mainClock.advanceTimeBy(600)
        assertAtRest(reader)
        assertEquals(300 - with(compose.density) { 32.dp.roundToPx() }, reader.list.firstVisibleItemScrollOffset)
        assertEquals(1, pre.size)
        assertEquals(1, post.size)
        assertEquals(0f, pre.single(), 0f)
        assertEquals(0f, post.single(), 0f)
        assertFalse(reader.list.isScrollInProgress)
    }

    @Test
    fun `a vertical fling on a cold cover continues past the released distance after reveal`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithTag("reader").performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -60f), delayMillis = 16) }
            up()
        }
        compose.runOnIdle { repo.first.complete(Unit) }
        advanceToFade(reader)
        val drag = 300 - with(compose.density) { 32.dp.roundToPx() }
        compose.mainClock.advanceTimeBy(250)
        assertAtRest(reader)
        assertTrue("fling must continue after the cover is gone", reader.list.isScrollInProgress)
        assertTrue(reader.list.firstVisibleItemScrollOffset > drag)
        compose.mainClock.advanceTimeBy(2000)
        assertFalse(reader.list.isScrollInProgress)
        assertAtRest(reader)
    }

    @Test
    fun `pinch on the retry screen leaves the return swipe available`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle { repo.first.completeExceptionally(IllegalStateException("offline")) }
        compose.mainClock.advanceTimeBy(200)
        assertTrue(reader.model.state.value.mode is TopicUiState.Mode.Error)
        pinchReader()
        assertFalse(requireNotNull(reader.zoom).zoomed)
        swipePane(back = true)
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3, 2), repo.visits)
        assertAtRest(reader)
    }

    @Test
    fun `a pinch starting on the incoming cover never zooms the hidden list`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        assertTrue(reader.motion.flight != null)
        pinchReader()
        compose.mainClock.advanceTimeBy(1200)
        assertAtRest(reader)
        assertFalse(requireNotNull(reader.zoom).zoomed)
        pinchReader()
        assertTrue(requireNotNull(reader.zoom).zoomed)
    }

    private fun pinchReader() {
        compose.onNodeWithTag("reader").performTouchInput {
            down(0, center - Offset(0f, 100f))
            down(1, center + Offset(0f, 100f))
            updatePointerTo(0, center - Offset(0f, 200f))
            updatePointerTo(1, center + Offset(0f, 200f))
            move()
            up(0)
            up(1)
        }
    }

    @Test
    fun `pinch during spring return scales around the point on the moving list`() {
        val reader = mountReader(SwipeTopicRepository())
        compose.mainClock.autoAdvance = false
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(0, center + Offset(120f, -100f))
            moveBy(0, Offset(-120f, 0f))
            down(1, center + Offset(0f, 100f))
        }
        compose.mainClock.advanceTimeBy(32)
        val offset = reader.motion.offset
        assertTrue(offset < -20f)
        node.performTouchInput {
            updatePointerTo(0, center - Offset(0f, 200f))
            updatePointerTo(1, center + Offset(0f, 200f))
            move(delayMillis = 1)
        }
        val zoom = requireNotNull(reader.zoom)
        assertEquals(2f, zoom.scale.floatValue, 0.001f)
        assertEquals(offset - reader.motion.width / 2f, zoom.panX.floatValue, 0.5f)
        node.performTouchInput {
            up(0)
            up(1)
        }
        compose.mainClock.advanceTimeBy(800)
        assertAtRest(reader)
    }

    @Test
    fun `a tap leaves travel alone and a vertical drag scrolls the landing list`() {
        val repo = SwipeTopicRepository().apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(80)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput {
            down(center)
            up()
        }
        assertTrue(reader.motion.flight?.arrived == false)
        node.performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, -80f)) }
            up()
        }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3), repo.visits)
        assertEquals(3, reader.rendered)
        assertTrue(reader.list.canScrollBackward)
    }

    @Test
    fun `a stale cache is uncovered before the network answers and revalidation does not replay the landing`() {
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
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            // The network has not answered. The cached page is readable, placed and uncovered.
            val loaded = reader.model.state.value.mode as TopicUiState.Mode.Loaded
            assertTrue(loaded.provisional)
            assertEquals(3, reader.rendered)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertEquals(3, reader.alignment.alignedPage)
            assertNull(reader.motion.flight)
            repo.terminal.complete(Unit)
        }
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle {
            assertFalse((reader.model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
            assertEquals(0, reader.list.firstVisibleItemIndex)
            assertEquals(3, reader.alignment.alignedPage)
            assertEquals(listOf(TopicEffect.ScrollToTop(3)), reader.effects)
            assertNull(reader.motion.flight)
            val previous = requireNotNull(reader.model.previewForPage(2))
            assertEquals(TopicScrollAnchor(1, 1200), previous.position)
            assertEquals(previous, reader.motion.presented?.left)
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
    fun `a post jump while covered places the new rows and releases the pane`() =
        checkSupersedingPostJump(covered = true)

    @Test
    fun `a post jump during travel owns the first covered layout`() =
        checkSupersedingPostJump(covered = false)

    private fun checkSupersedingPostJump(covered: Boolean) {
        val repo = SwipeTopicRepository(appendPost = true)
        // A neighbour captured before the GET, missing the cited post.
        val preview = TopicPagePreview(TopicUiState.Mode.Loaded(fakeTopic(3, 4)), TopicScrollAnchor(0, 0))
        val reader = mountReader(repo, peek = { page -> preview.takeIf { it.page == page } })
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(if (covered) 900 else 64)
        compose.runOnIdle {
            assertEquals(covered, reader.motion.flight?.arrived)
            assertSame(preview, reader.motion.frozen?.right)
            reader.model.goToPost(3, 39)
            repo.first.complete(Unit)
            repo.terminal.complete(Unit)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(5, reader.itemCountAtPostLanding)
            assertEquals(4, reader.list.firstVisibleItemIndex)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `a cited post appended by the GET waits for the network list to be measured`() {
        val repo = SwipeTopicRepository(appendPost = true).apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.runOnIdle { reader.model.goToPost(3, 39) }
        compose.runOnIdle {
            assertEquals(4, reader.list.layoutInfo.totalItemsCount)
            assertNull(reader.itemCountAtPostLanding)
            repo.terminal.complete(Unit)
        }
        compose.runOnIdle {
            assertEquals(5, reader.itemCountAtPostLanding)
            assertEquals(4, reader.list.firstVisibleItemIndex)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
        }
    }

    @Test
    fun `a late HFR correction after the cache was uncovered lands again on the effective page`() {
        val repo = SwipeTopicRepository(correctedPage = 2).apply { first.complete(Unit) }
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertEquals(3, reader.rendered)
            assertEquals(3, reader.alignment.alignedPage)
            assertNull(reader.motion.flight)
            repo.terminal.complete(Unit)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Pending)
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals(2, reader.rendered)
            assertEquals(2, reader.alignment.alignedPage)
            assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
            assertTrue(reader.model.state.value.landing is TopicUiState.Landing.Applied)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    fun `a jump return to a stale RAM page lands at once and never overrides a later scroll`() {
        val repo = SwipeTopicRepository(staleRevisit = true).apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
        val reader = mountReader(repo)
        val departure = TopicScrollAnchor(1, 600)
        compose.runOnIdle { reader.model.goToPost(3, 31, departure) }
        compose.runOnIdle {
            assertEquals(3, reader.rendered)
            assertEquals(2, reader.list.firstVisibleItemIndex)
            assertTrue(reader.model.returnFromJump())
        }
        compose.runOnIdle {
            // Page 2 comes from RAM, its stale Room row is on screen and the GET is still out.
            val state = reader.model.state.value
            assertEquals(listOf(2, 3, 2), repo.visits)
            assertTrue((state.mode as TopicUiState.Mode.Loaded).provisional)
            assertEquals(2, reader.rendered)
            assertEquals(1, reader.list.firstVisibleItemIndex)
            assertEquals(600, reader.list.firstVisibleItemScrollOffset)
            assertTrue(state.landing is TopicUiState.Landing.Applied)
            // The reader moves on before the network answers.
            runBlocking { reader.list.scrollToItem(3, 40) }
        }
        compose.runOnIdle { repo.revisit.complete(Unit) }
        compose.runOnIdle {
            assertFalse((reader.model.state.value.mode as TopicUiState.Mode.Loaded).provisional)
            assertEquals(3, reader.list.firstVisibleItemIndex)
            assertEquals(40, reader.list.firstVisibleItemScrollOffset)
            assertEquals(listOf(TopicEffect.ScrollToAnchor(departure, 2)), reader.effects)
        }
    }

    @Test
    fun `a RAM page without departure measurements still enters the swipe frame`() {
        val repo = SwipeTopicRepository(warm = true).apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
        val reader = mountReader(repo)
        compose.runOnIdle { reader.model.switchToPage(3) }
        val anchor = TopicScrollAnchor(1, 60)
        compose.runOnIdle { reader.model.switchToPage(2, anchor) }
        compose.mainClock.advanceTimeBy(120)
        compose.runOnIdle {
            val neighbour = requireNotNull(reader.motion.presented?.right)
            assertEquals(anchor, neighbour.position)
            assertEquals(listOf(2, 3, 2), repo.visits)
        }
    }

    @Test
    fun `a picker takeover keeps the warm pane visible during the remaining travel`() {
        val repo = SwipeTopicRepository(warm = true).apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
        val reader = mountReader(repo)
        compose.runOnIdle { reader.select(3) }
        compose.runOnIdle { runBlocking { reader.list.scrollToItem(1, 60) } }
        compose.runOnIdle { reader.select(2) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(120)
        assertEquals(TopicScrollAnchor(1, 60), reader.motion.presented?.right?.position)
        turn()
        compose.mainClock.advanceTimeBy(64)
        val pane = compose.onNodeWithText("Warm preview", useUnmergedTree = true)
        pane.assertIsDisplayed()
        compose.runOnIdle {
            val x = reader.motion.offset
            reader.motion.commit(3, 4, 0f, reader::select)
            assertEquals(x, reader.motion.offset, 0f)
        }
        compose.mainClock.advanceTimeBy(48)
        assertFalse(requireNotNull(reader.motion.flight).arrived)
        pane.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(4, reader.rendered)
            assertNull(reader.motion.flight)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a long quoted post keeps its real viewport without a skeleton`() {
        val paragraph = PostBlock.Paragraph(listOf(PostInline.Text("A short quoted reply")))
        val content = PostContent(
            listOf(PostBlock.Paragraph(listOf(PostInline.Text("Short excerpt")))) +
                List(16) { PostBlock.Quote("Quoted", it + 1, 1, PostContent(listOf(paragraph))) },
        )
        val list = measurePageAndPreview(content, poll = null, anchor = TopicScrollAnchor(1, 1200))
        assertEquals(1, list.firstVisibleItemIndex)
        assertEquals(1200, list.firstVisibleItemScrollOffset)
        assertTrue(list.layoutInfo.visibleItemsInfo.first { it.index == 1 }.size > 1200)
        compose.onNodeWithText("Page 2").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a collapsed poll is rendered in both panes`() {
        val poll = Poll("Question", List(3) { PollOption("Option $it", 1, 33f) }, false, 3, true)
        val list = measurePageAndPreview(PostContent(emptyList()), poll, TopicScrollAnchor(0, 0), revealed = false)
        assertEquals(0, list.firstVisibleItemIndex)
        assertEquals(0, list.firstVisibleItemScrollOffset)
        compose.onAllNodesWithText("Question").assertCountEquals(2)
        compose.onNodeWithText("Page 2").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an expanded poll changes the bottom clamp on a short page`() {
        val options = List(3) { PollOption("Option $it", 1, 33f) }
        val poll = Poll("Question", options, false, 3, true)
        val list = measurePageAndPreview(PostContent(emptyList()), poll, TopicScrollAnchor(1, 0))
        assertEquals(0, list.firstVisibleItemIndex)
        assertTrue(list.firstVisibleItemScrollOffset > 0)
        assertTrue(list.layoutInfo.visibleItemsInfo.any { it.index == 2 })
        compose.onNodeWithText("Page 2").assertDoesNotExist()
    }

    /** Capture the clamped anchor, then mount the same cards in a second list. */
    private fun measurePageAndPreview(
        content: PostContent,
        poll: Poll?,
        anchor: TopicScrollAnchor,
        revealed: Boolean = true,
    ): LazyListState {
        val post = Post(21, "Author", Instant.EPOCH, content, null, false, false, emptyList(), null)
        val topic = fakeTopic(2, 4, posts = listOf(post), poll = poll)
        val repo = SwipeTopicRepository(source = topic)
        val model = submitFeedbackTestViewModel(repo).also { models += it }
        val list = LazyListState(anchor.index, anchor.offset)
        val preview = mutableStateOf<TopicPagePreview?>(null)
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxWidth().height(360.dp)) {
                    PostListScaffold(
                        listState = list,
                        contentPadding = topicListContentPadding(false),
                        verticalArrangement = topicListArrangement(false),
                        showScrollbar = false,
                    ) {
                        item { poll?.let { TopicPollCard(it, revealed = revealed, onExpansionChanged = {}) } }
                        item { TopicPostCard(post, citedCount = 0, onQuote = null, onEdit = null) }
                        item { PageBoundaryCard(2, {}) }
                    }
                    val state by model.state.collectAsState()
                    preview.value?.let { TopicPreviewPane(it, state, pollManualExpanded = revealed) }
                }
            }
        }
        compose.runOnIdle {
            val alignment = TopicListAlignment()
            alignment.displayed = model.state.value
            alignment.onLandingApplied(2)
            alignment.selectPage(model, list, 4)
            val candidate = requireNotNull(model.previewForPage(2))
            assertEquals(list.firstVisibleItemIndex, candidate.position.index)
            assertEquals(list.firstVisibleItemScrollOffset, candidate.position.offset)
            preview.value = candidate
        }
        compose.waitForIdle()
        return list
    }

    @Test
    fun `search results on another pager uncover the reader after a cold swipe`() {
        val form = TopicSearchForm("token", 84_540, 13, firstnum = 21)
        val post = Post(21, "Author", Instant.EPOCH, PostContent(emptyList()), null, false, false, emptyList(), null)
        val source = fakeTopic(2, 4, posts = listOf(post), searchForm = form)
        val repo = SwipeTopicRepository(source = source)
        val reader = mountReader(repo, searchResult = source.copy(page = 1, totalPages = 1))
        compose.runOnIdle {
            reader.model.send(TopicIntent.OpenSearch)
            reader.model.send(TopicIntent.SearchWordChanged("query"))
        }
        compose.mainClock.autoAdvance = false
        turn()
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle {
            assertEquals(2, reader.model.state.value.returnPage)
            reader.model.send(TopicIntent.SubmitSearch)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertEquals(1, reader.rendered)
            assertEquals(TopicSearchStatus.Done, reader.model.state.value.search.status)
            assertNull(reader.motion.flight)
            assertNull(reader.model.state.value.returnPage)
        }
    }

    @Test
    fun `selection resets the same zoom before the outgoing reader moves`() {
        val reader = mountReader(SwipeTopicRepository())
        compose.mainClock.autoAdvance = false
        val zoom = compose.runOnIdle {
            val initial = requireNotNull(reader.zoom)
            initial.scale.floatValue = 2f
            initial.panX.floatValue = -50f
            reader.motion.commit(2, 3, 0f, reader::select)
            assertFalse(initial.zoomed)
            assertEquals(0f, initial.panX.floatValue, 0f)
            initial
        }
        compose.mainClock.advanceTimeBy(64)
        assertEquals(2, reader.rendered)
        assertSame(zoom, reader.zoom)
    }

    @Test
    fun `zoom survives a refresh on the same topic page`() {
        val repo = SwipeTopicRepository().apply { refresh = fakeTopic(2, 4, title = "Updated") }
        val reader = mountReader(repo)
        val zoom = compose.runOnIdle { requireNotNull(reader.zoom).apply { scale.floatValue = 2f } }
        compose.runOnIdle { reader.model.send(TopicIntent.Refresh) }
        compose.runOnIdle {
            val mode = reader.model.state.value.mode as TopicUiState.Mode.Loaded
            assertEquals("Updated", mode.topic.title)
            assertSame(zoom, reader.zoom)
            assertTrue(zoom.zoomed)
        }
    }

    @Test
    fun `a swipe from a search occurrence steps from the displayed page`() {
        val (reader, repo) = mountSearchOccurrence()
        turn()
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertEquals(listOf(2, 4), repo.visits)
            assertEquals(4, reader.model.state.value.request.page)
            assertEquals(4, reader.rendered)
            assertAtRest(reader)
        }
    }

    @Test
    fun `a rejected step towards the canonical page cannot become the next swipe source`() {
        val (reader, repo) = mountSearchOccurrence()
        swipePane(back = true)
        compose.mainClock.advanceTimeBy(64)
        swipePane()
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 4), repo.visits)
        assertEquals(4, reader.rendered)
        assertAtRest(reader)
    }

    @Test
    fun `an accepted search step can immediately reverse onto the normal page`() {
        val (reader, repo) = mountSearchOccurrence()
        repo.first.complete(Unit)
        swipePane()
        compose.mainClock.advanceTimeBy(64)
        swipePane(back = true)
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 4, 3), repo.visits)
        assertFalse((reader.model.state.value.mode as TopicUiState.Mode.Loaded).fromSearch)
        assertEquals(3, reader.rendered)
        assertAtRest(reader)
    }

    private fun mountSearchOccurrence(): Pair<Reader, SwipeTopicRepository> {
        val form = TopicSearchForm("token", 84_540, 13, firstnum = 21)
        val post = Post(21, "Author", Instant.EPOCH, PostContent(emptyList()), null, false, false, emptyList(), null)
        val source = fakeTopic(2, 4, posts = listOf(post), searchForm = form)
        val occurrence = fakeTopic(
            3, 4, posts = listOf(post.copy(numreponse = 31)), searchForm = form.copy(currentNum = 31),
        )
        val repo = SwipeTopicRepository(source = source)
        val reader = mountReader(repo, searchResult = occurrence)
        val sourceZoom = compose.runOnIdle { requireNotNull(reader.zoom).apply { scale.floatValue = 2f } }
        compose.runOnIdle {
            reader.model.send(TopicIntent.OpenSearch)
            reader.model.send(TopicIntent.SearchWordChanged("query"))
            reader.model.send(TopicIntent.SearchOnlyMatchesChanged(false))
            reader.model.send(TopicIntent.SubmitSearch)
        }
        compose.runOnIdle {
            val state = reader.model.state.value
            assertTrue((state.mode as TopicUiState.Mode.Loaded).fromSearch)
            assertEquals(2, state.request.page)
            assertEquals(3, reader.rendered)
            // The occurrence is another page: a zoom held on the source must not carry over.
            assertSame(sourceZoom, reader.zoom)
            assertFalse(sourceZoom.zoomed)
        }
        compose.mainClock.autoAdvance = false
        return reader to repo
    }

    @Test
    fun `a page command aimed at the displayed search page opens the normal page`() {
        val form = TopicSearchForm("token", 84_540, 13, firstnum = 21)
        val post = Post(21, "Author", Instant.EPOCH, PostContent(emptyList()), null, false, false, emptyList(), null)
        val source = fakeTopic(2, 4, posts = listOf(post), searchForm = form)
        val repo = SwipeTopicRepository(source = source).apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
        // Filtered results are served as their own page 3 while the canonical page stays 2.
        val reader = mountReader(repo, searchResult = source.copy(page = 3))
        compose.runOnIdle {
            reader.model.send(TopicIntent.OpenSearch)
            reader.model.send(TopicIntent.SearchWordChanged("query"))
            reader.model.send(TopicIntent.SubmitSearch)
        }
        compose.runOnIdle {
            val state = reader.model.state.value
            assertTrue((state.mode as TopicUiState.Mode.Loaded).fromSearch)
            assertEquals(3, state.pagerPage)
            // What a long press on a page button or the picker sends through TopicContent.
            reader.motion.commit(state.pagerPage, 3, 0f, reader::select)
        }
        compose.runOnIdle {
            val state = reader.model.state.value
            assertEquals(listOf(2, 3), repo.visits)
            assertEquals(3, state.request.page)
            assertFalse((state.mode as TopicUiState.Mode.Loaded).fromSearch)
            assertNull(reader.motion.flight)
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
    fun `second swipe can cross slop after a cold failure releases the cover`() {
        val repo = SwipeTopicRepository()
        val reader = mountReader(repo)
        compose.mainClock.autoAdvance = false
        swipePane()
        compose.mainClock.advanceTimeBy(800)
        val node = compose.onNodeWithTag("reader")
        node.performTouchInput { down(center) }
        compose.runOnIdle { repo.first.completeExceptionally(IllegalStateException("offline")) }
        compose.mainClock.advanceTimeBy(120)
        assertNull(reader.motion.flight)
        node.performTouchInput {
            moveBy(Offset(400f, 0f))
            up()
        }
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(listOf(2, 3, 2), repo.visits)
        assertEquals(2, reader.alignment.alignedPage)
        assertEquals(1200, reader.list.firstVisibleItemScrollOffset)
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
            assertAtRest(reader)
            assertEquals(listOf(2), repo.visits)
        }
    }

    @Test
    fun `a failed preview still allows a page button to interrupt the return without jumping`() {
        val repo = SwipeTopicRepository().apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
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
        val repo = SwipeTopicRepository(correctedPage = 2, cachedPage = 2).apply {
            first.complete(Unit)
            terminal.complete(Unit)
        }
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
            repo.terminal.complete(Unit)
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

private class FlagResumeRepository : TopicRepository {
    val network = CompletableDeferred<Unit>()
    val visits = mutableListOf<Int>()
    private val successor = Post(
        60, "Successor", Instant.EPOCH,
        PostContent(List(45) { PostBlock.Paragraph(listOf(PostInline.Text("Unread line $it"))) }),
        null, false, false, emptyList(), null,
    )
    val cached = fakeTopic(
        2, 3, posts = listOf(successor),
        poll = Poll("Question", listOf(PollOption("Option", 1, 100f)), false, 1, true),
    )
    val exact = cached.copy(posts = listOf(
        successor.copy(numreponse = 55, author = "Last read", content = PostContent(emptyList())),
        successor,
    ))
    var provisional: Topic? = cached
    var terminal = TopicPageEmission(cached, provisional = false, fromNetwork = true)
    private var current = cached

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
        visits += page
        if (page == cached.page) {
            if (forceRefresh) {
                provisional?.let { emit(TopicPageEmission(it, provisional = true)) }
                network.await()
                current = terminal.topic
                emit(terminal)
            } else {
                emit(TopicPageEmission(current, provisional = false, fromNetwork = true))
            }
        } else {
            emit(TopicPageEmission(fakeTopic(page, 3, posts = listOf(successor.copy(numreponse = 80))), false))
        }
    }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic {
        check(page == cached.page)
        current = cached.copy(posts = listOf(successor.copy(numreponse = 55), successor))
        return current
    }

    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        error("Unexpected citing post request")

    override suspend fun prefetch(cat: Int, post: Int, page: Int) = Unit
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

private class SwipeTopicRepository(
    private val correctedPage: Int = 3,
    private val cachedPage: Int = 3,
    private val appendPost: Boolean = false,
    private val source: Topic? = null,
    private val warm: Boolean = false,
    private val staleRevisit: Boolean = false,
) : TopicRepository {
    var refresh: Topic? = null
    val visits = mutableListOf<Int>()
    val first = CompletableDeferred<Unit>()
    val terminal = CompletableDeferred<Unit>()
    val revisit = CompletableDeferred<Unit>()

    override fun observeTopicPage(cat: Int, post: Int, page: Int, forceRefresh: Boolean) = flow {
        visits += page
        val posts = List(3) { index ->
            Post(
                page * 10 + index, "Author", Instant.EPOCH, PostContent(emptyList()),
                null, false, false, emptyList(), null,
            )
        }
        val topic = when {
            source?.page == page -> source
            warm && page == 3 -> {
                val content = PostContent(List(8) { PostBlock.Fixed("Warm body") })
                fakeTopic(page, 4, posts = listOf(posts.first().copy(author = "Warm preview", content = content)))
            }
            else -> fakeTopic(page, 4, posts = posts)
        }
        if (page == 3) {
            first.await()
            emit(TopicPageEmission(topic.copy(page = cachedPage), provisional = true))
            terminal.await()
            val fresh = if (appendPost) posts + posts.first().copy(numreponse = 39) else topic.posts
            emit(TopicPageEmission(topic.copy(page = correctedPage, posts = fresh), provisional = false))
        } else {
            if (staleRevisit && visits.count { it == page } > 1) {
                // The Room row is past its TTL: cache first, then a slow GET.
                emit(TopicPageEmission(topic, provisional = true))
                revisit.await()
            }
            emit(TopicPageEmission(topic, provisional = false))
        }
    }

    override suspend fun refreshTopicPage(cat: Int, post: Int, page: Int): Topic = refresh ?: error("No refresh")
    override suspend fun getCitingPosts(cat: Int, post: Int, numreponse: Int): Result<List<Post>> =
        error("Unexpected citing post request")

    override suspend fun prefetch(cat: Int, post: Int, page: Int) = Unit
}

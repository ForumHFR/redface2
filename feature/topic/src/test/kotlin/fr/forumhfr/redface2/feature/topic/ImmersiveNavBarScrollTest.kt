package fr.forumhfr.redface2.feature.topic

import android.view.View
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.shouldRevealNavBar
import fr.forumhfr.redface2.core.ui.post.PostListScaffold
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #1412 — the end of a topic page while `:app` hides and reveals the system navigation bar.
 *
 * The real [PostListScaffold] sits above the real navigation-bar inset, dispatched to the host view the way
 * Android does. The bar is moved by hand ([land]) because it follows the reported facts late: the
 * emulator traces show a requested hide landing 0.3 to 1.8 s later, in one step, often after the
 * reader has already reached the end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class ImmersiveNavBarScrollTest {

    @get:Rule
    val compose = createComposeRule()

    private data class Facts(val atBottom: Boolean, val scrollingUp: Boolean)

    private val listState = LazyListState()
    private val reported = mutableListOf<Facts>()
    private var postCount by mutableIntStateOf(POSTS)
    private val heights = mutableStateMapOf<Int, Dp>()
    private var topBar by mutableStateOf(0.dp)
    private var bottomPadding: () -> Dp = { Dp.Unspecified }
    private lateinit var hostView: View

    @Test
    fun `scroll-up mode - a late hide lands at the end without moving the posts`() =
        lateHideAtTheEnd(ImmersiveNavBarReveal.ON_SCROLL_UP)

    @Test
    fun `bottom mode - a late hide lands at the end without moving the posts`() =
        lateHideAtTheEnd(ImmersiveNavBarReveal.AT_BOTTOM)

    private fun lateHideAtTheEnd(mode: ImmersiveNavBarReveal) {
        mount(active = true)
        toTheEnd()
        land(BAR_PX)
        // Away from the end, then back to it before the hide requested on the way has landed.
        scrollBy(-FAR_PX)
        scrollBy(1f)
        assertFalse("the bar was not asked to hide", reveals(mode))
        toTheEnd()
        assertTrue("the bar was not asked back", reveals(mode))
        val resting = lastPostTop()
        val reports = reported.size

        land(0)
        assertEquals("the posts moved when the bar hid", resting, lastPostTop())
        land(BAR_PX)
        assertEquals("the posts moved when the bar came back", resting, lastPostTop())

        assertEquals("the bar's own move was read as a scroll", reports, reported.size)
    }

    @Test
    fun `an animated bar leaves the end of the page still at every step`() {
        mount(active = true)
        land(BAR_PX)
        toTheEnd()
        val resting = lastPostTop()
        val reports = reported.size

        listOf(BAR_PX, 100, 43, 25, 0, 14, 131, BAR_PX).forEach { height ->
            land(height)
            assertEquals("the posts moved with a $height px bar", resting, lastPostTop())
        }

        assertEquals(reports, reported.size)
    }

    @Test
    fun `a finger still pulling while the bar moves does not shake the end`() {
        mount(active = true)
        land(BAR_PX)
        toTheEnd()
        val resting = lastPostTop()
        val reports = reported.size

        listOf(0, 14, 70, 131, BAR_PX).forEach { height ->
            scrollBy(-REST_PX)
            // The pull remeasures the list on its own, before its parents have seen the new bar.
            compose.runOnIdle {
                ViewCompat.dispatchApplyWindowInsets(hostView, insets(height))
                runBlocking { listState.scrollBy(PULL_PX) }
            }
            compose.waitForIdle()
            assertEquals("the posts moved with a $height px bar", resting, lastPostTop())
        }

        assertTrue(reported.drop(reports).all { it.atBottom })
    }

    @Test
    fun `the end is left only past the height of the bar`() {
        mount(active = true)
        toTheEnd()
        land(BAR_PX)

        scrollBy(-BAR_PX.toFloat())
        assertEquals(Facts(atBottom = true, scrollingUp = true), reported.last())
        scrollBy(BAR_PX / 2f)
        assertEquals(Facts(atBottom = true, scrollingUp = false), reported.last())

        scrollBy(-BAR_PX.toFloat())
        assertEquals(Facts(atBottom = false, scrollingUp = true), reported.last())
        scrollBy(1f)
        assertEquals(Facts(atBottom = false, scrollingUp = false), reported.last())
    }

    @Test
    fun `a last post that shrinks at the end is not a scroll up`() {
        mount(active = true)
        toTheEnd()
        val reports = reported.size

        compose.runOnIdle { heights[POSTS - 1] = POST_HEIGHT / 2 }
        compose.waitForIdle()

        assertEquals(reports, reported.size)
        assertEquals(Facts(atBottom = true, scrollingUp = false), reported.last())
    }

    @Test
    fun `posts that grow at the end, up to hiding the last item, do not leave it`() {
        heights[POSTS - 1] = CLOSING_CARD
        mount(active = true)
        land(BAR_PX)
        toTheEnd()
        val reports = reported.size

        compose.runOnIdle { heights[POSTS - 2] = POST_HEIGHT + 160.dp }
        compose.waitForIdle()

        val laidOut = compose.runOnIdle { listState.layoutInfo.visibleItemsInfo.map { it.index } }
        assertFalse("the last item is still laid out", POSTS - 1 in laidOut)
        assertEquals(reports, reported.size)
        assertEquals(Facts(atBottom = true, scrollingUp = false), reported.last())
    }

    @Test
    fun `reading on after a post unfolds leaves the end`() {
        mount(active = true)
        land(BAR_PX)
        toTheEnd()
        // A small move up keeps the bar, then a long spoiler opens below the reader.
        scrollBy(-REST_PX)
        assertTrue(reported.last().atBottom)
        compose.runOnIdle { heights[POSTS - 1] = POST_HEIGHT * 6 }
        compose.waitForIdle()
        assertTrue(reported.last().atBottom)

        scrollBy(PULL_PX)

        assertEquals(Facts(atBottom = false, scrollingUp = false), reported.last())
    }

    @Test
    fun `a post that grows in the top padding is not a scroll`() {
        mount(active = true)
        compose.runOnIdle { runBlocking { listState.scrollToItem(ANCHOR) } }
        compose.waitForIdle()
        val reports = reported.size

        // Still showing above the anchor, it moves by its own growth; the anchor does not.
        listOf(1.1f, 1f).forEach { factor ->
            compose.runOnIdle { heights[ANCHOR - 1] = POST_HEIGHT * factor }
            compose.waitForIdle()
        }

        assertEquals(ANCHOR, compose.runOnIdle { listState.firstVisibleItemIndex })
        assertEquals(reports, reported.size)
    }

    @Test
    fun `a jump or new posts leave the end`() {
        mount(active = true)
        toTheEnd()
        compose.runOnIdle { runBlocking { listState.scrollToItem(0) } }
        compose.waitForIdle()
        assertFalse(reported.last().atBottom)

        toTheEnd()
        compose.runOnIdle { postCount = 3 * POSTS }
        compose.waitForIdle()
        assertEquals(Facts(atBottom = false, scrollingUp = false), reported.last())
        compose.runOnIdle { runBlocking { listState.scrollToItem(2 * POSTS) } }
        compose.waitForIdle()
        assertFalse(reported.last().atBottom)
    }

    @Test
    fun `a loading list is not at the end, a page that fits the screen is`() {
        postCount = 0
        mount(active = true)
        assertEquals(listOf(Facts(atBottom = false, scrollingUp = false)), reported)

        compose.runOnIdle { postCount = POSTS }
        compose.waitForIdle()
        assertEquals(listOf(Facts(atBottom = false, scrollingUp = false)), reported)

        compose.runOnIdle { postCount = 1 }
        compose.waitForIdle()
        assertEquals(Facts(atBottom = true, scrollingUp = false), reported.last())
        land(BAR_PX)
        assertEquals(Facts(atBottom = true, scrollingUp = false), reported.last())
    }

    @Test
    fun `the list gains no room when the reader reveals the bar by hand`() {
        mount(active = false)
        land(0)
        assertEquals(basePadding(), compose.runOnIdle(bottomPadding))
        assertEquals(listOf(Facts(atBottom = false, scrollingUp = false)), reported)
    }

    @Test
    fun `the list keeps the room of the hidden bar while the app reveals it`() {
        mount(active = true)
        land(0)
        assertEquals(basePadding() + BAR_DP, compose.runOnIdle(bottomPadding))
        land(BAR_PX)
        assertEquals(basePadding(), compose.runOnIdle(bottomPadding))
    }

    @Test
    fun `the room follows the bar even when the height of the list does not change`() {
        mount(active = true)
        land(BAR_PX)
        compose.runOnIdle {
            topBar = BAR_DP
            ViewCompat.dispatchApplyWindowInsets(hostView, insets(0))
        }
        assertEquals(basePadding() + BAR_DP, compose.runOnIdle(bottomPadding))

        // The way back leaves too much room, taken back only as the list shrinks.
        toTheEnd()
        compose.runOnIdle {
            topBar = 0.dp
            ViewCompat.dispatchApplyWindowInsets(hostView, insets(BAR_PX))
        }
        compose.waitForIdle()
        val resting = lastPostTop()
        compose.runOnIdle { topBar = 1.dp }
        compose.waitForIdle()
        assertEquals("the posts follow the top bar, no more", resting + 1.dp, lastPostTop())
    }

    private fun mount(active: Boolean) {
        compose.setContent {
            hostView = LocalView.current
            CompositionLocalProvider(LocalNavBarRevealActive provides active) {
                val geometry = rememberTopicListGeometry(fullWidthPosts = false)
                bottomPadding = { geometry.contentPadding.calculateBottomPadding() }
                Box(Modifier.fillMaxSize().padding(top = topBar).windowInsetsPadding(WindowInsets.navigationBars)) {
                    PostListScaffold(
                        listState = listState,
                        contentPadding = geometry.contentPadding,
                        verticalArrangement = topicListArrangement(fullWidthPosts = false),
                        modifier = geometry.modifier,
                    ) {
                        items(postCount) { index ->
                            Box(Modifier.fillMaxWidth().height(heights[index] ?: POST_HEIGHT).testTag("post$index"))
                        }
                    }
                }
            }
            ImmersiveNavBarScrollReporter(listState, active) { atBottom, scrollingUp ->
                reported += Facts(atBottom, scrollingUp)
            }
        }
        compose.waitForIdle()
        land(0)
    }

    /** What `:app` asks of the bar for the last reported facts. */
    private fun reveals(mode: ImmersiveNavBarReveal): Boolean =
        reported.last().let { shouldRevealNavBar(mode, it.atBottom, it.scrollingUp) }

    /** Android applies a navigation bar of [heightPx]; its full height stays [BAR_PX]. */
    private fun land(heightPx: Int) {
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(hostView, insets(heightPx)) }
        compose.waitForIdle()
    }

    private fun insets(heightPx: Int): WindowInsetsCompat {
        val bars = WindowInsetsCompat.Type.navigationBars()
        return WindowInsetsCompat.Builder()
            .setInsets(bars, Insets.of(0, 0, 0, heightPx))
            .setInsetsIgnoringVisibility(bars, Insets.of(0, 0, 0, BAR_PX))
            .setVisible(bars, heightPx > 0)
            .build()
    }

    private fun scrollBy(px: Float) {
        compose.runOnIdle { runBlocking { listState.scrollBy(px) } }
        compose.waitForIdle()
    }

    private fun toTheEnd() {
        while (compose.runOnIdle { listState.canScrollForward }) scrollBy(FAR_PX)
    }

    private fun lastPostTop(): Dp = compose.onNodeWithTag("post${postCount - 1}").getUnclippedBoundsInRoot().top

    private fun basePadding(): Dp = topicListContentPadding(fullWidthPosts = false).calculateBottomPadding()

    private companion object {
        const val POSTS = 12
        val POST_HEIGHT = 300.dp
        val CLOSING_CARD = 68.dp
        const val ANCHOR = 5

        /** Three-button navigation, the tallest bar: 48 dp at 480 dpi. */
        const val BAR_PX = 144
        val BAR_DP = 48.dp
        const val FAR_PX = 900f

        /** What is left to scroll when the finger pulls, by more than that. */
        const val REST_PX = 5f
        const val PULL_PX = 20f
    }
}

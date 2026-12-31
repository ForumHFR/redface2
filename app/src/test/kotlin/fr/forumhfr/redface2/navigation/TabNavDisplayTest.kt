package fr.forumhfr.redface2.navigation

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import fr.forumhfr.redface2.core.ui.pager.ActivePageEffects
import fr.forumhfr.redface2.feature.flags.FlagTopicReturn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Only the screen is a probe. TabNavDisplay owns the real display, decorators and entry identity. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TabNavDisplayTest {
    @get:Rule val compose = createComposeRule()

    private val flags = TopLevelDestination.Flags
    private val forum = TopLevelDestination.Forum
    private val topic = TopicRoute(cat = 23, post = 42)
    private val stacks = TopLevelDestination.entries.associateWith { NavBackStack<NavKey>(it.rootRoute) }
    private var selected by mutableStateOf(flags)
    private var versions by mutableStateOf(IntArray(stacks.size))
    private var hostValue by mutableStateOf(1)
    private val visits = mutableMapOf<TopLevelDestination, Visit>()
    private val currentAtDisposal = mutableMapOf<TopLevelDestination, Boolean>()
    private lateinit var back: OnBackPressedDispatcher
    private lateinit var events: NavigationEventDispatcher

    private class ReaderModel : ViewModel() {
        var page = 1
        val prefetch = mutableListOf<Boolean>()
        var cleared = false
        override fun onCleared() { cleared = true }
    }

    private data class Visit(
        val route: NavKey,
        val model: ReaderModel,
        val offset: MutableState<Int>,
        val captured: Int,
        val isCurrent: () -> Boolean,
        val pop: () -> Unit,
    )

    @Composable
    private fun Content(backStacks: Map<TopLevelDestination, NavBackStack<NavKey>> = stacks) {
        // Capture a value, not the state object, just like the host's tab arrival and submit signals.
        val captured = hostValue
        TabNavDisplay(backStacks, selected, versions, onRootBack = {}) { tab, stack, route, isCurrent ->
            if (route is TopicRoute || route is PrivateMessageThreadRoute || route is PrivateMessageEditRoute) {
                // Give the exit slide a nonzero distance so it can outlast the fade.
                Spacer(Modifier.fillMaxSize().testTag("$tab:$route"))
                val factory = remember { viewModelFactory { initializer { ReaderModel() } } }
                val model = viewModel<ReaderModel>(factory = factory)
                ActivePageEffects(isCurrent(), model.prefetch::add)
                val offset = rememberSaveable { mutableStateOf(0) }
                SideEffect {
                    if (isCurrent()) {
                        visits[tab] = Visit(route, model, offset, captured, isCurrent) {
                            stack.removeAt(stack.lastIndex)
                        }
                    }
                }
                DisposableEffect(model) {
                    onDispose { currentAtDisposal[tab] = isCurrent() }
                }
            }
        }
    }

    @Test
    fun twoRapidBackPressesRestoreTheReader() = checkRapidBack(2)

    @Test
    fun threeRapidBackPressesRestoreTheReader() = checkRapidBack(3)

    private fun checkRapidBack(count: Int) {
        val reader = openReader()
        val leaving = List(count) { index -> pushTopic(topic.post + index + 1) }

        compose.mainClock.autoAdvance = false
        leaving.asReversed().forEach { startPop(it) }
        compose.mainClock.autoAdvance = true

        assertReaderRestored(reader)
        leaving.forEach { assertPopped(it) }
    }

    @Test
    fun cancellingPredictiveBackDuringEntryKeepsTheEnteringReader() {
        val reader = openReader()
        val entering = startPredictiveBackDuringEntry()

        compose.runOnIdle { back.dispatchOnBackCancelled() }
        compose.mainClock.autoAdvance = true

        assertCurrent(entering)
        compose.runOnIdle {
            assertEquals(listOf(FlagsListRoute, topic, entering.route), stacks.getValue(flags).toList())
            assertFalse(reader.model.cleared)
            assertFalse(reader.isCurrent())
        }
    }

    @Test
    fun completingPredictiveBackDuringEntryPopsOnlyTheEnteringReader() {
        val reader = openReader()
        val entering = startPredictiveBackDuringEntry()

        compose.runOnIdle { back.onBackPressed() }
        compose.mainClock.autoAdvance = true

        assertReaderRestored(reader)
        assertPopped(entering)
    }

    @Test
    fun switchingTabsDuringBackKeepsThePoppedStackAndReadingPosition() {
        stacks.getValue(forum).add(topic)
        val reader = openReader()
        val leaving = pushTopic(topic.post + 1)

        compose.mainClock.autoAdvance = false
        startPop(leaving)
        compose.runOnIdle { selected = forum }
        compose.mainClock.autoAdvance = true

        compose.onNodeWithTag("$forum:$topic").assertIsDisplayed()
        assertPopped(leaving)
        compose.runOnIdle {
            assertEquals(listOf(FlagsListRoute, topic), stacks.getValue(flags).toList())
            assertFalse(reader.isCurrent())
            assertFalse(reader.model.cleared)
            val other = visits.getValue(forum)
            assertTrue(other.isCurrent())
            assertNotSame(reader.model, other.model)
            selected = flags
        }
        assertReaderRestored(reader)
    }

    private fun openReader(): Visit {
        stacks.getValue(flags).add(topic)
        compose.setContent {
            back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            events = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            Content()
        }
        return compose.runOnIdle {
            visits.getValue(flags).also {
                it.model.page = 4
                it.offset.value = 127
            }
        }
    }

    private fun pushTopic(post: Int): Visit {
        val route = topic.copy(post = post)
        compose.runOnIdle { stacks.getValue(flags).add(route) }
        if (!compose.mainClock.autoAdvance) advanceIntoTransition()
        return compose.runOnIdle { visits.getValue(flags).also { assertEquals(route, it.route) } }
    }

    private fun advanceIntoTransition() {
        compose.waitForIdle() // Deliver the state change before advancing the frozen clock.
        compose.mainClock.advanceTimeBy(64)
    }

    private fun startPop(leaving: Visit) {
        compose.runOnIdle {
            assertSame(leaving.model, visits.getValue(flags).model)
            back.onBackPressed()
        }
        advanceIntoTransition()
        // The next action must reach the new reader while the old one is still exiting.
        compose.onNodeWithTag("$flags:${leaving.route}").assertExists()
        compose.runOnIdle {
            assertFalse(leaving.isCurrent())
            assertTrue(visits.getValue(flags).isCurrent())
        }
    }

    private fun startPredictiveBackDuringEntry(): Visit {
        compose.mainClock.autoAdvance = false
        val entering = pushTopic(topic.post + 1)
        compose.runOnIdle {
            // ActivePageEffects only enables prefetch once the reader has resumed.
            assertFalse(entering.model.prefetch.contains(true))
            back.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT))
        }
        advanceIntoTransition()
        compose.runOnIdle {
            back.dispatchOnBackProgressed(BackEventCompat(0f, 100f, 0.6f, BackEventCompat.EDGE_LEFT))
        }
        advanceIntoTransition()
        compose.runOnIdle {
            // A missed gesture would make cancellation indistinguishable from an ordinary push.
            val state = events.transitionState.value
            assertTrue(state is NavigationEventTransitionState.InProgress && state.latestEvent.progress > 0f)
            assertEquals(listOf(FlagsListRoute, topic, entering.route), stacks.getValue(flags).toList())
        }
        return entering
    }

    private fun assertCurrent(original: Visit) {
        compose.onNodeWithTag("$flags:${original.route}").assertIsDisplayed()
        compose.runOnIdle {
            val current = visits.getValue(flags)
            assertSame(NavigationEventTransitionState.Idle, events.transitionState.value)
            assertEquals(original.route, current.route)
            assertTrue(current.isCurrent())
            assertSame(original.model, current.model)
            assertFalse(current.model.cleared)
            assertEquals(true, current.model.prefetch.lastOrNull())
        }
    }

    private fun assertReaderRestored(reader: Visit) {
        compose.runOnIdle {
            assertEquals(listOf(FlagsListRoute, topic), stacks.getValue(flags).toList())
            assertEquals(4, reader.model.page)
            assertEquals(127, visits.getValue(flags).offset.value)
        }
        assertCurrent(reader)
    }

    private fun assertPopped(leaving: Visit) {
        compose.onNodeWithTag("$flags:${leaving.route}").assertDoesNotExist()
        compose.runOnIdle {
            assertFalse(leaving.isCurrent())
            assertTrue(leaving.model.cleared)
        }
    }

    private enum class EditTiming { DuringExit, AfterExit, SameFrame }

    @Test
    fun editingAnotherMessageDuringExitStartsFresh() = checkFreshEdit(EditTiming.DuringExit)

    @Test
    fun editingAnotherMessageAfterExitStartsFresh() = checkFreshEdit(EditTiming.AfterExit)

    @Test
    fun editingAnotherMessageInTheSameFrameStartsFresh() = checkFreshEdit(EditTiming.SameFrame)

    private fun checkFreshEdit(timing: EditTiming) {
        val messages = TopLevelDestination.Messages
        val stack = stacks.getValue(messages)
        val thread = PrivateMessageThreadRoute(threadId = 42)
        val edit = PrivateMessageEditRoute(thread.threadId, thread.page, numreponse = 101)
        val next = edit.copy(numreponse = 102)
        selected = messages
        stack.addAll(listOf(thread, edit))
        compose.setContent { Content() }
        val first = compose.runOnIdle {
            visits.getValue(messages).also {
                assertEquals(edit, it.route)
                it.offset.value = 83
            }
        }

        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            first.pop()
            if (timing == EditTiming.SameFrame) stack.add(next)
        }
        if (timing != EditTiming.SameFrame) {
            if (timing == EditTiming.DuringExit) {
                compose.waitForIdle() // The frozen clock does not deliver the pop by itself.
                compose.mainClock.advanceTimeBy(160) // Halfway through the 320 ms back slide.
            } else {
                compose.mainClock.autoAdvance = true
            }
            compose.runOnIdle {
                assertEquals(thread, visits.getValue(messages).route)
                assertEquals(timing == EditTiming.AfterExit, first.model.cleared)
                stack.add(next)
            }
        }

        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            val second = visits.getValue(messages)
            assertEquals(next, second.route)
            assertNotSame(first.model, second.model)
            assertNotSame(first.offset, second.offset)
            assertEquals(0, second.offset.value)
            assertTrue(first.model.cleared)
            assertFalse(second.model.cleared)
        }
    }

    @Test
    fun tabReturnKeepsPageAndSavedPositionWithFreshHostValues() {
        stacks.getValue(flags).add(topic)
        compose.setContent { Content() }
        val original = compose.runOnIdle {
            visits.getValue(flags).also {
                it.model.page = 4
                it.offset.value = 127
                selected = TopLevelDestination.Settings
            }
        }
        compose.runOnIdle {
            assertEquals(false, currentAtDisposal[flags])
            assertFalse(original.model.cleared)
            assertEquals(listOf(true, false), original.model.prefetch)
            hostValue = 2
            selected = flags
        }
        compose.runOnIdle {
            val returned = visits.getValue(flags)
            assertSame(original.model, returned.model)
            assertEquals(listOf(true, false, true), returned.model.prefetch)
            assertEquals(4, returned.model.page)
            assertEquals(127, returned.offset.value)
            assertEquals(2, returned.captured)
            assertTrue(returned.isCurrent())
            hostValue = 3
        }
        compose.runOnIdle { assertEquals(3, visits.getValue(flags).captured) }
    }

    @Test
    fun equalRoutesHaveSeparateOwnersAndPoppingEitherStackClearsOnlyItsEntry() {
        stacks.getValue(flags).add(topic)
        stacks.getValue(forum).add(topic)
        compose.setContent { Content() }
        val first = compose.runOnIdle {
            visits.getValue(flags).also {
                it.offset.value = 83
                selected = forum
            }
        }
        val second = compose.runOnIdle {
            visits.getValue(forum).also {
                assertNotSame(first.model, it.model)
                assertEquals(0, it.offset.value)
                assertFalse(first.isCurrent())
                assertEquals(false, currentAtDisposal[flags])
                assertTrue(it.isCurrent())
                first.pop() // A callback captured by the now hidden tab.
            }
        }
        compose.runOnIdle {
            assertTrue(first.model.cleared)
            assertFalse(second.model.cleared)
            assertSame(second.model, visits.getValue(forum).model)
            assertTrue(second.isCurrent())
            second.pop()
        }
        compose.runOnIdle { assertTrue(second.model.cleared) }
    }

    private fun StateRestorationTester.setMessagesContent(onStack: (NavBackStack<NavKey>) -> Unit) {
        val messages = TopLevelDestination.Messages
        selected = messages
        setContent {
            // Simulate process death even though the test activity itself survives.
            val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
            DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
            val savedStacks = TopLevelDestination.entries.associateWith { rememberNavBackStack(it.rootRoute) }
            SideEffect { onStack(savedStacks.getValue(messages)) }
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { Content(savedStacks) }
        }
    }

    @Test
    fun openPrivateMessageEditRecoversSavedStateAfterRestore() {
        val messages = TopLevelDestination.Messages
        val thread = PrivateMessageThreadRoute(threadId = 42, page = 3)
        val edit = PrivateMessageEditRoute(thread.threadId, thread.page, numreponse = 101)
        lateinit var stack: NavBackStack<NavKey>
        val restoration = StateRestorationTester(compose)
        restoration.setMessagesContent { stack = it }
        compose.runOnIdle { stack.addAll(listOf(thread, edit)) }
        val original = compose.runOnIdle {
            visits.getValue(messages).also {
                assertEquals(edit, it.route)
                it.offset.value = 83
            }
        }

        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            val restored = visits.getValue(messages)
            assertEquals(edit, restored.route)
            assertNotSame(original.route, restored.route)
            assertNotSame(original.model, restored.model)
            assertEquals(83, restored.offset.value)
        }
    }

    @Test
    fun hiddenConversationSurvivesSavedStateRestoreAndAnEmptyActiveStackCanBeReseeded() {
        val messages = TopLevelDestination.Messages
        val thread = PrivateMessageThreadRoute(threadId = 42)
        lateinit var stack: NavBackStack<NavKey>
        val restoration = StateRestorationTester(compose)
        restoration.setMessagesContent { stack = it }
        val originalStack = compose.runOnIdle { stack.also { it.add(thread) } }
        val reader = compose.runOnIdle {
            visits.getValue(messages).also {
                it.offset.value = 83
                selected = flags
            }
        }
        compose.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertNotSame(originalStack, stack)
            assertEquals(listOf(MessagesRoute, thread), stack.toList())
            assertTrue(reader.model.cleared)
            selected = messages
        }
        compose.runOnIdle {
            val restored = visits.getValue(messages)
            assertNotSame(reader.model, restored.model)
            assertEquals(83, restored.offset.value)
            stack.clear()
        }
        compose.runOnIdle {
            assertTrue(visits.getValue(messages).model.cleared)
            stack.add(MessagesRoute)
            stack.add(PrivateMessageThreadRoute(threadId = 42))
        }
        compose.runOnIdle { assertEquals(0, visits.getValue(messages).offset.value) }
    }

    @Test
    fun sessionChangePopsHiddenPrivateRoutesAndKeepsTheReportLoginReturn() {
        val messages = stacks.getValue(TopLevelDestination.Messages)
        val flagStack = stacks.getValue(flags)
        flagStack.add(PrivateMessageThreadRoute(42))
        messages.addAll(listOf(ReportContentRoute, LoginRoute))
        stacks.getValue(forum).add(topic)
        compose.setContent { Content() }
        val thread = compose.runOnIdle { visits.getValue(flags).also { selected = forum } }
        val publicReader = compose.runOnIdle {
            visits.getValue(forum).also {
                it.offset.value = 42
                stacks.getValue(forum).add(PrivateMessageComposeRoute("recipient"))
                selected = TopLevelDestination.Settings
            }
        }
        compose.runOnIdle {
            assertFalse(thread.model.cleared)
            assertFalse(publicReader.model.cleared)
            clearSessionRoutes(stacks)
            versions = versions.afterReset()
        }
        compose.runOnIdle {
            assertTrue(thread.model.cleared)
            // A public route survives, but its store may contain a private quick reply.
            assertTrue(publicReader.model.cleared)
            assertEquals(listOf(FlagsListRoute), flagStack.toList())
            assertEquals(listOf(ForumRoute, topic), stacks.getValue(forum).toList())
            assertEquals(listOf(MessagesRoute, ReportContentRoute), messages.toList())
            selected = forum
        }
        compose.runOnIdle { assertEquals(0, visits.getValue(forum).offset.value) }
    }

    @Test
    fun externalLinkReplacingAnEqualRouteStartsAFreshVisit() {
        stacks.getValue(flags).add(topic)
        compose.setContent { Content() }
        val first = compose.runOnIdle {
            visits.getValue(flags).also {
                it.model.page = 4
                val replaced = applyDeepLinkResolution(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://forum.hardware.fr/forum2.php?cat=23&post=42")),
                    RuntimeEnvironment.getApplication(), { selected = it }, stacks, FlagTopicReturn(),
                )
                assertEquals(flags, replaced)
                versions = versions.afterReset(requireNotNull(replaced))
            }
        }
        compose.runOnIdle {
            assertTrue(first.model.cleared)
            assertFalse(first.isCurrent())
            assertEquals(1, visits.getValue(flags).model.page)
        }
    }
}

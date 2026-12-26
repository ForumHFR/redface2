package fr.forumhfr.redface2.navigation

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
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

    private class ReaderModel : ViewModel() {
        var page = 1
        var cleared = false
        override fun onCleared() { cleared = true }
    }

    private data class Visit(
        val model: ReaderModel,
        val offset: MutableState<Int>,
        val captured: Int,
        val isCurrent: () -> Boolean,
        val pop: () -> Unit,
    )

    @Composable
    private fun Content() {
        // Capture a value, not the state object, just like the host's tab arrival and submit signals.
        val captured = hostValue
        TabNavDisplay(stacks, selected, versions, onRootBack = {}) { tab, stack, route, isCurrent ->
            if (route is TopicRoute || route is PrivateMessageThreadRoute) {
                val factory = remember { viewModelFactory { initializer { ReaderModel() } } }
                val model = viewModel<ReaderModel>(factory = factory)
                val offset = rememberSaveable { mutableStateOf(0) }
                SideEffect {
                    if (isCurrent()) {
                        visits[tab] = Visit(model, offset, captured, isCurrent) { stack.removeAt(stack.lastIndex) }
                    }
                }
                DisposableEffect(model) {
                    onDispose { currentAtDisposal[tab] = isCurrent() }
                }
            }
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
            hostValue = 2
            selected = flags
        }
        compose.runOnIdle {
            val returned = visits.getValue(flags)
            assertSame(original.model, returned.model)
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

    @Test
    fun hiddenConversationSurvivesSavedStateRestoreAndAnEmptyActiveStackCanBeReseeded() {
        val messages = TopLevelDestination.Messages
        val stack = stacks.getValue(messages)
        stack.add(PrivateMessageThreadRoute(threadId = 42))
        selected = messages
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Content() }
        val reader = compose.runOnIdle {
            visits.getValue(messages).also {
                it.offset.value = 83
                selected = flags
            }
        }
        compose.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { selected = messages }
        compose.runOnIdle {
            val restored = visits.getValue(messages)
            // Like a process death: the whole host left composition, so only saved state comes back.
            assertNotSame(reader, restored)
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

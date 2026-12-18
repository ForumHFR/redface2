package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipePanesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `one cover can lend its rows only to the initial owner and landing`() {
        val owner = mutableStateOf("reader")
        val landing = mutableIntStateOf(1)
        val incoming = mutableStateOf("cached")
        val covered = mutableStateOf(true)
        var visible: String? = null
        compose.setContent {
            val rows = rememberSwipeArrival(owner.value, landing.intValue, covered.value, incoming.value)
            SideEffect { visible = rows }
        }
        compose.runOnIdle {
            assertEquals("cached", visible)
            incoming.value = "refreshed"
        }
        compose.runOnIdle {
            assertEquals("cached", visible)
            landing.intValue = 2
        }
        compose.runOnIdle {
            assertNull(visible)
            landing.intValue = 1
        }
        compose.runOnIdle {
            assertNull(visible)
            covered.value = false
        }
        compose.runOnIdle { covered.value = true }
        compose.runOnIdle {
            assertEquals("refreshed", visible)
            owner.value = "another reader"
        }
        compose.runOnIdle { assertNull(visible) }
    }

    @Test
    fun `reading panes are lazy inert and own a fresh registry on each appearance`() {
        val x = mutableFloatStateOf(0f)
        val mounts = mutableListOf<Boolean>()
        val registries = mutableListOf<SaveableStateRegistry>()
        var clicks = 0
        var live = 0
        compose.setContent {
            val parent = LocalSaveableStateRegistry.current
            SwipePanes(
                offsetPx = { x.floatValue },
                locked = false,
                covered = false,
                preview = { forward ->
                    SwipePreview(forward) {
                        val registry = requireNotNull(LocalSaveableStateRegistry.current)
                        DisposableEffect(Unit) {
                            assertNotSame(parent, registry)
                            mounts += forward
                            registries += registry
                            live++
                            onDispose { live-- }
                        }
                        Text("Passive", Modifier.fillMaxSize().clickable { clicks++ })
                    }
                },
            ) {
                Text("Active")
            }
        }
        compose.runOnIdle {
            assertTrue(mounts.isEmpty())
            x.floatValue = -1080f
        }
        compose.onNodeWithText("Passive").assertDoesNotExist()
        compose.onNodeWithText("Passive", useUnmergedTree = true).assertExists()
        compose.onRoot().performTouchInput { click(center) }
        compose.runOnIdle {
            assertEquals(0, clicks)
            assertEquals(1, live)
            x.floatValue = 450f
        }
        compose.runOnIdle {
            assertEquals(1, live)
            x.floatValue = -500f
        }
        compose.runOnIdle {
            assertEquals(listOf(true, false, true), mounts)
            assertNotSame(registries.first(), registries.last())
            x.floatValue = 0f
        }
        compose.runOnIdle { assertEquals(0, live) }
    }

    @Test
    fun `a locked reader and its preview both refuse focus inside nested groups`() {
        val locked = mutableStateOf(true)
        val readerFocus = FocusRequester()
        val previewFocus = FocusRequester()
        compose.setContent {
            SwipePanes(
                offsetPx = { -100f },
                locked = locked.value,
                covered = false,
                preview = {
                    SwipePreview("preview") {
                        Box(Modifier.focusGroup()) {
                            Text("Preview", Modifier.focusRequester(previewFocus).focusable())
                        }
                    }
                },
            ) {
                Box(Modifier.focusGroup()) {
                    Text("Reader", Modifier.focusRequester(readerFocus).focusable())
                }
            }
        }

        compose.runOnIdle {
            assertFalse(readerFocus.requestFocus())
            assertFalse(previewFocus.requestFocus())
            locked.value = false
        }
        compose.runOnIdle { assertTrue(readerFocus.requestFocus()) }
    }

    @Test
    fun `locking the reader releases focus already inside it`() {
        val locked = mutableStateOf(false)
        val readerFocus = FocusRequester()
        compose.setContent {
            SwipePanes(
                offsetPx = { 0f },
                locked = locked.value,
                covered = false,
                preview = { null },
            ) {
                Box(Modifier.focusGroup()) {
                    Text("Reader", Modifier.focusRequester(readerFocus).focusable())
                }
            }
        }

        val reader = compose.onNodeWithText("Reader", useUnmergedTree = true)
        compose.runOnIdle { assertTrue(readerFocus.requestFocus()) }
        reader.assertIsFocused()
        compose.runOnIdle { locked.value = true }
        reader.assertIsNotFocused()
    }

    @Test
    fun `locking the reader preserves focus that has moved outside it`() {
        val locked = mutableStateOf(false)
        val readerFocus = FocusRequester()
        val toolbarFocus = FocusRequester()
        compose.setContent {
            Column {
                Text("Toolbar", Modifier.focusRequester(toolbarFocus).focusable())
                SwipePanes(
                    offsetPx = { 0f },
                    locked = locked.value,
                    covered = false,
                    preview = { null },
                ) {
                    Text("Reader", Modifier.focusRequester(readerFocus).focusable())
                }
            }
        }

        compose.runOnIdle {
            assertTrue(readerFocus.requestFocus())
            assertTrue(toolbarFocus.requestFocus())
            locked.value = true
        }
        compose.onNodeWithText("Toolbar").assertIsFocused()
    }

    @Test
    fun `the exposed preview keeps its composition and measurement through capture and return`() {
        val x = mutableFloatStateOf(0f)
        val caught = mutableStateOf(false)
        var compositions = 0
        var measures = 0
        val incoming = SwipePreview(3) {
            SideEffect { compositions++ }
            Box(
                Modifier.fillMaxSize().layout { measurable, constraints ->
                    measures++
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) { child.place(0, 0) }
                },
            ) {
                Text("Incoming")
            }
        }
        compose.setContent {
            SwipePanes(
                offsetPx = { x.floatValue },
                locked = true,
                covered = false,
                preview = { incoming },
                caught = incoming.takeIf { caught.value },
                departure = SwipeDeparture(false, null),
            ) {
                Text("Active")
            }
        }
        compose.runOnIdle {
            assertEquals(0, compositions)
            x.floatValue = -150f
        }
        compose.runOnIdle {
            assertEquals(1, compositions)
            assertEquals(1, measures)
            x.floatValue = -300f
        }
        compose.runOnIdle {
            caught.value = true
            x.floatValue = 100f
        }
        compose.onNodeWithText("Incoming", useUnmergedTree = true).assertExists()
        compose.runOnIdle { x.floatValue = 50f }
        compose.runOnIdle {
            caught.value = false
            x.floatValue = -1080f
        }
        compose.runOnIdle {
            assertEquals(1, compositions)
            assertEquals(1, measures)
        }
    }
}

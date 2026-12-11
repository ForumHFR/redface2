package fr.forumhfr.redface2.core.ui.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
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
    fun `drag and reversal neither compose nor measure the parked panes again`() {
        val x = mutableFloatStateOf(0f)
        var compositions = 0
        var measures = 0
        compose.setContent {
            SwipePanes(
                offsetPx = { x.floatValue },
                locked = false,
                covered = false,
                preview = { forward ->
                    SideEffect { compositions++ }
                    Box(
                        Modifier.fillMaxSize().layout { measurable, constraints ->
                            measures++
                            val child = measurable.measure(constraints)
                            layout(child.width, child.height) { child.place(0, 0) }
                        },
                    ) {
                        Text(if (forward) "Right" else "Left")
                    }
                },
            ) {
                Text("Active")
            }
        }
        compose.waitForIdle()
        val initialCompositions = compositions
        val initialMeasures = measures
        assertTrue(initialCompositions >= 2)
        assertTrue(initialMeasures >= 2)
        for (offset in listOf(-150f, 250f, 0f)) {
            compose.runOnIdle { x.floatValue = offset }
            compose.waitForIdle()
            compose.onNodeWithText("Active").assertExists()
            compose.onNodeWithText("Right").assertDoesNotExist()
            compose.onNodeWithText("Left").assertDoesNotExist()
            assertEquals(initialCompositions, compositions)
            assertEquals(initialMeasures, measures)
        }
    }
}

package fr.forumhfr.redface2.core.ui.account

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.window.isPopupLayout
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
class RedfaceAccountMenuDismissTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a system gesture cancelling an outside press keeps the menu open`() {
        val popup = openMenu()
        val down = SystemClock.uptimeMillis()
        popup.press(down, MotionEvent.ACTION_DOWN)
        popup.press(down, MotionEvent.ACTION_CANCEL)
        compose.onNode(isPopup()).assertExists()
    }

    @Test
    fun `an outside tap closes the menu only on release`() = checkOutsideTap(InputDevice.SOURCE_TOUCHSCREEN)

    @Test
    fun `an outside mouse click dismisses the menu`() = checkOutsideTap(InputDevice.SOURCE_MOUSE)

    @Test
    fun `an outside stylus tap dismisses the menu`() = checkOutsideTap(InputDevice.SOURCE_STYLUS)

    private fun checkOutsideTap(source: Int) {
        val popup = openMenu()
        // Direct dispatch bypasses Android's window routing. Outside taps must stay in this window.
        val flags = (popup.layoutParams as LayoutParams).flags
        assertEquals(0, flags and (LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL))
        val down = SystemClock.uptimeMillis()
        popup.press(down, MotionEvent.ACTION_DOWN, source)
        compose.onNode(isPopup()).assertExists()
        popup.press(down, MotionEvent.ACTION_UP, source)
        compose.onNode(isPopup()).assertDoesNotExist()
    }

    @Test
    fun `an outside drag released outside closes the menu`() {
        val popup = openMenu()
        val down = SystemClock.uptimeMillis()
        val endX = -popup.width.toFloat()
        popup.press(down, MotionEvent.ACTION_DOWN)
        popup.press(down, MotionEvent.ACTION_MOVE, x = endX)
        compose.onNode(isPopup()).assertExists()
        popup.press(down, MotionEvent.ACTION_UP, x = endX)
        compose.onNode(isPopup()).assertDoesNotExist()
    }

    @Test
    fun `an outside press released inside keeps the menu open`() {
        val popup = openMenu()
        val down = SystemClock.uptimeMillis()
        popup.press(down, MotionEvent.ACTION_DOWN)
        popup.press(down, MotionEvent.ACTION_UP, x = 1f)
        compose.onNode(isPopup()).assertExists()
    }

    @Test
    fun `the popup consumes the back key and closes`() {
        val popup = openMenu()
        compose.runOnIdle {
            assertTrue(popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
            assertTrue(popup.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        }
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNodeWithContentDescription("Ouvrir le menu compte").assertExists()
    }

    @Test
    fun `accessibility can dismiss the menu without choosing an item`() {
        openMenu()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNode(isPopup()).assertDoesNotExist()
    }

    private fun openMenu(): View {
        compose.setContent {
            RedfaceTheme(darkTheme = false) {
                RedfaceAccountMenu(
                    authState = AuthState.Anonymous,
                    versionName = "1.2.3",
                    versionCode = 4,
                    onLogin = {},
                    onLogout = {},
                    onOpenDiagnostics = {},
                    onReportContent = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Ouvrir le menu compte").performClick()
        // Compose touch injection targets the content, bypassing the window's outside-touch handling.
        val root = compose.onNode(isPopup()).fetchSemanticsNode().root as ViewRootForTest
        val popup = root.view.rootView
        assertTrue("Expected the popup window root", isPopupLayout(popup))
        return popup
    }

    private fun View.press(down: Long, action: Int, source: Int = InputDevice.SOURCE_TOUCHSCREEN, x: Float = -1f) {
        compose.runOnIdle {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, 1f, 0)
            try {
                event.source = source
                dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
    }
}

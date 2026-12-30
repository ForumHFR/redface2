package fr.forumhfr.redface2.core.ui.account

import android.view.inspector.WindowInspector
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.window.isPopupLayout
import fr.forumhfr.redface2.core.model.AuthState
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication
import org.robolectric.util.ReflectionHelpers.callInstanceMethod

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class RedfaceAccountMenuBackTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `back can progress and be cancelled after the menu closes`() =
        checkBackAfterDismiss {
            onBackProgressed(BackEvent(40f, 100f, 0.5f, BackEvent.EDGE_LEFT))
            onBackCancelled()
        }

    // Android 13 only reports the end of the gesture.
    @Test
    fun `back can complete after the menu closes`() =
        checkBackAfterDismiss { onBackInvoked() }

    private fun checkBackAfterDismiss(gestureTail: OnBackAnimationCallback.() -> Unit) {
        // The library test host does not inherit the app's enableOnBackInvokedCallback flag.
        ShadowApplication.setEnableOnBackInvokedCallback(true)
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

        val popup = compose.runOnIdle { WindowInspector.getGlobalWindowViews().single { isPopupLayout(it) } }
        val callback = compose.runOnIdle {
            // Android's BackProgressAnimator can keep calling this receiver after unregistration.
            val dispatcher = checkNotNull(popup.findOnBackInvokedDispatcher())
            val back = callInstanceMethod<OnBackAnimationCallback>(dispatcher, "getTopCallback")
            back.apply { onBackStarted(BackEvent(0f, 100f, 0f, BackEvent.EDGE_LEFT)) }
        }
        // Close from inside the menu: how an outside press dismisses it is another matter (#1849).
        compose.onNodeWithText("Diagnostic").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle {
            assertFalse(popup.isAttachedToWindow)
            callback.gestureTail()
        }
    }
}

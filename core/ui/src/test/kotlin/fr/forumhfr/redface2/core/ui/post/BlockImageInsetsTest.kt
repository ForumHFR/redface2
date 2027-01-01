package fr.forumhfr.redface2.core.ui.post

import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.theme.LocalNavigationBarHidden
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageMaxWidth
import fr.forumhfr.redface2.core.ui.theme.ReadingDisplaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #1412 — dispatch real insets to Compose at fixed window size and density (1 px per dp). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h800dp-mdpi")
class BlockImageInsetsTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View
    private lateinit var visibleBars: Pair<Int, Int>
    private lateinit var plan: ContentMediaPlan
    private val caps = mutableListOf<Float>()

    @Test
    fun `unthemed hosts and the default theme count the navigation bar`() {
        var unthemed: Boolean? = null
        var themed: Boolean? = null
        compose.setContent {
            unthemed = LocalNavigationBarHidden.current
            RedfaceTheme { themed = LocalNavigationBarHidden.current }
        }
        assertEquals(false, unthemed)
        assertEquals(false, themed)
    }

    @Test
    fun `bar visibility leaves the cap and plan unchanged with both bars reserved`() {
        checkBarTransitions(navigationBarHidden = false, expectedCapDp = 505.4f)
    }

    @Test
    fun `bar visibility leaves the cap and plan unchanged in full screen`() {
        checkBarTransitions(navigationBarHidden = true, expectedCapDp = 532f)
    }

    private fun checkBarTransitions(navigationBarHidden: Boolean, expectedCapDp: Float) {
        val reading = ReadingDisplaySettings(navigationBarHidden = navigationBarHidden)
        var provided: Boolean? = null
        compose.setContent {
            view = LocalView.current
            val realWindow = LocalWindowInfo.current
            val window = remember(realWindow) {
                object : WindowInfo by realWindow {
                    override val containerSize = IntSize(360, 800)
                }
            }
            CompositionLocalProvider(
                LocalWindowInfo provides window,
                LocalPostMediaDiskCachePolicy provides PostMediaDiskCachePolicy.DISABLED,
            ) {
                RedfaceTheme(reading = reading) {
                    provided = LocalNavigationBarHidden.current
                    val cap = rememberBlockImageColdCapDp()
                    SideEffect { caps += cap }
                    ObservePlan()
                }
            }
        }
        dispatchBars(statusVisible = true, navigationVisible = true)
        assertEquals(navigationBarHidden, provided)
        assertEquals(expectedCapDp, caps.last(), 0.001f)
        val initialCount = caps.size
        val initialPlan = plan

        fun checkBars(statusVisible: Boolean, navigationVisible: Boolean) {
            dispatchBars(statusVisible, navigationVisible)
            assertEquals(expectedCapDp, caps.last(), 0.001f)
            assertEquals("cap reader recomposed", initialCount, caps.size)
            assertSame(initialPlan, plan)
        }

        checkBars(statusVisible = true, navigationVisible = false)
        checkBars(statusVisible = true, navigationVisible = true)
        // Viewer with hidden controls, then back to reading.
        checkBars(statusVisible = false, navigationVisible = false)
        checkBars(statusVisible = true, navigationVisible = true)
    }

    // This separate scope observes every transition and rebuilds the plan key on each one.
    // The cap reader above must never recompose. Disabling disk cache skips the network probe.
    @Composable
    private fun ObservePlan() {
        val density = LocalDensity.current
        val bars = WindowInsets.systemBars
        val visible = bars.getTop(density) to bars.getBottom(density)
        val cap = rememberBlockImageColdCapDp()
        val constraints = density.blockMediaConstraints(360f, LocalPostImageMaxWidth.current, cap)
        val current = rememberContentMediaPlan("https://i.example.org/portrait.jpg", constraints)
        SideEffect {
            visibleBars = visible
            plan = current
        }
    }

    private fun dispatchBars(statusVisible: Boolean, navigationVisible: Boolean) {
        val status = WindowInsetsCompat.Type.statusBars()
        val navigation = WindowInsetsCompat.Type.navigationBars()
        val top = Insets.of(0, 24, 0, 0)
        val bottom = Insets.of(0, 0, 0, 48)
        val insets = WindowInsetsCompat.Builder()
            .setInsets(status, if (statusVisible) top else Insets.NONE)
            .setInsetsIgnoringVisibility(status, top)
            .setVisible(status, statusVisible)
            .setInsets(navigation, if (navigationVisible) bottom else Insets.NONE)
            .setInsetsIgnoringVisibility(navigation, bottom)
            .setVisible(navigation, navigationVisible)
            // Uneven cutout: each edge must read its own side (800 - 30 - 48, or 800 - 30 - 10 in full screen).
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(0, 30, 0, 10))
            .build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
        assertEquals((if (statusVisible) 24 else 0) to (if (navigationVisible) 48 else 0), visibleBars)
    }
}

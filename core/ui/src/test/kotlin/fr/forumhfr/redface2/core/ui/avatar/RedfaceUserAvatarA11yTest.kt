package fr.forumhfr.redface2.core.ui.avatar

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.test.FakeImageLoaderEngine
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack reads the author once, whatever the state of the picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, coil3.annotation.DelicateCoilApi::class)
class RedfaceUserAvatarA11yTest {

    @get:Rule
    val compose = createComposeRule()

    private val gate = CompletableDeferred<Unit>()
    private val outcomes = CopyOnWriteArrayList<ImageResult>()

    @Before
    fun installImageLoader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = FakeImageLoaderEngine.Builder().intercept(SERVED, ColorImage(width = 40, height = 40)).build()
        val hold = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                gate.await()
                return chain.proceed()
            }
        }
        val listener = object : EventListener() {
            override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                outcomes += result
            }

            override fun onError(request: ImageRequest, result: ErrorResult) {
                outcomes += result
            }
        }
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components { add(hold); add(engine) }.eventListener(listener).build(),
        )
    }

    @After
    fun resetImageLoader() = SingletonImageLoader.reset()

    @Test
    fun `a loaded picture is announced while loading and once shown`() = assertAnnouncedOnce(SERVED, loads = true)

    @Test
    fun `a broken picture is announced while loading and after the error`() = assertAnnouncedOnce(BROKEN, loads = false)

    private fun assertAnnouncedOnce(url: String, loads: Boolean) {
        compose.setContent {
            RedfaceTheme(darkTheme = false, amoledTheme = false, dynamicColor = false) {
                RedfaceUserAvatar(avatarUrl = url, author = "Jean")
            }
        }
        compose.onAllNodesWithContentDescription("Avatar de Jean").assertCountEquals(1)

        gate.complete(Unit)
        compose.waitUntil(5_000) { outcomes.isNotEmpty() }
        assertEquals(loads, outcomes.single() is SuccessResult)
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Avatar de Jean").assertCountEquals(1)
        compose.onAllNodesWithText("J").assertCountEquals(0)
    }

    private companion object {
        const val SERVED = "https://example.org/served.png"
        const val BROKEN = "https://example.org/broken.png"
    }
}

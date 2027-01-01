package fr.forumhfr.redface2.navigation

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import fr.forumhfr.redface2.core.data.preferences.DataStoreUserPreferencesRepository
import fr.forumhfr.redface2.core.data.preferences.SharedPreferencesNavBarLabelsBootstrapStore
import fr.forumhfr.redface2.core.data.preferences.SharedPreferencesStartScreenBootstrapStore
import fr.forumhfr.redface2.core.data.preferences.SharedPreferencesThemeBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.core.ui.redfaceBootstrapWindowBackground
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AdjustableThemeBootstrapTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()
    private val ioScope = CoroutineScope(Dispatchers.IO)

    @After
    fun close() {
        ioScope.cancel()
    }

    @Test
    fun `the window and first composition match the adjustable theme before DataStore hydrates`() {
        val context = RuntimeEnvironment.getApplication()
        val disk = PreferenceDataStoreFactory.create(scope = ioScope) { files.root.resolve("theme.preferences_pb") }
        val mirror = SharedPreferencesThemeBootstrapStore(context)
        val labels = SharedPreferencesNavBarLabelsBootstrapStore(context)
        fun repository() = DataStoreUserPreferencesRepository(
            dataStore = disk,
            themeBootstrapStore = mirror,
            startScreenBootstrapStore = SharedPreferencesStartScreenBootstrapStore(context),
            navBarLabelsBootstrapStore = labels,
            ioDispatcher = Dispatchers.IO,
            externalScope = ioScope,
        )

        val saved = ThemeColorPreferences(
            accent = ThemeAccent.Custom(0x123456),
            darkSurfaceTone = DarkSurfaceTone.Adjustable(18, true),
            christmasSweater = false,
        )
        runBlocking {
            val writer = repository()
            writer.setThemeMode(ThemeMode.DARK)
            writer.setThemeColorPreferences(saved)
        }

        // A fresh cache and a blocked first emission make a flash observable even on fast test devices.
        val cold = repository()
        val release = CompletableDeferred<Unit>()
        var hydratedMode: ThemeMode? = null
        var hydrated: ThemeColorPreferences? = null
        val delayed = object : UserPreferencesRepository by cold {
            override fun observeThemeMode() = cold.observeThemeMode()
                .onStart { release.await() }
                .onEach { hydratedMode = it }

            override fun observeThemeColorPreferences() = cold.observeThemeColorPreferences()
                .onStart { release.await() }
                .onEach { hydrated = it }
        }
        val seed = mirror.read()
        val window = redfaceBootstrapWindowBackground(context, seed.themeMode == ThemeMode.DARK, seed.colorPreferences)
        val vm = AppThemeViewModel(delayed, mirror, labels, mockk())
        try {
            val firstMode = vm.themeMode.value
            val first = vm.themeColorPreferences.value
            assertEquals(ThemeMode.DARK, firstMode)
            assertEquals(saved, first)
            assertNotEquals(Color.Black, window)
            compose.setContent {
                RedfaceTheme(darkTheme = firstMode == ThemeMode.DARK, themeColorPreferences = first) {
                    assertEquals(window, MaterialTheme.colorScheme.background)
                }
            }
            compose.waitForIdle()
            release.complete(Unit)
            compose.waitUntil(10_000) {
                // The view model collects on the main looper, which Robolectric only runs on request.
                shadowOf(Looper.getMainLooper()).idle()
                hydratedMode != null && hydrated != null
            }
            assertEquals(firstMode, hydratedMode)
            assertEquals(first, hydrated)
            assertEquals(first, vm.themeColorPreferences.value)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}

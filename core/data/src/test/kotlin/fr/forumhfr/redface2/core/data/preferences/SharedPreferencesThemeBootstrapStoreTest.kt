package fr.forumhfr.redface2.core.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.test.core.app.ApplicationProvider
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeBootstrap
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Synchronous theme mirror over SharedPreferences (#386). */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class SharedPreferencesThemeBootstrapStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = SharedPreferencesThemeBootstrapStore(context)
    private val mirror = context.getSharedPreferences("theme_bootstrap", Context.MODE_PRIVATE)

    @Before
    fun clearMirror() {
        mirror.edit().clear().commit()
    }

    @Test
    fun `an empty mirror reads as the SYSTEM defaults`() {
        assertEquals(ThemeBootstrap(), store.read())
    }

    @Test
    fun `the mirror reads a standalone tone and honours a switch changed by an older release`() {
        mirror.edit().putString("dark_surface_tone", "ADJUSTABLE:18:1").commit()
        assertEquals(DarkSurfaceTone.Adjustable(18, true), store.read().darkSurfaceTone)
        mirror.edit().putBoolean("amoled_enabled", true).commit()
        assertEquals(DarkSurfaceTone.Amoled, store.read().darkSurfaceTone)
        assertFalse(store.matchesThemeColorPreferences(store.read().colorPreferences))

        store.writeDarkSurfaceTone(DarkSurfaceTone.Adjustable(0, false))
        mirror.edit().putBoolean("amoled_enabled", false).commit()
        assertEquals(DarkSurfaceTone.MaterialTinted, store.read().darkSurfaceTone)
    }

    @Test
    fun `malformed mirror tones fall back to the switch or the default`() {
        mirror.edit().putString("dark_surface_tone", "ADJUSTABLE:18:2").commit()
        assertEquals(DarkSurfaceTone.MaterialTinted, store.read().darkSurfaceTone)
        mirror.edit().putBoolean("amoled_enabled", true).commit()
        assertEquals(DarkSurfaceTone.Amoled, store.read().darkSurfaceTone)
        mirror.edit().putInt("dark_surface_tone", 18).commit()
        assertEquals(DarkSurfaceTone.Amoled, store.read().darkSurfaceTone)
        mirror.edit().putString("dark_surface_tone", "ADJUSTABLE:18:1").putString("amoled_enabled", "true").commit()
        assertEquals(DarkSurfaceTone.Adjustable(18, true), store.read().darkSurfaceTone)
    }

    @Test
    fun `first hydration upgrades a boolean-only mirror even when its colours already match`() =
        runBlocking(Dispatchers.IO) {
            for (amoled in listOf(false, true)) {
                mirror.edit().clear().putBoolean("amoled_enabled", amoled).commit()
                val expected = ThemeBootstrap(ThemeMode.SYSTEM, amoledEnabled = amoled).colorPreferences
                assertEquals(expected, store.read().colorPreferences)
                assertFalse(store.matchesThemeColorPreferences(expected))

                val legacy = preferencesOf(booleanPreferencesKey("amoled_enabled") to amoled)
                val dataStore = mockk<DataStore<Preferences>> { every { data } returns flowOf(legacy) }
                val repository = DataStoreUserPreferencesRepository(
                    dataStore = dataStore,
                    themeBootstrapStore = store,
                    startScreenBootstrapStore = mockk(),
                    navBarLabelsBootstrapStore = mockk(),
                    ioDispatcher = Dispatchers.IO,
                    externalScope = this,
                )
                assertEquals(expected, repository.observeThemeColorPreferences().first())
                val encoded = if (amoled) "AMOLED" else "MATERIAL_TINTED"
                assertEquals(encoded, mirror.getString("dark_surface_tone", null))
                assertEquals(amoled, mirror.all["amoled_enabled"])
                assertTrue(store.matchesThemeColorPreferences(expected))
            }
        }

    @Test
    fun `single and grouped writes keep the full tone and the downgrade switch in sync`() =
        runBlocking(Dispatchers.IO) {
            val black = DarkSurfaceTone.Adjustable(0, true)
            store.writeDarkSurfaceTone(black)
            assertEquals("ADJUSTABLE:0:1", mirror.getString("dark_surface_tone", null))
            assertEquals(true, mirror.all["amoled_enabled"])
            assertEquals(black, store.read().darkSurfaceTone)
            assertTrue(store.read().amoledEnabled)

            val grey = DarkSurfaceTone.Adjustable(18, false)
            val written = ThemeColorPreferences(darkSurfaceTone = grey)
            store.writeThemeColorPreferences(written)
            assertTrue(store.matchesThemeColorPreferences(written))
            val otherAccent = written.copy(accent = ThemeAccent.Preset(AccentPreset.BLUE))
            assertFalse(store.matchesThemeColorPreferences(otherAccent))
            assertEquals("ADJUSTABLE:18:0", mirror.getString("dark_surface_tone", null))
            assertEquals(false, mirror.all["amoled_enabled"])
            assertEquals(grey, SharedPreferencesThemeBootstrapStore(context).read().darkSurfaceTone)

            store.writeAmoledEnabled(true)
            assertEquals("AMOLED", mirror.getString("dark_surface_tone", null))
            store.writeAmoledEnabled(false)
            assertEquals("MATERIAL_TINTED", mirror.getString("dark_surface_tone", null))
            assertEquals(DarkSurfaceTone.MaterialTinted, store.read().darkSurfaceTone)
        }

    @Test
    fun `per-key writes round-trip a forced dark AMOLED selection`() {
        store.writeThemeMode(ThemeMode.DARK)
        store.writeAmoledEnabled(true)

        assertEquals(ThemeBootstrap(ThemeMode.DARK, amoledEnabled = true), store.read())
    }

    @Test
    fun `writing one key never clobbers the other`() {
        store.writeThemeMode(ThemeMode.DARK)
        store.writeAmoledEnabled(true)
        store.writeThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeBootstrap(ThemeMode.LIGHT, amoledEnabled = true), store.read())
    }

    @Test
    fun `an unknown stored mode degrades to SYSTEM instead of crashing`() {
        // Same defensive stance as the repository's DataStore read (downgrade / manual edit).
        context.getSharedPreferences("theme_bootstrap", Context.MODE_PRIVATE)
            .edit()
            .putString("theme_mode", "PURPLE")
            .commit()

        assertEquals(ThemeMode.SYSTEM, store.read().themeMode)
    }

    @Test
    fun `colour preferences round-trip through the mirror`() = runBlocking(Dispatchers.IO) {
        val preferences = ThemeColorPreferences(
            accent = ThemeAccent.Custom(rgb = 0x123456),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = true,
            postHeaderEmphasis = PostHeaderEmphasis.VIVID,
            christmasSweater = true,
        )

        store.writeThemeColorPreferences(preferences)

        assertEquals(preferences, store.read().colorPreferences)
    }

    @Test
    fun `colour preferences use commit instead of apply on IO`() = runBlocking(Dispatchers.IO) {
        // In-memory reads under Robolectric cannot distinguish apply from a durable commit.
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        val preferences = mockk<SharedPreferences>()
        val storeContext = mockk<Context>()
        every { storeContext.getSharedPreferences("theme_bootstrap", Context.MODE_PRIVATE) } returns preferences
        every { preferences.edit() } returns editor
        every { editor.putString(any(), any()) } returns editor
        every { editor.putInt(any(), any()) } returns editor
        every { editor.putBoolean(any(), any()) } returns editor
        every { editor.commit() } returns true

        SharedPreferencesThemeBootstrapStore(storeContext).writeThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x123456)),
        )

        verify(exactly = 1) { editor.commit() }
        verify(exactly = 0) { editor.apply() }
    }

    @Test
    fun `writing a preset accent removes stale custom RGB from the mirror`() {
        store.writeThemeAccent(ThemeAccent.Custom(rgb = 0xFF00FF))
        store.writeThemeAccent(ThemeAccent.Preset(AccentPreset.GREEN))

        assertEquals(ThemeAccent.Preset(AccentPreset.GREEN), store.read().accent)
    }

    @Test
    fun `unknown colour values degrade to defaults instead of crashing`() {
        context.getSharedPreferences("theme_bootstrap", Context.MODE_PRIVATE)
            .edit()
            .putString("accent_color", "MAGENTA")
            .putString("light_surface_tone", "PAPER")
            .putString("post_header_emphasis", "LOUD")
            .putBoolean("dynamic_color_enabled", true)
            .commit()

        assertEquals(
            ThemeBootstrap(dynamicColorEnabled = true),
            store.read(),
        )
    }
}

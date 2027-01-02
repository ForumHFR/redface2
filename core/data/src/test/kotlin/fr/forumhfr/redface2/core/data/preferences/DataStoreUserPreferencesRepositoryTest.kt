package fr.forumhfr.redface2.core.data.preferences

import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshPolicy
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import app.cash.turbine.test
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.AppLauncherIcon
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.NavBarLabelsBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.PostImageCorners
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.domain.preferences.ProxyConfig
import fr.forumhfr.redface2.core.domain.preferences.SmileyPickerDecoration
import fr.forumhfr.redface2.core.domain.preferences.StartScreenBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.StartScreenChoice
import fr.forumhfr.redface2.core.domain.preferences.StartScreenPreference
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeBootstrap
import fr.forumhfr.redface2.core.domain.preferences.ThemeBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.upload.UploadProviderId
import fr.forumhfr.redface2.core.model.editor.EditorImageInsert
import fr.forumhfr.redface2.core.model.editor.EditorPreviewDirection
import fr.forumhfr.redface2.core.model.editor.EditorPreviewKey
import fr.forumhfr.redface2.core.model.editor.EditorPreviewWidthClass
import fr.forumhfr.redface2.core.model.editor.EditorShortcut
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.FlagType
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreUserPreferencesRepositoryTest {

    @Test
    fun `refresh policy unknown ID falls back to baseline and N is bounded`() = runTest(dispatcher) {
        dataStore.edit {
            it[stringPreferencesKey("flags_refresh_strategy")] = "future"
            it[intPreferencesKey("flags_refresh_concurrency")] = 99
        }
        val policy = repository.observeFlagsRefreshPolicy().first()
        assertEquals(FlagsRefreshStrategy.BASELINE, policy.strategy)
        assertEquals(10, policy.concurrency)
        assertTrue(policy.applicationRetry)
    }

    @Test
    fun `refresh policy defaults and supported strategies survive repository recreation`() = runTest(dispatcher) {
        assertEquals(FlagsRefreshPolicy(concurrency = 5),
            repository.observeFlagsRefreshPolicy().first())
        val savedPolicy = FlagsRefreshPolicy(concurrency = 5)
        repository.setFlagsRefreshPolicy(savedPolicy)
        assertEquals(savedPolicy, repositoryWith(dataStore).observeFlagsRefreshPolicy().first())
        FlagsRefreshStrategy.entries.forEach { strategy ->
            val policy = FlagsRefreshPolicy(strategy, 1, false)
            repository.setFlagsRefreshPolicy(policy)
            val expected = if (strategy == FlagsRefreshStrategy.LEGACY) {
                policy.copy(strategy = FlagsRefreshStrategy.BASELINE)
            } else {
                policy
            }
            assertEquals(expected, repositoryWith(dataStore).observeFlagsRefreshPolicy().first())
        }
        dataStore.edit { it[intPreferencesKey("flags_refresh_concurrency")] = 0 }
        assertEquals(1, repository.observeFlagsRefreshPolicy().first().concurrency)
    }

    @Test
    fun `editor shortcut defaults to None for absent and unknown IDs`() = runTest(dispatcher) {
        assertEquals(EditorShortcut.NONE, repository.observeEditorShortcut().first())
        dataStore.edit { it[stringPreferencesKey("editor_shortcut")] = "future_action" }
        assertEquals(EditorShortcut.NONE, repository.observeEditorShortcut().first())
    }

    @Test
    fun `editor shortcut persists stable IDs and a new repository reads every choice`() = runTest(dispatcher) {
        EditorShortcut.entries.forEach { choice ->
            repository.setEditorShortcut(choice)
            assertEquals(choice.id, dataStore.data.first()[stringPreferencesKey("editor_shortcut")])
            assertEquals(choice, repositoryWith(dataStore).observeEditorShortcut().first())
        }
    }

    @Test
    fun `failed shortcut write propagates and preserves the previous choice`() = runTest(dispatcher) {
        repository.setEditorShortcut(EditorShortcut.BOLD)
        val gated = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gated)
        repo.observeEditorShortcut().test {
            assertEquals(EditorShortcut.BOLD, awaitItem())
            val write = async { runCatching { repo.setEditorShortcut(EditorShortcut.RED) } }
            gated.commitStarted.await()
            gated.finishCommit.completeExceptionally(IOException("disk full"))
            assertTrue(write.await().exceptionOrNull() is IOException)
            expectNoEvents()
            assertEquals(EditorShortcut.BOLD, repo.observeEditorShortcut().first())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @get:Rule val tempFolder = TemporaryFolder()

    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repository: DataStoreUserPreferencesRepository
    private val dispatcher = UnconfinedTestDispatcher()
    private val externalScope = CoroutineScope(dispatcher + SupervisorJob())

    /** In-memory [ThemeBootstrapStore] — the SharedPreferences impl has its own Robolectric test. */
    private val themeBootstrapStore = object : ThemeBootstrapStore {
        var stored = ThemeBootstrap()
        var onRead: () -> Unit = {}
        val colorWrites = mutableListOf<ThemeColorPreferences>()
        override fun read(): ThemeBootstrap = stored.also { onRead() }
        override fun writeThemeMode(mode: ThemeMode) {
            stored = stored.copy(themeMode = mode)
        }
        override fun writeThemeAccent(accent: ThemeAccent) {
            stored = stored.copy(accent = accent)
        }
        override fun writeLightSurfaceTone(tone: LightSurfaceTone) {
            stored = stored.copy(lightSurfaceTone = tone)
        }
        override fun writeDarkSurfaceTone(tone: DarkSurfaceTone) {
            stored = stored.copy(darkSurfaceTone = tone)
        }
        override fun writeDynamicColorEnabled(enabled: Boolean) {
            stored = stored.copy(dynamicColorEnabled = enabled)
        }
        override fun writePostHeaderEmphasis(emphasis: PostHeaderEmphasis) {
            stored = stored.copy(postHeaderEmphasis = emphasis)
        }
        override fun writeChristmasSweater(choice: Boolean?) {
            stored = stored.copy(christmasSweater = choice)
        }
        override fun writeThemeColorPreferences(preferences: ThemeColorPreferences) {
            colorWrites += preferences
            super.writeThemeColorPreferences(preferences)
        }
    }

    /** In-memory [StartScreenBootstrapStore] (#458) — same stance as the theme mirror above. */
    private val startScreenBootstrapStore = object : StartScreenBootstrapStore {
        var stored = StartScreenPreference()
        override fun read(): StartScreenPreference = stored
        override fun write(preference: StartScreenPreference) {
            stored = preference
        }
    }

    /** In-memory [NavBarLabelsBootstrapStore] (#1138) — same stance as the mirrors above; default true. */
    private val navBarLabelsBootstrapStore = object : NavBarLabelsBootstrapStore {
        var stored = true
        override fun read(): Boolean = stored
        override fun write(enabled: Boolean) {
            stored = enabled
        }
    }

    @Before
    fun setUp() {
        themeBootstrapStore.stored = ThemeBootstrap()
        themeBootstrapStore.colorWrites.clear()
        startScreenBootstrapStore.stored = StartScreenPreference()
        navBarLabelsBootstrapStore.stored = true
        dataStore = PreferenceDataStoreFactory.create(
            produceFile = { tempFolder.newFile("user.preferences_pb") },
        )
        repository = DataStoreUserPreferencesRepository(
            dataStore = dataStore,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = dispatcher,
            externalScope = externalScope,
        )
    }

    @Test
    fun `preview dimensions are independent for all six direction and window width keys`() = runTest {
        assertTrue(repository.observeEditorPreviewPositions().first().isEmpty())
        val keys = EditorPreviewDirection.entries.flatMap { direction ->
            EditorPreviewWidthClass.entries.map { EditorPreviewKey(direction, it) }
        }
        assertEquals(6, keys.map { it.storageKey }.toSet().size)
        val positions = keys.mapIndexed { index, key -> key to 180f + index }.toMap()
        positions.forEach { (key, value) -> repository.setEditorPreviewPosition(key, value) }
        assertEquals(positions, repository.observeEditorPreviewPositions().first())
        positions.forEach { (key, value) ->
            assertEquals(value, dataStore.data.first()[floatPreferencesKey(key.storageKey)])
        }
        assertEquals("editor_preview_source_dp_vertical_compact", keys.first().storageKey)
        assertEquals("editor_preview_source_dp_horizontal_expanded", keys.last().storageKey)
    }

    @Test
    fun `corrupt preview dimensions are absent rather than breaking layout restoration`() = runTest {
        val keys = EditorPreviewWidthClass.entries.map {
            EditorPreviewKey(EditorPreviewDirection.Vertical, it)
        }
        dataStore.edit { prefs ->
            keys.zip(listOf(Float.NaN, -1f, Float.POSITIVE_INFINITY)).forEach { (key, value) ->
                prefs[floatPreferencesKey(key.storageKey)] = value
            }
        }
        assertTrue(repository.observeEditorPreviewPositions().first().isEmpty())
    }

    /**
     * #507 — observable contract: a preference write whose initiating coroutine is cancelled (a
     * settings sub-page popped right after a toggle, cancelling its `viewModelScope`) must still land,
     * because the commit runs on the injected application scope, not the caller's. Built on a paused
     * [StandardTestDispatcher] so the write is provably only *started* (dispatched onto the app scope,
     * caller suspended at `await`) — not yet committed — when the caller is cancelled. Deterministic
     * (no real time / threads): the assertion is the persisted value after the scheduler drains.
     */
    @Test
    fun `setter write lands even when the initiating coroutine is cancelled`() = runTest {
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val dataStoreScope = CoroutineScope(ioDispatcher + Job())
        val appScope = CoroutineScope(ioDispatcher + SupervisorJob())
        val survivalStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFolder.newFile("survival.preferences_pb") },
        )
        val survivalRepository = DataStoreUserPreferencesRepository(
            dataStore = survivalStore,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = ioDispatcher,
            externalScope = appScope,
        )

        // setFlagsAutoRefresh defaults to true; flip it to false from a cancellable caller scope.
        val callerScope = CoroutineScope(ioDispatcher + Job())
        callerScope.launch { survivalRepository.setFlagsAutoRefresh(false) }
        runCurrent() // caller dispatched the write onto appScope, then suspended on await — not committed
        callerScope.cancel() // the sub-page is popped before the commit completes
        advanceUntilIdle() // appScope (not the cancelled caller) drives the commit to completion

        assertFalse(survivalRepository.observeFlagsAutoRefresh().first())

        appScope.cancel()
        dataStoreScope.cancel()
    }

    @Test
    fun `cancelling the caller during a theme color write does not roll back the cache`() = runTest {
        val pausedDispatcher = StandardTestDispatcher(testScheduler)
        val dataStoreScope = CoroutineScope(pausedDispatcher + Job())
        val appScope = CoroutineScope(pausedDispatcher + SupervisorJob())
        val survivalStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFolder.newFile("theme-cancellation.preferences_pb") },
        )
        val survivalRepository = DataStoreUserPreferencesRepository(
            dataStore = survivalStore,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = pausedDispatcher,
            externalScope = appScope,
        )
        val desired = ThemeColorPreferences(
            accent = ThemeAccent.Preset(AccentPreset.BLUE),
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
        )
        val callerScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())

        // Seed a non-null stale value so the pre-fix rollback is directly observable from the cache
        // and cannot be masked by a subsequent disk read after the detached write completes.
        assertEquals(ThemeColorPreferences(), survivalRepository.observeThemeColorPreferences().first())
        callerScope.launch { survivalRepository.setThemeColorPreferences(desired) }
        assertEquals(desired, survivalRepository.observeThemeColorPreferences().first())
        assertEquals(ThemeColorPreferences(), themeBootstrapStore.read().colorPreferences)
        callerScope.cancel()

        assertEquals(
            "caller cancellation must not roll the optimistic cache back while the detached write continues",
            desired,
            survivalRepository.observeThemeColorPreferences().first(),
        )
        advanceUntilIdle()
        assertEquals(desired, themeBootstrapStore.read().colorPreferences)
        val freshRepository = DataStoreUserPreferencesRepository(
            dataStore = survivalStore,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = pausedDispatcher,
            externalScope = appScope,
        )
        assertEquals(
            "the detached write must also reach DataStore",
            desired,
            freshRepository.observeThemeColorPreferences().first(),
        )

        appScope.cancel()
        dataStoreScope.cancel()
    }

    @Test
    fun `empty store observes disabled proxy`() = runTest(dispatcher) {
        repository.observeProxyConfig().test {
            val config = awaitItem()
            assertFalse(config.enabled)
            assertFalse(config.isUsable)
            assertEquals("", config.host)
            assertEquals(null, config.port)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save trims host and username then persists usable proxy`() = runTest(dispatcher) {
        repository.saveProxyConfig(
            ProxyConfig(
                enabled = true,
                host = " proxy.local ",
                port = 8_080,
                username = " user ",
                password = "secret",
            ),
        )

        repository.observeProxyConfig().test {
            val config = awaitItem()
            assertTrue(config.enabled)
            assertTrue(config.isUsable)
            assertTrue(config.hasCredentials)
            assertEquals("proxy.local", config.host)
            assertEquals(8_080, config.port)
            assertEquals("user", config.username)
            assertEquals("secret", config.password)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `readProxyConfigForNetworkBootstrap returns persisted proxy synchronously`() = runTest(dispatcher) {
        repository.saveProxyConfig(
            ProxyConfig(
                enabled = true,
                host = "proxy.local",
                port = 3_128,
            ),
        )

        val config = repository.readProxyConfigForNetworkBootstrap()

        assertTrue(config.isUsable)
        assertEquals("proxy.local", config.host)
        assertEquals(3_128, config.port)
    }

    @Test
    fun `observeIgnoreTopicCache defaults to false on an empty store`() = runTest(dispatcher) {
        repository.observeIgnoreTopicCache().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setIgnoreTopicCache persists true and false independently of the proxy config`() = runTest(dispatcher) {
        // Seed a usable proxy first — we want to prove that flipping the topic-cache toggle
        // does NOT touch any proxy key. The two concerns share the same DataStore file but
        // must remain isolated; this is exactly the contract `setIgnoreTopicCache` advertises.
        repository.saveProxyConfig(
            ProxyConfig(
                enabled = true,
                host = "proxy.local",
                port = 8_080,
            ),
        )

        repository.setIgnoreTopicCache(true)
        repository.observeIgnoreTopicCache().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        val proxyAfterEnable = repository.readProxyConfigForNetworkBootstrap()
        assertTrue("proxy must stay enabled when toggling ignore-topic-cache", proxyAfterEnable.enabled)
        assertEquals("proxy.local", proxyAfterEnable.host)
        assertEquals(8_080, proxyAfterEnable.port)

        repository.setIgnoreTopicCache(false)
        repository.observeIgnoreTopicCache().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        val proxyAfterDisable = repository.readProxyConfigForNetworkBootstrap()
        assertTrue("proxy stays enabled after disabling ignore-topic-cache", proxyAfterDisable.enabled)
        assertEquals("proxy.local", proxyAfterDisable.host)
    }

    @Test
    fun `observeFlagsGroupByCategory defaults to true on an empty store`() = runTest(dispatcher) {
        // Grouped is the #179 default — an empty store must report `true`, not the boolean zero.
        repository.observeFlagsGroupByCategory().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsGroupByCategory persists false and true`() = runTest(dispatcher) {
        repository.setFlagsGroupByCategory(false)
        repository.observeFlagsGroupByCategory().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFlagsGroupByCategory(true)
        repository.observeFlagsGroupByCategory().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeFlagsHideReadCategories defaults to false on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsHideReadCategories().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsHideReadCategories persists true and false independently of the grouped pref`() = runTest(dispatcher) {
        repository.setFlagsGroupByCategory(false)

        repository.setFlagsHideReadCategories(true)
        repository.observeFlagsHideReadCategories().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // Flipping one Drapeaux pref must not disturb the other (distinct keys).
        repository.observeFlagsGroupByCategory().test {
            assertFalse("grouped pref must stay false", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFlagsHideReadCategories(false)
        repository.observeFlagsHideReadCategories().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeFlagsPerTabOverride defaults to false on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsPerTabOverride().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeFlagsViewSettings returns the global pair when the per-tab override is off`() = runTest(dispatcher) {
        // Global = flat + hide-read on; per-type values are set but must be IGNORED while the
        // override is off, so every tab resolves to the global pair.
        repository.setFlagsGroupByCategory(false)
        repository.setFlagsHideReadCategories(true)
        repository.setFlagsGroupByCategoryForType(FlagType.RED, true)
        repository.setFlagsHideReadCategoriesForType(FlagType.RED, false)

        repository.observeFlagsViewSettings(FlagType.RED).test {
            val settings = awaitItem()
            assertFalse("grouped must reflect the global value, not the RED override", settings.groupByCategory)
            assertTrue("hide-read must reflect the global value, not the RED override", settings.hideReadCategories)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeFlagsViewSettings reads per-type values, falling back to global per toggle`() = runTest(dispatcher) {
        repository.setFlagsPerTabOverride(true)
        // Global defaults: grouped on, hide-read off.
        // CYAN customises ONLY grouped (off); its hide-read must fall back to the global false.
        repository.setFlagsGroupByCategoryForType(FlagType.CYAN, false)
        // RED customises ONLY hide-read (on); its grouped must fall back to the global true.
        repository.setFlagsHideReadCategoriesForType(FlagType.RED, true)

        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            val cyan = awaitItem()
            assertFalse("CYAN grouped is its own override", cyan.groupByCategory)
            assertFalse("CYAN hide-read falls back to the global false", cyan.hideReadCategories)
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeFlagsViewSettings(FlagType.RED).test {
            val red = awaitItem()
            assertTrue("RED grouped falls back to the global true", red.groupByCategory)
            assertTrue("RED hide-read is its own override", red.hideReadCategories)
            cancelAndIgnoreRemainingEvents()
        }
        // FAVORITE never customised anything → full global fallback.
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            val fav = awaitItem()
            assertTrue("FAVORITE grouped is the global default", fav.groupByCategory)
            assertFalse("FAVORITE hide-read is the global default", fav.hideReadCategories)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsGroupByCategoryForType is isolated per type`() = runTest(dispatcher) {
        repository.setFlagsPerTabOverride(true)
        repository.setFlagsGroupByCategoryForType(FlagType.CYAN, false)

        // CYAN is flat; RED keeps the global grouped default (its per-type key is unset).
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertFalse(awaitItem().groupByCategory)
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertTrue(awaitItem().groupByCategory)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unreadOnly defaults are type-aware on an empty store`() = runTest(dispatcher) {
        // #317: unreadOnly is always per-type with a type-aware default — CYAN (« Mes sujets »)
        // shows the actionable unread subset by default; RED / FAVORITE show everything.
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertTrue("CYAN defaults to unread-only", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertFalse("RED defaults to show all", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertFalse("FAVORITE defaults to show all", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsUnreadOnlyForType persists per type and ignores the per-tab override`() = runTest(dispatcher) {
        // unreadOnly is always per-type: it overrides the type-aware default regardless of the
        // layout per-tab override (which stays OFF here), and never leaks across types.
        repository.setFlagsUnreadOnlyForType(FlagType.CYAN, false)
        repository.setFlagsUnreadOnlyForType(FlagType.RED, true)

        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertFalse("CYAN flipped off overrides its true default", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertTrue("RED flipped on overrides its false default", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
        // FAVORITE untouched → still its type-aware default (false).
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertFalse("FAVORITE keeps its default, no cross-type leak", awaitItem().unreadOnly)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `markerStyle defaults to STRIPE on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(MarkerStyle.STRIPE, awaitItem().markerStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsMarkerStyle persists and round-trips PASTILLE then DOT for every tab`() = runTest(dispatcher) {
        // GLOBAL: written once, observed on any tab type.
        repository.setFlagsMarkerStyle(MarkerStyle.PASTILLE)
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertEquals(MarkerStyle.PASTILLE, awaitItem().markerStyle)
            cancelAndIgnoreRemainingEvents()
        }
        repository.setFlagsMarkerStyle(MarkerStyle.DOT)
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertEquals(MarkerStyle.DOT, awaitItem().markerStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt flags_marker_style value falls back to STRIPE instead of crashing`() = runTest(dispatcher) {
        // A value from an older build / manual edit that no longer maps to a MarkerStyle must not
        // crash observeFlagsViewSettings on MarkerStyle.valueOf — it degrades to STRIPE.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("flags_marker_style")] = "WAVY" }

        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(MarkerStyle.STRIPE, awaitItem().markerStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `row text defaults to the standard style and normal titles`() = runTest(dispatcher) {
        val settings = repository.observeFlagsViewSettings(FlagType.CYAN).first()
        assertEquals(ForumRowTextStyle.STANDARD, settings.textStyle)
        assertEquals(UnreadTitleWeight.NORMAL, settings.unreadTitles)
    }

    @Test
    fun `the old bold switch applies to every tab even with per-tab grouping`() = runTest(dispatcher) {
        dataStore.edit { it[booleanPreferencesKey("flags_unread_bold")] = true }
        repository.setFlagsGroupByCategoryForType(FlagType.RED, false)
        assertRowTextOnEveryTab(ForumRowTextStyle.STANDARD, UnreadTitleWeight.BOLD)
        repository.setFlagsTextStyle(ForumRowTextStyle.REDFACE1)
        assertRowTextOnEveryTab(ForumRowTextStyle.REDFACE1, UnreadTitleWeight.BOLD)
    }

    @Test
    fun `the old switch turned off keeps normal titles`() = runTest(dispatcher) {
        dataStore.edit { it[booleanPreferencesKey("flags_unread_bold")] = false }
        assertEquals(UnreadTitleWeight.NORMAL, repository.observeFlagsViewSettings(FlagType.RED).first().unreadTitles)
    }

    @Test
    fun `choosing normal retires the old bold switch for good`() = runTest(dispatcher) {
        val legacy = booleanPreferencesKey("flags_unread_bold")
        dataStore.edit { it[legacy] = true }
        repository.setFlagsUnreadTitles(UnreadTitleWeight.NORMAL)

        val saved = dataStore.data.first()
        assertNull(saved[legacy])
        assertEquals("NORMAL", saved[stringPreferencesKey("flags_unread_titles")])
        val reopened = repositoryWith(dataStore).observeFlagsViewSettings(FlagType.CYAN).first()
        assertEquals(UnreadTitleWeight.NORMAL, reopened.unreadTitles)
    }

    @Test
    fun `unknown row text values fall back to the standard style and the old switch`() = runTest(dispatcher) {
        dataStore.edit {
            it[stringPreferencesKey("flags_text_style")] = "UNKNOWN"
            it[stringPreferencesKey("flags_unread_titles")] = "UNKNOWN"
        }
        val settings = repository.observeFlagsViewSettings(FlagType.FAVORITE)
        assertEquals(ForumRowTextStyle.STANDARD, settings.first().textStyle)
        assertEquals(UnreadTitleWeight.NORMAL, settings.first().unreadTitles)

        dataStore.edit { it[booleanPreferencesKey("flags_unread_bold")] = true }
        assertEquals(UnreadTitleWeight.BOLD, settings.first().unreadTitles)
        dataStore.edit { it[stringPreferencesKey("flags_unread_titles")] = "MEDIUM" }
        assertEquals(UnreadTitleWeight.MEDIUM, settings.first().unreadTitles)
    }

    @Test
    fun `row text choices persist independently of each other and per-tab grouping`() = runTest(dispatcher) {
        repository.setFlagsGroupByCategoryForType(FlagType.RED, false)
        repository.setFlagsTextStyle(ForumRowTextStyle.PROMINENT_TITLES)
        repository.setFlagsUnreadTitles(UnreadTitleWeight.MEDIUM)
        assertRowTextOnEveryTab(ForumRowTextStyle.PROMINENT_TITLES, UnreadTitleWeight.MEDIUM)

        repository.setFlagsUnreadTitles(UnreadTitleWeight.BOLD)
        repository.setFlagsTextStyle(ForumRowTextStyle.REDFACE1)
        assertEquals("REDFACE1", dataStore.data.first()[stringPreferencesKey("flags_text_style")])
        assertRowTextOnEveryTab(ForumRowTextStyle.REDFACE1, UnreadTitleWeight.BOLD)
    }

    private suspend fun assertRowTextOnEveryTab(style: ForumRowTextStyle, weight: UnreadTitleWeight) {
        for (perTab in listOf(false, true)) {
            repository.setFlagsPerTabOverride(perTab)
            for (type in FlagType.entries) {
                val settings = repository.observeFlagsViewSettings(type).first()
                assertEquals("$type perTab=$perTab", style, settings.textStyle)
                assertEquals("$type perTab=$perTab", weight, settings.unreadTitles)
            }
        }
    }

    @Test
    fun `markerBorder defaults to false on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(false, awaitItem().markerBorder)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsMarkerBorder persists and round-trips for every tab`() = runTest(dispatcher) {
        // #690 GLOBAL: written once, observed on any tab type.
        repository.setFlagsMarkerBorder(true)
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertEquals(true, awaitItem().markerBorder)
            cancelAndIgnoreRemainingEvents()
        }
        repository.setFlagsMarkerBorder(false)
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertEquals(false, awaitItem().markerBorder)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `singleLineTitle defaults to false on an empty store`() = runTest(dispatcher) {
        // #603 GLOBAL: titles wrap to 2 lines by default; the single-line ellipsis is the opt-in.
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(false, awaitItem().singleLineTitle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsSingleLineTitle persists and round-trips for every tab`() = runTest(dispatcher) {
        // #603 GLOBAL: written once, observed on any tab type.
        repository.setFlagsSingleLineTitle(true)
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertEquals(true, awaitItem().singleLineTitle)
            cancelAndIgnoreRemainingEvents()
        }
        repository.setFlagsSingleLineTitle(false)
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertEquals(false, awaitItem().singleLineTitle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `showLoadingBar defaults to true on an empty store`() = runTest(dispatcher) {
        // #728 GLOBAL: the thin top loading bar is shown by default (opt-out).
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(true, awaitItem().showLoadingBar)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsShowLoadingBar persists and round-trips for every tab`() = runTest(dispatcher) {
        // #728 GLOBAL: written once, observed on any tab type.
        repository.setFlagsShowLoadingBar(false)
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertEquals(false, awaitItem().showLoadingBar)
            cancelAndIgnoreRemainingEvents()
        }
        repository.setFlagsShowLoadingBar(true)
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertEquals(true, awaitItem().showLoadingBar)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `avatar appearance defaults to borderless on an empty store`() = runTest(dispatcher) {
        // #718 GLOBAL: borderless by default (the #603/#665 look).
        repository.observeAvatarAppearance().test {
            val appearance = awaitItem()
            assertEquals(false, appearance.border)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setAvatarBorder persists and round-trips`() = runTest(dispatcher) {
        // #718 GLOBAL: a single key, surfaced as the bundled AvatarAppearance (border only since #718).
        repository.setAvatarBorder(true)
        repository.observeAvatarAppearance().test {
            val appearance = awaitItem()
            assertEquals(true, appearance.border)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `plusLusIndicatorStyle defaults to Ring on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(PlusLusIndicatorStyle.Ring, awaitItem().plusLusIndicatorStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsPlusLusIndicatorStyle persists and round-trips Ring then Eye for every tab`() =
        runTest(dispatcher) {
            // #661 GLOBAL: written once, observed on any tab type.
            repository.setFlagsPlusLusIndicatorStyle(PlusLusIndicatorStyle.Ring)
            repository.observeFlagsViewSettings(FlagType.RED).test {
                assertEquals(PlusLusIndicatorStyle.Ring, awaitItem().plusLusIndicatorStyle)
                cancelAndIgnoreRemainingEvents()
            }
            repository.setFlagsPlusLusIndicatorStyle(PlusLusIndicatorStyle.Eye)
            repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
                assertEquals(PlusLusIndicatorStyle.Eye, awaitItem().plusLusIndicatorStyle)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `corrupt flags_plus_lus_indicator_style value falls back to Ring instead of crashing`() =
        runTest(dispatcher) {
            // An unknown value from an older build / manual edit must not crash
            // observeFlagsViewSettings on PlusLusIndicatorStyle.valueOf — it degrades to Ring (default).
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey("flags_plus_lus_indicator_style")] = "STAR"
            }

            repository.observeFlagsViewSettings(FlagType.CYAN).test {
                assertEquals(PlusLusIndicatorStyle.Ring, awaitItem().plusLusIndicatorStyle)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `flagGlyphStyle defaults to Flag on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(FlagGlyphStyle.Flag, awaitItem().flagGlyphStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsGlyphStyle persists and round-trips Dot then Flag for every tab`() =
        runTest(dispatcher) {
            // #603/#665 GLOBAL: written once, observed on any tab type.
            repository.setFlagsGlyphStyle(FlagGlyphStyle.Dot)
            repository.observeFlagsViewSettings(FlagType.RED).test {
                assertEquals(FlagGlyphStyle.Dot, awaitItem().flagGlyphStyle)
                cancelAndIgnoreRemainingEvents()
            }
            repository.setFlagsGlyphStyle(FlagGlyphStyle.Flag)
            repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
                assertEquals(FlagGlyphStyle.Flag, awaitItem().flagGlyphStyle)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `corrupt flags_glyph_style value falls back to Flag instead of crashing`() =
        runTest(dispatcher) {
            // An unknown value from an older build / manual edit must not crash
            // observeFlagsViewSettings on FlagGlyphStyle.valueOf — it degrades to Flag.
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey("flags_glyph_style")] = "SQUARE"
            }

            repository.observeFlagsViewSettings(FlagType.CYAN).test {
                assertEquals(FlagGlyphStyle.Flag, awaitItem().flagGlyphStyle)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `categoryBandStyle defaults to MINIMAL on an empty store`() = runTest(dispatcher) {
        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(CategoryBandStyle.MINIMAL, awaitItem().categoryBandStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFlagsCategoryBandStyle persists and round-trips SOFT then BULLET for every tab`() = runTest(dispatcher) {
        // GLOBAL: written once, observed on any tab type.
        repository.setFlagsCategoryBandStyle(CategoryBandStyle.SOFT)
        repository.observeFlagsViewSettings(FlagType.RED).test {
            assertEquals(CategoryBandStyle.SOFT, awaitItem().categoryBandStyle)
            cancelAndIgnoreRemainingEvents()
        }
        repository.setFlagsCategoryBandStyle(CategoryBandStyle.BULLET)
        repository.observeFlagsViewSettings(FlagType.FAVORITE).test {
            assertEquals(CategoryBandStyle.BULLET, awaitItem().categoryBandStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt flags_category_band_style value falls back to MINIMAL instead of crashing`() = runTest(dispatcher) {
        // A value from an older build / manual edit that no longer maps to a CategoryBandStyle must
        // not crash observeFlagsViewSettings on CategoryBandStyle.valueOf — it degrades to MINIMAL.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("flags_category_band_style")] = "RAINBOW" }

        repository.observeFlagsViewSettings(FlagType.CYAN).test {
            assertEquals(CategoryBandStyle.MINIMAL, awaitItem().categoryBandStyle)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeThemeMode defaults to SYSTEM on an empty store`() = runTest(dispatcher) {
        // #286 — SYSTEM is the default (follow the OS), never the enum's first ordinal.
        repository.observeThemeMode().test {
            assertEquals(ThemeMode.SYSTEM, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setThemeMode persists and round-trips DARK then LIGHT`() = runTest(dispatcher) {
        repository.setThemeMode(ThemeMode.DARK)
        repository.observeThemeMode().test {
            assertEquals(ThemeMode.DARK, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setThemeMode(ThemeMode.LIGHT)
        repository.observeThemeMode().test {
            assertEquals(ThemeMode.LIGHT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt theme_mode value falls back to SYSTEM instead of crashing`() = runTest(dispatcher) {
        // A value from an older build / manual edit that no longer maps to a ThemeMode must not
        // crash observeThemeMode on ThemeMode.valueOf — it degrades to SYSTEM.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("theme_mode")] = "PURPLE" }

        repository.observeThemeMode().test {
            assertEquals(ThemeMode.SYSTEM, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setThemeMode mirrors the value into the bootstrap store`() = runTest(dispatcher) {
        // #386 — the synchronous cold-start mirror must follow every theme write.
        repository.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, themeBootstrapStore.read().themeMode)

        repository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, themeBootstrapStore.read().themeMode)
    }

    @Test
    fun `setThemeColorPreferences mirrors AMOLED without clobbering the mirrored theme mode`() = runTest(dispatcher) {
        repository.setThemeMode(ThemeMode.DARK)
        repository.setThemeColorPreferences(
            ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.AMOLED),
        )

        assertEquals(
            ThemeBootstrap(themeMode = ThemeMode.DARK, darkSurfaceTone = DarkSurfaceTone.AMOLED),
            themeBootstrapStore.read(),
        )
    }

    @Test
    fun `observing the theme backfills an empty mirror from the persisted value`() = runTest(dispatcher) {
        // #386 (Codex review) — users who picked their theme BEFORE the mirror existed must
        // converge on first observation, not keep flashing until they touch the setting again.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("theme_mode")] = ThemeMode.DARK.name }
        assertEquals(ThemeMode.SYSTEM, themeBootstrapStore.read().themeMode)

        repository.observeThemeMode().test {
            assertEquals(ThemeMode.DARK, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(ThemeMode.DARK, themeBootstrapStore.read().themeMode)
    }

    @Test
    fun `observeStartScreen defaults to the Drapeaux tab on an empty store`() = runTest(dispatcher) {
        repository.observeStartScreen().test {
            assertEquals(StartScreenPreference(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setStartScreen round-trips a Forum category and mirrors it (#458)`() = runTest(dispatcher) {
        val forumHardware = StartScreenPreference(StartScreenChoice.FORUM, forumCatId = 13)
        repository.setStartScreen(forumHardware)

        repository.observeStartScreen().test {
            assertEquals(forumHardware, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(forumHardware, startScreenBootstrapStore.read())
    }

    @Test
    fun `setStartScreen drops the category when the screen is not FORUM`() = runTest(dispatcher) {
        repository.setStartScreen(StartScreenPreference(StartScreenChoice.FORUM, forumCatId = 13))
        repository.setStartScreen(StartScreenPreference(StartScreenChoice.MESSAGES, forumCatId = 13))

        repository.observeStartScreen().test {
            // The stale category id must not resurface on a later FLAGS/MESSAGES read.
            assertEquals(StartScreenPreference(StartScreenChoice.MESSAGES), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt start_screen value falls back to FLAGS instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("start_screen")] = "DESKTOP" }

        repository.observeStartScreen().test {
            assertEquals(StartScreenPreference(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observing the start screen backfills an empty mirror from the persisted value`() = runTest(dispatcher) {
        // #458 — same convergence contract as the theme mirror (#386).
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("start_screen")] = StartScreenChoice.MESSAGES.name
        }
        assertEquals(StartScreenPreference(), startScreenBootstrapStore.read())

        repository.observeStartScreen().test {
            assertEquals(StartScreenPreference(StartScreenChoice.MESSAGES), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(StartScreenPreference(StartScreenChoice.MESSAGES), startScreenBootstrapStore.read())
    }

    @Test
    fun `theme color preferences default to RF1 gray rose material surfaces without dynamic colour`() =
        runTest(dispatcher) {
            repository.observeThemeColorPreferences().test {
                assertEquals(ThemeColorPreferences(), awaitItem())
                assertEquals(PostHeaderEmphasis.SUBTLE, themeBootstrapStore.read().postHeaderEmphasis)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `legacy red accent key is read as a preset theme accent`() = runTest(dispatcher) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("accent_color")] = AccentPreset.ROUGE_REDFACE1.name
        }

        repository.observeThemeColorPreferences().test {
            assertEquals(
                ThemeColorPreferences(
                    accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1),
                ),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `legacy AMOLED key is read as AMOLED dark surface tone`() = runTest(dispatcher) {
        dataStore.edit { prefs ->
            prefs[booleanPreferencesKey("amoled_enabled")] = true
        }

        repository.observeThemeColorPreferences().test {
            assertEquals(
                ThemeColorPreferences(
                    darkSurfaceTone = DarkSurfaceTone.AMOLED,
                ),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `dark tone reads tolerate old and malformed data and respect changes made during a downgrade`() =
        runTest(dispatcher) {
            val tone = stringPreferencesKey("dark_surface_tone")
            val amoled = booleanPreferencesKey("amoled_enabled")
            suspend fun readTone() = newRepository().observeThemeColorPreferences().first().darkSurfaceTone

            dataStore.edit { it[amoled] = false }
            assertEquals(DarkSurfaceTone.MaterialTinted, readTone())
            dataStore.edit {
                it.remove(amoled)
                it[tone] = "ADJUSTABLE:0:1"
            }
            assertEquals(DarkSurfaceTone.Adjustable(0, true), readTone())
            dataStore.edit { it[amoled] = false }
            assertEquals(DarkSurfaceTone.MaterialTinted, readTone())
            dataStore.edit {
                it[tone] = "ADJUSTABLE:18:0"
                it[amoled] = true
            }
            assertEquals(DarkSurfaceTone.Amoled, readTone())
            dataStore.edit { it[tone] = "ADJUSTABLE:35:1" }
            assertEquals(DarkSurfaceTone.Amoled, readTone())
            dataStore.edit { it[intPreferencesKey("dark_surface_tone")] = 18 }
            assertEquals(DarkSurfaceTone.Amoled, readTone())
            dataStore.edit {
                it.remove(amoled)
                it[tone] = "ADJUSTABLE:18:2"
            }
            assertEquals(DarkSurfaceTone.MaterialTinted, readTone())
            dataStore.edit {
                it[stringPreferencesKey("amoled_enabled")] = "true"
                it[tone] = "ADJUSTABLE:18:1"
            }
            assertEquals(DarkSurfaceTone.Adjustable(18, true), readTone())
        }

    @Test
    fun `each dark tone write replaces both keys and survives repository recreation`() = runTest(dispatcher) {
        suspend fun assertStored(tone: DarkSurfaceTone, encoded: String, amoled: Boolean) {
            val preferences = ThemeColorPreferences(darkSurfaceTone = tone)
            repository.setThemeColorPreferences(preferences)
            val stored = dataStore.data.first()
            assertEquals(encoded, stored[stringPreferencesKey("dark_surface_tone")])
            assertEquals(amoled, stored[booleanPreferencesKey("amoled_enabled")])
            assertEquals(preferences, themeBootstrapStore.read().colorPreferences)
            assertEquals(preferences, newRepository().observeThemeColorPreferences().first())
        }

        assertStored(DarkSurfaceTone.Adjustable(0, true), "ADJUSTABLE:0:1", true)
        assertStored(DarkSurfaceTone.Adjustable(34, false), "ADJUSTABLE:34:0", false)
        assertStored(DarkSurfaceTone.Amoled, "AMOLED", true)
        assertStored(DarkSurfaceTone.MaterialTinted, "MATERIAL_TINTED", false)
    }

    private fun newRepository() = DataStoreUserPreferencesRepository(
        dataStore = dataStore,
        themeBootstrapStore = themeBootstrapStore,
        startScreenBootstrapStore = startScreenBootstrapStore,
        navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
        ioDispatcher = dispatcher,
        externalScope = externalScope,
    )

    @Test
    fun `the sweater worn in 0771 is kept, its stored false is not a choice`() = runTest(dispatcher) {
        dataStore.edit { it[booleanPreferencesKey("christmas_sweater")] = false }
        assertNull(newRepository().observeThemeColorPreferences().first().christmasSweater)

        dataStore.edit { it[booleanPreferencesKey("christmas_sweater")] = true }
        assertEquals(true, newRepository().observeThemeColorPreferences().first().christmasSweater)
    }

    @Test
    fun `changing another colour does not record a sweater choice, and a refusal is kept`() = runTest(dispatcher) {
        repository.setThemeColorPreferences(ThemeColorPreferences(dynamicColorEnabled = true))
        assertNull(dataStore.data.first()[booleanPreferencesKey("christmas_sweater_choice")])

        repository.setThemeColorPreferences(ThemeColorPreferences(christmasSweater = false))
        assertEquals(false, dataStore.data.first()[booleanPreferencesKey("christmas_sweater_choice")])
        assertEquals(false, themeBootstrapStore.read().christmasSweater)
    }

    @Test
    fun `custom RGB theme accent persists with surface tone and dynamic colour`() = runTest(dispatcher) {
        val preferences = ThemeColorPreferences(
            accent = ThemeAccent.Custom(rgb = 0x123456),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = true,
            postHeaderEmphasis = PostHeaderEmphasis.VIVID,
            christmasSweater = true,
        )

        repository.setThemeColorPreferences(preferences)

        repository.observeThemeColorPreferences().test {
            assertEquals(preferences, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(preferences, themeBootstrapStore.read().colorPreferences)
        assertEquals(
            PostHeaderEmphasis.VIVID.name,
            dataStore.data.first()[stringPreferencesKey("post_header_emphasis")],
        )
    }

    @Test
    fun `bootstrap mirror is written only after the DataStore commit succeeds`() = runTest(dispatcher) {
        val gatedStore = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gatedStore)
        val desired = ThemeColorPreferences(
            accent = ThemeAccent.Custom(rgb = 0x123456),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = true,
            postHeaderEmphasis = PostHeaderEmphasis.VIVID,
        )

        repo.observeThemeColorPreferences().test {
            assertEquals(ThemeColorPreferences(), awaitItem())
            val write = launch { repo.setThemeColorPreferences(desired) }
            gatedStore.commitStarted.await()

            assertEquals(desired, awaitItem())
            assertEquals(ThemeColorPreferences(), themeBootstrapStore.read().colorPreferences)
            assertTrue(themeBootstrapStore.colorWrites.isEmpty())
            assertFalse(write.isCompleted)

            gatedStore.finishCommit.complete(Unit)
            write.join()

            assertEquals(desired, themeBootstrapStore.read().colorPreferences)
            assertEquals(listOf(desired), themeBootstrapStore.colorWrites)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed commit leaves the bootstrap mirror on the last confirmed value`() = runTest(dispatcher) {
        val confirmed = ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE))
        repository.setThemeColorPreferences(confirmed)
        val gatedStore = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gatedStore)
        val desired = confirmed.copy(darkSurfaceTone = DarkSurfaceTone.AMOLED)
        val failure = IOException("Disk full")

        repo.observeThemeColorPreferences().test {
            assertEquals(confirmed, awaitItem())
            val write = async { runCatching { repo.setThemeColorPreferences(desired) } }
            gatedStore.commitStarted.await()

            assertEquals(desired, awaitItem())
            assertEquals(confirmed, themeBootstrapStore.read().colorPreferences)
            assertEquals(listOf(confirmed), themeBootstrapStore.colorWrites)

            gatedStore.finishCommit.completeExceptionally(failure)
            // Coroutine stacktrace recovery hands back a copy, so compare type and message.
            val thrown = write.await().exceptionOrNull()
            assertTrue(thrown is IOException)
            assertEquals(failure.message, thrown?.message)

            assertEquals(confirmed, awaitItem())
            assertEquals(confirmed, themeBootstrapStore.read().colorPreferences)
            assertEquals(listOf(confirmed), themeBootstrapStore.colorWrites)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `two failed overlapping writes restore the confirmed bundle in all three stores`() = runTest(dispatcher) {
        val confirmed = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(18, true))
        repository.setThemeColorPreferences(confirmed)
        val gated = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gated)
        val first = confirmed.copy(darkSurfaceTone = DarkSurfaceTone.Adjustable(19, true))
        val second = confirmed.copy(darkSurfaceTone = DarkSurfaceTone.Adjustable(20, true))

        repo.observeThemeColorPreferences().test {
            assertEquals(confirmed, awaitItem())
            val a = async { runCatching { repo.setThemeColorPreferences(first) } }
            gated.commitStarted.await()
            assertEquals(first, awaitItem())
            val b = async { runCatching { repo.setThemeColorPreferences(second) } }
            assertEquals(second, awaitItem())
            gated.finishCommit.completeExceptionally(IOException("Disk full"))
            assertTrue(a.await().exceptionOrNull() is IOException)
            assertTrue(b.await().exceptionOrNull() is IOException)
            assertEquals(confirmed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(confirmed, repo.observeThemeColorPreferences().first())
        assertEquals(confirmed, themeBootstrapStore.read().colorPreferences)
        assertEquals(confirmed, newRepository().observeThemeColorPreferences().first())
    }

    @Test
    fun `a failed adjustable write rolls back the level and tint in both stores`() = runTest(dispatcher) {
        val confirmed = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(0, true))
        val desired = confirmed.copy(darkSurfaceTone = DarkSurfaceTone.Adjustable(18, false))
        repository.setThemeColorPreferences(confirmed)
        val gated = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gated)

        repo.observeThemeColorPreferences().test {
            assertEquals(confirmed, awaitItem())
            val write = async { runCatching { repo.setThemeColorPreferences(desired) } }
            gated.commitStarted.await()
            assertEquals(desired, awaitItem())
            gated.finishCommit.completeExceptionally(IOException("Disk full"))
            assertTrue(write.await().exceptionOrNull() is IOException)
            assertEquals(confirmed, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(confirmed), themeBootstrapStore.colorWrites)
        assertEquals(confirmed, themeBootstrapStore.read().colorPreferences)
        assertEquals(confirmed, newRepository().observeThemeColorPreferences().first())
    }

    @Test
    fun `hydration backfills the mirror once`() = runTest(dispatcher) {
        val confirmed = ThemeColorPreferences(
            accent = ThemeAccent.Custom(rgb = 0x123456),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = true,
            postHeaderEmphasis = PostHeaderEmphasis.VIVID,
        )
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("accent_color")] = "CUSTOM"
            prefs[intPreferencesKey("accent_custom_rgb")] = 0x123456
            prefs[stringPreferencesKey("light_surface_tone")] = LightSurfaceTone.WHITE.name
            prefs[booleanPreferencesKey("amoled_enabled")] = true
            prefs[booleanPreferencesKey("dynamic_color_enabled")] = true
            prefs[stringPreferencesKey("post_header_emphasis")] = PostHeaderEmphasis.VIVID.name
        }
        assertTrue(themeBootstrapStore.colorWrites.isEmpty())

        assertEquals(confirmed, repository.observeThemeColorPreferences().first())
        assertEquals(confirmed, themeBootstrapStore.read().colorPreferences)
        assertEquals(listOf(confirmed), themeBootstrapStore.colorWrites)

        repository.setThemeMode(ThemeMode.DARK)
        assertEquals(confirmed, repository.observeThemeColorPreferences().first())
        assertEquals(listOf(confirmed), themeBootstrapStore.colorWrites)
        assertEquals(ThemeMode.DARK, themeBootstrapStore.read().themeMode)
    }

    @Test
    fun `two downgrades changing the switch cannot resurrect an abandoned adjustable tone`() = runTest(dispatcher) {
        val toneKey = stringPreferencesKey("dark_surface_tone")
        val amoled = booleanPreferencesKey("amoled_enabled")
        suspend fun assertHydrated(tone: DarkSurfaceTone, encoded: String) {
            val colors = newRepository().observeThemeColorPreferences().first()
            assertEquals(tone, colors.darkSurfaceTone)
            val disk = dataStore.data.first()
            assertEquals(encoded, disk[toneKey])
            assertEquals(tone.amoledEnabled, disk[amoled])
            assertEquals(colors, themeBootstrapStore.read().colorPreferences)
        }

        val initial = DarkSurfaceTone.Adjustable(18, true)
        repository.setThemeColorPreferences(ThemeColorPreferences(darkSurfaceTone = initial))
        assertHydrated(initial, "ADJUSTABLE:18:1")
        dataStore.edit { it[amoled] = true }
        assertHydrated(DarkSurfaceTone.Amoled, "AMOLED")
        dataStore.edit { it[amoled] = false }
        assertHydrated(DarkSurfaceTone.MaterialTinted, "MATERIAL_TINTED")
    }

    @Test
    fun `failed tone repair still displays and mirrors the legacy switch`() = runTest(dispatcher) {
        val initial = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(0, true))
        repository.setThemeColorPreferences(initial)
        dataStore.edit { it[booleanPreferencesKey("amoled_enabled")] = false }
        val gated = GatedCommitDataStore(dataStore)
        gated.finishCommit.completeExceptionally(IOException("Disk full"))

        val colors = repositoryWith(gated).observeThemeColorPreferences().first()
        assertTrue(gated.commitStarted.isCompleted)
        assertEquals(DarkSurfaceTone.MaterialTinted, colors.darkSurfaceTone)
        assertEquals(colors, themeBootstrapStore.read().colorPreferences)
        assertEquals("ADJUSTABLE:0:1", dataStore.data.first()[stringPreferencesKey("dark_surface_tone")])
    }

    @Test
    fun `an old failed write leaves a later identical choice alone`() = runTest(dispatcher) {
        fun grey(level: Int) = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(level, true))
        repository.setThemeColorPreferences(grey(18))
        val failFirst = CompletableDeferred<Unit>()
        var calls = 0
        val repo = repositoryWith(
            object : DataStore<Preferences> by dataStore {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                    if (calls++ > 0) return dataStore.updateData(transform)
                    failFirst.await()
                    throw IOException("Disk full")
                }
            },
        )
        assertEquals(grey(18), repo.observeThemeColorPreferences().first())

        val writes = listOf(19, 20, 19).map { level ->
            async { runCatching { repo.setThemeColorPreferences(grey(level)) } }.also { runCurrent() }
        }
        failFirst.complete(Unit)

        assertEquals(listOf(false, true, true), writes.map { it.await().isSuccess })
        assertEquals(grey(19), repo.observeThemeColorPreferences().first())
        assertEquals(grey(19), newRepository().observeThemeColorPreferences().first())
        assertEquals(grey(19), themeBootstrapStore.read().colorPreferences)
    }

    @Test
    fun `a failure after the caller left returns to the last saved choice`() = runTest(dispatcher) {
        fun grey(level: Int) = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(level, true))
        val fail = CompletableDeferred<Unit>()
        var failing = false
        val repo = repositoryWith(
            object : DataStore<Preferences> by dataStore {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                    if (!failing) return dataStore.updateData(transform)
                    fail.await()
                    throw IOException("Disk full")
                }
            },
        )
        repo.setThemeColorPreferences(grey(19))
        failing = true

        repo.observeThemeColorPreferences().test {
            assertEquals(grey(19), awaitItem())
            val caller = launch { repo.setThemeColorPreferences(grey(20)) }
            assertEquals(grey(20), awaitItem())
            caller.cancelAndJoin()
            fail.complete(Unit)
            assertEquals(grey(19), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `choices made while a failure rolls back survive it`() = runTest(dispatcher) {
        fun grey(level: Int) = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.Adjustable(level, true))
        var failing = true
        val repo = repositoryWith(
            object : DataStore<Preferences> by dataStore {
                override val data = flow {
                    if (failing) throw IOException("Disk unavailable")
                    emitAll(dataStore.data)
                }
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                    if (failing) throw IOException("Disk unavailable") else dataStore.updateData(transform)
            },
        )
        repo.observeThemeColorPreferences().first()
        val later = mutableListOf<Deferred<Unit>>()
        themeBootstrapStore.onRead = {
            themeBootstrapStore.onRead = {}
            failing = false
            // Undispatched: both choices must be visible before the rollback goes on.
            listOf(20, 19).forEach { level ->
                later += async(start = CoroutineStart.UNDISPATCHED) { repo.setThemeColorPreferences(grey(level)) }
            }
        }

        assertTrue(runCatching { repo.setThemeColorPreferences(grey(19)) }.isFailure)
        later.awaitAll()

        assertEquals(grey(19), repo.observeThemeColorPreferences().first())
        assertEquals(grey(19), newRepository().observeThemeColorPreferences().first())
    }

    @Test
    fun `a failed write after a failed first read returns to the mirror`() = runTest(dispatcher) {
        val mirrored = ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE))
        themeBootstrapStore.stored = ThemeBootstrap(accent = mirrored.accent)
        val desired = mirrored.copy(darkSurfaceTone = DarkSurfaceTone.Adjustable(19, true))
        val repo = repositoryWith(
            object : DataStore<Preferences> by dataStore {
                override val data = flow<Preferences> { throw IOException("Disk unavailable") }
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                    throw IOException("Disk unavailable")
            },
        )

        repo.observeThemeColorPreferences().test {
            assertEquals(mirrored, awaitItem())
            assertTrue(runCatching { repo.setThemeColorPreferences(desired) }.isFailure)
            assertEquals(mirrored, expectMostRecentItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `failed hydration falls back to the mirror without rewriting it`() = runTest(dispatcher) {
        val confirmed = ThemeBootstrap(accent = ThemeAccent.Preset(AccentPreset.BLUE))
        themeBootstrapStore.stored = confirmed
        val failingStore = object : DataStore<Preferences> by dataStore {
            override val data = flow<Preferences> { throw IOException("Disk unavailable") }
        }

        val colors = repositoryWith(failingStore).observeThemeColorPreferences().first()

        assertEquals(confirmed.colorPreferences, colors)
        assertEquals(confirmed, themeBootstrapStore.read())
        assertTrue(themeBootstrapStore.colorWrites.isEmpty())
    }

    @Test
    fun `two rapid theme colour writes are cache-visible before commit and persist last-wins`() = runTest {
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val dataStoreScope = CoroutineScope(ioDispatcher + Job())
        val appScope = CoroutineScope(ioDispatcher + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFolder.newFile("theme_color_ordering.preferences_pb") },
        )
        val repo = DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = ioDispatcher,
            externalScope = appScope,
        )
        val first = ThemeColorPreferences(
            accent = ThemeAccent.Custom(rgb = 0x123456),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = false,
            postHeaderEmphasis = PostHeaderEmphasis.VIVID,
        )
        val second = ThemeColorPreferences(
            accent = ThemeAccent.Preset(AccentPreset.BLUE),
            lightSurfaceTone = LightSurfaceTone.MATERIAL_TINTED,
            darkSurfaceTone = DarkSurfaceTone.MATERIAL_TINTED,
            dynamicColorEnabled = true,
            postHeaderEmphasis = PostHeaderEmphasis.SUBTLE,
        )

        val callers = CoroutineScope(ioDispatcher + Job())
        callers.launch { repo.setThemeColorPreferences(first) }
        callers.launch { repo.setThemeColorPreferences(second) }
        runCurrent()

        assertEquals(second, repo.observeThemeColorPreferences().first())

        advanceUntilIdle()

        val fresh = DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = ioDispatcher,
            externalScope = appScope,
        )
        assertEquals(second, fresh.observeThemeColorPreferences().first())
        assertEquals(second, themeBootstrapStore.read().colorPreferences)

        callers.cancel()
        appScope.cancel()
        dataStoreScope.cancel()
    }

    @Test
    fun `preset accent write removes a stale custom RGB value`() = runTest(dispatcher) {
        repository.setThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0xFF00FF)),
        )
        repository.setThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.GREEN)),
        )

        repository.observeThemeColorPreferences().test {
            assertEquals(
                ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.GREEN)),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(null, dataStore.data.first()[intPreferencesKey("accent_custom_rgb")])
    }

    @Test
    fun `preset accent ignores stale custom RGB data`() = runTest(dispatcher) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("accent_color")] = AccentPreset.BLUE.name
            prefs[intPreferencesKey("accent_custom_rgb")] = 0xFF00FF
        }

        repository.observeThemeColorPreferences().test {
            assertEquals(
                ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE)),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unknown colour preference values fall back to defaults`() = runTest(dispatcher) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("accent_color")] = "MAGENTA"
            prefs[stringPreferencesKey("light_surface_tone")] = "PAPER"
            prefs[stringPreferencesKey("post_header_emphasis")] = "LOUD"
        }

        repository.observeThemeColorPreferences().test {
            assertEquals(ThemeColorPreferences(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `always ask link app defaults false and round-trips true then false`() = runTest(dispatcher) {
        repository.observeAlwaysAskLinkApp().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setAlwaysAskLinkApp(true)
        repository.observeAlwaysAskLinkApp().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setAlwaysAskLinkApp(false)
        repository.observeAlwaysAskLinkApp().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeTopicTopBarAutoHide defaults to false then persists true and false`() = runTest(dispatcher) {
        repository.observeTopicTopBarAutoHide().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicTopBarAutoHide(true)
        repository.observeTopicTopBarAutoHide().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicTopBarAutoHide(false)
        repository.observeTopicTopBarAutoHide().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeTopicPageFabs defaults to true then persists false and true`() = runTest(dispatcher) {
        // #383 — the ‹/› cluster is the historical behaviour; hiding it is the opt-out.
        repository.observeTopicPageFabs().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicPageFabs(false)
        repository.observeTopicPageFabs().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicPageFabs(true)
        repository.observeTopicPageFabs().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unanswered poll expansion defaults false and round-trips the exact key`() =
        runTest(dispatcher) {
            val key = booleanPreferencesKey("topic_unanswered_polls_expanded")
            repository.observeTopicUnansweredPollsExpanded().test {
                assertFalse(awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            repository.setTopicUnansweredPollsExpanded(true)
            assertEquals(true, dataStore.data.first()[key])
            repository.observeTopicUnansweredPollsExpanded().test {
                assertTrue(awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            dataStore.edit { prefs -> prefs[key] = false }
            repository.observeTopicUnansweredPollsExpanded().test {
                assertFalse(awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `observeFoldLongQuotes defaults to true then persists false and true`() = runTest(dispatcher) {
        // #332 — the long-quote fold is the historical behaviour; disabling it is the opt-out.
        repository.observeFoldLongQuotes().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFoldLongQuotes(false)
        repository.observeFoldLongQuotes().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFoldLongQuotes(true)
        repository.observeFoldLongQuotes().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeTopicFullWidthPosts defaults to false then persists true and false`() = runTest(dispatcher) {
        // #884 — the card inset is the historical layout; full-width posts are the opt-in.
        repository.observeTopicFullWidthPosts().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicFullWidthPosts(true)
        repository.observeTopicFullWidthPosts().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setTopicFullWidthPosts(false)
        repository.observeTopicFullWidthPosts().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `post action preferences persist independently`() = runTest(dispatcher) {
        repository.observePostActions().test {
            assertEquals(PostActionPreferences(), awaitItem())
            repository.setPostActionPlacement(PostActionPlacement.BOTH)
            assertEquals(PostActionPreferences(placement = PostActionPlacement.BOTH), awaitItem())
            repository.setPostActionFormat(PostActionFormat.ICONS)
            assertEquals(PostActionPreferences(PostActionPlacement.BOTH, PostActionFormat.ICONS), awaitItem())
            repository.setQuotesReplaceReply(false)
            assertEquals(
                PostActionPreferences(PostActionPlacement.BOTH, PostActionFormat.ICONS, quotesReplaceReply = false),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
        val preferences = dataStore.data.first()
        assertEquals("BOTH", preferences[stringPreferencesKey("post_action_placement")])
        assertEquals("ICONS", preferences[stringPreferencesKey("post_action_format")])
    }

    @Test
    fun `legacy post action defaults migrate on disk and survive another open`() = runTest(dispatcher) {
        assertPostActionMigration(legacy = null, expected = PostActionPreferences())
        assertPostActionMigration(legacy = false, expected = PostActionPreferences())
        assertPostActionMigration(
            legacy = true,
            expected = PostActionPreferences(PostActionPlacement.TOP, PostActionFormat.ICONS),
        )
    }

    @Test
    fun `migration preserves each new value in a partially migrated file`() = runTest(dispatcher) {
        assertPostActionMigration(
            legacy = true,
            placement = PostActionPlacement.BOTH,
            expected = PostActionPreferences(PostActionPlacement.BOTH, PostActionFormat.ICONS),
        )
        assertPostActionMigration(
            legacy = true,
            format = PostActionFormat.TEXT,
            expected = PostActionPreferences(PostActionPlacement.TOP, PostActionFormat.TEXT),
        )
    }

    private suspend fun assertPostActionMigration(
        legacy: Boolean?,
        expected: PostActionPreferences,
        placement: PostActionPlacement? = null,
        format: PostActionFormat? = null,
    ) {
        val file = tempFolder.newFolder().resolve("post_actions.preferences_pb")
        val legacyKey = booleanPreferencesKey("quote_actions_in_header")
        val placementKey = stringPreferencesKey("post_action_placement")
        val formatKey = stringPreferencesKey("post_action_format")
        withPostActionStore(file, migrate = false) { store ->
            store.edit {
                it[booleanPreferencesKey("unrelated_setting")] = true
                legacy?.let { value -> it[legacyKey] = value }
                placement?.let { value -> it[placementKey] = value.name }
                format?.let { value -> it[formatKey] = value.name }
            }
        }
        repeat(2) {
            withPostActionStore(file, migrate = true) { store ->
                assertEquals(expected, repositoryWith(store).observePostActions().first())
                val preferences = store.data.first()
                assertFalse(legacyKey in preferences)
                assertEquals(expected.placement.name, preferences[placementKey])
                assertEquals(expected.format.name, preferences[formatKey])
                assertEquals(true, preferences[booleanPreferencesKey("unrelated_setting")])
                assertFalse(PostActionPreferencesMigration.shouldMigrate(preferences))
            }
        }
    }

    private suspend fun withPostActionStore(
        file: File,
        migrate: Boolean,
        block: suspend (DataStore<Preferences>) -> Unit,
    ) {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(
            migrations = if (migrate) listOf(PostActionPreferencesMigration) else emptyList(),
            scope = CoroutineScope(dispatcher + job),
            produceFile = { file },
        )
        try {
            block(store)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun `EgoQuote defaults to true and persists independently from EgoPost`() = runTest(dispatcher) {
        assertTrue(repository.observeTopicEgoQuoteEnabled().first())
        assertTrue(repository.observeTopicEgoPostEnabled().first())

        repository.setTopicEgoQuoteEnabled(false)
        assertFalse(repository.observeTopicEgoQuoteEnabled().first())
        assertTrue(repository.observeTopicEgoPostEnabled().first())

        repository.setTopicEgoQuoteEnabled(true)
        assertTrue(repository.observeTopicEgoQuoteEnabled().first())
        assertTrue(repository.observeTopicEgoPostEnabled().first())
    }

    @Test
    fun `EgoPost defaults to true and persists independently from EgoQuote`() = runTest(dispatcher) {
        assertTrue(repository.observeTopicEgoQuoteEnabled().first())
        assertTrue(repository.observeTopicEgoPostEnabled().first())

        repository.setTopicEgoPostEnabled(false)
        assertTrue(repository.observeTopicEgoQuoteEnabled().first())
        assertFalse(repository.observeTopicEgoPostEnabled().first())

        repository.setTopicEgoPostEnabled(true)
        assertTrue(repository.observeTopicEgoQuoteEnabled().first())
        assertTrue(repository.observeTopicEgoPostEnabled().first())
    }

    @Test
    fun `observeShowScrollbar defaults to true then persists false and true`() = runTest(dispatcher) {
        // #105 — the reading scrollbar is the historical behaviour; disabling it is the opt-out.
        repository.observeShowScrollbar().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setShowScrollbar(false)
        repository.observeShowScrollbar().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setShowScrollbar(true)
        repository.observeShowScrollbar().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeNavBarLabels defaults to true then persists false and true`() = runTest(dispatcher) {
        // #666 — labels under the bottom-nav icons are the historical M3 behaviour; hiding them is the opt-out.
        repository.observeNavBarLabels().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setNavBarLabels(false)
        repository.observeNavBarLabels().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setNavBarLabels(true)
        repository.observeNavBarLabels().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setNavBarLabels mirrors the value into the bootstrap store`() = runTest(dispatcher) {
        // #1138 — the synchronous cold-start mirror must follow every nav-bar-labels write, so the
        // next cold start seeds the StateFlow from the stored value instead of the hard-coded true.
        repository.setNavBarLabels(false)
        assertFalse(navBarLabelsBootstrapStore.read())

        repository.setNavBarLabels(true)
        assertTrue(navBarLabelsBootstrapStore.read())
    }

    @Test
    fun `observing the nav bar labels backfills an empty mirror from the persisted value`() = runTest(dispatcher) {
        // #1138 — same convergence contract as the theme mirror (#386): a user who hid the labels
        // BEFORE the mirror existed has `false` in DataStore but the default `true` in the mirror.
        // The first observation must converge the mirror so the flash stops on the NEXT cold start.
        dataStore.edit { prefs -> prefs[booleanPreferencesKey("nav_bar_labels")] = false }
        assertTrue("precondition: the mirror still holds its default", navBarLabelsBootstrapStore.read())

        repository.observeNavBarLabels().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertFalse(navBarLabelsBootstrapStore.read())
    }

    @Test
    fun `observeFunnyEmptyState defaults to false then persists true and false`() = runTest(dispatcher) {
        // #662 — the sober style-A empty state is the default; the smiley wink is strictly opt-in.
        repository.observeFunnyEmptyState().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFunnyEmptyState(true)
        repository.observeFunnyEmptyState().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFunnyEmptyState(false)
        repository.observeFunnyEmptyState().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `scrolling to the top on topic return defaults to false and persists both values`() = runTest(dispatcher) {
        assertFalse(repository.observeFlagsScrollTopOnTopicReturn().first())

        repository.setFlagsScrollTopOnTopicReturn(true)
        assertTrue(repositoryWith(dataStore).observeFlagsScrollTopOnTopicReturn().first())

        repository.setFlagsScrollTopOnTopicReturn(false)
        assertFalse(repositoryWith(dataStore).observeFlagsScrollTopOnTopicReturn().first())
    }

    @Test
    fun `observeConfirmBeforePosting defaults to false then persists true and false`() = runTest(dispatcher) {
        // #312 — publishing stays one-tap by default; the guard is strictly opt-in.
        repository.observeConfirmBeforePosting().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setConfirmBeforePosting(true)
        repository.observeConfirmBeforePosting().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setConfirmBeforePosting(false)
        repository.observeConfirmBeforePosting().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeDebugBoundsOverlay defaults to false then persists true and false`() = runTest(dispatcher) {
        // #445 — the debug bounds overlay is opt-in (dev channel only); an empty store reports false.
        repository.observeDebugBoundsOverlay().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setDebugBoundsOverlay(true)
        repository.observeDebugBoundsOverlay().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setDebugBoundsOverlay(false)
        repository.observeDebugBoundsOverlay().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeHideSystemNavBar defaults to false then persists true and false`() = runTest(dispatcher) {
        // #518 — immersive mode is opt-in; an empty store keeps the system nav bar visible.
        repository.observeHideSystemNavBar().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setHideSystemNavBar(true)
        repository.observeHideSystemNavBar().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setHideSystemNavBar(false)
        repository.observeHideSystemNavBar().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeImmersiveBackButton defaults to true then persists false and true`() = runTest(dispatcher) {
        // #518 follow-up — default ON (only shown while immersive is active); an empty store reports true.
        repository.observeImmersiveBackButton().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImmersiveBackButton(false)
        repository.observeImmersiveBackButton().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImmersiveBackButton(true)
        repository.observeImmersiveBackButton().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeImmersiveNavBarReveal defaults to MANUAL then persists chosen modes`() = runTest(dispatcher) {
        // #518 follow-up — default MANUAL (swipe-only) on an empty store.
        repository.observeImmersiveNavBarReveal().test {
            assertEquals(ImmersiveNavBarReveal.MANUAL, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImmersiveNavBarReveal(ImmersiveNavBarReveal.AT_BOTTOM)
        repository.observeImmersiveNavBarReveal().test {
            assertEquals(ImmersiveNavBarReveal.AT_BOTTOM, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImmersiveNavBarReveal(ImmersiveNavBarReveal.ON_SCROLL_UP)
        repository.observeImmersiveNavBarReveal().test {
            assertEquals(ImmersiveNavBarReveal.ON_SCROLL_UP, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saving disabled proxy removes optional fields from effective config`() = runTest(dispatcher) {
        repository.saveProxyConfig(
            ProxyConfig(
                enabled = false,
                host = " ",
                port = null,
                username = " ",
                password = "",
            ),
        )

        val config = repository.readProxyConfigForNetworkBootstrap()

        assertFalse(config.enabled)
        assertFalse(config.isUsable)
        assertEquals("", config.host)
        assertEquals(null, config.port)
        assertEquals(null, config.username)
        assertEquals(null, config.password)
    }

    @Test
    fun `observeUploadProvider defaults to DIBERIE on an empty store`() = runTest(dispatcher) {
        // #459 — DIBERIE is the default (no auth, no Client-ID), never the enum's first ordinal alone.
        repository.observeUploadProvider().test {
            assertEquals(UploadProviderId.DIBERIE, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeEditorImageInsert defaults to REDUCED on an empty store`() = runTest(dispatcher) {
        // #459 PR-images follow-up — REDUCED is the default (the HFR "vignette cliquable").
        repository.observeEditorImageInsert().test {
            assertEquals(EditorImageInsert.REDUCED, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setEditorImageInsert persists and round-trips FULL then REDUCED`() = runTest(dispatcher) {
        repository.setEditorImageInsert(EditorImageInsert.FULL)
        repository.observeEditorImageInsert().test {
            assertEquals(EditorImageInsert.FULL, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setEditorImageInsert(EditorImageInsert.REDUCED)
        repository.observeEditorImageInsert().test {
            assertEquals(EditorImageInsert.REDUCED, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeImagePickerMode defaults to PHOTO_PICKER on an empty store`() = runTest(dispatcher) {
        repository.observeImagePickerMode().test {
            assertEquals(ImagePickerMode.PHOTO_PICKER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setImagePickerMode persists and round-trips all picker modes`() = runTest(dispatcher) {
        repository.setImagePickerMode(ImagePickerMode.DOCUMENT_PICKER)
        repository.observeImagePickerMode().test {
            assertEquals(ImagePickerMode.DOCUMENT_PICKER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImagePickerMode(ImagePickerMode.PHOTO_PICKER_GET_CONTENT)
        repository.observeImagePickerMode().test {
            assertEquals(ImagePickerMode.PHOTO_PICKER_GET_CONTENT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImagePickerMode(ImagePickerMode.PHOTO_PICKER)
        repository.observeImagePickerMode().test {
            assertEquals(ImagePickerMode.PHOTO_PICKER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt image_picker_mode value falls back to PHOTO_PICKER instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("image_picker_mode")] = "HOLODECK" }

        repository.observeImagePickerMode().test {
            assertEquals(ImagePickerMode.PHOTO_PICKER, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeWritingSurfacePreset defaults to FULL_EDITOR on an empty store`() = runTest(dispatcher) {
        // #951 — FULL_EDITOR is the default (the quick-reply sheet is experimental opt-in),
        // never the enum's first ordinal by chance.
        repository.observeWritingSurfacePreset().test {
            assertEquals(WritingSurfacePreset.FULL_EDITOR, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setWritingSurfacePreset persists and round-trips FULL_EDITOR then SHEET`() = runTest(dispatcher) {
        repository.setWritingSurfacePreset(WritingSurfacePreset.FULL_EDITOR)
        repository.observeWritingSurfacePreset().test {
            assertEquals(WritingSurfacePreset.FULL_EDITOR, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setWritingSurfacePreset(WritingSurfacePreset.SHEET)
        repository.observeWritingSurfacePreset().test {
            assertEquals(WritingSurfacePreset.SHEET, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt writing_surface_preset value falls back to FULL_EDITOR instead of crashing`() = runTest(dispatcher) {
        // An unknown value (older build / manual edit) must degrade to FULL_EDITOR, not crash valueOf.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("writing_surface_preset")] = "HOLODECK" }

        repository.observeWritingSurfacePreset().test {
            assertEquals(WritingSurfacePreset.FULL_EDITOR, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeDisplayDensity defaults to COMFORT on an empty store`() = runTest(dispatcher) {
        // #287 — COMFORT is the default (historical rhythm), never the enum's first ordinal by chance.
        repository.observeDisplayDensity().test {
            assertEquals(DisplayDensity.COMFORT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setUploadProvider persists and round-trips IMGUR then DIBERIE`() = runTest(dispatcher) {
        repository.setUploadProvider(UploadProviderId.IMGUR)
        repository.observeUploadProvider().test {
            assertEquals(UploadProviderId.IMGUR, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setUploadProvider(UploadProviderId.DIBERIE)
        repository.observeUploadProvider().test {
            assertEquals(UploadProviderId.DIBERIE, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setDisplayDensity persists and round-trips COMPACT then COMFORT`() = runTest(dispatcher) {
        repository.setDisplayDensity(DisplayDensity.COMPACT)
        repository.observeDisplayDensity().test {
            assertEquals(DisplayDensity.COMPACT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setDisplayDensity(DisplayDensity.COMFORT)
        repository.observeDisplayDensity().test {
            assertEquals(DisplayDensity.COMFORT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt upload_provider value falls back to DIBERIE instead of crashing`() = runTest(dispatcher) {
        // A value from an older build / manual edit that no longer maps to a UploadProviderId must
        // not crash observeUploadProvider on valueOf — it degrades to the DIBERIE default.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("upload_provider")] = "PHOTOBUCKET" }

        repository.observeUploadProvider().test {
            assertEquals(UploadProviderId.DIBERIE, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt display_density value falls back to COMFORT instead of crashing`() = runTest(dispatcher) {
        // An unknown value (older build / manual edit) must degrade to COMFORT, not crash valueOf.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("display_density")] = "ULTRA" }

        repository.observeDisplayDensity().test {
            assertEquals(DisplayDensity.COMFORT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `launcher icon defaults to CLASSIC and round-trips selectable values`() = runTest(dispatcher) {
        repository.observeAppLauncherIcon().test {
            assertEquals(AppLauncherIcon.CLASSIC, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        AppLauncherIcon.selectable.forEach { icon ->
            repository.setAppLauncherIcon(icon)
            repository.observeAppLauncherIcon().test {
                assertEquals(icon, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `retired launcher backgrounds read as CLASSIC without rewriting storage`() = runTest(dispatcher) {
        val key = stringPreferencesKey("app_launcher_icon")
        listOf("DARK", "ROSE", "RED").forEach { retired ->
            dataStore.edit { it[key] = retired }

            assertEquals(AppLauncherIcon.CLASSIC, repository.observeAppLauncherIcon().first())
            assertEquals(retired, dataStore.data.first()[key])
        }
    }

    @Test
    fun `corrupt app_launcher_icon value falls back to CLASSIC instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("app_launcher_icon")] = "BLUE" }

        repository.observeAppLauncherIcon().test {
            assertEquals(AppLauncherIcon.CLASSIC, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retired GIF preference is ignored and preserved for every stored value`() = runTest(dispatcher) {
        val key = stringPreferencesKey("media_display_profile")
        listOf("S", "M", "L", "XXL", "").forEach { stored ->
            dataStore.edit { it[key] = stored }
            assertEquals(PostImageMaxWidth.DEFAULT, repository.observePostImageMaxWidth().first())
            repository.setPostImageMaxWidth(PostImageMaxWidth.P100)
            assertEquals(PostImageMaxWidth.P100, repository.observePostImageMaxWidth().first())
            assertEquals(stored, dataStore.data.first()[key])
            repository.setPostImageMaxWidth(PostImageMaxWidth.DEFAULT)
        }
    }

    @Test
    fun `neighbour images default to unmetered and round trip every mode`() = runTest(dispatcher) {
        assertEquals(NeighbourImagePreload.UNMETERED, repository.observeNeighbourImagePreload().first())
        for (mode in NeighbourImagePreload.entries) {
            repository.setNeighbourImagePreload(mode)
            assertEquals(mode.name, dataStore.data.first()[stringPreferencesKey("neighbour_image_preload")])
            assertEquals(mode, repository.observeNeighbourImagePreload().first())
        }
        dataStore.edit { it[stringPreferencesKey("neighbour_image_preload")] = "unknown" }
        assertEquals(NeighbourImagePreload.UNMETERED, repository.observeNeighbourImagePreload().first())
    }

    @Test
    fun `a failed initial neighbour image read defaults to never`() = runTest(dispatcher) {
        val unreadable = object : DataStore<Preferences> by dataStore {
            override val data = flow<Preferences> { throw IOException("read failure") }
        }

        assertEquals(NeighbourImagePreload.NEVER, repositoryWith(unreadable).observeNeighbourImagePreload().first())
    }

    @Test
    fun `an unreadable neighbour image preference disables preloading even after always`() = runTest(dispatcher) {
        val unreadable = object : DataStore<Preferences> by dataStore {
            override val data = flow {
                val key = stringPreferencesKey("neighbour_image_preload")
                emit(preferencesOf(key to NeighbourImagePreload.ALWAYS.name))
                throw IOException("read failure")
            }
        }

        assertEquals(
            listOf(NeighbourImagePreload.ALWAYS, NeighbourImagePreload.NEVER),
            repositoryWith(unreadable).observeNeighbourImagePreload().toList(),
        )
    }

    @Test
    fun `observePostImageMaxWidth defaults to P95 on an empty store`() = runTest(dispatcher) {
        repository.observePostImageMaxWidth().test {
            assertEquals(PostImageMaxWidth.DEFAULT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setPostImageMaxWidth persists and round-trips every width`() = runTest(dispatcher) {
        PostImageMaxWidth.entries.forEach { width ->
            repository.setPostImageMaxWidth(width)
            repository.observePostImageMaxWidth().test {
                assertEquals(width, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `corrupt post_image_max_width value falls back to P95 instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("post_image_max_width")] = "P42" }

        repository.observePostImageMaxWidth().test {
            assertEquals(PostImageMaxWidth.DEFAULT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observePostImageCorners defaults to ROUNDED on an empty store`() = runTest(dispatcher) {
        repository.observePostImageCorners().test {
            assertEquals(PostImageCorners.DEFAULT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setPostImageCorners persists and round-trips every shape`() = runTest(dispatcher) {
        PostImageCorners.entries.forEach { corners ->
            repository.setPostImageCorners(corners)
            repository.observePostImageCorners().test {
                assertEquals(corners, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `corrupt post_image_corners value falls back to ROUNDED instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("post_image_corners")] = "CIRCLE" }

        repository.observePostImageCorners().test {
            assertEquals(PostImageCorners.DEFAULT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeSmileyPickerDecoration defaults to NONE on an empty store`() = runTest(dispatcher) {
        // #989 — no delimiter is the default; decoration stays opt-in and never changes thumbnail size.
        repository.observeSmileyPickerDecoration().test {
            assertEquals(SmileyPickerDecoration.NONE, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setSmileyPickerDecoration persists and round-trips OUTLINE then SEPARATORS then NONE`() =
        runTest(dispatcher) {
            repository.setSmileyPickerDecoration(SmileyPickerDecoration.OUTLINE)
            repository.observeSmileyPickerDecoration().test {
                assertEquals(SmileyPickerDecoration.OUTLINE, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            repository.setSmileyPickerDecoration(SmileyPickerDecoration.SEPARATORS)
            repository.observeSmileyPickerDecoration().test {
                assertEquals(SmileyPickerDecoration.SEPARATORS, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            repository.setSmileyPickerDecoration(SmileyPickerDecoration.NONE)
            repository.observeSmileyPickerDecoration().test {
                assertEquals(SmileyPickerDecoration.NONE, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `corrupt smiley_picker_decoration value falls back to NONE instead of crashing`() = runTest(dispatcher) {
        // #989 — an unknown value (older build / manual edit) must degrade to NONE, not crash valueOf.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("smiley_picker_decoration")] = "DOTTED" }

        repository.observeSmileyPickerDecoration().test {
            assertEquals(SmileyPickerDecoration.NONE, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt accent_color value falls back to ROSE instead of crashing`() = runTest(dispatcher) {
        // TU 2788511 — an unknown value (older build / manual edit) must degrade to ROSE, not crash valueOf.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("accent_color")] = "BOGUS" }

        repository.observeThemeColorPreferences().test {
            assertEquals(ThemeColorPreferences(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeImgurClientId defaults to empty then round-trips a trimmed value`() = runTest(dispatcher) {
        // #459 (option B) — empty means imgur is unconfigured; the value is stored trimmed.
        repository.observeImgurClientId().test {
            assertEquals("", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setImgurClientId("  abc123  ")
        repository.observeImgurClientId().test {
            assertEquals("abc123", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `observeFontScale defaults to M on an empty store`() = runTest(dispatcher) {
        repository.observeFontScale().test {
            assertEquals(FontScalePreference.M, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFontScale persists and round-trips S then L`() = runTest(dispatcher) {
        repository.setFontScale(FontScalePreference.S)
        repository.observeFontScale().test {
            assertEquals(FontScalePreference.S, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        repository.setFontScale(FontScalePreference.L)
        repository.observeFontScale().test {
            assertEquals(FontScalePreference.L, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `corrupt font_scale value falls back to M instead of crashing`() = runTest(dispatcher) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("font_scale")] = "XXL" }

        repository.observeFontScale().test {
            assertEquals(FontScalePreference.M, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `post line spacing defaults to normal and stores each preset by name`() = runTest(dispatcher) {
        val key = stringPreferencesKey("post_line_spacing")
        assertEquals(PostLineSpacing.NORMAL, repository.observePostLineSpacing().first())
        for (spacing in PostLineSpacing.entries) {
            repository.setPostLineSpacing(spacing)
            assertEquals(spacing.name, dataStore.data.first()[key])
            assertEquals(spacing, repository.observePostLineSpacing().first())
        }
        dataStore.edit { it[key] = "UNKNOWN" }
        assertEquals(PostLineSpacing.NORMAL, repository.observePostLineSpacing().first())
    }

    @Test
    fun `observeForumCategoryFlagFilter defaults to ALL on an empty store`() = runTest(dispatcher) {
        // #1132 — ALL is the default (the normal listing), never the enum's first ordinal by chance.
        repository.observeForumCategoryFlagFilter().test {
            assertEquals(CategoryFlagFilter.ALL, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setForumCategoryFlagFilter persists and round-trips all four values`() = runTest(dispatcher) {
        // #1132 — every value must round-trip, FAVORITES included (treated like the other three).
        for (filter in CategoryFlagFilter.entries) {
            repository.setForumCategoryFlagFilter(filter)
            repository.observeForumCategoryFlagFilter().test {
                assertEquals(filter, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `corrupt forum_category_flag_filter value falls back to ALL instead of crashing`() = runTest(dispatcher) {
        // An unknown value (older build / manual edit) must degrade to ALL, not crash valueOf.
        dataStore.edit { prefs -> prefs[stringPreferencesKey("forum_category_flag_filter")] = "STARRED" }

        repository.observeForumCategoryFlagFilter().test {
            assertEquals(CategoryFlagFilter.ALL, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `forum flag-filter reads come from the in-memory cache, not a divergent disk value`() = runTest(dispatcher) {
        // #1132 bug A — the cache is the in-memory source of truth. Once a value is set in-session, a
        // later reader (the next category's ViewModel) sees THAT value, even if the disk holds a
        // different one (e.g. an older value not yet overwritten by the async commit). Pre-fix, observe
        // mapped `dataStore.data` live and would return the disk value — this test would fail.
        repository.setForumCategoryFlagFilter(CategoryFlagFilter.READ)
        assertEquals(CategoryFlagFilter.READ, repository.observeForumCategoryFlagFilter().first())

        // Mutate the DISK directly to a different value behind the cache's back.
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("forum_category_flag_filter")] = CategoryFlagFilter.FAVORITES.name
        }

        // A fresh collector still returns the cached READ — the disk change is not re-read.
        assertEquals(CategoryFlagFilter.READ, repository.observeForumCategoryFlagFilter().first())
    }

    @Test
    fun `two rapid forum flag-filter writes are cache-visible before commit and persist last-wins`() = runTest {
        // #1132 bugs A+B — cache-first decouples the in-session read from the async disk commit, and
        // the last choice wins both in the cache and on disk. Built on a StandardTestDispatcher so the
        // disk commits are provably only STARTED (dispatched onto the app scope) — not committed —
        // after `runCurrent`, mirroring the #507 survival test's harness.
        val ioDispatcher = StandardTestDispatcher(testScheduler)
        val dataStoreScope = CoroutineScope(ioDispatcher + Job())
        val appScope = CoroutineScope(ioDispatcher + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFolder.newFile("forum_filter_ordering.preferences_pb") },
        )
        val repo = DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = ioDispatcher,
            externalScope = appScope,
        )

        // Two rapid choices, each on its own caller (mirrors two quick selectFlagFilter taps, each on
        // its own viewModelScope.launch). Their async disk commits stay queued on appScope.
        val callers = CoroutineScope(ioDispatcher + Job())
        callers.launch { repo.setForumCategoryFlagFilter(CategoryFlagFilter.READ) }
        callers.launch { repo.setForumCategoryFlagFilter(CategoryFlagFilter.FAVORITES) }
        runCurrent() // runs the SYNCHRONOUS cache updates; the disk commits are dispatched, not committed

        // In-session: a fresh collector already sees the last choice from the cache, with NO disk
        // commit yet. Pre-fix (observe mapped `dataStore.data`) this would read the empty disk → ALL.
        assertEquals(CategoryFlagFilter.FAVORITES, repo.observeForumCategoryFlagFilter().first())

        advanceUntilIdle() // let both queued disk commits run

        // Cross-restart: a fresh repository reading the same file cold sees the last choice on disk.
        val fresh = DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = ioDispatcher,
            externalScope = appScope,
        )
        assertEquals(CategoryFlagFilter.FAVORITES, fresh.observeForumCategoryFlagFilter().first())

        callers.cancel()
        appScope.cancel()
        dataStoreScope.cancel()
    }

    @Test
    fun `category layout defaults to expanded and round-trips four independent combinations`() = runTest(dispatcher) {
        assertFalse(repository.observeForumCategoryMenusCollapsed().first())
        assertFalse(repository.observeForumCategoryStickyTopicsCollapsed().first())
        repository.setForumCategoryFlagFilter(CategoryFlagFilter.FAVORITES)
        for (menus in listOf(false, true)) {
            for (sticky in listOf(false, true)) {
                repository.setForumCategoryMenusCollapsed(menus)
                repository.setForumCategoryStickyTopicsCollapsed(sticky)
                val fresh = repositoryWith(dataStore)
                assertEquals(menus, fresh.observeForumCategoryMenusCollapsed().first())
                assertEquals(sticky, fresh.observeForumCategoryStickyTopicsCollapsed().first())
                assertEquals(CategoryFlagFilter.FAVORITES, fresh.observeForumCategoryFlagFilter().first())
            }
        }
    }

    @Test
    fun `category layout reads literal stored keys and a failed read defaults to expanded`() = runTest(dispatcher) {
        dataStore.edit {
            it[booleanPreferencesKey("forum_category_menus_collapsed")] = true
            it[booleanPreferencesKey("forum_category_sticky_topics_collapsed")] = false
        }
        assertTrue(repository.observeForumCategoryMenusCollapsed().first())
        assertFalse(repository.observeForumCategoryStickyTopicsCollapsed().first())
        val unreadable = object : DataStore<Preferences> by dataStore {
            override val data = flow<Preferences> { throw IOException("read failure") }
        }
        val fresh = repositoryWith(unreadable)
        assertFalse(fresh.observeForumCategoryMenusCollapsed().first())
        assertFalse(fresh.observeForumCategoryStickyTopicsCollapsed().first())
    }

    @Test
    fun `category choices are visible before commit and survive caller cancellation`() = runTest(dispatcher) {
        val gated = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gated)
        val callerDispatcher = StandardTestDispatcher(testScheduler)
        val menus = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryMenusCollapsed(true) }
        runCurrent()
        gated.commitStarted.await()
        val sticky = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryStickyTopicsCollapsed(true) }
        // Drain the callers before reading the cache; the gate keeps the disk commit blocked.
        runCurrent()
        assertFalse(gated.finishCommit.isCompleted)
        assertTrue(repo.observeForumCategoryMenusCollapsed().first())
        assertTrue(repo.observeForumCategoryStickyTopicsCollapsed().first())
        assertFalse(dataStore.data.first()[booleanPreferencesKey("forum_category_menus_collapsed")] ?: false)
        assertFalse(dataStore.data.first()[booleanPreferencesKey("forum_category_sticky_topics_collapsed")] ?: false)
        assertFalse(menus.isCompleted)
        assertFalse(sticky.isCompleted)
        menus.cancel()
        sticky.cancel()
        gated.finishCommit.complete(Unit)
        // Wait for the application-owned queued writes, not the already cancelled callers.
        dataStore.data.first {
            it[booleanPreferencesKey("forum_category_menus_collapsed")] == true &&
                it[booleanPreferencesKey("forum_category_sticky_topics_collapsed")] == true
        }
        val fresh = repositoryWith(dataStore)
        assertTrue(fresh.observeForumCategoryMenusCollapsed().first())
        assertTrue(fresh.observeForumCategoryStickyTopicsCollapsed().first())
    }

    @Test
    fun `rapid independent layout writes converge on the last choice after a blocked commit`() = runTest(dispatcher) {
        val gated = GatedCommitDataStore(dataStore)
        val repo = repositoryWith(gated)
        val callerDispatcher = StandardTestDispatcher(testScheduler)
        val first = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryMenusCollapsed(true) }
        runCurrent()
        gated.commitStarted.await()
        val second = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryStickyTopicsCollapsed(true) }
        val third = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryMenusCollapsed(false) }
        val fourth = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryStickyTopicsCollapsed(false) }
        val last = backgroundScope.launch(callerDispatcher) { repo.setForumCategoryStickyTopicsCollapsed(true) }
        // Starting a nested Unconfined launch does not guarantee it ran before a synchronous cache
        // read. Drain the callers explicitly while the first disk commit remains blocked.
        runCurrent()
        val writes = listOf(first, second, third, fourth, last)
        assertTrue(writes.none { it.isCompleted })
        assertFalse(gated.finishCommit.isCompleted)
        assertFalse(repo.observeForumCategoryMenusCollapsed().first())
        assertTrue(repo.observeForumCategoryStickyTopicsCollapsed().first())
        gated.finishCommit.complete(Unit)
        writes.forEach { it.join() }
        val fresh = repositoryWith(dataStore)
        assertFalse(fresh.observeForumCategoryMenusCollapsed().first())
        assertTrue(fresh.observeForumCategoryStickyTopicsCollapsed().first())
    }

    @Test
    fun `delayed layout hydration cannot overwrite a choice made during the disk read`() = runTest(dispatcher) {
        val readsStarted = kotlinx.coroutines.channels.Channel<Unit>(capacity = 2)
        val finishRead = CompletableDeferred<Unit>()
        val delayed = object : DataStore<Preferences> by dataStore {
            override val data = flow {
                val old = dataStore.data.first()
                readsStarted.send(Unit)
                finishRead.await()
                emit(old)
            }
        }
        val repo = repositoryWith(delayed)
        val menus = backgroundScope.async(dispatcher) { repo.observeForumCategoryMenusCollapsed().first() }
        val sticky = backgroundScope.async(dispatcher) { repo.observeForumCategoryStickyTopicsCollapsed().first() }
        repeat(2) { readsStarted.receive() }
        assertFalse(menus.isCompleted)
        assertFalse(sticky.isCompleted)
        repo.setForumCategoryMenusCollapsed(true)
        repo.setForumCategoryStickyTopicsCollapsed(true)
        finishRead.complete(Unit)
        assertTrue(menus.await())
        assertTrue(sticky.await())
        assertTrue(repo.observeForumCategoryMenusCollapsed().first())
        assertTrue(repo.observeForumCategoryStickyTopicsCollapsed().first())
    }

    @Test
    fun `cancelled layout hydration leaves both caches unseeded for the next category`() = runTest(dispatcher) {
        dataStore.edit {
            it[booleanPreferencesKey("forum_category_menus_collapsed")] = true
            it[booleanPreferencesKey("forum_category_sticky_topics_collapsed")] = true
        }
        val started = kotlinx.coroutines.channels.Channel<Unit>(capacity = 2)
        val finish = CompletableDeferred<Unit>()
        val delayed = object : DataStore<Preferences> by dataStore {
            override val data = flow {
                started.send(Unit)
                finish.await()
                emit(dataStore.data.first())
            }
        }
        val repo = repositoryWith(delayed)
        val menus = backgroundScope.launch(dispatcher) { repo.observeForumCategoryMenusCollapsed().first() }
        val sticky = backgroundScope.launch(dispatcher) { repo.observeForumCategoryStickyTopicsCollapsed().first() }
        repeat(2) { started.receive() }
        menus.cancel()
        sticky.cancel()
        menus.join()
        sticky.join()
        finish.complete(Unit)
        assertTrue(repo.observeForumCategoryMenusCollapsed().first())
        assertTrue(repo.observeForumCategoryStickyTopicsCollapsed().first())
    }

    /** ED-171 — rouge à e5226a65 : IOException ne doit jamais produire une désactivation. */
    @Test
    fun unreadableConfirmationNeverDisablesGuard() = runTest(dispatcher) {
        val unreadable = object : DataStore<Preferences> by dataStore {
            override val data = flow<Preferences> { throw IOException("read failure") }
        }

        assertTrue(repositoryWith(unreadable).observeConfirmBeforePosting().first())
    }

    /** ED-171 — rouge à e5226a65 : même après une valeur active l'erreur ne peut émettre false. */
    @Test
    fun failedReadAfterEnabledNeverEmitsFalse() = runTest(dispatcher) {
        val unreadable = object : DataStore<Preferences> by dataStore {
            override val data = flow {
                emit(preferencesOf(booleanPreferencesKey("confirm_before_posting") to true))
                throw IOException("read failure after enabled")
            }
        }

        val values = repositoryWith(unreadable).observeConfirmBeforePosting().toList()

        assertTrue("la préférence active a effectivement été lue", values.isNotEmpty())
        assertFalse("une erreur n'est pas une désactivation", values.contains(false))
    }

    /** ED-171 / P4 — vert : une clé absente effectivement lue conserve le défaut désactivé. */
    @Test
    fun absentConfirmationKeyReadDefaultsToFalse() = runTest(dispatcher) {
        assertEquals(null, dataStore.data.first()[booleanPreferencesKey("confirm_before_posting")])
        assertFalse(repository.observeConfirmBeforePosting().first())
    }

    private fun repositoryWith(store: DataStore<Preferences>): DataStoreUserPreferencesRepository =
        DataStoreUserPreferencesRepository(
            dataStore = store,
            themeBootstrapStore = themeBootstrapStore,
            startScreenBootstrapStore = startScreenBootstrapStore,
            navBarLabelsBootstrapStore = navBarLabelsBootstrapStore,
            ioDispatcher = dispatcher,
            externalScope = externalScope,
        )

    /** Suspends after the edit transform, before DataStore can commit it to disk. */
    private class GatedCommitDataStore(
        private val delegate: DataStore<Preferences>,
    ) : DataStore<Preferences> by delegate {
        val commitStarted = CompletableDeferred<Unit>()
        val finishCommit = CompletableDeferred<Unit>()

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            delegate.updateData { current ->
                val updated = transform(current)
                commitStarted.complete(Unit)
                finishCommit.await()
                updated
            }
    }
}

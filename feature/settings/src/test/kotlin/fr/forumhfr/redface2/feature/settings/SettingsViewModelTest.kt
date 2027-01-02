package fr.forumhfr.redface2.feature.settings

import fr.forumhfr.redface2.core.domain.cache.ImageCacheMaintenance
import fr.forumhfr.redface2.core.domain.cache.TopicCacheMaintenance
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageContentCache
import fr.forumhfr.redface2.core.domain.messages.PrivateMessageContentCacheException
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.AppLauncherIcon
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement
import fr.forumhfr.redface2.core.domain.preferences.PostActionPreferences
import fr.forumhfr.redface2.core.domain.preferences.PostHeaderEmphasis
import fr.forumhfr.redface2.core.domain.preferences.PostImageCorners
import fr.forumhfr.redface2.core.domain.preferences.PostImageMaxWidth
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.domain.preferences.SmileyPickerDecoration
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.preferences.ProxyConfig
import fr.forumhfr.redface2.core.domain.preferences.StartScreenPreference
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.upload.UploadProviderId
import fr.forumhfr.redface2.core.model.editor.EditorImageInsert
import fr.forumhfr.redface2.core.model.editor.EditorPreviewKey
import fr.forumhfr.redface2.core.model.editor.EditorShortcut
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.FlagType
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.cancel
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val repository = FakeUserPreferencesRepository()
    private val topicCacheMaintenance = FakeTopicCacheMaintenance()
    private val imageCacheMaintenance = FakeImageCacheMaintenance()
    private val privateMessageContentCache = FakePrivateMessageContentCache()
    private val appliedLauncherIcons = mutableListOf<AppLauncherIcon>()
    private val launcherIconController = mockk<AppLauncherIconController>().also { controller ->
        coEvery { controller.apply(any()) } coAnswers {
            val icon = firstArg<AppLauncherIcon>()
            repository.setAppLauncherIcon(icon)
            appliedLauncherIcons += icon
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init hydrates proxy fields from preferences`() = runTest {
        repository.emit(
            ProxyConfig(
                enabled = true,
                host = "proxy.local",
                port = 8_080,
                username = "user",
                password = "secret",
            ),
        )

        val viewModel = newViewModel()
        val state = viewModel.state.value

        assertTrue(state.proxyEnabled)
        assertEquals("proxy.local", state.proxyHost)
        assertEquals("8080", state.proxyPort)
        assertEquals("user", state.proxyUsername)
        assertEquals("secret", state.proxyPassword)
    }

    @Test
    fun `private content OFF request requires confirmation before persistence`() = runTest {
        privateMessageContentCache.emitEnabled(true)
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.PrivateMessageContentCacheChanged(false))

        assertTrue(viewModel.state.value.showDisablePrivateMessageContentCacheConfirm)
        assertEquals(emptyList<Boolean>(), privateMessageContentCache.setCalls)

        viewModel.submit(SettingsIntent.DisablePrivateMessageContentCacheDismissed)
        assertFalse(viewModel.state.value.showDisablePrivateMessageContentCacheConfirm)
        assertTrue(viewModel.state.value.privateMessageContentCacheEnabled)
    }

    @Test
    fun `private content preference failure leaves cache ON without purge error`() = runTest {
        privateMessageContentCache.emitEnabled(true)
        privateMessageContentCache.nextSetFailure =
            PrivateMessageContentCacheException.PreferenceWriteFailed(IllegalStateException("unavailable"))
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.PrivateMessageContentCacheChanged(false))
        viewModel.submit(SettingsIntent.DisablePrivateMessageContentCacheConfirmed)

        val state = viewModel.state.value
        assertTrue(state.privateMessageContentCacheEnabled)
        assertTrue(state.privateMessageContentCachePersistError)
        assertFalse(state.privateMessageContentCachePurgePending)
        assertFalse(state.privateMessageContentCachePurgeError)
    }

    @Test
    fun `private content purge failure stays OFF and manual retry clears the error`() = runTest {
        privateMessageContentCache.emitEnabled(true)
        privateMessageContentCache.nextSetFailure =
            PrivateMessageContentCacheException.PurgeFailed(IllegalStateException("busy"))
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.PrivateMessageContentCacheChanged(false))
        viewModel.submit(SettingsIntent.DisablePrivateMessageContentCacheConfirmed)

        assertFalse(viewModel.state.value.privateMessageContentCacheEnabled)
        assertTrue(viewModel.state.value.privateMessageContentCachePurgePending)
        assertTrue(viewModel.state.value.privateMessageContentCachePurgeError)

        viewModel.submit(SettingsIntent.RetryPrivateMessageContentCachePurge)

        assertEquals(1, privateMessageContentCache.retryCalls)
        assertFalse(viewModel.state.value.privateMessageContentCacheEnabled)
        assertFalse(viewModel.state.value.privateMessageContentCachePurgePending)
        assertFalse(viewModel.state.value.privateMessageContentCachePurgeError)
    }

    @Test
    fun `startup pending purge is exposed as a retryable OFF error`() = runTest {
        privateMessageContentCache.emitPurgePending(true)

        val state = newViewModel().state.value

        assertFalse(state.privateMessageContentCacheEnabled)
        assertTrue(state.privateMessageContentCachePurgePending)
        assertTrue(state.privateMessageContentCachePurgeError)
        assertTrue(state.canRetryPrivateMessageContentCachePurge)
    }

    @Test
    fun `save rejects enabled proxy with missing host or invalid port`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ProxyEnabledChanged(true))
        viewModel.submit(SettingsIntent.ProxyHostChanged(""))
        viewModel.submit(SettingsIntent.ProxyPortChanged("70000"))
        viewModel.submit(SettingsIntent.SaveProxyClicked)

        assertEquals(SettingsError.InvalidProxy, viewModel.state.value.error)
        assertFalse(viewModel.state.value.saved)
        assertEquals(0, repository.saveCalls)
    }

    @Test
    fun `save persists normalized proxy config`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ProxyEnabledChanged(true))
        viewModel.submit(SettingsIntent.ProxyHostChanged(" proxy.local "))
        viewModel.submit(SettingsIntent.ProxyPortChanged("8080abc"))
        viewModel.submit(SettingsIntent.ProxyUsernameChanged(" user "))
        viewModel.submit(SettingsIntent.ProxyPasswordChanged("secret"))
        viewModel.submit(SettingsIntent.SaveProxyClicked)

        val saved = requireNotNull(repository.lastSaved)
        assertTrue(saved.enabled)
        assertEquals("proxy.local", saved.host)
        assertEquals(8_080, saved.port)
        assertEquals("user", saved.username)
        assertEquals("secret", saved.password)
        assertTrue(viewModel.state.value.saved)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun `save reports persist failure and re-enables saving when repository throws`() = runTest {
        repository.failOnSave = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ProxyEnabledChanged(true))
        viewModel.submit(SettingsIntent.ProxyHostChanged("proxy.local"))
        viewModel.submit(SettingsIntent.ProxyPortChanged("8080"))
        viewModel.submit(SettingsIntent.SaveProxyClicked)

        val state = viewModel.state.value
        assertEquals(SettingsError.PersistFailed, state.error)
        assertFalse(state.saved)
        assertFalse(state.isSaving)
        assertTrue(state.canSave)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Topic cache maintenance — "Vider le cache des topics" action
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `ClearTopicCacheClicked opens the confirmation dialog without touching the cache`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        assertTrue(viewModel.state.value.showClearTopicCacheConfirm)
        assertEquals(
            "clear() must NOT run until the user confirms",
            0,
            topicCacheMaintenance.clearCalls,
        )
    }

    @Test
    fun `ClearTopicCacheDismissed closes the dialog without calling clear`() = runTest {
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        viewModel.submit(SettingsIntent.ClearTopicCacheDismissed)

        assertFalse(viewModel.state.value.showClearTopicCacheConfirm)
        assertEquals(0, topicCacheMaintenance.clearCalls)
        assertNull(viewModel.state.value.topicCacheClearResult)
    }

    @Test
    fun `ClearTopicCacheConfirmed runs clear and surfaces Success`() = runTest {
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)

        val state = viewModel.state.value
        assertEquals(1, topicCacheMaintenance.clearCalls)
        assertFalse("dialog must close at confirm time", state.showClearTopicCacheConfirm)
        assertFalse("isClearing must flip back to false after success", state.isClearingTopicCache)
        assertEquals(TopicCacheClearResult.Success, state.topicCacheClearResult)
    }

    @Test
    fun `ClearTopicCacheConfirmed exposes in-progress state while clear is running`() = runTest {
        topicCacheMaintenance.blockUntil = CompletableDeferred()
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)

        assertTrue(viewModel.state.value.isClearingTopicCache)
        assertFalse(viewModel.state.value.canClearTopicCache)

        topicCacheMaintenance.blockUntil?.complete(Unit)
        yield()

        assertFalse(viewModel.state.value.isClearingTopicCache)
        assertEquals(TopicCacheClearResult.Success, viewModel.state.value.topicCacheClearResult)
    }

    @Test
    fun `ClearTopicCacheConfirmed surfaces Failure when the maintenance call throws`() = runTest {
        topicCacheMaintenance.failOnClear = true
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)

        val state = viewModel.state.value
        assertEquals(1, topicCacheMaintenance.clearCalls)
        assertFalse(state.isClearingTopicCache)
        assertEquals(TopicCacheClearResult.Failure, state.topicCacheClearResult)
        // Proxy state stays untouched — the two domains must not bleed.
        assertNull(state.error)
        assertFalse(state.saved)
    }

    @Test
    fun `re-clicking after a previous result resets the inline message`() = runTest {
        topicCacheMaintenance.failOnClear = true
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)
        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)
        assertEquals(TopicCacheClearResult.Failure, viewModel.state.value.topicCacheClearResult)

        // Second pass — user retries
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)

        // The previous result must be cleared when the new confirmation opens, so the
        // dialog isn't surfaced over a stale "échec" message that no longer reflects the
        // pending operation.
        assertTrue(viewModel.state.value.showClearTopicCacheConfirm)
        assertNull(viewModel.state.value.topicCacheClearResult)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Image cache maintenance — "Vider le cache des images" action (#314)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `ClearImageCacheClicked opens the confirmation dialog without touching the cache`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        assertTrue(viewModel.state.value.showClearImageCacheConfirm)
        assertEquals(
            "clear() must NOT run until the user confirms",
            0,
            imageCacheMaintenance.clearCalls,
        )
    }

    @Test
    fun `ClearImageCacheDismissed closes the dialog without calling clear`() = runTest {
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        viewModel.submit(SettingsIntent.ClearImageCacheDismissed)

        assertFalse(viewModel.state.value.showClearImageCacheConfirm)
        assertEquals(0, imageCacheMaintenance.clearCalls)
        assertNull(viewModel.state.value.imageCacheClearResult)
    }

    @Test
    fun `ClearImageCacheConfirmed runs clear and surfaces Success`() = runTest {
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)

        val state = viewModel.state.value
        assertEquals(1, imageCacheMaintenance.clearCalls)
        assertFalse("dialog must close at confirm time", state.showClearImageCacheConfirm)
        assertFalse("isClearing must flip back to false after success", state.isClearingImageCache)
        assertEquals(ImageCacheClearResult.Success, state.imageCacheClearResult)
    }

    @Test
    fun `ClearImageCacheConfirmed ignores a re-entrant confirm while a clear is running`() = runTest {
        // Codex final-review finding (#314): the dialog's confirm button is not gated by
        // state — a double-tap before recomposition must not start two concurrent clears.
        val gate = CompletableDeferred<Unit>()
        imageCacheMaintenance.blockUntil = gate
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)
        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)

        assertEquals(1, imageCacheMaintenance.clearCalls)
        gate.complete(Unit)
        assertEquals(ImageCacheClearResult.Success, viewModel.state.value.imageCacheClearResult)
        assertFalse(viewModel.state.value.isClearingImageCache)
    }

    @Test
    fun `ClearImageCacheConfirmed exposes in-progress state while clear is running`() = runTest {
        imageCacheMaintenance.blockUntil = CompletableDeferred()
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)

        assertTrue(viewModel.state.value.isClearingImageCache)
        assertFalse(viewModel.state.value.canClearImageCache)

        imageCacheMaintenance.blockUntil?.complete(Unit)
        yield()

        assertFalse(viewModel.state.value.isClearingImageCache)
        assertEquals(ImageCacheClearResult.Success, viewModel.state.value.imageCacheClearResult)
    }

    @Test
    fun `ClearImageCacheConfirmed surfaces Failure when the maintenance call throws`() = runTest {
        imageCacheMaintenance.failOnClear = true
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)

        val state = viewModel.state.value
        assertEquals(1, imageCacheMaintenance.clearCalls)
        assertFalse(state.isClearingImageCache)
        assertEquals(ImageCacheClearResult.Failure, state.imageCacheClearResult)
        // Proxy state stays untouched — the two domains must not bleed.
        assertNull(state.error)
        assertFalse(state.saved)
    }

    @Test
    fun `re-clicking the image clear after a previous result resets the inline message`() = runTest {
        imageCacheMaintenance.failOnClear = true
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)
        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)
        assertEquals(ImageCacheClearResult.Failure, viewModel.state.value.imageCacheClearResult)

        // Second pass — user retries.
        viewModel.submit(SettingsIntent.ClearImageCacheClicked)

        assertTrue(viewModel.state.value.showClearImageCacheConfirm)
        assertNull(viewModel.state.value.imageCacheClearResult)
    }

    @Test
    fun `image and topic clear flows stay independent`() = runTest {
        // The two Maintenance entries live side by side in the same card — dedicated state
        // fields must guarantee a click on one never opens/repaints the other (#314 design
        // note: no shared topicCacheClearResult/isClearingTopicCache).
        imageCacheMaintenance.failOnClear = true
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)
        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)
        assertEquals(TopicCacheClearResult.Success, viewModel.state.value.topicCacheClearResult)

        viewModel.submit(SettingsIntent.ClearImageCacheClicked)
        assertFalse(
            "the image dialog must not be mirrored on the topic flag",
            viewModel.state.value.showClearTopicCacheConfirm,
        )
        viewModel.submit(SettingsIntent.ClearImageCacheConfirmed)

        val state = viewModel.state.value
        assertEquals(ImageCacheClearResult.Failure, state.imageCacheClearResult)
        assertEquals(
            "the image failure must not erase the topic success feedback",
            TopicCacheClearResult.Success,
            state.topicCacheClearResult,
        )
        assertEquals(1, topicCacheMaintenance.clearCalls)
        assertEquals(1, imageCacheMaintenance.clearCalls)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Ignore topic cache — alpha toggle
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates ignoreTopicCache from the persisted preference`() = runTest {
        repository.emitIgnoreTopicCache(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.ignoreTopicCache)
        assertFalse(viewModel.state.value.ignoreTopicCacheError)
    }

    @Test
    fun `IgnoreTopicCacheChanged true persists the new value and exposes it`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))

        val state = viewModel.state.value
        assertTrue(state.ignoreTopicCache)
        assertFalse(state.isUpdatingIgnoreTopicCache)
        assertFalse(state.ignoreTopicCacheError)
        assertEquals(1, repository.ignoreTopicCacheSetCalls)
        assertEquals(true, repository.lastIgnoreTopicCacheSet)
    }

    @Test
    fun `IgnoreTopicCacheChanged failure reverts the optimistic flip and raises the error flag`() = runTest {
        repository.failOnIgnoreTopicCacheSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))

        val state = viewModel.state.value
        assertFalse("optimistic flip must revert on failure", state.ignoreTopicCache)
        assertFalse(state.isUpdatingIgnoreTopicCache)
        assertTrue("a topic-cache-specific error flag must be raised", state.ignoreTopicCacheError)
        // Pin the contract: the DataStore write must actually be attempted before the failure
        // is surfaced. Without this assertion a future refactor that short-circuits the call
        // (e.g. early-return on same-value) would still pass since no exception is raised.
        assertEquals(
            "DataStore write must have been attempted before the failure was surfaced",
            1,
            repository.ignoreTopicCacheSetCalls,
        )
        // The proxy-scoped error remains untouched — the two domains must not bleed.
        assertNull("proxy SettingsError must not be set by an ignore-topic-cache failure", state.error)
        assertFalse(state.saved)
    }

    @Test
    fun `IgnoreTopicCacheChanged exposes in-progress state while DataStore is writing`() = runTest {
        // Block the fake's setIgnoreTopicCache until we explicitly release it, so we can observe
        // the intermediate state. Without this gate `runTest` would drain the launch in one shot
        // and we'd only see the final post-write state.
        val gate = CompletableDeferred<Unit>()
        repository.blockIgnoreTopicCacheSetUntil = gate
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))

        // Optimistic flip applied + gate raised before the launch suspends on `await()`.
        val midFlightState = viewModel.state.value
        assertTrue(
            "optimistic value must be exposed before DataStore confirms",
            midFlightState.ignoreTopicCache,
        )
        assertTrue(
            "gate flag must keep the Switch disabled while the write is in flight",
            midFlightState.isUpdatingIgnoreTopicCache,
        )
        assertFalse(
            "canToggleIgnoreTopicCache must be false while the write is in flight",
            midFlightState.canToggleIgnoreTopicCache,
        )

        gate.complete(Unit)

        val finalState = viewModel.state.value
        assertFalse("gate must release after the write completes", finalState.isUpdatingIgnoreTopicCache)
        assertTrue(finalState.ignoreTopicCache)
        assertEquals(1, repository.ignoreTopicCacheSetCalls)
    }

    // ──────────────────────────────────────────────────────────────────────
    // #788 — continuous DataStore re-sync (state-hygiene). Every Settings destination owns its
    // own SettingsViewModel instance, so a value written by another instance (sub-page, second
    // pane) must land here too. The only guarded window is an optimistic write in flight.
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `an external DataStore write is reflected in an already-hydrated state (#788)`() = runTest {
        val viewModel = newViewModel()
        assertFalse(viewModel.state.value.ignoreTopicCache)

        repository.emitIgnoreTopicCache(true)

        assertTrue(
            "an external write must reach a live VM instance, not just the init hydration",
            viewModel.state.value.ignoreTopicCache,
        )
    }

    @Test
    fun `an emission during an in-flight write is ignored, then the state converges on success (#788)`() = runTest {
        val externalFlow = MutableSharedFlow<Boolean>(replay = 0)
        repository.ignoreTopicCacheObserveOverride = externalFlow
        val gate = CompletableDeferred<Unit>()
        repository.blockIgnoreTopicCacheSetUntil = gate
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))
        assertTrue(viewModel.state.value.ignoreTopicCache)
        assertTrue("write must be held in flight by the gate", viewModel.state.value.isUpdatingIgnoreTopicCache)

        // An emission of the OLD value landing while the optimistic write is in flight must not
        // undo the flip — `isUpdating*` is the re-sync guard.
        externalFlow.emit(false)
        assertTrue(
            "an emission during the in-flight write must not clobber the optimistic flip",
            viewModel.state.value.ignoreTopicCache,
        )

        gate.complete(Unit)
        // DataStore re-emits the committed value after the write — a no-op convergence.
        externalFlow.emit(true)

        val finalState = viewModel.state.value
        assertTrue(finalState.ignoreTopicCache)
        assertFalse(finalState.isUpdatingIgnoreTopicCache)
        assertFalse(finalState.ignoreTopicCacheError)
        assertEquals(1, repository.ignoreTopicCacheSetCalls)
        assertEquals(true, repository.lastIgnoreTopicCacheSet)
    }

    @Test
    fun `a successful toggle followed by an external write reflects the external value (#788)`() = runTest {
        // The exact staleness scenario behind #788: this VM instance toggles ON, another
        // Settings destination (its own VM) later writes OFF — this instance must follow the
        // store, otherwise its next optimistic flip starts from a wrong `previous`.
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))
        assertTrue(viewModel.state.value.ignoreTopicCache)

        repository.emitIgnoreTopicCache(false)

        assertFalse(
            "the state must follow the external write, not the last local toggle",
            viewModel.state.value.ignoreTopicCache,
        )
    }

    @Test
    fun `a failed write reverts and the persisted re-emission keeps the revert and the error flag (#788)`() =
        runTest {
            // Failure branch: the local flip fails (revert to previous=false + error flag). The
            // store still holds `false`, so the only thing the re-sync may deliver afterwards is
            // that same persisted value — applying it must keep the revert AND the error flag.
            repository.failOnIgnoreTopicCacheSet = true
            val externalFlow = MutableSharedFlow<Boolean>(replay = 0)
            repository.ignoreTopicCacheObserveOverride = externalFlow
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))
            val midState = viewModel.state.value
            assertFalse(midState.ignoreTopicCache)
            assertTrue(midState.ignoreTopicCacheError)

            externalFlow.emit(false)

            val finalState = viewModel.state.value
            assertFalse("the reverted value must survive the persisted re-emission", finalState.ignoreTopicCache)
            assertTrue("the error flag is not owned by the re-sync path", finalState.ignoreTopicCacheError)
        }

    @Test
    fun `IgnoreTopicCacheChanged does not touch proxy or clear-cache state`() = runTest {
        repository.emit(
            ProxyConfig(enabled = true, host = "proxy.local", port = 8_080, username = "user", password = "secret"),
        )
        val viewModel = newViewModel()
        // Trigger a previous clear-cache result to make sure the toggle does not wipe it.
        viewModel.submit(SettingsIntent.ClearTopicCacheClicked)
        viewModel.submit(SettingsIntent.ClearTopicCacheConfirmed)
        assertEquals(TopicCacheClearResult.Success, viewModel.state.value.topicCacheClearResult)

        viewModel.submit(SettingsIntent.IgnoreTopicCacheChanged(true))

        val state = viewModel.state.value
        // Proxy state untouched.
        assertTrue(state.proxyEnabled)
        assertEquals("proxy.local", state.proxyHost)
        assertEquals("8080", state.proxyPort)
        // Clear-cache result preserved — toggling one alpha tool must not erase the feedback
        // from the other (orthogonal domains).
        assertEquals(TopicCacheClearResult.Success, state.topicCacheClearResult)
    }



    @Test
    fun `FunnyEmptyStateChanged persists the flip and clears the updating flag`() = runTest {
        // #662 — the smiley empty state is opt-in (default off); toggling persists and settles.
        val viewModel = newViewModel()
        assertFalse("sober empty state is the default", viewModel.state.value.funnyEmptyState)

        viewModel.submit(SettingsIntent.FunnyEmptyStateChanged(true))

        assertTrue(viewModel.state.value.funnyEmptyState)
        assertFalse(viewModel.state.value.isUpdatingFunnyEmptyState)
        assertFalse(viewModel.state.value.funnyEmptyStateError)
        assertEquals(1, repository.funnyEmptyStateSetCalls)
    }

    @Test
    fun `FlagsScrollTopOnTopicReturnChanged persists both values and observes repository changes`() = runTest {
        val viewModel = newViewModel()
        assertFalse(viewModel.state.value.flagsScrollTopOnTopicReturn)

        for (enabled in listOf(true, false)) {
            viewModel.submit(SettingsIntent.FlagsScrollTopOnTopicReturnChanged(enabled))

            assertEquals(enabled, repository.observeFlagsScrollTopOnTopicReturn().first())
            assertEquals(enabled, viewModel.state.value.flagsScrollTopOnTopicReturn)
            assertTrue(viewModel.state.value.canToggleFlagsScrollTopOnTopicReturn)
            assertFalse(viewModel.state.value.flagsScrollTopOnTopicReturnError)
        }

        repository.setFlagsScrollTopOnTopicReturn(true)
        assertTrue(viewModel.state.value.flagsScrollTopOnTopicReturn)
    }

    @Test
    fun `FlagsScrollTopOnTopicReturnChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.setFlagsScrollTopOnTopicReturn(true)
        repository.failOnFlagsScrollTopOnTopicReturnSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.FlagsScrollTopOnTopicReturnChanged(false))

        val state = viewModel.state.value
        assertTrue(state.flagsScrollTopOnTopicReturn)
        assertFalse(state.isUpdatingFlagsScrollTopOnTopicReturn)
        assertTrue(state.canToggleFlagsScrollTopOnTopicReturn)
        assertTrue(state.flagsScrollTopOnTopicReturnError)
        assertTrue(repository.observeFlagsScrollTopOnTopicReturn().first())
    }

    @Test
    fun `NavBarLabelsChanged persists the flip and clears the updating flag`() = runTest {
        // #666 — bottom-nav labels are shown by default; hiding them is the opt-out. Toggling
        // persists and settles (same optimistic-flip seam as FunnyEmptyState).
        val viewModel = newViewModel()
        assertTrue("nav-bar labels are shown by default", viewModel.state.value.navBarLabels)

        viewModel.submit(SettingsIntent.NavBarLabelsChanged(false))

        assertFalse(viewModel.state.value.navBarLabels)
        assertFalse(viewModel.state.value.isUpdatingNavBarLabels)
        assertFalse(viewModel.state.value.navBarLabelsError)
        assertEquals(1, repository.navBarLabelsSetCalls)
    }

    @Test
    fun `NavBarLabelsChanged reverts and raises the error flag on persist failure`() = runTest {
        // The optimistic flip must roll back to the previous value and surface the error flag when
        // the DataStore write fails.
        repository.failOnNavBarLabelsSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.NavBarLabelsChanged(false))

        assertTrue("must revert to the previous value on failure", viewModel.state.value.navBarLabels)
        assertFalse(viewModel.state.value.isUpdatingNavBarLabels)
        assertTrue(viewModel.state.value.navBarLabelsError)
    }









    // ──────────────────────────────────────────────────────────────────────
    // Theme preferences (#286)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates theme preferences from storage`() = runTest {
        repository.emitThemeMode(ThemeMode.DARK)
        val colors = ThemeColorPreferences(
            accent = ThemeAccent.Preset(AccentPreset.BLUE),
            lightSurfaceTone = LightSurfaceTone.WHITE,
            darkSurfaceTone = DarkSurfaceTone.AMOLED,
            dynamicColorEnabled = true,
        )
        repository.emitThemeColorPreferences(colors)

        val viewModel = newViewModel()
        val state = viewModel.state.value

        assertEquals(ThemeMode.DARK, state.themeMode)
        assertEquals(colors, state.themeColorPreferences)
    }

    @Test
    fun `colour preview follows the shared title style and unread weight without a theme write`() = runTest {
        val viewModel = newViewModel()
        repository.flagSettings.value = FlagsViewSettings(
            textStyle = ForumRowTextStyle.REDFACE1,
            unreadTitles = UnreadTitleWeight.BOLD,
        )
        val preview = viewModel.state.value.rowTextSettings
        assertEquals(ForumRowTextStyle.REDFACE1, preview.textStyle)
        assertEquals(UnreadTitleWeight.BOLD, preview.unreadTitles)
        assertEquals(0, repository.themeColorPreferencesSetCalls)
    }

    @Test
    fun `ThemeModeChanged persists the new mode and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals("SYSTEM is the default", ThemeMode.SYSTEM, viewModel.state.value.themeMode)

        viewModel.submit(SettingsIntent.ThemeModeChanged(ThemeMode.DARK))

        val state = viewModel.state.value
        assertEquals(ThemeMode.DARK, state.themeMode)
        assertFalse(state.isUpdatingThemeMode)
        assertFalse(state.themeModeError)
        assertEquals(1, repository.themeModeSetCalls)
        assertEquals(ThemeMode.DARK, repository.lastThemeModeSet)
    }

    @Test
    fun `ThemeModeChanged reverts to the previous mode and raises the error flag on persist failure`() = runTest {
        repository.failOnThemeModeSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ThemeModeChanged(ThemeMode.LIGHT))

        val state = viewModel.state.value
        assertEquals("must revert to the previous mode on failure", ThemeMode.SYSTEM, state.themeMode)
        assertFalse(state.isUpdatingThemeMode)
        assertTrue(state.themeModeError)
    }

    @Test
    fun `DarkSurfaceToneChanged persists AMOLED in the complete colour bundle`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.DarkSurfaceToneChanged(DarkSurfaceTone.AMOLED))

        val expected = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.AMOLED)
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertFalse(viewModel.state.value.isUpdatingThemeColors)
        assertEquals(1, repository.themeColorPreferencesSetCalls)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `rapid steps use the latest requested level and keep the last confirmed one on failure`() = runTest {
        val viewModel = newViewModel()
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        repository.themeColorWriteGate = first
        val step = SettingsIntent.DarkSurfaceEdited(materialLevel = 19, delta = 1)
        viewModel.submit(step)
        repository.themeColorWriteGate = second
        viewModel.submit(step)
        val requested = DarkSurfaceTone.Adjustable(21, true)
        assertEquals(requested, viewModel.state.value.themeColorPreferences.darkSurfaceTone)
        assertEquals(2, repository.themeColorPreferencesSetCalls)

        first.complete(Unit)
        assertTrue(viewModel.state.value.isUpdatingThemeColors)
        assertEquals(requested, viewModel.state.value.themeColorPreferences.darkSurfaceTone)
        repository.failOnThemeColorPreferencesSet = true
        second.complete(Unit)
        val state = viewModel.state.value
        assertEquals(DarkSurfaceTone.Adjustable(20, true), state.themeColorPreferences.darkSurfaceTone)
        assertFalse(state.isUpdatingThemeColors)
        assertTrue(state.themeColorsError)
    }

    @Test
    fun `an old failed step neither reverts nor unlocks the pending one`() = runTest {
        val viewModel = newViewModel()
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val step = SettingsIntent.DarkSurfaceEdited(materialLevel = 19, delta = 1)
        repository.themeColorWriteGate = first
        viewModel.submit(step)
        repository.themeColorWriteGate = second
        viewModel.submit(step)

        repository.failOnThemeColorPreferencesSet = true
        first.complete(Unit)
        val pending = viewModel.state.value
        assertEquals(DarkSurfaceTone.Adjustable(21, true), pending.themeColorPreferences.darkSurfaceTone)
        assertTrue(pending.isUpdatingThemeColors)
        assertFalse(pending.themeColorsError)

        repository.failOnThemeColorPreferencesSet = false
        second.complete(Unit)
        val saved = viewModel.state.value
        assertEquals(DarkSurfaceTone.Adjustable(21, true), saved.themeColorPreferences.darkSurfaceTone)
        assertFalse(saved.isUpdatingThemeColors)
        assertFalse(saved.themeColorsError)
    }

    @Test
    fun `changing the background keeps an invalid accent draft marked as invalid`() = runTest {
        val viewModel = newViewModel()
        viewModel.submit(SettingsIntent.CustomAccentHexChanged("#ZZ"))
        viewModel.submit(SettingsIntent.CustomAccentHexCommitted)
        assertTrue(viewModel.state.value.customAccentHexError)

        viewModel.submit(SettingsIntent.DarkSurfaceEdited(materialLevel = 19, level = 0))

        assertEquals("#ZZ", viewModel.state.value.customAccentHexInput)
        assertTrue(viewModel.state.value.customAccentHexError)
    }

    @Test
    fun `steps from stored AMOLED preserve neutral grey and reset restores the original bundle`() = runTest {
        val original = ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE))
        repository.emitThemeColorPreferences(original.copy(darkSurfaceTone = DarkSurfaceTone.Amoled))
        val viewModel = newViewModel()
        assertEquals(0, repository.themeColorPreferencesSetCalls)
        assertEquals(DarkSurfaceTone.Amoled, viewModel.state.value.themeColorPreferences.darkSurfaceTone)

        repeat(3) { viewModel.submit(SettingsIntent.DarkSurfaceEdited(0, delta = 1)) }
        viewModel.submit(SettingsIntent.DarkSurfaceEdited(0, delta = -1))
        assertEquals(DarkSurfaceTone.Adjustable(2, false), repository.lastThemeColorPreferencesSet?.darkSurfaceTone)
        // The screen still shows the level it had before the steps.
        viewModel.submit(SettingsIntent.DarkSurfaceEdited(0, tinted = true))
        assertEquals(DarkSurfaceTone.Adjustable(2, true), repository.lastThemeColorPreferencesSet?.darkSurfaceTone)
        viewModel.submit(SettingsIntent.DarkSurfaceEdited(0, level = 34))
        assertEquals(DarkSurfaceTone.Adjustable(34, true), repository.lastThemeColorPreferencesSet?.darkSurfaceTone)
        viewModel.submit(SettingsIntent.DarkSurfaceToneChanged(DarkSurfaceTone.MaterialTinted))
        assertEquals(original, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `LightSurfaceToneChanged persists the light surface tone`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.LightSurfaceToneChanged(LightSurfaceTone.WHITE))

        val expected = ThemeColorPreferences(lightSurfaceTone = LightSurfaceTone.WHITE)
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `DynamicColorEnabledChanged persists the system colour toggle`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.DynamicColorEnabledChanged(true))

        val expected = ThemeColorPreferences(dynamicColorEnabled = true)
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `PostHeaderEmphasisChanged persists the header emphasis in the complete colour bundle`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.PostHeaderEmphasisChanged(PostHeaderEmphasis.VIVID))

        val expected = ThemeColorPreferences(postHeaderEmphasis = PostHeaderEmphasis.VIVID)
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `post action preferences roll back optimistic placement and format after failed writes`() = runTest {
        val viewModel = newViewModel()
        val expected = PostActionPreferences(
            PostActionPlacement.BOTH,
            PostActionFormat.ICONS,
            quotesReplaceReply = false,
        )
        assertEquals(PostActionPreferences(), viewModel.state.value.postActions)

        viewModel.submit(SettingsIntent.PostActionPlacementChanged(PostActionPlacement.BOTH))
        viewModel.submit(SettingsIntent.PostActionFormatChanged(PostActionFormat.ICONS))
        viewModel.submit(SettingsIntent.QuotesReplaceReplyChanged(false))
        assertEquals(expected, repository.observePostActions().first())
        assertEquals(expected, viewModel.state.value.postActions)

        repository.failOnPostActionsSet = true
        val placementWrite = CompletableDeferred<Unit>()
        repository.postActionsWriteGate = placementWrite
        viewModel.submit(SettingsIntent.PostActionPlacementChanged(PostActionPlacement.TOP))
        assertEquals(expected.copy(placement = PostActionPlacement.TOP), viewModel.state.value.postActions)
        placementWrite.complete(Unit)
        assertEquals(expected, viewModel.state.value.postActions)
        assertTrue(viewModel.state.value.postActionsError)

        val formatWrite = CompletableDeferred<Unit>()
        repository.postActionsWriteGate = formatWrite
        viewModel.submit(SettingsIntent.PostActionFormatChanged(PostActionFormat.TEXT))
        assertEquals(expected.copy(format = PostActionFormat.TEXT), viewModel.state.value.postActions)
        formatWrite.complete(Unit)
        assertEquals(expected, viewModel.state.value.postActions)
        assertFalse(viewModel.state.value.isUpdatingPostActions)
        assertTrue(viewModel.state.value.postActionsError)
        assertEquals(expected, repository.observePostActions().first())
    }

    @Test
    fun `a colour tap before the stored bundle is read writes nothing`() = runTest {
        val stored = CompletableDeferred<Unit>()
        repository.themeColorPreferencesGate = stored
        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.canChangeThemeColors)
        viewModel.submit(SettingsIntent.DynamicColorEnabledChanged(true))
        assertEquals(0, repository.themeColorPreferencesSetCalls)

        stored.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.canChangeThemeColors)
    }

    @Test
    fun `theme colour update reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnThemeColorPreferencesSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.DarkSurfaceToneChanged(DarkSurfaceTone.AMOLED))

        assertEquals(
            "must revert to the previous colour bundle on failure",
            ThemeColorPreferences(),
            viewModel.state.value.themeColorPreferences,
        )
        assertFalse(viewModel.state.value.isUpdatingThemeColors)
        assertTrue(viewModel.state.value.themeColorsError)
    }

    @Test
    fun `theme colour cancellation is propagated without optimistic rollback`() = runTest {
        repository.cancelOnThemeColorPreferencesSet = true
        val viewModel = newViewModel()
        val desired = ThemeColorPreferences(darkSurfaceTone = DarkSurfaceTone.AMOLED)

        viewModel.submit(SettingsIntent.DarkSurfaceToneChanged(DarkSurfaceTone.AMOLED))

        assertEquals(desired, viewModel.state.value.themeColorPreferences)
        assertTrue(viewModel.state.value.isUpdatingThemeColors)
        assertFalse(viewModel.state.value.themeColorsError)
    }

    @Test
    fun `init hydrates reading display presets from storage`() = runTest {
        repository.emitDisplayDensity(DisplayDensity.COMPACT)
        repository.emitFontScale(FontScalePreference.L)

        val viewModel = newViewModel()
        val state = viewModel.state.value

        assertEquals(DisplayDensity.COMPACT, state.displayDensity)
        assertEquals(FontScalePreference.L, state.fontScale)
    }

    @Test
    fun `DisplayDensityChanged persists the new preset and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals("COMFORT is the default", DisplayDensity.COMFORT, viewModel.state.value.displayDensity)

        viewModel.submit(SettingsIntent.DisplayDensityChanged(DisplayDensity.COMPACT))

        val state = viewModel.state.value
        assertEquals(DisplayDensity.COMPACT, state.displayDensity)
        assertFalse(state.isUpdatingDisplayDensity)
        assertFalse(state.displayDensityError)
        assertEquals(1, repository.displayDensitySetCalls)
        assertEquals(DisplayDensity.COMPACT, repository.lastDisplayDensitySet)
    }

    @Test
    fun `DisplayDensityChanged reverts to the previous preset and raises the error flag on persist failure`() =
        runTest {
            repository.failOnDisplayDensitySet = true
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.DisplayDensityChanged(DisplayDensity.COMPACT))

            val state = viewModel.state.value
            assertEquals("must revert to the previous preset on failure", DisplayDensity.COMFORT, state.displayDensity)
            assertFalse(state.isUpdatingDisplayDensity)
            assertTrue(state.displayDensityError)
        }

    @Test
    fun `launcher selection is provisional and has no persistence or component side effects`() = runTest {
        val viewModel = newViewModel()
        viewModel.effects.test {
            viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.RF1))

            assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.appLauncherIcon)
            assertEquals(AppLauncherIcon.RF1, viewModel.state.value.pendingAppLauncherIcon)
            assertEquals(0, repository.appLauncherIconSetCalls)
            coVerify(exactly = 0) { launcherIconController.apply(any()) }
            expectNoEvents()
        }
    }

    @Test
    fun `Apply waits for persistence and component application before requesting restart`() = runTest {
        val commit = CompletableDeferred<Unit>()
        repository.appLauncherIconCommitGate = commit
        val viewModel = newViewModel()
        viewModel.effects.test {
            viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.RF1))
            viewModel.submit(SettingsIntent.ApplyAppLauncherIcon)

            assertTrue(viewModel.state.value.isUpdatingAppLauncherIcon)
            assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.appLauncherIcon)
            assertTrue(appliedLauncherIcons.isEmpty())
            expectNoEvents()
            viewModel.submit(SettingsIntent.ApplyAppLauncherIcon)
            commit.complete(Unit)

            assertEquals(SettingsEffect.RestartOnLauncherAlias(AppLauncherIcon.RF1), awaitItem())
            assertEquals(listOf(AppLauncherIcon.RF1), appliedLauncherIcons)
            assertEquals(AppLauncherIcon.RF1, repository.lastAppLauncherIconSet)
            assertEquals(AppLauncherIcon.RF1, viewModel.state.value.appLauncherIcon)
            assertFalse(viewModel.state.value.canChangeAppLauncherIcon)
            assertEquals(1, repository.appLauncherIconSetCalls)
            expectNoEvents()
        }
    }

    @Test
    fun `leaving the gallery during commit still applies and emits the restart`() = runTest {
        val commit = CompletableDeferred<Unit>()
        repository.appLauncherIconCommitGate = commit
        val viewModel = newViewModel()
        viewModel.effects.test {
            viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.RF1))
            viewModel.submit(SettingsIntent.ApplyAppLauncherIcon)
            viewModel.viewModelScope.cancel()
            commit.complete(Unit)

            assertEquals(SettingsEffect.RestartOnLauncherAlias(AppLauncherIcon.RF1), awaitItem())
            assertEquals(listOf(AppLauncherIcon.RF1), appliedLauncherIcons)
            assertEquals(AppLauncherIcon.RF1, repository.lastAppLauncherIconSet)
        }
    }

    @Test
    fun `failed launcher persistence shows the snackbar error without applying or restarting`() = runTest {
        repository.failOnAppLauncherIconSet = true
        val viewModel = newViewModel()
        viewModel.effects.test {
            viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.RF1))
            viewModel.submit(SettingsIntent.ApplyAppLauncherIcon)

            assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.appLauncherIcon)
            assertEquals(AppLauncherIcon.RF1, viewModel.state.value.pendingAppLauncherIcon)
            assertTrue(viewModel.state.value.appLauncherIconError)
            assertFalse(viewModel.state.value.isUpdatingAppLauncherIcon)
            assertTrue(appliedLauncherIcons.isEmpty())
            expectNoEvents()
        }
    }

    @Test
    @Suppress("DEPRECATION") // Exercise data retained from dev 0.54.0.
    fun `retired ROSE hydrates Classic and cannot be selected`() = runTest {
        repository.emitAppLauncherIcon(AppLauncherIcon.ROSE)
        val viewModel = newViewModel()

        assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.appLauncherIcon)
        assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.pendingAppLauncherIcon)
        viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.ROSE))
        viewModel.submit(SettingsIntent.ApplyAppLauncherIcon)
        coVerify(exactly = 0) { launcherIconController.apply(any()) }
        assertEquals(0, repository.appLauncherIconSetCalls)
    }

    @Test
    fun `live preferences hydrate current icon without discarding a provisional choice`() = runTest {
        val viewModel = newViewModel()
        repository.emitAppLauncherIcon(AppLauncherIcon.RF1)
        assertEquals(AppLauncherIcon.RF1, viewModel.state.value.pendingAppLauncherIcon)

        repository.emitAppLauncherIcon(AppLauncherIcon.CLASSIC)
        viewModel.submit(SettingsIntent.AppLauncherIconChanged(AppLauncherIcon.RF1))
        repository.emitAppLauncherIcon(AppLauncherIcon.valueOf("ROSE"))
        assertEquals(AppLauncherIcon.CLASSIC, viewModel.state.value.appLauncherIcon)
        assertEquals(AppLauncherIcon.RF1, viewModel.state.value.pendingAppLauncherIcon)
    }

    @Test
    fun `post line spacing hydrates and ignores duplicate or concurrent writes until committed`() = runTest {
        val commit = CompletableDeferred<Unit>()
        repository.postLineSpacing.value = PostLineSpacing.TIGHT
        repository.postLineSpacingCommitGate = commit
        val viewModel = newViewModel()
        assertEquals(PostLineSpacing.TIGHT, viewModel.state.value.postLineSpacing)

        viewModel.submit(SettingsIntent.PostLineSpacingChanged(PostLineSpacing.TIGHT))
        viewModel.submit(SettingsIntent.PostLineSpacingChanged(PostLineSpacing.AIRY))
        viewModel.submit(SettingsIntent.PostLineSpacingChanged(PostLineSpacing.NORMAL))
        repository.postLineSpacing.value = PostLineSpacing.NORMAL
        assertEquals(listOf(PostLineSpacing.AIRY), repository.postLineSpacingWrites)
        assertEquals(PostLineSpacing.AIRY, viewModel.state.value.postLineSpacing)
        assertFalse(viewModel.state.value.canChangePostLineSpacing)

        commit.complete(Unit)
        assertEquals(PostLineSpacing.AIRY, repository.postLineSpacing.value)
        assertTrue(viewModel.state.value.canChangePostLineSpacing)
        repository.postLineSpacing.value = PostLineSpacing.TIGHT
        assertEquals(PostLineSpacing.TIGHT, viewModel.state.value.postLineSpacing)
    }

    @Test
    fun `failed line spacing write restores the previous preset and allows a retry`() = runTest {
        val commit = CompletableDeferred<Unit>()
        repository.postLineSpacingCommitGate = commit
        repository.postLineSpacing.value = PostLineSpacing.AIRY
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.PostLineSpacingChanged(PostLineSpacing.TIGHT))
        commit.completeExceptionally(IllegalStateException("Write failed"))
        assertEquals(PostLineSpacing.AIRY, viewModel.state.value.postLineSpacing)
        assertTrue(viewModel.state.value.postLineSpacingError)
        assertTrue(viewModel.state.value.canChangePostLineSpacing)

        repository.postLineSpacingCommitGate = null
        viewModel.submit(SettingsIntent.PostLineSpacingChanged(PostLineSpacing.TIGHT))
        assertFalse(viewModel.state.value.postLineSpacingError)
        assertEquals(PostLineSpacing.TIGHT, repository.postLineSpacing.value)
    }

    @Test
    fun `neighbour image mode follows storage and rolls back a failed write`() = runTest {
        val viewModel = newViewModel()
        assertEquals(NeighbourImagePreload.UNMETERED, viewModel.state.value.neighbourImagePreload)
        viewModel.submit(SettingsIntent.NeighbourImagePreloadChanged(NeighbourImagePreload.ALWAYS))
        assertEquals(NeighbourImagePreload.ALWAYS, repository.observeNeighbourImagePreload().value)
        repository.setNeighbourImagePreload(NeighbourImagePreload.NEVER)
        assertEquals(NeighbourImagePreload.NEVER, viewModel.state.value.neighbourImagePreload)
        repository.failOnPreloadSet = true
        viewModel.submit(SettingsIntent.NeighbourImagePreloadChanged(NeighbourImagePreload.ALWAYS))
        assertEquals(NeighbourImagePreload.NEVER, viewModel.state.value.neighbourImagePreload)
        assertFalse(viewModel.state.value.isUpdatingNeighbourImagePreload)
        assertTrue(viewModel.state.value.neighbourImagePreloadError)
    }

    @Test
    fun `init hydrates the post image max width from storage`() = runTest {
        repository.emitPostImageMaxWidth(PostImageMaxWidth.P90)

        val viewModel = newViewModel()

        assertEquals(PostImageMaxWidth.P90, viewModel.state.value.postImageMaxWidth)
    }

    @Test
    fun `PostImageMaxWidthChanged persists the new width and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals(PostImageMaxWidth.DEFAULT, viewModel.state.value.postImageMaxWidth)

        viewModel.submit(SettingsIntent.PostImageMaxWidthChanged(PostImageMaxWidth.P100))

        val state = viewModel.state.value
        assertEquals(PostImageMaxWidth.P100, state.postImageMaxWidth)
        assertFalse(state.isUpdatingPostImageMaxWidth)
        assertFalse(state.postImageMaxWidthError)
        assertEquals(1, repository.postImageMaxWidthSetCalls)
        assertEquals(PostImageMaxWidth.P100, repository.lastPostImageMaxWidthSet)
    }

    @Test
    fun `PostImageMaxWidthChanged reverts to the previous width and raises the error flag on persist failure`() =
        runTest {
            repository.failOnPostImageMaxWidthSet = true
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.PostImageMaxWidthChanged(PostImageMaxWidth.P90))

            val state = viewModel.state.value
            assertEquals(PostImageMaxWidth.DEFAULT, state.postImageMaxWidth)
            assertFalse(state.isUpdatingPostImageMaxWidth)
            assertTrue(state.postImageMaxWidthError)
        }

    @Test
    fun `init hydrates the post image corners from storage`() = runTest {
        repository.emitPostImageCorners(PostImageCorners.SOFT)

        val viewModel = newViewModel()

        assertEquals(PostImageCorners.SOFT, viewModel.state.value.postImageCorners)
    }

    @Test
    fun `PostImageCornersChanged persists the new shape and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals(PostImageCorners.DEFAULT, viewModel.state.value.postImageCorners)

        viewModel.submit(SettingsIntent.PostImageCornersChanged(PostImageCorners.SQUARE))

        val state = viewModel.state.value
        assertEquals(PostImageCorners.SQUARE, state.postImageCorners)
        assertFalse(state.isUpdatingPostImageCorners)
        assertFalse(state.postImageCornersError)
        assertEquals(1, repository.postImageCornersSetCalls)
        assertEquals(PostImageCorners.SQUARE, repository.lastPostImageCornersSet)
    }

    @Test
    fun `FontScaleChanged persists the new preset and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals("M is the default", FontScalePreference.M, viewModel.state.value.fontScale)

        viewModel.submit(SettingsIntent.FontScaleChanged(FontScalePreference.L))

        val state = viewModel.state.value
        assertEquals(FontScalePreference.L, state.fontScale)
        assertFalse(state.isUpdatingFontScale)
        assertFalse(state.fontScaleError)
        assertEquals(1, repository.fontScaleSetCalls)
        assertEquals(FontScalePreference.L, repository.lastFontScaleSet)
    }

    @Test
    fun `FontScaleChanged reverts to the previous preset and raises the error flag on persist failure`() = runTest {
        repository.failOnFontScaleSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.FontScaleChanged(FontScalePreference.S))

        val state = viewModel.state.value
        assertEquals("must revert to the previous preset on failure", FontScalePreference.M, state.fontScale)
        assertFalse(state.isUpdatingFontScale)
        assertTrue(state.fontScaleError)
    }

    @Test
    fun `TopicTopBarAutoHideChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("auto-hide is off by default", viewModel.state.value.topicTopBarAutoHide)

        viewModel.submit(SettingsIntent.TopicTopBarAutoHideChanged(true))

        assertTrue(viewModel.state.value.topicTopBarAutoHide)
        assertFalse(viewModel.state.value.isUpdatingTopicTopBarAutoHide)
        assertEquals(1, repository.topicTopBarAutoHideSetCalls)
    }

    @Test
    fun `TopicTopBarAutoHideChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnTopicTopBarAutoHideSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicTopBarAutoHideChanged(true))

        assertFalse("must revert to the previous value on failure", viewModel.state.value.topicTopBarAutoHide)
        assertFalse(viewModel.state.value.isUpdatingTopicTopBarAutoHide)
        assertTrue(viewModel.state.value.topicTopBarAutoHideError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Topic page FABs (#383)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates topicPageFabs from a persisted false`() = runTest {
        // The default is true — only a persisted opt-out exercises the hydration path.
        repository.emitTopicPageFabs(false)

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.topicPageFabs)
        assertFalse(viewModel.state.value.topicPageFabsError)
    }

    @Test
    fun `topicPageFabs - an external write after a settled local flip is reflected (#788)`() = runTest {
        // #788 re-sync contract: once the local opt-out settled, a later external write (another
        // Settings destination's VM) must be reflected, not shadowed by a touched-locally latch.
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicPageFabsChanged(false))
        assertFalse(
            "optimistic flip must reach the state synchronously",
            viewModel.state.value.topicPageFabs,
        )
        assertEquals(1, repository.topicPageFabsSetCalls)

        repository.emitTopicPageFabs(true)

        assertTrue(
            "an external write must be reflected after the local flip settled",
            viewModel.state.value.topicPageFabs,
        )
    }

    @Test
    fun `TopicPageFabsChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertTrue("page FABs are on by default", viewModel.state.value.topicPageFabs)

        viewModel.submit(SettingsIntent.TopicPageFabsChanged(false))

        assertFalse(viewModel.state.value.topicPageFabs)
        assertFalse(viewModel.state.value.isUpdatingTopicPageFabs)
        assertEquals(1, repository.topicPageFabsSetCalls)
    }

    @Test
    fun `TopicPageFabsChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnTopicPageFabsSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicPageFabsChanged(false))

        assertTrue("must revert to the previous value on failure", viewModel.state.value.topicPageFabs)
        assertFalse(viewModel.state.value.isUpdatingTopicPageFabs)
        assertTrue(viewModel.state.value.topicPageFabsError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Badge MP non lus (#313)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates mpUnreadBadge from a persisted false`() = runTest {
        // Default is true — only a persisted opt-out exercises the hydration path.
        repository.emitMpUnreadBadge(false)

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.mpUnreadBadge)
        assertFalse(viewModel.state.value.mpUnreadBadgeError)
    }

    @Test
    fun `MpUnreadBadgeChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertTrue("badge is on by default", viewModel.state.value.mpUnreadBadge)

        viewModel.submit(SettingsIntent.MpUnreadBadgeChanged(false))

        assertFalse(viewModel.state.value.mpUnreadBadge)
        assertFalse(viewModel.state.value.isUpdatingMpUnreadBadge)
        assertEquals(1, repository.mpUnreadBadgeSetCalls)
    }

    @Test
    fun `MpUnreadBadgeChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnMpUnreadBadgeSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.MpUnreadBadgeChanged(false))

        assertTrue("failed persist must revert to the previous value", viewModel.state.value.mpUnreadBadge)
        assertFalse(viewModel.state.value.isUpdatingMpUnreadBadge)
        assertTrue(viewModel.state.value.mpUnreadBadgeError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Sondages dépliés par défaut (#456)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates topicPollsExpanded from a persisted true`() = runTest {
        // Default is false — only a persisted opt-in exercises the hydration path.
        repository.emitTopicPollsExpanded(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.topicPollsExpanded)
        assertFalse(viewModel.state.value.topicPollsExpandedError)
    }

    @Test
    fun `TopicPollsExpandedChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("polls are collapsed by default", viewModel.state.value.topicPollsExpanded)

        viewModel.submit(SettingsIntent.TopicPollsExpandedChanged(true))

        assertTrue(viewModel.state.value.topicPollsExpanded)
        assertFalse(viewModel.state.value.isUpdatingTopicPollsExpanded)
        assertEquals(1, repository.topicPollsExpandedSetCalls)
    }

    @Test
    fun `TopicPollsExpandedChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnTopicPollsExpandedSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicPollsExpandedChanged(true))

        assertFalse("failed persist must revert to the previous value", viewModel.state.value.topicPollsExpanded)
        assertFalse(viewModel.state.value.isUpdatingTopicPollsExpanded)
        assertTrue(viewModel.state.value.topicPollsExpandedError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Unanswered poll expansion (#1170)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates topicUnansweredPollsExpanded from a persisted true`() = runTest {
        repository.emitTopicUnansweredPollsExpanded(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.topicUnansweredPollsExpanded)
        assertFalse(viewModel.state.value.topicUnansweredPollsExpandedError)
    }

    @Test
    fun `TopicUnansweredPollsExpandedChanged exposes an independent optimistic flip`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.blockTopicUnansweredPollsExpandedSetUntil = gate
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicUnansweredPollsExpandedChanged(true))

        val midFlight = viewModel.state.value
        assertTrue(midFlight.topicUnansweredPollsExpanded)
        assertTrue(midFlight.isUpdatingTopicUnansweredPollsExpanded)
        assertFalse(midFlight.canToggleTopicUnansweredPollsExpanded)
        assertFalse("the global poll setting remains independent", midFlight.topicPollsExpanded)

        gate.complete(Unit)

        assertTrue(viewModel.state.value.topicUnansweredPollsExpanded)
        assertFalse(viewModel.state.value.isUpdatingTopicUnansweredPollsExpanded)
        assertEquals(1, repository.topicUnansweredPollsExpandedSetCalls)
    }

    @Test
    fun `TopicUnansweredPollsExpandedChanged reverts and raises its error on persist failure`() = runTest {
        repository.failOnTopicUnansweredPollsExpandedSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicUnansweredPollsExpandedChanged(true))

        assertFalse(viewModel.state.value.topicUnansweredPollsExpanded)
        assertFalse(viewModel.state.value.isUpdatingTopicUnansweredPollsExpanded)
        assertTrue(viewModel.state.value.topicUnansweredPollsExpandedError)
        assertEquals(1, repository.topicUnansweredPollsExpandedSetCalls)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Author signatures (#330)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates topicSignatures from a persisted true`() = runTest {
        // Default is false — only a persisted opt-in exercises the hydration path.
        repository.emitTopicSignatures(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.topicSignatures)
        assertFalse(viewModel.state.value.topicSignaturesError)
    }

    @Test
    fun `TopicSignaturesChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("signatures are hidden by default", viewModel.state.value.topicSignatures)

        viewModel.submit(SettingsIntent.TopicSignaturesChanged(true))

        assertTrue(viewModel.state.value.topicSignatures)
        assertFalse(viewModel.state.value.isUpdatingTopicSignatures)
        assertEquals(1, repository.topicSignaturesSetCalls)
    }

    @Test
    fun `TopicSignaturesChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnTopicSignaturesSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.TopicSignaturesChanged(true))

        assertFalse("failed persist must revert to the previous value", viewModel.state.value.topicSignatures)
        assertFalse(viewModel.state.value.isUpdatingTopicSignatures)
        assertTrue(viewModel.state.value.topicSignaturesError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Fold long quotes (#332)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates foldLongQuotes from a persisted false`() = runTest {
        // Default is true — only a persisted opt-OUT exercises the hydration path.
        repository.emitFoldLongQuotes(false)

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.foldLongQuotes)
        assertFalse(viewModel.state.value.foldLongQuotesError)
    }

    @Test
    fun `FoldLongQuotesChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertTrue("long quotes fold by default", viewModel.state.value.foldLongQuotes)

        viewModel.submit(SettingsIntent.FoldLongQuotesChanged(false))

        assertFalse(viewModel.state.value.foldLongQuotes)
        assertFalse(viewModel.state.value.isUpdatingFoldLongQuotes)
        assertEquals(1, repository.foldLongQuotesSetCalls)
    }

    @Test
    fun `FoldLongQuotesChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnFoldLongQuotesSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.FoldLongQuotesChanged(false))

        assertTrue("failed persist must revert to the previous value", viewModel.state.value.foldLongQuotes)
        assertFalse(viewModel.state.value.isUpdatingFoldLongQuotes)
        assertTrue(viewModel.state.value.foldLongQuotesError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Full-width posts (#884)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates fullWidthPosts from a persisted true`() = runTest {
        // Default is false — only a persisted opt-IN exercises the hydration path.
        repository.emitFullWidthPosts(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.fullWidthPosts)
        assertFalse(viewModel.state.value.fullWidthPostsError)
    }

    @Test
    fun `FullWidthPostsChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("posts keep the card inset by default", viewModel.state.value.fullWidthPosts)

        viewModel.submit(SettingsIntent.FullWidthPostsChanged(true))

        assertTrue(viewModel.state.value.fullWidthPosts)
        assertFalse(viewModel.state.value.isUpdatingFullWidthPosts)
        assertEquals(1, repository.fullWidthPostsSetCalls)
    }

    @Test
    fun `FullWidthPostsChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnFullWidthPostsSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.FullWidthPostsChanged(true))

        assertFalse("failed persist must revert to the previous value", viewModel.state.value.fullWidthPosts)
        assertFalse(viewModel.state.value.isUpdatingFullWidthPosts)
        assertTrue(viewModel.state.value.fullWidthPostsError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Ego highlights (#874)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates the two Ego switches from persisted opt-outs`() = runTest {
        repository.emitEgoQuoteEnabled(false)
        repository.emitEgoPostEnabled(false)

        val state = newViewModel().state.value

        assertFalse(state.egoQuoteEnabled)
        assertFalse(state.egoQuoteError)
        assertFalse(state.egoPostEnabled)
        assertFalse(state.egoPostError)
    }

    @Test
    fun `EgoQuoteChanged exposes an independent optimistic flip while persisting`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.blockEgoQuoteSetUntil = gate
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.EgoQuoteChanged(false))

        val midFlight = viewModel.state.value
        assertFalse(midFlight.egoQuoteEnabled)
        assertTrue(midFlight.isUpdatingEgoQuote)
        assertFalse(midFlight.canToggleEgoQuote)
        assertTrue("EgoPost must remain independent", midFlight.egoPostEnabled)

        gate.complete(Unit)
        assertFalse(viewModel.state.value.isUpdatingEgoQuote)
        assertEquals(1, repository.egoQuoteSetCalls)
    }

    @Test
    fun `EgoPostChanged exposes an independent optimistic flip while persisting`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.blockEgoPostSetUntil = gate
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.EgoPostChanged(false))

        val midFlight = viewModel.state.value
        assertFalse(midFlight.egoPostEnabled)
        assertTrue(midFlight.isUpdatingEgoPost)
        assertFalse(midFlight.canToggleEgoPost)
        assertTrue("EgoQuote must remain independent", midFlight.egoQuoteEnabled)

        gate.complete(Unit)
        assertFalse(viewModel.state.value.isUpdatingEgoPost)
        assertEquals(1, repository.egoPostSetCalls)
    }

    @Test
    fun `EgoQuoteChanged reverts and raises its error on persist failure`() = runTest {
        repository.failOnEgoQuoteSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.EgoQuoteChanged(false))

        assertTrue(viewModel.state.value.egoQuoteEnabled)
        assertFalse(viewModel.state.value.isUpdatingEgoQuote)
        assertTrue(viewModel.state.value.egoQuoteError)
        assertFalse(viewModel.state.value.egoPostError)
    }

    @Test
    fun `EgoPostChanged reverts and raises its error on persist failure`() = runTest {
        repository.failOnEgoPostSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.EgoPostChanged(false))

        assertTrue(viewModel.state.value.egoPostEnabled)
        assertFalse(viewModel.state.value.isUpdatingEgoPost)
        assertTrue(viewModel.state.value.egoPostError)
        assertFalse(viewModel.state.value.egoQuoteError)
    }

    @Test
    fun `init hydrates showScrollbar from a persisted false`() = runTest {
        // #105 — default is true; only a persisted opt-OUT exercises the hydration path.
        repository.emitShowScrollbar(false)

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.showScrollbar)
        assertFalse(viewModel.state.value.showScrollbarError)
    }

    @Test
    fun `ShowScrollbarChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertTrue("scrollbar shown by default", viewModel.state.value.showScrollbar)

        viewModel.submit(SettingsIntent.ShowScrollbarChanged(false))

        assertFalse(viewModel.state.value.showScrollbar)
        assertFalse(viewModel.state.value.isUpdatingShowScrollbar)
        assertEquals(1, repository.showScrollbarSetCalls)
    }

    @Test
    fun `ShowScrollbarChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnShowScrollbarSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ShowScrollbarChanged(false))

        assertTrue("failed persist must revert to the previous value", viewModel.state.value.showScrollbar)
        assertFalse(viewModel.state.value.isUpdatingShowScrollbar)
        assertTrue(viewModel.state.value.showScrollbarError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Hide system navigation bar (#518)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates hideSystemNavBar from a persisted true`() = runTest {
        // Default is false — only a persisted opt-in exercises the hydration path.
        repository.emitHideSystemNavBar(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.hideSystemNavBar)
        assertFalse(viewModel.state.value.hideSystemNavBarError)
    }

    @Test
    fun `HideSystemNavBarChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("nav bar shown by default", viewModel.state.value.hideSystemNavBar)

        viewModel.submit(SettingsIntent.HideSystemNavBarChanged(true))

        assertTrue(viewModel.state.value.hideSystemNavBar)
        assertFalse(viewModel.state.value.isUpdatingHideSystemNavBar)
        assertEquals(1, repository.hideSystemNavBarSetCalls)
    }

    @Test
    fun `HideSystemNavBarChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnHideSystemNavBarSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.HideSystemNavBarChanged(true))

        assertFalse("failed persist must revert to the previous value", viewModel.state.value.hideSystemNavBar)
        assertFalse(viewModel.state.value.isUpdatingHideSystemNavBar)
        assertTrue(viewModel.state.value.hideSystemNavBarError)
    }

    @Test
    fun `init hydrates immersiveBackButton from a persisted false`() = runTest {
        // Default is true — only a persisted opt-OUT exercises the hydration path.
        repository.emitImmersiveBackButton(false)

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.immersiveBackButton)
        assertFalse(viewModel.state.value.immersiveBackButtonError)
    }

    @Test
    fun `ImmersiveBackButtonChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertTrue("back button on by default", viewModel.state.value.immersiveBackButton)

        viewModel.submit(SettingsIntent.ImmersiveBackButtonChanged(false))

        assertFalse(viewModel.state.value.immersiveBackButton)
        assertFalse(viewModel.state.value.isUpdatingImmersiveBackButton)
        assertEquals(1, repository.immersiveBackButtonSetCalls)
    }

    @Test
    fun `ImmersiveBackButtonChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnImmersiveBackButtonSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ImmersiveBackButtonChanged(false))

        assertTrue("failed persist must revert to the previous value", viewModel.state.value.immersiveBackButton)
        assertFalse(viewModel.state.value.isUpdatingImmersiveBackButton)
        assertTrue(viewModel.state.value.immersiveBackButtonError)
    }

    @Test
    fun `init hydrates immersiveNavBarReveal from a persisted mode`() = runTest {
        repository.emitImmersiveNavBarReveal(ImmersiveNavBarReveal.AT_BOTTOM)

        val viewModel = newViewModel()

        assertEquals(ImmersiveNavBarReveal.AT_BOTTOM, viewModel.state.value.immersiveNavBarReveal)
        assertFalse(viewModel.state.value.immersiveNavBarRevealError)
    }

    @Test
    fun `ImmersiveNavBarRevealChanged persists the chosen mode`() = runTest {
        val viewModel = newViewModel()
        assertEquals(ImmersiveNavBarReveal.MANUAL, viewModel.state.value.immersiveNavBarReveal)

        viewModel.submit(SettingsIntent.ImmersiveNavBarRevealChanged(ImmersiveNavBarReveal.ON_SCROLL_UP))

        assertEquals(ImmersiveNavBarReveal.ON_SCROLL_UP, viewModel.state.value.immersiveNavBarReveal)
        assertFalse(viewModel.state.value.isUpdatingImmersiveNavBarReveal)
        assertEquals(1, repository.immersiveNavBarRevealSetCalls)
    }

    @Test
    fun `ImmersiveNavBarRevealChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnImmersiveNavBarRevealSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ImmersiveNavBarRevealChanged(ImmersiveNavBarReveal.AT_BOTTOM))

        assertEquals(
            "failed persist must revert to the previous mode",
            ImmersiveNavBarReveal.MANUAL,
            viewModel.state.value.immersiveNavBarReveal,
        )
        assertFalse(viewModel.state.value.isUpdatingImmersiveNavBarReveal)
        assertTrue(viewModel.state.value.immersiveNavBarRevealError)
    }

    @Test
    fun `init hydrates custom accent input from a persisted custom RGB`() = runTest {
        repository.emitThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF)),
        )

        val viewModel = newViewModel()

        assertEquals(ThemeAccent.Custom(rgb = 0x12ABEF), viewModel.state.value.themeColorPreferences.accent)
        assertEquals("#12ABEF", viewModel.state.value.customAccentHexInput)
        assertFalse(viewModel.state.value.customAccentHexError)
    }

    @Test
    fun `init keeps preset accent input empty and exposes the preset seed as placeholder`() = runTest {
        repository.emitThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.BLUE)),
        )

        val viewModel = newViewModel()
        val state = viewModel.state.value

        assertEquals(ThemeAccent.Preset(AccentPreset.BLUE), state.themeColorPreferences.accent)
        assertEquals("", state.customAccentHexInput)
        assertEquals("", state.customAccentHexSyncedInput)
        assertEquals("#1976D2", state.customAccentHexPlaceholder)
        assertNull(state.customAccentPreviewRgb)
        assertFalse(state.customAccentHexError)
    }

    @Test
    fun `theme colour emission keeps dirty custom accent input`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.CustomAccentHexChanged("#12"))
        repository.emitThemeColorPreferences(ThemeColorPreferences(dynamicColorEnabled = true))

        val state = viewModel.state.value
        assertEquals("#12", state.customAccentHexInput)
        assertEquals("", state.customAccentHexSyncedInput)
        assertEquals(ThemeColorPreferences(dynamicColorEnabled = true), state.themeColorPreferences)
        assertFalse(state.customAccentHexError)
    }

    @Test
    fun `ThemeAccentPresetChanged persists the chosen preset`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ThemeAccentPresetChanged(AccentPreset.ROUGE_REDFACE1))

        val expected = ThemeColorPreferences(accent = ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1))
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertFalse(viewModel.state.value.isUpdatingThemeColors)
        assertEquals(1, repository.themeColorPreferencesSetCalls)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `ThemeAccentPresetChanged clears the custom field and updates the placeholder`() = runTest {
        repository.emitThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF)),
        )
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ThemeAccentPresetChanged(AccentPreset.ROUGE_REDFACE1))

        val state = viewModel.state.value
        assertEquals(ThemeAccent.Preset(AccentPreset.ROUGE_REDFACE1), state.themeColorPreferences.accent)
        assertEquals("", state.customAccentHexInput)
        assertEquals("", state.customAccentHexSyncedInput)
        assertEquals("#F44336", state.customAccentHexPlaceholder)
        assertNull(state.customAccentPreviewRgb)
    }

    @Test
    fun `CustomAccentHexCommitted persists a normalized RGB value`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.CustomAccentHexChanged("12abef"))
        viewModel.submit(SettingsIntent.CustomAccentHexCommitted)

        val expected = ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF))
        assertEquals(expected, viewModel.state.value.themeColorPreferences)
        assertEquals("#12ABEF", viewModel.state.value.customAccentHexInput)
        assertFalse(viewModel.state.value.customAccentHexError)
        assertEquals(expected, repository.lastThemeColorPreferencesSet)
    }

    @Test
    fun `CustomAccentHexCommitted ignores an unchanged synchronized custom value`() = runTest {
        repository.emitThemeColorPreferences(
            ThemeColorPreferences(accent = ThemeAccent.Custom(rgb = 0x12ABEF)),
        )
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.CustomAccentHexCommitted)

        assertEquals(ThemeAccent.Custom(rgb = 0x12ABEF), viewModel.state.value.themeColorPreferences.accent)
        assertEquals("#12ABEF", viewModel.state.value.customAccentHexInput)
        assertFalse(viewModel.state.value.customAccentHexError)
        assertEquals(0, repository.themeColorPreferencesSetCalls)
    }

    @Test
    fun `CustomAccentHexCommitted ignores a value matching the effective preset seed`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.CustomAccentHexChanged("#A62C2C"))
        viewModel.submit(SettingsIntent.CustomAccentHexCommitted)

        assertEquals(ThemeColorPreferences(), viewModel.state.value.themeColorPreferences)
        assertEquals("", viewModel.state.value.customAccentHexInput)
        assertFalse(viewModel.state.value.customAccentHexError)
        assertEquals(0, repository.themeColorPreferencesSetCalls)
    }

    @Test
    fun `CustomAccentHexCommitted rejects invalid hex without writing repository`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.CustomAccentHexChanged("#12GG00"))
        viewModel.submit(SettingsIntent.CustomAccentHexCommitted)

        assertEquals(ThemeColorPreferences(), viewModel.state.value.themeColorPreferences)
        assertTrue(viewModel.state.value.customAccentHexError)
        assertEquals(0, repository.themeColorPreferencesSetCalls)
    }

    @Test
    fun `theme accent preset reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnThemeColorPreferencesSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ThemeAccentPresetChanged(AccentPreset.BLUE))

        assertEquals(
            "failed persist must revert to the previous colour bundle",
            ThemeColorPreferences(),
            viewModel.state.value.themeColorPreferences,
        )
        assertFalse(viewModel.state.value.isUpdatingThemeColors)
        assertTrue(viewModel.state.value.themeColorsError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Debug bounds overlay (#445)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates debugBoundsOverlay from a persisted true`() = runTest {
        // Default is false — only a persisted opt-in exercises the hydration path.
        repository.emitDebugBoundsOverlay(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.debugBoundsOverlay)
        assertFalse(viewModel.state.value.debugBoundsOverlayError)
    }

    @Test
    fun `DebugBoundsOverlayChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("overlay is off by default", viewModel.state.value.debugBoundsOverlay)

        viewModel.submit(SettingsIntent.DebugBoundsOverlayChanged(true))

        assertTrue(viewModel.state.value.debugBoundsOverlay)
        assertFalse(viewModel.state.value.isUpdatingDebugBoundsOverlay)
        assertEquals(1, repository.debugBoundsOverlaySetCalls)
    }

    @Test
    fun `DebugBoundsOverlayChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnDebugBoundsOverlaySet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.DebugBoundsOverlayChanged(true))

        assertFalse("failed persist must revert to the previous value", viewModel.state.value.debugBoundsOverlay)
        assertFalse(viewModel.state.value.isUpdatingDebugBoundsOverlay)
        assertTrue(viewModel.state.value.debugBoundsOverlayError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // External-link app chooser (#1207)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates alwaysAskLinkApp from the persisted preference`() = runTest {
        repository.emitAlwaysAskLinkApp(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.alwaysAskLinkApp)
        assertFalse(viewModel.state.value.alwaysAskLinkAppError)
    }

    @Test
    fun `AlwaysAskLinkAppChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse(viewModel.state.value.alwaysAskLinkApp)

        viewModel.submit(SettingsIntent.AlwaysAskLinkAppChanged(true))

        assertTrue(viewModel.state.value.alwaysAskLinkApp)
        assertFalse(viewModel.state.value.isUpdatingAlwaysAskLinkApp)
        assertEquals(1, repository.alwaysAskLinkAppSetCalls)
    }

    @Test
    fun `AlwaysAskLinkAppChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnAlwaysAskLinkAppSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.AlwaysAskLinkAppChanged(true))

        assertFalse(viewModel.state.value.alwaysAskLinkApp)
        assertFalse(viewModel.state.value.isUpdatingAlwaysAskLinkApp)
        assertTrue(viewModel.state.value.alwaysAskLinkAppError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Confirm before posting (#312)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates confirmBeforePosting from the persisted preference`() = runTest {
        repository.emitConfirmBeforePosting(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.confirmBeforePosting)
        assertFalse(viewModel.state.value.confirmBeforePostingError)
    }

    @Test
    fun `ConfirmBeforePostingChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("confirm-before-posting is off by default", viewModel.state.value.confirmBeforePosting)

        viewModel.submit(SettingsIntent.ConfirmBeforePostingChanged(true))

        assertTrue(viewModel.state.value.confirmBeforePosting)
        assertFalse(viewModel.state.value.isUpdatingConfirmBeforePosting)
        assertEquals(1, repository.confirmBeforePostingSetCalls)
    }

    @Test
    fun `ConfirmBeforePostingChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnConfirmBeforePostingSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.ConfirmBeforePostingChanged(true))

        assertFalse("must revert to the previous value on failure", viewModel.state.value.confirmBeforePosting)
        assertFalse(viewModel.state.value.isUpdatingConfirmBeforePosting)
        assertTrue(viewModel.state.value.confirmBeforePostingError)
    }

    @Test
    fun `QuoteCardsEnabledChanged persists the flip`() = runTest {
        val viewModel = newViewModel()
        assertFalse("#805 — quote cards are OFF by default (inline BBCode)", viewModel.state.value.quoteCardsEnabled)

        viewModel.submit(SettingsIntent.QuoteCardsEnabledChanged(true))

        assertTrue(viewModel.state.value.quoteCardsEnabled)
        assertFalse(viewModel.state.value.isUpdatingQuoteCardsEnabled)
        assertEquals(1, repository.quoteCardsEnabledSetCalls)
    }

    @Test
    fun `QuoteCardsEnabledChanged reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnQuoteCardsEnabledSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.QuoteCardsEnabledChanged(true))

        assertFalse("must revert to the previous value on failure", viewModel.state.value.quoteCardsEnabled)
        assertFalse(viewModel.state.value.isUpdatingQuoteCardsEnabled)
        assertTrue(viewModel.state.value.quoteCardsEnabledError)
    }

    // ──────────────────────────────────────────────────────────────────────
    // Writing surface preset (#806)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `writingSurfacePreset re-syncs continuously from the persisted preference (#788)`() = runTest {
        val viewModel = newViewModel()
        assertEquals(
            "#951 — FULL_EDITOR is the default (the sheet is experimental opt-in)",
            WritingSurfacePreset.FULL_EDITOR,
            viewModel.state.value.writingSurfacePreset,
        )

        // An external write (another SettingsViewModel instance, or any other writer) must land
        // in THIS instance too — the #788 continuous re-sync, not a one-shot hydration.
        repository.emitWritingSurfacePreset(WritingSurfacePreset.SHEET_EXCEPT_QUOTES)

        assertEquals(WritingSurfacePreset.SHEET_EXCEPT_QUOTES, viewModel.state.value.writingSurfacePreset)
    }

    @Test
    fun `SetWritingSurfacePreset persists the pick`() = runTest {
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SetWritingSurfacePreset(WritingSurfacePreset.FULL_EDITOR))

        assertEquals(WritingSurfacePreset.FULL_EDITOR, viewModel.state.value.writingSurfacePreset)
        assertFalse(viewModel.state.value.isUpdatingWritingSurfacePreset)
        assertEquals(1, repository.writingSurfacePresetSetCalls)
    }

    @Test
    fun `SetWritingSurfacePreset reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnWritingSurfacePresetSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SetWritingSurfacePreset(WritingSurfacePreset.SHEET))

        assertEquals(
            "must revert to the previous value on failure",
            WritingSurfacePreset.FULL_EDITOR,
            viewModel.state.value.writingSurfacePreset,
        )
        assertFalse(viewModel.state.value.isUpdatingWritingSurfacePreset)
        assertTrue(viewModel.state.value.writingSurfacePresetError)
    }

    @Test
    fun `imagePickerMode re-syncs continuously including after a local pick`() = runTest {
        repository.emitImagePickerMode(ImagePickerMode.DOCUMENT_PICKER)
        val viewModel = newViewModel()
        assertEquals(ImagePickerMode.DOCUMENT_PICKER, viewModel.state.value.imagePickerMode)

        repository.emitImagePickerMode(ImagePickerMode.PHOTO_PICKER)
        assertEquals(ImagePickerMode.PHOTO_PICKER, viewModel.state.value.imagePickerMode)

        viewModel.submit(SettingsIntent.SetImagePickerMode(ImagePickerMode.DOCUMENT_PICKER))
        assertTrue(viewModel.state.value.imagePickerModeTouchedLocally)
        assertEquals(ImagePickerMode.DOCUMENT_PICKER, viewModel.state.value.imagePickerMode)

        repository.emitImagePickerMode(ImagePickerMode.PHOTO_PICKER)
        assertEquals(ImagePickerMode.PHOTO_PICKER, viewModel.state.value.imagePickerMode)
    }

    @Test
    fun `SetImagePickerMode persists the pick`() = runTest {
        val viewModel = newViewModel()
        assertEquals(ImagePickerMode.PHOTO_PICKER, viewModel.state.value.imagePickerMode)

        viewModel.submit(SettingsIntent.SetImagePickerMode(ImagePickerMode.DOCUMENT_PICKER))

        assertEquals(ImagePickerMode.DOCUMENT_PICKER, repository.observeImagePickerMode().first())
        assertEquals(ImagePickerMode.DOCUMENT_PICKER, viewModel.state.value.imagePickerMode)
        assertFalse(viewModel.state.value.isUpdatingImagePickerMode)
        assertFalse(viewModel.state.value.imagePickerModeError)
        assertTrue(viewModel.state.value.canChangeImagePickerMode)
        assertEquals(1, repository.imagePickerModeSetCalls)
    }

    @Test
    fun `SetImagePickerMode reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnImagePickerModeSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SetImagePickerMode(ImagePickerMode.DOCUMENT_PICKER))

        assertEquals(ImagePickerMode.PHOTO_PICKER, viewModel.state.value.imagePickerMode)
        assertEquals(ImagePickerMode.PHOTO_PICKER, repository.observeImagePickerMode().first())
        assertFalse(viewModel.state.value.isUpdatingImagePickerMode)
        assertTrue(viewModel.state.value.imagePickerModeError)
        assertTrue(viewModel.state.value.canChangeImagePickerMode)
    }

    @Test
    fun `init hydrates the experimental MPStorage write opt-in from the persisted preference`() = runTest {
        repository.emitSyncPrivateMessagesWriteEnabled(true)

        val viewModel = newViewModel()

        assertTrue(viewModel.state.value.syncPrivateMessagesWriteEnabled)
        assertFalse(viewModel.state.value.syncPrivateMessagesWriteEnabledError)
    }

    @Test
    fun `the MPStorage write opt-in is OFF by default and a flip persists`() = runTest {
        val viewModel = newViewModel()
        assertFalse(
            "the experimental write opt-in must be off by default",
            viewModel.state.value.syncPrivateMessagesWriteEnabled,
        )

        viewModel.submit(SettingsIntent.SyncPrivateMessagesWriteEnabledChanged(true))

        assertTrue(viewModel.state.value.syncPrivateMessagesWriteEnabled)
        assertFalse(viewModel.state.value.isUpdatingSyncPrivateMessagesWriteEnabled)
        assertEquals(1, repository.syncPrivateMessagesWriteEnabledSetCalls)
    }

    @Test
    fun `the MPStorage write opt-in reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnSyncPrivateMessagesWriteEnabledSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SyncPrivateMessagesWriteEnabledChanged(true))

        assertFalse(
            "must revert to the previous value on failure",
            viewModel.state.value.syncPrivateMessagesWriteEnabled,
        )
        assertFalse(viewModel.state.value.isUpdatingSyncPrivateMessagesWriteEnabled)
        assertTrue(viewModel.state.value.syncPrivateMessagesWriteEnabledError)
    }

    @Test
    fun `themeMode - an external write after a settled local change is reflected (#788)`() =
        runTest {
            // #788 re-sync contract for the enum shape: after the local DARK settled, an external
            // LIGHT (e.g. written from the Display sub-page's own VM) must land here too.
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.ThemeModeChanged(ThemeMode.DARK))
            assertEquals(
                "optimistic flip must reach the state synchronously",
                ThemeMode.DARK,
                viewModel.state.value.themeMode,
            )
            assertFalse(viewModel.state.value.isUpdatingThemeMode)
            assertEquals(1, repository.themeModeSetCalls)
            assertEquals(ThemeMode.DARK, repository.lastThemeModeSet)

            repository.emitThemeMode(ThemeMode.LIGHT)

            val finalState = viewModel.state.value
            assertEquals(
                "an external write must be reflected after the local change settled",
                ThemeMode.LIGHT,
                finalState.themeMode,
            )
            assertFalse(finalState.isUpdatingThemeMode)
            assertFalse(finalState.themeModeError)
        }

    @Test
    fun `displayDensity - an external write after a settled local change is reflected (#788)`() =
        runTest {
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.DisplayDensityChanged(DisplayDensity.COMPACT))
            assertEquals(DisplayDensity.COMPACT, viewModel.state.value.displayDensity)
            assertEquals(1, repository.displayDensitySetCalls)
            assertEquals(DisplayDensity.COMPACT, repository.lastDisplayDensitySet)

            repository.emitDisplayDensity(DisplayDensity.COMFORT)

            val finalState = viewModel.state.value
            assertEquals(
                "an external write must be reflected after the local change settled",
                DisplayDensity.COMFORT,
                finalState.displayDensity,
            )
            assertFalse(finalState.isUpdatingDisplayDensity)
            assertFalse(finalState.displayDensityError)
        }

    @Test
    fun `fontScale - an external write after a settled local change is reflected (#788)`() =
        runTest {
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.FontScaleChanged(FontScalePreference.L))
            assertEquals(FontScalePreference.L, viewModel.state.value.fontScale)
            assertEquals(1, repository.fontScaleSetCalls)
            assertEquals(FontScalePreference.L, repository.lastFontScaleSet)

            repository.emitFontScale(FontScalePreference.M)

            val finalState = viewModel.state.value
            assertEquals(
                "an external write must be reflected after the local change settled",
                FontScalePreference.M,
                finalState.fontScale,
            )
            assertFalse(finalState.isUpdatingFontScale)
            assertFalse(finalState.fontScaleError)
        }

    // ──────────────────────────────────────────────────────────────────────
    // Hébergeur d'images — provider + imgur Client-ID (#459)
    // ──────────────────────────────────────────────────────────────────────

    @Test
    fun `init hydrates upload provider and imgur client id from storage`() = runTest {
        repository.emitUploadProvider(UploadProviderId.IMGUR)
        repository.emitImgurClientId("abc123")

        val viewModel = newViewModel()
        val state = viewModel.state.value

        assertEquals(UploadProviderId.IMGUR, state.uploadProvider)
        assertEquals("abc123", state.imgurClientId)
    }

    @Test
    fun `SetUploadProvider persists the new provider and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals("DIBERIE is the default", UploadProviderId.DIBERIE, viewModel.state.value.uploadProvider)

        viewModel.submit(SettingsIntent.SetUploadProvider(UploadProviderId.IMGUR))

        val state = viewModel.state.value
        assertEquals(UploadProviderId.IMGUR, state.uploadProvider)
        assertFalse(state.isUpdatingUploadProvider)
        assertFalse(state.uploadProviderError)
        assertEquals(1, repository.uploadProviderSetCalls)
        assertEquals(UploadProviderId.IMGUR, repository.lastUploadProviderSet)
    }

    @Test
    fun `SetUploadProvider reverts to the previous provider and raises the error flag on persist failure`() =
        runTest {
            repository.failOnUploadProviderSet = true
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.SetUploadProvider(UploadProviderId.IMGUR))

            val state = viewModel.state.value
            assertEquals(
                "must revert to the previous provider on failure",
                UploadProviderId.DIBERIE,
                state.uploadProvider,
            )
            assertFalse(state.isUpdatingUploadProvider)
            assertTrue(state.uploadProviderError)
        }

    @Test
    fun `SetEditorImageInsert persists the new mode and clears the updating flag`() = runTest {
        val viewModel = newViewModel()
        assertEquals("REDUCED is the default", EditorImageInsert.REDUCED, viewModel.state.value.editorImageInsert)

        viewModel.submit(SettingsIntent.SetEditorImageInsert(EditorImageInsert.FULL))

        val state = viewModel.state.value
        assertEquals(EditorImageInsert.FULL, state.editorImageInsert)
        assertFalse(state.isUpdatingEditorImageInsert)
        assertFalse(state.editorImageInsertError)
        assertEquals(EditorImageInsert.FULL, repository.lastEditorImageInsertSet)
    }

    @Test
    fun `SetEditorImageInsert reverts and raises the error flag on persist failure`() = runTest {
        repository.failOnEditorImageInsertSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SetEditorImageInsert(EditorImageInsert.FULL))

        val state = viewModel.state.value
        assertEquals("must revert on failure", EditorImageInsert.REDUCED, state.editorImageInsert)
        assertFalse(state.isUpdatingEditorImageInsert)
        assertTrue(state.editorImageInsertError)
    }

    @Test
    fun `SetImgurClientId persists the text and exposes it`() = runTest {
        val viewModel = newViewModel()
        assertEquals("client id is empty by default", "", viewModel.state.value.imgurClientId)

        viewModel.submit(SettingsIntent.SetImgurClientId("CID-42"))

        val state = viewModel.state.value
        assertEquals("CID-42", state.imgurClientId)
        assertFalse(state.imgurClientIdError)
        assertEquals(1, repository.imgurClientIdSetCalls)
        assertEquals("CID-42", repository.lastImgurClientIdSet)
    }

    @Test
    fun `SetImgurClientId raises the error flag on persist failure but keeps the typed text`() = runTest {
        repository.failOnImgurClientIdSet = true
        val viewModel = newViewModel()

        viewModel.submit(SettingsIntent.SetImgurClientId("CID-42"))

        val state = viewModel.state.value
        // The optimistic value is kept — wiping what the user just typed would be hostile.
        assertEquals("typed text is preserved on persist failure", "CID-42", state.imgurClientId)
        assertTrue(state.imgurClientIdError)
        assertEquals(1, repository.imgurClientIdSetCalls)
    }

    @Test
    fun `upload provider - an external write after a settled local change is reflected (#788)`() =
        runTest {
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.SetUploadProvider(UploadProviderId.IMGUR))
            assertEquals(UploadProviderId.IMGUR, viewModel.state.value.uploadProvider)
            assertEquals(1, repository.uploadProviderSetCalls)
            assertEquals(UploadProviderId.IMGUR, repository.lastUploadProviderSet)

            repository.emitUploadProvider(UploadProviderId.DIBERIE)

            assertEquals(
                "an external write must be reflected after the local change settled",
                UploadProviderId.DIBERIE,
                viewModel.state.value.uploadProvider,
            )
        }

    @Test
    fun `imgur client id - an external write is reflected while the field is untouched (#788)`() = runTest {
        val viewModel = newViewModel()
        assertEquals("", viewModel.state.value.imgurClientId)

        repository.emitImgurClientId("external-cid")

        assertEquals(
            "an untouched instance must follow external Client-ID writes",
            "external-cid",
            viewModel.state.value.imgurClientId,
        )
    }

    @Test
    fun `imgur client id - once touched locally, an external emission never rewrites the field (#788)`() =
        runTest {
            // The persist-on-keystroke field is the one pref that KEEPS its touch latch: an echoed
            // (or concurrent) emission landing mid-typing must never rewrite what the user typed.
            val viewModel = newViewModel()

            viewModel.submit(SettingsIntent.SetImgurClientId("CID-42"))
            assertEquals("CID-42", viewModel.state.value.imgurClientId)

            repository.emitImgurClientId("external-cid")

            assertEquals(
                "the typing guard must shield the field from re-sync for this VM's lifetime",
                "CID-42",
                viewModel.state.value.imgurClientId,
            )
        }

    @Test
    fun `shortcut hydrates and re-syncs without writing then persists an explicit pick including NONE`() = runTest {
        repository.editorShortcut.value = EditorShortcut.PERSONAL_SMILEY
        val vm = newViewModel()
        assertEquals(EditorShortcut.PERSONAL_SMILEY, vm.state.value.editorShortcut)
        assertTrue(repository.editorShortcutWrites.isEmpty())
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.RED))
        assertEquals(EditorShortcut.RED, repository.editorShortcut.value)
        repository.editorShortcut.value = EditorShortcut.IMAGE_URL
        assertEquals(EditorShortcut.IMAGE_URL, vm.state.value.editorShortcut)
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.NONE))
        assertEquals(listOf(EditorShortcut.RED, EditorShortcut.NONE), repository.editorShortcutWrites)
        assertEquals(EditorShortcut.NONE, repository.editorShortcut.value)
    }

    @Test
    fun `shortcut read error fallback NONE never overwrites the stored choice`() = runTest {
        repository.editorShortcut.value = EditorShortcut.BOLD
        repository.shortcutReadFallback = true // Same terminating fallback as the DataStore read failure (M3).
        val vm = newViewModel()
        assertEquals(EditorShortcut.NONE, vm.state.value.editorShortcut)
        assertTrue(repository.editorShortcutWrites.isEmpty())
        assertEquals(EditorShortcut.BOLD, repository.editorShortcut.value)
        // An explicit NONE still clears the preference even though the fallback is already displayed.
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.NONE))
        assertEquals(listOf(EditorShortcut.NONE), repository.editorShortcutWrites)
        assertEquals(EditorShortcut.NONE, repository.editorShortcut.value)
    }

    @Test
    fun `shortcut write failure restores the previous choice visibly and allows retry`() = runTest {
        repository.editorShortcut.value = EditorShortcut.BLUE
        repository.failShortcutWrite = true
        repository.shortcutWriteGate = CompletableDeferred()
        val vm = newViewModel()
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.PERSONAL_SMILEY))
        assertEquals(EditorShortcut.PERSONAL_SMILEY, vm.state.value.editorShortcut)
        assertFalse(vm.state.value.canChangeEditorShortcut)
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.GREEN))
        assertEquals(listOf(EditorShortcut.PERSONAL_SMILEY), repository.editorShortcutWrites)
        repository.shortcutWriteGate!!.complete(Unit)
        assertEquals(EditorShortcut.BLUE, vm.state.value.editorShortcut)
        assertTrue(vm.state.value.editorShortcutError)
        assertTrue(vm.state.value.canChangeEditorShortcut)
        assertEquals(EditorShortcut.BLUE, repository.editorShortcut.value)
        repository.failShortcutWrite = false
        vm.submit(SettingsIntent.SetEditorShortcut(EditorShortcut.RED))
        assertEquals(EditorShortcut.RED, vm.state.value.editorShortcut)
        assertFalse(vm.state.value.editorShortcutError)
    }

    private fun newViewModel(): SettingsViewModel =
        SettingsViewModel(
            repository,
            topicCacheMaintenance,
            imageCacheMaintenance,
            privateMessageContentCache,
            launcherIconController,
        )

    private class FakePrivateMessageContentCache : PrivateMessageContentCache {
        private val enabled = MutableStateFlow(false)
        private val purgePending = MutableStateFlow(false)
        val setCalls = mutableListOf<Boolean>()
        var retryCalls: Int = 0
            private set
        var nextSetFailure: PrivateMessageContentCacheException? = null

        override fun observeEnabled(): Flow<Boolean> = enabled

        override fun observePurgePending(): Flow<Boolean> = purgePending

        override suspend fun isEnabled(): Boolean = enabled.value && !purgePending.value

        override suspend fun setEnabled(enabled: Boolean) {
            setCalls += enabled
            val failure = nextSetFailure.also { nextSetFailure = null }
            if (failure is PrivateMessageContentCacheException.PreferenceWriteFailed) throw failure
            this.enabled.value = enabled
            purgePending.value = failure is PrivateMessageContentCacheException.PurgeFailed
            if (failure != null) throw failure
        }

        override suspend fun retryPendingPurge() {
            retryCalls += 1
            purgePending.value = false
        }

        fun emitEnabled(value: Boolean) {
            enabled.value = value
        }

        fun emitPurgePending(value: Boolean) {
            purgePending.value = value
        }
    }

    internal class FakeUserPreferencesRepository : UserPreferencesRepository {
        override fun observeEditorPreviewPositions(): Flow<Map<EditorPreviewKey, Float>> =
            MutableStateFlow(emptyMap())

        override suspend fun setEditorPreviewPosition(key: EditorPreviewKey, sourceDp: Float) = Unit

        private val config = MutableStateFlow(ProxyConfig())
        private val ignoreTopicCache = MutableStateFlow(false)
        var saveCalls: Int = 0
            private set
        var lastSaved: ProxyConfig? = null
            private set
        var failOnSave: Boolean = false
        var ignoreTopicCacheSetCalls: Int = 0
            private set
        var lastIgnoreTopicCacheSet: Boolean? = null
            private set
        var failOnIgnoreTopicCacheSet: Boolean = false
        var blockIgnoreTopicCacheSetUntil: CompletableDeferred<Unit>? = null

        override fun observeProxyConfig(): Flow<ProxyConfig> = config

        override suspend fun saveProxyConfig(config: ProxyConfig) {
            saveCalls += 1
            check(!failOnSave) { "boom" }
            val normalized = config.normalized()
            lastSaved = normalized
            this.config.value = normalized
        }

        override fun readProxyConfigForNetworkBootstrap(): ProxyConfig = config.value

        private val alwaysAskLinkApp = MutableStateFlow(false)
        var alwaysAskLinkAppSetCalls: Int = 0
            private set
        var failOnAlwaysAskLinkAppSet: Boolean = false

        override fun observeAlwaysAskLinkApp(): Flow<Boolean> = alwaysAskLinkApp

        override suspend fun setAlwaysAskLinkApp(enabled: Boolean) {
            alwaysAskLinkAppSetCalls += 1
            check(!failOnAlwaysAskLinkAppSet) { "boom" }
            alwaysAskLinkApp.value = enabled
        }

        fun emitAlwaysAskLinkApp(enabled: Boolean) {
            alwaysAskLinkApp.value = enabled
        }

        /**
         * Test seam for the #788 re-sync tests: when non-null, `observeIgnoreTopicCache()` returns
         * this overridden flow instead of the internal `MutableStateFlow`. A `MutableSharedFlow`
         * (no replay, no dedup) lets a test emit an arbitrary sequence — e.g. the OLD value while
         * a gated write is in flight, or the persisted value after a failed write — which the
         * conflating internal StateFlow could not replay.
         */
        var ignoreTopicCacheObserveOverride: Flow<Boolean>? = null

        override fun observeIgnoreTopicCache(): Flow<Boolean> =
            ignoreTopicCacheObserveOverride ?: ignoreTopicCache

        override suspend fun setIgnoreTopicCache(enabled: Boolean) {
            ignoreTopicCacheSetCalls += 1
            // Suspend the write here so the test can observe `isUpdatingIgnoreTopicCache = true`
            // before the launch resumes. Same pattern as `FakeTopicCacheMaintenance.blockUntil`.
            blockIgnoreTopicCacheSetUntil?.await()
            check(!failOnIgnoreTopicCacheSet) { "boom" }
            lastIgnoreTopicCacheSet = enabled
            ignoreTopicCache.value = enabled
        }

        // Set from Réglages › Affichage des drapeaux, which has its own ViewModel.
        override fun observeFlagsGroupByCategory(): Flow<Boolean> = MutableStateFlow(true)
        override suspend fun setFlagsGroupByCategory(enabled: Boolean) = Unit
        override fun observeFlagsHideReadCategories(): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setFlagsHideReadCategories(enabled: Boolean) = Unit
        override fun observeFlagsPerTabOverride(): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setFlagsPerTabOverride(enabled: Boolean) = Unit

        // #286/#595 — theme preferences. Same optimistic-flip seams as ignoreTopicCache.
        private val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
        var themeModeSetCalls: Int = 0
            private set
        var lastThemeModeSet: ThemeMode? = null
            private set
        var failOnThemeModeSet: Boolean = false

        private val themeColorPreferences = MutableStateFlow(ThemeColorPreferences())
        var themeColorPreferencesSetCalls: Int = 0
            private set
        var lastThemeColorPreferencesSet: ThemeColorPreferences? = null
            private set
        var failOnThemeColorPreferencesSet: Boolean = false
        var cancelOnThemeColorPreferencesSet: Boolean = false

        override fun observeThemeMode(): Flow<ThemeMode> = themeMode

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeModeSetCalls += 1
            check(!failOnThemeModeSet) { "boom" }
            lastThemeModeSet = mode
            themeMode.value = mode
        }

        var themeColorPreferencesGate: CompletableDeferred<Unit>? = null
        var themeColorWriteGate: CompletableDeferred<Unit>? = null

        override fun observeThemeColorPreferences(): Flow<ThemeColorPreferences> =
            themeColorPreferences.onStart { themeColorPreferencesGate?.await() }

        override suspend fun setThemeColorPreferences(preferences: ThemeColorPreferences) {
            themeColorPreferencesSetCalls += 1
            themeColorWriteGate?.await()
            if (cancelOnThemeColorPreferencesSet) throw CancellationException("caller left")
            check(!failOnThemeColorPreferencesSet) { "boom" }
            lastThemeColorPreferencesSet = preferences
            themeColorPreferences.value = preferences
        }

        // #287 — reading display presets. Same optimistic-flip seams as the theme controls.
        private val displayDensity = MutableStateFlow(DisplayDensity.COMFORT)
        var displayDensitySetCalls: Int = 0
            private set
        var lastDisplayDensitySet: DisplayDensity? = null
            private set
        var failOnDisplayDensitySet: Boolean = false

        override fun observeDisplayDensity(): Flow<DisplayDensity> = displayDensity

        override suspend fun setDisplayDensity(density: DisplayDensity) {
            displayDensitySetCalls += 1
            check(!failOnDisplayDensitySet) { "boom" }
            lastDisplayDensitySet = density
            displayDensity.value = density
        }

        fun emitDisplayDensity(value: DisplayDensity) {
            displayDensity.value = value
        }

        private val fontScale = MutableStateFlow(FontScalePreference.M)
        var fontScaleSetCalls: Int = 0
            private set
        var lastFontScaleSet: FontScalePreference? = null
            private set
        var failOnFontScaleSet: Boolean = false

        override fun observeFontScale(): Flow<FontScalePreference> = fontScale

        override suspend fun setFontScale(scale: FontScalePreference) {
            fontScaleSetCalls += 1
            check(!failOnFontScaleSet) { "boom" }
            lastFontScaleSet = scale
            fontScale.value = scale
        }

        fun emitFontScale(value: FontScalePreference) {
            fontScale.value = value
        }

        val postLineSpacing = MutableStateFlow(PostLineSpacing.NORMAL)
        val postLineSpacingWrites = mutableListOf<PostLineSpacing>()
        var postLineSpacingCommitGate: CompletableDeferred<Unit>? = null

        override fun observePostLineSpacing() = postLineSpacing

        override suspend fun setPostLineSpacing(spacing: PostLineSpacing) {
            postLineSpacingWrites += spacing
            postLineSpacingCommitGate?.await()
            postLineSpacing.value = spacing
        }

        private val appLauncherIcon = MutableStateFlow(AppLauncherIcon.CLASSIC)
        var appLauncherIconSetCalls: Int = 0
            private set
        var lastAppLauncherIconSet: AppLauncherIcon? = null
            private set
        var failOnAppLauncherIconSet: Boolean = false
        var appLauncherIconCommitGate: CompletableDeferred<Unit>? = null

        fun emitAppLauncherIcon(icon: AppLauncherIcon) { appLauncherIcon.value = icon }

        override fun observeAppLauncherIcon(): Flow<AppLauncherIcon> = appLauncherIcon

        override suspend fun setAppLauncherIcon(icon: AppLauncherIcon) {
            appLauncherIconSetCalls += 1
            appLauncherIconCommitGate?.await()
            check(!failOnAppLauncherIconSet) { "boom" }
            lastAppLauncherIconSet = icon
            appLauncherIcon.value = icon
        }

        // #989 — délimiteur du picker de smileys, même forme que la densité de lecture.
        val smileyPickerDecoration = MutableStateFlow(SmileyPickerDecoration.NONE)

        override fun observeSmileyPickerDecoration(): Flow<SmileyPickerDecoration> = smileyPickerDecoration

        override suspend fun setSmileyPickerDecoration(decoration: SmileyPickerDecoration) {
            smileyPickerDecoration.value = decoration
        }

        // #991 — content-image fImage cap. Same optimistic-flip seam as display density.
        private val postImageMaxWidth = MutableStateFlow(PostImageMaxWidth.DEFAULT)
        var postImageMaxWidthSetCalls: Int = 0
            private set
        var lastPostImageMaxWidthSet: PostImageMaxWidth? = null
            private set
        var failOnPostImageMaxWidthSet: Boolean = false

        var failOnPreloadSet = false
        private val neighbourImagePreload = MutableStateFlow(NeighbourImagePreload.DEFAULT)

        override fun observeNeighbourImagePreload() = neighbourImagePreload

        override suspend fun setNeighbourImagePreload(mode: NeighbourImagePreload) {
            check(!failOnPreloadSet)
            neighbourImagePreload.value = mode
        }

        override fun observePostImageMaxWidth(): Flow<PostImageMaxWidth> = postImageMaxWidth

        override suspend fun setPostImageMaxWidth(width: PostImageMaxWidth) {
            postImageMaxWidthSetCalls += 1
            check(!failOnPostImageMaxWidthSet) { "boom" }
            lastPostImageMaxWidthSet = width
            postImageMaxWidth.value = width
        }

        fun emitPostImageMaxWidth(value: PostImageMaxWidth) {
            postImageMaxWidth.value = value
        }

        private val postImageCorners = MutableStateFlow(PostImageCorners.DEFAULT)
        var postImageCornersSetCalls: Int = 0
            private set
        var lastPostImageCornersSet: PostImageCorners? = null
            private set

        override fun observePostImageCorners(): Flow<PostImageCorners> = postImageCorners

        override suspend fun setPostImageCorners(corners: PostImageCorners) {
            postImageCornersSetCalls += 1
            lastPostImageCornersSet = corners
            postImageCorners.value = corners
        }

        fun emitPostImageCorners(value: PostImageCorners) {
            postImageCorners.value = value
        }

        // Build 89 follow-up — topic top-bar auto-hide. Same optimistic-flip seam as amoled.
        private val topicTopBarAutoHide = MutableStateFlow(false)
        var topicTopBarAutoHideSetCalls: Int = 0
            private set
        var failOnTopicTopBarAutoHideSet: Boolean = false

        override fun observeTopicTopBarAutoHide(): Flow<Boolean> = topicTopBarAutoHide

        override suspend fun setTopicTopBarAutoHide(enabled: Boolean) {
            topicTopBarAutoHideSetCalls += 1
            check(!failOnTopicTopBarAutoHideSet) { "boom" }
            topicTopBarAutoHide.value = enabled
        }

        // #383 — topic page FABs. Same optimistic-flip seam as the topic top-bar toggle.
        private val topicPageFabs = MutableStateFlow(true)
        var topicPageFabsSetCalls: Int = 0
            private set
        var failOnTopicPageFabsSet: Boolean = false

        override fun observeTopicPageFabs(): Flow<Boolean> = topicPageFabs

        override suspend fun setTopicPageFabs(enabled: Boolean) {
            topicPageFabsSetCalls += 1
            check(!failOnTopicPageFabsSet) { "boom" }
            topicPageFabs.value = enabled
        }

        fun emitTopicPageFabs(value: Boolean) {
            topicPageFabs.value = value
        }

        // #313 — badge MP non lus. Même seam optimistic-flip que topicPageFabs.
        private val mpUnreadBadge = MutableStateFlow(true)
        var mpUnreadBadgeSetCalls: Int = 0
            private set
        var failOnMpUnreadBadgeSet: Boolean = false

        override fun observeMpUnreadBadge(): Flow<Boolean> = mpUnreadBadge

        override suspend fun setMpUnreadBadge(enabled: Boolean) {
            mpUnreadBadgeSetCalls += 1
            check(!failOnMpUnreadBadgeSet) { "boom" }
            mpUnreadBadge.value = enabled
        }

        fun emitMpUnreadBadge(value: Boolean) {
            mpUnreadBadge.value = value
        }

        // #456 — sondages dépliés par défaut. Même seam optimistic-flip que mpUnreadBadge.
        private val topicPollsExpanded = MutableStateFlow(false)
        var topicPollsExpandedSetCalls: Int = 0
            private set
        var failOnTopicPollsExpandedSet: Boolean = false

        override fun observeTopicPollsExpanded(): Flow<Boolean> = topicPollsExpanded

        override suspend fun setTopicPollsExpanded(enabled: Boolean) {
            topicPollsExpandedSetCalls += 1
            check(!failOnTopicPollsExpandedSet) { "boom" }
            topicPollsExpanded.value = enabled
        }

        fun emitTopicPollsExpanded(value: Boolean) {
            topicPollsExpanded.value = value
        }

        // #1170 — unanswered poll expansion. Independent optimistic-flip seam.
        private val topicUnansweredPollsExpanded = MutableStateFlow(false)
        var topicUnansweredPollsExpandedSetCalls: Int = 0
            private set
        var failOnTopicUnansweredPollsExpandedSet: Boolean = false
        var blockTopicUnansweredPollsExpandedSetUntil: CompletableDeferred<Unit>? = null

        override fun observeTopicUnansweredPollsExpanded(): Flow<Boolean> =
            topicUnansweredPollsExpanded

        override suspend fun setTopicUnansweredPollsExpanded(enabled: Boolean) {
            topicUnansweredPollsExpandedSetCalls += 1
            blockTopicUnansweredPollsExpandedSetUntil?.await()
            check(!failOnTopicUnansweredPollsExpandedSet) { "boom" }
            topicUnansweredPollsExpanded.value = enabled
        }

        fun emitTopicUnansweredPollsExpanded(value: Boolean) {
            topicUnansweredPollsExpanded.value = value
        }

        // #330 — afficher les signatures. Même seam optimistic-flip que topicPollsExpanded.
        private val topicSignatures = MutableStateFlow(false)
        var topicSignaturesSetCalls: Int = 0
            private set
        var failOnTopicSignaturesSet: Boolean = false

        override fun observeTopicSignatures(): Flow<Boolean> = topicSignatures

        override suspend fun setTopicSignatures(enabled: Boolean) {
            topicSignaturesSetCalls += 1
            check(!failOnTopicSignaturesSet) { "boom" }
            topicSignatures.value = enabled
        }

        fun emitTopicSignatures(value: Boolean) {
            topicSignatures.value = value
        }

        // #332 — replier les longues citations. Même seam optimistic-flip ; default TRUE (repli).
        private val foldLongQuotes = MutableStateFlow(true)
        var foldLongQuotesSetCalls: Int = 0
            private set
        var failOnFoldLongQuotesSet: Boolean = false

        override fun observeFoldLongQuotes(): Flow<Boolean> = foldLongQuotes

        override suspend fun setFoldLongQuotes(enabled: Boolean) {
            foldLongQuotesSetCalls += 1
            check(!failOnFoldLongQuotesSet) { "boom" }
            foldLongQuotes.value = enabled
        }

        fun emitFoldLongQuotes(value: Boolean) {
            foldLongQuotes.value = value
        }

        // #884 — posts en pleine largeur. Même seam optimistic-flip ; default FALSE (encart).
        private val fullWidthPosts = MutableStateFlow(false)
        var fullWidthPostsSetCalls: Int = 0
            private set
        var failOnFullWidthPostsSet: Boolean = false

        override fun observeTopicFullWidthPosts(): Flow<Boolean> = fullWidthPosts

        override suspend fun setTopicFullWidthPosts(enabled: Boolean) {
            fullWidthPostsSetCalls += 1
            check(!failOnFullWidthPostsSet) { "boom" }
            fullWidthPosts.value = enabled
        }

        fun emitFullWidthPosts(value: Boolean) {
            fullWidthPosts.value = value
        }

        private val postActions = MutableStateFlow(PostActionPreferences())
        var failOnPostActionsSet = false
        var postActionsWriteGate: CompletableDeferred<Unit>? = null

        override fun observePostActions(): Flow<PostActionPreferences> = postActions

        override suspend fun setPostActionPlacement(placement: PostActionPlacement) {
            postActionsWriteGate?.await()
            check(!failOnPostActionsSet) { "boom" }
            postActions.value = postActions.value.copy(placement = placement)
        }

        override suspend fun setPostActionFormat(format: PostActionFormat) {
            postActionsWriteGate?.await()
            check(!failOnPostActionsSet) { "boom" }
            postActions.value = postActions.value.copy(format = format)
        }

        override suspend fun setQuotesReplaceReply(enabled: Boolean) {
            postActionsWriteGate?.await()
            check(!failOnPostActionsSet) { "boom" }
            postActions.value = postActions.value.copy(quotesReplaceReply = enabled)
        }

        private val egoQuoteEnabled = MutableStateFlow(true)
        var egoQuoteSetCalls: Int = 0
            private set
        var failOnEgoQuoteSet: Boolean = false
        var blockEgoQuoteSetUntil: CompletableDeferred<Unit>? = null

        override fun observeTopicEgoQuoteEnabled(): Flow<Boolean> = egoQuoteEnabled

        override suspend fun setTopicEgoQuoteEnabled(enabled: Boolean) {
            egoQuoteSetCalls += 1
            blockEgoQuoteSetUntil?.await()
            check(!failOnEgoQuoteSet) { "boom" }
            egoQuoteEnabled.value = enabled
        }

        fun emitEgoQuoteEnabled(value: Boolean) {
            egoQuoteEnabled.value = value
        }

        private val egoPostEnabled = MutableStateFlow(true)
        var egoPostSetCalls: Int = 0
            private set
        var failOnEgoPostSet: Boolean = false
        var blockEgoPostSetUntil: CompletableDeferred<Unit>? = null

        override fun observeTopicEgoPostEnabled(): Flow<Boolean> = egoPostEnabled

        override suspend fun setTopicEgoPostEnabled(enabled: Boolean) {
            egoPostSetCalls += 1
            blockEgoPostSetUntil?.await()
            check(!failOnEgoPostSet) { "boom" }
            egoPostEnabled.value = enabled
        }

        fun emitEgoPostEnabled(value: Boolean) {
            egoPostEnabled.value = value
        }

        // #105 — afficher l'ascenseur. Même seam optimistic-flip ; default TRUE (ascenseur affiché).
        private val showScrollbar = MutableStateFlow(true)
        var showScrollbarSetCalls: Int = 0
            private set
        var failOnShowScrollbarSet: Boolean = false

        override fun observeShowScrollbar(): Flow<Boolean> = showScrollbar

        override suspend fun setShowScrollbar(enabled: Boolean) {
            showScrollbarSetCalls += 1
            check(!failOnShowScrollbarSet) { "boom" }
            showScrollbar.value = enabled
        }

        fun emitShowScrollbar(value: Boolean) {
            showScrollbar.value = value
        }

        // #666 — afficher les libellés de la barre du bas. Même seam optimistic-flip ; default TRUE.
        private val navBarLabels = MutableStateFlow(true)
        var navBarLabelsSetCalls: Int = 0
            private set
        var failOnNavBarLabelsSet: Boolean = false

        override fun observeNavBarLabels(): Flow<Boolean> = navBarLabels

        override suspend fun setNavBarLabels(enabled: Boolean) {
            navBarLabelsSetCalls += 1
            check(!failOnNavBarLabelsSet) { "boom" }
            navBarLabels.value = enabled
        }

        fun emitNavBarLabels(value: Boolean) {
            navBarLabels.value = value
        }

        private val funnyEmptyState = MutableStateFlow(false)
        var funnyEmptyStateSetCalls: Int = 0
            private set

        override fun observeFunnyEmptyState(): Flow<Boolean> = funnyEmptyState

        override suspend fun setFunnyEmptyState(enabled: Boolean) {
            funnyEmptyStateSetCalls += 1
            funnyEmptyState.value = enabled
        }

        fun emitFunnyEmptyState(value: Boolean) {
            funnyEmptyState.value = value
        }

        // #458 — start screen lives on its own StartScreenSettingsViewModel; this fake only
        // satisfies the interface for the main Settings ViewModel under test.
        override fun observeStartScreen(): Flow<StartScreenPreference> =
            MutableStateFlow(StartScreenPreference())

        override suspend fun setStartScreen(preference: StartScreenPreference) = Unit

        // #459 — upload provider / imgur Client-ID. Same optimistic-flip seam as the theme controls
        // so the Settings tests can assert hydration, the repo call, and the revert-on-failure path.
        private val uploadProvider = MutableStateFlow(UploadProviderId.DIBERIE)
        var uploadProviderSetCalls: Int = 0
            private set
        var lastUploadProviderSet: UploadProviderId? = null
            private set
        var failOnUploadProviderSet: Boolean = false

        override fun observeUploadProvider(): Flow<UploadProviderId> = uploadProvider

        override suspend fun setUploadProvider(provider: UploadProviderId) {
            uploadProviderSetCalls += 1
            check(!failOnUploadProviderSet) { "boom" }
            lastUploadProviderSet = provider
            uploadProvider.value = provider
        }

        fun emitUploadProvider(value: UploadProviderId) {
            uploadProvider.value = value
        }

        private val imgurClientId = MutableStateFlow("")
        var imgurClientIdSetCalls: Int = 0
            private set
        var lastImgurClientIdSet: String? = null
            private set
        var failOnImgurClientIdSet: Boolean = false

        override fun observeImgurClientId(): Flow<String> = imgurClientId

        override suspend fun setImgurClientId(clientId: String) {
            imgurClientIdSetCalls += 1
            check(!failOnImgurClientIdSet) { "boom" }
            lastImgurClientIdSet = clientId
            imgurClientId.value = clientId
        }

        fun emitImgurClientId(value: String) {
            imgurClientId.value = value
        }

        // #459 PR-images follow-up — editor image insert mode. Same optimistic-flip seam.
        private val editorImageInsert = MutableStateFlow(EditorImageInsert.REDUCED)
        var lastEditorImageInsertSet: EditorImageInsert? = null
            private set
        var failOnEditorImageInsertSet: Boolean = false

        override fun observeEditorImageInsert(): Flow<EditorImageInsert> = editorImageInsert

        override suspend fun setEditorImageInsert(mode: EditorImageInsert) {
            check(!failOnEditorImageInsertSet) { "boom" }
            lastEditorImageInsertSet = mode
            editorImageInsert.value = mode
        }

        // #312 — confirm-before-posting. Same optimistic-flip seam as the topic top-bar toggle.
        private val confirmBeforePosting = MutableStateFlow(false)
        var confirmBeforePostingSetCalls: Int = 0
            private set
        var failOnConfirmBeforePostingSet: Boolean = false

        override fun observeConfirmBeforePosting(): Flow<Boolean> = confirmBeforePosting

        override suspend fun setConfirmBeforePosting(enabled: Boolean) {
            confirmBeforePostingSetCalls += 1
            check(!failOnConfirmBeforePostingSet) { "boom" }
            confirmBeforePosting.value = enabled
        }

        // #805 — quote cards in the composer. Same optimistic-flip seam as confirm-before-posting.
        private val quoteCardsEnabled = MutableStateFlow(false)
        var quoteCardsEnabledSetCalls: Int = 0
            private set
        var failOnQuoteCardsEnabledSet: Boolean = false

        override fun observeQuoteCardsEnabled(): Flow<Boolean> = quoteCardsEnabled

        override suspend fun setQuoteCardsEnabled(enabled: Boolean) {
            quoteCardsEnabledSetCalls += 1
            check(!failOnQuoteCardsEnabledSet) { "boom" }
            quoteCardsEnabled.value = enabled
        }

        // #806 — writing-surface preset. Same optimistic-flip seam, enum-typed.
        // FULL_EDITOR mirrors the production default (#951).
        private val writingSurfacePreset = MutableStateFlow(WritingSurfacePreset.FULL_EDITOR)
        var writingSurfacePresetSetCalls: Int = 0
            private set
        var failOnWritingSurfacePresetSet: Boolean = false

        override fun observeWritingSurfacePreset(): Flow<WritingSurfacePreset> = writingSurfacePreset

        override suspend fun setWritingSurfacePreset(preset: WritingSurfacePreset) {
            writingSurfacePresetSetCalls += 1
            check(!failOnWritingSurfacePresetSet) { "boom" }
            writingSurfacePreset.value = preset
        }

        fun emitWritingSurfacePreset(value: WritingSurfacePreset) {
            writingSurfacePreset.value = value
        }

        // #1128 — enum preference seam with external writes and persistence failures.
        private val imagePickerMode = MutableStateFlow(ImagePickerMode.DEFAULT)
        var imagePickerModeSetCalls: Int = 0
            private set
        var failOnImagePickerModeSet: Boolean = false

        override fun observeImagePickerMode(): Flow<ImagePickerMode> = imagePickerMode

        val editorShortcut = MutableStateFlow(EditorShortcut.NONE)
        val editorShortcutWrites = mutableListOf<EditorShortcut>()
        var failShortcutWrite = false
        var shortcutReadFallback = false
        var shortcutWriteGate: CompletableDeferred<Unit>? = null
        override fun observeEditorShortcut(): Flow<EditorShortcut> =
            if (shortcutReadFallback) kotlinx.coroutines.flow.flowOf(EditorShortcut.NONE) else editorShortcut

        override suspend fun setEditorShortcut(shortcut: EditorShortcut) {
            editorShortcutWrites += shortcut
            shortcutWriteGate?.await()
            check(!failShortcutWrite) { "shortcut write failed" }
            editorShortcut.value = shortcut
        }

        override suspend fun setImagePickerMode(mode: ImagePickerMode) {
            imagePickerModeSetCalls += 1
            check(!failOnImagePickerModeSet) { "boom" }
            imagePickerMode.value = mode
        }

        fun emitImagePickerMode(value: ImagePickerMode) {
            imagePickerMode.value = value
        }

        private val showDtSection = MutableStateFlow(false)

        override fun observeShowDtSection(): Flow<Boolean> = showDtSection

        override suspend fun setShowDtSection(enabled: Boolean) {
            showDtSection.value = enabled
        }

        // #6 — experimental MPStorage write-back opt-in. Rich seam (set-call counter + fail flag +
        // emit helper) so the Settings tests can assert hydration, the repo call, and revert-on-failure.
        private val syncPrivateMessagesWriteEnabled = MutableStateFlow(false)
        var syncPrivateMessagesWriteEnabledSetCalls: Int = 0
            private set
        var failOnSyncPrivateMessagesWriteEnabledSet: Boolean = false

        override fun observeSyncPrivateMessagesWriteEnabled(): Flow<Boolean> = syncPrivateMessagesWriteEnabled

        override suspend fun setSyncPrivateMessagesWriteEnabled(enabled: Boolean) {
            syncPrivateMessagesWriteEnabledSetCalls += 1
            check(!failOnSyncPrivateMessagesWriteEnabledSet) { "boom" }
            syncPrivateMessagesWriteEnabled.value = enabled
        }

        fun emitSyncPrivateMessagesWriteEnabled(value: Boolean) {
            syncPrivateMessagesWriteEnabled.value = value
        }

        // #378 — flags auto-refresh opt-out, same writable seam as showDtSection.
        private val flagsAutoRefresh = MutableStateFlow(true)

        override fun observeFlagsAutoRefresh(): Flow<Boolean> = flagsAutoRefresh

        override suspend fun setFlagsAutoRefresh(enabled: Boolean) {
            flagsAutoRefresh.value = enabled
        }

        private val flagsScrollTopOnTopicReturn = MutableStateFlow(false)
        var failOnFlagsScrollTopOnTopicReturnSet = false

        override fun observeFlagsScrollTopOnTopicReturn(): Flow<Boolean> = flagsScrollTopOnTopicReturn

        override suspend fun setFlagsScrollTopOnTopicReturn(enabled: Boolean) {
            check(!failOnFlagsScrollTopOnTopicReturnSet) { "boom" }
            flagsScrollTopOnTopicReturn.value = enabled
        }

        fun emitConfirmBeforePosting(value: Boolean) {
            confirmBeforePosting.value = value
        }

        fun emitThemeMode(value: ThemeMode) {
            themeMode.value = value
        }

        fun emitThemeColorPreferences(value: ThemeColorPreferences) {
            themeColorPreferences.value = value
        }

        fun emitTopicTopBarAutoHide(value: Boolean) {
            topicTopBarAutoHide.value = value
        }

        val flagSettings = MutableStateFlow(FlagsViewSettings())

        override fun observeFlagsViewSettings(type: FlagType): Flow<FlagsViewSettings> = flagSettings

        override suspend fun setFlagsGroupByCategoryForType(type: FlagType, enabled: Boolean) = Unit

        override suspend fun setFlagsHideReadCategoriesForType(type: FlagType, enabled: Boolean) = Unit

        override suspend fun setFlagsUnreadOnlyForType(type: FlagType, enabled: Boolean) = Unit
        override suspend fun setFlagsMarkerStyle(style: MarkerStyle) = Unit
        override suspend fun setFlagsSingleLineTitle(enabled: Boolean) = Unit
        override suspend fun setFlagsCategoryBandStyle(style: CategoryBandStyle) = Unit
        override suspend fun setFlagsMarkerBorder(enabled: Boolean) = Unit
        override suspend fun setFlagsTextStyle(style: ForumRowTextStyle) = Unit
        override suspend fun setFlagsUnreadTitles(weight: UnreadTitleWeight) = Unit
        override suspend fun setFlagsShowLoadingBar(enabled: Boolean) = Unit
        override fun observeAvatarAppearance(): Flow<AvatarAppearance> = MutableStateFlow(AvatarAppearance())
        override suspend fun setAvatarBorder(enabled: Boolean) = Unit
        override suspend fun setFlagsPlusLusIndicatorStyle(style: PlusLusIndicatorStyle) = Unit
        override suspend fun setFlagsGlyphStyle(style: FlagGlyphStyle) = Unit

        fun emit(value: ProxyConfig) {
            config.value = value
        }

        fun emitIgnoreTopicCache(value: Boolean) {
            ignoreTopicCache.value = value
        }

        // #445 — debug bounds overlay. Same optimistic-flip seam as topicSignatures so the Settings
        // tests can assert hydration, the repo call, and the revert-on-failure path.
        private val debugBoundsOverlay = MutableStateFlow(false)
        var debugBoundsOverlaySetCalls: Int = 0
            private set
        var failOnDebugBoundsOverlaySet: Boolean = false

        override fun observeDebugBoundsOverlay(): Flow<Boolean> = debugBoundsOverlay

        override suspend fun setDebugBoundsOverlay(enabled: Boolean) {
            debugBoundsOverlaySetCalls += 1
            check(!failOnDebugBoundsOverlaySet) { "boom" }
            debugBoundsOverlay.value = enabled
        }

        fun emitDebugBoundsOverlay(value: Boolean) {
            debugBoundsOverlay.value = value
        }

        // #518 — hide system nav bar. Same optimistic-flip seam as above.
        private val hideSystemNavBar = MutableStateFlow(false)
        var hideSystemNavBarSetCalls: Int = 0
            private set
        var failOnHideSystemNavBarSet: Boolean = false

        override fun observeHideSystemNavBar(): Flow<Boolean> = hideSystemNavBar

        override suspend fun setHideSystemNavBar(enabled: Boolean) {
            hideSystemNavBarSetCalls += 1
            check(!failOnHideSystemNavBarSet) { "boom" }
            hideSystemNavBar.value = enabled
        }

        fun emitHideSystemNavBar(value: Boolean) {
            hideSystemNavBar.value = value
        }

        // #518 follow-up — immersive back button. Default TRUE, same optimistic-flip seam as above.
        private val immersiveBackButton = MutableStateFlow(true)
        var immersiveBackButtonSetCalls: Int = 0
            private set
        var failOnImmersiveBackButtonSet: Boolean = false

        override fun observeImmersiveBackButton(): Flow<Boolean> = immersiveBackButton

        override suspend fun setImmersiveBackButton(enabled: Boolean) {
            immersiveBackButtonSetCalls += 1
            check(!failOnImmersiveBackButtonSet) { "boom" }
            immersiveBackButton.value = enabled
        }

        fun emitImmersiveBackButton(value: Boolean) {
            immersiveBackButton.value = value
        }

        // #518 follow-up — immersive nav-bar reveal mode. Default MANUAL, enum optimistic-flip seam.
        private val immersiveNavBarReveal = MutableStateFlow(ImmersiveNavBarReveal.MANUAL)
        var immersiveNavBarRevealSetCalls: Int = 0
            private set
        var failOnImmersiveNavBarRevealSet: Boolean = false

        override fun observeImmersiveNavBarReveal(): Flow<ImmersiveNavBarReveal> = immersiveNavBarReveal

        override suspend fun setImmersiveNavBarReveal(mode: ImmersiveNavBarReveal) {
            immersiveNavBarRevealSetCalls += 1
            check(!failOnImmersiveNavBarRevealSet) { "boom" }
            immersiveNavBarReveal.value = mode
        }

        fun emitImmersiveNavBarReveal(value: ImmersiveNavBarReveal) {
            immersiveNavBarReveal.value = value
        }

        // #1132 — Forum flag-filter preference has no Settings UI; a plain in-memory seam keeps the
        // interface satisfied (SettingsViewModel never reads or writes it).
        private val forumCategoryFlagFilter = MutableStateFlow(CategoryFlagFilter.ALL)

        private val menusCollapsed = MutableStateFlow(false)
        private val stickyCollapsed = MutableStateFlow(false)

        override fun observeForumCategoryMenusCollapsed(): Flow<Boolean> = menusCollapsed
        override suspend fun setForumCategoryMenusCollapsed(collapsed: Boolean) {
            menusCollapsed.value = collapsed
        }

        override fun observeForumCategoryStickyTopicsCollapsed(): Flow<Boolean> = stickyCollapsed
        override suspend fun setForumCategoryStickyTopicsCollapsed(collapsed: Boolean) {
            stickyCollapsed.value = collapsed
        }

        override fun observeForumCategoryFlagFilter(): Flow<CategoryFlagFilter> = forumCategoryFlagFilter

        override suspend fun setForumCategoryFlagFilter(filter: CategoryFlagFilter) {
            forumCategoryFlagFilter.value = filter
        }
    }

    private class FakeTopicCacheMaintenance : TopicCacheMaintenance {
        var clearCalls: Int = 0
            private set
        var failOnClear: Boolean = false
        var blockUntil: CompletableDeferred<Unit>? = null

        override suspend fun clearTopicCache() {
            clearCalls += 1
            blockUntil?.await()
            check(!failOnClear) { "boom" }
        }
    }

    private class FakeImageCacheMaintenance : ImageCacheMaintenance {
        var clearCalls: Int = 0
            private set
        var failOnClear: Boolean = false
        var blockUntil: CompletableDeferred<Unit>? = null

        override suspend fun clearImageCache() {
            clearCalls += 1
            blockUntil?.await()
            check(!failOnClear) { "boom" }
        }
    }
}

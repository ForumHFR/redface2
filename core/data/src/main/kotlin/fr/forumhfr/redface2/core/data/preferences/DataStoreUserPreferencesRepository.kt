package fr.forumhfr.redface2.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.forumhfr.redface2.core.domain.coroutines.ApplicationScope
import fr.forumhfr.redface2.core.domain.coroutines.IoDispatcher
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.AppLauncherIcon
import fr.forumhfr.redface2.core.domain.preferences.AvatarAppearance
import fr.forumhfr.redface2.core.domain.preferences.CategoryFlagFilter
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DisplayDensity
import fr.forumhfr.redface2.core.domain.preferences.ForumRowTextStyle
import fr.forumhfr.redface2.core.domain.preferences.ImmersiveNavBarReveal
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshPolicy
import fr.forumhfr.redface2.core.domain.flags.FlagsRefreshStrategy
import fr.forumhfr.redface2.core.domain.preferences.FlagsViewSettings
import fr.forumhfr.redface2.core.domain.preferences.FontScalePreference
import fr.forumhfr.redface2.core.domain.preferences.CategoryBandStyle
import fr.forumhfr.redface2.core.domain.preferences.FlagGlyphStyle
import fr.forumhfr.redface2.core.domain.preferences.LightSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.MarkerStyle
import fr.forumhfr.redface2.core.domain.preferences.NavBarLabelsBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.NeighbourImagePreload
import fr.forumhfr.redface2.core.domain.preferences.PlusLusIndicatorStyle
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
import fr.forumhfr.redface2.core.domain.preferences.ThemeBootstrapStore
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.domain.preferences.ThemeMode
import fr.forumhfr.redface2.core.domain.preferences.UnreadTitleWeight
import fr.forumhfr.redface2.core.domain.preferences.UserPreferencesRepository
import fr.forumhfr.redface2.core.domain.upload.UploadProviderId
import fr.forumhfr.redface2.core.model.editor.EditorImageInsert
import fr.forumhfr.redface2.core.model.editor.EditorPreviewDirection
import fr.forumhfr.redface2.core.model.editor.EditorPreviewKey
import fr.forumhfr.redface2.core.model.editor.EditorPreviewWidthClass
import fr.forumhfr.redface2.core.model.editor.EditorShortcut
import fr.forumhfr.redface2.core.model.editor.ImagePickerMode
import fr.forumhfr.redface2.core.model.editor.WritingSurfacePreset
import fr.forumhfr.redface2.core.model.FlagType
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// LargeClass — this is THE single DataStore-backed implementation of [UserPreferencesRepository]: every
// app preference (theme, display, flags view, avatar #718, proxy, start screen…) is co-located here by
// design, one observe/set pair per key. Splitting it by feature would fragment the DataStore wiring for
// no real gain. Same stance as the project's other intentionally-large classes (PostEditorViewModel,
// SettingsViewModel). Crossed the threshold when #718 added the avatar appearance.
@Suppress("LargeClass")
@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    @param:UserPreferencesDataStore private val dataStore: DataStore<Preferences>,
    private val themeBootstrapStore: ThemeBootstrapStore,
    private val startScreenBootstrapStore: StartScreenBootstrapStore,
    private val navBarLabelsBootstrapStore: NavBarLabelsBootstrapStore,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @param:ApplicationScope private val externalScope: CoroutineScope,
) : UserPreferencesRepository {

    override fun observeEditorPreviewPositions(): Flow<Map<EditorPreviewKey, Float>> =
        dataStore.data.map { prefs ->
            buildMap {
                EditorPreviewDirection.entries.forEach { direction ->
                    EditorPreviewWidthClass.entries.forEach { width ->
                        val key = EditorPreviewKey(direction, width)
                        prefs[floatPreferencesKey(key.storageKey)]?.takeIf { it.isFinite() && it > 0f }
                            ?.let { put(key, it) }
                    }
                }
            }
        }.distinctUntilChanged().catch { emit(emptyMap()) }

    override suspend fun setEditorPreviewPosition(key: EditorPreviewKey, sourceDp: Float) {
        require(sourceDp.isFinite() && sourceDp > 0f)
        persist { dataStore.edit { it[floatPreferencesKey(key.storageKey)] = sourceDp } }
    }

    /**
     * Runs a preference write on [externalScope] (process-lifetime) instead of the caller's job, then
     * awaits it. A settings sub-page popped mid-write cancels the caller's `viewModelScope` — and thus
     * this `await()` — but the `async` is parented to [externalScope], so the DataStore commit (and any
     * bootstrap-mirror write in the same block) still completes and the change is not silently lost
     * (#507). `await()` re-throws a write failure to the caller, preserving the ViewModels' optimistic
     * rollback; if the caller is already gone, the failure is held in the (un-awaited) Deferred and the
     * `SupervisorJob` keeps the scope alive for the next write.
     *
     * Use for DISCRETE writes (toggles, pickers, Save buttons). Do NOT use for write-on-keystroke
     * setters that rely on caller cancellation to serialise (last-write-wins) — see [setImgurClientId],
     * which deliberately stays on the caller's cancellable scope.
     */
    private suspend fun persist(block: suspend () -> Unit) {
        externalScope.async { block() }.await()
    }

    // #1132 — in-memory source of truth for the Forum flag-filter (#455). `null` = not yet loaded
    // from disk. This repository is an app-scoped @Singleton, so the cache is SHARED across every
    // [fr.forumhfr.redface2.feature.forum.CategoryViewModel]: a filter chosen in one category is
    // visible to the next category's ViewModel synchronously, WITHOUT waiting for the async
    // DataStore commit — closing the cross-category read/write race (a plain `dataStore.data` read
    // could otherwise return the pre-write disk value).
    private val forumCategoryFlagFilterCache = MutableStateFlow<CategoryFlagFilter?>(null)
    private val forumCategoryMenusCollapsedCache = MutableStateFlow<Boolean?>(null)
    private val forumCategoryStickyTopicsCollapsedCache = MutableStateFlow<Boolean?>(null)
    private val forumCategoryLayoutWriteMutex = Mutex()

    // Same cache-first contract for the grouped theme-colour bundle (#1250 H3). The cache is the
    // in-session source of truth while queued disk commits converge on the latest complete bundle.
    private val themeColorPreferencesCache = MutableStateFlow<ThemeColorPreferences?>(null)

    // #1132 — serialises the disk writes of THIS key so two rapid choices cannot interleave; combined
    // with persisting the LATEST cache value inside the lock (below), the stored value converges to
    // the last choice (strict last-wins) regardless of the order the async commits execute.
    private val forumCategoryFlagFilterWriteMutex = Mutex()
    private val themeColorPreferencesWriteMutex = Mutex()
    // Guarded by the write mutex. The visible cache may already be several steps ahead of disk.
    private var confirmedThemeColors: ThemeColorPreferences? = null
    // Two taps can ask for equal bundles: a late failure may only undo its own request.
    private val themeColorRequestLock = Any()
    private var themeColorRequest = 0L

    override fun observeProxyConfig(): Flow<ProxyConfig> =
        dataStore.data
            .map(::toProxyConfig)
            .catch { emit(ProxyConfig()) }

    override suspend fun saveProxyConfig(config: ProxyConfig) {
        val normalized = config.normalized()
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_PROXY_ENABLED] = normalized.enabled
                prefs[KEY_PROXY_HOST] = normalized.host
                normalized.port?.let { prefs[KEY_PROXY_PORT] = it } ?: prefs.remove(KEY_PROXY_PORT)
                // SECURITY: proxy credentials follow ADR-012 and must never be written to DiagnosticsLog.
                normalized.username?.let { prefs[KEY_PROXY_USERNAME] = it } ?: prefs.remove(KEY_PROXY_USERNAME)
                normalized.password?.let { prefs[KEY_PROXY_PASSWORD] = it } ?: prefs.remove(KEY_PROXY_PASSWORD)
            }
        }
    }

    // PERF: intentionally synchronous because OkHttp/Coil clients are created during app bootstrap.
    // The MVP accepts app restart after proxy changes; async hot-swap is tracked by #195.
    override fun readProxyConfigForNetworkBootstrap(): ProxyConfig =
        runBlocking(ioDispatcher) { observeProxyConfig().first() }

    override fun observeIgnoreTopicCache(): Flow<Boolean> =
        dataStore.data
            .map { prefs -> prefs[KEY_IGNORE_TOPIC_CACHE] ?: false }
            .catch { emit(false) }

    override suspend fun setIgnoreTopicCache(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_IGNORE_TOPIC_CACHE] = enabled
            }
        }
    }

    override fun observeFlagsGroupByCategory(): Flow<Boolean> =
        dataStore.data
            // Default `true`: grouped view is the #179 default (cf. UserPreferencesRepository KDoc).
            .map { prefs -> prefs[KEY_FLAGS_GROUP_BY_CATEGORY] ?: true }
            .catch { emit(true) }

    override suspend fun setFlagsGroupByCategory(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_GROUP_BY_CATEGORY] = enabled
            }
        }
    }

    override fun observeFlagsHideReadCategories(): Flow<Boolean> =
        dataStore.data
            // Default `false`: HFR web parity (every category band shown).
            .map { prefs -> prefs[KEY_FLAGS_HIDE_READ_CATEGORIES] ?: false }
            .catch { emit(false) }

    override suspend fun setFlagsHideReadCategories(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_HIDE_READ_CATEGORIES] = enabled
            }
        }
    }

    override fun observeFlagsPerTabOverride(): Flow<Boolean> =
        dataStore.data
            // Default `false`: every tab shares the global toggles unless the user opts in (#309).
            .map { prefs -> prefs[KEY_FLAGS_PER_TAB_OVERRIDE] ?: false }
            .catch { emit(false) }

    override suspend fun setFlagsPerTabOverride(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_PER_TAB_OVERRIDE] = enabled
            }
        }
    }

    override fun observeFlagsViewSettings(type: FlagType): Flow<FlagsViewSettings> =
        dataStore.data
            .map { prefs -> resolveFlagsViewSettings(prefs, type) }
            // `dataStore.data` re-emits the whole snapshot on ANY write (proxy, another tab's
            // per-type key, …); distinctUntilChanged keeps this flow quiet unless THIS type's
            // resolved settings actually change, so the Flags combine doesn't churn on unrelated edits.
            .distinctUntilChanged()
            // Fall back to the defaults on a read error: #179 layout (grouped on, hide-read off) and
            // the #317 type-aware unreadOnly — so CYAN still degrades to its actionable subset, not
            // « show all », keeping the error path faithful to resolveFlagsViewSettings.
            .catch { emit(FlagsViewSettings(unreadOnly = defaultUnreadOnly(type))) }

    override suspend fun setFlagsGroupByCategoryForType(type: FlagType, enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[flagsGroupByCategoryKey(type)] = enabled
            }
        }
    }

    override suspend fun setFlagsHideReadCategoriesForType(type: FlagType, enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[flagsHideReadCategoriesKey(type)] = enabled
            }
        }
    }

    override suspend fun setFlagsUnreadOnlyForType(type: FlagType, enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[flagsUnreadOnlyKey(type)] = enabled
            }
        }
    }

    override suspend fun setFlagsMarkerStyle(style: MarkerStyle) {
        // #603 PR6 — GLOBAL: a single key, no per-type variant. Persisted by name, read defensively.
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_MARKER_STYLE] = style.name
            }
        }
    }

    override suspend fun setFlagsSingleLineTitle(enabled: Boolean) {
        // #603 — GLOBAL toggle, a single key (mirrors the marker shape).
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_SINGLE_LINE_TITLE] = enabled
            }
        }
    }

    override suspend fun setFlagsCategoryBandStyle(style: CategoryBandStyle) {
        // #603 — GLOBAL: a single key, no per-type variant. Persisted by name, read defensively.
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_CATEGORY_BAND_STYLE] = style.name
            }
        }
    }

    override suspend fun setFlagsMarkerBorder(enabled: Boolean) {
        // #690 — GLOBAL toggle, a single key (mirrors the marker shape).
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_MARKER_BORDER] = enabled
            }
        }
    }

    override suspend fun setFlagsTextStyle(style: ForumRowTextStyle) {
        persist {
            dataStore.edit { prefs -> prefs[KEY_FLAGS_TEXT_STYLE] = style.name }
        }
    }

    override suspend fun setFlagsUnreadTitles(weight: UnreadTitleWeight) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_UNREAD_TITLES] = weight.name
                prefs.remove(KEY_FLAGS_UNREAD_BOLD)
            }
        }
    }

    override suspend fun setFlagsShowLoadingBar(enabled: Boolean) {
        // #728 — GLOBAL toggle, a single key (mirrors the marker outline toggle).
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_SHOW_LOADING_BAR] = enabled
            }
        }
    }

    override suspend fun setFlagsPlusLusIndicatorStyle(style: PlusLusIndicatorStyle) {
        // #661 — GLOBAL: a single key, no per-type variant. Persisted by name, read defensively.
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_PLUS_LUS_INDICATOR_STYLE] = style.name
            }
        }
    }

    override suspend fun setFlagsGlyphStyle(style: FlagGlyphStyle) {
        // #603/#665 — GLOBAL: a single key, no per-type variant. Persisted by name, read defensively.
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_GLYPH_STYLE] = style.name
            }
        }
    }

    override fun observeThemeMode(): Flow<ThemeMode> =
        dataStore.data
            // Default SYSTEM: follow the OS dark-mode setting unless the user picked otherwise (#286).
            .map(::readThemeMode)
            // `dataStore.data` re-emits on ANY write; keep the theme flow quiet unless the mode
            // actually changes so RedfaceApp doesn't recompose the whole tree on unrelated edits.
            .distinctUntilChanged()
            // #386 backfill : users who picked their theme BEFORE the mirror existed start with
            // an empty mirror — converge it from the observed truth (idempotent, write-on-diff).
            .onEach { mode ->
                if (themeBootstrapStore.read().themeMode != mode) {
                    themeBootstrapStore.writeThemeMode(mode)
                }
            }
            .catch { emit(ThemeMode.SYSTEM) }

    override suspend fun setThemeMode(mode: ThemeMode) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_THEME_MODE] = mode.name
            }
            // Mirror for the synchronous cold-start read (#386) — DataStore stays the source
            // of truth, the mirror only seeds the first frame.
            themeBootstrapStore.writeThemeMode(mode)
        }
    }

    override fun observeThemeColorPreferences(): Flow<ThemeColorPreferences> =
        themeColorPreferencesCache
            .onStart {
                if (themeColorPreferencesCache.value == null) {
                    // The mirror commits synchronously on IO. Share the setter's lock so a late
                    // hydration cannot overwrite a newer confirmed bundle (or backfill twice).
                    withContext(ioDispatcher) {
                        themeColorPreferencesWriteMutex.withLock {
                            if (themeColorPreferencesCache.value == null) {
                                val fromDisk = hydrateThemeColorPreferences()
                                themeColorPreferencesCache.compareAndSet(null, fromDisk)
                            }
                        }
                    }
                }
            }
            .filterNotNull()
            .distinctUntilChanged()
            .catch { emit(ThemeColorPreferences()) }

    private suspend fun hydrateThemeColorPreferences(): ThemeColorPreferences {
        val (colors, encoded) = runCatching {
            val stored = dataStore.data.first()
            readThemeColorPreferences(stored) to (stored.asMap()[KEY_DARK_SURFACE_TONE] as? String)
        }.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            // Every change stores the whole bundle. Defaults here would replace the colours DataStore
            // still holds, while the mirror has the last confirmed ones (#1892).
            return themeBootstrapStore.read().colorPreferences
        }
        confirmedThemeColors = colors
        if (encoded != null && encoded != DarkSurfaceToneCodec.encode(colors.darkSurfaceTone)) {
            // A second downgrade could flip the switch back and revive the stale tone. A failed
            // repair can wait until next launch, the resolved colours are already usable.
            runCatching {
                dataStore.edit { writeDarkSurfaceTone(it, colors.darkSurfaceTone) }
            }.onFailure { if (it is CancellationException) throw it }
        }
        backfillThemeColorBootstrap(colors)
        return colors
    }

    override suspend fun setThemeColorPreferences(preferences: ThemeColorPreferences) {
        val request = synchronized(themeColorRequestLock) {
            themeColorPreferencesCache.value = preferences
            ++themeColorRequest
        }
        persist {
            themeColorPreferencesWriteMutex.withLock {
                val latest = themeColorPreferencesCache.value ?: return@withLock
                try {
                    dataStore.edit { writeThemeColorPreferences(it, latest) }
                    confirmedThemeColors = latest
                    backfillThemeColorBootstrap(latest)
                } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
                    // Roll back inside the detached commit, even if the caller has left the screen.
                    // Nothing is confirmed yet when the first read failed too.
                    val confirmed = confirmedThemeColors ?: themeBootstrapStore.read().colorPreferences
                    synchronized(themeColorRequestLock) {
                        if (themeColorRequest == request) themeColorPreferencesCache.value = confirmed
                    }
                    throw error
                }
            }
        }
    }

    private fun writeThemeColorPreferences(prefs: MutablePreferences, colors: ThemeColorPreferences) {
        // A setter may run before the first observer hydrates the cache.
        if (confirmedThemeColors == null) confirmedThemeColors = readThemeColorPreferences(prefs)
        writeThemeAccent(prefs, colors.accent)
        prefs[KEY_LIGHT_SURFACE_TONE] = colors.lightSurfaceTone.name
        writeDarkSurfaceTone(prefs, colors.darkSurfaceTone)
        prefs[KEY_DYNAMIC_COLOR_ENABLED] = colors.dynamicColorEnabled
        prefs[KEY_POST_HEADER_EMPHASIS] = colors.postHeaderEmphasis.name
        colors.christmasSweater?.let { prefs[KEY_CHRISTMAS_SWEATER] = it } ?: prefs.remove(KEY_CHRISTMAS_SWEATER)
    }

    private fun writeDarkSurfaceTone(prefs: MutablePreferences, tone: DarkSurfaceTone) {
        prefs[KEY_DARK_SURFACE_TONE] = DarkSurfaceToneCodec.encode(tone)
        prefs[KEY_AMOLED_ENABLED] = tone.amoledEnabled
    }

    override fun observeAlwaysAskLinkApp(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#1207): keep launching the concrete default browser directly until
            // the user explicitly opts into Android's « Ouvrir avec… » chooser on every opening.
            .map { prefs -> prefs[KEY_ALWAYS_ASK_LINK_APP] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setAlwaysAskLinkApp(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_ALWAYS_ASK_LINK_APP] = enabled
            }
        }
    }

    override fun observeTopicTopBarAutoHide(): Flow<Boolean> =
        dataStore.data
            // Default `false`: the topic top bar stays pinned unless the user opts into auto-hide.
            .map { prefs -> prefs[KEY_TOPIC_TOPBAR_AUTO_HIDE] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setTopicTopBarAutoHide(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_TOPBAR_AUTO_HIDE] = enabled
            }
        }
    }

    override fun observeConfirmBeforePosting(): Flow<Boolean> =
        dataStore.data
            // Default `false`: publishing stays one-tap unless the user opts into the #312 guard.
            .map { prefs -> prefs[KEY_CONFIRM_BEFORE_POSTING] ?: false }
            .distinctUntilChanged()
            // ED-171: a failed read never establishes that confirmation was disabled.
            .catch { emit(true) }

    override suspend fun setConfirmBeforePosting(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_CONFIRM_BEFORE_POSTING] = enabled
            }
        }
    }

    override fun observeQuoteCardsEnabled(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#805 arbitrage): citations land as editable [quotemsg] BBCode in
            // the field; the compact cards of #604 lots 2-3 are the opt-in rendering.
            .map { prefs -> prefs[KEY_QUOTE_CARDS_ENABLED] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setQuoteCardsEnabled(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_QUOTE_CARDS_ENABLED] = enabled
            }
        }
    }

    override fun observeWritingSurfacePreset(): Flow<WritingSurfacePreset> =
        dataStore.data
            // Default FULL_EDITOR (#951): the quick-reply sheet is experimental opt-in — users
            // who explicitly picked a sheet preset keep it (stored value wins over the default).
            .map(::readWritingSurfacePreset)
            .distinctUntilChanged()
            .catch { emit(WritingSurfacePreset.FULL_EDITOR) }

    override suspend fun setWritingSurfacePreset(preset: WritingSurfacePreset) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_WRITING_SURFACE_PRESET] = preset.name
            }
        }
    }

    override fun observeImagePickerMode(): Flow<ImagePickerMode> =
        dataStore.data
            .map(::readImagePickerMode)
            .distinctUntilChanged()
            .catch { emit(ImagePickerMode.DEFAULT) }

    override suspend fun setImagePickerMode(mode: ImagePickerMode) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_IMAGE_PICKER_MODE] = mode.name
            }
        }
    }

    override fun observeShowDtSection(): Flow<Boolean> =
        dataStore.data
            // Default `false`: the DT tab is a placeholder until the MPStorage sync (#6) — opt-in only.
            .map { prefs -> prefs[KEY_FLAGS_SHOW_DT_SECTION] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setShowDtSection(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_SHOW_DT_SECTION] = enabled
            }
        }
    }

    override fun observeSyncPrivateMessagesWriteEnabled(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#6, ADR-014 §4): the MPStorage write-back is experimental and opt-in —
            // the write contract was never observed live, so it stays OFF until the user explicitly enables it.
            .map { prefs -> prefs[KEY_SYNC_PRIVATE_MESSAGES_WRITE_ENABLED] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setSyncPrivateMessagesWriteEnabled(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_SYNC_PRIVATE_MESSAGES_WRITE_ENABLED] = enabled
            }
        }
    }

    override fun observeAvatarAppearance(): Flow<AvatarAppearance> =
        dataStore.data
            .map { prefs ->
                AvatarAppearance(
                    border = prefs[KEY_AVATAR_BORDER] ?: false,
                )
            }
            .distinctUntilChanged()
            .catch { emit(AvatarAppearance()) }

    override suspend fun setAvatarBorder(enabled: Boolean) {
        // #718 — GLOBAL toggle, a single key (mirrors the marker outline toggle).
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_AVATAR_BORDER] = enabled
            }
        }
    }

    override fun observeFlagsRefreshPolicy(): Flow<FlagsRefreshPolicy> = dataStore.data
        .map { prefs ->
            FlagsRefreshPolicy(
                strategy = FlagsRefreshStrategy.fromId(prefs[KEY_FLAGS_REFRESH_STRATEGY]),
                concurrency = (prefs[KEY_FLAGS_REFRESH_CONCURRENCY] ?: FlagsRefreshPolicy.DEFAULT_CONCURRENCY)
                    .coerceIn(FlagsRefreshPolicy.MIN_CONCURRENCY, FlagsRefreshPolicy.MAX_CONCURRENCY),
                applicationRetry = prefs[KEY_FLAGS_REFRESH_RETRY] ?: true,
            )
        }
        .distinctUntilChanged()
        .catch { emit(FlagsRefreshPolicy()) }

    override suspend fun setFlagsRefreshPolicy(policy: FlagsRefreshPolicy) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_REFRESH_STRATEGY] = policy.strategy.id
                prefs[KEY_FLAGS_REFRESH_CONCURRENCY] = policy.concurrency
                prefs[KEY_FLAGS_REFRESH_RETRY] = policy.applicationRetry
            }
        }
    }

    override fun observeFlagsAutoRefresh(): Flow<Boolean> =
        dataStore.data
            // Default `true`: the lists going stale is the #378 complaint — the toggle is an
            // opt-out for users who prefer pull-to-refresh only.
            .map { prefs -> prefs[KEY_FLAGS_AUTO_REFRESH] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setFlagsAutoRefresh(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_AUTO_REFRESH] = enabled
            }
        }
    }

    override fun observeTopicPageFabs(): Flow<Boolean> =
        dataStore.data
            // Historical key retained: #1040 extends the same #383 opt-out from topics to MP/DT.
            .map { prefs -> prefs[KEY_TOPIC_PAGE_FABS] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setTopicPageFabs(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_PAGE_FABS] = enabled
            }
        }
    }

    override fun observeTopicPollsExpanded(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#456): polls start collapsed — the in-card toggle still reveals
            // them per topic; this preference only seeds the initial state.
            .map { prefs -> prefs[KEY_TOPIC_POLLS_EXPANDED] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setTopicPollsExpanded(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_POLLS_EXPANDED] = enabled
            }
        }
    }

    override fun observeTopicUnansweredPollsExpanded(): Flow<Boolean> =
        dataStore.data
            // #1170 — opt-in: keep only live, unanswered polls expanded when the global default
            // remains collapsed. Eligibility is resolved at render time from the transient form.
            .map { prefs -> prefs[KEY_TOPIC_UNANSWERED_POLLS_EXPANDED] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setTopicUnansweredPollsExpanded(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_UNANSWERED_POLLS_EXPANDED] = enabled
            }
        }
    }

    override fun observeTopicSignatures(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#330): signatures are noisy; opt-in so the feed stays compact.
            .map { prefs -> prefs[KEY_TOPIC_SIGNATURES] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setTopicSignatures(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_SIGNATURES] = enabled
            }
        }
    }

    override fun observeFoldLongQuotes(): Flow<Boolean> =
        dataStore.data
            // Default `true` (#332): the long-quote fold is the historical behaviour; turning it
            // off is the opt-out for readers who found the auto-fold « trop strict ».
            .map { prefs -> prefs[KEY_FOLD_LONG_QUOTES] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setFoldLongQuotes(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FOLD_LONG_QUOTES] = enabled
            }
        }
    }

    override fun observeTopicFullWidthPosts(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#884): the inset card is the historical layout; full-width posts
            // are the opt-in for edge-to-edge reading.
            .map { prefs -> prefs[KEY_TOPIC_FULL_WIDTH_POSTS] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setTopicFullWidthPosts(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_FULL_WIDTH_POSTS] = enabled
            }
        }
    }

    override fun observePostActions(): Flow<PostActionPreferences> =
        dataStore.data
            .map { prefs ->
                PostActionPreferences(
                    placement = PostActionPlacement.entries.firstOrNull {
                        it.name == prefs[POST_ACTION_PLACEMENT_KEY]
                    } ?: PostActionPlacement.BOTTOM,
                    format = PostActionFormat.entries.firstOrNull {
                        it.name == prefs[POST_ACTION_FORMAT_KEY]
                    } ?: PostActionFormat.TEXT,
                    quotesReplaceReply = prefs[QUOTES_REPLACE_REPLY_KEY] ?: true,
                )
            }
            .distinctUntilChanged()
            .catch { emit(PostActionPreferences()) }

    override suspend fun setPostActionPlacement(placement: PostActionPlacement) {
        persist {
            dataStore.edit { it[POST_ACTION_PLACEMENT_KEY] = placement.name }
        }
    }

    override suspend fun setPostActionFormat(format: PostActionFormat) {
        persist {
            dataStore.edit { it[POST_ACTION_FORMAT_KEY] = format.name }
        }
    }

    override suspend fun setQuotesReplaceReply(enabled: Boolean) {
        persist {
            dataStore.edit { it[QUOTES_REPLACE_REPLY_KEY] = enabled }
        }
    }

    override fun observeTopicEgoQuoteEnabled(): Flow<Boolean> =
        dataStore.data
            .map { prefs -> prefs[KEY_TOPIC_EGO_QUOTE_ENABLED] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setTopicEgoQuoteEnabled(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_EGO_QUOTE_ENABLED] = enabled
            }
        }
    }

    override fun observeTopicEgoPostEnabled(): Flow<Boolean> =
        dataStore.data
            .map { prefs -> prefs[KEY_TOPIC_EGO_POST_ENABLED] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setTopicEgoPostEnabled(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_TOPIC_EGO_POST_ENABLED] = enabled
            }
        }
    }

    override fun observeShowScrollbar(): Flow<Boolean> =
        dataStore.data
            // Default `true` (#105): the reading scrollbar is the historical behaviour; hiding it is
            // the opt-out requested in the beta thread (styx42).
            .map { prefs -> prefs[KEY_SHOW_SCROLLBAR] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setShowScrollbar(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_SHOW_SCROLLBAR] = enabled
            }
        }
    }

    override fun observeNavBarLabels(): Flow<Boolean> =
        dataStore.data
            // Default `true` (#666): labels under the bottom-nav icons are the historical M3
            // behaviour; hiding them is the opt-out to an icon-only bar.
            .map { prefs -> prefs[KEY_NAV_BAR_LABELS] ?: true }
            .distinctUntilChanged()
            // #1138 backfill, same contract as the theme mirror (#386): converge the synchronous
            // bootstrap copy from the observed truth (idempotent, write-on-diff), so users who hid
            // the labels BEFORE the mirror existed stop flashing them on the next cold start.
            .onEach { enabled ->
                if (navBarLabelsBootstrapStore.read() != enabled) {
                    navBarLabelsBootstrapStore.write(enabled)
                }
            }
            .catch { emit(true) }

    override suspend fun setNavBarLabels(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_NAV_BAR_LABELS] = enabled
            }
            // Mirror for the synchronous cold-start seed (#1138) — DataStore stays the source of
            // truth, the mirror only seeds the first frame.
            navBarLabelsBootstrapStore.write(enabled)
        }
    }

    override fun observeFunnyEmptyState(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#662): the sober style-A empty state is the default; the smiley wink
            // is an explicit opt-in.
            .map { prefs -> prefs[KEY_FLAGS_FUNNY_EMPTY_STATE] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setFunnyEmptyState(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_FUNNY_EMPTY_STATE] = enabled
            }
        }
    }

    override fun observeFlagsScrollTopOnTopicReturn(): Flow<Boolean> =
        dataStore.data
            .map { prefs -> prefs[KEY_FLAGS_SCROLL_TOP_ON_TOPIC_RETURN] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setFlagsScrollTopOnTopicReturn(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FLAGS_SCROLL_TOP_ON_TOPIC_RETURN] = enabled
            }
        }
    }

    override fun observeStartScreen(): Flow<StartScreenPreference> =
        dataStore.data
            .map(::readStartScreen)
            .distinctUntilChanged()
            // #458 backfill, same contract as the theme mirror (#386): converge the synchronous
            // bootstrap copy from the observed truth (idempotent, write-on-diff). Hops to IO
            // because the mirror write is a synchronous commit() (cf. its KDoc) and this flow
            // is collected on Main by the Settings ViewModel.
            .onEach { preference ->
                withContext(ioDispatcher) {
                    if (startScreenBootstrapStore.read() != preference) {
                        startScreenBootstrapStore.write(preference)
                    }
                }
            }
            .catch { emit(StartScreenPreference()) }

    override suspend fun setStartScreen(preference: StartScreenPreference) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_START_SCREEN] = preference.screen.name
                val catId = preference.forumCatId
                if (preference.screen == StartScreenChoice.FORUM && catId != null) {
                    prefs[KEY_START_FORUM_CAT] = catId
                } else {
                    prefs.remove(KEY_START_FORUM_CAT)
                }
            }
            // Mirror for the synchronous cold-start read (#458) — DataStore stays the source
            // of truth, the mirror only seeds the first frame.
            startScreenBootstrapStore.write(preference)
        }
    }

    private fun readStartScreen(prefs: Preferences): StartScreenPreference {
        // Defensive read: an unknown stored value (downgrade, manual edit) falls back to the
        // FLAGS default instead of crashing, same stance as readThemeMode.
        val screen = prefs[KEY_START_SCREEN]
            ?.let { stored -> StartScreenChoice.entries.firstOrNull { it.name == stored } }
            ?: StartScreenChoice.FLAGS
        val catId = prefs[KEY_START_FORUM_CAT]
            ?.takeIf { screen == StartScreenChoice.FORUM && it > 0 }
        return StartScreenPreference(screen = screen, forumCatId = catId)
    }

    override fun observeMpUnreadBadge(): Flow<Boolean> =
        dataStore.data
            // Default `true` (#313): the badge is the feature; opting OUT is the preference.
            .map { prefs -> prefs[KEY_MP_UNREAD_BADGE] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setMpUnreadBadge(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_MP_UNREAD_BADGE] = enabled
            }
        }
    }

    override fun observeUploadProvider(): Flow<UploadProviderId> =
        dataStore.data
            // Default DIBERIE (#459): no auth, no Client-ID required.
            .map(::readUploadProvider)
            .distinctUntilChanged()
            .catch { emit(UploadProviderId.DIBERIE) }

    override suspend fun setUploadProvider(provider: UploadProviderId) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_UPLOAD_PROVIDER] = provider.name
            }
        }
    }

    override fun observeDisplayDensity(): Flow<DisplayDensity> =
        dataStore.data
            // Default COMFORT (#287): the historical structural rhythm unless the user opts into
            // the denser COMPACT preset. No bootstrap mirror — this preset does not paint the
            // pre-first-frame window, so a SYSTEM-style cold-start flash is not a concern here.
            .map(::readDisplayDensity)
            .distinctUntilChanged()
            .catch { emit(DisplayDensity.COMFORT) }

    override suspend fun setDisplayDensity(density: DisplayDensity) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_DISPLAY_DENSITY] = density.name
            }
        }
    }

    override fun observeAppLauncherIcon(): Flow<AppLauncherIcon> =
        dataStore.data
            // Component state persists independently in PackageManager; DataStore mirrors the
            // selected option for Settings and degrades safely if a future value is unknown.
            .map(::readAppLauncherIcon)
            .distinctUntilChanged()
            .catch { emit(AppLauncherIcon.CLASSIC) }

    override suspend fun setAppLauncherIcon(icon: AppLauncherIcon) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_APP_LAUNCHER_ICON] = icon.name
            }
        }
    }

    override fun observeNeighbourImagePreload(): Flow<NeighbourImagePreload> =
        dataStore.data
            .map { prefs ->
                NeighbourImagePreload.entries.firstOrNull { it.name == prefs[KEY_NEIGHBOUR_IMAGE_PRELOAD] }
                    ?: NeighbourImagePreload.DEFAULT
            }
            .distinctUntilChanged()
            // An unreadable preference may hide an explicit opt-out.
            .catch { emit(NeighbourImagePreload.NEVER) }

    override suspend fun setNeighbourImagePreload(mode: NeighbourImagePreload) {
        persist {
            dataStore.edit { it[KEY_NEIGHBOUR_IMAGE_PRELOAD] = mode.name }
        }
    }

    override fun observePostImageMaxWidth(): Flow<PostImageMaxWidth> =
        dataStore.data
            // Default P95 (#991): preserves the historical fImage cap unless the user opts in.
            .map(::readPostImageMaxWidth)
            .distinctUntilChanged()
            .catch { emit(PostImageMaxWidth.DEFAULT) }

    override suspend fun setPostImageMaxWidth(width: PostImageMaxWidth) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_POST_IMAGE_MAX_WIDTH] = width.name
            }
        }
    }

    override fun observePostImageCorners(): Flow<PostImageCorners> =
        dataStore.data
            // Default ROUNDED (#985): preserves the historical 8 dp content-image radius.
            .map(::readPostImageCorners)
            .distinctUntilChanged()
            .catch { emit(PostImageCorners.DEFAULT) }

    override suspend fun setPostImageCorners(corners: PostImageCorners) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_POST_IMAGE_CORNERS] = corners.name
            }
        }
    }

    override fun observeSmileyPickerDecoration(): Flow<SmileyPickerDecoration> =
        dataStore.data
            // Default NONE (#989): delimiters are opt-in selection aids, not thumbnail resizing.
            .map(::readSmileyPickerDecoration)
            .distinctUntilChanged()
            .catch { emit(SmileyPickerDecoration.NONE) }

    override suspend fun setSmileyPickerDecoration(decoration: SmileyPickerDecoration) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_SMILEY_PICKER_DECORATION] = decoration.name
            }
        }
    }

    override fun observeImgurClientId(): Flow<String> =
        dataStore.data
            // Default empty (#459): imgur is unconfigured until the user pastes their Client-ID.
            .map { prefs -> prefs[KEY_IMGUR_CLIENT_ID].orEmpty() }
            .distinctUntilChanged()
            .catch { emit("") }

    // NOT routed through persist(): unlike the discrete toggles/pickers, the Client-ID is written on
    // EVERY keystroke and SettingsViewModel cancels the previous in-flight write so only the latest text
    // commits (last-write-wins, #459). Detaching it onto the application scope would let a cancelled
    // older write survive and land after a newer one, stranding a stale value (#508 Codex review). Here
    // cancellation IS the intended behaviour, so this write stays on the caller's (cancellable) scope.
    override suspend fun setImgurClientId(clientId: String) {
        withContext(ioDispatcher) {
            dataStore.edit { prefs ->
                prefs[KEY_IMGUR_CLIENT_ID] = clientId.trim()
            }
        }
    }

    override fun observeEditorShortcut(): Flow<EditorShortcut> =
        dataStore.data
            .map { EditorShortcut.fromId(it[KEY_EDITOR_SHORTCUT]) }
            .distinctUntilChanged()
            .catch { emit(EditorShortcut.NONE) }

    override suspend fun setEditorShortcut(shortcut: EditorShortcut) {
        persist { dataStore.edit { it[KEY_EDITOR_SHORTCUT] = shortcut.id } }
    }

    override fun observeEditorImageInsert(): Flow<EditorImageInsert> =
        dataStore.data
            // Default REDUCED (#459 PR-images follow-up): the classic HFR "vignette cliquable".
            .map(::readEditorImageInsert)
            .distinctUntilChanged()
            .catch { emit(EditorImageInsert.REDUCED) }

    override suspend fun setEditorImageInsert(mode: EditorImageInsert) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_EDITOR_IMAGE_INSERT] = mode.name
            }
        }
    }

    override fun observeFontScale(): Flow<FontScalePreference> =
        dataStore.data
            // Default M (#287): the M3 reference sizes unless the user picks S / L.
            .map(::readFontScale)
            .distinctUntilChanged()
            .catch { emit(FontScalePreference.M) }

    override suspend fun setFontScale(scale: FontScalePreference) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_FONT_SCALE] = scale.name
            }
        }
    }

    override fun observePostLineSpacing(): Flow<PostLineSpacing> =
        dataStore.data
            .map(::readPostLineSpacing)
            .distinctUntilChanged()
            .catch { emit(PostLineSpacing.NORMAL) }

    override suspend fun setPostLineSpacing(spacing: PostLineSpacing) {
        persist { dataStore.edit { it[KEY_POST_LINE_SPACING] = spacing.name } }
    }

    override fun observeDebugBoundsOverlay(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#445): the debug bounds overlay is opt-in and dev-channel only.
            .map { prefs -> prefs[KEY_DEBUG_BOUNDS_OVERLAY] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setDebugBoundsOverlay(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_DEBUG_BOUNDS_OVERLAY] = enabled
            }
        }
    }

    override fun observeHideSystemNavBar(): Flow<Boolean> =
        dataStore.data
            // Default `false` (#518): immersive mode is opt-in — most users expect the 3 buttons.
            .map { prefs -> prefs[KEY_HIDE_SYSTEM_NAV_BAR] ?: false }
            .distinctUntilChanged()
            .catch { emit(false) }

    override suspend fun setHideSystemNavBar(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_HIDE_SYSTEM_NAV_BAR] = enabled
            }
        }
    }

    override fun observeImmersiveBackButton(): Flow<Boolean> =
        dataStore.data
            // Default `true` (#518 follow-up): only ever shown WHILE immersive mode is on, so the
            // default-on keeps 3-button users able to go back; the toggle is the opt-out.
            .map { prefs -> prefs[KEY_IMMERSIVE_BACK_BUTTON] ?: true }
            .distinctUntilChanged()
            .catch { emit(true) }

    override suspend fun setImmersiveBackButton(enabled: Boolean) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_IMMERSIVE_BACK_BUTTON] = enabled
            }
        }
    }

    override fun observeImmersiveNavBarReveal(): Flow<ImmersiveNavBarReveal> =
        dataStore.data
            // Default MANUAL (#518 follow-up): swipe-from-bottom only, the historical immersive behaviour.
            .map(::readImmersiveNavBarReveal)
            .distinctUntilChanged()
            .catch { emit(ImmersiveNavBarReveal.MANUAL) }

    override suspend fun setImmersiveNavBarReveal(mode: ImmersiveNavBarReveal) {
        persist {
            dataStore.edit { prefs ->
                prefs[KEY_IMMERSIVE_NAV_BAR_REVEAL] = mode.name
            }
        }
    }

    override fun observeForumCategoryFlagFilter(): Flow<CategoryFlagFilter> =
        forumCategoryFlagFilterCache
            // Seed the cache from disk on the FIRST collect only (defensive read: corrupt / empty →
            // ALL). `compareAndSet` makes a set() that already populated the cache in-session win, so
            // a stale disk value can never clobber the last choice (#1132).
            .onStart {
                if (forumCategoryFlagFilterCache.value == null) {
                    val fromDisk = runCatching { readForumCategoryFlagFilter(dataStore.data.first()) }
                        .getOrDefault(CategoryFlagFilter.ALL)
                    forumCategoryFlagFilterCache.compareAndSet(null, fromDisk)
                }
            }
            .filterNotNull()
            .distinctUntilChanged()
            .catch { emit(CategoryFlagFilter.ALL) }

    override suspend fun setForumCategoryFlagFilter(filter: CategoryFlagFilter) {
        // Cache-first: update the in-memory source of truth SYNCHRONOUSLY so the next category's
        // ViewModel reads the last choice immediately, independent of the async disk commit (#1132).
        forumCategoryFlagFilterCache.value = filter
        persist {
            // Serialise this key's disk writes and persist the LATEST cache value, so two rapid
            // choices converge to the last one on disk (strict last-wins) even if the async commits
            // reorder — a stale write still lands the newest value, not its own captured one.
            forumCategoryFlagFilterWriteMutex.withLock {
                dataStore.edit { prefs ->
                    prefs[KEY_FORUM_CATEGORY_FLAG_FILTER] =
                        (forumCategoryFlagFilterCache.value ?: filter).name
                }
            }
        }
    }

    override fun observeForumCategoryMenusCollapsed(): Flow<Boolean> =
        observeCategoryLayout(forumCategoryMenusCollapsedCache, KEY_FORUM_CATEGORY_MENUS_COLLAPSED)

    override suspend fun setForumCategoryMenusCollapsed(collapsed: Boolean) {
        setCategoryLayout(forumCategoryMenusCollapsedCache, KEY_FORUM_CATEGORY_MENUS_COLLAPSED, collapsed)
    }

    override fun observeForumCategoryStickyTopicsCollapsed(): Flow<Boolean> =
        observeCategoryLayout(forumCategoryStickyTopicsCollapsedCache, KEY_FORUM_CATEGORY_STICKY_TOPICS_COLLAPSED)

    override suspend fun setForumCategoryStickyTopicsCollapsed(collapsed: Boolean) {
        setCategoryLayout(
            forumCategoryStickyTopicsCollapsedCache,
            KEY_FORUM_CATEGORY_STICKY_TOPICS_COLLAPSED,
            collapsed,
        )
    }

    /** #1303 — hydrate once, without overwriting a choice made while the disk read was pending. */
    private fun observeCategoryLayout(cache: MutableStateFlow<Boolean?>, key: Preferences.Key<Boolean>): Flow<Boolean> =
        cache.onStart {
            if (cache.value == null) {
                val fromDisk = runCatching { dataStore.data.first()[key] ?: false }.getOrElse { failure ->
                    // Leaving a category during hydration must not seed the shared cache with false.
                    if (failure is CancellationException) throw failure
                    false
                }
                cache.compareAndSet(null, fromDisk)
            }
        }.filterNotNull().distinctUntilChanged()

    /** Shared cache first; queued application-scope commits always write the latest value of THIS key. */
    private suspend fun setCategoryLayout(
        cache: MutableStateFlow<Boolean?>,
        key: Preferences.Key<Boolean>,
        collapsed: Boolean,
    ) {
        cache.value = collapsed
        persist {
            forumCategoryLayoutWriteMutex.withLock {
                dataStore.edit { prefs -> prefs[key] = cache.value ?: collapsed }
            }
        }
    }

    /**
     * Reads [KEY_UPLOAD_PROVIDER] defensively: an unknown / corrupt stored value (older build with a
     * renamed enum, manual edit) falls back to [UploadProviderId.DIBERIE] instead of crashing on
     * `UploadProviderId.valueOf`, same stance as [readThemeMode].
     */
    private fun readUploadProvider(prefs: Preferences): UploadProviderId =
        prefs[KEY_UPLOAD_PROVIDER]
            ?.let { stored -> runCatching { UploadProviderId.valueOf(stored) }.getOrNull() }
            ?: UploadProviderId.DIBERIE

    /** Reads [KEY_EDITOR_IMAGE_INSERT] defensively; unknown / corrupt value → [EditorImageInsert.REDUCED]. */
    private fun readEditorImageInsert(prefs: Preferences): EditorImageInsert =
        prefs[KEY_EDITOR_IMAGE_INSERT]
            ?.let { stored -> runCatching { EditorImageInsert.valueOf(stored) }.getOrNull() }
            ?: EditorImageInsert.REDUCED

    /** #1128 — unknown / corrupt values preserve the existing photo-picker behaviour. */
    private fun readImagePickerMode(prefs: Preferences): ImagePickerMode =
        prefs[KEY_IMAGE_PICKER_MODE]
            ?.let { stored -> runCatching { ImagePickerMode.valueOf(stored) }.getOrNull() }
            ?: ImagePickerMode.DEFAULT

    /** Reads [KEY_WRITING_SURFACE_PRESET] defensively; unknown / corrupt value → [WritingSurfacePreset.FULL_EDITOR]. */
    private fun readWritingSurfacePreset(prefs: Preferences): WritingSurfacePreset =
        prefs[KEY_WRITING_SURFACE_PRESET]
            ?.let { stored -> runCatching { WritingSurfacePreset.valueOf(stored) }.getOrNull() }
            ?: WritingSurfacePreset.FULL_EDITOR

    /**
     * Reads [KEY_DISPLAY_DENSITY] defensively (#287): an unknown / corrupt stored value (older
     * build, manual edit) falls back to [DisplayDensity.COMFORT] instead of crashing on
     * `DisplayDensity.valueOf`, same stance as [readThemeMode].
     */
    private fun readDisplayDensity(prefs: Preferences): DisplayDensity =
        prefs[KEY_DISPLAY_DENSITY]
            ?.let { stored -> runCatching { DisplayDensity.valueOf(stored) }.getOrNull() }
            ?: DisplayDensity.COMFORT

    /** Reads retired and unknown values as Classic without changing storage during collection. */
    private fun readAppLauncherIcon(prefs: Preferences): AppLauncherIcon =
        prefs[KEY_APP_LAUNCHER_ICON]
            ?.let { stored -> runCatching { AppLauncherIcon.valueOf(stored) }.getOrNull() }
            ?.also { icon ->
                if (!icon.selectable) {
                    Logger.getLogger("AppLauncherIcon").fine("Retired launcher icon ${icon.name}: using CLASSIC")
                }
            }
            ?.takeIf { it.selectable }
            ?: AppLauncherIcon.CLASSIC

    /**
     * Reads [KEY_POST_IMAGE_MAX_WIDTH] defensively (#991): an unknown / corrupt stored value
     * (older build, manual edit) falls back to [PostImageMaxWidth.DEFAULT] instead of crashing on
     * `PostImageMaxWidth.valueOf`, same stance as [readDisplayDensity].
     */
    private fun readPostImageMaxWidth(prefs: Preferences): PostImageMaxWidth =
        prefs[KEY_POST_IMAGE_MAX_WIDTH]
            ?.let { stored -> runCatching { PostImageMaxWidth.valueOf(stored) }.getOrNull() }
            ?: PostImageMaxWidth.DEFAULT

    /** Unknown / corrupt #985 values fall back to the historical rounded corners. */
    private fun readPostImageCorners(prefs: Preferences): PostImageCorners =
        prefs[KEY_POST_IMAGE_CORNERS]
            ?.let { stored -> runCatching { PostImageCorners.valueOf(stored) }.getOrNull() }
            ?: PostImageCorners.DEFAULT

    /**
     * Reads [KEY_SMILEY_PICKER_DECORATION] defensively (#989): an unknown / corrupt stored value
     * (older build, manual edit) falls back to [SmileyPickerDecoration.NONE] instead of crashing on
     * `SmileyPickerDecoration.valueOf`, same stance as [readDisplayDensity].
     */
    private fun readSmileyPickerDecoration(prefs: Preferences): SmileyPickerDecoration =
        prefs[KEY_SMILEY_PICKER_DECORATION]
            ?.let { stored -> runCatching { SmileyPickerDecoration.valueOf(stored) }.getOrNull() }
            ?: SmileyPickerDecoration.NONE

    /**
     * Reads [KEY_IMMERSIVE_NAV_BAR_REVEAL] defensively (#518 follow-up): an unknown / corrupt stored
     * value falls back to [ImmersiveNavBarReveal.MANUAL] instead of crashing on
     * `ImmersiveNavBarReveal.valueOf`, same stance as [readDisplayDensity].
     */
    private fun readImmersiveNavBarReveal(prefs: Preferences): ImmersiveNavBarReveal =
        prefs[KEY_IMMERSIVE_NAV_BAR_REVEAL]
            ?.let { stored -> runCatching { ImmersiveNavBarReveal.valueOf(stored) }.getOrNull() }
            ?: ImmersiveNavBarReveal.MANUAL

    /**
     * Reads [KEY_FORUM_CATEGORY_FLAG_FILTER] defensively (#1132): an unknown / corrupt stored value
     * falls back to [CategoryFlagFilter.ALL] instead of crashing on `CategoryFlagFilter.valueOf` —
     * same stance as [readDisplayDensity].
     */
    private fun readForumCategoryFlagFilter(prefs: Preferences): CategoryFlagFilter =
        prefs[KEY_FORUM_CATEGORY_FLAG_FILTER]
            ?.let { stored -> runCatching { CategoryFlagFilter.valueOf(stored) }.getOrNull() }
            ?: CategoryFlagFilter.ALL

    private fun readThemeColorPreferences(prefs: Preferences): ThemeColorPreferences =
        ThemeColorPreferences(
            accent = readThemeAccent(prefs),
            lightSurfaceTone = readLightSurfaceTone(prefs),
            darkSurfaceTone = readDarkSurfaceTone(prefs),
            dynamicColorEnabled = prefs[KEY_DYNAMIC_COLOR_ENABLED] ?: false,
            postHeaderEmphasis = readPostHeaderEmphasis(prefs),
            christmasSweater = prefs[KEY_CHRISTMAS_SWEATER] ?: prefs[KEY_CHRISTMAS_SWEATER_0771]?.takeIf { it },
        )

    /**
     * Reads [KEY_ACCENT_COLOR] defensively. Unknown preset names fall back to ROSE; CUSTOM is valid
     * only when paired with a strict 24-bit [KEY_ACCENT_CUSTOM_RGB].
     */
    private fun readThemeAccent(prefs: Preferences): ThemeAccent {
        val stored = prefs[KEY_ACCENT_COLOR]
        return when {
            stored == CUSTOM_ACCENT_STORAGE_VALUE -> readCustomAccent(prefs) ?: DEFAULT_ACCENT
            stored != null -> readPresetAccent(stored)
            else -> DEFAULT_ACCENT
        }
    }

    private fun readPresetAccent(stored: String): ThemeAccent =
        AccentPreset.entries
            .firstOrNull { it.name == stored }
            ?.let(ThemeAccent::Preset)
            ?: DEFAULT_ACCENT

    private fun readCustomAccent(prefs: Preferences): ThemeAccent.Custom? =
        prefs[KEY_ACCENT_CUSTOM_RGB]
            ?.takeIf { it.isValidRgb() }
            ?.let(ThemeAccent::Custom)

    private fun readLightSurfaceTone(prefs: Preferences): LightSurfaceTone =
        prefs[KEY_LIGHT_SURFACE_TONE]
            ?.let { stored -> LightSurfaceTone.entries.firstOrNull { it.name == stored } }
            ?: LightSurfaceTone.REDFACE1_GRAY

    private fun readDarkSurfaceTone(prefs: Preferences): DarkSurfaceTone {
        val values = prefs.asMap()
        return DarkSurfaceToneCodec.resolve(
            values[KEY_DARK_SURFACE_TONE] as? String,
            values[KEY_AMOLED_ENABLED] as? Boolean,
        )
    }

    private fun readPostHeaderEmphasis(prefs: Preferences): PostHeaderEmphasis =
        prefs[KEY_POST_HEADER_EMPHASIS]
            ?.let { stored -> PostHeaderEmphasis.entries.firstOrNull { it.name == stored } }
            ?: PostHeaderEmphasis.SUBTLE

    private fun writeThemeAccent(prefs: MutablePreferences, accent: ThemeAccent) {
        when (accent) {
            is ThemeAccent.Preset -> {
                prefs[KEY_ACCENT_COLOR] = accent.preset.name
                prefs.remove(KEY_ACCENT_CUSTOM_RGB)
            }
            is ThemeAccent.Custom -> {
                prefs[KEY_ACCENT_COLOR] = CUSTOM_ACCENT_STORAGE_VALUE
                prefs[KEY_ACCENT_CUSTOM_RGB] = accent.rgb
            }
        }
    }

    private fun backfillThemeColorBootstrap(preferences: ThemeColorPreferences) {
        if (!themeBootstrapStore.matchesThemeColorPreferences(preferences)) {
            themeBootstrapStore.writeThemeColorPreferences(preferences)
        }
    }

    /**
     * Reads [KEY_FONT_SCALE] defensively (#287): an unknown / corrupt stored value falls back to
     * [FontScalePreference.M] instead of crashing on `FontScalePreference.valueOf`.
     */
    private fun readFontScale(prefs: Preferences): FontScalePreference =
        prefs[KEY_FONT_SCALE]
            ?.let { stored -> runCatching { FontScalePreference.valueOf(stored) }.getOrNull() }
            ?: FontScalePreference.M

    private fun readPostLineSpacing(prefs: Preferences): PostLineSpacing {
        val stored = prefs[KEY_POST_LINE_SPACING]
        return PostLineSpacing.entries.firstOrNull { it.name == stored } ?: PostLineSpacing.NORMAL
    }

    /**
     * Reads [KEY_THEME_MODE] defensively: an unknown / corrupt stored value (older build with a
     * renamed enum, manual edit) falls back to [ThemeMode.SYSTEM] instead of crashing on
     * `ThemeMode.valueOf`.
     */
    private fun readThemeMode(prefs: Preferences): ThemeMode =
        prefs[KEY_THEME_MODE]
            ?.let { stored -> runCatching { ThemeMode.valueOf(stored) }.getOrNull() }
            ?: ThemeMode.SYSTEM

    /**
     * Resolves the per-tab view settings (#309 layout) plus the per-type unreadOnly (#317). For the
     * LAYOUT pair: with the override off, the global pair is returned verbatim; with it on, each
     * toggle reads the per-type key and falls back to the matching global value when that tab key is
     * unset. The global defaults (grouped on, hide-read off) are applied here so an empty DataStore
     * yields the #179 behaviour. The #317 [FlagsViewSettings.unreadOnly] is resolved independently of
     * the override (always per-type, type-aware default via [defaultUnreadOnly]) and added to BOTH
     * return paths.
     *
     * Per-type keys are intentionally **sticky**: turning the override off does not clear them, so
     * re-enabling it later restores each tab's previously customised values (rather than silently
     * re-inheriting the global pair). This is the "remember my per-tab tuning" contract; the keys
     * simply sit dormant while the override is off.
     */
    private fun resolveFlagsViewSettings(prefs: Preferences, type: FlagType): FlagsViewSettings {
        val globalGroup = prefs[KEY_FLAGS_GROUP_BY_CATEGORY] ?: true
        val globalHide = prefs[KEY_FLAGS_HIDE_READ_CATEGORIES] ?: false
        // #317 — unreadOnly is always per-type with a type-aware default (CYAN actionable by default).
        val unreadOnly = prefs[flagsUnreadOnlyKey(type)] ?: defaultUnreadOnly(type)
        // #603 PR6 — marker shape is GLOBAL: resolved once, added to both return paths regardless of
        // the per-tab override.
        val markerStyle = readMarkerStyle(prefs)
        // #603 — GLOBAL « single-line titles » toggle: resolved once, added to both return paths.
        val singleLineTitle = prefs[KEY_FLAGS_SINGLE_LINE_TITLE] ?: false
        // #603 — GLOBAL category band style: resolved once (defensively), added to both return paths.
        val categoryBandStyle = readCategoryBandStyle(prefs)
        // #690 — GLOBAL « marker outline » toggle: resolved once, added to both return paths.
        val markerBorder = prefs[KEY_FLAGS_MARKER_BORDER] ?: false
        // #661 — GLOBAL « +lus » indicator style: resolved once (defensively), added to both return paths.
        val plusLusIndicatorStyle = readPlusLusIndicatorStyle(prefs)
        // #603/#665 — GLOBAL left-container glyph style: resolved once (defensively), both return paths.
        val flagGlyphStyle = readFlagGlyphStyle(prefs)
        // #728 — GLOBAL « afficher la barre de chargement » toggle: resolved once, added to both paths.
        val showLoadingBar = prefs[KEY_FLAGS_SHOW_LOADING_BAR] ?: true
        val textStyle = readFlagsTextStyle(prefs)
        val unreadTitles = readFlagsUnreadTitles(prefs)
        if (prefs[KEY_FLAGS_PER_TAB_OVERRIDE] != true) {
            return FlagsViewSettings(
                groupByCategory = globalGroup,
                hideReadCategories = globalHide,
                unreadOnly = unreadOnly,
                markerStyle = markerStyle,
                singleLineTitle = singleLineTitle,
                categoryBandStyle = categoryBandStyle,
                markerBorder = markerBorder,
                plusLusIndicatorStyle = plusLusIndicatorStyle,
                flagGlyphStyle = flagGlyphStyle,
                showLoadingBar = showLoadingBar,
                textStyle = textStyle,
                unreadTitles = unreadTitles,
            )
        }
        return FlagsViewSettings(
            groupByCategory = prefs[flagsGroupByCategoryKey(type)] ?: globalGroup,
            hideReadCategories = prefs[flagsHideReadCategoriesKey(type)] ?: globalHide,
            unreadOnly = unreadOnly,
            markerStyle = markerStyle,
            singleLineTitle = singleLineTitle,
            categoryBandStyle = categoryBandStyle,
            markerBorder = markerBorder,
            plusLusIndicatorStyle = plusLusIndicatorStyle,
            flagGlyphStyle = flagGlyphStyle,
            showLoadingBar = showLoadingBar,
            textStyle = textStyle,
            unreadTitles = unreadTitles,
        )
    }

    private fun readFlagsTextStyle(prefs: Preferences): ForumRowTextStyle =
        runCatching { prefs[KEY_FLAGS_TEXT_STYLE]?.let { ForumRowTextStyle.valueOf(it) } }.getOrNull()
            ?: ForumRowTextStyle.STANDARD

    // Choosing a text style alone must not undo the old bold preference.
    private fun readFlagsUnreadTitles(prefs: Preferences): UnreadTitleWeight =
        runCatching { prefs[KEY_FLAGS_UNREAD_TITLES]?.let { UnreadTitleWeight.valueOf(it) } }.getOrNull()
            ?: if (prefs[KEY_FLAGS_UNREAD_BOLD] == true) UnreadTitleWeight.BOLD else UnreadTitleWeight.NORMAL

    /**
     * Reads [KEY_FLAGS_MARKER_STYLE] defensively (#603 PR6): an unknown / corrupt stored value falls
     * back to [MarkerStyle.STRIPE] instead of crashing on `MarkerStyle.valueOf` — same stance as the
     * theme / density / accent enum reads.
     */
    private fun readMarkerStyle(prefs: Preferences): MarkerStyle =
        prefs[KEY_FLAGS_MARKER_STYLE]
            ?.let { stored -> runCatching { MarkerStyle.valueOf(stored) }.getOrNull() }
            ?: MarkerStyle.STRIPE

    /**
     * Reads [KEY_FLAGS_CATEGORY_BAND_STYLE] defensively (#603): an unknown / corrupt stored value
     * falls back to [CategoryBandStyle.MINIMAL] instead of crashing on `CategoryBandStyle.valueOf` —
     * same stance as [readMarkerStyle].
     */
    private fun readCategoryBandStyle(prefs: Preferences): CategoryBandStyle =
        prefs[KEY_FLAGS_CATEGORY_BAND_STYLE]
            ?.let { stored -> runCatching { CategoryBandStyle.valueOf(stored) }.getOrNull() }
            ?: CategoryBandStyle.MINIMAL

    /**
     * Reads [KEY_FLAGS_PLUS_LUS_INDICATOR_STYLE] defensively (#661/#603): an unknown / corrupt stored
     * value falls back to [PlusLusIndicatorStyle.Ring] (the default) instead of crashing on
     * `PlusLusIndicatorStyle.valueOf` — same stance as [readMarkerStyle].
     */
    private fun readPlusLusIndicatorStyle(prefs: Preferences): PlusLusIndicatorStyle =
        prefs[KEY_FLAGS_PLUS_LUS_INDICATOR_STYLE]
            ?.let { stored -> runCatching { PlusLusIndicatorStyle.valueOf(stored) }.getOrNull() }
            ?: PlusLusIndicatorStyle.Ring

    /**
     * Reads [KEY_FLAGS_GLYPH_STYLE] defensively (#603/#665): an unknown / corrupt stored value falls
     * back to [FlagGlyphStyle.Flag] instead of crashing on `FlagGlyphStyle.valueOf` — same stance as
     * [readMarkerStyle].
     */
    private fun readFlagGlyphStyle(prefs: Preferences): FlagGlyphStyle =
        prefs[KEY_FLAGS_GLYPH_STYLE]
            ?.let { stored -> runCatching { FlagGlyphStyle.valueOf(stored) }.getOrNull() }
            ?: FlagGlyphStyle.Flag

    /**
     * Type-aware default for the #317 « non-lus uniquement » filter: CYAN (« Mes sujets ») shows the
     * actionable unread subset by default (legacy behaviour); RED / FAVORITE show everything.
     */
    private fun defaultUnreadOnly(type: FlagType): Boolean = type == FlagType.CYAN

    private fun toProxyConfig(prefs: Preferences): ProxyConfig =
        ProxyConfig(
            enabled = prefs[KEY_PROXY_ENABLED] ?: false,
            host = prefs[KEY_PROXY_HOST].orEmpty(),
            port = prefs[KEY_PROXY_PORT],
            username = prefs[KEY_PROXY_USERNAME],
            password = prefs[KEY_PROXY_PASSWORD],
        ).normalized()

    private companion object {
        val KEY_PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val KEY_PROXY_HOST = stringPreferencesKey("proxy_host")
        val KEY_PROXY_PORT = intPreferencesKey("proxy_port")
        val KEY_PROXY_USERNAME = stringPreferencesKey("proxy_username")
        val KEY_PROXY_PASSWORD = stringPreferencesKey("proxy_password")
        val KEY_IGNORE_TOPIC_CACHE = booleanPreferencesKey("ignore_topic_cache")
        val KEY_FLAGS_GROUP_BY_CATEGORY = booleanPreferencesKey("flags_group_by_category")
        val KEY_FLAGS_HIDE_READ_CATEGORIES = booleanPreferencesKey("flags_hide_read_categories")
        // #603 PR6 — GLOBAL Drapeaux marker shape (MarkerStyle.name, defensively parsed). No per-type
        // variant: one shape for every tab, independent of the #309 per-tab override.
        val KEY_FLAGS_MARKER_STYLE = stringPreferencesKey("flags_marker_style")
        // #603 — GLOBAL « single-line topic titles » toggle (one for every tab).
        val KEY_FLAGS_SINGLE_LINE_TITLE = booleanPreferencesKey("flags_single_line_title")
        // #603 — GLOBAL grouped-view category band style (CategoryBandStyle.name, defensively parsed).
        val KEY_FLAGS_CATEGORY_BAND_STYLE = stringPreferencesKey("flags_category_band_style")
        // #690 — GLOBAL « marker outline » toggle (thin dark border around the marker).
        val KEY_FLAGS_MARKER_BORDER = booleanPreferencesKey("flags_marker_border")
        val KEY_FLAGS_TEXT_STYLE = stringPreferencesKey("flags_text_style")
        val KEY_FLAGS_UNREAD_TITLES = stringPreferencesKey("flags_unread_titles")
        // #1824 — fallback for installs that predate the three weights.
        val KEY_FLAGS_UNREAD_BOLD = booleanPreferencesKey("flags_unread_bold")
        // #728 — GLOBAL « afficher la barre de chargement » toggle (thin top bar on auto / cold loads).
        val KEY_FLAGS_SHOW_LOADING_BAR = booleanPreferencesKey("flags_show_loading_bar")
        // #718 — GLOBAL account-avatar border toggle (thin outline around the top-bar « PP » badge).
        val KEY_AVATAR_BORDER = booleanPreferencesKey("avatar_border")
        // #661 — GLOBAL « +lus » indicator style (PlusLusIndicatorStyle.name, defensively parsed).
        val KEY_FLAGS_PLUS_LUS_INDICATOR_STYLE = stringPreferencesKey("flags_plus_lus_indicator_style")
        // #603/#665 — GLOBAL left-container glyph style (FlagGlyphStyle.name, defensively parsed).
        val KEY_FLAGS_GLYPH_STYLE = stringPreferencesKey("flags_glyph_style")
        // #662 — « états vides humoristiques » opt-in (smiley empty state instead of the sober icon).
        val KEY_FLAGS_FUNNY_EMPTY_STATE = booleanPreferencesKey("flags_funny_empty_state")
        val KEY_FLAGS_SCROLL_TOP_ON_TOPIC_RETURN = booleanPreferencesKey("flags_scroll_top_on_topic_return")
        // #309 — per-tab display override. The master switch plus one nullable key per FlagType for
        // each toggle; absence of a per-type key means « fall back to the global value ». Keys are
        // derived from the stable enum name (cyan/red/favorite), e.g. `flags_group_by_category_cyan`.
        val KEY_FLAGS_PER_TAB_OVERRIDE = booleanPreferencesKey("flags_per_tab_override")

        fun flagsGroupByCategoryKey(type: FlagType) =
            booleanPreferencesKey("flags_group_by_category_${type.name.lowercase()}")

        fun flagsHideReadCategoriesKey(type: FlagType) =
            booleanPreferencesKey("flags_hide_read_categories_${type.name.lowercase()}")

        // #317 — per-type « non-lus uniquement » key (no global counterpart; type-aware default).
        fun flagsUnreadOnlyKey(type: FlagType) =
            booleanPreferencesKey("flags_unread_only_${type.name.lowercase()}")

        // #286 — app theme selection (ThemeMode.name, defensively parsed).
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DARK_SURFACE_TONE = stringPreferencesKey(DarkSurfaceToneCodec.TONE_KEY)
        val KEY_AMOLED_ENABLED = booleanPreferencesKey(DarkSurfaceToneCodec.AMOLED_KEY)
        val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color")
        val KEY_ACCENT_CUSTOM_RGB = intPreferencesKey("accent_custom_rgb")
        val KEY_LIGHT_SURFACE_TONE = stringPreferencesKey("light_surface_tone")
        val KEY_DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val KEY_POST_HEADER_EMPHASIS = stringPreferencesKey("post_header_emphasis")
        // Dev build 0.77.1 wrote `false` here without any user choice, so only its `true` is a choice.
        val KEY_CHRISTMAS_SWEATER_0771 = booleanPreferencesKey("christmas_sweater")
        val KEY_CHRISTMAS_SWEATER = booleanPreferencesKey("christmas_sweater_choice")

        // #1207 — opt-in Android chooser for every explicit external-link opening.
        val KEY_ALWAYS_ASK_LINK_APP = booleanPreferencesKey("always_ask_link_app")

        // build 89 follow-up — topic top app bar auto-hide on scroll.
        val KEY_TOPIC_TOPBAR_AUTO_HIDE = booleanPreferencesKey("topic_topbar_auto_hide")

        // #312 — confirmation dialog before any publish action (reply / edit / new topic / MP).
        val KEY_CONFIRM_BEFORE_POSTING = booleanPreferencesKey("confirm_before_posting")

        // #805 arbitrage — quote cards in the composer (default OFF = inline [quotemsg] BBCode).
        val KEY_QUOTE_CARDS_ENABLED = booleanPreferencesKey("quote_cards_enabled")

        // #806 — writing-surface preset (WritingSurfacePreset.name, defensively parsed).
        val KEY_WRITING_SURFACE_PRESET = stringPreferencesKey("writing_surface_preset")

        // #1128 — explicit image selector (ImagePickerMode.name, defensively parsed).
        val KEY_IMAGE_PICKER_MODE = stringPreferencesKey("image_picker_mode")

        // Opt-in « DT » placeholder tab on the Drapeaux screen (MPStorage sync lands later, #6).
        val KEY_FLAGS_SHOW_DT_SECTION = booleanPreferencesKey("flags_show_dt_section")

        // #6, ADR-014 §4 — experimental opt-in for the MPStorage WRITE-BACK (default false; off = no write).
        val KEY_SYNC_PRIVATE_MESSAGES_WRITE_ENABLED =
            booleanPreferencesKey("sync_private_messages_write_enabled")

        // #378 — auto-refresh of the flags lists on landing (default ON; Settings opt-out).
        private val KEY_FLAGS_REFRESH_STRATEGY = stringPreferencesKey("flags_refresh_strategy")
        private val KEY_FLAGS_REFRESH_CONCURRENCY = intPreferencesKey("flags_refresh_concurrency")
        private val KEY_FLAGS_REFRESH_RETRY = booleanPreferencesKey("flags_refresh_retry")
        val KEY_FLAGS_AUTO_REFRESH = booleanPreferencesKey("flags_auto_refresh")
        val KEY_TOPIC_PAGE_FABS = booleanPreferencesKey("topic_page_fabs")
        val KEY_MP_UNREAD_BADGE = booleanPreferencesKey("mp_unread_badge")

        // #456 — polls expanded by default in topic reading (default false = collapsed).
        val KEY_TOPIC_POLLS_EXPANDED = booleanPreferencesKey("topic_polls_expanded")

        // #1170 — opt-in expansion for open polls carrying a live unanswered vote form.
        val KEY_TOPIC_UNANSWERED_POLLS_EXPANDED =
            booleanPreferencesKey("topic_unanswered_polls_expanded")

        // #330 — render author signatures beneath posts (default false = hidden, signatures are noisy).
        val KEY_TOPIC_SIGNATURES = booleanPreferencesKey("topic_signatures")

        // #332 — fold long top-level citations by default (default true = historical fold; opt-out).
        val KEY_FOLD_LONG_QUOTES = booleanPreferencesKey("fold_long_quotes")

        // #884 — render topic posts full-width / edge-to-edge (default false = historical card inset).
        val KEY_TOPIC_FULL_WIDTH_POSTS = booleanPreferencesKey("topic_full_width_posts")

        // #874 — independent EgoQuote / EgoPost switches; named separately from future style keys.
        val KEY_TOPIC_EGO_QUOTE_ENABLED = booleanPreferencesKey("topic_ego_quote_enabled")
        val KEY_TOPIC_EGO_POST_ENABLED = booleanPreferencesKey("topic_ego_post_enabled")

        // #105 — show the intra-page reading scrollbar (default true = historical; opt-out).
        val KEY_SHOW_SCROLLBAR = booleanPreferencesKey("show_scrollbar")

        // #666 — show the labels under the bottom-nav icons (default true = historical; opt-out).
        val KEY_NAV_BAR_LABELS = booleanPreferencesKey("nav_bar_labels")

        // #458 — cold-start tab (StartScreenChoice.name, defensively parsed) + optional Forum
        // category id (absent unless screen == FORUM and a category was picked).
        val KEY_START_SCREEN = stringPreferencesKey("start_screen")
        val KEY_START_FORUM_CAT = intPreferencesKey("start_forum_cat")

        // #459 — default image host (UploadProviderId.name, defensively parsed) + the user's own
        // imgur Client-ID (empty = imgur unconfigured, option B: never committed).
        val KEY_UPLOAD_PROVIDER = stringPreferencesKey("upload_provider")
        val KEY_IMGUR_CLIENT_ID = stringPreferencesKey("imgur_client_id")
        // #459 PR-images follow-up — editor image insert mode (EditorImageInsert.name, defensively parsed).
        val KEY_EDITOR_IMAGE_INSERT = stringPreferencesKey("editor_image_insert")
        val KEY_EDITOR_SHORTCUT = stringPreferencesKey("editor_shortcut")

        // #287 — reading display presets: density (DisplayDensity.name) + font scale
        // (FontScalePreference.name), both defensively parsed. No bootstrap mirror (cf. observers).
        val KEY_DISPLAY_DENSITY = stringPreferencesKey("display_density")
        val KEY_FONT_SCALE = stringPreferencesKey("font_scale")
        val KEY_POST_LINE_SPACING = stringPreferencesKey("post_line_spacing")
        // #326 — selected manifest activity-alias (AppLauncherIcon.name), defensively parsed.
        val KEY_APP_LAUNCHER_ICON = stringPreferencesKey("app_launcher_icon")
        val KEY_NEIGHBOUR_IMAGE_PRELOAD = stringPreferencesKey("neighbour_image_preload")
        // #991 — post content image max width (PostImageMaxWidth.name, defensively parsed).
        val KEY_POST_IMAGE_MAX_WIDTH = stringPreferencesKey("post_image_max_width")
        // #985 — post content image corners (PostImageCorners.name, defensively parsed).
        val KEY_POST_IMAGE_CORNERS = stringPreferencesKey("post_image_corners")
        // #989 — smiley picker cell delimiter (SmileyPickerDecoration.name, defensively parsed).
        val KEY_SMILEY_PICKER_DECORATION = stringPreferencesKey("smiley_picker_decoration")

        // #445 — debug bounds overlay toggle (default false; exposed on the dev channel only).
        val KEY_DEBUG_BOUNDS_OVERLAY = booleanPreferencesKey("debug_bounds_overlay")
        val KEY_HIDE_SYSTEM_NAV_BAR = booleanPreferencesKey("hide_system_nav_bar")
        val KEY_IMMERSIVE_BACK_BUTTON = booleanPreferencesKey("immersive_back_button")
        val KEY_IMMERSIVE_NAV_BAR_REVEAL = stringPreferencesKey("immersive_nav_bar_reveal")

        // #1132 — last « Mes drapeaux » Forum filter (CategoryFlagFilter.name, defensively parsed).
        val KEY_FORUM_CATEGORY_MENUS_COLLAPSED = booleanPreferencesKey("forum_category_menus_collapsed")
        val KEY_FORUM_CATEGORY_STICKY_TOPICS_COLLAPSED = booleanPreferencesKey("forum_category_sticky_topics_collapsed")
        val KEY_FORUM_CATEGORY_FLAG_FILTER = stringPreferencesKey("forum_category_flag_filter")
    }
}

private val DEFAULT_ACCENT = ThemeAccent.Preset(AccentPreset.ROSE)

private const val CUSTOM_ACCENT_STORAGE_VALUE = "CUSTOM"
private const val MIN_RGB = 0x000000
private const val MAX_RGB = 0xFFFFFF

private fun Int.isValidRgb(): Boolean = this in MIN_RGB..MAX_RGB
